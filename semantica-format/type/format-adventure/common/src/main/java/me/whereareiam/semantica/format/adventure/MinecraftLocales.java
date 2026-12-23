package me.whereareiam.semantica.format.adventure;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Converts between Minecraft's locale codes, such as {@code en_us}, and {@link Locale}s, such as {@code en-US}.
 *
 * <p>A code is a language, mostly followed by a second part, which is read by its form:</p>
 * <ul>
 *     <li>two letters or three digits are a region: {@code pt_br} is {@code pt-BR};</li>
 *     <li>four letters are a script: {@code be_latn} is {@code be-Latn};</li>
 *     <li>three letters are neither, and a {@link Locale} has no place for them, so the language stands alone:
 *     {@code cbk_zam} is {@code cbk}, and {@code sah_sah} is {@code sah}.</li>
 * </ul>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MinecraftLocales {
	private static final Pattern SCRIPT = Pattern.compile("[A-Za-z]{4}");
	private static final Pattern NEITHER_REGION_NOR_SCRIPT = Pattern.compile("[A-Za-z]{3}");

	/**
	 * Reads a Minecraft locale code.
	 *
	 * @param code the code, such as {@code en_us} or {@code be_latn}, in any case and with {@code _} or {@code -}
	 * @return the locale, such as {@code en-US} or {@code be-Latn}; {@link Locale#ROOT} when the text does not
	 * have the form of a code
	 */
	public static @NotNull Locale toLocale(@NotNull String code) {
		String[] parts = code.trim().split("[_-]", 2);
		if (parts[0].isEmpty()) return Locale.ROOT;

		try {
			Locale.Builder builder = new Locale.Builder().setLanguage(parts[0]);
			if (parts.length > 1) addSecondPart(builder, parts[1]);

			return builder.build();
		} catch (IllformedLocaleException exception) {
			return Locale.ROOT;
		}
	}

	/**
	 * Writes a locale as a Minecraft locale code.
	 *
	 * <p>Every code {@link #toLocale(String)} reads comes back, except for a second part the locale does not hold:
	 * {@code cbk_zam} comes back as {@code cbk}.</p>
	 *
	 * @param locale the locale, such as {@code en-US} or {@code be-Latn}
	 * @return the code, such as {@code en_us} or {@code be_latn}: the language with the region, with the script when the
	 * locale has no region, or alone when it has neither
	 */
	public static @NotNull String toCode(@NotNull Locale locale) {
		String language = locale.getLanguage();
		String second = locale.getCountry().isEmpty() ? locale.getScript() : locale.getCountry();

		return second.isEmpty() ? language : language + "_" + second.toLowerCase(Locale.ROOT);
	}

	// The builder refuses a region that does not have the form of one, so text that is no code fails there.
	private static void addSecondPart(Locale.Builder builder, String part) {
		if (NEITHER_REGION_NOR_SCRIPT.matcher(part).matches()) return;

		if (SCRIPT.matcher(part).matches()) builder.setScript(part);
		else builder.setRegion(part);
	}
}
