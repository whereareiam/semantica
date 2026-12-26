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

class ResultCheckTest {
	private static final Locale EN = Locale.ENGLISH;

	@ParameterizedTest
	@ValueSource(strings = {
			"The claim <name>{name}</name> is now <good>yours</good>.",
			"Your report was <bad>not sent</bad>.",
			"<bad>No guild</bad> has that name.",
			"The role <good>no longer</good> has it.",
			"The server <warn>restarts</warn> in <number>{left} seconds</number>.",
			"<bad>{reason}</bad> and <bad>{@shop.closed}</bad>",
			"<bad>☠ {name}</bad>",
			"{count, plural, =0 {<good>no</good> slowed area} one {<bad>#</bad> slowed area} other {<bad>#</bad> slowed areas}}",
			"Write \\<bad>two words\\</bad>."
	})
	void acceptsOneWordWithItsNegation(String text) {
		assertEquals(List.of(), phrases(EN, text));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			It is <good>yours now</good>.                             | <good>yours now</good>
			You <bad>may not</bad> do this.                           | <bad>may not</bad>
			It is <bad>not a member</bad>.                            | <bad>not a member</bad>
			It is <BAD>two <name>{name}</name></BAD>.                 | <BAD>two <name>{name}</name></BAD>
			It <warn>stopped again                                    | <warn>stopped again
			Found <bad>{n, plural, one {#} other {# errors}}</bad>.   | <bad># errors</bad>
			{n, plural, one {<bad># error</bad>} other {many errors}} | <bad># error</bad>
			""")
	void reportsPhrases(String text, String phrase) {
		assertEquals(List.of(phrase), phrases(EN, text));
	}

	@Test
	void knowsTheNegationsOfTheTextsLanguage() {
		assertEquals(List.of(), phrases(Locale.forLanguageTag("ru"), "Вы <bad>не состоите</bad> в гильдии."));
		assertEquals(List.of(), phrases(Locale.forLanguageTag("de-AT"), "Du hast <bad>keine Gilde</bad>."));
		assertEquals(List.of("<bad>не состоите</bad>"), phrases(EN, "Вы <bad>не состоите</bad> в гильдии."));
	}

	@Test
	void reportsEachLocalesTextsBelowItsKeys() {
		Locale russian = Locale.forLanguageTag("ru");
		try (Semantica semantica = semantica(new MemorySource("test")
				.put(EN, "game.made", "It is now <good>yours</good>.")
				.put(russian, "game.made", "Он <good>теперь ваш</good>.")
				.put(EN, "web.made", "It is <good>yours now</good>."))) {
			List<Issue> issues = new ResultCheck(key -> key.startsWith("game.")).check(semantica.getCatalog());

			assertEquals(1, issues.size());
			assertEquals(Issue.Kind.MARKUP, issues.getFirst().getKind());
			assertEquals("game.made", issues.getFirst().getKey());
			assertEquals(russian, issues.getFirst().getLocale());
			assertEquals("<good>теперь ваш</good> marks more than the one word that says the result", issues.getFirst().getDetail());
		}
	}

	private static List<String> phrases(Locale locale, String text) {
		return List.copyOf(ResultCheck.phrases(new IcuSyntax().parse(text), locale));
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
