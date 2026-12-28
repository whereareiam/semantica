package me.whereareiam.semantica.format.adventure.v5;

import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.format.adventure.Palette;
import me.whereareiam.semantica.format.adventure.TagPolicy;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.MemorySource;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.translation.GlobalTranslator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static me.whereareiam.semantica.format.adventure.v5.AdventureRendererTest.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PaletteSourceTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Palette ORANGE = Palette.defaults().with(Map.of("topic", "#F38A26 bold"));

	private final AdventureRenderer plugin = AdventureRenderer.of(TagPolicy.styles(), Duration.ZERO);
	private AdventureTranslator network;

	@AfterEach
	void unregister() {
		if (network != null) GlobalTranslator.translator().removeSource(network);
	}

	@Test
	void withoutANetworkStylesLookAsTheDefaults() {
		assertEquals(NamedTextColor.GOLD, topic(plugin).color());
	}

	@Test
	void aPluginsOwnTextFollowsTheNetworksPaletteAsItComesAndGoes() {
		assertEquals(NamedTextColor.GOLD, topic(plugin).color());

		register(AdventureRenderer.of(TagPolicy.styles(), ORANGE));
		assertEquals(TextColor.color(0xF38A26), topic(plugin).color());
		assertEquals(TextDecoration.State.TRUE, topic(plugin).decoration(TextDecoration.BOLD));

		GlobalTranslator.translator().removeSource(network);
		assertEquals(NamedTextColor.GOLD, topic(plugin).color());
	}

	@Test
	void aPaletteThatChangesReachesEveryPlugin() {
		AtomicReference<Palette> palette = new AtomicReference<>(Palette.defaults());
		register(AdventureRenderer.of(TagPolicy.styles(), palette::get));
		assertEquals(NamedTextColor.GOLD, topic(plugin).color());

		palette.set(ORANGE);
		assertEquals(TextColor.color(0xF38A26), topic(plugin).color());
	}

	@Test
	void aPluginsOwnDefaultsLastUntilANetworkHasAPalette() {
		AdventureRenderer own = AdventureRenderer.following(TagPolicy.styles(), ORANGE, Duration.ZERO);
		assertEquals(TextColor.color(0xF38A26), topic(own).color());

		register(AdventureRenderer.of(TagPolicy.styles(), Palette.defaults().with(Map.of("topic", "#81D7CB"))));
		assertEquals(TextColor.color(0x81D7CB), topic(own).color());
	}

	@Test
	void aRendererWithAPaletteKeepsIt() {
		register(AdventureRenderer.of(TagPolicy.styles(), Palette.defaults()));

		assertEquals(TextColor.color(0xF38A26), topic(AdventureRenderer.of(TagPolicy.styles(), ORANGE)).color());
	}

	@Test
	void anAuthorityWithoutAPaletteOfItsOwnHasTheDefaults() {
		register(AdventureRenderer.of(TagPolicy.styles(), Duration.ZERO));

		assertEquals(NamedTextColor.GOLD, topic(plugin).color());
	}

	@Test
	void aPolicyWithoutStylesShowsThemAsWritten() {
		Component shown = AdventureRenderer.of(TagPolicy.of(TagPolicy.Group.COLOR)).render(semantica().resolve(Message.of("line"), EN));

		assertEquals("<topic>Guild</topic>", plain(shown));
	}

	private void register(AdventureRenderer renderer) {
		network = AdventureTranslator.authority(semantica(), renderer);
		GlobalTranslator.translator().addSource(network);
	}

	private static Component topic(AdventureRenderer renderer) {
		return renderer.render(semantica().resolve(Message.of("line"), EN)).compact();
	}

	private static Semantica semantica() {
		return Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(new MemorySource("test").put(EN, "line", "<topic>Guild</topic>")))
				.build();
	}
}
