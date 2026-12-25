package me.whereareiam.semantica.format.adventure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaletteTest {
	@ParameterizedTest
	@EnumSource(StyleTag.class)
	void hasALookForEveryStyle(StyleTag style) {
		assertNotNull(Palette.defaults().look(style));
		assertEquals(style, StyleTag.of(style.tag()));
	}

	@Test
	void replacesOnlyTheLooksWritten() {
		Palette palette = Palette.defaults().with(Map.of("topic", "#F38A26", "heading", "#f38a26 bold"));

		assertEquals(new Palette.Look(0xF38A26, false), palette.look(StyleTag.TOPIC));
		assertEquals(new Palette.Look(0xF38A26, true), palette.look(StyleTag.HEADING));
		assertEquals(Palette.defaults().look(StyleTag.BAD), palette.look(StyleTag.BAD));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "red", "#fff", "#F38A26 italic", "F38A26"})
	void refusesALookWrittenOtherwise(String written) {
		assertThrows(IllegalArgumentException.class, () -> Palette.Look.parse(written));
	}

	@Test
	void refusesAnUnknownStyle() {
		assertThrows(IllegalArgumentException.class, () -> Palette.defaults().with(Map.of("tpoic", "#F38A26")));
	}
}
