package me.whereareiam.semantica.format.adventure.v4;

import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.format.adventure.TagPolicy;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.MemorySource;
import net.kyori.adventure.translation.GlobalTranslator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Locale;

import static me.whereareiam.semantica.format.adventure.v4.AdventureRendererTest.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AdventureAuthorityTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Locale RU = Locale.forLanguageTag("ru");
	private static final AdventureRenderer RENDERER = AdventureRenderer.of(TagPolicy.defaults());
	private static final Message LINE = Message.of("shop.line").with("count", 2);

	private AdventureTranslator network;

	@AfterEach
	void unregister() {
		if (network != null) GlobalTranslator.translator().removeSource(network);
	}

	@Test
	void theNetworksTextOfAReferenceIsRenderedInTheReadersLocale() {
		network = AdventureTranslator.authority(catalog(RU, "shop.title", "<gold>Магазин</gold>"), RENDERER);
		GlobalTranslator.translator().addSource(network);

		assertEquals("Магазин: 2", plain(RENDERER.render(plugin().resolve(LINE, RU))));
	}

	@Test
	void withoutTheNetworkThePluginsOwnTextIsShown() {
		assertEquals("Shop: 2", plain(RENDERER.render(plugin().resolve(LINE, RU))));
	}

	@Test
	void whatTheNetworkDoesNotHaveIsThePluginsOwn() {
		network = AdventureTranslator.authority(catalog(RU, "other.title", "Другое"), RENDERER);
		GlobalTranslator.translator().addSource(network);

		assertEquals("Shop: 2", plain(RENDERER.render(plugin().resolve(LINE, EN))));
	}

	private static Semantica plugin() {
		return Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(new MemorySource("plugin")
						.put(EN, "shop.title", "Shop")
						.put(EN, "shop.line", "{@shop.title}: {count}")))
				.authority(AdventureAuthority.global(Duration.ZERO))
				.build();
	}

	private static Semantica catalog(Locale locale, String key, String text) {
		return Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(new MemorySource("network").put(locale, key, text).put(EN, key, text)))
				.build();
	}
}
