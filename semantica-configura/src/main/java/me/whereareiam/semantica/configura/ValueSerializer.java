package me.whereareiam.semantica.configura;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import me.whereareiam.semantica.Value;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Locale;

/**
 * Writes a {@link Value}: text, a number and a boolean as they are, every other kind as an object that names it.
 */
final class ValueSerializer extends StdSerializer<Value> {
	static final String NUMBER = "number";
	static final String TIME = "time";
	static final String TYPE = "type";
	static final String CHOICE = "choice";
	static final String MESSAGE = "message";
	static final String JOINED = "joined";
	static final String LINKED = "linked";
	static final String ACTION = "action";
	static final String TARGET = "target";

	ValueSerializer() {
		super(Value.class);
	}

	@Override
	public void serialize(Value value, JsonGenerator generator, SerializerProvider provider) throws IOException {
		switch (value) {
			case Value.Text text -> generator.writeString(text.value());
			case Value.Flag flag -> generator.writeBoolean(flag.value());
			case Value.Number number -> number(number.value(), generator);
			case Value.Time time -> time(time, generator);
			case Value.Choice choice -> field(CHOICE, choice.name(), generator);
			case Value.Nested nested -> {
				generator.writeStartObject();
				provider.defaultSerializeField(MESSAGE, nested.value(), generator);
				generator.writeEndObject();
			}
			case Value.Joined joined -> {
				generator.writeStartObject();
				generator.writeArrayFieldStart(JOINED);
				for (Value part : joined.values()) serialize(part, generator, provider);
				generator.writeEndArray();
				generator.writeEndObject();
			}
			case Value.Linked linked -> {
				generator.writeStartObject();
				provider.defaultSerializeField(LINKED, linked.content(), generator);
				generator.writeStringField(ACTION, linked.link().action().name().toLowerCase(Locale.ROOT));
				generator.writeStringField(TARGET, linked.link().target());
				generator.writeEndObject();
			}
			case Value.Rendered rendered -> throw JsonMappingException.from(generator,
					"The value '" + rendered.plain() + "' is already rendered by its format and cannot be written");
		}
	}

	/**
	 * Writes whole numbers and short decimals as numbers. A decimal of exact digits, and one JSON or YAML has no plain
	 * number for, is written as text in an object, so no reader rounds it or takes it for a text.
	 */
	private static void number(Number number, JsonGenerator generator) throws IOException {
		switch (number) {
			case Byte whole -> generator.writeNumber(whole.longValue());
			case Short whole -> generator.writeNumber(whole.longValue());
			case Integer whole -> generator.writeNumber(whole);
			case Long whole -> generator.writeNumber(whole);
			case BigInteger whole -> generator.writeNumber(whole);
			case BigDecimal exact -> field(NUMBER, exact.toString(), generator);
			case Float decimal -> decimal(decimal.toString(), generator);
			default -> decimal(Double.toString(number.doubleValue()), generator);
		}
	}

	private static void decimal(String digits, JsonGenerator generator) throws IOException {
		boolean plain = digits.chars().allMatch(character -> character == '-' || character == '.' || Character.isDigit(character));

		if (plain) generator.writeNumber(Double.parseDouble(digits));
		else field(NUMBER, digits, generator);
	}

	private static void time(Value.Time time, JsonGenerator generator) throws IOException {
		TimeType type = TimeType.of(time.value());
		if (type == null)
			throw JsonMappingException.from(generator, "A " + time.value().getClass().getSimpleName() + " is no date or time a message shows");

		generator.writeStartObject();
		generator.writeStringField(TIME, time.value().toString());
		generator.writeStringField(TYPE, type.getName());
		generator.writeEndObject();
	}

	private static void field(String name, String value, JsonGenerator generator) throws IOException {
		generator.writeStartObject();
		generator.writeStringField(name, value);
		generator.writeEndObject();
	}
}
