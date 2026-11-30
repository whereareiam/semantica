package me.whereareiam.semantica.format.adventure.v5;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.Value;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.translation.GlobalTranslator;
import org.jetbrains.annotations.NotNull;

/**
 * A {@link Message} as a translatable component, so Adventure's {@link GlobalTranslator} words it in each reader's
 * locale: the network's authority first, then the translator of the plugin that declared it.
 *
 * <pre>{@code
 * player.sendMessage(TranslatableMessage.of(messages.reloaded(version, millis)));
 * }</pre>
 *
 * <p>Each value is a named {@link TextArgument} of its kind. A nested message is a translatable component of its own,
 * inside joined and linked values too, so whichever translator answers the outer key, of any copy of Semantica, also
 * translates the nested one; a message passed as a value would cross to another copy only as its key.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TranslatableMessage {
	/**
	 * Returns a message as a translatable component with its named values.
	 *
	 * @param message the message, such as one of a plugin's declared messages
	 * @return the component, its key the message's
	 */
	public static @NotNull TranslatableComponent of(@NotNull Message message) {
		return Component.translatable(message.getKey(), message.getValues().entrySet().stream()
				.map(value -> TextArgument.of(value.getKey(), crossing(value.getValue())))
				.toArray(ComponentLike[]::new));
	}

	// A value as it crosses to any copy of Semantica: a nested message as its own translatable component.
	private static Value crossing(Value value) {
		return switch (value) {
			case Value.Nested nested -> ComponentValue.of(of(nested.value()));
			case Value.Joined joined -> Value.joined(joined.values().stream().map(TranslatableMessage::crossing).toList());
			case Value.Linked linked -> Value.linked(crossing(linked.content()), linked.link());
			default -> value;
		};
	}
}
