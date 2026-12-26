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
| `books.view` | `auto` | `auto`: double page when possible. `book`: always the normal book |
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

## When the plugin is updated

- New options are added to your file, with their comments. Your values and the keys the plugin does not know stay.
- The previous file goes to `backups/`.
- A value of the wrong kind, or out of range, is replaced by a safe one, with a warning in the console.
- A file with a YAML mistake is never touched. The console says the line, and the previous settings stay.

`config-version` belongs to the plugin: do not edit it.
