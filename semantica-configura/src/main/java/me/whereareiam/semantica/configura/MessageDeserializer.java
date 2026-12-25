package me.whereareiam.semantica.configura;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.MessageKind;
import me.whereareiam.semantica.Value;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads a {@link Message} from its key, its values by name, its kind and its topic.
 */
final class MessageDeserializer extends StdDeserializer<Message> {
	MessageDeserializer() {
		super(Message.class);
	}

	@Override
	public Message deserialize(JsonParser parser, DeserializationContext context) throws IOException {
		JsonNode node = context.readTree(parser);
		JsonNode key = node.path(MessageSerializer.KEY);
		if (!key.isTextual() || key.textValue().isBlank())
			return context.reportInputMismatch(this, "A message needs a key");

		JsonNode written = node.path(MessageSerializer.VALUES);
		if (!written.isMissingNode() && !written.isObject())
			return context.reportInputMismatch(this, "The values of the message '%s' are not given by name", key.textValue());

		Map<String, Value> values = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> value : written.properties())
			values.put(value.getKey(), context.readTreeAsValue(value.getValue(), Value.class));

		return framed(Message.of(key.textValue()).with(values), node, context);
	}

	private Message framed(Message message, JsonNode node, DeserializationContext context) throws IOException {
		JsonNode written = node.path(MessageSerializer.KIND);
		if (written.isMissingNode()) return message;

		try {
			MessageKind kind = MessageKind.valueOf(written.asText().toUpperCase(Locale.ROOT));
			return kind.isTopical() ? message.as(kind, node.path(MessageSerializer.TOPIC).asText()) : message.as(kind);
		} catch (IllegalArgumentException exception) {
			return context.reportInputMismatch(this, "The message '%s' has no usable kind: %s", message.getKey(), exception.getMessage());
		}
	}
}
