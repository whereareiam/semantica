package me.whereareiam.semantica.source.file;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.configura.Configura;
import me.whereareiam.semantica.source.Source;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Translations from a folder on disk, watched for changes: a server's {@code languages} folder, which holds the
 * defaults a plugin writes there (such as through Configura's defaults providers) and an administrator's changes.
 *
 * <p>The folder holds one folder per locale, named by language tag, and any files inside it; the path of a file
 * inside its locale folder is the prefix of its keys, and nested objects add to it:</p>
 *
 * <pre>
 * languages/
 *   en/
 *     game/menu.json        {"title": "Menu", "button": {"close": "Close"}}  -> game.menu.title, game.menu.button.close
 *     common.yml            unit: "{count, plural, one {# unit} other {# units}}" -> common.unit
 *   ru/
 *     game/menu.json
 * </pre>
 *
 * <p>A locale may also be one file, named by its language tag, instead of a folder or beside it. Its keys are whole,
 * so {@code languages/en.yml} with {@code common: {unit: ...}} holds {@code common.unit}, as {@code en/common.yml}
 * does with {@code unit: ...}.</p>
 *
 * <p>One folder, {@value #ROOT_FOLDER} unless named otherwise, holds the messages of the root locale
 * ({@link Locale#ROOT}): messages that are the same in every language, such as one made only of references,
 * {@code "{@game.prefix} {@game.account.login-failed}"}, which every lookup tries last.</p>
 *
 * <p>JSON and YAML are read through Configura, {@code .properties} through the JDK. A list of strings is a
 * message of several lines. Files directly in the folder that are named by no locale, whatever starts with a dot
 * and what {@link Builder#skip(String...)} names are not read.</p>
 *
 * <p>A folder that belongs to one owner among several, such as an add-on's beside its host's, can put a key
 * prefix before every key it reads ({@link Builder#prefix(String)}), so two folders with the same files do not
 * write the same keys.</p>
 *
 * <p>A folder that only groups other folders adds no key segment ({@link Builder#grouping(String...)}): with
 * {@code web} grouping, {@code en/web/website/forum.json} holds {@code website.forum.*}. With {@code game/client/**},
 * nothing below {@code game/client} adds a segment, file names included, so its files hold whole keys:
 * {@code en/game/client/items/blocks.json} with {@code "block.create.cogwheel"} holds
 * {@code game.client.block.create.cogwheel}.</p>
 */
public final class FileSource implements Source {
	/**
	 * The name of the folder of the root locale, unless another is given.
	 */
	public static final String ROOT_FOLDER = "all";

	private static final Pattern KEY_PREFIX = Pattern.compile("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*");
	private static final Pattern FOLDER_PATH = Pattern.compile("[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*(/\\*\\*)?");

	private final String name;
	private final Path folder;
	private final String rootFolder;
	private final Set<String> skipped;
	private final String prefix;
	private final Set<String> grouping;
	private final Function<InputStream, JsonNode> treeReader;

	private FileSource(Builder builder) {
		this.name = "file:" + builder.folder;
		this.folder = builder.folder;
		this.rootFolder = builder.rootFolder;
		this.skipped = Set.copyOf(builder.skipped);
		this.prefix = builder.prefix;
		this.grouping = Set.copyOf(builder.grouping);
		this.treeReader = builder.configura::readNode;
	}

	/**
	 * Starts building a source for a folder on disk, to name the root locale's folder or folders that hold no
	 * translations.
	 *
	 * <pre>{@code
	 * FileSource.builder(dataFolder.resolve("translations"), configura)
	 *         .skip("rules", "local")
	 *         .build();
	 * }</pre>
	 *
	 * @param folder    the folder, such as a plugin's {@code languages} folder
	 * @param configura reads the JSON and YAML files
	 * @return a new builder
	 */
	public static @NotNull Builder builder(@NotNull Path folder, @NotNull Configura configura) {
		return new Builder(folder, configura);
	}

	/**
	 * Reads translations from a folder on disk and watches it. A folder that does not exist yet has no
	 * translations; it is read once it is created.
	 *
	 * @param folder    the folder, such as a plugin's {@code languages} folder
	 * @param configura reads the JSON and YAML files
	 * @return the source
	 */
	public static @NotNull FileSource of(@NotNull Path folder, @NotNull Configura configura) {
		return builder(folder, configura).build();
	}

	/**
	 * Reads translations from a folder on disk and watches it, with the root locale's messages in a folder of
	 * another name.
	 *
	 * @param folder     the folder, such as a plugin's {@code languages} folder
	 * @param configura  reads the JSON and YAML files
	 * @param rootFolder the name of the folder of the root locale, such as {@code all}
	 * @return the source
	 */
	public static @NotNull FileSource of(@NotNull Path folder, @NotNull Configura configura, @NotNull String rootFolder) {
		return builder(folder, configura).rootFolder(rootFolder).build();
	}

	@Override
	public @NotNull String getName() {
		return name;
	}

	@Override
	public @NotNull Content load() throws IOException {
		TranslationFiles files = new TranslationFiles(name, prefix, grouping, treeReader);
		loadFolder(files);

		return files.build();
	}

	@Override
	public @NotNull AutoCloseable watch(@NotNull Runnable onChange) {
		try {
			return new FolderWatch(folder, skipped, onChange);
		} catch (IOException exception) {
			throw new UncheckedIOException("Cannot watch " + folder, exception);
		}
	}

	private void loadFolder(TranslationFiles files) throws IOException {
		if (!Files.isDirectory(folder)) return;

		for (Path child : sorted(folder)) {
			String name = child.getFileName().toString();
			if (name.startsWith(".") || skipped.contains(name)) continue;

			if (Files.isDirectory(child)) loadLocaleFolder(files, child, name);
			else files.readLocaleFile(rootFolder, name, name, () -> Files.newInputStream(child));
		}
	}

	private void loadLocaleFolder(TranslationFiles files, Path localeFolder, String folderName) throws IOException {
		Locale locale = folderName.equals(rootFolder) ? Locale.ROOT : files.locale(folderName);
		if (locale == null) return;

		List<Path> paths;
		try (Stream<Path> walk = Files.walk(localeFolder)) {
			paths = walk.filter(Files::isRegularFile)
					.filter(path -> !hidden(localeFolder.relativize(path)))
					.sorted()
					.toList();
		}

		for (Path path : paths) {
			String relative = slashes(localeFolder.relativize(path));
			files.read(locale, relative, folderName + "/" + relative, () -> Files.newInputStream(path));
		}
	}

	private static List<Path> sorted(Path folder) throws IOException {
		try (Stream<Path> children = Files.list(folder)) {
			return children.sorted().toList();
		}
	}

	private static boolean hidden(Path relative) {
		for (Path part : relative) if (part.toString().startsWith(".")) return true;
		return false;
	}

	private static String slashes(Path relative) {
		List<String> parts = new ArrayList<>();
		for (Path part : relative) parts.add(part.toString());

		return String.join("/", parts);
	}

	/**
	 * Builds a {@link FileSource}.
	 */
	public static final class Builder {
		private final Path folder;
		private final Configura configura;
		private final Set<String> skipped = new LinkedHashSet<>();
		private final Set<String> grouping = new LinkedHashSet<>();
		private String rootFolder = ROOT_FOLDER;
		private String prefix = "";

		private Builder(Path folder, Configura configura) {
			this.folder = Objects.requireNonNull(folder, "folder");
			this.configura = Objects.requireNonNull(configura, "configura");
		}

		/**
		 * Names the folder of the root locale, and its file. Defaults to {@value #ROOT_FOLDER}.
		 *
		 * @param name the folder's name
		 * @return this builder
		 */
		public @NotNull Builder rootFolder(@NotNull String name) {
			this.rootFolder = Objects.requireNonNull(name, "name");
			return this;
		}

		/**
		 * Leaves out what lies directly in the folder and holds no translations, such as a folder of rules, another
		 * layer's folder, or a file whose name reads as a locale. It is neither read, nor reported as no locale, nor
		 * watched.
		 *
		 * @param names the names of the folders and files, such as {@code rules} or {@code app.json}
		 * @return this builder
		 */
		public @NotNull Builder skip(@NotNull String... names) {
			for (String name : names) skipped.add(Objects.requireNonNull(name, "name"));
			return this;
		}

		/**
		 * Puts a key prefix before every key the folder holds: with {@code verification}, the file
		 * {@code en/commands.yml} gives {@code verification.commands.*}. Use it for a folder that belongs to one
		 * owner among several, such as an add-on's, so its keys cannot meet another owner's.
		 *
		 * <pre>{@code
		 * FileSource.builder(addonsFolder.resolve("verification/messages"), configura)
		 *         .prefix("verification")
		 *         .build();
		 * }</pre>
		 *
		 * @param prefix whole key segments, separated by dots, such as {@code verification} or {@code realm.vanilla}
		 * @return this builder
		 * @throws IllegalArgumentException when the prefix is empty or not made of key segments
		 */
		public @NotNull Builder prefix(@NotNull String prefix) {
			Objects.requireNonNull(prefix, "prefix");
			if (!KEY_PREFIX.matcher(prefix).matches())
				throw new IllegalArgumentException("'" + prefix + "' is no key prefix; write segments of letters, digits, _ and - separated by dots");

			this.prefix = prefix;
			return this;
		}

		/**
		 * Names folders that only group other folders: they add no segment to the keys below them. With
		 * {@code web}, the file {@code en/web/website/forum.json} holds {@code website.forum.*}, and
		 * {@code en/web/common.json} holds {@code common.*}, as if it lay one level up. A path names one folder in
		 * every locale folder, the root locale's included; with {@code game/extras}, {@code game} still adds its
		 * segment. Two files that give the same key this way are reported like any other key written twice.
		 *
		 * <p>A path ending in {@code /**} groups everything below its folder, the files' own names included, while
		 * the folder itself and those around it still add their segments. With {@code game/client/**}, every file
		 * below {@code game/client}, at any depth, holds whole keys after {@code game.client}:
		 * {@code en/game/client/items/blocks.json} with {@code "block.create.cogwheel"} holds
		 * {@code game.client.block.create.cogwheel}, so the folders and files there can be named for people while
		 * the keys keep another program's names.</p>
		 *
		 * <pre>{@code
		 * FileSource.builder(repository, configura)
		 *         .grouping("web", "game/extras", "game/client/**")
		 *         .build();
		 * }</pre>
		 *
		 * @param folders paths relative to a locale folder, of segments of letters, digits, _ and - separated by
		 *                {@code /}, such as {@code web} or {@code game/extras}, optionally ending in {@code /**}
		 * @return this builder
		 * @throws IllegalArgumentException when a path is empty or not made of such segments
		 */
		public @NotNull Builder grouping(@NotNull String... folders) {
			for (String folder : folders) {
				Objects.requireNonNull(folder, "folder");
				if (!FOLDER_PATH.matcher(folder).matches())
					throw new IllegalArgumentException("'" + folder + "' is no folder path; write segments of letters, digits, _ and - separated by /, optionally ending in /**");

				grouping.add(folder);
			}
			return this;
		}

		/**
		 * Builds the source. Nothing is read until it is loaded.
		 *
		 * @return the source
		 */
		public @NotNull FileSource build() {
			return new FileSource(this);
		}
	}

	@Override
	public String toString() {
		return name;
	}
}
