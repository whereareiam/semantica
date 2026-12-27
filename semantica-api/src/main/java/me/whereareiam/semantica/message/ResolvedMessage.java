package me.whereareiam.semantica.message;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import me.whereareiam.semantica.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A message with its branches chosen, its references and nested texts expanded and its values formatted,
 * ready for a format to render.
 *
 * <p>Literal parts are text the translator wrote, including a format's markup; value parts are what the
 * caller gave and are never read as markup. A linked part holds the parts of a {@link Value.Linked} value's content,
 * which a format renders on their own and makes clickable.</p>
 *
 * <p>Where a value ends the sentence itself, in {@code .}, {@code …}, {@code !} or {@code ?}, the parts leave out the
 * full stop of the literal after it. A format that reads markup takes the parts from {@link #getParts(Markup)}, so this
 * holds past a closing tag too.</p>
 */
@Getter
@EqualsAndHashCode
public final class ResolvedMessage {
	private final String key;
	private final Locale locale;
	private final boolean found;

	/**
	 * The parts as resolved, from which {@link FullStop} makes those a reader sees.
	 */
	@Getter(AccessLevel.NONE)
	private final List<Part> written;
	@EqualsAndHashCode.Exclude
	private final List<Part> parts;

	/**
	 * Creates a resolved message.
	 *
	 * @param key    the key that was resolved
	 * @param locale the locale the message was taken from
	 * @param parts  its parts, in order, with a literal for each text that was written apart, such as a branch
	 * @param found  whether a message was found; when not, the parts hold the key
	 */
	public ResolvedMessage(@NotNull String key, @NotNull Locale locale, @NotNull List<? extends Part> parts, boolean found) {
		this.key = Objects.requireNonNull(key, "key");
		this.locale = Objects.requireNonNull(locale, "locale");
		this.found = found;
		this.written = List.copyOf(parts);
		this.parts = FullStop.once(written, (text, index) -> index);
	}

	/**
	 * Returns the parts for a format that reads markup: a full stop is also left out when markup stands between it and
	 * the value that ends the sentence, as in {@code <name>{reason}</name>.}
	 *
	 * @param markup the markup the format reads
	 * @return the parts, in order; the literals keep their markup
	 */
	public @NotNull List<Part> getParts(@NotNull Markup markup) {
		return FullStop.once(written, Objects.requireNonNull(markup, "markup"));
	}

	/**
	 * Returns the message as plain text: values as formatted, and any markup of the literals as written.
	 *
	 * @return the text
	 */
	public @NotNull String plain() {
		StringBuilder text = new StringBuilder();
		for (Part part : parts) text.append(part.text());

		return text.toString();
	}

	@Override
	public String toString() {
		return plain();
	}

	/**
	 * A part of a resolved message.
	 */
	public sealed interface Part permits Literal, Filled, Linked {
		/**
		 * Returns the part as plain text.
		 *
		 * @return the text
		 */
		@NotNull String text();
	}

	/**
	 * Text the translator wrote.
	 *
	 * @param text the text, possibly with markup of the format
	 */
	public record Literal(@NotNull String text) implements Part {
		public Literal {
			Objects.requireNonNull(text, "text");
		}
	}

	/**
	 * An argument filled with a value the caller gave.
	 *
	 * @param name      the argument's name
	 * @param value     the value as given
	 * @param formatted the value formatted for the locale, or {@code null} for a value the format renders itself
	 * @param format    how the message asked for the value to be formatted
	 * @param style     the format's style, or {@code null}
	 */
	public record Filled(
			@NotNull String name,
			@NotNull Value value,
			@Nullable String formatted,
			@NotNull ParsedMessage.Argument.Format format,
			@Nullable String style
	) implements Part {
		public Filled {
			Objects.requireNonNull(name, "name");
			Objects.requireNonNull(value, "value");
			Objects.requireNonNull(format, "format");
		}

		@Override
		public @NotNull String text() {
			return formatted != null ? formatted : value.plain();
		}
	}

	/**
	 * The parts of a value that does something when it is clicked: its content, resolved like any other part, and its
	 * link. A format renders them on their own, so their markup ends where they end.
	 *
	 * @param parts the content's parts, in order
	 * @param link  what a click does
	 */
	public record Linked(@NotNull List<Part> parts, Value.@NotNull Link link) implements Part {
		public Linked {
			parts = List.copyOf(parts);
			Objects.requireNonNull(link, "link");
		}

		@Override
		public @NotNull String text() {
			StringBuilder text = new StringBuilder();
			for (Part part : parts) text.append(part.text());

			return text.toString();
		}
	}
}
