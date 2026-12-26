# Installation

1. Download `BookUI-<version>.jar` from the [latest release](https://github.com/Obed-source/BookUI/releases/latest).
2. Put it in the `plugins` folder and start the server.
3. Join and run `/bookui`. The welcome guide opens.

`BookUI-API-<version>.jar` is only for people who program plugins. Do not put it on the server.

## Files of the plugin

| In `plugins/BookUI/` | What it is |
|---|---|
| `config.yml` | [Settings](configuration.md) |
| `lang/` | [Messages](languages.md) |
| `books/` | The books: `.bookui` and `.bb` files |
| `bookui-pack-<theme>.zip` | The [resource pack](resource-pack.md), ready to send |
| `backups/` | The last 10 versions of the files that an update changed |

## Sample books

| Book | About |
|---|---|
| `server` | A welcome guide for a server |
| `classes` | The classes of an RPG |
| `technomagic` | Custom content: machines, spells and materials |

![A page of the welcome guide](../images/server-1.gif)

Copy what you like from them. To hide one, add its name to `books.disabled` in the settings.

## Uninstall

Stop the server, and delete the jar and `plugins/BookUI/`. The plugin leaves nothing in your worlds.
