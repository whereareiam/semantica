---
title: Translations repository
description: Check an organisation's translations in CI and build the bundles its products download.
---

An organisation keeps its own layer of translations in one repository: its own products' texts, and its own versions of other products' texts, named by topic. It is laid out as in [Bundles](../../format/bundles/index.md) and edited through Weblate; the products themselves ship their own texts. The repository's CI runs `semantica-cli`, which loads the translations as Semantica does, with the markup checks `semantica.json` names, and writes one bundle per product and locale.

## The command

`semantica-cli` is published as a runnable jar with the classifier `all`:

```shell
curl -fsSLo semantica-cli.jar \
  https://registry.whereareiam.me/maven/packages/me/whereareiam/semantica/semantica-cli/0.2.0/semantica-cli-0.2.0-all.jar

java -jar semantica-cli.jar check translations
java -jar semantica-cli.jar check translations --issues issues.json
java -jar semantica-cli.jar bundle translations dist --revision "$GITHUB_SHA"
```

| Command | Does | Exits with |
| --- | --- | --- |
| `check [folder] [--issues file]` | Prints every issue and the share of keys each locale translates; with `--issues`, also writes the issues [as JSON](#issues-as-json). | 0 when there is no error, 1 when there is, 2 when the command or `semantica.json` is wrong |
| `bundle folder output [--revision value]` | Checks, then writes `<output>/<product>/<locale>.json` and `<output>/manifest.json`. | as `check` |

`check`'s folder defaults to the current folder. `bundle` needs both folders; its output must be empty or hold earlier bundles, and it is replaced as a whole. The issues and the bundles must lie outside the translations folder, where the next `check` may take them for translations. The revision defaults to `GITHUB_SHA`, and otherwise to a hash of the bundles.

## What `check` reports

Everything the engine reports while loading (see [Issues](../../format/issues/index.md)), plus:

- for keys below a `markup` prefix with the format `adventure`: MiniMessage tags outside the defaults and that prefix's `allow`, judged by Adventure 5's tags, and tags that differ from the default locale;
- for keys below a `markup` prefix with the format `minecraft`: ICU syntax (braces, and apostrophes ICU reads as quoting), a `%` that starts anything but `%s`, `%1$s`, `%2$s` and so on, or `%%`, and format specifiers that differ from the default locale (see [Bundles](../../format/bundles/index.md));
- for keys below a `markup` prefix with the format `minecraft-icu`, which a mod fills with Semantica: Minecraft's own format specifiers, references, and texts without values that ICU reads otherwise than they are written (see [Bundles](../../format/bundles/index.md));
- keys no product names a prefix of, since no bundle would carry them, and a default locale without a folder.

Errors fail the check; warnings are printed. On GitHub Actions each issue is also an annotation on its file.

```text
error: syntax ru game.menu.title (ru/game/menu.json): Unexpected end of the message; a '}' is missing (at 12)
error: markup de game.shop.buy (de/game/shop.json): Uses other tags than en; lacks [gold]
error: markup ru item.minecraft.drink (ru/item/minecraft.json): Uses other format specifiers than en; lacks [%2$s]
ru: 412/430 keys (95%)
3 errors, 0 warnings.
```

### Issues as JSON

A script that goes on with what `check` found, such as one that takes out the translations a changed text no longer fits, reads it from the file `--issues` names. The file is written when the check exits with 0 or 1, and holds an empty list when nothing is wrong:

```json
{
  "issues": [
    {
      "severity": "error",
      "kind": "argument-mismatch",
      "key": "game.shop.price",
      "locale": "ru",
      "layer": "file:translations",
      "origin": "ru/game/shop.json",
      "detail": "Uses {amount}, which the default locale does not"
    }
  ]
}
```

They stand in the order `check` prints them. The severity and the kind are those of [Issues](../../format/issues/index.md), the locale is a language tag, `und` for the root locale, and the origin is the file's path below the translations folder. A field an issue does not have is `null`, such as the key when a whole file cannot be read.

## A workflow

```yaml
name: Translations

on:
  push:
    branches: [main]
  pull_request:

jobs:
  translations:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 21
      - run: curl -fsSLo semantica-cli.jar https://registry.whereareiam.me/maven/packages/me/whereareiam/semantica/semantica-cli/0.2.0/semantica-cli-0.2.0-all.jar
      - run: java -jar semantica-cli.jar check .
      - if: github.event_name == 'push'
        run: java -jar semantica-cli.jar bundle . ../bundles
      # publish ../bundles where products read it, such as a bundles branch or a static site
```

Products then read the bundles with an [`HttpSource`](../layers/index.md) pointed at the published folder.
