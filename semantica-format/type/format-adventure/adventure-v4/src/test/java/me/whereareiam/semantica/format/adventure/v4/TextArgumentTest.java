package me.whereareiam.semantica.format.adventure.v4;

import me.whereareiam.semantica.Value;
import me.whereareiam.semantica.catalog.Layer;
import me.whereareiam.semantica.common.Semantica;
import me.whereareiam.semantica.issue.Issue;
import me.whereareiam.semantica.syntax.icu.IcuSyntax;
import me.whereareiam.semantica.testing.IssueAssert;
import me.whereareiam.semantica.testing.MemorySource;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TranslatableComponent;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static me.whereareiam.semantica.format.adventure.v4.AdventureRendererTest.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

class TextArgumentTest {
	private static final Locale EN = Locale.ENGLISH;

	/**
	 * Loads Semantica's classes again, apart from these, while sharing Adventure and the JDK, as a second plugin's
	 * class loader does.
	 */
	private static URLClassLoader otherCopy() {
		ClassLoader shared = new ClassLoader(TextArgumentTest.class.getClassLoader()) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (name.startsWith("me.whereareiam.semantica.")) throw new ClassNotFoundException(name);
				return super.loadClass(name, resolve);
			}
		};
		URL format = TextArgument.class.getProtectionDomain().getCodeSource().getLocation();
		URL api = Value.class.getProtectionDomain().getCodeSource().getLocation();

		return new URLClassLoader(new URL[]{format, api}, shared);
	}

	@Test
	void readsArgumentsOfAnotherCopyOfSemantica() throws Exception {
		List<Issue> issues = new ArrayList<>();
		Semantica semantica = Semantica.builder()
				.syntax(new IcuSyntax())
				.watch(false)
				.issues(issues::add)
				.layer(Layer.of(new MemorySource("test").put(EN, "greeting", "Hello, {player}! {count, plural, one {# item} other {# items}} {day, select, monday {today} other {later}}")))
				.build();
		AdventureTranslator translator = AdventureTranslator.of(semantica, Key.key("test", "translations"));

		try (URLClassLoader other = otherCopy()) {
			Class<?> foreign = other.loadClass(TextArgument.class.getName());
			assertNotSame(TextArgument.class, foreign);

			ComponentLike player = (ComponentLike) foreign.getMethod("of", String.class, String.class).invoke(null, "player", "Ann");
			ComponentLike count = (ComponentLike) foreign.getMethod("of", String.class, Number.class).invoke(null, "count", 2);
			ComponentLike day = (ComponentLike) foreign.getMethod("of", String.class, Enum.class).invoke(null, "day", DayOfWeek.MONDAY);
			Component translated = translator.translate((TranslatableComponent) Component.translatable("greeting", player, count, day), EN);

			assertEquals("Hello, Ann! 2 items today", plain(translated));
			IssueAssert.assertNone(issues);
		}
	}

	@Test
	void readsOnlyTextArguments() {
		assertEquals(new TextArgument.Named("count", Value.number(3)), TextArgument.read(TextArgument.of("count", 3).asComponent()));
		assertNull(TextArgument.read(Component.text("count")));
		assertNull(TextArgument.read(Component.virtual(Void.class, context -> Component.text("x"))));
	}
}
