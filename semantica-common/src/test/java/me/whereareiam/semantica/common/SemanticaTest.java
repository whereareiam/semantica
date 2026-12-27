package me.whereareiam.semantica.common;

import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;
import me.whereareiam.semantica.catalog.Catalog;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.message.ResolvedMessage;
import me.whereareiam.semantica.source.Source;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.IssueAssert;
import me.whereareiam.semantica.testing.MemorySource;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SemanticaTest {
	private static final Locale EN = Locale.ENGLISH;
	private static final Locale DE = Locale.GERMAN;
	private static final Locale RU = Locale.of("ru");

	private final List<Issue> issues = new ArrayList<>();

	private Semantica.Builder builder() {
		return Semantica.builder()
				.syntax(new IcuSyntax())
				.issues(issues::add);
	}

	@Test
	void higherPrioritiesWinPerKey() {
		MemorySource defaults = new MemorySource("defaults").put(EN, "a", "default a").put(EN, "b", "default b");
		MemorySource overrides = new MemorySource("overrides").put(EN, "b", "override b");

		Semantica semantica = builder()
				.layer(Layer.of(overrides, Layer.OVERRIDES))
				.layer(Layer.of(defaults))
				.build();

		assertEquals("default a", semantica.resolve(Message.of("a"), EN).plain());
		assertEquals("override b", semantica.resolve(Message.of("b"), EN).plain());
		assertEquals("overrides", semantica.getCatalog().entry(EN, "b").orElseThrow().layer());
	}

	@Test
	void aBrokenOverrideFallsBackToTheLayerBelow() {
		MemorySource defaults = new MemorySource("defaults").put(EN, "a", "fine {name}");
		MemorySource overrides = new MemorySource("overrides").put(EN, "a", "broken {name");

		Semantica semantica = builder()
				.layer(Layer.of(defaults))
				.layer(Layer.of(overrides, Layer.OVERRIDES))
				.build();

		assertEquals("fine Ann", semantica.resolve(Message.of("a").with("name", "Ann"), EN).plain());
		Issue issue = IssueAssert.assertReported(semantica.getCatalog(), Issue.Kind.SYNTAX, "a");
		assertEquals("overrides", issue.getLayer());
	}

	@Test
	void aRootMessageWinsOverTheLayersBelowItInEveryLanguage() {
		MemorySource plugin = new MemorySource("plugin").put(EN, "shop.title", "Shop").put(DE, "shop.title", "Laden");
		MemorySource network = new MemorySource("network")
				.put(Locale.ROOT, "shop.title", "{@game.market}")
				.put(EN, "game.market", "Market")
				.put(RU, "game.market", "Рынок");
		Semantica semantica = builder()
				.layer(Layer.of(plugin))
				.layer(Layer.owned("network", network, Layer.SHARED))
				.build();

		assertEquals("Market", semantica.resolve(Message.of("shop.title"), EN).plain());
		assertEquals("Рынок", semantica.resolve(Message.of("shop.title"), RU).plain());
		assertEquals("Market", semantica.resolve(Message.of("shop.title"), DE).plain());
		assertEquals(List.of(), issues);

		semantica.remove("network");
		assertEquals("Laden", semantica.resolve(Message.of("shop.title"), DE).plain());
	}

	@Test
	void aLanguagesOwnMessageWinsOverTheRootMessageOfItsLayerAndOfTheLayersBelow() {
		MemorySource network = new MemorySource("network")
				.put(Locale.ROOT, "title", "for everyone").put(EN, "title", "the network's")
				.put(Locale.ROOT, "footer", "for everyone");
		MemorySource overrides = new MemorySource("overrides").put(EN, "footer", "the server's");
		Semantica semantica = builder()
				.layer(Layer.of(network, Layer.SHARED))
				.layer(Layer.of(overrides, Layer.OVERRIDES))
				.build();

		assertEquals("the network's", semantica.resolve(Message.of("title"), EN).plain());
		assertEquals("the server's", semantica.resolve(Message.of("footer"), EN).plain());
	}

	@Test
	void aRootMessageThatIsLeftOutHidesNothing() {
		MemorySource plugin = new MemorySource("plugin")
				.put(EN, "typo", "Typo").put(EN, "missing", "Missing")
				.put(EN, "there", "There").put(EN, "back", "Back");
		MemorySource network = new MemorySource("network")
				.put(Locale.ROOT, "typo", "broken {name")
				.put(Locale.ROOT, "missing", "{@game.nowhere}")
				.put(Locale.ROOT, "there", "{@back}").put(Locale.ROOT, "back", "{@there}");
		Semantica semantica = builder().layer(Layer.of(plugin)).layer(Layer.of(network, Layer.SHARED)).build();

		assertEquals("Typo", semantica.resolve(Message.of("typo"), DE).plain());
		assertEquals("Missing", semantica.resolve(Message.of("missing"), DE).plain());
		assertEquals("There", semantica.resolve(Message.of("there"), DE).plain());
		assertEquals("Back", semantica.resolve(Message.of("back"), DE).plain());

		Catalog catalog = semantica.getCatalog();
		assertEquals(4, catalog.getIssues().size());
		IssueAssert.assertReported(catalog, Issue.Kind.SYNTAX, "typo");
		IssueAssert.assertReported(catalog, Issue.Kind.MISSING_REFERENCE, "missing");
		IssueAssert.assertReported(catalog, Issue.Kind.REFERENCE_CYCLE, "there");
		IssueAssert.assertReported(catalog, Issue.Kind.REFERENCE_CYCLE, "back");
	}

	@Test
	void ownedLayersLeaveInOneStep() {
		Semantica semantica = builder()
				.layer(Layer.of(new MemorySource("base").put(EN, "a", "base")))
				.build();

		semantica.add(
				Layer.owned("shop", new MemorySource("shop").put(EN, "shop.title", "Shop")),
				Layer.owned("shop", new MemorySource("shop extra").put(EN, "shop.extra", "Extra"))
		);
		assertTrue(semantica.has("shop.title"));
		assertTrue(semantica.has("shop.extra"));

		long revision = semantica.getCatalog().getRevision();
		semantica.remove("shop");

		assertFalse(semantica.has("shop.title"));
		assertFalse(semantica.has("shop.extra"));
		assertTrue(semantica.has("a"));
		assertEquals(revision + 1, semantica.getCatalog().getRevision());
	}

	@Test
	void replaceSwapsAnOwnersLayersAtOnce() {
		Semantica semantica = builder().build();
		semantica.add(Layer.owned("shop", new MemorySource("v1").put(EN, "shop.title", "Shop v1")));

		List<Catalog> seen = new ArrayList<>();
		semantica.onChange(seen::add);
		semantica.replace("shop", Layer.owned("shop", new MemorySource("v2").put(EN, "shop.title", "Shop v2")));

		assertEquals(1, seen.size());
		assertEquals("Shop v2", semantica.resolve(Message.of("shop.title"), EN).plain());
	}

	@Test
	void watchedSourcesReplaceTheCatalog() {
		MemorySource source = new MemorySource("live").put(EN, "a", "first");
		Semantica semantica = builder().layer(Layer.of(source)).build();
		Catalog before = semantica.getCatalog();

		source.put(EN, "a", "second").changed();

		assertEquals("second", semantica.resolve(Message.of("a"), EN).plain());
		assertEquals("first", before.entry(EN, "a").orElseThrow().source());
		semantica.close();

		source.put(EN, "a", "third").changed();
		assertEquals("second", semantica.resolve(Message.of("a"), EN).plain());
	}

	@Test
	void aFailingSourceKeepsWhatItGaveLastTime() {
		AtomicBoolean failing = new AtomicBoolean();
		Source source = new Source() {
			@Override
			public @NotNull String getName() {
				return "flaky";
			}

			@Override
			public @NotNull Content load() throws IOException {
				if (failing.get()) throw new IOException("unreachable");
				return Content.builder().put(EN, "a", "kept", null).build();
			}
		};

		Semantica semantica = builder().layer(Layer.of(source)).build();
		failing.set(true);
		semantica.reload();

		assertEquals("kept", semantica.resolve(Message.of("a"), EN).plain());
		IssueAssert.assertReported(issues, Issue.Kind.SOURCE, null, null);
	}

	@Test
	void registeredChecksRunOnTheCurrentCatalog() {
		Semantica semantica = builder().layer(Layer.of(new MemorySource("m").put(EN, "a", "x"))).build();

		Catalog catalog = semantica.check(current -> List.of(new Issue(Issue.Kind.MARKUP, "a", EN, null, null, "test")));

		IssueAssert.assertReported(catalog, Issue.Kind.MARKUP, "a");
		IssueAssert.assertReported(issues, Issue.Kind.MARKUP, "a", EN);
	}

	@Test
	void runtimeIssuesAreReportedOncePerCatalog() {
		Semantica semantica = builder().build();
		semantica.resolve(Message.of("nothing"), EN);
		semantica.resolve(Message.of("nothing"), EN);

		assertEquals(1, issues.stream().filter(issue -> issue.getKind() == Issue.Kind.MISSING_KEY).count());
	}

	@Test
	void nestedTextsResolveInTheSameLocale() {
		Semantica semantica = builder()
				.layer(Layer.of(new MemorySource("m")
						.put(EN, "item.sword", "sword")
						.put(DE, "item.sword", "Schwert")
						.put(EN, "bought", "You bought a {item}")
						.put(DE, "bought", "Du hast ein {item} gekauft")))
				.build();

		assertEquals("Du hast ein Schwert gekauft",
				semantica.resolve(Message.of("bought").with("item", Message.of("item.sword")), DE).plain());
	}

	@Test
	void formatsDatesInTheClocksZone() {
		Clock clock = Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZoneOffset.UTC);
		Semantica semantica = builder()
				.clock(clock)
				.layer(Layer.of(new MemorySource("m")
						.put(EN, "day", "{when, date, long}")
						.put(EN, "ago", "{when, time, relative}")))
				.build();

		assertEquals("November 8, 2026", semantica.resolve(Message.of("day").with("when", clock.instant()), EN).plain());
		assertEquals("3 hours ago",
				semantica.resolve(Message.of("ago").with("when", clock.instant().minusSeconds(3 * 3600)), EN).plain());
	}

	@Test
	void numbersAndDatesAreFormattedRightFromManyThreadsAtOnce() throws Exception {
		Semantica semantica = builder()
				.clock(Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZoneOffset.UTC))
				.layer(Layer.of(new MemorySource("m")
						.put(EN, "amount", "{amount, number}")
						.put(EN, "at", "{when, time, short}")))
				.build();
		Instant noon = Instant.parse("2026-11-08T12:00:00Z");
		List<String> expected = new ArrayList<>();
		List<Callable<String>> lookups = new ArrayList<>();
		for (int i = 0; i < 2000; i++) {
			int amount = i;
			Instant when = i % 2 == 0 ? noon : noon.plusSeconds(2 * 3600);
			expected.add(String.format(Locale.ENGLISH, "%,d", amount) + " " + (i % 2 == 0 ? "12:00\u202fPM" : "2:00\u202fPM"));
			lookups.add(() -> semantica.resolve(Message.of("amount").with("amount", amount), EN).plain() + " "
					+ semantica.resolve(Message.of("at").with("when", when), EN).plain());
		}

		List<String> formatted = new ArrayList<>();
		try (ExecutorService threads = Executors.newFixedThreadPool(16)) {
			for (Future<String> lookup : threads.invokeAll(lookups)) formatted.add(lookup.get());
		}

		assertEquals(expected, formatted, "each lookup gets its own number and its own time, whichever thread runs it");
	}

	@Test
	void valuesPlatformsRenderStayUnformatted() {
		Value.Rendered component = () -> "component";
		Semantica semantica = builder().layer(Layer.of(new MemorySource("m").put(EN, "a", "<{thing}>"))).build();

		var message = semantica.resolve(Message.of("a").with("thing", component), EN);
		assertEquals("<component>", message.plain());
		assertSame(component, ((me.whereareiam.semantica.message.ResolvedMessage.Filled) message.getParts().get(1)).value());
	}

	@Test
	void joinedValuesShowOneAfterAnotherEachInTheSameLocale() {
		Semantica semantica = builder()
				.layer(Layer.of(new MemorySource("m")
						.put(EN, "argument", "<{name}>")
						.put(DE, "argument", "<{name}>")
						.put(DE, "optional", "[{name}]")
						.put(DE, "line", "/{command}{arguments}")))
				.build();

		Value arguments = Value.joined(List.of(
				Value.text(" "), Value.nested(Message.of("argument").with("name", "Spieler")),
				Value.text(" "), Value.nested(Message.of("optional").with("name", "Seite"))));

		assertEquals("/warp <Spieler> [Seite]",
				semantica.resolve(Message.of("line").with("command", "warp").with("arguments", arguments), DE).plain());
		assertEquals("/warp", semantica.resolve(Message.of("line").with("command", "warp")
				.with("arguments", Value.joined(List.of())), DE).plain());
	}

	@Test
	void aLinkedValueKeepsItsContentsPartsTogetherWithItsLink() {
		Semantica semantica = builder()
				.layer(Layer.of(new MemorySource("m")
						.put(EN, "next", "<gold>Next ({page})")
						.put(EN, "line", "Page 1 {next}")))
				.build();
		Value.Link link = Value.Link.runCommand("/help 2");

		ResolvedMessage message = semantica.resolve(Message.of("line")
				.with("next", Value.linked(Value.nested(Message.of("next").with("page", 2)), link)), EN);

		assertEquals("Page 1 <gold>Next (2)", message.plain());
		ResolvedMessage.Linked linked = (ResolvedMessage.Linked) message.getParts().get(1);
		assertEquals(link, linked.link());
		assertEquals(List.of("<gold>Next (", "2", ")"), linked.parts().stream().map(ResolvedMessage.Part::text).toList());
	}

	@Test
	void aLinkedValueThatEndsInAFullStopEndsTheSentence() {
		Semantica semantica = builder()
				.layer(Layer.of(new MemorySource("m")
						.put(EN, "rules", "the rules of {guild}")
						.put(EN, "line", "Read {rules}.")))
				.build();

		ResolvedMessage message = semantica.resolve(Message.of("line")
				.with("rules", Value.linked(Value.nested(Message.of("rules").with("guild", "Foxes Inc.")), Value.Link.runCommand("/rules"))), EN);

		assertEquals("Read the rules of Foxes Inc.", message.plain());
		assertEquals(2, message.getParts().size());
	}
}
