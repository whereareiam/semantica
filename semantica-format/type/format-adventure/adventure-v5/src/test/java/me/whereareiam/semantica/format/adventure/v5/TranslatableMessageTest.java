package me.whereareiam.semantica.format.adventure.v5;

import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.format.adventure.TagPolicy;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.MemorySource;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.translation.GlobalTranslator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static me.whereareiam.semantica.format.adventure.v5.AdventureRendererTest.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TranslatableMessageTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Locale RU = Locale.forLanguageTag("ru");
	private static final AdventureRenderer RENDERER = AdventureRenderer.of(TagPolicy.defaults());
	private static final Message LINE = Message.of("shop.line")
			.with("item", "Cogwheel")
			.with("count", 2)
			.with("state", Message.of("shop.state.open"));

	private final List<AdventureTranslator> registered = new ArrayList<>();

	@AfterEach
	void unregister() {
		registered.forEach(GlobalTranslator.translator()::removeSource);
	}

	@Test
	void theKeyAndTheNamedValuesAreTheMessages() {
		TranslatableComponent component = TranslatableMessage.of(Message.of("shop.bought").with("item", "Cogwheel").with("count", 3));

		assertEquals("shop.bought", component.key());
		assertEquals(List.of("item", "count"), component.arguments().stream()
				.map(argument -> TextArgument.read(argument.value()).name())
				.toList());
	}

	@Test
	void thePluginsTranslatorWordsItAndItsNestedMessage() {
		register(AdventureTranslator.of(shop(), Key.key("shop", "translations"), RENDERER, Duration.ZERO));

		assertEquals("2 × Cogwheel: open", plain(GlobalTranslator.render(TranslatableMessage.of(LINE), EN)));
	}

	@Test
	void theAuthorityAnswersTheMessageAndItsNestedMessageFirst() {
		register(AdventureTranslator.of(shop(), Key.key("shop", "translations"), RENDERER, Duration.ZERO));
		register(AdventureTranslator.authority(semantica(RU,
				"shop.line", "{count} × {item}: {state}",
				"shop.state.open", "открыто"), RENDERER));

		assertEquals("2 × Cogwheel: открыто", plain(GlobalTranslator.render(TranslatableMessage.of(LINE), RU)));
	}

	@Test
	void aNestedMessageInsideJoinedAndLinkedValuesIsTranslatedToo() {
		register(AdventureTranslator.of(shop(), Key.key("shop", "translations"), RENDERER, Duration.ZERO));
		Message joined = Message.of("shop.list").with("items", Value.joined(List.of(Value.nested(Message.of("shop.state.open")), Value.text(", more"))));
		Message linked = Message.of("shop.list").with("items", Value.linked(Value.nested(Message.of("shop.state.open")), Value.Link.runCommand("/shop")));

		assertEquals("Items: open, more", plain(GlobalTranslator.render(TranslatableMessage.of(joined), EN)));
		assertEquals("Items: open", plain(GlobalTranslator.render(TranslatableMessage.of(linked), EN)));
	}

	private void register(AdventureTranslator translator) {
		GlobalTranslator.translator().addSource(translator);
		registered.add(translator);
	}

	private static Semantica shop() {
		return semantica(EN,
				"shop.line", "{count} × {item}: {state}",
				"shop.state.open", "open",
				"shop.list", "Items: {items}");
	}

	private static Semantica semantica(Locale locale, String... keysAndTexts) {
		MemorySource source = new MemorySource("test");
		for (int index = 0; index < keysAndTexts.length; index += 2) source.put(locale, keysAndTexts[index], keysAndTexts[index + 1]);
		if (!locale.equals(EN)) for (int index = 0; index < keysAndTexts.length; index += 2) source.put(EN, keysAndTexts[index], keysAndTexts[index + 1]);

		return Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(source))
				.build();
	}
}
