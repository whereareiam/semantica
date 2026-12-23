package me.whereareiam.semantica.source.file;

import me.whereareiam.configura.Configura;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.source.Source;
import me.whereareiam.semantica.testing.IssueAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileSourceTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
	private static final Locale RU = Locale.forLanguageTag("ru");

	@TempDir
	Path folder;

	private static void write(Path path, String text) throws IOException {
		Files.createDirectories(path.getParent());
		Files.writeString(path, text, StandardCharsets.UTF_8);
	}

	private void writeSample(Path root) throws IOException {
		write(root.resolve("en/game/menu.json"), """
				{"title": "Menu", "button": {"close": "Close"}, "lore": ["Line one", "Line {two}"]}
				""");
		write(root.resolve("en/common.yml"), """
				unit: "{count, plural, one {# unit} other {# units}}"
				""");
		write(root.resolve("pt-BR/chat.properties"), "greeting=Olá, {name}!\n");
	}

	@Test
	void readsOneFolderPerLocaleWithThePathAsPrefix() throws IOException {
		writeSample(folder);

		Source.Content content = FileSource.of(folder, Configura.builder().build()).load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("Menu", content.entries(EN).get("game.menu.title").text());
		assertEquals("Close", content.entries(EN).get("game.menu.button.close").text());
		assertEquals("Line one\nLine {two}", content.entries(EN).get("game.menu.lore").text());
		assertEquals("{count, plural, one {# unit} other {# units}}", content.entries(EN).get("common.unit").text());
		assertEquals("Olá, {name}!", content.entries(PT_BR).get("chat.greeting").text());
		assertEquals("en/game/menu.json", content.entries(EN).get("game.menu.title").origin());
	}

	@Test
	void reportsWhatItCannotRead() throws IOException {
		write(folder.resolve("english/a.json"), "{}");
		write(folder.resolve("en/broken.json"), "{\"a\": ");
		write(folder.resolve("en/number.json"), "{\"a\": 5}");
		write(folder.resolve("en/notes.txt"), "hello");
		write(folder.resolve("en/game.json"), "{\"menu\": {\"title\": \"A\"}}");
		write(folder.resolve("en/game/menu.json"), "{\"title\": \"B\"}");
		write(folder.resolve(".reference/en/game.json"), "{\"menu\": {\"title\": \"C\"}}");
		write(folder.resolve("semantica.json"), "{}");

		Source.Content content = FileSource.of(folder, Configura.builder().build()).load();

		IssueAssert.assertReported(content.getIssues(), Issue.Kind.SOURCE, null, null);
		IssueAssert.assertReported(content.getIssues(), Issue.Kind.SOURCE, "number.a", EN);
		IssueAssert.assertReported(content.getIssues(), Issue.Kind.SOURCE, "game.menu.title", EN);
		assertEquals(5, content.getIssues().size(), content.getIssues()::toString);
		assertEquals("B", content.entries(EN).get("game.menu.title").text());
	}

	@Test
	void readsALocaleFromOneFile() throws IOException {
		write(folder.resolve("en.yml"), "menu:\n  title: \"Menu\"\n");
		write(folder.resolve("pt-BR.json"), "{\"menu\": {\"title\": \"Cardápio\"}}");
		write(folder.resolve("ru.properties"), "menu.title=Меню\n");
		write(folder.resolve("all.yml"), "links:\n  menu: \"{@menu.title}\"\n");

		Source.Content content = FileSource.builder(folder, Configura.builder().build()).prefix("shop").build().load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("Menu", content.entries(EN).get("shop.menu.title").text());
		assertEquals("Cardápio", content.entries(PT_BR).get("shop.menu.title").text());
		assertEquals("Меню", content.entries(RU).get("shop.menu.title").text());
		assertEquals("{@menu.title}", content.entries(Locale.ROOT).get("shop.links.menu").text());
		assertEquals("en.yml", content.entries(EN).get("shop.menu.title").origin());
	}

	@Test
	void readsALocaleFileBesideItsFolder_AndReportsAKeyBothGive() throws IOException {
		write(folder.resolve("en.yml"), "menu:\n  title: \"From the file\"\n");
		write(folder.resolve("en/menu.yml"), "title: \"From the folder\"\nclose: \"Close\"\n");

		Source.Content content = FileSource.of(folder, Configura.builder().build()).load();

		assertEquals("From the file", content.entries(EN).get("menu.title").text());
		assertEquals("Close", content.entries(EN).get("menu.close").text());
		IssueAssert.assertReported(content.getIssues(), Issue.Kind.SOURCE, "menu.title", EN);
		assertEquals(1, content.getIssues().size(), content.getIssues()::toString);
	}

	@Test
	void leavesFilesOfNoLocaleAlone_ButReportsATagWithUnderscores() throws IOException {
		write(folder.resolve("semantica.json"), "{}");
		write(folder.resolve("README.md"), "hello");
		write(folder.resolve("en.md"), "hello");
		write(folder.resolve("app.json"), "{\"name\": \"App\"}");
		write(folder.resolve("pt_BR.yml"), "menu: \"Cardápio\"\n");

		Source.Content content = FileSource.builder(folder, Configura.builder().build()).skip("app.json").build().load();

		assertEquals(1, content.getIssues().size(), content.getIssues()::toString);
		assertTrue(content.getIssues().getFirst().getDetail().contains("pt-BR"), content.getIssues()::toString);
		assertTrue(content.entries(EN).isEmpty());
	}

	@Test
	void reportsALocaleFileThatHoldsNoObject() throws IOException {
		write(folder.resolve("en.yml"), "just a text\n");

		Source.Content content = FileSource.builder(folder, Configura.builder().build()).prefix("shop").build().load();

		assertEquals(1, content.getIssues().size(), content.getIssues()::toString);
		assertTrue(content.entries(EN).isEmpty());
	}

	@Test
	void putsTheKeyPrefixBeforeEveryKey() throws IOException {
		writeSample(folder);
		write(folder.resolve("all/links.yml"), "rules: \"{@game.rules}\"\n");

		Source.Content content = FileSource.builder(folder, Configura.builder().build())
				.prefix("verification")
				.build()
				.load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("Menu", content.entries(EN).get("verification.game.menu.title").text());
		assertEquals("Olá, {name}!", content.entries(PT_BR).get("verification.chat.greeting").text());
		assertEquals("{@game.rules}", content.entries(Locale.ROOT).get("verification.links.rules").text());
		assertFalse(content.entries(EN).containsKey("game.menu.title"));
	}

	@Test
	void groupingFoldersAddNoKeySegment() throws IOException {
		write(folder.resolve("en/web/website/community/forum.json"), "{\"title\": \"Forum\"}");
		write(folder.resolve("en/web/common.json"), "{\"save\": \"Save\"}");
		write(folder.resolve("en/web/common/buttons.json"), "{\"close\": \"Close\"}");
		write(folder.resolve("en/game/extras/pets/dog.json"), "{\"name\": \"Dog\"}");
		write(folder.resolve("en/game/menu.json"), "{\"title\": \"Menu\"}");
		write(folder.resolve("all/web/links.yml"), "forum: \"{@website.community.forum.title}\"\n");

		Source.Content content = FileSource.builder(folder, Configura.builder().build())
				.grouping("web", "game/extras")
				.build()
				.load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("Forum", content.entries(EN).get("website.community.forum.title").text());
		assertEquals("Save", content.entries(EN).get("common.save").text());
		assertEquals("Close", content.entries(EN).get("common.buttons.close").text());
		assertEquals("Dog", content.entries(EN).get("game.pets.dog.name").text());
		assertEquals("Menu", content.entries(EN).get("game.menu.title").text());
		assertEquals("{@website.community.forum.title}", content.entries(Locale.ROOT).get("links.forum").text());
		assertEquals("en/web/website/community/forum.json", content.entries(EN).get("website.community.forum.title").origin());
		assertTrue(content.entries(EN).keySet().stream().noneMatch(key -> key.startsWith("web.") || key.contains("extras")));
	}

	@Test
	void groupingBelowAFolderLeavesFileNamesOutOfTheKeys() throws IOException {
		write(folder.resolve("en/game/client/items/blocks.json"), """
				{
				  "block.create.cogwheel": "Cogwheel",
				  "itemGroup.create.base": "Create"
				}
				""");
		write(folder.resolve("en/game/client/interface/guides/belts.json"), """
				{
				  "item.create.netherite_diving_boots": "Netherite Diving Boots",
				  "item.create.netherite_diving_boots.tooltip": "Diving boots that resist lava"
				}
				""");
		write(folder.resolve("en/game/client/sounds.properties"), "subtitles.create.cogwheel=Cogwheel whirs\n");
		write(folder.resolve("en/game/menu.json"), "{\"title\": \"Menu\"}");
		write(folder.resolve("ru/game/client/items/blocks.json"), "{\"block.create.cogwheel\": \"Шестерня\"}");

		Source.Content content = FileSource.builder(folder, Configura.builder().build())
				.grouping("game/client/**")
				.build()
				.load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("Cogwheel", content.entries(EN).get("game.client.block.create.cogwheel").text());
		assertEquals("Create", content.entries(EN).get("game.client.itemGroup.create.base").text());
		assertEquals("Netherite Diving Boots", content.entries(EN).get("game.client.item.create.netherite_diving_boots").text());
		assertEquals("Diving boots that resist lava", content.entries(EN).get("game.client.item.create.netherite_diving_boots.tooltip").text());
		assertEquals("Cogwheel whirs", content.entries(EN).get("game.client.subtitles.create.cogwheel").text());
		assertEquals("Шестерня", content.entries(RU).get("game.client.block.create.cogwheel").text());
		assertEquals("Menu", content.entries(EN).get("game.menu.title").text());
		assertEquals("en/game/client/items/blocks.json", content.entries(EN).get("game.client.block.create.cogwheel").origin());
		assertTrue(content.entries(EN).keySet().stream().noneMatch(key -> key.contains("items") || key.contains("guides") || key.contains("sounds")));
	}

	@Test
	void groupingAFolderAndAllBelowItGivesWholeKeys() throws IOException {
		write(folder.resolve("en/minecraft/blocks.json"), "{\"block.minecraft.stone\": \"Stone\"}");

		Source.Content content = FileSource.builder(folder, Configura.builder().build())
				.grouping("minecraft", "minecraft/**")
				.build()
				.load();

		IssueAssert.assertNone(content.getIssues());
		assertEquals("Stone", content.entries(EN).get("block.minecraft.stone").text());
	}

	@Test
	void reportsAFileWhosePathAddsNoSegmentAndHoldsNoObject() throws IOException {
		write(folder.resolve("en/minecraft/blocks.json"), "\"Stone\"");

		Source.Content content = FileSource.builder(folder, Configura.builder().build())
				.grouping("minecraft", "minecraft/**")
				.build()
				.load();

		assertEquals(1, content.getIssues().size());
		assertTrue(content.getIssues().getFirst().getDetail().startsWith("Its path adds no key segment"), content.getIssues()::toString);
	}

	@Test
	void reportsAKeyThatTwoFilesBelowAGroupedFolderGive() throws IOException {
		write(folder.resolve("en/game/client/items/blocks.json"), "{\"block.create.cogwheel\": \"A\"}");
		write(folder.resolve("en/game/client/interface/screens.json"), "{\"block.create.cogwheel\": \"B\"}");

		Source.Content content = FileSource.builder(folder, Configura.builder().build()).grouping("game/client/**").build().load();

		Issue issue = IssueAssert.assertReported(content.getIssues(), Issue.Kind.SOURCE, "game.client.block.create.cogwheel", EN);
		assertTrue(issue.getDetail().startsWith("Also written in "), issue::getDetail);
	}

	@Test
	void reportsAKeyThatGroupingGivesTwice() throws IOException {
		write(folder.resolve("en/web/website.json"), "{\"title\": \"A\"}");
		write(folder.resolve("en/website.json"), "{\"title\": \"B\"}");

		Source.Content content = FileSource.builder(folder, Configura.builder().build()).grouping("web").build().load();

		Issue issue = IssueAssert.assertReported(content.getIssues(), Issue.Kind.SOURCE, "website.title", EN);
		assertTrue(issue.getDetail().startsWith("Also written in "), issue::getDetail);
	}

	@Test
	void refusesAGroupingThatIsNoFolderPath() {
		FileSource.Builder builder = FileSource.builder(folder, Configura.builder().build());

		assertThrows(IllegalArgumentException.class, () -> builder.grouping(""));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("web/"));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("/web"));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("../web"));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("web.site"));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("**"));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("web/*"));
		assertThrows(IllegalArgumentException.class, () -> builder.grouping("web/**/site"));
		assertDoesNotThrow(() -> builder.grouping("game/client/**"));
	}

	@Test
	void refusesAPrefixThatIsNoKeySegments() {
		FileSource.Builder builder = FileSource.builder(folder, Configura.builder().build());

		assertThrows(IllegalArgumentException.class, () -> builder.prefix(""));
		assertThrows(IllegalArgumentException.class, () -> builder.prefix("verification."));
		assertThrows(IllegalArgumentException.class, () -> builder.prefix("a b"));
	}

	@Test
	void readsTheRootLocaleFromItsFolder() throws IOException {
		write(folder.resolve("all/identica.yml"), "login:\n  failed: \"{@game.prefix} {@game.account.login-failed}\"\n");
		write(folder.resolve("neutral/identica.yml"), "login:\n  failed: \"named\"\n");

		Source.Content content = FileSource.of(folder, Configura.builder().build()).load();
		assertEquals("{@game.prefix} {@game.account.login-failed}", content.entries(Locale.ROOT).get("identica.login.failed").text());
		assertEquals("all/identica.yml", content.entries(Locale.ROOT).get("identica.login.failed").origin());

		Source.Content renamed = FileSource.of(folder, Configura.builder().build(), "neutral").load();
		assertEquals("named", renamed.entries(Locale.ROOT).get("identica.login.failed").text());
	}

	@Test
	void leavesOutSkippedFoldersWithoutAnIssue() throws IOException {
		writeSample(folder);
		write(folder.resolve("rules/chat.yml"), "patterns: []\n");
		write(folder.resolve("local/en/game/menu.json"), "{\"title\": \"Local\"}");
		write(folder.resolve("local/rules/chat.yml"), "patterns: []\n");

		Source.Content shared = FileSource.builder(folder, Configura.builder().build()).skip("rules", "local").build().load();
		IssueAssert.assertNone(shared.getIssues());
		assertEquals("Menu", shared.entries(EN).get("game.menu.title").text());

		Source.Content local = FileSource.builder(folder.resolve("local"), Configura.builder().build()).skip("rules").build().load();
		IssueAssert.assertNone(local.getIssues());
		assertEquals("Local", local.entries(EN).get("game.menu.title").text());

		IssueAssert.assertReported(FileSource.of(folder, Configura.builder().build()).load().getIssues(), Issue.Kind.SOURCE, null, null);
	}

	@Test
	void doesNotWatchSkippedFolders() throws Exception {
		writeSample(folder);
		write(folder.resolve("rules/chat.yml"), "patterns: []\n");
		CountDownLatch changed = new CountDownLatch(1);

		try (AutoCloseable ignored = FileSource.builder(folder, Configura.builder().build()).skip("rules").build().watch(changed::countDown)) {
			write(folder.resolve("rules/chat.yml"), "patterns: [a]\n");
			assertFalse(changed.await(2, TimeUnit.SECONDS));

			write(folder.resolve("en/game/menu.json"), "{\"title\": \"Changed\"}");
			assertTrue(changed.await(10, TimeUnit.SECONDS));
		}
	}

	@Test
	void aMissingFolderHasNoTranslations() throws IOException {
		Source.Content content = FileSource.of(folder.resolve("absent"), Configura.builder().build()).load();

		assertTrue(content.getLocales().isEmpty());
		assertFalse(Files.exists(folder.resolve("absent")));
	}

	@Test
	void tellsWhenAFileChanges() throws Exception {
		writeSample(folder);
		CountDownLatch changed = new CountDownLatch(1);

		try (AutoCloseable ignored = FileSource.of(folder, Configura.builder().build()).watch(changed::countDown)) {
			write(folder.resolve("en/game/menu.json"), "{\"title\": \"Changed\"}");

			assertTrue(changed.await(10, TimeUnit.SECONDS));
		}
	}

	@Test
	void tellsWhenTheFolderAppears() throws Exception {
		Path late = folder.resolve("languages");
		CountDownLatch changed = new CountDownLatch(1);

		try (AutoCloseable ignored = FileSource.of(late, Configura.builder().build()).watch(changed::countDown)) {
			Files.createDirectories(late);

			assertTrue(changed.await(10, TimeUnit.SECONDS));
		}
	}
}
