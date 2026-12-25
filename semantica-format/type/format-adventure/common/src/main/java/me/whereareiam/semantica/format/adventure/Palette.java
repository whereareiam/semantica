package me.whereareiam.semantica.format.adventure;

import lombok.EqualsAndHashCode;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How each {@link StyleTag} looks. The defaults use Minecraft's own colours; a network or a server replaces the looks
 * it wants otherwise.
 *
 * <pre>{@code
 * Palette palette = Palette.defaults().with(Map.of("topic", "#F38A26", "heading", "#F38A26 bold"));
 * }</pre>
 */
@EqualsAndHashCode
public final class Palette {
	private static final Palette DEFAULTS = new Palette(looks());

	private final Map<StyleTag, Look> looks;

	private Palette(Map<StyleTag, Look> looks) {
		this.looks = looks;
	}

	/**
	 * Returns the palette of Minecraft's own colours.
	 *
	 * @return the palette
	 */
	public static @NotNull Palette defaults() {
		return DEFAULTS;
	}

	/**
	 * Returns a palette in which one style looks otherwise.
	 *
	 * @param style the style
	 * @param look  its look
	 * @return a new palette; this one is unchanged
	 */
	public @NotNull Palette with(@NotNull StyleTag style, @NotNull Look look) {
		Map<StyleTag, Look> copy = new EnumMap<>(looks);
		copy.put(Objects.requireNonNull(style, "style"), Objects.requireNonNull(look, "look"));

		return new Palette(copy);
	}

	/**
	 * Returns a palette in which some styles look otherwise, as a file or a config writes them.
	 *
	 * @param written looks as {@link Look#parse(String)} reads them, by tag, such as {@code topic}
	 * @return a new palette; this one is unchanged
	 * @throws IllegalArgumentException when a tag names no style or a look cannot be read
	 */
	public @NotNull Palette with(@NotNull Map<String, String> written) {
		Map<StyleTag, Look> copy = new EnumMap<>(looks);
		written.forEach((tag, look) -> {
			StyleTag style = StyleTag.of(tag);
			if (style == null) throw new IllegalArgumentException("'" + tag + "' is no style");
			copy.put(style, Look.parse(look));
		});

		return new Palette(copy);
	}

	/**
	 * Returns how a style looks.
	 *
	 * @param style the style
	 * @return its look
	 */
	public @NotNull Look look(@NotNull StyleTag style) {
		return looks.get(style);
	}

	private static Map<StyleTag, Look> looks() {
		Map<StyleTag, Look> looks = new EnumMap<>(StyleTag.class);
		looks.put(StyleTag.TEXT, new Look(0xFFFFFF, false));
		looks.put(StyleTag.SOFT, new Look(0xAAAAAA, false));
		looks.put(StyleTag.TOPIC, new Look(0xFFAA00, false));
		looks.put(StyleTag.BAR, new Look(0x555555, false));
		looks.put(StyleTag.HEADING, new Look(0xFFAA00, true));

		looks.put(StyleTag.PLAYER, new Look(0xFF55FF, false));
		looks.put(StyleTag.NUMBER, new Look(0x55FFFF, false));
		looks.put(StyleTag.NAME, new Look(0x55FFFF, false));
		looks.put(StyleTag.COMMAND, new Look(0xFFFF55, false));

		looks.put(StyleTag.GOOD, new Look(0x55FF55, false));
		looks.put(StyleTag.WARN, new Look(0xFFFF55, false));
		looks.put(StyleTag.BAD, new Look(0xFF5555, false));

		return looks;
	}

	/**
	 * How one style looks.
	 *
	 * @param color the colour as {@code 0xRRGGBB}
	 * @param bold  whether its words are bold
	 */
	public record Look(int color, boolean bold) {
		private static final Pattern WRITTEN = Pattern.compile("#([0-9a-fA-F]{6})( bold)?");

		/**
		 * Checks the colour.
		 *
		 * @throws IllegalArgumentException when the colour has more than its red, green and blue
		 */
		public Look {
			if ((color & 0xFF000000) != 0) throw new IllegalArgumentException("A colour is 0xRRGGBB");
		}

		/**
		 * Reads a look as a file writes it.
		 *
		 * @param written the colour, then {@code bold} for bold words, such as {@code #F38A26 bold}
		 * @return the look
		 * @throws IllegalArgumentException when it is written otherwise
		 */
		public static @NotNull Look parse(@NotNull String written) {
			Matcher matcher = WRITTEN.matcher(written);
			if (!matcher.matches())
				throw new IllegalArgumentException("'" + written + "' is no look; write \"#F38A26\" or \"#F38A26 bold\"");

			return new Look(Integer.parseInt(matcher.group(1), 16), matcher.group(2) != null);
		}
	}
}
