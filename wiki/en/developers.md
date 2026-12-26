# For developers

Other plugins can open books, add placeholders and buttons, and bring their own books.

Compile against `BookUI-API-<version>.jar`, from the [releases](https://github.com/Obed-source/BookUI/releases/latest), without including it in your jar. Add this to your `plugin.yml`:

```yaml
softdepend: [BookUI]
```

```java
BookUIApi books = BookUIApi.get();

books.open(player, "server");
books.registerPlaceholder(this, "myplugin_coins", p -> coins.get(p.getUniqueId()));
books.registerAction(this, "myplugin_buy", (p, book, argument) -> shop.buy(p, argument));
```

In a book:

```
You have %myplugin_coins% coins
[link action="myplugin_buy:sword"]Buy the sword[/link]
```

The methods, the events and the books of your plugin are in [API.md](https://github.com/Obed-source/BookUI/blob/master/docs/API.md).

## Build the plugin

With Java 21:

```
git clone https://github.com/Obed-source/BookUI.git
cd BookUI
./gradlew build
```

The jars are left in `build/libs/`.
