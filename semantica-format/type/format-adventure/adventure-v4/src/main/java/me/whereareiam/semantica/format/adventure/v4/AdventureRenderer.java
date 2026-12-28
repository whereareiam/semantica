package me.whereareiam.semantica.format.adventure.v4;

import me.whereareiam.semantica.Value;
import me.whereareiam.semantica.format.Renderer;
import me.whereareiam.semantica.format.adventure.MarkupCheck;
import me.whereareiam.semantica.format.adventure.MiniMessageMarkup;
import me.whereareiam.semantica.format.adventure.Palette;
import me.whereareiam.semantica.format.adventure.TagPolicy;
import me.whereareiam.semantica.issue.Check;
import me.whereareiam.semantica.message.Markup;
import me.whereareiam.semantica.message.ResolvedMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders resolved messages to Adventure 4 components. Messages are MiniMessage, read with only the tags the
 * {@link TagPolicy} allows; values are inserted as placeholders, so text a player typed is shown as written and
 * never read as markup, and components are inserted as they are. In what a click or an
 * insertion holds, such as a command, a value is its text.
 *
 * <pre>{@code
 * AdventureRenderer renderer = AdventureRenderer.of(TagPolicy.defaults());
 *
 * Semantica semantica = Semantica.builder()
 *         .syntax(new IcuSyntax())
 *         .layer(Layer.of(FileSource.of(dataFolder.resolve("languages"), configura)))
 *         .check(renderer.check())
 *         .build();
 *
 * Component message = renderer.render(semantica.resolve(Message.of("shop.title"), locale));
 * }</pre>
 *
 * <p>Named styles such as {@code <player>} look as the authority's palette says while there is an authority, else as
 * {@link Palette#defaults()} does, or the palette {@link #following(TagPolicy, Palette)} was given; a renderer made
 * {@link #of(TagPolicy, Palette) of} a palette always applies that one.</p>
 *
 * <p>A {@link Rendering} adds what one reader needs, such as their placeholders, to the literal parts only.</p>
 */
public final class AdventureRenderer implements Renderer<Component> {
	private static final String PLACEHOLDER = "semantica-value-";
	private static final Pattern PLACEHOLDERS = Pattern.compile("<" + PLACEHOLDER + "(\\d+)>");
	private static final MiniMessage MINI_MESSAGE = MiniMessage.builder().tags(TagResolver.empty()).build();

	private final TagPolicy policy;
	private final PaletteSource palette;
	private final Markup markup;

	private AdventureRenderer(TagPolicy policy, PaletteSource palette) {
		this.policy = Objects.requireNonNull(policy, "policy");
		this.palette = palette;
		this.markup = new MiniMessageMarkup(policy, AdventureTags.INSTANCE);
	}

	/**
	 * Creates a renderer that applies the tags of a policy, and the authority's palette while there is one.
	 *
	 * @param policy the allowed tags
	 * @return the renderer
	 */
	public static @NotNull AdventureRenderer of(@NotNull TagPolicy policy) {
		return of(policy, AdventureTranslator.AUTHORITY_INTERVAL);
	}

	/**
	 * Creates a renderer that applies the tags of a policy and always the same palette, such as the authority's.
	 *
	 * @param policy  the allowed tags
	 * @param palette how the named styles look
	 * @return the renderer
	 */
	public static @NotNull AdventureRenderer of(@NotNull TagPolicy policy, @NotNull Palette palette) {
		Objects.requireNonNull(palette, "palette");
		return of(policy, () -> palette);
	}

	/**
	 * Creates a renderer that applies the tags of a policy and the palette a supplier returns at each rendering, such
	 * as one read again with a config.
	 *
	 * @param policy  the allowed tags
	 * @param palette returns how the named styles look now; the same palette until it changes
	 * @return the renderer
	 */
	public static @NotNull AdventureRenderer of(@NotNull TagPolicy policy, @NotNull Supplier<Palette> palette) {
		return new AdventureRenderer(policy, PaletteSource.own(Objects.requireNonNull(palette, "palette")));
	}

	/**
	 * Creates a renderer that applies the tags of a policy and the authority's palette while there is one, else a palette
	 * of its own, such as the looks a plugin has on a server without a network.
	 *
	 * @param policy   the allowed tags
	 * @param defaults how the named styles look without an authority
	 * @return the renderer
	 */
	public static @NotNull AdventureRenderer following(@NotNull TagPolicy policy, @NotNull Palette defaults) {
		return following(policy, defaults, AdventureTranslator.AUTHORITY_INTERVAL);
	}

	static AdventureRenderer following(TagPolicy policy, Palette defaults, Duration interval) {
		return new AdventureRenderer(policy, PaletteSource.network(Objects.requireNonNull(defaults, "defaults"), interval));
	}

	static AdventureRenderer of(TagPolicy policy, Duration interval) {
		return following(policy, Palette.defaults(), interval);
	}

	/**
	 * Returns this renderer with its own palette only, never the authority's.
	 */
	AdventureRenderer standalone() {
		return new AdventureRenderer(policy, palette.standalone());
	}

	/**
	 * Returns the palette this renderer has of its own.
	 */
	Palette ownPalette() {
		return palette.getOwn();
	}

	/**
	 * Returns the policy this renderer applies.
	 *
	 * @return the policy
	 */
	public @NotNull TagPolicy getPolicy() {
		return policy;
	}

	/**
	 * Returns the check of this renderer's tags for every key, to register on Semantica.
	 *
	 * @return the check
	 */
	public @NotNull Check check() {
		return check(key -> true);
	}

	/**
	 * Returns the check of this renderer's tags for some keys, when one Semantica instance also holds texts that
	 * are not MiniMessage.
	 *
	 * @param keys which keys hold MiniMessage
	 * @return the check
	 */
	public @NotNull Check check(@NotNull Predicate<String> keys) {
		return new MarkupCheck(policy, AdventureTags.INSTANCE, keys);
	}

	@Override
	public @NotNull Component render(@NotNull ResolvedMessage message) {
		return render(message, Rendering.none());
	}

	/**
	 * Renders a message with what one rendering adds, such as the reader's placeholders: its text function and its
	 * tags apply to the literal parts only, never to values.
	 *
	 * @param message   the message
	 * @param rendering what this rendering adds
	 * @return the component
	 */
	public @NotNull Component render(@NotNull ResolvedMessage message, @NotNull Rendering rendering) {
		return render(message.getParts(markup), Objects.requireNonNull(rendering, "rendering"));
	}

	/**
	 * Renders a message as separate lines, such as an item's lore: the message is split at its line breaks, and
	 * each line is read as MiniMessage of its own, so a tag ends at the end of its line. A linked value stays on the
	 * line it starts on.
	 *
	 * @param message the message
	 * @return one component per line
	 */
	public @NotNull List<Component> renderLines(@NotNull ResolvedMessage message) {
		return renderLines(message, Rendering.none());
	}

	/**
	 * Renders a message as separate lines with what one rendering adds, such as the reader's placeholders.
	 *
	 * @param message   the message
	 * @param rendering what this rendering adds
	 * @return one component per line
	 */
	public @NotNull List<Component> renderLines(@NotNull ResolvedMessage message, @NotNull Rendering rendering) {
		Objects.requireNonNull(rendering, "rendering");
		List<List<ResolvedMessage.Part>> lines = new ArrayList<>();
		List<ResolvedMessage.Part> current = new ArrayList<>();
		lines.add(current);

		for (ResolvedMessage.Part part : message.getParts(markup)) {
			if (!(part instanceof ResolvedMessage.Literal literal)) {
				current.add(part);
				continue;
			}

			String[] pieces = literal.text().split("\n", -1);
			for (int index = 0; index < pieces.length; index++) {
				if (index > 0) {
					current = new ArrayList<>();
					lines.add(current);
				}
				if (!pieces[index].isEmpty()) current.add(new ResolvedMessage.Literal(pieces[index]));
			}
		}

		return lines.stream().map(line -> render(line, rendering)).toList();
	}

	private Component render(List<ResolvedMessage.Part> parts, Rendering rendering) {
		StringBuilder template = new StringBuilder();
		List<TagResolver> values = new ArrayList<>();
		List<String> texts = new ArrayList<>();

		for (ResolvedMessage.Part part : parts) {
			switch (part) {
				case ResolvedMessage.Literal literal -> template.append(rendering.getText().apply(literal.text()));
				case ResolvedMessage.Filled filled -> {
					String name = PLACEHOLDER + values.size();
					values.add(Placeholder.component(name, component(filled)));
					texts.add(filled.text());
					template.append('<').append(name).append('>');
				}
				case ResolvedMessage.Linked linked -> {
					String name = PLACEHOLDER + values.size();
					values.add(Placeholder.component(name, render(linked.parts(), rendering).clickEvent(click(linked.link()))));
					texts.add(linked.text());
					template.append('<').append(name).append('>');
				}
			}
		}

		TagResolver tags = texts.isEmpty()
				? AdventureTags.INSTANCE.resolver(policy)
				: AdventureTags.INSTANCE.resolver(policy, argument -> fill(argument, texts));
		values.addFirst(tags);
		values.addAll(rendering.getTags());
		if (policy.allows(TagPolicy.Group.STYLE)) values.add(palette.tags());

		return MINI_MESSAGE.deserialize(template.toString(), TagResolver.resolver(values));
	}

	private static String fill(String argument, List<String> texts) {
		return PLACEHOLDERS.matcher(argument).replaceAll(match -> {
			int index = Integer.parseInt(match.group(1));
			return Matcher.quoteReplacement(index < texts.size() ? texts.get(index) : match.group());
		});
	}

	private static ClickEvent click(Value.Link link) {
		return switch (link.action()) {
			case RUN_COMMAND -> ClickEvent.runCommand(link.target());
			case SUGGEST_COMMAND -> ClickEvent.suggestCommand(link.target());
			case OPEN_URL -> ClickEvent.openUrl(link.target());
			case COPY -> ClickEvent.copyToClipboard(link.target());
		};
	}

	private static Component component(ResolvedMessage.Filled filled) {
		if (filled.value() instanceof ComponentValue component) return component.getComponent();
		return Component.text(filled.text());
	}
}
