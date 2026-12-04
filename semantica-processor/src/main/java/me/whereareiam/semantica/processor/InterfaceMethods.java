package me.whereareiam.semantica.processor;

import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Types;

/**
 * The methods a {@code @Messages} interface or group declares, inherited ones included.
 */
final class InterfaceMethods {
	private final Types types;

	InterfaceMethods(Types types) {
		this.types = types;
	}

	/**
	 * Returns the abstract methods of an interface, its own first in the order written, then those of the interfaces
	 * it extends that it does not declare again.
	 */
	List<ExecutableElement> of(TypeElement type) {
		List<ExecutableElement> methods = new ArrayList<>();
		collect(type, methods);

		return methods;
	}

	private void collect(TypeElement type, List<ExecutableElement> methods) {
		for (ExecutableElement method : ElementFilter.methodsIn(type.getEnclosedElements())) {
			if (!method.getModifiers().contains(Modifier.ABSTRACT)) continue;
			if (methods.stream().noneMatch(known -> sameSignature(known, method))) methods.add(method);
		}

		for (TypeMirror parent : type.getInterfaces())
			collect((TypeElement) types.asElement(parent), methods);
	}

	private boolean sameSignature(ExecutableElement left, ExecutableElement right) {
		if (!left.getSimpleName().equals(right.getSimpleName())) return false;
		if (left.getParameters().size() != right.getParameters().size()) return false;

		for (int index = 0; index < left.getParameters().size(); index++) {
			TypeMirror leftType = types.erasure(left.getParameters().get(index).asType());
			TypeMirror rightType = types.erasure(right.getParameters().get(index).asType());
			if (!types.isSameType(leftType, rightType)) return false;
		}

		return true;
	}
}
