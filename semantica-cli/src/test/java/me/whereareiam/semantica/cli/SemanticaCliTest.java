package me.whereareiam.semantica.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.semantica.source.http.Bundle;
import me.whereareiam.semantica.source.http.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SemanticaCliTest {
	@TempDir
	Path folder;

	private final ByteArrayOutputStream out = new ByteArrayOutputStream();
	private final ByteArrayOutputStream err = new ByteArrayOutputStream();

	private int run(Map<String, String> environment, String... arguments) {
		return new SemanticaCli(new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8), environment)
				.run(arguments);
	}

	private String output() {
		return out.toString(StandardCharsets.UTF_8);
	}

	private void write(String path, String text) throws IOException {
		Path file = folder.resolve(path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, text, StandardCharsets.UTF_8);
	}

	private void writeRepository() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "markup": {
					"game": { "format": "adventure" },
					"realm": { "format": "adventure" },
					"realm.vanilla.mode.bedwars": { "format": "adventure", "allow": ["hover"] }
				  },
				  "products": {
					"create": ["game", "realm.create.common"],
					"bedwars": ["game", "realm.vanilla.common", "realm.vanilla.mode.bedwars"],
					"website": ["website"]
				  }
				}
				""");
		write("en/game/menu.json", "{\"title\": \"<gold>Menu</gold>\"}");
		write("en/realm/create/common/join.json", "{\"title\": \"Welcome to Create\"}");
		write("en/realm/vanilla/common/join.json", "{\"title\": \"Welcome to Vanilla\"}");
		write("en/realm/vanilla/mode/bedwars/bed.json", "{\"broken\": \"<hover:show_text:'{team}'>Your bed</hover> is gone, {team}\"}");
		write("en/website/home.json", "{\"title\": \"<gren> is just text here\", \"unit\": \"{count, plural, one {# unit} other {# units}}\"}");
		write("ru/game/menu.json", "{\"title\": \"<gold>Меню</gold>\"}");
		write("all/game/link.json", "{\"menu\": \"{@game.menu.title}!\"}");
		write("ru/website/home.json", "{\"unit\": \"{count, plural, one {# единица} few {# единицы} many {# единиц} other {# единицы}}\"}");
	}

	@Test
	void passesCleanTranslations() throws IOException {
		writeRepository();

		assertEquals(0, run(Map.of(), "check", folder.toString()), output());
		assertTrue(output().contains("ru: 2/6 keys (33%)") && !output().contains("und:"), output());
	}

	@Test
	void failsOnErrorsAndAnnotatesThemOnGitHub() throws IOException {
		writeRepository();
		write("ru/game/menu.json", "{\"title\": \"<click:run_command:/op>Меню</click>\", \"stale\": \"x\"}");
		write("ru/realm/vanilla/mode/bedwars/bed.json", "{\"broken\": \"<hover:show_text:'{team}'>Кровать</hover> {team\"}");
		write("de/other/x.json", "{\"a\": \"b\"}");

		assertEquals(1, run(Map.of("GITHUB_ACTIONS", "true"), "check", folder.toString()));

		String output = output();
		assertTrue(output.contains("error: markup ru game.menu.title"), output);
		assertTrue(output.contains("error: unknown-key ru game.menu.stale"), output);
		assertTrue(output.contains("error: syntax ru realm.vanilla.mode.bedwars.bed.broken"), output);
		assertTrue(output.contains("error: source de other.x.a"), output);
		assertTrue(output.contains("no bundle carries it"), output);
		assertTrue(output.contains("::error file=" + folder.resolve("ru/game/menu.json") + ",title=markup::ru game.menu.title"), output);
	}

	@Test
	void writesItsIssuesAsJson(@TempDir Path outside) throws IOException {
		writeRepository();
		write("ru/website/home.json", "{\"title\": \"Главная\", \"unit\": \"Единицы\"}");
		write("de/website/home.json", "{");
		Path file = outside.resolve("found/issues.json");

		assertEquals(1, run(Map.of(), "check", folder.toString(), "--issues", file.toString()), err::toString);

		JsonNode issues = new ObjectMapper().readTree(file.toFile()).path("issues");
		assertEquals(2, issues.size(), issues::toPrettyString);

		JsonNode unreadable = issues.get(0);
		assertEquals("error", unreadable.path("severity").asText());
		assertEquals("source", unreadable.path("kind").asText());
		assertTrue(unreadable.path("key").isNull(), unreadable::toPrettyString);
		assertEquals("de/website/home.json", unreadable.path("origin").asText());

		JsonNode mismatch = issues.get(1);
		assertEquals("argument-mismatch", mismatch.path("kind").asText());
		assertEquals("website.home.unit", mismatch.path("key").asText());
		assertEquals("ru", mismatch.path("locale").asText());
		assertEquals("ru/website/home.json", mismatch.path("origin").asText());
		assertEquals("Never shows {count}, which the default locale always shows", mismatch.path("detail").asText());
		assertTrue(output().contains("error: argument-mismatch ru website.home.unit"), output());
	}

	@Test
	void writesAnEmptyListWithoutIssues(@TempDir Path outside) throws IOException {
		writeRepository();
		Path file = outside.resolve("issues.json");

		assertEquals(0, run(Map.of(), "check", folder.toString(), "--issues", file.toString()), output());
		assertEquals("{\"issues\":[]}", new ObjectMapper().readTree(file.toFile()).toString());
	}

	@Test
	void refusesToWriteItsIssuesIntoTheTranslations() throws IOException {
		writeRepository();

		assertEquals(2, run(Map.of(), "check", folder.toString(), "--issues", folder.resolve("en/issues.json").toString()));
		assertTrue(err.toString(StandardCharsets.UTF_8).contains("lies inside the translations folder"), err::toString);
		assertFalse(Files.exists(folder.resolve("en/issues.json")));
	}

	@Test
	void refusesAnOptionWithoutItsValue() throws IOException {
		writeRepository();

		assertEquals(2, run(Map.of(), "check", folder.toString(), "--issues"));
		assertTrue(err.toString(StandardCharsets.UTF_8).startsWith("Usage:"), err::toString);
		assertEquals("", output());
	}

	@Test
	void writesBundlesPerProductAndAManifest() throws IOException {
		writeRepository();
		Path output = folder.resolve("../bundles").normalize();

		assertEquals(0, run(Map.of(), "bundle", folder.toString(), output.toString(), "--revision", "abc"), output());

		Manifest manifest = Manifest.read(Files.readAllBytes(output.resolve("manifest.json")));
		assertEquals("abc", manifest.getRevision());
		assertEquals(Locale.ENGLISH, manifest.getDefaultLocale());

		Map<String, String> bedwars = Bundle.read(Files.readAllBytes(output.resolve("bedwars/en.json")));
		assertEquals(Bundle.hash(Files.readAllBytes(output.resolve("bedwars/en.json"))), manifest.bundles("bedwars").get(Locale.ENGLISH));
		assertEquals(Set.of("game.menu.title", "realm.vanilla.common.join.title", "realm.vanilla.mode.bedwars.bed.broken"), bedwars.keySet());

		Map<String, String> create = Bundle.read(Files.readAllBytes(output.resolve("create/en.json")));
		assertEquals(Set.of("game.menu.title", "realm.create.common.join.title"), create.keySet());

		assertEquals(Map.of("game.menu.title", "<gold>Меню</gold>"), Bundle.read(Files.readAllBytes(output.resolve("create/ru.json"))));
		assertTrue(Files.exists(output.resolve("website/ru.json")));
		assertEquals(Map.of("game.link.menu", "{@game.menu.title}!"), Bundle.read(Files.readAllBytes(output.resolve("bedwars/und.json"))));
		assertFalse(Files.exists(output.resolve("bedwars/de.json")));
	}

	@Test
	void refusesToReplaceAFolderThatHoldsOtherFiles() throws IOException {
		writeRepository();

		Path outside = folder.resolveSibling(folder.getFileName() + "-notes");
		Files.createDirectories(outside);
		Files.writeString(outside.resolve("notes.txt"), "keep");

		assertEquals(2, run(Map.of(), "bundle", folder.toString(), outside.toString()));
		assertTrue(Files.exists(outside.resolve("notes.txt")));
	}

	@Test
	void requiresAnOutputOutsideTheTranslations() throws IOException {
		writeRepository();

		assertEquals(2, run(Map.of(), "bundle", folder.toString()));
		assertEquals(2, run(Map.of(), "bundle", folder.toString(), folder.resolve("bundles").toString()));
		assertTrue(err.toString(StandardCharsets.UTF_8).contains("lies inside the translations folder"), err::toString);
		assertFalse(Files.exists(folder.resolve("bundles")));
		assertEquals(0, run(Map.of(), "check", folder.toString()), output());
	}

	@Test
	void checksTextsForMinecraftsLangFiles() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "markup": { "item": { "format": "minecraft" } },
				  "products": { "launcher": ["item"] }
				}
				""");
		write("en/item/minecraft.json", """
				{"potion": "Potion", "potion.effect.water": "Water Bottle", "drink": "Don't drink %s", "name": "Hello, {name}"}
				""");
		write("ru/item/minecraft.json", "{\"potion\": \"Зелье\", \"drink\": \"Не пей %d\"}");

		assertEquals(1, run(Map.of(), "check", folder.toString()));

		String output = output();
		assertTrue(output.contains("error: markup en item.minecraft.name"), output);
		assertTrue(output.contains("error: markup ru item.minecraft.drink"), output);
		assertTrue(output.contains("%d is no format specifier Minecraft fills"), output);
		assertTrue(output.contains("Uses other format specifiers than en; lacks [%1$s]"), output);
		assertFalse(output.contains("item.minecraft.potion"), output);
	}

	@Test
	void refusesTagGroupsForMinecraftTexts() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "markup": { "item": { "format": "minecraft", "allow": ["hover"] } },
				  "products": { "launcher": ["item"] }
				}
				""");

		assertEquals(2, run(Map.of(), "check", folder.toString()));
		assertTrue(err.toString(StandardCharsets.UTF_8).contains("Markup of 'item' allows tag groups, but minecraft texts have no tags"), err::toString);
	}

	@Test
	void refusesColoursWhereOnlyStylesAreAllowed() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "markup": { "game": { "format": "adventure", "tags": "styles" } },
				  "products": { "intercept": ["game"] }
				}
				""");
		write("en/game/guild.json", """
				{ "joined": "You joined <name>{guild}</name>.", "left": "You left <aqua>{guild}</aqua>." }
				""");

		assertEquals(1, run(Map.of(), "check", folder.toString()));
		String output = out.toString(StandardCharsets.UTF_8);
		assertTrue(output.contains("The tag <aqua> is not allowed here"), output);
		assertFalse(output.contains("game.guild.joined"), output);
	}

	@Test
	void refusesTouchingColoursWhereOnlyStylesAreAllowed() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "markup": {
				    "game": { "format": "adventure", "tags": "styles" },
				    "chat": { "format": "adventure" }
				  },
				  "products": { "intercept": ["game", "chat"] }
				}
				""");
		write("en/game.json", "{ \"made\": \"The claim <name>{name}</name> is <good>yours now</good>.\" }");
		write("en/chat.json", "{ \"made\": \"<name>{name}</name> <good>made</good>\" }");
		write("ru/game.json", "{ \"made\": \"Участок <name>{name}</name> <good>теперь ваш</good>.\" }");

		assertEquals(1, run(Map.of(), "check", folder.toString()));
		String output = out.toString(StandardCharsets.UTF_8);
		assertTrue(output.contains("<name>{name}</name> touches <good>теперь ваш</good>; put a plain word between them"), output);
		assertTrue(output.contains("1 errors"), output);
	}

	@Test
	void writesThePaletteIntoTheManifestAndRefusesAnUnknownStyle() throws IOException {
		String settings = """
				{
				  "defaultLocale": "en",
				  "palette": { "%s": "#F38A26" },
				  "products": { "intercept": ["game"] }
				}
				""";
		write("en/game/guild.json", "{ \"joined\": \"You joined {guild}.\" }");
		write("semantica.json", settings.formatted("topic"));
		Path output = folder.resolve("../palette-bundles").normalize();

		assertEquals(0, run(Map.of(), "bundle", folder.toString(), output.toString()), output());
		assertEquals(Map.of("topic", "#F38A26"), Manifest.read(Files.readAllBytes(output.resolve("manifest.json"))).getPalette());

		write("semantica.json", settings.formatted("tpoic"));
		assertEquals(2, run(Map.of(), "check", folder.toString()));
		assertTrue(err.toString(StandardCharsets.UTF_8).contains("In palette: 'tpoic' is no style"), err::toString);
	}

	@Test
	void readsGroupingFoldersFromTheSettings() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "grouping": ["web"],
				  "products": { "website": ["website", "common"] }
				}
				""");
		write("en/web/website/community/forum.json", "{\"title\": \"Forum\"}");
		write("en/web/common.json", "{\"save\": \"Save\"}");
		write("ru/web/website/community/forum.json", "{\"title\": \"Форум\"}");
		Path output = folder.resolve("../grouped").normalize();

		assertEquals(0, run(Map.of(), "bundle", folder.toString(), output.toString()), output());
		assertEquals(Set.of("website.community.forum.title", "common.save"), Bundle.read(Files.readAllBytes(output.resolve("website/en.json"))).keySet());
		assertEquals(Map.of("website.community.forum.title", "Форум"), Bundle.read(Files.readAllBytes(output.resolve("website/ru.json"))));
	}

	@Test
	void bundlesWholeMinecraftKeysFromFilesBelowAGroupedFolder() throws IOException {
		write("semantica.json", """
				{
				  "defaultLocale": "en",
				  "grouping": ["game/client/**"],
				  "markup": { "game.client": { "format": "minecraft" } },
				  "products": { "client": ["game.client"] }
				}
				""");
		write("en/game/client/items/blocks.json", """
				{
				  "block.create.cogwheel": "Cogwheel",
				  "itemGroup.create.base": "Create",
				  "item.create.netherite_diving_boots": "Netherite Diving Boots",
				  "item.create.netherite_diving_boots.tooltip": "Diving boots that resist lava"
				}
				""");
		write("en/game/client/interface/guides.json", "{\"create.ponder.belt.header\": \"Connecting %s shafts\"}");
		write("ru/game/client/items/blocks.json", "{\"block.create.cogwheel\": \"Шестерня\"}");
		Path output = folder.resolve("../client").normalize();

		assertEquals(0, run(Map.of(), "check", folder.toString()), err::toString);
		assertEquals(0, run(Map.of(), "bundle", folder.toString(), output.toString()), output());
		assertEquals(Set.of(
				"game.client.block.create.cogwheel",
				"game.client.itemGroup.create.base",
				"game.client.item.create.netherite_diving_boots",
				"game.client.item.create.netherite_diving_boots.tooltip",
				"game.client.create.ponder.belt.header"), Bundle.read(Files.readAllBytes(output.resolve("client/en.json"))).keySet());
		assertEquals(Map.of("game.client.block.create.cogwheel", "Шестерня"), Bundle.read(Files.readAllBytes(output.resolve("client/ru.json"))));
	}

	@Test
	void refusesAGroupingThatIsNoFolderPath() throws IOException {
		write("semantica.json", "{\"defaultLocale\": \"en\", \"grouping\": [\"web/\"], \"products\": {\"website\": [\"website\"]}}");
		assertEquals(2, run(Map.of(), "check", folder.toString()));
		assertTrue(err.toString(StandardCharsets.UTF_8).contains("In grouping: 'web/' is no folder path"), err::toString);

		write("semantica.json", "{\"defaultLocale\": \"en\", \"grouping\": [3], \"products\": {\"website\": [\"website\"]}}");
		assertEquals(2, run(Map.of(), "check", folder.toString()));

		write("semantica.json", "{\"defaultLocale\": \"en\", \"grouping\": \"web\", \"products\": {\"website\": [\"website\"]}}");
		assertEquals(2, run(Map.of(), "check", folder.toString()));
	}

	@Test
	void explainsBrokenSettings() throws IOException {
		write("semantica.json", "{\"defaultLocale\": \"en\", \"products\": {\"bedwars\": [\"realm..vanilla\"]}}");

		assertEquals(2, run(Map.of(), "check", folder.toString()));
		assertTrue(err.toString(StandardCharsets.UTF_8).contains("In product 'bedwars': 'realm..vanilla' is no key prefix"), err::toString);
	}
}
