package me.whereareiam.semantica.processor;

import lombok.RequiredArgsConstructor;
import me.whereareiam.semantica.MessageKind;
import me.whereareiam.semantica.format.adventure.MarkupCheck;
import me.whereareiam.semantica.format.adventure.StyleTag;
import me.whereareiam.semantica.message.ParsedMessage;
import me.whereareiam.semantica.processor.MessageGroup.MessageMethod;

import java.util.Set;

/**
 * Checks that a default marks its words with named styles only, and that a refusal says in its own style what was
 * refused, and a warning what to take care of.
 */
@RequiredArgsConstructor
final class StyleCheck {
	private static final Set<String> LINES = Set.of("newline", "br");

	private final Report report;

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

		MessageKind kind = method.framing().kind();
		if (kind == MessageKind.REFUSAL) needs(method, tags, StyleTag.BAD, "the words that say what stands in the way");
		if (kind == MessageKind.WARNING) needs(method, tags, StyleTag.WARN, "the words to take care of");
	}

	private void needs(MessageMethod method, Set<String> tags, StyleTag style, String words) {
		if (tags.contains(style.tag())) return;
		report.error(method.method(), "The " + method.framing().kind() + " " + method.key() + " marks nothing as <" + style.tag() + ">; mark " + words);
	}
}
