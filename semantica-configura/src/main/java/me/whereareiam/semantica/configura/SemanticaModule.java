package me.whereareiam.semantica.configura;

import com.fasterxml.jackson.databind.module.SimpleModule;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;

/**
 * Semantica's Jackson module for Configura: reads and writes a {@link Message} and a {@link Value}, so a model may
 * hold them as fields, such as an event a program sends to its other instances, which show it in their readers'
 * languages.
 * <pre>{@code
 * Configura configura = Config.builder()
 *         .format(Format.JSON)
 *         .module(new SemanticaModule())
 *         .build();
 *
 * byte[] sent = configura.writeBytes(Message.of("shop.bought").with("item", "Sword").with("count", 3));
 * Message received = configura.read(sent, Message.class);
 * }</pre>
 * <pre>{@code
 * {"key": "shop.bought", "values": {"item": "Sword", "count": 3}}
 * }</pre>
 * Text, numbers and booleans are written as they are, every other kind as an object that names it. What is read
 * shows the same as what was written; a whole number may come back as another Java type of the same number. A
 * {@link Value.Rendered}, such as an Adventure component, belongs to its format and cannot be written: writing it
 * fails.
 */
public final class SemanticaModule extends SimpleModule {
	/**
	 * Creates the module.
	 */
	public SemanticaModule() {
		super("Semantica");

		addSerializer(Message.class, new MessageSerializer());
		addDeserializer(Message.class, new MessageDeserializer());
		addSerializer(Value.class, new ValueSerializer());
		addDeserializer(Value.class, new ValueDeserializer());
	}
}
