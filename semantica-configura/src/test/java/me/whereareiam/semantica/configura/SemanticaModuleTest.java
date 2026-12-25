package me.whereareiam.semantica.configura;

import me.whereareiam.configura.Config;
import me.whereareiam.configura.Configura;
import me.whereareiam.configura.type.Format;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.MessageKind;
import me.whereareiam.semantica.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SemanticaModuleTest {
	private static final List<Value> VALUES = List.of(
			Value.text("Ann"), Value.text(""), Value.text("3"), Value.text("true"), Value.text("null"), Value.text("~"),
			Value.text("<red>{name}\nnext"), Value.text("1.0E10"), Value.text("0x1F"), Value.text("2026-11-17"),
			Value.number(3), Value.number(-7), Value.number(Long.MAX_VALUE), Value.number(new BigInteger("9".repeat(30))),
			Value.number(2.5), Value.number(1.0), Value.number(new BigDecimal("2.50")), Value.number(new BigDecimal("1E+10")),
			Value.number(new BigDecimal("0.1234567890123456789")), Value.number(Double.NaN), Value.number(Double.NEGATIVE_INFINITY),
			Value.flag(true), Value.flag(false),
			Value.choice(DayOfWeek.MONDAY),
			Value.time(Instant.parse("2026-11-17T10:00:00Z")),
			Value.time(OffsetDateTime.parse("2026-11-17T10:00:00Z")),
			Value.time(ZonedDateTime.parse("2026-11-17T10:00:00+01:00[Europe/Amsterdam]")),
			Value.time(LocalDateTime.parse("2026-11-17T10:00:00")),
			Value.time(LocalDate.parse("2026-11-17")),
			Value.time(LocalTime.parse("10:00:00")),
			Value.nested(Message.of("shop.note").with("by", "Ann")),
			Value.joined(List.of()),
			Value.joined(List.of(Value.text(" "), Value.nested(Message.of("shop.page")), Value.number(2))),
			Value.linked(Value.nested(Message.of("shop.next")), Value.Link.runCommand("/shop 2")),
			Value.linked(Value.text("site"), Value.Link.openUrl("https://example.com"))
	);

	@ParameterizedTest
	@EnumSource(value = Format.class, names = {"JSON", "YAML"})
	void readsEveryKindAsItWasWritten(Format format) {
		for (Value value : VALUES) {
			Message message = Message.of("shop.bought").with("value", value).with("after", "it");
			assertEquals(message, exchange(message, format));
		}
	}

	@ParameterizedTest
	@EnumSource(value = Format.class, names = {"JSON", "YAML"})
	void readsAMessageAsAFieldOfAModel(Format format) {
		Notice notice = new Notice();
		notice.reasons = List.of(Message.of("session.closed"), Message.of("session.by").with("name", "Ann"));
		notice.value = Value.choice(DayOfWeek.MONDAY);

		Notice read = configura(format).read(configura(format).writeBytes(notice), Notice.class);
		assertEquals(notice.reasons, read.reasons);
		assertEquals(notice.value, read.value);
	}

	@ParameterizedTest
	@EnumSource(value = Format.class, names = {"JSON", "YAML"})
	void readsAMessagesKindAndTopic(Format format) {
		Message refusal = Message.of("crew.full").with("limit", 5).as(MessageKind.REFUSAL, "crew.topic.guild");
		Message hint = Message.of("claims.entered").as(MessageKind.HINT);

		assertEquals(refusal, exchange(refusal, format));
		assertEquals(hint, exchange(hint, format));
	}

	@Test
	void keepsNumbersOfOtherTypesTheSameNumber() {
		assertEquals(Value.number(3), value(Value.number(3L)));
		assertEquals(Value.number(3), value(Value.number((short) 3)));
		assertEquals(Value.number(0.1), value(Value.number(0.1f)));
		assertEquals(Value.number(new BigDecimal("1.0E+10")), value(Value.number(1e10)));
	}

	@Test
	void writesPlainValuesAsTheyAre() {
		Message message = Message.of("shop.bought").with("item", "Sword").with("count", 3).with("gift", true);

		String json = new String(configura(Format.JSON).writeBytes(message), StandardCharsets.UTF_8).replaceAll("\\s", "");
		assertEquals("{\"key\":\"shop.bought\",\"values\":{\"item\":\"Sword\",\"count\":3,\"gift\":true}}", json);
	}

	@Test
	void refusesAValueItsFormatRendered() {
		Value.Rendered rendered = () -> "Sword of Dawn";

		assertFails("already rendered", () -> configura(Format.JSON).writeBytes(Message.of("shop.bought").with("item", rendered)));
	}

	@Test
	void refusesADateFieldNoMessageShows() {
		assertFails("DayOfWeek", () -> configura(Format.JSON).writeBytes(Message.of("shop.open").with("day", Value.time(DayOfWeek.MONDAY))));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{}", "{\"key\": \" \"}", "\"shop.bought\"", "{\"key\": \"a\", \"values\": [1]}",
			"{\"key\": \"a\", \"values\": {\"x\": {}}}", "{\"key\": \"a\", \"values\": {\"x\": [1]}}", "{\"key\": \"a\", \"values\": {\"x\": null}}",
			"{\"key\": \"a\", \"values\": {\"x\": {\"number\": \"many\"}}}", "{\"key\": \"a\", \"values\": {\"x\": {\"joined\": 1}}}",
			"{\"key\": \"a\", \"values\": {\"x\": {\"time\": \"noon\", \"type\": \"time\"}}}",
			"{\"key\": \"a\", \"values\": {\"x\": {\"time\": \"10:00\", \"type\": \"clock\"}}}",
			"{\"key\": \"a\", \"values\": {\"x\": {\"linked\": \"b\", \"action\": \"jump\", \"target\": \"/c\"}}}"
	})
	void refusesWhatIsNoMessage(String json) {
		assertThrows(RuntimeException.class, () -> configura(Format.JSON).read(json.getBytes(StandardCharsets.UTF_8), Message.class));
	}

	private static void assertFails(String reason, Runnable action) {
		Throwable failure = assertThrows(RuntimeException.class, action::run);
		StringBuilder reasons = new StringBuilder();
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) reasons.append(cause.getMessage());

		assertTrue(reasons.toString().contains(reason), reasons::toString);
	}

	private static Value value(Value value) {
		return exchange(Message.of("shop.bought").with("value", value), Format.JSON).getValues().get("value");
	}

	private static Message exchange(Message message, Format format) {
		Configura configura = configura(format);
		return configura.read(configura.writeBytes(message), Message.class);
	}

	private static Configura configura(Format format) {
		return Config.builder().format(format).module(new SemanticaModule()).build();
	}

	public static class Notice {
		public List<Message> reasons;
		public Value value;
	}
}
