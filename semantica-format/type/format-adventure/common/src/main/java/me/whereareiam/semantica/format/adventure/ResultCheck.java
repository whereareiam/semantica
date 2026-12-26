package me.whereareiam.semantica.format.adventure;

import me.whereareiam.semantica.catalog.Catalog;
import me.whereareiam.semantica.issue.Check;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.message.ParsedMessage;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks that {@code <good>}, {@code <warn>} and {@code <bad>} mark the one word that says the result, so the words
 * around it stay plain and a result never reads as a second name.
 *
 * <pre>
 * The claim {@code <name>}{name}{@code </name>} is now {@code <good>}yours{@code </good>}.
 * </pre>
 *
 * <p>A negation goes with its word, as in {@code <bad>not sent</bad>}, and a value or a reference counts as one word.
 * The negations of English, German and Russian are known; in any other language every word counts.</p>
 */
public final class ResultCheck implements Check {
	private static final Pattern RESULT = Pattern.compile("(?<!\\\\)<(good|warn|bad)>(.*?)(?:</\\1>|\\z)",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern TAG = Pattern.compile("<[^<>]*>");
	private static final Pattern SPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}{#]");

	private static final Map<String, Set<String>> NEGATIONS = Map.of(
			"en", Set.of("not", "no", "never"),
			"de", Set.of("nicht", "nie", "kein", "keine", "keinem", "keinen", "keiner", "keines"),
			"ru", Set.of("не", "ни"));

	private final Predicate<String> keys;

	/**
	 * Creates a check.
	 *
	 * @param keys which keys hold texts with named styles
	 */
	public ResultCheck(@NotNull Predicate<String> keys) {
		this.keys = Objects.requireNonNull(keys, "keys");
	}

	@Override
	public @NotNull List<Issue> check(@NotNull Catalog catalog) {
		List<Issue> issues = new ArrayList<>();

		for (Locale locale : catalog.getLocales()) {
			for (Catalog.Entry entry : catalog.entries(locale).values()) {
				if (!keys.test(entry.key())) continue;

				for (String phrase : phrases(entry.message(), locale))
					issues.add(new Issue(Issue.Kind.MARKUP, entry.key(), locale, entry.layer(), entry.origin(),
							phrase + " marks more than the one word that says the result"));
			}
		}

		return issues;
	}

	/**
	 * Returns the results a message marks with more than one word, those in its plural and select branches included.
	 *
	 * @param message the message
	 * @param locale  the language it is written in
	 * @return each result with its tag, such as {@code <good>yours now</good>}, in the order they appear
	 */
	public static @NotNull Set<String> phrases(@NotNull ParsedMessage message, @NotNull Locale locale) {
		Set<String> negations = NEGATIONS.getOrDefault(locale.getLanguage(), Set.of());
		Set<String> phrases = new LinkedHashSet<>();
		collect(message, negations, phrases);

		return phrases;
	}

	private static void collect(ParsedMessage message, Set<String> negations, Set<String> phrases) {
		Matcher matcher = RESULT.matcher(longest(message));
		while (matcher.find())
			if (words(matcher.group(2), negations) > 1) phrases.add(matcher.group());

		for (ParsedMessage.Node node : message.getNodes())
			branches(node).forEach(branch -> collect(branch, negations, phrases));
	}

	/**
	 * Writes a message as text, each plural and select as its branch with the most words, since a result may stand
	 * around it.
	 */
	private static String longest(ParsedMessage message) {
		StringBuilder text = new StringBuilder();
		for (ParsedMessage.Node node : message.getNodes()) {
			text.append(switch (node) {
				case ParsedMessage.Literal literal -> literal.text();
				case ParsedMessage.Argument argument when argument.name().equals(ParsedMessage.COUNT) -> ParsedMessage.COUNT;
				case ParsedMessage.Argument argument -> "{" + argument.name() + "}";
				case ParsedMessage.Reference reference -> "{@" + reference.key() + "}";
				case ParsedMessage.Plural ignored -> longestBranch(node);
				case ParsedMessage.Select ignored -> longestBranch(node);
			});
		}

		return text.toString();
	}

	private static String longestBranch(ParsedMessage.Node node) {
		return branches(node).stream()
				.map(ResultCheck::longest)
				.max(Comparator.comparingInt(text -> words(text, Set.of())))
				.orElse("");
	}

	private static Collection<ParsedMessage> branches(ParsedMessage.Node node) {
		return switch (node) {
			case ParsedMessage.Plural plural -> plural.branches().values();
			case ParsedMessage.Select select -> select.branches().values();
			default -> List.of();
		};
	}

	private static int words(String text, Set<String> negations) {
		List<String> words = SPACE.splitAsStream(TAG.matcher(text).replaceAll(""))
				.filter(word -> WORD.matcher(word).find())
				.toList();
		boolean negated = words.size() > 1 && negations.contains(words.getFirst().toLowerCase(Locale.ROOT));

		return negated ? words.size() - 1 : words.size();
	}
}
