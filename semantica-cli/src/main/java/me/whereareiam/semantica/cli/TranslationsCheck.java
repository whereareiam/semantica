package me.whereareiam.semantica.cli;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.configura.Configura;
import me.whereareiam.semantica.catalog.Catalog;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.format.adventure.ColorCheck;
import me.whereareiam.semantica.format.adventure.v5.AdventureRenderer;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.source.file.FileSource;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Loads a translations repository the way Semantica loads translations, with the markup checks its key prefixes name.
 * MiniMessage is judged by the tags of Adventure 5, the newest; texts for Minecraft's lang files by {@link MinecraftCheck}, or by
 * {@link MinecraftIcuCheck} where a mod fills them.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class TranslationsCheck {
	private final Path folder;
	private final RepositorySettings settings;

	Result run() {
		Semantica.Builder builder = Semantica.builder()
				.syntax(new IcuSyntax())
				.defaultLocale(settings.getDefaultLocale())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(FileSource.builder(folder, Configura.builder().build())
						.grouping(settings.getGrouping().toArray(String[]::new))
						.build()));

		for (RepositorySettings.Markup markup : settings.getMarkup()) {
			Predicate<String> keys = key -> settings.markup(key).filter(markup::equals).isPresent();
			builder.check(switch (markup) {
				case RepositorySettings.Markup.Adventure adventure -> AdventureRenderer.of(adventure.policy()).check(keys);
				case RepositorySettings.Markup.Minecraft ignored -> new MinecraftCheck(keys);
				case RepositorySettings.Markup.MinecraftIcu ignored -> new MinecraftIcuCheck(keys);
			});
			if (markup instanceof RepositorySettings.Markup.Adventure adventure && adventure.styled())
				builder.check(new ColorCheck(keys));
		}

		try (Semantica semantica = builder.build()) {
			Catalog catalog = semantica.getCatalog();
			List<Issue> issues = new ArrayList<>(catalog.getIssues());

			for (Locale locale : catalog.getLocales()) {
				for (Catalog.Entry entry : catalog.entries(locale).values()) {
					if (settings.shipped(entry.key())) continue;

					issues.add(new Issue(Issue.Kind.SOURCE, entry.key(), locale, null, entry.origin(),
							"No product in " + RepositorySettings.FILE + " names a prefix of this key, so no bundle carries it"));
				}
			}

			if (!catalog.getLocales().contains(settings.getDefaultLocale())) {
				issues.add(new Issue(Issue.Kind.SOURCE, null, settings.getDefaultLocale(), null, null,
						"The default locale has no folder"));
			}

			issues.sort(Comparator.comparing((Issue issue) -> issue.getKind().getSeverity())
					.thenComparing(issue -> String.valueOf(issue.getOrigin()))
					.thenComparing(issue -> String.valueOf(issue.getKey())));

			return new Result(catalog, issues);
		}
	}

	/**
	 * What the check found.
	 *
	 * @param catalog the loaded translations
	 * @param issues  every issue, errors first, then by file and key
	 */
	record Result(Catalog catalog, List<Issue> issues) {
		boolean failed() {
			return issues.stream().anyMatch(issue -> issue.getKind().getSeverity() == Issue.Severity.ERROR);
		}
	}
}
