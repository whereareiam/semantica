package me.whereareiam.semantica.source.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.Optional;

/**
 * The texts of one locale from several files, as the one tree a file of the whole locale holds.
 */
final class LocaleTexts {
	private final ObjectNode tree = JsonNodeFactory.instance.objectNode();

	/**
	 * Adds what a file holds.
	 *
	 * @param path  the file's path inside the locale folder, without its extension, or empty when its keys are whole
	 * @param texts what the file holds
	 */
	void add(@NotNull String path, @NotNull JsonNode texts) {
		if (path.isEmpty()) {
			if (texts instanceof ObjectNode whole) merge(tree, whole);
			return;
		}

		ObjectNode file = JsonNodeFactory.instance.objectNode();
		String[] segments = path.split("/");
		ObjectNode parent = file;
		for (int index = 0; index < segments.length - 1; index++) parent = parent.putObject(segments[index]);
		parent.set(segments[segments.length - 1], texts);

		merge(tree, file);
	}

	/**
	 * Returns the texts below a key prefix, by what is left of their keys.
	 *
	 * @param prefix whole key segments, separated by dots
	 * @return the texts, empty when no key starts with the prefix
	 */
	@NotNull Optional<JsonNode> below(@NotNull String prefix) {
		JsonNode node = tree;
		for (String segment : prefix.split("\\.")) node = node.path(segment);

		return node.isObject() ? Optional.of(node) : Optional.empty();
	}

	private static void merge(ObjectNode into, ObjectNode from) {
		for (Map.Entry<String, JsonNode> field : from.properties()) {
			if (into.get(field.getKey()) instanceof ObjectNode present && field.getValue() instanceof ObjectNode added) {
				merge(present, added);
				continue;
			}

			into.set(field.getKey(), field.getValue());
		}
	}
}
