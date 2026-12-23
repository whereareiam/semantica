---
title: Files
description: How a folder of translations is laid out, and how a file's path becomes the prefix of its keys.
---

Translations are stored in a folder with one folder per locale, or one file per locale where a single file holds them all. Each file holds messages of one language, which is what Weblate edits; the path of a file inside its locale folder is the prefix of its keys.

```text
languages/
  en/
    game/menu.json          → game.menu.*
    common.json             → common.*
  ru/
    game/menu.json
    common.json
```

## Locale folders

A locale folder is named by its language tag in BCP 47 form: `en`, `ru`, `pt-BR`, `zh-Hant-TW`. A language has two or three letters. A folder that is no locale is reported as a `source` issue and not read, unless the implementation was told to skip it, as Semantica's `FileSource.builder(...).skip(...)` is.

The folder `all` holds the messages of the root locale: messages that are the same in every language (see [Fallback](../fallback/index.md)). An implementation may let the name be changed; Semantica's `FileSource.of(folder, configura, rootFolder)` does. In bundles and the manifest, the root locale is written `und`. No folder or file whose name starts with a dot is read.

## Locale files

A locale with few messages may be one file directly in the folder, named by its language tag, in any of the [file types](#file-types):

```text
languages/
  en.yml
  pt-BR.yml
```

Its name adds no segment, so the file holds an object whose first names are the ones a locale folder's files would have. These two hold the same key, `menu.title`:

| File | Holds |
| --- | --- |
| `en.yml` | `menu: { title: "Menu" }` |
| `en/menu.yml` | `title: "Menu"` |

`all.yml` holds the messages of the root locale. A locale may have a file and a folder; a key both give is reported like any key written twice.

Any other file directly in the folder, such as `semantica.json` or a README, is not read. A tag written with underscores, such as `pt_BR.yml`, is reported as a `source` issue. An implementation may let a file whose name reads as a language tag be skipped, as Semantica's `skip("app.json")` does.

## Keys

The path of a file inside its locale folder, without its extension and with `/` replaced by `.`, is the prefix of its keys. Inside the file, nested objects add their names. For `en/game/menu.json`:

```json
{
  "title": "Menu",
  "button": {
    "close": "Close"
  }
}
```

| Key | Message |
| --- | --- |
| `game.menu.title` | `Menu` |
| `game.menu.button.close` | `Close` |

Write a key's segments with letters, digits, `_` and `-`; a [reference](../references/index.md) can name no other key. A name with a dot inside a file, such as `"button.close"`, is read the same as the nested form.

A folder can be named as grouping, by its path inside a locale folder, such as `web` or `game/extras`; Semantica's `FileSource.builder(...).grouping(...)` and the `grouping` of a translations repository's `semantica.json` ([Bundles](../bundles/index.md)) do. A grouping folder adds no segment, in every locale folder and in `all`; the folders around it still do. With `web` grouping:

| File | Keys |
| --- | --- |
| `en/web/website/community/forum.json` | `website.community.forum.*` |
| `en/web/common.json` | `common.*` |
| `en/web/common/buttons.json` | `common.buttons.*` |

A grouping path ending in `/**`, such as `game/client/**`, groups everything below its folder, at any depth, the files' own names included; the folder itself and the folders around it still add their segments. The files there hold whole keys, written with dots, so folders and files can be named for the people who read the tree while the keys keep the names another program looks them up by, such as Minecraft's. With `game/client/**` grouping:

| File | Holds | Keys |
| --- | --- | --- |
| `en/game/client/items/blocks.json` | `"block.create.cogwheel": "Cogwheel"` | `game.client.block.create.cogwheel` |
| `en/game/client/interface/guides/belts.json` | `"create.ponder.belt.header": "Belts"` | `game.client.create.ponder.belt.header` |

To leave the folder's own name out too, name both: `minecraft` and `minecraft/**` make `en/minecraft/blocks.json` with `"block.minecraft.stone"` hold `block.minecraft.stone`. A file whose path adds no segment at all holds an object of messages by key; anything else in it is a `source` issue.

A key written twice in one locale, in two files or in one, is reported as a `source` issue; the file read last, by path, wins. That includes two files that give the same key through a grouping folder, such as `en/web/website.json` and `en/website.json`, or two files below a folder grouped with `/**`.

## File types

| Extension | Content |
| --- | --- |
| `.json` | An object of messages and nested objects. |
| `.yml`, `.yaml` | The same in YAML. |
| `.properties` | `key=message` lines in UTF-8; keys are added to the prefix as written. |

A message is a string. A list of strings is a message of several lines, joined with a line break, which a format may show as separate lines, such as an item's lore. Numbers, booleans and lists of other values are reported as `source` issues. Any other file in a locale folder is reported as a `source` issue.

## Defaults

A product keeps its own texts in its own repository and ships them, so anyone who runs it gets them. A plugin writes its default locale's files into the server's folder, such as through Configura's defaults providers, and administrators change them or add other locales there. An organisation adds its own layer on top: its own products' texts and its own versions of other products' texts, from its [translations repository](../bundles/index.md) as bundles.
