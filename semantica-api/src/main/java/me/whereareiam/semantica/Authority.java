package me.whereareiam.semantica;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Translations that win over an instance's own catalog, such as a network's, which another plugin holds. Before an
 * instance resolves a message, a reference ({@code {@key}}) or a nested message from its catalog, it asks the
 * authority; what the authority answers is filled in at that place as a value, and the instance's catalog is the
 * fallback for every key the authority does not have.
 *
 * <pre>{@code
 * Semantica semantica = Semantica.builder()
 *         .syntax(new IcuSyntax())
 *         .layer(Layer.of(ClasspathSource.of(ShopMessages.class, configura), Layer.DEFAULTS))
 *         .authority(AdventureAuthority.global())
 *         .build();
 * }</pre>
 *
 * <p>A text format provides it, since the authority answers in that format: Semantica's Adventure format answers with
 * the authority of Adventure's {@code GlobalTranslator}. The authority's own instance has none.</p>
 */
@FunctionalInterface
public interface Authority {
	/**
	 * No authority: every message comes from the instance's own catalog.
	 */
	Authority NONE = (message, locale) -> null;

	/**
	 * Answers a message in a reader's locale.
	 *
	 * @param message the message with its values, such as a reference with the values it is passed
	 * @param locale  the locale asked for first; the authority follows its own fallbacks
	 * @return the authority's text as a value, which a format renders as it is, or {@code null} when the authority
	 * has no text for the key
	 */
	@Nullable Value answer(@NotNull Message message, @NotNull Locale locale);
}
