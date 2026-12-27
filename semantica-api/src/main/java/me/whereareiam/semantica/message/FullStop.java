package me.whereareiam.semantica.message;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.semantica.message.ResolvedMessage.Filled;
import me.whereareiam.semantica.message.ResolvedMessage.Linked;
import me.whereareiam.semantica.message.ResolvedMessage.Literal;
import me.whereareiam.semantica.message.ResolvedMessage.Part;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Ends a sentence once where two texts meet: the full stop a literal starts with is left out when the text shown before
 * it already ends in a full stop, an ellipsis, an exclamation mark or a question mark. It stays when more follows it
 * directly: a full stop or an ellipsis in the same literal, a letter or a digit. Values are never changed.
 *
 * <p>Reads the parts of one message once, from the first to the last.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class FullStop {
	private static final int NONE = -1;

	private final Markup markup;

	/**
	 * Where each literal starts, counted over the text of all literals.
	 */
	private final BitSet starts = new BitSet();

	/**
	 * The full stops to leave out, counted the same way.
	 */
	private final BitSet leftOut = new BitSet();
	private int position;

	/**
	 * Whether a literal has started and shown nothing yet.
	 */
	private boolean started;

	/**
	 * The last character a reader sees so far.
	 */
	private int last = NONE;

	/**
	 * The full stop that waits for the character after it.
	 */
	private int waiting = NONE;

	/**
	 * Returns the parts as a reader sees them, with literals that stand side by side as one.
	 *
	 * @param written the parts, with a literal for each text that was written apart
	 * @param markup  what the literals hold beside the text a reader sees
	 * @return the parts
	 */
	static List<Part> once(List<Part> written, Markup markup) {
		FullStop fullStop = new FullStop(markup);
		List<Part> parts = fullStop.join(written);

		fullStop.position = 0;
		fullStop.read(parts);
		fullStop.settle(NONE, true);
		if (fullStop.leftOut.isEmpty()) return List.copyOf(parts);

		fullStop.position = 0;
		return List.copyOf(fullStop.cut(parts));
	}

	private List<Part> join(List<Part> written) {
		List<Part> joined = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		for (Part part : written) {
			if (part instanceof Literal literal) {
				starts.set(position);
				position += literal.text().length();
				text.append(literal.text());
				continue;
			}

			close(text, joined);
			joined.add(part instanceof Linked linked ? new Linked(join(linked.parts()), linked.link()) : part);
		}
		close(text, joined);

		return joined;
	}

	private static void close(StringBuilder text, List<Part> parts) {
		if (text.isEmpty()) return;

		parts.add(new Literal(text.toString()));
		text.setLength(0);
	}

	private void read(List<Part> parts) {
		for (Part part : parts) {
			switch (part) {
				case Literal literal -> readLiteral(literal.text());
				case Filled filled -> readValue(filled.text());
				case Linked linked -> read(linked.parts());
			}
		}
	}

	private void readLiteral(String text) {
		int index = 0;
		while (index < text.length()) {
			int end = markup.end(text, index);
			boolean shown = end <= index;
			if (shown) end = text.offsetByCodePoints(index, 1);

			started |= startsBetween(position + index, position + end);
			if (shown) show(text.codePointAt(index), position + index);
			index = end;
		}

		position += text.length();
	}

	// A literal may start inside markup, such as a tag whose name a choice gave.
	private boolean startsBetween(int from, int to) {
		int start = starts.nextSetBit(from);
		return start >= 0 && start < to;
	}

	private void show(int character, int place) {
		settle(character, started);
		if (started && character == '.' && endsSentence(last)) waiting = place;

		started = false;
		last = character;
	}

	private void readValue(String text) {
		if (text.isEmpty()) return;

		settle(text.codePointAt(0), true);
		last = text.charAt(text.length() - 1);
	}

	/**
	 * Decides on the full stop that waits by the character after it.
	 *
	 * @param next  the character, or {@link #NONE} at the end of the message
	 * @param apart whether it belongs to another text than the full stop
	 */
	private void settle(int next, boolean apart) {
		if (waiting == NONE) return;

		boolean goesOn = Character.isLetterOrDigit(next) || !apart && isStop(next);
		if (!goesOn) leftOut.set(waiting);
		waiting = NONE;
	}

	private static boolean endsSentence(int character) {
		return isStop(character) || character == '!' || character == '?';
	}

	private static boolean isStop(int character) {
		return character == '.' || character == '…';
	}

	private List<Part> cut(List<Part> parts) {
		List<Part> kept = new ArrayList<>();
		for (Part part : parts) {
			switch (part) {
				case Literal literal -> {
					String text = cut(literal.text());
					if (!text.isEmpty()) kept.add(new Literal(text));
				}
				case Filled filled -> kept.add(filled);
				case Linked linked -> kept.add(new Linked(cut(linked.parts()), linked.link()));
			}
		}

		return kept;
	}

	private String cut(String text) {
		StringBuilder kept = new StringBuilder(text);
		for (int index = text.length() - 1; index >= 0; index--)
			if (leftOut.get(position + index)) kept.deleteCharAt(index);

		position += text.length();
		return kept.toString();
	}
}
