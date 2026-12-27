package me.whereareiam.semantica.format.adventure;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words of a text that stand in one colour.
 *
 * @param style   the style that colours them
 * @param text    the words, without tags
 * @param first   whether they hold the first word of the text
 * @param touches whether nothing but space stands between them and the coloured words before them on the line
 */
record ColoredWords(@NotNull StyleTag style, @NotNull String text, boolean first, boolean touches) {
	private static final Set<StyleTag> COLORED = EnumSet.of(StyleTag.PLAYER, StyleTag.NUMBER, StyleTag.NAME, StyleTag.COMMAND,
			StyleTag.GOOD, StyleTag.WARN, StyleTag.BAD);
	private static final Pattern TAG = Pattern.compile("(?<!\\\\)<(/?)([a-zA-Z]+)[^<>]*>");
	private static final Set<String> LINES = Set.of("newline", "br");
	private static final Pattern SPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}{#]");

	/**
	 * Counts the words of a text, coloured or not. A sign alone, such as a bullet, is none.
	 *
	 * @param text the text with its tags
	 * @return how many words it has
	 */
	static int count(@NotNull String text) {
		return (int) SPACE.splitAsStream(TAG.matcher(text).replaceAll(" ")).filter(word -> WORD.matcher(word).find()).count();
	}

	/**
	 * Finds the coloured words of a text.
	 *
	 * @param text the text with its tags
	 * @return the coloured words, in order
	 */
	static @NotNull List<ColoredWords> of(@NotNull String text) {
		Reader reader = new Reader();
		Matcher matcher = TAG.matcher(text);
		int end = 0;
		while (matcher.find()) {
			reader.words(text.substring(end, matcher.start()));
			reader.tag(MiniMessageTags.normalize(matcher.group(2)), !matcher.group(1).isEmpty());
			end = matcher.end();
		}
		reader.words(text.substring(end));
		reader.finish();

		return reader.found;
	}

	@Override
	public @NotNull String toString() {
		return "<" + style.tag() + ">" + text + "</" + style.tag() + ">";
	}

	/**
	 * Reads a text from its start and keeps what is open.
	 */
	private static final class Reader {
		private final List<ColoredWords> found = new ArrayList<>();
		private final Deque<StyleTag> open = new ArrayDeque<>();
		private final StringBuilder run = new StringBuilder();
		private boolean begun;
		private boolean touching;

		void tag(String name, boolean closing) {
			if (LINES.contains(name)) words("\n");
			StyleTag style = StyleTag.of(name);
			if (style == null) return;

			finish();
			if (!closing) open.push(style);
			else if (open.contains(style)) close(style);
		}

		private void close(StyleTag style) {
			StyleTag closed = open.pop();
			while (closed != style) closed = open.pop();
		}

		void words(String words) {
			run.append(words);
		}

		void finish() {
			String words = run.toString();
			run.setLength(0);

			boolean colored = !open.isEmpty() && COLORED.contains(open.peek());
			if (words.isBlank()) {
				touching &= !words.contains("\n");
				return;
			}
			boolean word = count(words) > 0;
			if (colored) found.add(new ColoredWords(open.peek(), words, word && !begun, touching && !startsOnNewLine(words)));

			begun |= word;
			touching = colored && !endsLine(words);
		}

		private static boolean startsOnNewLine(String words) {
			return words.substring(0, words.length() - words.stripLeading().length()).contains("\n");
		}

		private static boolean endsLine(String words) {
			return words.substring(words.stripTrailing().length()).contains("\n");
		}
	}
}
