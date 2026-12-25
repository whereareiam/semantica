package me.whereareiam.semantica.cli;

import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.IssueAssert;
import me.whereareiam.semantica.testing.MemorySource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinecraftIcuCheckTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Locale RU = Locale.forLanguageTag("ru");

	private final Semantica semantica = Semantica.builder()
			.syntax(new IcuSyntax())
			.watch(false)
			.issues(issue -> {
			})
			.layer(Layer.of(new MemorySource("test")
					.put(EN, "mod.players", "{count, plural, one {# player} other {# players}}")
					.put(RU, "mod.players", "{count, plural, one {# игрок} few {# игрока} many {# игроков} other {# игрока}}")
					.put(EN, "mod.owner", "{player}'s claim, {share}% left")
					.put(EN, "mod.title", "Don't press 100%")
					.put(EN, "mod.quoted", "It''s a '{' brace")
					.put(EN, "mod.quoted.filled", "'{'{name}'}'")
					.put(EN, "mod.old", "%s of %2$s, 5%%")
					.put(RU, "mod.owner", "Приват игрока %s, {player} {share}")
					.put(EN, "mod.reference", "{@mod.title}!")
					.put(EN, "other.old", "%s")))
			.build();

	private List<Issue> issues(String key, Locale locale) {
		return new MinecraftIcuCheck(key1 -> key1.startsWith("mod.")).check(semantica.getCatalog()).stream()
				.filter(issue -> key.equals(issue.getKey()) && locale.equals(issue.getLocale()))
				.toList();
	}

	@Test
	void acceptsNamedValuesPluralsAndTextsThatReadAlikeInBoth() {
		assertTrue(issues("mod.players", EN).isEmpty());
		assertTrue(issues("mod.players", RU).isEmpty());
		assertTrue(issues("mod.owner", EN).isEmpty());
		assertTrue(issues("mod.title", EN).isEmpty());
	}

	@Test
	void reportsQuotingOnlyWhereTheGameShowsTheTextItself() {
		Issue quoted = IssueAssert.assertReported(issues("mod.quoted", EN), Issue.Kind.MARKUP, "mod.quoted", EN);

		assertTrue(quoted.getDetail().contains("as written"), quoted::getDetail);
		assertTrue(issues("mod.quoted.filled", EN).isEmpty());
	}

	@Test
	void reportsMinecraftsOwnSpecifiers() {
		List<String> details = issues("mod.old", EN).stream().map(Issue::getDetail).toList();

		assertEquals(3, details.size(), details::toString);
		assertTrue(details.get(0).startsWith("%s is a format specifier"), details::toString);
		assertTrue(details.get(1).startsWith("%2$s is a format specifier"), details::toString);
		assertTrue(details.get(2).startsWith("%% is a format specifier"), details::toString);
		assertEquals(1, issues("mod.owner", RU).size());
	}

	@Test
	void reportsReferences() {
		Issue reference = IssueAssert.assertReported(issues("mod.reference", EN), Issue.Kind.MARKUP, "mod.reference", EN);

		assertTrue(reference.getDetail().contains("no references"), reference::getDetail);
	}

	@Test
	void leavesOtherKeysAlone() {
		assertTrue(issues("other.old", EN).isEmpty());
	}
}
