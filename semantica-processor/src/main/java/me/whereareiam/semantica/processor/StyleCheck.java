package me.whereareiam.semantica.processor;

import lombok.RequiredArgsConstructor;
import me.whereareiam.semantica.MessageKind;
import me.whereareiam.semantica.format.adventure.MarkupCheck;
import me.whereareiam.semantica.format.adventure.ResultCheck;
import me.whereareiam.semantica.format.adventure.StyleTag;
import me.whereareiam.semantica.message.ParsedMessage;
import me.whereareiam.semantica.processor.MessageGroup.MessageMethod;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks that a default marks its words with named styles only, and a result by its one word, that a refusal says in its
 * own style what was refused, and a warning what to take care of, and that a farewell opens with what happened, above
 * its sentence.
 */
@RequiredArgsConstructor
final class StyleCheck {
	private static final Set<String> LINES = Set.of("newline", "br");
	private static final Pattern OPENING = Pattern.compile("<topic>[^\n<>]+</topic>\n\n\\S");

	private final Report report;
	private final Locale locale;

	/**
	 * Checks a method's default.
	 *
	 * @param method the method
	 * @param parsed its default
	 */
	void check(MessageMethod method, ParsedMessage parsed) {
		Set<String> tags = MarkupCheck.tags(parsed);
		for (String tag : tags) {
			if (StyleTag.of(tag) != null || LINES.contains(tag)) continue;
			report.error(method.method(), "The default of " + method.key() + " uses <" + tag
					+ ">; mark words by what they are, with a named style such as <name> or <good>");
		}

		for (String phrase : ResultCheck.phrases(parsed, locale))
			report.error(method.method(), "The default of " + method.key() + " marks more than one word in " + phrase
					+ "; mark the word that says the result, with its negation, and leave the words around it plain");

		MessageKind kind = method.framing().kind();
		if (kind == MessageKind.REFUSAL) needs(method, tags, StyleTag.BAD, "the word that says what stands in the way");
		if (kind == MessageKind.WARNING) needs(method, tags, StyleTag.WARN, "the word to take care of");
		if (kind == MessageKind.FAREWELL) opens(method);
	}

	private void opens(MessageMethod method) {
		if (OPENING.matcher(String.join("\n", method.lines())).lookingAt()) return;
		report.error(method.method(), "The FAREWELL " + method.key()
				+ " does not open with what happened; write it as <topic> on a line of its own, then an empty line and the sentence");
	}

	private void needs(MessageMethod method, Set<String> tags, StyleTag style, String words) {
		if (tags.contains(style.tag())) return;
		report.error(method.method(), "The " + method.framing().kind() + " " + method.key() + " marks nothing as <" + style.tag() + ">; mark " + words);
	}
}
