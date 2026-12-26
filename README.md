# BookUI: interactive books for Spigot, Paper, Purpur and Folia

[![Release](https://img.shields.io/github/v/release/Obed-source/BookUI?label=release&color=brightgreen)](https://github.com/Obed-source/BookUI/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Obed-source/BookUI/total?color=brightgreen)](https://github.com/Obed-source/BookUI/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/Obed-source/BookUI/build.yml?branch=master)](https://github.com/Obed-source/BookUI/actions)
[![Java](https://img.shields.io/badge/Java-21%2B-007ec6)](https://adoptium.net/temurin/releases/?version=21)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.6%2B-97ca00)](#compatibility)
[![Server](https://img.shields.io/badge/server-Spigot%20%7C%20Paper%20%7C%20Purpur%20%7C%20Folia-007ec6)](#compatibility)
[![PlaceholderAPI](https://img.shields.io/badge/PlaceholderAPI-optional-97ca00)](https://www.spigotmc.org/resources/placeholderapi.6245/)

Books with pictures, animations, buttons, tables and inventories for Minecraft servers. They are made with a [visual editor](https://github.com/Obed-source/BookUI-web), without mods: players only need the resource pack that the plugin creates by itself.

![Tooltips with pictures](wiki/images/hovers.gif)

| Inventories | Crafting |
|---|---|
| ![Inventories](wiki/images/inventory.gif) | ![Crafting](wiki/images/crafting.gif) |
| **Anvil** | **Enchanting table** |
| ![Anvil](wiki/images/anvil.gif) | ![Enchanting table](wiki/images/enchanting.gif) |

![Brewing stand](wiki/images/brewing.gif)

- **Three sample books**: `server` (welcome guide), `classes` (RPG classes) and `technomagic` (custom content).
- **Four book designs**, languages, placeholders and an API for other plugins.

**[Download](https://github.com/Obed-source/BookUI/releases/latest)** · **[Wiki in English](wiki/en/index.md)** · **[Wiki en español](wiki/es/index.md)** · **[Editor](https://github.com/Obed-source/BookUI-web)**

## Compatibility

BookUI has two renderers, and by default the versions of the server and the client decide which one is used:

| Server | Client | Renderer |
|---|---|---|
| Spigot 1.21.6+, or Paper, Purpur and Folia 1.21.7+ | 1.21.6+ | **Dialog**: double page, animations, live placeholders |
| The same | older (with ViaVersion) | **Written book**: single page, static |
| Older, from 1.20.6 | any | **Written book** |

- Dialogs do not exist before Minecraft 1.21.6, and Paper has the API for them since 1.21.7.
- 1.20.6 is the oldest API that the plugin uses, and it runs on Java 21. Older servers are not supported.
- Tested on Spigot, Paper, Purpur and Folia 1.21.11 with the same jar. The other versions use the same code but have not been tested one by one.
- Folia: each player is handled on the thread of their region. Commands of a button run as the player, on that same thread.

`books.force-type` in `config.yml` changes the rule: `auto` (the table above), `book` (written book for everybody) or `player` (each player can switch with `/bookui view`).

## Installation

1. Put `BookUI-<version>.jar` in `plugins/` and start the server.
2. Give players the pack: `resource-pack` in `config.yml` (`self-host` or `url`), or `plugins/BookUI/bookui-pack-template-1.zip` by hand.
3. `/bookui` in the game.

Your own books: export them from the [editor](https://github.com/Obed-source/BookUI-web) (`.bookui`), copy them to `plugins/BookUI/books/` and run `/bookui reload`.

## Commands

`/bookui` or its alias `/bui`. `<player>` also takes selectors such as `@a`.

| Command | Permission | What it does |
|---|---|---|
| `/bookui` | `bookui.command.open` | Opens the default book |
| `/bookui help` | none | Commands the player can use |
| `/bookui open [book] [page]` | `bookui.command.open` | Opens a book. The page is a number or its name |
| `/bookui list` | `bookui.command.list` | Books the player can read |
| `/bookui view <dialog\|book\|auto>` | `bookui.command.view` | Switches renderer. Only with `force-type: player` |
| `/bookui pack` | `bookui.command.pack` | Sends the resource pack again |
| `/bookui give <player> <book>` | `bookui.command.give` | Gives the book as an item |
| `/bookui send <player> <book> [page]` | `bookui.command.send` | Opens a book on a player's screen |
| `/bookui info` | `bookui.command.info` | State of the plugin and warnings |
| `/bookui reload` | `bookui.command.reload` | Settings, messages, books and pack, without stopping the server |

| Permission | Who has it | Includes |
|---|---|---|
| `bookui.player` | everybody | open, list, view, pack |
| `bookui.admin` | operators | give, send, info, reload, update notices, every book, every world |
| `bookui.*` | nobody | both |
| `bookui.book.<book>` | operators (`bookui.book.*`) | Reading that book, when [`books.permissions`](#permissions-per-book) asks for it |
| `bookui.bypass.worlds` | operators | Opening books in the worlds of `books.disabled-worlds` |

`give` and `send` ignore the permissions of the book and the world: the one who runs them decides.

## Configuration

Every key is documented in `config.yml`. The file is versioned with `config-version` and migrated on load:

- Missing keys are merged from the bundled defaults, comments included. Existing values and unknown keys are preserved.
- Renamed or changed keys go through one migration step per `config-version`.
- Before writing, the current file is copied to `backups/config-<timestamp>.yml` (last 10 kept). The write goes to a temporary file that then replaces the original.
- Type mismatches fall back to the default and out-of-range numbers are clamped. Both log a `WARN`.
- On a YAML syntax error the file is left untouched and the parser error is logged. `/bookui reload` keeps the active settings, and a startup uses the defaults.
- A `config-version` newer than the plugin's is loaded read-only.

`lang/*.yml` gets the same merge and backups.

### Books by world

A fixed menu item, NPC or command can open a different book in each world. With this, `/bookui open menu` opens `menu-survival` in `survival`:

```yaml
books:
  by-world:
    menu:
      survival: menu-survival
      "skyblock*": menu-skyblock
```

- Books without an entry are the same in every world. In worlds without a rule, `menu` itself opens.
- An exact world name wins over a pattern with `*`, and the longest pattern over the shorter ones.
- It applies to `/bookui`, `open`, `send`, the book item (`item.open-with-view: true`) and the API.

### Permissions per book

Every book is free to read unless it is listed here:

```yaml
books:
  permissions:
    vip-guide: true                    # bookui.book.vip-guide
    staff: myserver.staff              # your own node
    ranks: "myserver.books.{book}"     # myserver.books.ranks
```

- `"*": true` asks for a permission in all the books that are not listed, and `false` leaves one of them free.
- With `by-world`, the permission is the one of the book that finally opens.

## Languages

`lang/en.yml` and `lang/es.yml`, in MiniMessage format. Copy one with another name (`fr.yml`) for a new language. With
`language: auto` each player gets the language of their game. New messages are added like the options of `config.yml`.

## Placeholders

`%player_name%`, `%player_level%`... in the text of a book show each player their own data. With PlaceholderAPI installed, its placeholders work too.

```
Hello, %player_name%
[bar=%player_health% of=20]
[if %player_level%>=30]You can enter the dungeon.[/if]
```

Without PlaceholderAPI: `player_name`, `player_displayname`, `player_level`, `player_exp`, `player_health`, `player_food_level`,
`player_world`, `player_ping`, `player_x`, `player_y`, `player_z`, `server_online`, `server_max_players`.

- In the double page view an open page updates every `placeholders.refresh-seconds`. The normal book shows the values of the moment it was opened.
- They are text, numbers of a bar and conditions. They cannot choose a picture (`[img=%x%]`).
- Leave room: a long value can push a line past the edge of the page.

## Updates

The plugin looks for new official versions in the [releases](https://github.com/Obed-source/BookUI/releases) of this repository, at start and every 12 hours.

```yaml
updates:
  check: true
  auto-update: false
```

- `auto-update: false` tells the console and the operators that there is a new version.
- `auto-update: true` also downloads it, checks its SHA-256 and leaves it in `plugins/update/`. The server installs it at its next start.
- Snapshots are never offered.

## Making books with an AI

The files of [docs/ai](docs/ai) teach the language of the books to any AI. Attach `SKILL.md` and `references/items.md` (and `references/textures.md` if you want other pictures of the game), ask for your book and paste the answer in the Code mode of the editor.

## For developers

[docs/API.md](docs/API.md): open books, events, your own placeholders and buttons, books inside your plugin.

Build it with Java 21: `./gradlew build` leaves the plugin and `BookUI-API-<version>.jar` in `build/libs/`.
`./gradlew layoutCheck "-Pbook=<file.bookui>"` checks that a book fits its pages. `./gradlew filmCheck` checks the animations.

## Wiki

- Website: [bookui-wiki.obed-source.workers.dev](https://bookui-wiki.obed-source.workers.dev)
- In this repository: [English](wiki/en/index.md) · [Español](wiki/es/index.md)

The jar includes [Adventure](https://github.com/PaperMC/adventure) (MIT) for Spigot. Paper uses its own.

---

BookUI is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft. The pictures of the game belong to Mojang.
