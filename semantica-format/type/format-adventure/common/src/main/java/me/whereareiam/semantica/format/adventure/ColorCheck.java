package me.whereareiam.semantica.format.adventure;

import me.whereareiam.semantica.catalog.Catalog;
import me.whereareiam.semantica.issue.Check;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.message.ParsedMessage;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Checks that the coloured words of a text can be told apart: a text begins with a plain word, plain words stand between
 * two coloured ones, and {@code <good>}, {@code <warn>} and {@code <bad>} mark at most {@value #LONGEST} words.
 *
 * <pre>
 * You {@code <good>}made{@code </good>} the guild {@code <name>}{guild}{@code </name>}.
 * </pre>
 *
 * <p>{@code <text>}, {@code <soft>}, {@code <topic>}, {@code <bar>} and {@code <heading>} are the frame of a text and
 * count as plain. A value or a reference counts as one word.</p>
 *
 * <p>A text may begin with a {@code <player>}, for a line about what that player did, and with any name or number where
 * it is indented, as the row of a list is. A text without a plain word, such as a state or a button, is a part of
 * another text.</p>
 */
public final class ColorCheck implements Check {
	/**
	 * How many words a result may mark.
	 */
	public static final int LONGEST = 3;

	private static final Set<StyleTag> RESULTS = EnumSet.of(StyleTag.GOOD, StyleTag.WARN, StyleTag.BAD);

	private final Predicate<String> keys;

	/**
	 * Creates a check.
	 *
	 * @param keys which keys hold texts with named styles
	 */
	public ColorCheck(@NotNull Predicate<String> keys) {
		this.keys = Objects.requireNonNull(keys, "keys");
	}

	@Override
	public @NotNull List<Issue> check(@NotNull Catalog catalog) {
		List<Issue> issues = new ArrayList<>();

		for (Locale locale : catalog.getLocales()) {
			for (Catalog.Entry entry : catalog.entries(locale).values()) {
				if (!keys.test(entry.key())) continue;

				for (String problem : problems(entry.message()))
					issues.add(new Issue(Issue.Kind.MARKUP, entry.key(), locale, entry.layer(), entry.origin(), problem));
			}
		}

		return issues;
	}

	/**
	 * Returns what is wrong with the colours of a message, those in its plural and select branches included.
	 *
	 * @param message the message
	 * @return a sentence for each problem, empty when there is none
	 */
	public static @NotNull Set<String> problems(@NotNull ParsedMessage message) {
		Set<String> problems = new LinkedHashSet<>();
		for (String text : variants(message)) {
			List<ColoredWords> colored = ColoredWords.of(text);
			boolean plain = ColoredWords.count(text) > colored.stream().mapToInt(words -> ColoredWords.count(words.text())).sum();

			ColoredWords previous = null;
			for (ColoredWords words : colored) {
				if (plain && words.first() && !mayBegin(words.style(), text))
					problems.add(words + " begins the text; put a plain word before it");
				if (RESULTS.contains(words.style()) && ColoredWords.count(words.text()) > LONGEST)
					problems.add(words + " marks more than " + LONGEST + " words; mark those that say the result");
				if (previous != null && words.touches())
					problems.add(previous + " touches " + words + "; put a plain word between them");
				previous = words;
			}
		}

		return problems;
	}

	/**
	 * Tells whether a text may begin with words of a style: a line about what a player did with the player, and the row of
	 * a list, which is indented, with what it lists.
	 */
	private static boolean mayBegin(StyleTag style, String text) {
		if (style == StyleTag.PLAYER) return true;

		return !RESULTS.contains(style) && Character.isWhitespace(text.charAt(0));
	}

	/**
	 * Writes a message as texts in which each branch of its plurals and selects stands once, the others being their
	 * longest, so what stands around a branch is judged with it.
	 */
	private static List<String> variants(ParsedMessage message) {
		List<String> longest = new ArrayList<>();
		List<List<String>> choices = new ArrayList<>();
		for (ParsedMessage.Node node : message.getNodes()) {
			List<String> choice = choices(node);
			choices.add(choice);
			longest.add(choice.stream().max(Comparator.comparingInt(ColoredWords::count)).orElse(""));
		}

		Set<String> variants = new LinkedHashSet<>();
		variants.add(String.join("", longest));
		for (int index = 0; index < choices.size(); index++) {
			for (String choice : choices.get(index)) {
				List<String> variant = new ArrayList<>(longest);
				variant.set(index, choice);
				variants.add(String.join("", variant));
			}
		}

		return List.copyOf(variants);
	}

	private static List<String> choices(ParsedMessage.Node node) {
		return switch (node) {
			case ParsedMessage.Literal literal -> List.of(literal.text());
			case ParsedMessage.Argument argument when argument.name().equals(ParsedMessage.COUNT) -> List.of(ParsedMessage.COUNT);
			case ParsedMessage.Argument argument -> List.of("{" + argument.name() + "}");
			case ParsedMessage.Reference reference -> List.of("{@" + reference.key() + "}");
			case ParsedMessage.Plural plural -> plural.branches().values().stream().flatMap(branch -> variants(branch).stream()).toList();
			case ParsedMessage.Select select -> select.branches().values().stream().flatMap(branch -> variants(branch).stream()).toList();
		};
	}
}
