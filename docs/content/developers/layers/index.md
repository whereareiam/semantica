---
title: Layers and sources
description: Where translations come from, which wins, and how plugins add and remove their own.
---

A Semantica instance merges layers. Each layer has a source, which reads translations, a priority and optionally an owner. For each key and locale, the layer with the highest priority that has the key wins; between equal priorities, the layer added last wins. A message of the [root locale](../../format/fallback/index.md#the-root-locale) is the same in every language, so it also wins over what the layers below its own have for the key, in every locale.

| Priority | Constant | For |
| --- | --- | --- |
| 0 | `Layer.DEFAULTS` | Default texts. |
| 100 | `Layer.SHARED` | An organisation's bundles. |
| 200 | `Layer.OVERRIDES` | The server's own texts, such as its languages folder when bundles are also used. |

A message with a syntax error does not win: the next layer with a valid message for the key is used, and the error is reported.

## The languages folder

`FileSource` reads the layout of [Files](../../format/files/index.md) from a folder on disk, through a Configura 2.1.0 instance, and watches it:

```java
FileSource languages = FileSource.of(dataFolder.resolve("languages"), configura);
```

Saving files reloads the layer once things have been quiet for a moment. A folder that does not exist has no translations and is read once it is created.

The folder `all` holds messages that are the same in every language, the root locale, such as one an administrator writes to link a plugin's key to the organisation's texts: `identica.login.failed: "{@game.prefix} {@game.account.login-failed}"`. Readers then see the organisation's text in their own language and no longer the one the plugin's jar declares, a layer below. Name it otherwise with `FileSource.of(folder, configura, "neutral")`. A source of your own puts such messages under `Locale.ROOT`.

A locale may also be [one file](../../format/files/index.md#locale-files), `languages/en.yml`, whose first names are what the files of `languages/en/` would be called.

A folder that holds other things beside the locales, such as rule files, another layer's folder or a file whose name reads as a language tag (`app.json`), names those to skip; they are neither read, nor reported as "no locale", nor watched:

```java
FileSource shared = FileSource.builder(dataFolder.resolve("translations"), configura)
        .skip("rules", "local")
        .build();
FileSource local = FileSource.builder(dataFolder.resolve("translations/local"), configura)
        .skip("rules")
        .rootFolder("all")
        .build();
```

Folders that only group other folders add no key segment when they are named as grouping, by their path inside a locale folder. They are honoured in every locale folder, `all` included:

```java
FileSource repository = FileSource.builder(dataFolder.resolve("translations"), configura)
        .grouping("web", "game/extras")
        .build();
```

`en/web/website/community/forum.json` then holds `website.community.forum.*`, and a file directly in a grouping folder takes its own name as if it lay one level up: `en/web/common.json` holds `common.*`, beside `en/web/common/buttons.json` with `common.buttons.*`. With `game/extras`, `game` still adds its segment: `en/game/extras/pets.json` holds `game.pets.*`. Two files that give the same key are reported like any key written twice.

A path ending in `/**` groups everything below its folder, the files' own names included, so those files hold whole keys while the folder itself still adds its segment. With `.grouping("game/client/**")`, `en/game/client/items/blocks.json` holding `"block.create.cogwheel": "Cogwheel"` gives `game.client.block.create.cogwheel`: the tree is named for translators, the keys stay Minecraft's.

The folder holds the plugin's own texts: administrators change them there or add other languages, and Semantica only reads the folder. So that administrators find every text to change, the plugin writes the defaults its jar declares into the folder where a file is missing, in the format of its Configura, before it builds Semantica:

```java
ClasspathSource defaults = ClasspathSource.of(CommandMessages.class, configura);
defaults.writeMissing(dataFolder.resolve("languages"));     // en/commands.json of the jar becomes en/commands.yml
```

A file the folder has, in any format, is left as it is, so an administrator's texts are never overwritten. A locale the folder keeps in one file, such as `en.yml`, gets no folder beside it.

A folder that belongs to one owner, such as an add-on's, already says whose texts it holds. With the prefix all of the owner's keys share, the defaults become one file per locale, and neither its name nor its content repeats the owner:

```java
Path languages = addonsFolder.resolve("shop/languages");
ClasspathSource.of(ShopMessages.class, configura).writeMissing(languages, "shop");     // en/shop.json of the jar becomes en.yml
semantica.add(Layer.owned("shop", FileSource.builder(languages, configura).prefix("shop").build()));
```

`en.yml` with `title: "Shop"` then holds `shop.title`. A default whose key does not start with the prefix stays in the jar alone, since the folder could never change it; an administrator changes it in a folder read without the prefix, such as the host's own.

## The defaults in a jar

`ClasspathSource` reads the default files the `semantica-processor` writes for a plugin's [declared messages](../messages/index.md), from `META-INF/semantica/` of the jar, or the folder of classes, that holds the class given:

```java
Semantica semantica = Semantica.builder()
        .syntax(new IcuSyntax())
        .layer(Layer.of(ClasspathSource.of(CommandMessages.class, configura), Layer.DEFAULTS))
        .layer(Layer.of(FileSource.of(dataFolder.resolve("languages"), configura), Layer.OVERRIDES))
        .build();
```

It reads nothing another jar on the same class loader carries, so an add-on reads only its own defaults. The folders and files follow the same layout as a languages folder, `all` included. The texts of a jar never change while it runs, so the source is not watched.

## An organisation's bundles

`HttpSource` downloads the bundles an organisation's translations repository builds (see [Bundles](../../format/bundles/index.md)):

```java
import me.whereareiam.semantica.source.http.HttpSource;

HttpSource bundles = HttpSource.builder(URI.create("https://translations.example.org/bundles/"))
        .product("intercept")
        .prefixes("game", "realm.vanilla")
        .locales(Set.of(Locale.ENGLISH, Locale.forLanguageTag("ru"), Locale.forLanguageTag("de")))
        .interval(Duration.ofMinutes(5))
        .cache(dataFolder.resolve("cache/translations"))
        .build();

Semantica semantica = Semantica.builder()
        .syntax(new IcuSyntax())
        .layer(Layer.of(bundles, Layer.SHARED))
        .layer(Layer.of(FileSource.of(dataFolder.resolve("languages"), configura), Layer.OVERRIDES))
        .build();
```

The source downloads the product's bundles for the enabled locales, their base languages and the default locale, checks each against the manifest's SHA-256, and polls the manifest; when its revision changes, Semantica loads the layer again and only changed bundles are downloaded. With `cache`, the last bundles are kept on disk and used when the server cannot be reached at start.

When the server cannot be reached later, Semantica keeps the bundles it has and reports a `source` issue.

By default the source reads the folder `semantica-cli bundle` writes, published as it is: `manifest.json` and `{product}/{locale}.json`. A server that publishes the same files at other addresses is read with a `BundleLayout` of its own templates:

```java
import me.whereareiam.semantica.source.http.BundleLayout;

HttpSource bundles = HttpSource.builder(URI.create("https://files.example.org/translations/"))
        .product("intercept")
        .layout(BundleLayout.of("current", "by-hash/{hash}/{locale}.json"))
        .cache(dataFolder.resolve("cache/translations"))
        .build();
```

The manifest is then read at `current` below the base, following a redirect, and each bundle at `by-hash/<hash>/<locale>.json` with the hash the manifest lists for it. The manifest template may hold `{product}`; the bundle template may hold `{product}`, `{locale}` and `{hash}`, and holds at least `{locale}` or `{hash}`. Bundles are checked against the manifest's hash and polled as before, and the cache keeps the same files whatever the templates.

## A network's texts first

An instance can take another's texts before its own catalog, such as a network's that a translations plugin holds in another class loader. Give it an `Authority`, which the text format provides:

```java
Semantica semantica = Semantica.builder()
        .syntax(new IcuSyntax())
        .layer(Layer.of(ClasspathSource.of(CommandMessages.class, configura), Layer.DEFAULTS))
        .authority(AdventureAuthority.global())
        .build();
```

The authority is asked first for each message the instance resolves, for each reference (`{@key}`, with the values it is passed) and for each nested message, in the locale asked for first; it follows its own fallbacks. What it answers is filled in at that place as one value, and the instance's catalog answers every key it does not have, so a plugin's own texts stay the fallback. Contents written in configs are resolved the same way: an administrator's own words stay theirs, and their references take the network's text. Semantica's Adventure format answers with the authority of Adventure's `GlobalTranslator`; see [Adventure](../adventure/index.md#the-authority). The authority's own instance has none.

## Layers of plugins

A product that loads add-ons of its own can give each add-on an owned layer, removed with the add-on:

```java
semantica.add(Layer.owned("shop", FileSource.of(addonsFolder.resolve("shop/languages"), configura)));

// the add-on stops
semantica.remove("shop");

// the add-on reloads: its layers are replaced at once, never missing in between
semantica.replace("shop", Layer.owned("shop", FileSource.of(addonsFolder.resolve("shop/languages"), configura)));
```

An add-on's folder usually holds the same files as its host's (`en/commands.yml` in both), and keys come from file paths, so the two would write the same keys. Give the add-on's source a key prefix, and every key it reads starts with it:

```java
semantica.add(Layer.owned("verification", FileSource.builder(addonsFolder.resolve("verification/messages"), configura)
        .prefix("verification")
        .build()));
```

`en/commands.yml` then gives `verification.commands.*`, and the host's `commands.*` stay its own. The prefix is whole key segments separated by dots, such as `verification` or `realm.vanilla`.

`add`, `remove` and `replace` build one new catalog each and replace the old one at once. `add` takes several layers in one call.

## A source of your own

A source reads messages as text, with where each was written, and may tell Semantica when they change:

```java
import me.whereareiam.semantica.source.Source;

public final class DatabaseSource implements Source {
    @Override
    public @NotNull String getName() {
        return "database";
    }

    @Override
    public @NotNull Content load() throws IOException {
        Content.Builder content = Content.builder();
        for (Row row : database.overrides())
            content.put(Locale.forLanguageTag(row.locale()), row.key(), row.text(), "database#" + row.id());

        return content.build();
    }

    @Override
    public @NotNull AutoCloseable watch(@NotNull Runnable onChange) {
        return database.onOverridesChanged(onChange);
    }
}
```

A problem with a single entry goes into the content as an issue (`content.issue(...)`), so the rest still loads. An exception from `load()` means nothing could be read; Semantica keeps what the source gave last time and reports a `source` issue.

## Reloading and watching

- `semantica.reload()` loads every layer again, such as for a reload command.
- `onChange(listener)` is called with each new catalog.
- `Semantica.builder().watch(false)` turns watching off, such as in tests.
- `close()` stops watching. Lookups keep working on the last catalog.
