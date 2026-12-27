package me.whereareiam.semantica.format.adventure;

import me.whereareiam.semantica.message.Markup;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MiniMessageMarkupTest {
	private static final MiniMessageTags TAGS = name -> Map.of(
			"name", TagPolicy.Group.STYLE,
			"gold", TagPolicy.Group.COLOR,
			"#ff0000", TagPolicy.Group.COLOR,
			"bold", TagPolicy.Group.DECORATION,
			"gradient", TagPolicy.Group.GRADIENT,
			"newline", TagPolicy.Group.NEWLINE,
			"key", TagPolicy.Group.KEYBIND,
			"click", TagPolicy.Group.CLICK
	).get(name);

	private final Markup markup = new MiniMessageMarkup(TagPolicy.defaults().allow(TagPolicy.Group.KEYBIND), TAGS);

	private void assertMarkup(String tag) {
		assertEquals(1 + tag.length(), markup.end("x" + tag + ".", 1), tag);
	}

	private void assertText(String text) {
		assertEquals(1, markup.end("x" + text + ".", 1), text);
	}

	@Test
	void aTagThatChangesHowTextLooksIsMarkup() {
		assertMarkup("<name>");
		assertMarkup("</name>");
		assertMarkup("<GOLD>");
		assertMarkup("<!bold>");
		assertMarkup("<#ff0000>");
		assertMarkup("<gradient:red:blue>");
	}

	@Test
	void aTagThatShowsSomethingIsText() {
		assertText("<newline>");
		assertText("<key:key.jump>");
	}

	@Test
	void aTagShownAsWrittenIsText() {
		assertText("<click:run_command:/spawn>");
		assertText("<gren>");
		assertText("< gold");
		assertEquals(2, markup.end("x\\<gold>", 2));
	}
}
