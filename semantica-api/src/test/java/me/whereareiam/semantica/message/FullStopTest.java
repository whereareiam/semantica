package me.whereareiam.semantica.message;

import me.whereareiam.semantica.Value;
import me.whereareiam.semantica.message.ResolvedMessage.Filled;
import me.whereareiam.semantica.message.ResolvedMessage.Linked;
import me.whereareiam.semantica.message.ResolvedMessage.Literal;
import me.whereareiam.semantica.message.ResolvedMessage.Part;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FullStopTest {
	private static final Markup NONE = (text, index) -> index;
	private static final Markup TAGS = (text, index) -> text.charAt(index) == '<' ? text.indexOf('>', index) + 1 : index;

	private static Part literal(String text) {
		return new Literal(text);
	}

	private static Part value(String text) {
		return new Filled("value", Value.text(text), text, ParsedMessage.Argument.Format.NONE, null);
	}

	private static Part linked(Part... parts) {
		return new Linked(List.of(parts), Value.Link.copy("x"));
	}

	private static String shown(Markup markup, Part... parts) {
		return FullStop.once(List.of(parts), markup).stream().map(Part::text).collect(Collectors.joining());
	}

	@Test
	void leavesOutTheFullStopAfterTheEndOfASentence() {
		assertEquals("Until 5 Jan.", shown(NONE, literal("Until "), value("5 Jan."), literal(".")));
		assertEquals("Wait... Now", shown(NONE, value("Wait..."), literal(". Now")));
		assertEquals("(Wait…)", shown(NONE, literal("("), value("Wait…"), literal(".)")));
		assertEquals("You joined Go! Hi", shown(NONE, literal("You joined "), value("Go!"), literal(". Hi")));
		assertEquals("By Who?", shown(NONE, literal("By "), value("Who?"), literal(".")));
		assertEquals("Until 5 May.", shown(NONE, literal("Until "), value("5 May"), literal(".")));
	}

	@Test
	void keepsAFullStopThatGoesOn() {
		assertEquals("J.R....", shown(NONE, value("J.R."), literal("...")));
		assertEquals("J.R..…", shown(NONE, value("J.R."), literal(".…")));
		assertEquals("Who?...", shown(NONE, value("Who?"), literal("...")));
		assertEquals("J.R..json", shown(NONE, value("J.R."), literal(".json")));
		assertEquals("J.R..7z", shown(NONE, value("J.R."), literal("."), value("7z")));
		assertEquals("J.R..яма", shown(NONE, value("J.R."), literal("."), literal("яма")));
		assertEquals("J.R. - Ann", shown(NONE, value("J.R."), literal("."), value(" - Ann")));
	}

	@Test
	void leavesOutEveryFullStopOfTextsThatEndTogether() {
		assertEquals("J.R.", shown(NONE, value("J.R."), literal("."), literal("."), value(""), literal(".")));
		assertEquals("Done.", shown(NONE, literal("Done."), value(""), literal(".")));
	}

	@Test
	void keepsWhatOneTextWritesSideBySide() {
		assertEquals("Hm.. J.R.", shown(NONE, literal("Hm.. "), value("J.R."), literal(".")));
		assertEquals("So!. J.R.", shown(NONE, literal("So!. "), value("J.R.")));
		assertEquals("...", shown(NONE, literal("...")));
	}

	@Test
	void neverChangesAValue() {
		assertEquals("J.R..", shown(NONE, value("J.R."), value(".")));
		assertEquals("Hm...", shown(NONE, literal("Hm."), value("..")));
	}

	@Test
	void looksPastMarkup() {
		Part[] parts = {literal("<b>"), value("J.R."), literal("</b><i>.</i> Hi")};

		assertEquals("<b>J.R.</b><i></i> Hi", shown(TAGS, parts));
		assertEquals("<b>J.R.</b><i>.</i> Hi", shown(NONE, parts));
		assertEquals("<b>Foxes Inc.</b>", shown(TAGS, literal("<b>Foxes Inc.</b>"), literal(".")));
	}

	@Test
	void seesWhatGoesOnPastMarkup() {
		assertEquals("J.R..<b>.</b>.", shown(TAGS, value("J.R."), literal(".<b>.</b>.")));
		assertEquals("J.R..<b>json</b>", shown(TAGS, value("J.R."), literal(".<b>json</b>")));
	}

	@Test
	void readsATagWrittenInPieces() {
		assertEquals("J.R.</red>", shown(TAGS, value("J.R."), literal("</"), literal("red"), literal(">.")));
	}

	@Test
	void reachesIntoALinkedValueAndOutOfIt() {
		assertEquals("See J.R.", shown(NONE, literal("See "), linked(literal("J."), value("R.")), literal(".")));
		assertEquals("J.R. Next", shown(NONE, value("J.R."), linked(literal(". Next"))));
		assertEquals("J.R..json", shown(NONE, linked(value("J.R."), literal(".")), literal("json")));
	}

	@Test
	void joinsLiteralsThatStandSideBySide() {
		List<Part> written = List.of(literal("You "), literal("met "), value("J.R."), literal("."), linked(literal(" Say"), literal(" hi")));

		assertEquals(List.of(literal("You met "), value("J.R."), linked(literal(" Say hi"))), FullStop.once(written, NONE));
	}
}
