package me.whereareiam.semantica;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * What a message is to its reader. What shows the message puts the frame of its kind around the text and picks the
 * place it belongs, so a text says only what it has to say.
 */
@Getter
@RequiredArgsConstructor
public enum MessageKind {
	/**
	 * Answers what the reader just did.
	 */
	ANSWER(true),

	/**
	 * Tells the reader something they did not ask for.
	 */
	NOTICE(true),

	/**
	 * Tells the reader to act or to take care.
	 */
	WARNING(true),

	/**
	 * Tells the reader why something did not happen.
	 */
	REFUSAL(true),

	/**
	 * A short line about this moment, above the hotbar.
	 */
	HINT(false),

	/**
	 * A few words in the middle of the screen.
	 */
	HEADING(false),

	/**
	 * Several lines read at leisure, such as a list or the help of a command. Its first line is a heading of its own.
	 */
	SHEET(false),

	/**
	 * Why the reader was disconnected, on the screen they see then: what happened on a line of its own, then the
	 * sentence.
	 */
	FAREWELL(false);

	/**
	 * Whether a message of this kind says what it is about, by a topic.
	 */
	private final boolean topical;
}
