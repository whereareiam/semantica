package me.whereareiam.semantica.source.file;

import me.whereareiam.configura.Configura;
import me.whereareiam.configura.type.Format;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.source.Source;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.IssueAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClasspathSourceTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Configura CONFIGURA = Configura.builder().build();

	@TempDir
	Path folder;

	@Test
	void generatedMethodsReturnTheirMessages() {
		ShopMessages messages = new GeneratedShopMessages();

		assertEquals(Message.of("shop.bought").with("item", "Sword").with("price", 3), messages.bought("Sword", 3));
		assertEquals(Message.of("shop.cart.empty").with("count", 2L), messages.cart().empty(2));
		assertEquals(Message.of("shop.denied.cooldown"), messages.denied(() -> "cooldown"));
	}

	@Test
	void readsTheDefaultsTheProcessorWrote() throws IOException {
		Source.Content content = ClasspathSource.of(ShopMessages.class, CONFIGURA).load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("<gold>Shop\n<gray>Open until {closes, time, short}", content.entries(EN).get("shop.title").text());
		assertEquals("Empty", content.entries(EN).get("shop.cart.empty-label").text());
		assertEquals("META-INF/semantica/en/shop.json", content.entries(EN).get("shop.title").origin());
	}

	@Test
	void writesTheDefaultsAFolderLacks_InTheFormatOfItsConfigura() throws IOException {
		Configura yaml = Configura.builder().format(Format.YAML).build();
		Path languages = folder.resolve("languages");

		ClasspathSource.of(ShopMessages.class, yaml).writeMissing(languages);

		Path written = languages.resolve("en/shop.yml");
		assertTrue(Files.exists(written), "The defaults were not written");
		Source.Content read = FileSource.of(languages, yaml).load();
		assertEquals("<gold>Shop\n<gray>Open until {closes, time, short}", read.entries(EN).get("shop.title").text());
	}

	@Test
	void keepsAFileTheFolderHas_InAnyFormat() throws IOException {
		Configura yaml = Configura.builder().format(Format.YAML).build();
		Path languages = folder.resolve("languages");
		Files.createDirectories(languages.resolve("en"));
		Files.writeString(languages.resolve("en/shop.json"), "{\"title\": \"Mine\"}");

		ClasspathSource.of(ShopMessages.class, yaml).writeMissing(languages);

		assertEquals("{\"title\": \"Mine\"}", Files.readString(languages.resolve("en/shop.json")));
		assertTrue(Files.notExists(languages.resolve("en/shop.yml")), "A second file of the same texts was written");
	}

	@Test
	void keepsALocaleTheFolderHasInOneFile() throws IOException {
		Configura yaml = Configura.builder().format(Format.YAML).build();
		Path languages = Files.createDirectories(folder.resolve("languages"));
		Files.writeString(languages.resolve("en.json"), "{\"shop\": {\"title\": \"Mine\"}}");

		ClasspathSource.of(ShopMessages.class, yaml).writeMissing(languages);

		assertTrue(Files.notExists(languages.resolve("en")), "The texts of en.json were written a second time");
	}

	@Test
	void writesOneFilePerLocaleWithoutTheOwnersPrefix() throws IOException {
		Configura yaml = Configura.builder().format(Format.YAML).build();
		Path languages = folder.resolve("languages");

		ClasspathSource.of(ShopMessages.class, yaml).writeMissing(languages, "shop");

		assertTrue(Files.exists(languages.resolve("en.yml")), "The defaults were not written");
		assertTrue(Files.notExists(languages.resolve("en")), "The defaults were written into a folder too");
		assertTrue(yaml.readNode(Files.newInputStream(languages.resolve("en.yml"))).has("title"), "The prefix is still in the file");

		Source.Content defaults = ClasspathSource.of(ShopMessages.class, yaml).load();
		Source.Content read = FileSource.builder(languages, yaml).prefix("shop").build().load();
		IssueAssert.assertNone(read.getIssues());
		assertEquals(defaults.entries(EN).keySet(), read.entries(EN).keySet());
	}

	@Test
	void keepsALocaleTheOwnersFolderHas_InAFileOrAFolder() throws IOException {
		Configura yaml = Configura.builder().format(Format.YAML).build();
		Path file = Files.createDirectories(folder.resolve("file"));
		Files.writeString(file.resolve("en.json"), "{\"title\": \"Mine\"}");
		Path split = folder.resolve("split");
		Files.createDirectories(split.resolve("en"));

		ClasspathSource.of(ShopMessages.class, yaml).writeMissing(file, "shop");
		ClasspathSource.of(ShopMessages.class, yaml).writeMissing(split, "shop");

		assertTrue(Files.notExists(file.resolve("en.yml")), "A second file of the same texts was written");
		assertTrue(Files.notExists(split.resolve("en.yml")), "A locale kept in a folder got a file too");
	}

	@Test
	void leavesDefaultsOutsideThePrefixInTheJar() throws IOException {
		Path languages = folder.resolve("languages");

		ClasspathSource.of(ShopMessages.class, CONFIGURA).writeMissing(languages, "market");

		assertTrue(Files.notExists(languages), "Texts the folder could never change were written");
	}

	@Test
	void resolvesTheDefaultsAsTheLowestLayer() throws IOException {
		Files.createDirectories(folder.resolve("en"));
		Files.writeString(folder.resolve("en/shop.json"), "{\"cart\": {\"empty-label\": \"Nothing\"}}", StandardCharsets.UTF_8);
		ShopMessages messages = new GeneratedShopMessages();

		try (Semantica semantica = Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.layer(Layer.of(ClasspathSource.of(ShopMessages.class, CONFIGURA), Layer.DEFAULTS))
				.layer(Layer.of(FileSource.of(folder, CONFIGURA), Layer.OVERRIDES))
				.build()) {
			IssueAssert.assertNone(semantica.getCatalog().getIssues());
			assertEquals("Bought Sword for 1 coin", semantica.resolve(messages.bought("Sword", 1), EN).plain());
			assertEquals("Nothing: 2", semantica.resolve(messages.cart().empty(2), EN).plain());
			assertEquals("<gold>Shop", semantica.resolve(messages.title(LocalTime.NOON), EN).plain().lines().findFirst().orElseThrow());
		}
	}

	@Test
	void readsOnlyTheJarThatHoldsTheClass() throws IOException, ClassNotFoundException {
		Path jar = folder.resolve("addon.jar");
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
			copyClass(zip, ShopMessages.class);
			entry(zip, "META-INF/semantica/de/addon.json", "{\"title\": \"Laden\"}");
			entry(zip, "META-INF/semantica/all/addon.json", "{\"prefix\": \"{@addon.title}\"}");
			entry(zip, "META-INF/semantica/ru.json", "{\"addon\": {\"title\": \"Лавка\"}}");
			entry(zip, "META-INF/semantica/notes.txt", "not a locale file");
		}

		try (URLClassLoader loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
			Class<?> owner = loader.loadClass(ShopMessages.class.getName());
			Source.Content content = ClasspathSource.of(owner, CONFIGURA).load();

			IssueAssert.assertNone(content.getIssues());
			assertEquals("Laden", content.entries(Locale.GERMAN).get("addon.title").text());
			assertEquals("Лавка", content.entries(Locale.forLanguageTag("ru")).get("addon.title").text());
			assertEquals("{@addon.title}", content.entries(Locale.ROOT).get("addon.prefix").text());
			assertNull(content.entries(EN).get("shop.title"));

			Path languages = Files.createDirectories(folder.resolve("languages/de")).getParent();
			Files.createDirectories(languages.resolve("ru"));
			ClasspathSource.of(owner, CONFIGURA).writeMissing(languages);
			assertTrue(Files.exists(languages.resolve("de/addon" + CONFIGURA.extension())), "The defaults were not written");
			assertTrue(Files.notExists(languages.resolve("ru" + CONFIGURA.extension())), "A locale kept in a folder got a file too");
		}
	}

	@Test
	void readsAClassServedByAFileSystemOfItsOwn() throws IOException {
		// The JDK serves its own classes from jrt:, as NeoForge serves a mod's from union:.
		Source.Content content = ClasspathSource.of(String.class, CONFIGURA).load();

		IssueAssert.assertNone(content.getIssues());
		assertTrue(content.entries(EN).isEmpty());
	}

	private static void copyClass(ZipOutputStream zip, Class<?> type) throws IOException {
		String name = type.getName().replace('.', '/') + ".class";
		try (InputStream input = type.getResourceAsStream("/" + name)) {
			zip.putNextEntry(new ZipEntry(name));
			input.transferTo(zip);
			zip.closeEntry();
		}
	}

	private static void entry(ZipOutputStream zip, String name, String text) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		OutputStream output = zip;
		output.write(text.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}
}
