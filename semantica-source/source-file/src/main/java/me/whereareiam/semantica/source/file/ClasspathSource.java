package me.whereareiam.semantica.source.file;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.configura.Configura;
import me.whereareiam.semantica.source.Source;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.ProviderNotFoundException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/**
 * The default texts a jar carries: the files the {@code semantica-processor} writes for its {@code @Messages}
 * interfaces under {@value #FOLDER}, a folder or a file per locale. Add it as the lowest layer, below the folder an
 * administrator edits, so a text nobody translated or changed shows its default:
 *
 * <pre>{@code
 * Semantica semantica = Semantica.builder()
 *         .syntax(new IcuSyntax())
 *         .layer(Layer.of(ClasspathSource.of(CommandMessages.class, configura), Layer.DEFAULTS))
 *         .layer(Layer.of(FileSource.of(dataFolder.resolve("languages"), configura), Layer.OVERRIDES))
 *         .build();
 * }</pre>
 *
 * <p>The files are read from the jar or the folder of classes that holds the class given, and from nowhere else, so
 * a plugin or module whose class loader also sees another's jar reads only its own files. A jar a mod loader serves
 * through a file system of its own, such as NeoForge's {@code union:}, is read through that file system. Their paths are key
 * prefixes as in a {@link FileSource}; the folder {@value FileSource#ROOT_FOLDER} holds the root locale. The
 * texts never change while the jar runs, so the source is not watched.</p>
 */
public final class ClasspathSource implements Source {
	/**
	 * The folder of the default texts inside a jar.
	 */
	public static final String FOLDER = "META-INF/semantica/";

	private final Class<?> owner;
	private final Configura configura;

	private ClasspathSource(Class<?> owner, Configura configura) {
		this.owner = owner;
		this.configura = configura;
	}

	/**
	 * Reads the default texts of the jar or folder of classes that holds a class.
	 *
	 * @param owner     a class of the jar, such as one of its {@code @Messages} interfaces
	 * @param configura reads the JSON and YAML files
	 * @return the source
	 */
	public static @NotNull ClasspathSource of(@NotNull Class<?> owner, @NotNull Configura configura) {
		return new ClasspathSource(Objects.requireNonNull(owner, "owner"), Objects.requireNonNull(configura, "configura"));
	}

	@Override
	public @NotNull String getName() {
		return "classpath:" + owner.getName();
	}

	@Override
	public @NotNull Content load() throws IOException {
		TranslationFiles files = new TranslationFiles(getName(), "", Collections.emptySet(), configura::readNode);
		each((path, stream) -> read(files, path, stream));

		return files.build();
	}

	/**
	 * Writes the default files a languages folder lacks into it, in the format of this source's Configura, so an
	 * administrator finds every text to change: {@code en/commands.json} of the jar becomes {@code en/commands.yml}
	 * of the folder. A file the folder has, in any format, is left as it is, so an administrator's texts are never
	 * overwritten; a text the jar adds later stays a default until the administrator writes it. A locale the
	 * folder keeps the other way, in the one file {@code en.yml} where the jar has a folder or in a folder where the
	 * jar has one file, is left as it is too, since the same texts would be written twice.
	 * <pre>{@code
	 * ClasspathSource defaults = ClasspathSource.of(CommandMessages.class, configura);
	 * defaults.writeMissing(dataFolder.resolve("languages"));
	 * }</pre>
	 * @param folder the languages folder, created when it does not exist
	 * @throws IOException when a default cannot be read or a file cannot be written
	 */
	public void writeMissing(@NotNull Path folder) throws IOException {
		Objects.requireNonNull(folder, "folder");

		Set<String> inFiles = new HashSet<>();
		Set<String> inFolders = new HashSet<>();
		locales(folder, inFiles, inFolders);

		each((path, stream) -> {
			if (path.startsWith(".") || path.contains("/.")) return;

			int slash = path.indexOf('/');
			if (slash < 0 && !TranslationFiles.isLocaleFile(FileSource.ROOT_FOLDER, path)) return;

			String name = path.substring(0, path.lastIndexOf('.'));
			if (slash < 0 ? inFolders.contains(name) : inFiles.contains(path.substring(0, slash))) return;
			if (written(folder, name)) return;

			Path target = folder.resolve(name + configura.extension());
			JsonNode texts;
			try (InputStream input = stream.open()) {
				texts = configura.readNode(input);
			}

			Files.createDirectories(target.getParent());
			configura.writeNode(target, texts);
		});
	}

	/**
	 * Writes the default files a languages folder that belongs to one owner lacks into it, one file per locale and
	 * without the prefix all its keys share: {@code en/shop.json} of the jar becomes {@code en.yml} of the folder,
	 * whose first names are what follows {@code shop.}. Read the folder with the same
	 * {@linkplain FileSource.Builder#prefix(String) prefix}, so the owner's name is written neither in a file's name
	 * nor in the file. A default whose key does not start with the prefix stays in the jar alone, since the folder
	 * could never change it. As with {@link #writeMissing(Path)}, a locale the folder has, in a file of any format or in a
	 * folder, is left as it is.
	 *
	 * <pre>{@code
	 * Path languages = addonsFolder.resolve("shop/languages");
	 * ClasspathSource.of(ShopMessages.class, configura).writeMissing(languages, "shop");
	 * semantica.add(Layer.owned("shop", FileSource.builder(languages, configura).prefix("shop").build()));
	 * }</pre>
	 *
	 * @param folder the languages folder, created when it does not exist
	 * @param prefix whole key segments, separated by dots, that the owner's keys start with, such as {@code shop}
	 * @throws IOException when a default cannot be read or a file cannot be written
	 */
	public void writeMissing(@NotNull Path folder, @NotNull String prefix) throws IOException {
		Objects.requireNonNull(folder, "folder");
		Objects.requireNonNull(prefix, "prefix");

		Set<String> kept = new HashSet<>();
		locales(folder, kept, kept);

		for (Map.Entry<String, LocaleTexts> locale : localeTexts().entrySet()) {
			Optional<JsonNode> texts = locale.getValue().below(prefix);
			if (texts.isEmpty() || kept.contains(locale.getKey())) continue;

			Files.createDirectories(folder);
			configura.writeNode(folder.resolve(locale.getKey() + configura.extension()), texts.get());
		}
	}

	private Map<String, LocaleTexts> localeTexts() throws IOException {
		Map<String, LocaleTexts> texts = new TreeMap<>();
		each((path, stream) -> {
			if (path.startsWith(".") || path.contains("/.")) return;

			int slash = path.indexOf('/');
			if (slash < 0 && !TranslationFiles.isLocaleFile(FileSource.ROOT_FOLDER, path)) return;

			String name = path.substring(0, path.lastIndexOf('.'));
			String locale = slash < 0 ? name : name.substring(0, slash);
			try (InputStream input = stream.open()) {
				texts.computeIfAbsent(locale, ignored -> new LocaleTexts())
						.add(slash < 0 ? "" : name.substring(slash + 1), configura.readNode(input));
			}
		});

		return texts;
	}

	// Which locales the folder keeps in one file and which in a folder, before anything is written into it.
	private static void locales(Path folder, Set<String> inFiles, Set<String> inFolders) throws IOException {
		if (!Files.isDirectory(folder)) return;

		try (Stream<Path> children = Files.list(folder)) {
			for (Path child : children.toList()) {
				String name = child.getFileName().toString();
				if (Files.isDirectory(child)) inFolders.add(name);
				else if (TranslationFiles.isLocaleFile(FileSource.ROOT_FOLDER, name)) inFiles.add(TranslationFiles.localeFileName(name));
			}
		}
	}

	// Whether the folder has the file in any of the formats a languages folder is read in.
	private static boolean written(Path folder, String name) {
		for (String extension : TranslationFiles.EXTENSIONS)
			if (Files.exists(folder.resolve(name + extension))) return true;

		return false;
	}

	/**
	 * Hands each default file to the visitor, by its path below {@value #FOLDER}, such as {@code en/commands.json}.
	 */
	private void each(Visitor visitor) throws IOException {
		String resource = owner.getName().replace('.', '/') + ".class";
		URL url = owner.getResource("/" + resource);
		if (url == null) throw new IOException("Cannot find where " + owner.getName() + " was loaded from");

		if (url.getProtocol().equals("jar")) eachInJar(visitor, url);
		else eachInFolder(visitor, root(location(url), resource).resolve(FOLDER));
	}

	/**
	 * Returns where the owner's class file was loaded from, such as {@code file:/build/classes/java/main/a/B.class}, or
	 * a mod loader's own file system, such as NeoForge's {@code union:}.
	 */
	private static URI location(URL url) throws IOException {
		try {
			return url.toURI();
		} catch (URISyntaxException exception) {
			throw new IOException("Cannot read " + url, exception);
		}
	}

	/**
	 * Returns the root of the package tree on the file system that serves the class file: a folder of classes, or
	 * the inside of a jar that a mod loader opened as a file system of its own.
	 */
	private Path root(URI location, String resource) throws IOException {
		Path root;
		try {
			root = Path.of(location);
		} catch (IllegalArgumentException | FileSystemNotFoundException | ProviderNotFoundException exception) {
			throw new IOException("Cannot read the texts of " + owner.getName() + " from " + location + "; no file system serves it", exception);
		}

		for (int segment = 0; segment < resource.split("/").length; segment++) root = root.getParent();
		return root;
	}

	// The jar is opened through the class's own jar: URL, so a jar that is no file of its own works too, such as one
	// nested in a Spring Boot jar (jar:nested:/app.jar/!BOOT-INF/lib/x.jar!/...).
	private void eachInJar(Visitor visitor, URL url) throws IOException {
		JarURLConnection connection = (JarURLConnection) url.openConnection();
		connection.setUseCaches(false);

		try (JarFile jar = connection.getJarFile()) {
			List<JarEntry> entries = jar.stream()
					.filter(entry -> !entry.isDirectory() && entry.getName().startsWith(FOLDER))
					.sorted(Comparator.comparing(ZipEntry::getName))
					.toList();

			for (JarEntry entry : entries) visitor.visit(entry.getName().substring(FOLDER.length()), () -> jar.getInputStream(entry));
		}
	}

	private void eachInFolder(Visitor visitor, Path folder) throws IOException {
		if (!Files.isDirectory(folder)) return;

		List<Path> paths;
		try (Stream<Path> walk = Files.walk(folder)) {
			paths = walk.filter(Files::isRegularFile).sorted().toList();
		}

		for (Path path : paths) {
			List<String> parts = new ArrayList<>();
			for (Path part : folder.relativize(path)) parts.add(part.toString());
			visitor.visit(String.join("/", parts), () -> Files.newInputStream(path));
		}
	}

	/**
	 * Reads one file by its path below {@value #FOLDER}: its locale folder, then its path inside it, or
	 * a locale's one file.
	 */
	private static void read(TranslationFiles files, String path, TranslationFiles.StreamOpener stream) {
		if (path.startsWith(".") || path.contains("/.")) return;

		int slash = path.indexOf('/');
		if (slash < 0) {
			files.readLocaleFile(FileSource.ROOT_FOLDER, path, FOLDER + path, stream);
			return;
		}

		String folder = path.substring(0, slash);
		Locale locale = folder.equals(FileSource.ROOT_FOLDER) ? Locale.ROOT : files.locale(folder);
		if (locale == null) return;

		files.read(locale, path.substring(slash + 1), FOLDER + path, stream);
	}

	@Override
	public String toString() {
		return getName();
	}

	@FunctionalInterface
	private interface Visitor {
		void visit(String path, TranslationFiles.StreamOpener stream) throws IOException;
	}
}
