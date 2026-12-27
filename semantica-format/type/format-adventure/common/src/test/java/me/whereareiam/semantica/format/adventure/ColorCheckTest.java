package me.whereareiam.semantica.format.adventure;

import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.MemorySource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ColorCheckTest {
	private static final Locale EN = Locale.ENGLISH;

	@ParameterizedTest
	@ValueSource(strings = {
			"The claim <name>{name}</name> is <good>yours now</good>.",
			"  <bad>No commands found</bad>",
			"You <good>made</good> the guild <name>{name}</name>.",
			"<player>{player}</player>, <name>{name}</name>: <bad>{reason}</bad>",
			"<text>The <topic>Guild</topic> <bar>|</bar> <name>{name}</name> <soft>{note}</soft></text>",
			"<name>{name}</name>\n<good>made</good>",
			"<name>{name}</name><newline><good>made</good>",
			"<name>{name}\n</name><good>made</good>",
			"There {n, plural, =0 {is <good>no</good> area} one {is <bad>#</bad> area} other {are <bad>#</bad> areas}} of <name>{name}</name>",
			"Write \\<bad>one two three four\\</bad>."
	})
	void acceptsColoursWithPlainWordsBetween(String text) {
		assertEquals(List.of(), problems(text));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"<good>running</good>",
			"<command>[OPEN]</command>",
			" <bar>▪</bar> <name>{name}</name> <soft>{version}</soft> {state}",
			"  <number>{n}</number> areas of <name>{name}</name>",
			" <bad>☠</bad> <soft>{cause}</soft>",
			"<player>{player}</player> made the advancement {title}",
			"<heading>Arbor</heading> <bar>[{version}]</bar>",
			"<soft>It is over.</soft>",
			"{state}: <name>{name}</name>"
	})
	void acceptsWhatMayBeginInColour(String text) {
		assertEquals(List.of(), problems(text));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			<good>Made</good> the guild <name>{name}</name>.            | <good>Made</good>
			<text><bad>Not yet</bad>: {stage}</text>                    | <bad>Not yet</bad>
			- <bad>Only</bad> the owner may.                            | <bad>Only</bad>
			<name>{name}</name> is <good>yours</good>.                  | <name>{name}</name>
			' <bar>▪</bar> <warn>Slow</warn> area <name>{name}</name>'  | <warn>Slow</warn>
			{n, plural, =0 {No} other {<number>#</number>}} areas       | <number>#</number>
			""")
	void reportsAColouredFirstWord(String text, String first) {
		assertEquals(List.of(first + " begins the text; put a plain word before it"), problems(text));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			You <good>made</good> <name>{name}</name>.                   | <good>made</good> | <name>{name}</name>
			<name>{name}</name><number>{n}</number>                      | <name>{name}</name> | <number>{n}</number>
			<GOOD>made</GOOD> <soft> </soft><name>{name}</name>          | <good>made</good> | <name>{name}</name>
			<bad>no <name>{name}</name></bad>                            | <bad>no </bad> | <name>{name}</name>
			Of <name>{name}</name> {n, plural, one {is} other {<bad>#</bad>}} | <name>{name}</name> | <bad>#</bad>
			In <name>{name}</name>{n, plural, =0 {} other { of #}} <bad>x</bad> | <name>{name}</name> | <bad>x</bad>
			""")
	void reportsColoursThatTouch(String text, String first, String second) {
		assertEquals(List.of(first + " touches " + second + "; put a plain word between them"), problems(text));
	}

	@Test
	void reportsLongResults() {
		assertEquals(List.of("<bad>in a guild already</bad> marks more than 3 words; mark those that say the result"),
				problems("You are <bad>in a guild already</bad>."));
		assertEquals(List.of("<bad># of the errors</bad> marks more than 3 words; mark those that say the result"),
				problems("Found <bad>{n, plural, one {#} other {# of the errors}}</bad>."));
		assertEquals(List.of(), problems("The name <name>{name} of the old guild</name> is free."));
	}

	@Test
	void reportsEachLocalesTextsBelowItsKeys() {
		Locale russian = Locale.forLanguageTag("ru");
		try (Semantica semantica = semantica(new MemorySource("test")
				.put(EN, "game.made", "The claim <name>{name}</name> is <good>yours</good>.")
				.put(russian, "game.made", "Приват <name>{name}</name> <good>ваш</good>.")
				.put(EN, "web.made", "<name>{name}</name> <good>made</good>."))) {
			List<Issue> issues = new ColorCheck(key -> key.startsWith("game.")).check(semantica.getCatalog());

			assertEquals(1, issues.size());
			assertEquals(Issue.Kind.MARKUP, issues.getFirst().getKind());
			assertEquals("game.made", issues.getFirst().getKey());
			assertEquals(russian, issues.getFirst().getLocale());
		}
	}

	private static List<String> problems(String text) {
		return List.copyOf(ColorCheck.problems(new IcuSyntax().parse(text)));
	}

	private static Semantica semantica(MemorySource source) {
		return Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issue -> {
				})
				.layer(Layer.of(source))
				.build();
	}
}
