# API

Compile against `BookUI-API-<version>.jar` (do not include it in your jar) and add this to your `plugin.yml`:

```yaml
depend: [BookUI]        # or softdepend, if your plugin also works without it
```

```kotlin
dependencies { compileOnly(files("libs/BookUI-API-1.0.0.jar")) }
```

Everything goes through `BookUIApi`, from the server's thread (on Folia, from the thread of the player's region):

```java
BookUIApi books = BookUIApi.get();      // also in Bukkit's ServicesManager

books.open(player, "server");             // first page
books.open(player, "server", 5);          // page 5
books.openPage(player, "server", "rules");// a page by its name, hidden ones too
books.give(player, "server");             // as an item
books.close(player);
```

`open` and `openPage` follow `books.by-world` of `config.yml`: in some worlds another book may open, and `BookOpenEvent` has the id of that one.
Permissions are not checked.

A book's id is its file name without the extension, in lower case. Books load in the background: before `BooksLoadedEvent`,
`isReady()` is false, `books()` is empty and `open` returns false.

## Placeholders

```java
books.registerPlaceholder(this, "myplugin_coins", player -> coins.get(player.getUniqueId()));
```

`%myplugin_coins%` now works in every book, with no need for PlaceholderAPI. It is asked for each time a page is drawn and
every `placeholders.refresh-seconds` while it is open: answer from memory, never from a database.

## Buttons

```
[link action="myplugin_buy:sword" hover="100 coins"]Buy[/link]
```

```java
books.registerAction(this, "myplugin_buy", (player, book, argument) -> {
    shop.buy(player, argument);           // "sword"
    books.refresh(player);                // shows the new values now
});
```

The book stays open. `open`, `close`, `show` and `toggle` are taken by the plugin.

## Switches

`variable(player, book, name)` and `setVariable(...)` read and change what `[toggle var=name]` and `[if on=name]` use. They
last until the server stops: save them yourself and set them when the player joins.

## Books of your plugin

```java
books.registerBook(this, "myguide", getDataFolder().toPath().resolve("myguide.bookui"));
```

Do it in `onEnable`: it loads with the others. Later on, call `reload()`. If the server has a book with the same id in its
folder, that one is used.

## Events

| Event | When |
|---|---|
| `BookOpenEvent` | Before a book opens. Can be cancelled, and the page changed |
| `BookPageEvent` | The player turned the page |
| `BookCloseEvent` | The book was closed, or another screen took its place |
| `BooksLoadedEvent` | Books are ready: at start and after each reload |

`BookPageEvent`, `BookCloseEvent` and `reading(player)` only know about the double page view: the normal book of Minecraft tells the server nothing.

Placeholders, buttons and books you registered go away when your plugin is disabled.
