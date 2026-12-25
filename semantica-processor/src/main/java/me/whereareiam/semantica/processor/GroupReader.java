package me.whereareiam.semantica.processor;

import me.whereareiam.semantica.Message;
import me.whereareiam.semantica.declaration.Default;
import me.whereareiam.semantica.declaration.KeySegment;
import me.whereareiam.semantica.declaration.Segment;
import me.whereareiam.semantica.processor.MessageGroup.GroupMethod;
import me.whereareiam.semantica.processor.MessageGroup.Member;
import me.whereareiam.semantica.processor.MessageGroup.MessageMethod;
import me.whereareiam.semantica.processor.MessageGroup.OpenGroupMethod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;

/**
 * Reads a {@code @Messages} interface into a {@link MessageGroup}, reporting every method that does not fit: a return
 * type that is neither a message nor a group, a missing or misplaced {@code @Default}, a segment parameter of another
 * type, two methods of one key, a group that contains itself.
 */
final class GroupReader {
	private final Report report;
	private final Types types;
	private final TypeMirror message;
	private final TypeMirror string;
	private final TypeMirror keySegment;
	private final ValueKinds kinds;
	private final InterfaceMethods methods;
	private final Framings framings;
	private final Deque<TypeElement> path = new ArrayDeque<>();

	GroupReader(ProcessingEnvironment environment, Report report) {
		this.report = report;
		this.types = environment.getTypeUtils();
		this.message = environment.getElementUtils().getTypeElement(Message.class.getName()).asType();
		this.string = environment.getElementUtils().getTypeElement(String.class.getName()).asType();
		this.keySegment = environment.getElementUtils().getTypeElement(KeySegment.class.getName()).asType();
		this.kinds = new ValueKinds(environment);
		this.methods = new InterfaceMethods(types);
		this.framings = new Framings(report);
	}

	/**
	 * Reads an interface and every group below it.
	 *
	 * @param type   the interface
	 * @param prefix the prefix of its keys
	 * @return the group; methods with errors are left out
	 */
	MessageGroup read(TypeElement type, String prefix) {
		return read(type, prefix, false);
	}

	private MessageGroup read(TypeElement type, String prefix, boolean open) {
		path.push(type);
		framings.enter(type);
		List<Member> members = new ArrayList<>();
		Map<String, ExecutableElement> segments = new HashMap<>();

		for (ExecutableElement method : methods.of(type)) {
			String segment = Keys.segment(method.getSimpleName().toString());
			ExecutableElement previous = segments.putIfAbsent(segment, method);
			if (previous != null) {
				report.error(method, "Gives the key " + prefix + "." + segment + " as " + previous.getSimpleName() + " does; name one of them otherwise");
				continue;
			}

			member(method, prefix, segment, open).ifPresent(members::add);
		}

		framings.leave();
		path.pop();
		return new MessageGroup(type, prefix, List.copyOf(members), open);
	}

	private Optional<Member> member(ExecutableElement method, String prefix, String segment, boolean open) {
		if (!method.getTypeParameters().isEmpty()) {
			report.error(method, "A message method takes no type parameters");
			return Optional.empty();
		}

		TypeMirror returned = method.getReturnType();
		if (types.isSameType(returned, message)) return open ? openMessage(method, prefix, segment) : message(method, prefix, segment);
		if (group(returned) != null) return group(method, prefix, segment, open);

		report.error(method, "Returns neither a Message nor an interface of more messages");
		return Optional.empty();
	}

	private Optional<Member> message(ExecutableElement method, String prefix, String segment) {
		String key = prefix + "." + segment;
		List<? extends VariableElement> keyed = method.getParameters().stream()
				.filter(parameter -> parameter.getAnnotation(Segment.class) != null)
				.toList();
		Default declared = method.getAnnotation(Default.class);

		if (keyed.size() > 1) {
			report.error(method, "Only one parameter may be the key's segment");
			return Optional.empty();
		}

		if (keyed.isEmpty()) return withDefault(method, segment, key, declared);
		return withSegment(method, segment, key, keyed.getFirst(), declared);
	}

	// A message below a segment: its text comes from whoever names the segment, so it has no default and no segment.
	private Optional<Member> openMessage(ExecutableElement method, String prefix, String segment) {
		String key = prefix + "." + segment;
		if (method.getAnnotation(Default.class) != null) {
			report.error(method, "A message below a @Segment has no @Default; its text comes from whoever defines the segments");
			return Optional.empty();
		}

		if (method.getParameters().stream().anyMatch(parameter -> parameter.getAnnotation(Segment.class) != null)) {
			report.error(method, "A message below a @Segment takes no segment of its own");
			return Optional.empty();
		}

		return values(method, null).map(values -> new MessageMethod(method, segment, key, List.of(), null, values, framings.of(method)));
	}

	private Optional<Member> withDefault(ExecutableElement method, String segment, String key, Default declared) {
		if (declared == null) {
			report.error(method, "Has no @Default; write the text of " + key + " in the default locale");
			return Optional.empty();
		}

		if (declared.value().length == 0) {
			report.error(method, "@Default holds no line; write the text of " + key);
			return Optional.empty();
		}

		return values(method, null).map(values -> new MessageMethod(method, segment, key, List.of(declared.value()), null, values, framings.of(method)));
	}

	private Optional<Member> withSegment(ExecutableElement method, String segment, String key, VariableElement keyed, Default declared) {
		if (declared != null) {
			report.error(method, "A method with a @Segment parameter has no @Default; the texts of " + key + ".* come from whoever defines the segments");
			return Optional.empty();
		}

		TypeMirror type = keyed.asType();
		if (!types.isSameType(type, string) && !types.isAssignable(type, keySegment)) {
			report.error(keyed, "A @Segment parameter is a String or a KeySegment");
			return Optional.empty();
		}

		return values(method, keyed).map(values -> new MessageMethod(method, segment, key, List.of(), keyed, values, framings.of(method)));
	}

	/**
	 * Returns the kinds of a method's parameters other than its segment, reporting each parameter that is no value.
	 */
	private Optional<Map<String, ValueKind>> values(ExecutableElement method, @Nullable VariableElement keyed) {
		Map<String, ValueKind> values = new LinkedHashMap<>();
		boolean valid = true;
		for (VariableElement parameter : method.getParameters()) {
			if (parameter.equals(keyed)) continue;

			Optional<ValueKind> kind = kinds.of(parameter.asType());
			if (kind.isEmpty()) {
				report.error(parameter, "A message's parameter is text, a number, a date or time, a boolean, an enum, a Message or a Value; "
						+ parameter.asType() + " is none of them");
				valid = false;
				continue;
			}

			values.put(parameter.getSimpleName().toString(), kind.get());
		}

		return valid ? Optional.of(Collections.unmodifiableMap(values)) : Optional.empty();
	}

	private Optional<Member> group(ExecutableElement method, String prefix, String segment, boolean open) {
		framings.refuse(method);
		TypeElement type = group(method.getReturnType());
		if (!method.getParameters().isEmpty()) return openGroup(method, prefix, segment, type, open);

		if (path.contains(type)) {
			report.error(method, "The group " + type.getSimpleName() + " contains itself");
			return Optional.empty();
		}

		if (method.getAnnotation(Default.class) != null) {
			report.error(method, "A group has no @Default; its methods have theirs");
			return Optional.empty();
		}

		return Optional.of(new GroupMethod(method, segment, read(type, prefix + "." + segment, open)));
	}

	// A group opened by its one parameter, a @Segment: its keys are the segment's, relative until the code runs.
	private Optional<Member> openGroup(ExecutableElement method, String prefix, String segment, TypeElement type, boolean open) {
		List<? extends VariableElement> parameters = method.getParameters();
		VariableElement keyed = parameters.getFirst();
		if (parameters.size() != 1 || keyed.getAnnotation(Segment.class) == null) {
			report.error(method, "A method that returns a group takes no parameters, or one @Segment that opens the group");
			return Optional.empty();
		}

		if (open) {
			report.error(method, "A group below a @Segment opens no segment of its own");
			return Optional.empty();
		}

		if (method.getAnnotation(Default.class) != null) {
			report.error(method, "A group has no @Default; its texts come from whoever defines the segments");
			return Optional.empty();
		}

		TypeMirror segmentType = keyed.asType();
		if (!types.isSameType(segmentType, string) && !types.isAssignable(segmentType, keySegment)) {
			report.error(keyed, "A @Segment parameter is a String or a KeySegment");
			return Optional.empty();
		}

		if (path.contains(type)) {
			report.error(method, "The group " + type.getSimpleName() + " contains itself");
			return Optional.empty();
		}

		return Optional.of(new OpenGroupMethod(method, segment, prefix, keyed, read(type, "", true)));
	}

	private TypeElement group(TypeMirror type) {
		if (type.getKind() != TypeKind.DECLARED) return null;

		DeclaredType declared = (DeclaredType) type;
		TypeElement element = (TypeElement) declared.asElement();
		boolean plain = declared.getTypeArguments().isEmpty();

		return element.getKind() == ElementKind.INTERFACE && plain ? element : null;
	}
}
