package me.whereareiam.semantica.source.http;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where an {@link HttpSource} finds the manifest and the bundles below its base address, as two address templates.
 *
 * <p>A template is an address relative to the base in which placeholders stand for parts that vary:</p>
 * <ul>
 *     <li>{@code {product}}: the product, such as {@code intercept};</li>
 *     <li>{@code {locale}}: the bundle's locale tag, such as {@code pt-BR}; bundle templates only;</li>
 *     <li>{@code {hash}}: the bundle's hash in the manifest, 64 lowercase hex digits; bundle templates only.</li>
 * </ul>
 *
 * <p>The {@link #standard()} layout is the folder {@code semantica-cli bundle} writes, published as it is:
 * {@code manifest.json} and {@code {product}/{locale}.json}. A server that keeps files by their content and gives
 * the manifest a name that redirects to its current version is read with templates of its own:</p>
 *
 * <pre>{@code
 * HttpSource bundles = HttpSource.builder(URI.create("https://files.example.org/translations/"))
 *         .product("intercept")
 *         .layout(BundleLayout.of("current", "by-hash/{hash}/{locale}.json"))
 *         .build();
 * }</pre>
 *
 * <p>Either way a bundle is used only when the SHA-256 of its bytes equals the manifest's hash, and the cache keeps
 * {@code manifest.json} and {@code <product>/<locale>.json}.</p>
 *
 * @param manifest the manifest's address template
 * @param bundle   a bundle's address template
 */
public record BundleLayout(@NotNull String manifest, @NotNull String bundle) {
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]*)}");
	private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");
	private static final Pattern SHA_256 = Pattern.compile("[0-9a-f]{64}");
	private static final Set<String> MANIFEST_PLACEHOLDERS = Set.of("product");
	private static final Set<String> BUNDLE_PLACEHOLDERS = Set.of("product", "locale", "hash");

	/**
	 * Checks both templates.
	 *
	 * @throws IllegalArgumentException when a template is blank, not relative to the base, holds a placeholder it
	 *                                  may not hold or a lone brace, or when the bundle template tells locales apart
	 *                                  by neither {@code {locale}} nor {@code {hash}}
	 */
	public BundleLayout {
		Objects.requireNonNull(manifest, "manifest");
		Objects.requireNonNull(bundle, "bundle");
		check("manifest", manifest, MANIFEST_PLACEHOLDERS);
		Set<String> inBundle = check("bundle", bundle, BUNDLE_PLACEHOLDERS);
		if (!inBundle.contains("locale") && !inBundle.contains("hash"))
			throw new IllegalArgumentException("The bundle template '" + bundle + "' holds neither {locale} nor {hash}");
	}

	/**
	 * Returns the layout {@code semantica-cli bundle} writes: {@code manifest.json} and
	 * {@code {product}/{locale}.json}.
	 *
	 * @return the layout
	 */
	public static @NotNull BundleLayout standard() {
		return new BundleLayout("manifest.json", "{product}/{locale}.json");
	}

	/**
	 * Returns a layout of the given templates.
	 *
	 * @param manifest the manifest's address template, which may hold {@code {product}}
	 * @param bundle   a bundle's address template, which may hold {@code {product}}, {@code {locale}} and
	 *                 {@code {hash}}, and holds at least {@code {locale}} or {@code {hash}}
	 * @return the layout
	 * @throws IllegalArgumentException as {@link #BundleLayout(String, String)}
	 */
	public static @NotNull BundleLayout of(@NotNull String manifest, @NotNull String bundle) {
		return new BundleLayout(manifest, bundle);
	}

	/**
	 * Returns the manifest's address relative to the base.
	 *
	 * @param product the product
	 * @return the address, such as {@code manifest.json}
	 */
	public @NotNull String manifest(@NotNull String product) {
		return fill(manifest, product, null, null);
	}

	/**
	 * Returns a bundle's address relative to the base.
	 *
	 * @param product the product
	 * @param locale  the locale
	 * @param hash    the bundle's hash in the manifest
	 * @return the address, such as {@code intercept/en.json}
	 * @throws IOException when the template holds {@code {hash}} and the hash is no SHA-256 in lowercase hex
	 */
	public @NotNull String bundle(@NotNull String product, @NotNull Locale locale, @NotNull String hash) throws IOException {
		if (bundle.contains("{hash}") && !SHA_256.matcher(hash).matches())
			throw new IOException("The manifest's hash '" + hash + "' is no SHA-256");
		return fill(bundle, product, locale.toLanguageTag(), hash);
	}

	private static Set<String> check(String name, String template, Set<String> allowed) {
		if (template.isBlank() || template.startsWith("/") || SCHEME.matcher(template).find())
			throw new IllegalArgumentException("The " + name + " template '" + template + "' is no address relative to the base");

		Set<String> found = new HashSet<>();
		Matcher matcher = PLACEHOLDER.matcher(template);
		while (matcher.find()) {
			if (!allowed.contains(matcher.group(1)))
				throw new IllegalArgumentException("The " + name + " template '" + template + "' holds {" + matcher.group(1)
						+ "}; it may hold " + allowed.stream().sorted().map(p -> "{" + p + "}").toList());
			found.add(matcher.group(1));
		}
		String rest = PLACEHOLDER.matcher(template).replaceAll("");
		if (rest.contains("{") || rest.contains("}"))
			throw new IllegalArgumentException("The " + name + " template '" + template + "' holds a lone brace");
		return found;
	}

	private static String fill(String template, String product, String locale, String hash) {
		return PLACEHOLDER.matcher(template).replaceAll(match -> Matcher.quoteReplacement(switch (match.group(1)) {
			case "product" -> product;
			case "locale" -> locale;
			default -> hash;
		}));
	}
}
