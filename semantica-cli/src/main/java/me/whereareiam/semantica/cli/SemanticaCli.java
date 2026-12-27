package me.whereareiam.semantica.cli;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.semantica.KeyPrefix;
import me.whereareiam.semantica.catalog.Catalog;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.source.http.Bundle;
import me.whereareiam.semantica.source.http.Manifest;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The command a translations repository's CI runs.
 *
 * <pre>
 * java -jar semantica-cli-all.jar check  [folder] [--issues file]
 * java -jar semantica-cli-all.jar bundle folder output [--revision value]
 * </pre>
 *
 * <p>{@code check} loads the folder as Semantica would, prints every issue, and fails when an issue is an error;
 * the folder defaults to the current folder. {@code --issues} also writes every issue to a file as JSON, an empty list
 * when there is none. {@code bundle} checks first, then writes {@code <output>/<product>/<locale>.json} for each
 * product of {@code semantica.json} and {@code <output>/manifest.json}; both its folders are required. The file and the
 * output must lie outside the translations, where the next {@code check} may take them for translations.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class SemanticaCli {
	private static final String USAGE = """
			Usage:
			  semantica check  [folder] [--issues file]
			  semantica bundle folder output [--revision value]
			""";
	private static final Set<String> OPTIONS = Set.of("--issues", "--revision");

	private final PrintStream out;
	private final PrintStream err;
	private final Map<String, String> environment;

	/**
	 * Runs a command and exits with its status: 0 when it succeeded, 1 when translations have errors, 2 when it
	 * was used wrongly.
	 *
	 * @param arguments the command and its arguments
	 */
	public static void main(String[] arguments) {
		System.exit(new SemanticaCli(System.out, System.err, System.getenv()).run(arguments));
	}

	int run(String[] arguments) {
		List<String> positional = new ArrayList<>();
		Map<String, String> options = new HashMap<>();
		for (int index = 0; index < arguments.length; index++) {
			if (OPTIONS.contains(arguments[index]) && index + 1 < arguments.length) options.put(arguments[index], arguments[++index]);
			else positional.add(arguments[index]);
		}

		boolean valueMissing = positional.stream().anyMatch(OPTIONS::contains);
		if (positional.isEmpty() || valueMissing) {
			err.print(USAGE);
			return 2;
		}

		Path folder = Path.of(positional.size() > 1 ? positional.get(1) : ".");
		try {
			RepositorySettings settings = RepositorySettings.read(folder);
			return switch (positional.getFirst()) {
				case "check" -> check(folder, settings, options.get("--issues"));
				case "bundle" -> bundle(positional, folder, settings, options.get("--revision"));
				default -> {
					err.print(USAGE);
					yield 2;
				}
			};
		} catch (RepositorySettings.SettingsException exception) {
			err.println("error: " + exception.getMessage());
			return 2;
		} catch (IOException exception) {
			err.println("error: " + exception.getMessage());
			return 2;
		}
	}

	private int check(Path folder, RepositorySettings settings, String issues) throws IOException {
		Path file = issues != null ? Path.of(issues) : null;
		if (file != null && liesInside(folder, file)) return 2;

		TranslationsCheck.Result result = report(folder, settings);
		if (file != null) {
			Files.createDirectories(file.toAbsolutePath().getParent());
			Files.write(file, IssueReport.write(result.issues()));
		}

		return result.failed() ? 1 : 0;
	}

	private int bundle(List<String> positional, Path folder, RepositorySettings settings, String revision) throws IOException {
		if (positional.size() < 3) {
			err.print(USAGE);
			return 2;
		}

		Path output = Path.of(positional.get(2));
		if (liesInside(folder, output)) return 2;

		return bundle(folder, settings, output, revision);
	}

	private boolean liesInside(Path folder, Path written) {
		if (!written.toAbsolutePath().normalize().startsWith(folder.toAbsolutePath().normalize())) return false;

		err.println("error: " + written + " lies inside the translations folder " + folder
				+ ", where the next check may take it for translations; choose a place outside it");
		return true;
	}

	private TranslationsCheck.Result report(Path folder, RepositorySettings settings) {
		TranslationsCheck.Result result = new TranslationsCheck(folder, settings).run();
		boolean annotate = "true".equals(environment.get("GITHUB_ACTIONS"));

		for (Issue issue : result.issues()) {
			String severity = IssueReport.severity(issue);
			out.println(severity + ": " + issue);
			if (annotate) out.println(annotation(severity, folder, issue));
		}

		coverage(result.catalog(), settings.getDefaultLocale());

		long errors = result.issues().stream().filter(issue -> issue.getKind().getSeverity() == Issue.Severity.ERROR).count();
		long warnings = result.issues().size() - errors;
		out.println(errors == 0 ? "Translations are fine (" + warnings + " warnings)." : errors + " errors, " + warnings + " warnings.");

		return result;
	}

	private void coverage(Catalog catalog, Locale defaultLocale) {
		int total = catalog.keys(defaultLocale).size();
		if (total == 0) return;

		Map<String, Integer> byLocale = new TreeMap<>();
		for (Locale locale : catalog.getLocales()) {
			if (locale.equals(defaultLocale) || locale.equals(Locale.ROOT)) continue;
			int translated = (int) catalog.keys(locale).stream().filter(catalog.keys(defaultLocale)::contains).count();
			byLocale.put(locale.toLanguageTag(), translated);
		}

		byLocale.forEach((locale, translated) ->
				out.println(locale + ": " + translated + "/" + total + " keys (" + (100 * translated / total) + "%)"));
	}

	private int bundle(Path folder, RepositorySettings settings, Path output, String revision) throws IOException {
		TranslationsCheck.Result result = report(folder, settings);
		if (result.failed()) {
			err.println("error: not writing bundles while translations have errors");
			return 1;
		}

		if (!isEmptyOrBundles(output)) {
			err.println("error: " + output + " holds files other than bundles; choose an empty folder");
			return 2;
		}
		delete(output);

		Map<String, Map<Locale, String>> hashes = new LinkedHashMap<>();
		for (Map.Entry<String, List<KeyPrefix>> product : settings.getProducts().entrySet()) {
			Map<Locale, String> byLocale = new LinkedHashMap<>();
			for (Locale locale : result.catalog().getLocales()) {
				Map<String, String> messages = new TreeMap<>();
				result.catalog().entries(locale).values().forEach(entry -> {
					if (product.getValue().stream().anyMatch(prefix -> prefix.matches(entry.key())))
						messages.put(entry.key(), entry.source());
				});
				if (messages.isEmpty()) continue;

				byte[] bytes = Bundle.write(messages);
				Path target = output.resolve(Manifest.path(product.getKey(), locale));
				Files.createDirectories(target.getParent());
				Files.write(target, bytes);
				byLocale.put(locale, Bundle.hash(bytes));
			}
			hashes.put(product.getKey(), byLocale);
		}

		String resolved = revision != null ? revision : environment.getOrDefault("GITHUB_SHA", contentRevision(hashes));
		Files.createDirectories(output);
		Files.write(output.resolve("manifest.json"), new Manifest(resolved, settings.getDefaultLocale(), settings.getPalette(), hashes).write());

		out.println("Wrote bundles of " + hashes.size() + " products to " + output + " (revision " + resolved + ").");
		return 0;
	}

	private static String contentRevision(Map<String, Map<Locale, String>> hashes) {
		StringBuilder all = new StringBuilder();
		new TreeMap<>(hashes).forEach((product, byLocale) -> byLocale.forEach((locale, hash) ->
				all.append(product).append('/').append(locale.toLanguageTag()).append('=').append(hash).append('\n')));

		return Bundle.hash(all.toString().getBytes(StandardCharsets.UTF_8)).substring(0, 12);
	}

	private static String annotation(String severity, Path folder, Issue issue) {
		StringBuilder line = new StringBuilder("::").append(severity).append(' ');
		if (issue.getOrigin() != null) line.append("file=").append(folder.resolve(issue.getOrigin()).normalize()).append(',');
		line.append("title=").append(issue.getKind().getId()).append("::");

		String message = (issue.getLocale() != null ? issue.getLocale().toLanguageTag() + " " : "")
				+ (issue.getKey() != null ? issue.getKey() + ": " : "")
				+ issue.getDetail();
		line.append(message.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A"));

		return line.toString();
	}

	private static boolean isEmptyOrBundles(Path output) throws IOException {
		if (!Files.exists(output)) return true;
		if (Files.exists(output.resolve("manifest.json"))) return true;

		try (Stream<Path> children = Files.list(output)) {
			return children.findAny().isEmpty();
		}
	}

	private static void delete(Path path) throws IOException {
		if (!Files.exists(path)) return;

		try (Stream<Path> walk = Files.walk(path)) {
			for (Path each : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(each);
		}
	}
}
