package me.whereareiam.semantica.declaration;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names what a message is about by the text that says it, such as {@code crew.topic.guild}, "Guild": a word its reader
 * knows, never the name of the plugin. A key below a prefix of the same compilation must be one of its messages. On an
 * interface it holds for every message in it and in its groups that names no other. A message whose {@link Kind} is
 * {@linkplain me.whereareiam.semantica.MessageKind#isTopical() topical} needs one.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface Topic {
	/**
	 * Returns the key of the text that says the topic.
	 *
	 * @return the full key, such as {@code crew.topic.guild}
	 */
	String value();
}
