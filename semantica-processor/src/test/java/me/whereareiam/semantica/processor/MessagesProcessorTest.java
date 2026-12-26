package me.whereareiam.semantica.processor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesProcessorTest {
	private static final String COMMANDS = """
			package com.example;

			import me.whereareiam.semantica.Message;
			import me.whereareiam.semantica.declaration.Default;
			import me.whereareiam.semantica.declaration.Messages;

			@Messages("commands")
			public interface CommandMessages {
				@Default("<white>You must wait <gray>{time, number} seconds</gray> before using this command again.")
				Message cooldown(double time);

				@Default({"<gold>Socialismus <gray>{version}", "<gray>Reloaded in {millis, number} ms."})
				Message reloaded(String version, long millis);

				@Default("{@commands.reload.done} {count, plural, one {# file} other {# files}}")
				Message staffJoined(int count);

				Reload reload();

				interface Reload {
					@Default("Done")
					Message done();

					Settings settings();
				}

				interface Settings {
					@Default("Settings of {player}")
					Message title(String player);
				}
			}
			""";

	@TempDir
	Path output;

	private Compilation compile(String source, String... options) throws IOException {
		String name = source.contains("interface CommandMessages") ? "CommandMessages" : "Declared";
		return Compilation.of(output, Map.of("com.example." + name, source), options);
	}

	private static String messages(String body) {
		return """
				package com.example;

				import me.whereareiam.semantica.Message;
				import me.whereareiam.semantica.MessageKind;
				import me.whereareiam.semantica.declaration.Default;
				import me.whereareiam.semantica.declaration.KeySegment;
				import me.whereareiam.semantica.declaration.Kind;
				import me.whereareiam.semantica.declaration.Messages;
				import me.whereareiam.semantica.declaration.Segment;
				import me.whereareiam.semantica.declaration.Topic;

				@Messages("shop")
				public interface Declared {
				%s
				}
				""".formatted(body);
	}

	@Test
	void writesTheDefaultsOfTheDefaultLocale() throws IOException {
		Compilation compilation = compile(COMMANDS);

		assertTrue(compilation.success(), compilation.errors());
		assertEquals("""
				{
				  "cooldown": "<white>You must wait <gray>{time, number} seconds</gray> before using this command again.",
				  "reloaded": [
				    "<gold>Socialismus <gray>{version}",
				    "<gray>Reloaded in {millis, number} ms."
				  ],
				  "staff-joined": "{@commands.reload.done} {count, plural, one {# file} other {# files}}",
				  "reload": {
				    "done": "Done",
				    "settings": {
				      "title": "Settings of {player}"
				    }
				  }
				}
				""", compilation.file("META-INF/semantica/en/commands.json"));
	}

	@Test
	void writesAnImplementationWithConstantKeys() throws IOException {
		Compilation compilation = compile(COMMANDS);

		String source = compilation.file("com/example/GeneratedCommandMessages.java");
		assertTrue(source.contains("public final class GeneratedCommandMessages implements com.example.CommandMessages"), source);
		assertTrue(source.contains("me.whereareiam.semantica.Message.of(\"commands.cooldown\")\n\t\t\t\t.with(\"time\", me.whereareiam.semantica.Value.number(time))"), source);
		assertTrue(source.contains("me.whereareiam.semantica.Message.of(\"commands.reload.settings.title\")"), source);
		assertTrue(compilation.exists("com/example/GeneratedCommandMessages.class"));
	}

	@Test
	void writesTheFilesOfTheLocaleGiven() throws IOException {
		Compilation compilation = compile(COMMANDS, "-Asemantica.locale=de");

		assertTrue(compilation.exists("META-INF/semantica/de/commands.json"));
	}

	@Test
	void writesAPrefixOfSeveralSegmentsAsFolders() throws IOException {
		Compilation compilation = compile(messages("@Default(\"Vote!\") Message vote();").replace("\"shop\"", "\"chirper.vote\""));

		assertTrue(compilation.success(), compilation.errors());
		assertTrue(compilation.exists("META-INF/semantica/en/chirper/vote.json"));
	}

	@Test
	void takesASegmentParameterAsTheLastSegmentOfTheKey() throws IOException {
		Compilation compilation = compile(messages("""
				Message denied(@Segment KeySegment reason, String player);

				Message named(@Segment String name);

				@Default("{@shop.denied.cooldown}")
				Message waiting();
				"""));

		assertTrue(compilation.success(), compilation.errors());
		String source = compilation.file("com/example/GeneratedDeclared.java");
		assertTrue(source.contains("Message.of(\"shop.denied.\" + reason.segment())\n\t\t\t\t.with(\"player\", me.whereareiam.semantica.Value.text(player))"), source);
		assertTrue(source.contains("Message.of(\"shop.named.\" + name)"), source);
		assertEquals("{\n  \"waiting\": \"{@shop.denied.cooldown}\"\n}\n", compilation.file("META-INF/semantica/en/shop.json"));
	}

	@Test
	void opensAGroupWithASegmentThatTakesTheMethodsPlace() throws IOException {
		Compilation compilation = compile(messages("""
				Product product(@Segment String id);

				@Default("Also see {@shop.yui.name}")
				Message hint();

				interface Product {
					Message name();

					Message description(String reader);

					Links links();
				}

				interface Links {
					Message site();
				}
				"""));

		assertTrue(compilation.success(), compilation.errors());
		String source = compilation.file("com/example/GeneratedDeclared.java");
		assertTrue(source.contains("return new Group0(\"shop.\" + id);"), source);
		assertTrue(source.contains("Message.of(prefix + \".name\")"), source);
		assertTrue(source.contains("Message.of(prefix + \".description\")\n\t\t\t\t\t.with(\"reader\""), source);
		assertTrue(source.contains("this.links = new Group1(prefix);"), source);
		assertTrue(source.contains("Message.of(prefix + \".links.site\")"), source);
		assertEquals("{\n  \"hint\": \"Also see {@shop.yui.name}\"\n}\n", compilation.file("META-INF/semantica/en/shop.json"));
	}

	@Test
	void givesAMessageItsKindAndTheTopicOfItsInterface() throws IOException {
		Compilation compilation = compile(messages("""
				@Default("Open") Message state();

				Topics topic();

				Guild guild();

				interface Topics {
					@Default("Guild") Message guild();
					@Default("Roles") Message roles();
				}

				@Topic("shop.topic.guild")
				@Kind(MessageKind.ANSWER)
				interface Guild {
					@Default("Joined") Message joined();

					@Kind(MessageKind.REFUSAL)
					@Default("Full at {limit}") Message full(int limit);

					@Kind(MessageKind.HINT)
					@Default("Near") Message near();

					Roles roles();
				}

				interface Roles {
					@Topic("shop.topic.roles")
					@Default("Given") Message given();
				}
				"""));

		assertTrue(compilation.success(), compilation.errors());
		String source = compilation.file("com/example/GeneratedDeclared.java");
		assertTrue(source.contains("Message.of(\"shop.state\");"), source);
		assertTrue(source.contains("Message.of(\"shop.guild.joined\")\n\t\t\t\t\t.as(me.whereareiam.semantica.MessageKind.ANSWER, \"shop.topic.guild\");"), source);
		assertTrue(source.contains(".as(me.whereareiam.semantica.MessageKind.REFUSAL, \"shop.topic.guild\");"), source);
		assertTrue(source.contains(".as(me.whereareiam.semantica.MessageKind.HINT);"), source);
		assertTrue(source.contains(".as(me.whereareiam.semantica.MessageKind.ANSWER, \"shop.topic.roles\");"), source);
	}

	@Test
	void failsOnAKindWithoutATopicAndOnOnesOfAGroupMethod() throws IOException {
		Compilation compilation = compile(messages("""
				@Kind(MessageKind.REFUSAL)
				@Default("Full") Message full();

				@Topic("two words")
				@Default("Near") Message near();

				@Topic("shop.topic.guild")
				Guild guild();

				interface Guild {
					@Default("Joined") Message joined();
				}
				"""));

		assertFalse(compilation.success());
		assertTrue(compilation.errors().contains("Is of the kind REFUSAL and has no @Topic"), compilation.errors());
		assertTrue(compilation.errors().contains("'two words' is no topic"), compilation.errors());
		assertTrue(compilation.errors().contains("@Kind and @Topic of a group stand on its interface"), compilation.errors());
	}

	@Test
	void failsOnATopicNoMethodDeclares() throws IOException {
		Compilation compilation = compile(messages("""
				@Topic("shop.topic.gild") @Kind(MessageKind.ANSWER)
				@Default("Joined") Message joined();

				@Topic("network.topic.guild") @Kind(MessageKind.ANSWER)
				@Default("Left") Message left();
				"""));

		assertTrue(compilation.errors().contains("The topic shop.topic.gild of shop.joined is a text no method of shop declares"), compilation.errors());
		assertFalse(compilation.errors().contains("network.topic.guild"), compilation.errors());
	}

	@Test
	void styledDefaultsUseNamedStylesAndMarkWhatWasRefused() throws IOException {
		String declared = """
				Topics topic();

				interface Topics {
					@Default("Guild") Message guild();
				}

				@Topic("shop.topic.guild") @Kind(MessageKind.REFUSAL)
				@Default("You are <bad>already</bad> in a guild.") Message inGuild();

				@Topic("shop.topic.guild") @Kind(MessageKind.REFUSAL)
				@Default("Your <bad>place</bad> <name>{guild}</name> is full.") Message full(String guild);

				@Topic("shop.topic.guild") @Kind(MessageKind.REFUSAL)
				@Default("You are in no guild.") Message notInGuild();

				@Topic("shop.topic.guild") @Kind(MessageKind.WARNING)
				@Default("Your guild <good>stays</good>.") Message stays();

				@Default("<aqua>{name}</aqua>") Message coloured(String name);
				""";

		assertTrue(compile(messages(declared)).success());

		Compilation styled = compile(messages(declared), "-Asemantica.styled=true");
		assertFalse(styled.success());
		assertFalse(styled.errors().contains("shop.in-guild"), styled.errors());
		assertTrue(styled.errors().contains("The REFUSAL shop.not-in-guild marks nothing as <bad>"), styled.errors());
		assertTrue(styled.errors().contains("The WARNING shop.stays marks nothing as <warn>"), styled.errors());
		assertTrue(styled.errors().contains("The default of shop.coloured uses <aqua>"), styled.errors());
		assertTrue(styled.errors().contains("In the default of shop.full, <bad>place</bad> touches <name>{guild}</name>"), styled.errors());
	}

	@Test
	void styledFarewellsOpenWithWhatHappened() throws IOException {
		Compilation styled = compile(messages("""
				@Kind(MessageKind.FAREWELL)
				@Default("<topic>You are banned</topic>\\n\\nFor <name>{reason}</name>.") Message banned(String reason);

				@Kind(MessageKind.FAREWELL)
				@Default({"<topic>The shop is full</topic>", "", "<soft>Try again later.</soft>"}) Message full();

				@Kind(MessageKind.FAREWELL)
				@Default("The shop is <bad>closed</bad>.") Message closed();

				@Kind(MessageKind.FAREWELL)
				@Default("<topic>Moving</topic>\\nThe shop moves.") Message moving();
				"""), "-Asemantica.styled=true");

		assertFalse(styled.errors().contains("shop.banned"), styled.errors());
		assertFalse(styled.errors().contains("shop.full"), styled.errors());
		assertTrue(styled.errors().contains("The FAREWELL shop.closed does not open with what happened"), styled.errors());
		assertTrue(styled.errors().contains("The FAREWELL shop.moving does not open with what happened"), styled.errors());
	}

	@Test
	void failsOnMisplacedDeclarationsBelowASegment() throws IOException {
		Compilation compilation = compile(messages("""
				Product product(@Segment String id);

				Product twice(@Segment String id, String other);

				Product plain(String id);

				interface Product {
					@Default("Socialismus")
					Message name();

					Message denied(@Segment String reason);

					Product inner(@Segment String id);
				}
				"""));

		assertFalse(compilation.success());
		assertTrue(compilation.errors().contains("A message below a @Segment has no @Default"), compilation.errors());
		assertTrue(compilation.errors().contains("A message below a @Segment takes no segment of its own"), compilation.errors());
		assertTrue(compilation.errors().contains("A group below a @Segment opens no segment of its own"), compilation.errors());
		assertTrue(compilation.errors().contains("takes no parameters, or one @Segment that opens the group"), compilation.errors());
	}

	@Test
	void failsOnAnArgumentWithoutParameter() throws IOException {
		Compilation compilation = compile(messages("@Default(\"Bought {item}\") Message bought(String name);"));

		assertFalse(compilation.success());
		assertTrue(compilation.errors().contains("{item} has no parameter; the parameters of shop.bought are [name]"), compilation.errors());
		assertFalse(compilation.exists("META-INF/semantica/en/shop.json"));
	}

	@Test
	void warnsOfAParameterNoArgumentUses() throws IOException {
		Compilation compilation = compile(messages("@Default(\"Bought\") Message bought(String item);"));

		assertTrue(compilation.success(), compilation.errors());
		assertTrue(compilation.warnings().contains("The parameter item is used by no argument"), compilation.warnings());
	}

	@Test
	void failsOnAPluralOrNumberOverAnotherType() throws IOException {
		Compilation compilation = compile(messages("""
				@Default("{count, plural, one {# item} other {# items}}") Message items(String count);
				@Default("{price, number}") Message price(boolean price);
				@Default("{when, date}") Message when(java.time.Instant when);
				"""));

		assertTrue(compilation.errors().contains("The plural {count} needs a number, but the parameter is a text"), compilation.errors());
		assertTrue(compilation.errors().contains("{price, number} cannot format the parameter, a boolean"), compilation.errors());
		assertFalse(compilation.errors().contains("{when"), compilation.errors());
	}

	@Test
	void failsOnAParameterThatIsNoValue() throws IOException {
		Compilation compilation = compile(messages("@Default(\"Bought {item}\") Message bought(Object item);"));

		assertFalse(compilation.success());
		assertTrue(compilation.errors().contains("java.lang.Object is none of them"), compilation.errors());
	}

	@Test
	void passesEachParameterAsItsKindOfValue() throws IOException {
		Compilation compilation = compile(messages("""
				@Default("{day} {at, date} {open} {said} {item}") Message opened(java.time.DayOfWeek day, java.util.Date at, boolean open, StringBuilder said, me.whereareiam.semantica.Message item);
				"""));
		String source = compilation.file("com/example/GeneratedDeclared.java");

		assertTrue(compilation.success(), compilation.errors());
		assertTrue(source.contains(".with(\"day\", me.whereareiam.semantica.Value.choice(day))"), source);
		assertTrue(source.contains(".with(\"at\", me.whereareiam.semantica.Value.time(at))"), source);
		assertTrue(source.contains(".with(\"open\", me.whereareiam.semantica.Value.flag(open))"), source);
		assertTrue(source.contains(".with(\"said\", me.whereareiam.semantica.Value.text(String.valueOf(said)))"), source);
		assertTrue(source.contains(".with(\"item\", me.whereareiam.semantica.Value.nested(item))"), source);
	}

	@Test
	void failsOnASyntaxError() throws IOException {
		Compilation compilation = compile(messages("@Default(\"Bought {item\") Message bought(String item);"));

		assertTrue(compilation.errors().contains("The default of shop.bought is no valid message"), compilation.errors());
	}

	@Test
	void failsOnAReferenceToAnUndeclaredKeyOfItsOwnPrefixes() throws IOException {
		Compilation compilation = compile(messages("""
				@Default("{@shop.missing} {@other.key}") Message bought();
				"""));

		assertTrue(compilation.errors().contains("references {@shop.missing}, which no method of shop declares"), compilation.errors());
		assertFalse(compilation.errors().contains("other.key"), compilation.errors());
	}

	@Test
	void failsOnAMethodWithoutDefault() throws IOException {
		Compilation compilation = compile(messages("Message bought();"));

		assertTrue(compilation.errors().contains("Has no @Default; write the text of shop.bought"), compilation.errors());
	}

	@Test
	void failsOnTwoMethodsOfOneKey() throws IOException {
		Compilation compilation = compile(messages("""
				@Default("a") Message bought();
				@Default("{count}") Message bought(int count);
				"""));

		assertTrue(compilation.errors().contains("Gives the key shop.bought as bought does"), compilation.errors());
	}

	@Test
	void failsOnMisplacedDeclarations() throws IOException {
		Compilation compilation = compile(messages("""
				@Default("a") String name();
				@Default("a") Message denied(@Segment String reason);
				Message wrong(@Segment int reason);
				"""));

		assertTrue(compilation.errors().contains("Returns neither a Message nor an interface of more messages"), compilation.errors());
		assertTrue(compilation.errors().contains("A method with a @Segment parameter has no @Default"), compilation.errors());
		assertTrue(compilation.errors().contains("A @Segment parameter is a String or a KeySegment"), compilation.errors());
	}

	@Test
	void failsOnAGroupThatContainsItself() throws IOException {
		Compilation compilation = compile(messages("Declared again();"));

		assertTrue(compilation.errors().contains("The group Declared contains itself"), compilation.errors());
	}

	@Test
	void failsOnAnInvalidPrefix() throws IOException {
		Compilation compilation = compile(messages("@Default(\"a\") Message a();").replace("\"shop\"", "\"shop..x\""));

		assertTrue(compilation.errors().contains("'shop..x' is no key prefix"), compilation.errors());
	}
}
