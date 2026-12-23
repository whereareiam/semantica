package me.whereareiam.semantica.source.file;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.source.Source;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Turns the files of a translations folder into content: a folder or a file per locale, and the path of a file inside
 * a locale folder as the prefix of its keys.
 */
final class TranslationFiles {
	private static final String[] TREE_EXTENSIONS = {".json", ".yml", ".yaml"};

	/**
	 * Every extension a translations folder is read in, with its dot.
	 */
	static final List<String> EXTENSIONS = List.of(".json", ".yml", ".yaml", ".properties");

	private final String sourceName;
	private final String keyPrefix;
	private final Set<String> grouping;
	private final Function<InputStream, JsonNode> treeReader;
	private final Source.Content.Builder content = Source.Content.builder();
	private final Map<Locale, Map<String, String>> origins = new HashMap<>();

	/**
	 * @param sourceName the source's name, for issues
	 * @param keyPrefix  segments put before every key, or empty for none
	 * @param grouping   folder paths inside a locale folder that add no key segment; one ending in {@code /**}
	 *                   groups everything below its folder, file names included
	 * @param treeReader reads JSON and YAML files
	 */
	TranslationFiles(String sourceName, String keyPrefix, Set<String> grouping, Function<InputStream, JsonNode> treeReader) {
		this.sourceName = sourceName;
		this.keyPrefix = keyPrefix;
		this.grouping = grouping;
		this.treeReader = treeReader;
	}

	/**
	 * Returns the locale a top folder stands for, or reports it.
	 *
	 * @param folder the folder's name
	 * @return the locale, or {@code null} when the folder is no locale
	 */
	Locale locale(String folder) {
		Locale locale = parse(folder);
		if (locale != null) return locale;

		issue(null, null, folder, "'" + folder + "' is no locale; name locale folders by language tag, such as en or pt-BR");
		return null;
	}

	/**
	 * Reads a file beside the locale folders when it is a locale's own, named by its language tag, such as
	 * {@code en-US.yml}: its keys are whole. Any other file there belongs to whoever put it there and is left alone;
	 * a tag written with underscores is reported, since its texts would silently be missing.
	 *
	 * @param rootName the name that stands for the root locale
	 * @param file     the file's name
	 * @param origin   where it is, for issues
	 * @param stream   opens the file
	 */
	void readLocaleFile(String rootName, String file, String origin, StreamOpener stream) {
		String name = localeFileName(file);
		if (name == null) return;

		Locale locale = name.equals(rootName) ? Locale.ROOT : parse(name);
		if (locale != null) {
			read(locale, keyPrefix, extension(file.toLowerCase(Locale.ROOT)), origin, stream);
			return;
		}

		Locale meant = parse(name.replace('_', '-'));
		if (meant != null)
			issue(null, null, origin, "'" + name + "' is no locale; name the file by language tag, " + meant.toLanguageTag());
	}

	/**
	 * Tells whether a file beside the locale folders is a locale's own.
	 *
	 * @param rootName the name that stands for the root locale
	 * @param file     the file's name
	 * @return whether its name is a language tag, or the root locale's, and its type is read
	 */
	static boolean isLocaleFile(String rootName, String file) {
		String name = localeFileName(file);
		return name != null && (name.equals(rootName) || parse(name) != null);
	}

	/**
	 * Returns what a file beside the locale folders is named, without its extension.
	 *
	 * @param file the file's name
	 * @return the name, or {@code null} when no translations are read from its type
	 */
	static String localeFileName(String file) {
		String extension = extension(file.toLowerCase(Locale.ROOT));
		return extension == null ? null : file.substring(0, file.length() - extension.length());
	}

	/**
	 * Reads one file of a locale folder.
	 *
	 * @param locale   the locale of its folder
	 * @param relative its path inside the locale folder, with {@code /} between folders
	 * @param origin   where it is, for issues
	 * @param stream   opens the file
	 */
	void read(Locale locale, String relative, String origin, StreamOpener stream) {
		String lower = relative.toLowerCase(Locale.ROOT);
		String extension = extension(lower);
		if (extension == null) {
			issue(null, locale, origin, "Unsupported file; use .json, .yml, .yaml or .properties");
			return;
		}

		String segments = segments(relative.substring(0, relative.length() - extension.length()));
		read(locale, segments.isEmpty() ? keyPrefix : key(keyPrefix, segments), extension, origin, stream);
	}

	Source.Content build() {
		return content.build();
	}

	private void read(Locale locale, String prefix, String extension, String origin, StreamOpener stream) {
		try (InputStream input = stream.open()) {
			if (extension.equals(".properties")) {
				properties(locale, prefix, origin, input);
				return;
			}

			JsonNode node = treeReader.apply(input);
			if (prefix.equals(keyPrefix) && node != null && !node.isObject() && !node.isNull() && !node.isMissingNode()) {
				issue(null, locale, origin, "Its path adds no key segment, so it holds an object of messages by key");
				return;
			}
			tree(locale, prefix, origin, node);
		} catch (IOException | RuntimeException exception) {
			issue(null, locale, origin, "Cannot read: " + message(exception));
		}
	}

	private static Locale parse(String tag) {
		Locale locale = Locale.forLanguageTag(tag);
		boolean valid = !locale.getLanguage().isEmpty()
				&& locale.getLanguage().length() <= 3
				&& locale.toLanguageTag().equalsIgnoreCase(tag);

		return valid ? locale : null;
	}

	private void properties(Locale locale, String prefix, String origin, InputStream input) throws IOException {
		Properties properties = new Properties();
		properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));

		new TreeMap<>(properties).forEach((key, value) -> put(locale, key(prefix, key.toString()), value.toString(), origin));
	}

	private void tree(Locale locale, String prefix, String origin, JsonNode node) {
		if (node == null || node.isNull() || node.isMissingNode()) return;

		if (node.isObject()) {
			for (Map.Entry<String, JsonNode> field : node.properties())
				tree(locale, key(prefix, field.getKey()), origin, field.getValue());
			return;
		}

		if (node.isArray()) {
			StringBuilder lines = new StringBuilder();
			for (JsonNode line : node) {
				if (!line.isTextual()) {
					issue(prefix, locale, origin, "A list holds lines of text only");
					return;
				}
				if (!lines.isEmpty()) lines.append('\n');
				lines.append(line.textValue());
			}
			put(locale, prefix, lines.toString(), origin);
			return;
		}

		if (!node.isTextual()) {
			issue(prefix, locale, origin, "A message is text; write it in quotes");
			return;
		}

		put(locale, prefix, node.textValue(), origin);
	}

	private void put(Locale locale, String key, String text, String origin) {
		String previous = origins.computeIfAbsent(locale, ignored -> new HashMap<>()).put(key, origin);
		if (previous != null)
			issue(key, locale, origin, "Also written in " + previous + "; this one is used");

		content.put(locale, key, text, origin);
	}

	private void issue(String key, Locale locale, String origin, String detail) {
		content.issue(new Issue(Issue.Kind.SOURCE, key, locale, sourceName, origin, detail));
	}

	/**
	 * The key segments a file's path adds: every folder and the file's own name, except a grouping folder, and
	 * except everything below a folder grouped with {@code /**}.
	 */
	private String segments(String path) {
		String[] parts = path.split("/");
		StringBuilder folder = new StringBuilder();
		StringBuilder segments = new StringBuilder();

		for (int index = 0; index < parts.length; index++) {
			if (index > 0) {
				if (grouping.contains(folder + "/**")) break;
				folder.append('/');
			}
			folder.append(parts[index]);
			if (index < parts.length - 1 && grouping.contains(folder.toString())) continue;

			if (!segments.isEmpty()) segments.append('.');
			segments.append(parts[index]);
		}

		return segments.toString();
	}

	private static String key(String prefix, String segment) {
		return prefix.isEmpty() ? segment : prefix + "." + segment;
	}

	private static String extension(String lower) {
		if (lower.endsWith(".properties")) return ".properties";
		for (String extension : TREE_EXTENSIONS) if (lower.endsWith(extension)) return extension;

		return null;
	}

	private static String message(Throwable exception) {
		Throwable cause = exception;
		while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();

		return cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
	}

	@FunctionalInterface
	interface StreamOpener {
		InputStream open() throws IOException;
	}
}
