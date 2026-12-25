package me.whereareiam.semantica.format.adventure;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The named styles a text marks its words with, by what a word is rather than by its colour: {@code <player>},
 * {@code <good>}. A {@link Palette} says how each looks, so one place changes the look of every text.
 *
 * <pre>{@code
 * <player>{player}</player> is <good>online</good> since <number>{minutes, number}</number> minutes.
 * }</pre>
 */
public enum StyleTag {
	/**
	 * The words of a sentence.
	 */
	TEXT,

	/**
	 * Words that matter less, such as an explanation below the sentence.
	 */
	SOFT,

	/**
	 * What a text is about, before the sentence.
	 */
	TOPIC,

	/**
	 * The line between the topic and the sentence.
	 */
	BAR,

	/**
	 * The heading of a longer text.
	 */
	HEADING,

	/**
	 * A player's name.
	 */
	PLAYER,

	/**
	 * A number, an amount or a length of time.
	 */
	NUMBER,

	/**
	 * The name of anything but a player, such as a group, a place or a reason.
	 */
	NAME,

	/**
	 * What a player types: a command or a value for one.
	 */
	COMMAND,

	/**
	 * What went well.
	 */
	GOOD,

	/**
	 * What needs attention.
	 */
	WARN,

	/**
	 * What was refused or went wrong.
	 */
	BAD;

	private final String tag = name().toLowerCase(Locale.ROOT);

	/**
	 * Returns the tag as written in a text, without its brackets.
	 *
	 * @return the tag, such as {@code player}
	 */
	public @NotNull String tag() {
		return tag;
	}

	/**
	 * Finds the style of a tag.
	 *
	 * @param tag the tag's name, lowercase, such as {@code player}
	 * @return the style, or {@code null} when none has this tag
	 */
	public static @Nullable StyleTag of(@NotNull String tag) {
		for (StyleTag style : values())
			if (style.tag.equals(tag)) return style;

		return null;
	}
}
