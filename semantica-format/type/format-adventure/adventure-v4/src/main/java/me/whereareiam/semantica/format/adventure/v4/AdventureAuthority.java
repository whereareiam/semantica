package me.whereareiam.semantica.format.adventure.v4;

import me.whereareiam.semantica.Authority;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;
import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.Translator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Locale;

/**
 * The {@link Authority} of Adventure's {@link GlobalTranslator}: the translator registered as
 * {@link AdventureTranslator#authority(me.whereareiam.semantica.common.Semantica, AdventureRenderer) authority}, such as a
 * network's in another plugin. An instance built with it takes every message, reference and nested message the
 * authority can translate from the authority, rendered in the reader's locale, and the rest from its own catalog.
 *
 * <pre>{@code
 * Semantica semantica = Semantica.builder()
 *         .syntax(new IcuSyntax())
 *         .layer(Layer.of(ClasspathSource.of(ShopMessages.class, configura), Layer.DEFAULTS))
 *         .authority(AdventureAuthority.global())
 *         .build();
 * }</pre>
 *
 * <p>The authority is looked up among {@code GlobalTranslator}'s sources again every
 * {@link AdventureTranslator#AUTHORITY_INTERVAL}, so one added or removed later is noticed. Its answer is a
 * {@link ComponentValue}, which the Adventure renderer shows as it is and a plain renderer as its text. The authority's
 * own instance is built without it.</p>
 */
public final class AdventureAuthority implements Authority {
	private final AuthorityLookup lookup;

	private AdventureAuthority(Duration interval) {
		this.lookup = new AuthorityLookup(AdventureTranslator.AUTHORITY, interval);
	}

	/**
	 * Returns the authority of Adventure's {@link GlobalTranslator}.
	 *
	 * @return the authority
	 */
	public static @NotNull AdventureAuthority global() {
		return new AdventureAuthority(AdventureTranslator.AUTHORITY_INTERVAL);
	}

	/**
	 * Returns the authority of Adventure's {@link GlobalTranslator}, looked up again after an interval of its own,
	 * such as {@link Duration#ZERO} in tests.
	 *
	 * @param interval how long a lookup is kept
	 * @return the authority
	 */
	static @NotNull AdventureAuthority global(@NotNull Duration interval) {
		return new AdventureAuthority(interval);
	}

	@Override
	public @Nullable Value answer(@NotNull Message message, @NotNull Locale locale) {
		Translator authority = lookup.find(null);
		if (authority == null || !authority.canTranslate(message.getKey(), locale)) return null;

		return ComponentValue.of(GlobalTranslator.render(TranslatableMessage.of(message), locale));
	}
}
