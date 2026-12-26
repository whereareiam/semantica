package me.whereareiam.semantica.source.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LocaleTextsTest {
	private static final ObjectMapper JSON = new ObjectMapper();

	private final LocaleTexts texts = new LocaleTexts();

	@Test
	void joinsAFileAndTheFolderOfTheSameName() throws IOException {
		texts.add("shop", read("{'title': 'Shop', 'cart': {'empty': 'Nothing'}}"));
		texts.add("shop/cart", read("{'full': 'Full'}"));
		texts.add("", read("{'shop': {'closed': 'Closed'}}"));

		assertEquals(Optional.of(read("{'title': 'Shop', 'cart': {'empty': 'Nothing', 'full': 'Full'}, 'closed': 'Closed'}")), texts.below("shop"));
	}

	@Test
	void takesSeveralSegmentsAway() throws IOException {
		texts.add("realm/shop", read("{'title': 'Shop'}"));

		assertEquals(Optional.of(read("{'title': 'Shop'}")), texts.below("realm.shop"));
	}

	@Test
	void leavesOutWhatIsNotBelowThePrefix() throws IOException {
		texts.add("shop", read("{'title': 'Shop'}"));
		texts.add("conditions/denied/shop", read("{'closed': 'Closed'}"));

		assertEquals(Optional.of(read("{'title': 'Shop'}")), texts.below("shop"));
		assertEquals(Optional.empty(), texts.below("market"));
	}

	private static JsonNode read(String json) throws IOException {
		return JSON.readTree(json.replace('\'', '"'));
	}
}
