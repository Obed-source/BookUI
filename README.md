# BookUI: interactive books for Paper

Books with pictures, animations, buttons, tables and inventories for Minecraft servers. They are made with a [visual editor](https://github.com/Obed-source/BookUI-web), without mods: players only need the resource pack that the plugin creates by itself.

![Tooltips with pictures](wiki/images/hovers.gif)

- **Server:** Paper 1.20.6 or newer, Java 21. The double page view with animations needs Paper 1.21.7 or newer and players on 1.21.6 or newer. Everybody else gets the normal Minecraft book.
- **Three sample books**, in English: `server` (welcome guide), `classes` (RPG classes) and `technomagic` (custom content).
- **Four book designs**, languages, placeholders and an API for other plugins.

**[Download](https://github.com/Obed-source/BookUI/releases/latest)** · **[Wiki in English](wiki/en/index.md)** · **[Wiki en español](wiki/es/index.md)** · **[Editor](https://github.com/Obed-source/BookUI-web)**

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
| `/bookui view <dialog\|book\|auto>` | `bookui.command.view` | Double page or normal book |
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
| `bookui.book.<book>` | operators (`bookui.book.*`) | Reading that book, when `books.per-book-permissions` is on |
| `bookui.bypass.worlds` | operators | Opening books in the worlds of `books.disabled-worlds` |

`give` and `send` ignore the permissions of the book and the world: the one who runs them decides.

## Configuration

Every option is explained in `config.yml`. Updates look after the file by themselves:

- New options are added with their comments. Your values, and the keys the plugin does not know, stay.
- The previous file goes to `backups/` (the last 10 are kept).
- A value of the wrong kind or out of range is replaced by a safe one, with a warning in the console.
- A file with a YAML mistake is never touched: the console says the line, and the previous settings stay (the default ones at start).
- A file from a newer version of the plugin is read, but not changed.

`config-version` belongs to the plugin: do not edit it.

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

| Push to | GitHub Actions |
|---|---|
| `master` | Publishes a release. The version is the one of `gradle.properties` or, when that one is out, the next patch number |
| another branch | Publishes a snapshot (pre-release), replaced on each push |
| a pull request to `master` | Builds and checks it. It is released when merged |

Changes that only touch the documentation publish nothing.

## The wiki as a website

`wiki/` is a static site in English and Spanish. `python wiki/wiki.py` writes it in `wiki/dist/`.

- **Vercel:** import this repository with `wiki` as the root directory. `vercel.json` has the rest.
- **Cloudflare Pages:** root directory `wiki`, build command `python3 wiki.py`, output directory `dist`.

---

BookUI is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft. The pictures of the game belong to Mojang.
