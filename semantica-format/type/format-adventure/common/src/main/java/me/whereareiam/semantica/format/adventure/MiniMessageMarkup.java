package me.whereareiam.semantica.format.adventure;

import me.whereareiam.semantica.message.Markup;
import org.jetbrains.annotations.NotNull;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * MiniMessage as the markup of a text: the tags that change how the text inside them looks or what it does. A tag that
 * shows something itself, such as {@code <newline>} or {@code <key:key.jump>}, counts as text, and so does one the
 * policy does not allow, since it is shown as written.
 *
 * <p>The Adventure adapters create it with their own tags, for the parts their renderer takes from a message.</p>
 */
public final class MiniMessageMarkup implements Markup {
	private static final Set<TagPolicy.Group> SHOWN = EnumSet.of(TagPolicy.Group.NEWLINE, TagPolicy.Group.KEYBIND,
			TagPolicy.Group.TRANSLATABLE, TagPolicy.Group.SPRITE, TagPolicy.Group.SELECTOR, TagPolicy.Group.SCORE, TagPolicy.Group.NBT);

	private final TagPolicy policy;
	private final MiniMessageTags tags;

	/**
	 * Creates the markup.
	 *
	 * @param policy the allowed groups
	 * @param tags   the tags the server's MiniMessage knows
	 */
	public MiniMessageMarkup(@NotNull TagPolicy policy, @NotNull MiniMessageTags tags) {
		this.policy = Objects.requireNonNull(policy, "policy");
		this.tags = Objects.requireNonNull(tags, "tags");
	}

	@Override
	public int end(@NotNull String text, int index) {
		WrittenTag tag = WrittenTag.at(text, index);
		if (tag == null) return index;

		TagPolicy.Group group = tags.group(tag.name());
		boolean shown = group == null || !policy.allows(group) || SHOWN.contains(group);
		return shown ? index : tag.end();
	}
}
