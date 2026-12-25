package me.whereareiam.semantica.configura;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

/**
 * Writes a {@link Message} as its key and, when it has any, its values by name, its kind and its topic.
 */
final class MessageSerializer extends StdSerializer<Message> {
	static final String KEY = "key";
	static final String VALUES = "values";
	static final String KIND = "kind";
	static final String TOPIC = "topic";

	MessageSerializer() {
		super(Message.class);
	}

	@Override
	public void serialize(Message message, JsonGenerator generator, SerializerProvider provider) throws IOException {
		generator.writeStartObject();
		generator.writeStringField(KEY, message.getKey());

		if (!message.getValues().isEmpty()) {
			generator.writeObjectFieldStart(VALUES);
			for (Map.Entry<String, Value> value : message.getValues().entrySet())
				provider.defaultSerializeField(value.getKey(), value.getValue(), generator);
			generator.writeEndObject();
		}

		if (message.getKind() != null) generator.writeStringField(KIND, message.getKind().name().toLowerCase(Locale.ROOT));
		if (message.getTopic() != null) generator.writeStringField(TOPIC, message.getTopic());

		generator.writeEndObject();
	}
}
