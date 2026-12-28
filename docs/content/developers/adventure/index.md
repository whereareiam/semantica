---
title: Adventure
description: Render texts to Adventure components with MiniMessage, check their tags, and answer Adventure's GlobalTranslator, on Adventure 4 and 5.
---

The Adventure format renders resolved messages to components. Messages are MiniMessage; values are inserted as placeholders and never read as MiniMessage. It comes in one adapter per major version of Adventure, with the same classes in each:

| Artifact | Package | Adventure | For |
| --- | --- | --- | --- |
| `format-adventure-v5` | `me.whereareiam.semantica.format.adventure.v5` | 5.2 | Paper, Velocity, and NeoForge mods that bundle Adventure 5 |
| `format-adventure-v4` | `me.whereareiam.semantica.format.adventure.v4` | 4.25 and later 4.x | BungeeCord and Spigot through adventure-platform 4.x |

Both bring `format-adventure-common`, which holds what does not depend on Adventure: `TagPolicy`, `StyleTag`, `Palette`, `MarkupCheck`, `ColorCheck` and `MinecraftLocales`. Adventure itself comes from the server (`compileOnly` in Semantica).

```kotlin
dependencies {
    implementation("me.whereareiam.semantica:format-adventure-v5:0.2.0")
}
```

## Rendering

```java
AdventureRenderer renderer = AdventureRenderer.of(TagPolicy.defaults());

Component title = renderer.render(semantica.resolve(Message.of("shop.title"), locale));
List<Component> lore = renderer.renderLines(semantica.resolve(Message.of("shop.item.lore").with("price", 20), locale));
```

The project decides the locale: a player's client locale, a locale a player chose, or the server's. Most plugins send translatable components instead and let Adventure ask the translator in each player's locale; see below.

| Value | Inserted as |
| --- | --- |
| text, numbers, dates, booleans, enums | text, formatted, never read as MiniMessage |
| a `ComponentValue`, such as `ComponentValue.of(item.displayName())` | the component as it is |
| a `Message` | its message, with its own MiniMessage |
| a `Value.Linked` | its content as a component of its own, which runs its `Value.Link` as a click event; its tags end where it ends |

When a value ends the sentence itself, [the full stop after it is left out](../../format/syntax/index.md#full-stops), also past tags that show nothing themselves: with the reason `Cheating!`, `Reason: <name>{reason}</name>.` shows `Reason: Cheating!`

In the text a `click` or `insert` holds, a value is its plain text, whatever it contains. Put the argument in double quotes:

```text
<click:suggest_command:"/msg {name} ">{name}</click>
```

Without quotes, MiniMessage does not read the tag. An apostrophe right before `{` starts [quoted text](../../format/syntax/index.md), so `'{name}'` shows `{name}` as written. When the value makes the address of an `open_url` invalid, the text is shown without the click. A `hover` shows a value like any other text. In the arguments of other tags, such as a colour's, values are not filled in.

`renderLines` splits the message at its line breaks, written as `\n` or as a list of strings in the file; each line is read as MiniMessage of its own, so a tag ends at the end of its line.

## Placeholders of a reader

A `Rendering` adds what one reader needs to one rendering: functions over the text of literal parts, such as PlaceholderAPI's, and more tags, such as a placeholder plugin's. Both apply to what translators and administrators wrote, never to values: a `%player_name%` an administrator wrote is filled in, the same text a player typed into a value is shown as typed.

```java
Rendering rendering = Rendering.builder()
        .text(text -> PlaceholderAPI.setPlaceholders(player, text))
        .tags(Placeholder.unparsed("server", serverName))
        .build();

Component message = renderer.render(semantica.resolve(content, values, locales), rendering);
List<Component> lore = renderer.renderLines(semantica.resolve(Message.of("shop.item.lore"), locale), rendering);
```

Text functions run in the order given, before the literal is read as MiniMessage, so what they return may hold tags. The extra tags are allowed beside the `TagPolicy`'s; the renderer's `check()` does not know them, so use them in [contents](../content/index.md), which the catalog's checks do not read.

## Allowed tags

A translation may only use the tags of the renderer's `TagPolicy`. The defaults allow how text looks: named styles, colours, decorations, gradients, rainbows, transitions, shadows, resets and new lines. Tags that make text act, `click`, `hover` and `insertion`, must be added, since a translation could otherwise make a player run a command:

```java
AdventureRenderer renderer = AdventureRenderer.of(TagPolicy.defaults().allow(TagPolicy.Group.HOVER, TagPolicy.Group.CLICK));
```

A tag outside the policy is shown as written. Register the renderer's check so such tags are reported as `markup` issues whenever translations load:

```java
Semantica.builder()
        // ...
        .check(renderer.check())
        .build();
```

It reports tags outside the policy, names that are no MiniMessage tag (such as `<gren>`), and translations whose tags differ from the default locale's message. When one instance also holds texts that are not MiniMessage, limit it: `renderer.check(key -> key.startsWith("game."))`.

## Named styles

A text marks its words by what they are, and a `Palette` says how each looks, so one place changes every text:

```text
<player>{player}</player> joined <name>{guild}</name> about <number>{minutes, number}</number> minutes ago.
```

| Tag | Marks |
| --- | --- |
| `<text>`, `<soft>` | the sentence, and words that matter less |
| `<topic>`, `<bar>`, `<heading>` | what a text is about, the line after it, the heading of a longer text |
| `<player>`, `<number>`, `<name>`, `<command>` | a player, an amount or length of time, the name of anything else, what a player types |
| `<good>`, `<warn>`, `<bad>` | what went well, what needs attention, what was refused |

`TagPolicy.styles()` allows only these and new lines; the renderer's check then reports every colour written in a text.

### Plain words between colours

A text begins with a plain word. Two coloured words that touch read as one, so a plain word stands between them, and a result stays short:

| Write | Not | Why |
| --- | --- | --- |
| `That name is <bad>taken</bad> by another guild.` | `<bad>Another</bad> guild has that name.` | the first word is coloured |
| `You <good>made</good> the guild <name>{guild}</name>.` | `You <good>made</good> <name>{guild}</name>.` | two colours touch |
| `You are <bad>already</bad> in a guild.` | `You are <bad>in a guild already</bad>.` | `<good>`, `<warn>` and `<bad>` mark at most three words |

Some texts begin in colour because the colour names what they are about: a line about what a player did (`<player>{name}</player> joined`), and the row of a list, which is indented (`  <name>{world}</name>: {areas}`). A state or a button, `<good>running</good>`, has no plain word at all and stands in another text.

A comma or another sign between two colours is enough, and so is a new line. `<text>`, `<soft>`, `<topic>`, `<bar>` and `<heading>` are the frame of a text and count as plain. A value or a reference counts as one word.

`ColorCheck` holds this rule. It runs where a project says that its texts use named styles only: on the `@Default`s with [`styled`](../gradle/index.md), and on every language of a translations repository with [`"tags": "styles"`](../../format/bundles/index.md). An instance registers it itself with `.check(new ColorCheck(key -> key.startsWith("game.")))`.

The defaults are Minecraft's own colours. A network gives the [authority](#the-authority)'s renderer its palette, and every renderer made with `AdventureRenderer.of(policy)`, in any plugin, applies it to its own texts too, within five seconds of a change:

```java
Palette palette = Palette.defaults().with(Map.of("topic", "#F38A26", "heading", "#F38A26 bold"));
AdventureTranslator.authority(networkSemantica, AdventureRenderer.of(TagPolicy.styles(), palette));
```

A plugin whose words look otherwise on a server without a network gives its own defaults, which a network's palette still replaces:

```java
AdventureRenderer.following(TagPolicy.styles(), Palette.defaults().with(Map.of("name", "#AAAAAA")));
```

A renderer made `of` a palette keeps it whatever the network says.

## Adventure's GlobalTranslator

Each plugin registers a translator built from its own instance, and sends translatable components with named arguments:

```java
AdventureTranslator translator = AdventureTranslator.of(semantica, Key.key("shop", "translations"), renderer);
GlobalTranslator.translator().addSource(translator);

player.sendMessage(Component.translatable("shop.bought",
        TextArgument.of("item", itemName),
        TextArgument.of("count", 3)));
```

The translator answers only keys its instance's default locale has, and returns `null` for any other, so the next source answers: vanilla keys stay with Minecraft, and another plugin's keys with that plugin.

### Rendering with the network's texts

A plugin that renders its texts itself, such as through Keystone, rather than sending translatable components, gives its instance the authority as its `Authority`, so the network's texts win there too:

```java
Semantica.builder()
        // ...
        .authority(AdventureAuthority.global())
        .build();
```

`AdventureAuthority.global()` finds the translator named `semantica:authority` among `GlobalTranslator`'s sources (again every five seconds) and, for each message, reference and nested message it can translate in the reader's locale, answers with its rendering as a `ComponentValue`, nested messages included. See [Layers and sources](../layers/index.md#a-networks-texts-first).

### Declared messages

A [declared message](../messages/index.md) is sent the same way with `TranslatableMessage.of(message)`: its key, and each value as a `TextArgument` of its kind.

```java
player.sendMessage(TranslatableMessage.of(messages.reloaded(version, millis)));
```

A nested message, such as a state inside a line (`Message.of("shop.line").with("state", Message.of("shop.state.open"))`), becomes a translatable component of its own, inside joined and linked values too. So whichever translator answers the outer key, the network's authority in another class loader included, also translates the nested one in the reader's locale; a `Message` passed with `TextArgument.of` crosses to another copy only as its key.

### The authority

Adventure asks its sources in no fixed order, so registering first does not mean answering first. One translator per server, such as a network's, registers as the authority instead:

```java
GlobalTranslator.translator().addSource(AdventureTranslator.authority(networkSemantica, renderer));
```

It is named `semantica:authority` (`AdventureTranslator.AUTHORITY`). Every other Semantica translator, in any plugin, looks for it among `GlobalTranslator`'s sources and returns `null` for the keys it can translate, so the authority's texts win; keys only a plugin has stay with that plugin. A translator looks again every five seconds (`AUTHORITY_INTERVAL`), so an authority added or removed later is noticed within that time.

`TextArgument.of(name, value)` names an argument and keeps the value's kind, so a number still chooses a plural form; it takes what `Message#with` does, and a component as it is. Other arguments, such as `Component.text("x")`, are numbered from `{0}`. Adventure's own `Argument.string(...)` is not read, since Adventure keeps its name private.

A translator reads `TextArgument`s made by any copy of Semantica, such as a plugin's arguments read by the network's authority in another class loader. It recognises them by Adventure's virtual components, the class's simple name `TextArgument` and the JDK's `Map.Entry`, so plugins may relocate Semantica as they like; only Adventure must be the server's own, unrelocated, as it is for any plugin that sends components. A value crosses between copies as a JDK or Adventure type (text, a number, a date, a boolean, an enum constant's name, a component), and the reading copy makes its own value of it; a nested `Message` from another copy shows as its text, so pass nested messages only to your own translator.

## Minecraft's locale codes

```java
Locale locale = MinecraftLocales.toLocale("pt_br");   // pt-BR
String code = MinecraftLocales.toCode(Locale.US);     // en_us
```

`toLocale` reads the code of every language the game has. The second part of a code is mostly a region, but not always:

| Second part | Read as | Example |
| --- | --- | --- |
| two letters or three digits | a region | `pt_br` is `pt-BR` |
| four letters | a script | `be_latn` is `be-Latn`, `zlm_arab` is `zlm-Arab` |
| three letters | nothing, since a `Locale` has no place for them | `cbk_zam` is `cbk`, `sah_sah` is `sah` |

Text that does not have the form of a code gives `Locale.ROOT`. `toCode` writes the region, or the script when the locale has no region, so every code of the game comes back except `cbk_zam` and `sah_sah`, which come back as `cbk` and `sah`.
