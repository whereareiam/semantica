package me.whereareiam.semantica.configura;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Reads a {@link Value} as {@link ValueSerializer} writes it.
 */
final class ValueDeserializer extends StdDeserializer<Value> {
	private static final List<String> NOT_DECIMAL = List.of("NaN", "Infinity", "-Infinity");

	ValueDeserializer() {
		super(Value.class);
	}

	@Override
	public Value deserialize(JsonParser parser, DeserializationContext context) throws IOException {
		JsonNode node = context.readTree(parser);
		if (node.isTextual()) return Value.text(node.textValue());
		if (node.isBoolean()) return Value.flag(node.booleanValue());
		if (node.isNumber()) return Value.number(node.numberValue());

		if (node.has(ValueSerializer.CHOICE)) return new Value.Choice(text(node, ValueSerializer.CHOICE, context));
		if (node.has(ValueSerializer.MESSAGE))
			return Value.nested(context.readTreeAsValue(node.get(ValueSerializer.MESSAGE), Message.class));
		if (node.has(ValueSerializer.NUMBER)) return number(text(node, ValueSerializer.NUMBER, context), context);

		return composed(node, context);
	}

	private Value composed(JsonNode node, DeserializationContext context) throws IOException {
		if (node.has(ValueSerializer.TIME)) return time(node, context);
		if (node.has(ValueSerializer.JOINED)) return joined(node.get(ValueSerializer.JOINED), context);
		if (node.has(ValueSerializer.LINKED)) return linked(node, context);

		return context.reportInputMismatch(this, "%s is no value of a message", node);
	}

	private Value number(String digits, DeserializationContext context) throws IOException {
		if (NOT_DECIMAL.contains(digits)) return Value.number(Double.valueOf(digits));

		try {
			return Value.number(new BigDecimal(digits));
		} catch (NumberFormatException exception) {
			return context.reportInputMismatch(this, "'%s' is no number", digits);
		}
	}

	private Value time(JsonNode node, DeserializationContext context) throws IOException {
		String text = text(node, ValueSerializer.TIME, context);
		String name = text(node, ValueSerializer.TYPE, context);
		TimeType type = TimeType.named(name);
		if (type == null) return context.reportInputMismatch(this, "'%s' is no type of a date or time", name);

		try {
			return Value.time(type.parse(text));
		} catch (DateTimeException exception) {
			return context.reportInputMismatch(this, "'%s' is no date or time of the type '%s'", text, name);
		}
	}

	private Value joined(JsonNode parts, DeserializationContext context) throws IOException {
		if (!parts.isArray()) return context.reportInputMismatch(this, "Joined values are not a list");

		List<Value> values = new ArrayList<>();
		for (JsonNode part : parts) values.add(context.readTreeAsValue(part, Value.class));

		return Value.joined(values);
	}

	private Value linked(JsonNode node, DeserializationContext context) throws IOException {
		String name = text(node, ValueSerializer.ACTION, context);
		Value.Link.Action action = Arrays.stream(Value.Link.Action.values())
				.filter(candidate -> candidate.name().equalsIgnoreCase(name))
				.findFirst()
				.orElse(null);
		if (action == null) return context.reportInputMismatch(this, "'%s' is no action of a link", name);

		Value content = context.readTreeAsValue(node.get(ValueSerializer.LINKED), Value.class);
		return Value.linked(content, new Value.Link(action, text(node, ValueSerializer.TARGET, context)));
	}

	private String text(JsonNode node, String field, DeserializationContext context) throws IOException {
		JsonNode text = node.path(field);
		if (!text.isTextual()) return context.reportInputMismatch(this, "'%s' of a value is no text", field);

		return text.textValue();
	}
}
