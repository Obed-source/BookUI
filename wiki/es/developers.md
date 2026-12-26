# Para desarrolladores

Otros plugins pueden abrir libros, añadir placeholders y botones, y traer sus propios libros.

Compila con `BookUI-API-<versión>.jar`, de las [releases](https://github.com/Obed-source/BookUI/releases/latest), sin incluirlo en tu jar. Añade esto a tu `plugin.yml`:

```yaml
softdepend: [BookUI]
```

```java
BookUIApi books = BookUIApi.get();

books.open(player, "server");
books.registerPlaceholder(this, "myplugin_coins", p -> coins.get(p.getUniqueId()));
books.registerAction(this, "myplugin_buy", (p, book, argument) -> shop.buy(p, argument));
```

En un libro:

```
Tienes %myplugin_coins% monedas
[link action="myplugin_buy:sword"]Comprar la espada[/link]
```

Los métodos, los eventos y los libros de tu plugin están en [API.md](https://github.com/Obed-source/BookUI/blob/master/docs/API.md) (en inglés).

## Compilar el plugin

Con Java 21:

```
git clone https://github.com/Obed-source/BookUI.git
cd BookUI
./gradlew build
```

Los jar quedan en `build/libs/`.
