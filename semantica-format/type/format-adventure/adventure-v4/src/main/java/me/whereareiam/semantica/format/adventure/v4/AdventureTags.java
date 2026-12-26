package me.whereareiam.semantica.format.adventure.v4;

import me.whereareiam.semantica.format.adventure.MiniMessageTags;
import me.whereareiam.semantica.format.adventure.StyleTag;
import me.whereareiam.semantica.format.adventure.TagPolicy;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * MiniMessage's standard tags in Adventure 4.25, by group of the {@link TagPolicy}.
 */
public final class AdventureTags implements MiniMessageTags {
	/**
	 * The tags of Adventure 4.25.
	 */
	public static final AdventureTags INSTANCE = new AdventureTags();

	/**
	 * The tags whose argument is text a client acts on, where a value is its text. A tag that shows an argument, such
	 * as a hover, reads it as MiniMessage, where a value is inserted as anywhere else.
	 */
	private static final Set<TagPolicy.Group> TEXT_ARGUMENTS = EnumSet.of(TagPolicy.Group.CLICK, TagPolicy.Group.INSERTION);

	private final Map<TagPolicy.Group, TagResolver> resolvers = new EnumMap<>(TagPolicy.Group.class);

	private AdventureTags() {
		resolvers.put(TagPolicy.Group.COLOR, StandardTags.color());
		resolvers.put(TagPolicy.Group.DECORATION, StandardTags.decorations());
		resolvers.put(TagPolicy.Group.GRADIENT, StandardTags.gradient());
		resolvers.put(TagPolicy.Group.RAINBOW, StandardTags.rainbow());
		resolvers.put(TagPolicy.Group.TRANSITION, StandardTags.transition());
		resolvers.put(TagPolicy.Group.PRIDE, StandardTags.pride());
		resolvers.put(TagPolicy.Group.SHADOW_COLOR, StandardTags.shadowColor());
		resolvers.put(TagPolicy.Group.RESET, StandardTags.reset());
		resolvers.put(TagPolicy.Group.NEWLINE, StandardTags.newline());
		resolvers.put(TagPolicy.Group.FONT, StandardTags.font());
		resolvers.put(TagPolicy.Group.KEYBIND, StandardTags.keybind());
		resolvers.put(TagPolicy.Group.TRANSLATABLE, TagResolver.resolver(StandardTags.translatable(), StandardTags.translatableFallback()));
		resolvers.put(TagPolicy.Group.SPRITE, TagResolver.resolver(StandardTags.sprite(), StandardTags.sequentialHead()));
		resolvers.put(TagPolicy.Group.SELECTOR, StandardTags.selector());
		resolvers.put(TagPolicy.Group.SCORE, StandardTags.score());
		resolvers.put(TagPolicy.Group.NBT, StandardTags.nbt());
		resolvers.put(TagPolicy.Group.CLICK, StandardTags.clickEvent());
		resolvers.put(TagPolicy.Group.HOVER, StandardTags.hoverEvent());
		resolvers.put(TagPolicy.Group.INSERTION, StandardTags.insertion());
	}

	@Override
	public @Nullable TagPolicy.Group group(@NotNull String name) {
		if (StyleTag.of(name) != null) return TagPolicy.Group.STYLE;

		for (Map.Entry<TagPolicy.Group, TagResolver> entry : resolvers.entrySet())
			if (entry.getValue().has(name)) return entry.getKey();

		return null;
	}

	/**
	 * Returns the resolver of MiniMessage's tags a policy allows. The named styles are the renderer's, by its palette.
	 *
	 * @param policy the policy
	 * @return the resolver
	 */
	public @NotNull TagResolver resolver(@NotNull TagPolicy policy) {
		TagResolver.Builder builder = TagResolver.builder();
		resolvers.forEach((group, resolver) -> {
			if (policy.allows(group)) builder.resolver(resolver);
		});

		return builder.build();
	}

	/**
	 * Returns the resolver of {@link #resolver(TagPolicy)} with the values filled into what clicks and insertions hold.
	 *
	 * @param policy the policy
	 * @param values fills the values into the text of a click or an insertion
	 * @return the resolver
	 */
	@NotNull TagResolver resolver(@NotNull TagPolicy policy, @NotNull UnaryOperator<String> values) {
		TagResolver.Builder builder = TagResolver.builder();
		resolvers.forEach((group, resolver) -> {
			if (!policy.allows(group)) return;
			builder.resolver(TEXT_ARGUMENTS.contains(group) ? new FilledTags(resolver, values) : resolver);
		});

		return builder.build();
	}
}
