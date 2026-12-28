package me.whereareiam.semantica.format.adventure.v5;

import me.whereareiam.semantica.format.adventure.Palette;
import me.whereareiam.semantica.format.adventure.StyleTag;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.translation.Translator;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * The palette a renderer applies: always its own, or the authority's while there is one. The authority's is read again
 * after an interval, so a network that changes its palette is followed.
 */
final class PaletteSource {
	private final Supplier<Palette> own;
	private final @Nullable AuthorityLookup authority;
	private final long intervalNanos;

	private volatile @Nullable Applied applied;

	private PaletteSource(Supplier<Palette> own, @Nullable AuthorityLookup authority, Duration interval) {
		this.own = own;
		this.authority = authority;
		this.intervalNanos = interval.toNanos();
	}

	/**
	 * Returns a source of the palette a supplier returns at the time.
	 */
	static PaletteSource own(Supplier<Palette> palette) {
		return new PaletteSource(palette, null, Duration.ZERO);
	}

	/**
	 * Returns a source of the authority's palette, or of the given one without an authority.
	 */
	static PaletteSource network(Palette defaults, Duration interval) {
		return new PaletteSource(() -> defaults, new AuthorityLookup(AdventureTranslator.AUTHORITY, interval), interval);
	}

	/**
	 * Returns the palette of its own at the time.
	 */
	Palette getOwn() {
		return own.get();
	}

	/**
	 * Returns a source of its own palette only, never the authority's.
	 */
	PaletteSource standalone() {
		return own(own);
	}

	/**
	 * Returns the tags of the styles, as the palette in use says.
	 */
	TagResolver tags() {
		Applied current = applied;
		long now = System.nanoTime();
		if (current != null && authority != null && now - current.readAt() < intervalNanos) return current.tags();

		Palette palette = palette();
		if (authority == null && current != null && current.palette() == palette) return current.tags();

		boolean same = current != null && current.palette().equals(palette);
		Applied next = new Applied(palette, same ? current.tags() : tags(palette), now);
		applied = next;

		return next.tags();
	}

	private Palette palette() {
		Palette own = getOwn();
		if (authority == null) return own;

		Translator found = authority.find(null);
		return found == null ? own : StyleExchange.read(found, own);
	}

	private static TagResolver tags(Palette palette) {
		TagResolver.Builder builder = TagResolver.builder();
		for (StyleTag style : StyleTag.values())
			builder.tag(style.tag(), Tag.styling(applied -> applied.merge(StyleExchange.style(palette.look(style)))));

		return builder.build();
	}

	private record Applied(Palette palette, TagResolver tags, long readAt) {
	}
}
