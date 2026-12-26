package me.whereareiam.semantica.format.adventure.v4;

import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.minimessage.Context;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * MiniMessage's clicks and insertions, with the values of a message filled into the text they hold. MiniMessage has
 * split the arguments by then, so a value is never read as markup and never ends an argument, whatever it holds. A tag
 * without values is MiniMessage's own.
 */
@RequiredArgsConstructor
final class FilledTags implements TagResolver {
	private static final String INSERTION = "insert";

	private final TagResolver tags;
	private final UnaryOperator<String> values;

	@Override
	public @Nullable Tag resolve(@NotNull String name, @NotNull ArgumentQueue arguments, @NotNull Context context) throws ParsingException {
		Tag filled = has(name) && holdsValues(arguments) ? filled(name, arguments) : null;
		if (filled != null) return filled;

		arguments.reset();
		return tags.resolve(name, arguments, context);
	}

	@Override
	public boolean has(@NotNull String name) {
		return tags.has(name);
	}

	private boolean holdsValues(ArgumentQueue arguments) {
		boolean found = false;
		while (arguments.hasNext()) {
			String written = arguments.pop().value();
			found |= !values.apply(written).equals(written);
		}

		arguments.reset();
		return found;
	}

	private @Nullable Tag filled(String name, ArgumentQueue arguments) {
		String first = arguments.pop().value();
		if (name.equals(INSERTION)) return Tag.styling(style -> style.insertion(values.apply(first)));

		ClickEvent.Action action = ClickEvent.Action.NAMES.value(first.toLowerCase(Locale.ROOT));
		if (action == null || !arguments.hasNext()) return null;

		ClickEvent.Payload payload = ClickEvent.Payload.string(values.apply(arguments.pop().value()));
		return action.supports(payload) ? Tag.styling(style -> click(style, action, payload)) : null;
	}

	/**
	 * Adds the click, unless Adventure refuses the text as no address: a value, such as one a player typed, may hold
	 * anything, and leaves the text without a click then.
	 */
	private static void click(Style.Builder style, ClickEvent.Action action, ClickEvent.Payload payload) {
		try {
			style.clickEvent(ClickEvent.clickEvent(action, payload));
		} catch (IllegalArgumentException refused) {
			style.clickEvent(null);
		}
	}
}
