package me.whereareiam.semantica.message;

import org.jetbrains.annotations.NotNull;

/**
 * What a text format reads as markup in the text of a message, such as the tags of MiniMessage. The format gives it to
 * {@link ResolvedMessage#getParts(Markup)}, which looks past the markup to see what a reader is shown.
 *
 * <pre>{@code
 * Markup bold = (text, index) -> text.startsWith("**", index) ? index + 2 : index;
 * }</pre>
 */
@FunctionalInterface
public interface Markup {
	/**
	 * Returns where the markup that begins at a place of a text ends. Markup that shows something itself, such as a
	 * line break, counts as text.
	 *
	 * @param text  the text, with its markup
	 * @param index the place in the text
	 * @return the index after the markup, or {@code index} when none begins there
	 */
	int end(@NotNull String text, int index);
}
