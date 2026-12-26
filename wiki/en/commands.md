# Commands and permissions

`/bui` is the short form of `/bookui`. `<player>` also takes selectors such as `@a`.

| Command | Permission | What it does |
|---|---|---|
| `/bookui` | `bookui.command.open` | Opens the default book |
| `/bookui help` | none | Commands you can use |
| `/bookui open [book] [page]` | `bookui.command.open` | Opens a book. The page is a number or its name |
| `/bookui list` | `bookui.command.list` | Books you can read |
| `/bookui view <dialog\|book\|auto>` | `bookui.command.view` | Switches between dialog and written book. Only with `books.force-type: player` |
| `/bookui pack` | `bookui.command.pack` | Sends you the resource pack again |
| `/bookui give <player> <book>` | `bookui.command.give` | Gives the book as an item |
| `/bookui send <player> <book> [page]` | `bookui.command.send` | Opens a book on a player's screen |
| `/bookui info` | `bookui.command.info` | State of the plugin and warnings |
| `/bookui reload` | `bookui.command.reload` | Reads the settings, messages, books and pack again |

`give` and `send` ignore the permissions of the book and the world: whoever runs them decides.

## Groups of permissions

| Permission | Who has it | Includes |
|---|---|---|
| `bookui.player` | everybody | open, list, view, pack |
| `bookui.admin` | operators | give, send, info, reload, update notices, every book, every world |
| `bookui.*` | nobody | both |

## Other permissions

| Permission | What it is for |
|---|---|
| `bookui.book.<book>` | Reading that book, when [`books.permissions`](configuration.md#permissions-per-book) asks for it |
| `bookui.book.*` | Reading every book |
| `bookui.bypass.worlds` | Opening books in the worlds of `books.disabled-worlds` |
| `bookui.update.notify` | Hearing about [new versions](updates.md) |
