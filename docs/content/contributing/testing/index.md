---
title: Testing
description: Where Semantica's tests live and what each covers.
---

Tests mirror the class they cover, in the same package.

| Test | Covers |
| --- | --- |
| `semantica-testing` `ConformanceTest` | Every case of the [translation format](../../format/conformance/index.md), against `Semantica` and `IcuSyntax`. A change to the format starts here. |
| `syntax-icu` `IcuSyntaxTest` | The parsed tree, quoting and syntax errors. |
| `semantica-api` `LocaleChainTest` | The order of locales. |
| `semantica-api` `FullStopTest` | One end of a sentence where two texts meet, past markup and in and out of linked values, and the full stops that stay. |
| `semantica-common` `SemanticaTest` | Layers, priorities, owners, watching, failing sources, checks, issue reporting, nested messages, dates, numbers and dates formatted from many threads at once. |
| `semantica-common` `SemanticaContentTest` | Contents: own text, references in the reader's locale with the content's values, syntax errors, `check`. |
| `semantica-common` `SemanticaAuthorityTest` | An authority answers a message, a reference with the values it is passed, a nested message and a content's reference first; the catalog answers what it does not have. |
| `semantica-configura` `SemanticaModuleTest` | Every kind of value written and read again as JSON and YAML, messages as fields of a model, values that cannot be written, and text that is no message. |
| `source-file` `FileSourceTest` | Folders, file types, issues, watching. |
| `source-file` `ClasspathSourceTest` | A `@Messages` interface of the test sources compiled with the processor: its generated class, its default files read from the class folder and resolved below a folder, and a jar read without the files of others. |
| `source-file` `LocaleTextsTest` | The texts of a locale from several files as one tree, and the owner's prefix taken off it. |
| `semantica-processor` `MessagesProcessorTest`, `KeysTest` | Sources compiled in the test with the processor: the implementation, the default files and their locale, groups, segments, and every error and warning of a declaration; method names as key segments. |
| `source-http` `HttpSourceTest` | Manifests, scoped downloads, hashes, the disk cache and polling, against a local HTTP server. |
| `format-common` `PlainRendererTest` | Plain text with and without tags. |
| `format-adventure-common` `ColorCheckTest` | Texts that begin in colour, colours that touch and results that are too long, in plural branches and around them. |
| `format-adventure-common` `MiniMessageMarkupTest` | Which tags show nothing themselves: those the policy allows and that change how text looks or what it does. |
| `format-adventure-common` `MarkupCheckTest` | Tags outside the policy, unknown tags, tags that differ from the default locale, Minecraft's locale codes. |
| `format-adventure-v4` and `-v5` `AdventureRendererTest`, `AdventureTranslatorTest`, `AuthorityLookupTest`, `TextArgumentTest`, `TranslatableMessageTest`, `AdventureAuthorityTest` | Rendering, values never read as MiniMessage, values in clicks and insertions, one full stop past tags, policies, lore, a `Rendering`'s text functions and tags on literal parts only, the tags of each version, named and numbered arguments, keys left to the next source, the authority through Adventure's real `GlobalTranslator`, arguments made by a copy of Semantica in another class loader, a declared message and its nested messages answered by the authority, an instance whose references the `GlobalTranslator`'s authority answers. Each runs against its own Adventure. |
| `semantica-gradle` `SemanticaPluginTest` | The plugin on a small product with a `@Messages` interface through Gradle TestKit: export, the locale, `check`, a changed default, stale and missing files, a default that fails the compilation. |
| `semantica-cli` `SemanticaCliTest` | `check` and `bundle` on a repository in a temporary folder. |

`semantica-common` and `semantica-testing` run their tests twice: `test` on the ICU4J Semantica builds against, and `testOldestIcu` on the oldest one it supports (`icu4j-oldest` in the version catalog); `check` runs both.

When behaviour of the format changes, change its page under `docs/content/format/` and its conformance cases in the same pull request; the TypeScript `feature-i18n` runs the same cases.
