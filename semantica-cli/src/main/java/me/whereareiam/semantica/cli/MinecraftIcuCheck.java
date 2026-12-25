package me.whereareiam.semantica.cli;

import lombok.RequiredArgsConstructor;
import me.whereareiam.semantica.catalog.Catalog;
import me.whereareiam.semantica.issue.Check;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.message.ParsedMessage;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks texts that a launcher writes into Minecraft's {@code lang/<locale>.json} for a mod that fills them with
 * Semantica: values by name, plurals and selects are the message syntax's. A mod shows a text without values as the
 * game does, so such a text reads alike in both; no text holds one of the game's own format specifiers, which nobody
 * fills, or a reference, whose key the mod knows without the prefix it has in the repository.
 */
@RequiredArgsConstructor
final class MinecraftIcuCheck implements Check {
	private static final Pattern SPECIFIER = Pattern.compile("%(?:[1-9][0-9]*\\$)?[sd]|%%");

	private final Predicate<String> keys;

	@Override
	public @NotNull List<Issue> check(@NotNull Catalog catalog) {
		List<Issue> issues = new ArrayList<>();
		for (Locale locale : catalog.getLocales()) {
			for (Catalog.Entry entry : catalog.entries(locale).values()) {
				if (!keys.test(entry.key())) continue;

				for (String detail : details(entry))
					issues.add(new Issue(Issue.Kind.MARKUP, entry.key(), entry.locale(), entry.layer(), entry.origin(), detail));
			}
		}

		return issues;
	}

	private static List<String> details(Catalog.Entry entry) {
		List<String> details = new ArrayList<>();
		for (String specifier : specifiers(entry.source())) {
			details.add(specifier + " is a format specifier of Minecraft's, which these texts do not use; write a value"
					+ " by its name, such as {count}, and a percent sign as %");
		}

		ParsedMessage message = entry.message();
		if (!message.references().isEmpty())
			details.add("A mod knows its keys without the prefix they have here, so these texts take no references");
		if (message.arguments().isEmpty() && message.references().isEmpty() && !entry.source().equals(MinecraftCheck.text(message)))
			details.add("Minecraft shows a text without values as written; write a single ' instead of '' or quoted text");

		return details;
	}

	private static Set<String> specifiers(String text) {
		Set<String> found = new LinkedHashSet<>();
		Matcher matcher = SPECIFIER.matcher(text);
		while (matcher.find()) found.add(matcher.group());

		return found;
	}
}
