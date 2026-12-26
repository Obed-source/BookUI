# Configuration

The file is `plugins/BookUI/config.yml`. Apply your changes with `/bookui reload`.

## General

| Option | Default | What it does |
|---|---|---|
| `language` | `en` | Language of the messages. `auto` uses the one of each player |
| `debug` | `false` | Writes more details in the console |
| `updates.check` | `true` | Looks for [new versions](updates.md) |
| `updates.auto-update` | `false` | Downloads them too |

## Books

| Option | Default | What it does |
|---|---|---|
| `books.default` | `server` | The book of `/bookui` |
| `books.force-type` | `auto` | `auto`: forced by version, dialog where it is supported and written book on the rest. `book`: written book for everybody. `player`: like `auto`, but players can switch with `/bookui view` |
| `books.remember-page` | `false` | A book opens on the page where the player left it, until they disconnect |
| `books.per-book-permissions` | `false` | Each book needs `bookui.book.<book>` |
| `books.disabled` | empty | Books that are not loaded |
| `books.disabled-worlds` | empty | Worlds where books cannot be opened |

## The book as an item

| Option | Default | What it does |
|---|---|---|
| `item.open-with-view` | `true` | A right click opens the up-to-date book. `false`: the text that the item had when it was given |
| `item.replace-old-copies` | `true` | Giving a book takes away the old copies of it |
| `item.give-on-first-join` | empty | Books for new players: `[server]` |
| `item.glow` | `true` | The enchanted shine |
| `item.lore` | empty | Lines under the name |

## Double page

| Option | Default | What it does |
|---|---|---|
| `animations.enabled` | `true` | Moving pictures |
| `animations.max-fps` | `20` | Pictures per second, from 1 to 20. A lower number sends less data |
| `animations.tooltip-fps` | `10` | The same, inside tooltips |
| `animations.adapt-to-ping` | `true` | Fewer pictures for players with a bad connection |
| `dialog.close-with-escape` | `true` | The Escape key closes the book |
| `dialog.page-numbers` | `true` | Shows the page numbers |
| `dialog.page-sound` | page turn | Name, volume and pitch of the sound. An empty name is silence |

## Placeholders and pictures

| Option | Default | What it does |
|---|---|---|
| `placeholders.enabled` | `true` | Replaces `%player_name%` and the others |
| `placeholders.refresh-seconds` | `2` | Seconds between updates of an open page. `0`: only when it opens |
| `icons` | `auto` | Small icons from the game (`vanilla`) or from the pack (`custom`) |
| `assets.client-jar` | `auto` | Path of a Minecraft client, for plain `.bb` books |
| `assets.download-client` | `true` | Downloads the client from Mojang once when a `.bb` book needs it |

The options of `resource-pack` have [their own page](resource-pack.md).

## Versioning and migration

- `config-version` identifies the format of the file. Renamed or changed keys go through one migration step per version. Do not edit it.
- Missing keys are merged from the bundled defaults, comments included. Existing values and unknown keys are preserved.
- The current file is copied to `backups/config-<timestamp>.yml` before writing. The last 10 are kept.
- Type mismatches fall back to the default and out-of-range numbers are clamped. Both log a `WARN`.
- On a YAML syntax error the file is left untouched and the parser error is logged. `/bookui reload` keeps the active settings, and a startup uses the defaults.
- A `config-version` newer than the plugin's is loaded read-only.
