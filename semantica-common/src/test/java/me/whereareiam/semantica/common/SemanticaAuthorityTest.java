package me.whereareiam.semantica.common;

import me.whereareiam.semantica.Authority;
import me.whereareiam.semantica.Content;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.MemorySource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SemanticaAuthorityTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Locale RU = Locale.forLanguageTag("ru");

	private final List<String> asked = new ArrayList<>();

	// The network's texts: it has shop.title alone, and shows what it was asked with.
	private final Authority network = (message, locale) -> {
		asked.add(message.getKey() + "@" + locale.toLanguageTag());
		if (!message.getKey().equals("shop.title")) return null;

		return Value.text("Магазин" + (message.getValues().isEmpty() ? "" : " " + message.getValues().keySet()));
	};

	@Test
	void aMessageTheAuthorityHasIsItsText() {
		assertEquals("Магазин", semantica(network).resolve(Message.of("shop.title"), RU).plain());
	}

	@Test
	void aReferenceTheAuthorityHasIsFilledInWithTheValuesItIsPassed() {
		Semantica semantica = semantica(network);

		assertEquals("Магазин [count, who]: 2", semantica.resolve(Message.of("shop.line").with("count", 2), RU).plain());
		assertEquals(List.of("shop.line@ru", "shop.title@ru"), asked);
	}

	@Test
	void aNestedMessageTheAuthorityHasIsItsText() {
		assertEquals("Open: Магазин", semantica(network).resolve(Message.of("shop.open").with("place", Message.of("shop.title")), RU).plain());
	}

	@Test
	void aContentsReferenceIsTheAuthoritysToo() {
		assertEquals("Welcome to Магазин", semantica(network).resolve(Content.of("Welcome to {@shop.title}"), Map.of(), List.of(RU)).plain());
	}

	@Test
	void theCatalogAnswersWhatTheAuthorityDoesNotHave() {
		assertEquals("Open: Shop", semantica(network).resolve(Message.of("shop.open").with("place", Message.of("shop.name")), EN).plain());
	}

	@Test
	void withoutAnAuthorityTheCatalogAnswersEverything() {
		assertEquals("Shop: 2", semantica(Authority.NONE).resolve(Message.of("shop.line").with("count", 2), EN).plain());
	}

	private static Semantica semantica(Authority authority) {
		MemorySource source = new MemorySource("test");
		source.put(EN, "shop.title", "Shop");
		source.put(EN, "shop.name", "Shop");
		source.put(EN, "shop.line", "{@shop.title who=count}: {count}");
		source.put(EN, "shop.open", "Open: {place}");

		return Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(source))
				.authority(authority)
				.build();
	}
}
