package me.whereareiam.semantica.declaration;

import me.whereareiam.semantica.MessageKind;
import org.jetbrains.annotations.NotNull;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Says what a message is to its reader. On an interface it holds for every message in it and in its groups that says
 * nothing else.
 *
 * <pre>{@code
 * @Topic("crew.topic.guild")
 * @Kind(MessageKind.ANSWER)
 * @Messages("crew")
 * public interface CrewMessages {
 *     TopicMessages topic();                         // topic().guild() is "Guild"
 *
 *     @Default("You joined <name>{guild}</name>.")
 *     Message joined(String guild);                  // an answer about the guild
 *
 *     @Kind(MessageKind.REFUSAL)
 *     @Default("You are <bad>already in a guild</bad>.")
 *     Message inGuildAlready();                      // a refusal about the guild
 * }
 * }</pre>
 *
 * <p>A message without a kind is a part of others, such as a word or a button, and is shown as it is.</p>
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface Kind {
	/**
	 * Returns the kind.
	 *
	 * @return the kind
	 */
	@NotNull MessageKind value();
}
