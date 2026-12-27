package me.whereareiam.semantica.format.adventure;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A MiniMessage tag as written in a text, opening or closing.
 *
 * @param name the tag's name, as {@link MiniMessageTags#normalize(String)} writes it
 * @param end  the index after the tag
 */
record WrittenTag(@NotNull String name, int end) {
	private static final Pattern TAG = Pattern.compile("</?([!?#]?[a-zA-Z][a-zA-Z0-9_\\-]*|#[0-9a-fA-F]{3,8})(?::[^<>]*)?/?>");

	/**
	 * Reads the tag that begins at a place of a text.
	 *
	 * @param text  the text
	 * @param index the place in the text
	 * @return the tag, or {@code null} when none begins there or a {@code \} keeps it as text
	 */
	static @Nullable WrittenTag at(@NotNull CharSequence text, int index) {
		if (text.charAt(index) != '<') return null;
		if (index > 0 && text.charAt(index - 1) == '\\') return null;

		Matcher tag = TAG.matcher(text).region(index, text.length());
		return tag.lookingAt() ? new WrittenTag(MiniMessageTags.normalize(tag.group(1)), tag.end()) : null;
	}
}
