package me.whereareiam.semantica.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.configura.Configura;
import me.whereareiam.semantica.KeyPrefix;
import me.whereareiam.semantica.format.adventure.Palette;
import me.whereareiam.semantica.format.adventure.TagPolicy;
import me.whereareiam.semantica.source.file.FileSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The settings of a translations repository, {@code semantica.json} at its root.
 *
 * <pre>{@code
 * {
 *   "defaultLocale": "en",
 *   "palette": { "topic": "#F38A26", "heading": "#F38A26 bold" },
 *   "grouping": ["web", "game/client/**"],
 *   "markup": {
 *     "game":  { "format": "adventure", "allow": ["hover"] },
 *     "realm": { "format": "adventure", "tags": "styles" },
 *     "item":  { "format": "minecraft" }
 *   },
 *   "products": {
 *     "create":  ["game", "realm.create.common"],
 *     "bedwars": ["game", "realm.vanilla.common", "realm.vanilla.mode.bedwars"],
 *     "website": ["website"]
 *   }
 * }
 * }</pre>
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class RepositorySettings {
	static final String FILE = "semantica.json";

	private final Locale defaultLocale;
	private final Map<String, String> palette;
	private final List<String> grouping;
	private final List<Markup> markup;
	private final Map<String, List<KeyPrefix>> products;

	static RepositorySettings read(Path folder) throws IOException {
		Path file = folder.resolve(FILE);
		if (!Files.isRegularFile(file)) throw new SettingsException(file + " is missing");

		JsonNode root = new ObjectMapper().readTree(file.toFile());
		String defaultLocale = root.path("defaultLocale").asText("");
		if (defaultLocale.isBlank()) throw new SettingsException(FILE + " needs a defaultLocale, such as \"en\"");

		List<Markup> markup = new ArrayList<>();
		for (Map.Entry<String, JsonNode> entry : root.path("markup").properties())
			markup.add(markup(prefix(entry.getKey(), "markup"), entry.getValue()));
		markup.sort(Comparator.comparingInt((Markup each) -> each.prefix().depth()).reversed());

		Map<String, List<KeyPrefix>> products = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> entry : root.path("products").properties()) {
			List<KeyPrefix> prefixes = new ArrayList<>();
			for (JsonNode prefix : entry.getValue()) prefixes.add(prefix(prefix.asText(), "product '" + entry.getKey() + "'"));
			if (prefixes.isEmpty()) throw new SettingsException("Product '" + entry.getKey() + "' lists no key prefixes");

			products.put(entry.getKey(), List.copyOf(prefixes));
		}
		if (products.isEmpty()) throw new SettingsException(FILE + " lists no products");

		return new RepositorySettings(Locale.forLanguageTag(defaultLocale), palette(root.path("palette")), grouping(root.path("grouping")), List.copyOf(markup), products);
	}

	/**
	 * Returns the markup of a key: that of the longest prefix that matches it.
	 *
	 * @param key the key
	 * @return the markup, or empty when the key's texts are plain
	 */
	Optional<Markup> markup(String key) {
		return markup.stream().filter(each -> each.prefix().matches(key)).findFirst();
	}

	/**
	 * Tells whether a product's bundle carries a key.
	 *
	 * @param key the key
	 * @return whether any product names a prefix of it
	 */
	boolean shipped(String key) {
		return products.values().stream().flatMap(List::stream).anyMatch(prefix -> prefix.matches(key));
	}

	private static KeyPrefix prefix(String value, String where) {
		try {
			return KeyPrefix.of(value);
		} catch (IllegalArgumentException exception) {
			throw new SettingsException("In " + where + ": " + exception.getMessage());
		}
	}

	private static Map<String, String> palette(JsonNode node) {
		Map<String, String> palette = new LinkedHashMap<>();
		node.properties().forEach(look -> palette.put(look.getKey(), look.getValue().asText()));

		try {
			Palette.defaults().with(palette);
		} catch (IllegalArgumentException exception) {
			throw new SettingsException("In palette: " + exception.getMessage());
		}

		return palette;
	}

	private static List<String> grouping(JsonNode node) {
		if (node.isMissingNode()) return List.of();
		if (!node.isArray()) throw new SettingsException("grouping lists folder paths, such as [\"web\"]");

		FileSource.Builder check = FileSource.builder(Path.of("."), Configura.builder().build());
		List<String> folders = new ArrayList<>();
		for (JsonNode folder : node) {
			if (!folder.isTextual()) throw new SettingsException("In grouping: " + folder + " is no folder path");
			try {
				check.grouping(folder.textValue());
			} catch (IllegalArgumentException exception) {
				throw new SettingsException("In grouping: " + exception.getMessage());
			}
			folders.add(folder.textValue());
		}

		return List.copyOf(folders);
	}

	private static Markup markup(KeyPrefix prefix, JsonNode node) {
		String format = node.path("format").asText("");
		return switch (format) {
			case "adventure" -> new Markup.Adventure(prefix, policy(prefix, node), node.path("tags").asText().equals("styles"));
			case "minecraft" -> withoutTags(node, new Markup.Minecraft(prefix));
			case "minecraft-icu" -> withoutTags(node, new Markup.MinecraftIcu(prefix));
			default -> throw new SettingsException("Markup of '" + prefix + "' names the unknown format '" + format
					+ "'; use adventure, minecraft or minecraft-icu");
		};
	}

	private static TagPolicy policy(KeyPrefix prefix, JsonNode node) {
		TagPolicy policy = switch (node.path("tags").asText("all")) {
			case "all" -> TagPolicy.defaults();
			case "styles" -> TagPolicy.styles();
			default -> throw new SettingsException("Markup of '" + prefix + "' has the unknown tags '" + node.path("tags").asText()
					+ "'; use all or styles");
		};
		for (JsonNode group : node.path("allow")) {
			try {
				policy = policy.allow(TagPolicy.Group.valueOf(group.asText().toUpperCase(Locale.ROOT).replace('-', '_')));
			} catch (IllegalArgumentException exception) {
				throw new SettingsException("Markup of '" + prefix + "' allows the unknown tag group '" + group.asText() + "'");
			}
		}

		return policy;
	}

	private static Markup withoutTags(JsonNode node, Markup markup) {
		if (node.has("allow"))
			throw new SettingsException("Markup of '" + markup.prefix() + "' allows tag groups, but minecraft texts have no tags; remove allow");
		if (node.has("tags"))
			throw new SettingsException("Markup of '" + markup.prefix() + "' names tags, but minecraft texts have none; remove tags");

		return markup;
	}

	/**
	 * The text format of the keys below a prefix.
	 */
	sealed interface Markup {
		/**
		 * Returns the prefix of the keys this markup applies to.
		 *
		 * @return the prefix
		 */
		KeyPrefix prefix();

		/**
		 * MiniMessage, shown through Adventure.
		 *
		 * @param prefix the prefix
		 * @param policy the MiniMessage tags its texts may use
		 * @param styled whether its texts mark words with named styles only, with plain words between them
		 */
		record Adventure(KeyPrefix prefix, TagPolicy policy, boolean styled) implements Markup {
		}

		/**
		 * Plain sentences a launcher writes into Minecraft's {@code lang/<locale>.json}, with {@code %s} or
		 * {@code %1$s} for values.
		 *
		 * @param prefix the prefix
		 */
		record Minecraft(KeyPrefix prefix) implements Markup {
		}

		/**
		 * Texts a launcher writes into Minecraft's {@code lang/<locale>.json} for a mod that fills them with
		 * Semantica, with {@code {name}} for values, plurals and selects.
		 *
		 * @param prefix the prefix
		 */
		record MinecraftIcu(KeyPrefix prefix) implements Markup {
		}
	}

	/**
	 * Thrown when {@code semantica.json} is wrong.
	 */
	static final class SettingsException extends RuntimeException {
		SettingsException(String message) {
			super(message);
		}
	}
}
