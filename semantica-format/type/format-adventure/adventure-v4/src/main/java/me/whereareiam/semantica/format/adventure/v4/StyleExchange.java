package me.whereareiam.semantica.format.adventure.v4;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.semantica.format.adventure.Palette;
import me.whereareiam.semantica.format.adventure.StyleTag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.translation.Translator;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Hands the authority's palette to the renderers of other plugins as Adventure types only: the authority answers one
 * key per style with an empty component that has the style's look.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class StyleExchange {
	private static final String PREFIX = "semantica.style.";

	/**
	 * Answers a style's key.
	 *
	 * @param key     the key asked for
	 * @param palette the authority's palette
	 * @return an empty component with the look, or {@code null} when the key is no style's
	 */
	static @Nullable Component answer(String key, Palette palette) {
		if (!key.startsWith(PREFIX)) return null;

		StyleTag style = StyleTag.of(key.substring(PREFIX.length()));
		return style == null ? null : Component.text("", style(palette.look(style)));
	}

	/**
	 * Reads the palette of an authority.
	 *
	 * @param authority the authority
	 * @param fallback  the looks of styles the authority does not answer, as one of another version may not
	 * @return the palette
	 */
	static Palette read(Translator authority, Palette fallback) {
		Palette palette = fallback;
		for (StyleTag style : StyleTag.values()) {
			Component answer = authority.translate(Component.translatable(PREFIX + style.tag()), Locale.ROOT);
			if (answer == null || answer.color() == null) continue;

			palette = palette.with(style, new Palette.Look(answer.color().value(), answer.hasDecoration(TextDecoration.BOLD)));
		}

		return palette;
	}

	/**
	 * Returns a look as Adventure's style, with the named colour where one is the same.
	 *
	 * @param look the look
	 * @return the style
	 */
	static Style style(Palette.Look look) {
		NamedTextColor named = NamedTextColor.namedColor(look.color());
		TextColor color = named != null ? named : TextColor.color(look.color());

		return look.bold() ? Style.style(color, TextDecoration.BOLD) : Style.style(color);
	}
}
