package me.whereareiam.semantica.processor;

import lombok.RequiredArgsConstructor;
import me.whereareiam.semantica.MessageKind;
import me.whereareiam.semantica.declaration.Kind;
import me.whereareiam.semantica.declaration.Topic;
import org.jetbrains.annotations.Nullable;

import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Pattern;

/**
 * Reads the {@code @Kind} and {@code @Topic} of messages: a method's own, else those of the interface it stands in,
 * else those of the interfaces around it.
 */
@RequiredArgsConstructor
final class Framings {
	private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)+");

	private final Report report;
	private final Deque<Framing> entered = new ArrayDeque<>();

	/**
	 * Enters an interface: what it says holds for its messages until it is left.
	 */
	void enter(TypeElement type) {
		entered.push(over(entered.isEmpty() ? Framing.NONE : entered.peek(), type));
	}

	/**
	 * Leaves the interface entered last.
	 */
	void leave() {
		entered.pop();
	}

	/**
	 * Returns the framing of a message, reporting a kind that needs a topic and has none.
	 */
	Framing of(ExecutableElement method) {
		Framing framing = over(entered.peek(), method);
		if (framing.kind() != null && framing.kind().isTopical() && framing.topic() == null)
			report.error(method, "Is of the kind " + framing.kind() + " and has no @Topic; name what it is about");

		return framing;
	}

	/**
	 * Reports a kind or topic on a method that returns a group.
	 */
	void refuse(ExecutableElement method) {
		if (method.getAnnotation(Kind.class) == null && method.getAnnotation(Topic.class) == null) return;
		report.error(method, "@Kind and @Topic of a group stand on its interface");
	}

	private Framing over(Framing outer, Element element) {
		Kind kind = element.getAnnotation(Kind.class);
		Topic topic = element.getAnnotation(Topic.class);
		if (topic != null && !KEY.matcher(topic.value()).matches())
			report.error(element, "'" + topic.value() + "' is no topic; write the key of the text that says it, such as shop.topic.order");

		return new Framing(kind == null ? outer.kind() : kind.value(), topic == null ? outer.topic() : topic.value());
	}

	/**
	 * What a message is to its reader and what it is about.
	 *
	 * @param kind  the kind, or {@code null} for a part of other messages
	 * @param topic the key of the text that says the topic, or {@code null} for none
	 */
	record Framing(@Nullable MessageKind kind, @Nullable String topic) {
		private static final Framing NONE = new Framing(null, null);
	}
}
