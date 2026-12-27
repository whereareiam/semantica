---
title: Bundles
description: An organisation's translations repository, its semantica.json, and the bundles and manifest its CI builds.
---

Translations live in two kinds of places:

- **A product's own repository.** A plugin, mod or bot keeps its own texts beside its code and ships them, so anyone who runs it, inside the organisation or not, gets them.
- **An organisation's translations repository.** It holds only the organisation's own layer: the texts of its own products, and its own versions of other products' texts. Texts in it are named by topic, such as `game.chat` or `realm.vanilla.common`, never by plugin. It is edited through Weblate.

The organisation's CI checks every change and builds bundles: one file per product and locale, with only the keys that product uses. A product downloads the bundles of the locales it enables and polls a small manifest to learn when they change.

## The repository

```text
translations/
  semantica.json
  en/
    web/website/ web/dashboard/         grouped by web, which adds no key segment
    launcher/ email/
    game/<topic>/                       shared by every realm: account, chat, economy
    realm/<realm>/common/...            one realm: create, vanilla
    realm/<realm>/mode/<mode>/...       a mode inside its realm: bedwars, skywars
  ru/
    ...
```

The locale folders follow [Files](../files/index.md): a file's path is the prefix of its keys. `semantica.json` at the root describes the repository:

```json
{
  "defaultLocale": "en",
  "grouping": ["web"],
  "markup": {
    "game":  { "format": "adventure" },
    "realm": { "format": "adventure", "allow": ["hover"] },
    "item":  { "format": "minecraft" },
    "mod":   { "format": "minecraft-icu" }
  },
  "products": {
    "create":   ["game", "realm.create.common"],
    "bedwars":  ["game", "realm.vanilla.common", "realm.vanilla.mode.bedwars"],
    "launcher": ["item", "mod"],
    "website":  ["website"]
  }
}
```

| Field | Meaning |
| --- | --- |
| `defaultLocale` | The locale every key exists in. |
| `palette` | How the [named styles](../../developers/adventure/index.md#named-styles) of the texts look, by style: a colour, then `bold` for bold words, such as `"heading": "#F38A26 bold"`. Styles left out keep the text format's defaults. Optional; an unknown style is an error in `semantica.json`. |
| `grouping` | Folders that only group other folders and add no key segment, by their path inside a locale folder, such as `web` or `game/extras` (see [Files](../files/index.md)). With `web`, `en/web/website/forum.json` holds `website.forum.*`. A path ending in `/**`, such as `game/client/**`, groups everything below its folder, file names included, so the files there hold whole keys: `en/game/client/items/blocks.json` with `"block.create.cogwheel"` holds `game.client.block.create.cogwheel`. Optional; an entry that is no such path is an error in `semantica.json`. |
| `products` | Each product and the key prefixes its bundles carry. A prefix takes whole segments: `realm.vanilla.common` takes `realm.vanilla.common.join.title`, not `realm.vanilla.commons`. A key no product names a prefix of is a `source` issue, since no bundle would carry it. |
| `markup` | The text format of the keys below a prefix, and so which markup is checked. Where several prefixes match a key, the longest wins. Keys below no prefix are not checked for markup. |
| `markup.<prefix>.format` | `adventure` (MiniMessage), or `minecraft`: plain sentences that a launcher writes into Minecraft's `lang/<locale>.json`, or `minecraft-icu`: texts written there too, which a mod fills with Semantica. Both are described below. |
| `markup.<prefix>.tags` | `all`, the default, allows every tag that changes how text looks. `styles` allows only [named styles](../../developers/adventure/index.md#named-styles) and new lines, so a colour written in a text is a `markup` issue, and so are a text that [begins in colour, two colours that touch, or a result that is too long](../../developers/adventure/index.md#plain-words-between-colours). Only for `adventure`. |
| `markup.<prefix>.allow` | MiniMessage tag groups allowed beyond `tags`, such as `hover`, `click`, `insertion`. Only for `adventure`; with `minecraft` or `minecraft-icu` it is an error in `semantica.json`. |

Minecraft shows the texts of its lang files as written and fills only `%s`, `%1$s`, `%2$s` and so on, and `%%`, so a text below a `minecraft` prefix is checked as it was written, not as ICU reads it. Each of these is a `markup` issue:

- ICU syntax: any `{` or `}`, so no arguments, plurals, selects or references, and no quoted `'{'` either; and apostrophes that ICU reads as quoting, such as `''`. A single apostrophe, as in `Don't`, is text in both.
- A `%` that starts anything but `%s`, `%1$s`, `%2$s` and so on, or `%%` for a percent sign. The client refuses every other specifier, `%d` too.
- A translation that fills other specifiers than the message of the default locale. Each specifier counts with the position of the value it takes, so `%s killed %s` and `%2$s убит игроком %1$s` fill the same.

A mod that fills its texts with Semantica reads them from the same lang files, written in the [message syntax](../syntax/index.md): `{count, plural, one {# player} other {# players}}`. Below a `minecraft-icu` prefix, each of these is a `markup` issue:

- `%s`, `%1$s` and the like, and `%%`. Nobody fills them, so players would see them.
- A reference. The mod knows its keys without the prefix they have in the repository, so it would find nothing.
- A text without values that ICU reads otherwise than it is written, such as one with `''` or a quoted `'{'`. A mod may have the game show such a text itself, so it reads alike in both.

A key may be a message and the prefix of other keys at once, as Minecraft's own `item.minecraft.potion` and `item.minecraft.potion.effect.water` are.

Markup and products are separate because they answer separate questions: how a text is written depends on where it is shown, while which bundle carries it depends on who uses it. A key of `game` is MiniMessage in every product that carries it.

## Bundles

The CI writes, into a folder it publishes:

```text
bundles/
  manifest.json
  bedwars/en.json
  bedwars/ru.json
  create/en.json
  website/en.json
  ...
```

A bundle, `<product>/<locale>.json`, is one flat JSON object of the keys below the product's prefixes that the locale has, sorted by key, with the messages as written:

```json
{
  "game.menu.title": "<gold>Menu</gold>",
  "realm.vanilla.common.join.title": "Welcome to Vanilla",
  "realm.vanilla.mode.bedwars.bed.lost": "<red>Your bed is gone!</red>"
}
```

A bundle holds only the messages of its own locale; falling back happens in the product (see [Fallback](../fallback/index.md)). A locale with no message for a product has no bundle for it. The messages of the root locale, from the folder `all`, are the bundle `<product>/und.json`.

## The manifest

`manifest.json` lists every bundle with the SHA-256 of its bytes, as lowercase hex:

```json
{
  "format": 1,
  "revision": "4f2c1a9",
  "defaultLocale": "en",
  "bundles": {
    "bedwars": { "en": "9f86d081884c7d65...", "ru": "2c26b46b68ffc68f..." },
    "website": { "en": "fcde2b2edba56bf4..." }
  }
}
```

| Field | Meaning |
| --- | --- |
| `format` | The layout of the manifest; `1`. A reader refuses other values. |
| `revision` | Changes whenever any bundle changes, such as the commit the bundles were built from. |
| `defaultLocale` | As in `semantica.json`. |
| `palette` | As in `semantica.json`; left out when that has none. |
| `bundles` | The hash of each bundle, by product and locale tag. |

## Reading bundles

A product is configured with the address of the bundles, its product name, the locales it enables and optionally the key prefixes it keeps. Below that address the manifest and the bundles are found by two address templates, which default to the folder the CI writes:

| Template | Default | Placeholders |
| --- | --- | --- |
| Manifest | `manifest.json` | `{product}` |
| Bundle | `{product}/{locale}.json` | `{product}`, `{locale}` (the locale tag) and `{hash}` (the bundle's hash in the manifest); at least `{locale}` or `{hash}` |

Other templates suit a server that publishes the same files at other addresses, such as one that keeps files by their content (`by-hash/{hash}/{locale}.json`) and gives the manifest a name that redirects to its current version. Templates are relative to the address, and a reader refuses an unknown placeholder or a lone brace. A reader whose bundle template holds `{hash}` refuses a hash that is not 64 lowercase hex digits instead of asking for it. Either way the product:

1. reads the manifest;
2. wants the bundles of its enabled locales, of each one's base language (`pt` for `pt-BR`), of the default locale and of the root locale (`und`), where the manifest has them;
3. downloads a wanted bundle only when its hash differs from the one it holds, and uses it only when the SHA-256 of the downloaded bytes equals the manifest's hash;
4. keeps the bundle it held, and reports a `source` issue, when a download fails or does not match;
5. polls the manifest at an interval and loads again when the revision changes.

A product may keep the last manifest and bundles on disk, checked by the same hashes, to start when the address cannot be reached.
