# Configuración

El archivo es `plugins/BookUI/config.yml`. Aplica los cambios con `/bookui reload`.

## General

| Opción | Por defecto | Qué hace |
|---|---|---|
| `language` | `en` | Idioma de los mensajes. `es` para español, `auto` usa el de cada jugador |
| `debug` | `false` | Escribe más detalles en la consola |
| `updates.check` | `true` | Busca [versiones nuevas](updates.md) |
| `updates.auto-update` | `false` | Además las descarga |

## Libros

| Opción | Por defecto | Qué hace |
|---|---|---|
| `books.default` | `server` | El libro de `/bookui` |
| `books.force-type` | `auto` | `auto`: forzado por versión, dialog donde se soporta y libro escrito en el resto. `book`: libro escrito para todos. `player`: como `auto`, pero cada jugador puede cambiar con `/bookui view` |
| `books.remember-page` | `false` | El libro se abre en la página donde lo dejó el jugador, hasta que se desconecta |
| `books.by-world` | vacío | [Otro libro en algunos mundos](#libros-por-mundo) |
| `books.permissions` | vacío | [Libros que necesitan un permiso](#permisos-por-libro) |
| `books.disabled` | vacío | Libros que no se cargan |
| `books.disabled-worlds` | vacío | Mundos donde no se pueden abrir libros |

### Libros por mundo

El mismo comando, objeto o botón de un menú abre un libro distinto en cada mundo. Aquí `/bookui open menu` abre `menu-survival` en `survival`:

```yaml
books:
  by-world:
    menu:
      survival: menu-survival
      "skyblock*": menu-skyblock
```

- Los libros que no aparecen son iguales en todos los mundos. En los mundos sin regla se abre el propio libro.
- `*` equivale a cualquier texto, y el nombre va entre comillas. Un nombre exacto gana a un patrón, y el patrón más largo a los más cortos. Las mayúsculas no cuentan.
- Se aplica a `/bookui`, `open`, `send`, el libro como objeto y la API. El objeto necesita `item.open-with-view: true` y conserva su nombre.
- Hay un solo salto: el libro que se abre no se vuelve a buscar en la tabla.
- Si el otro libro no existe, la consola avisa y se abre el de siempre. Si le falta la página pedida, se abre por la primera.
- Una doble página abierta se cierra cuando el jugador pasa a un mundo que tiene otro libro para ella.

Para cambiar solo una parte de un libro, usa `[if %player_world%=survival]` dentro de él.

`books.disabled-worlds` es otra cosa: en esos mundos no se abre ningún libro.

### Permisos por libro

Todos los libros son libres salvo los que aparecen aquí:

```yaml
books:
  permissions:
    vip-guide: true                    # bookui.book.vip-guide
    staff: myserver.staff              # tu propio nodo
    ranks: "myserver.books.{book}"     # myserver.books.ranks
```

| Valor | Permiso |
|---|---|
| `true` | `bookui.book.<libro>` |
| texto | Ese mismo. `{book}` se cambia por el nombre del libro |
| `false` | Ninguno |

- `"*"` vale para todos los libros que no aparecen: `"*": true` pide `bookui.book.<libro>` en cada uno.
- `bookui.book.*` lee todos los libros, tengan el permiso que tengan. Los operadores lo tienen.
- Con `by-world`, cuenta el permiso del libro que se abre al final.
- `give`, `send` y la API no lo miran.

## El libro como objeto

| Opción | Por defecto | Qué hace |
|---|---|---|
| `item.open-with-view` | `true` | El clic derecho abre el libro actualizado. `false`: el texto que tenía el objeto al darlo |
| `item.replace-old-copies` | `true` | Al dar un libro se quitan sus copias antiguas |
| `item.give-on-first-join` | vacío | Libros para los jugadores nuevos: `[server]` |
| `item.glow` | `true` | El brillo de encantamiento |
| `item.lore` | vacío | Líneas bajo el nombre |

## Doble página

| Opción | Por defecto | Qué hace |
|---|---|---|
| `animations.enabled` | `true` | Imágenes en movimiento |
| `animations.max-fps` | `20` | Imágenes por segundo, de 1 a 20. Un número menor envía menos datos |
| `animations.tooltip-fps` | `10` | Lo mismo, dentro de los tooltips |
| `animations.adapt-to-ping` | `true` | Menos imágenes para quien tiene mala conexión |
| `dialog.close-with-escape` | `true` | La tecla Escape cierra el libro |
| `dialog.page-numbers` | `true` | Muestra los números de página |
| `dialog.page-sound` | pasar página | Nombre, volumen y tono del sonido. Un nombre vacío es silencio |

## Placeholders e imágenes

| Opción | Por defecto | Qué hace |
|---|---|---|
| `placeholders.enabled` | `true` | Sustituye `%player_name%` y los demás |
| `placeholders.refresh-seconds` | `2` | Segundos entre actualizaciones de una página abierta. `0`: solo al abrirla |
| `icons` | `auto` | Iconos pequeños del juego (`vanilla`) o del paquete (`custom`) |
| `assets.client-jar` | `auto` | Ruta de un cliente de Minecraft, para los libros `.bb` |
| `assets.download-client` | `true` | Descarga el cliente de Mojang una vez cuando un libro `.bb` lo necesita |

Las opciones de `resource-pack` tienen [su propia página](resource-pack.md).

## Versionado y migración

- `config-version` identifica el formato del archivo. Las claves renombradas o modificadas pasan por un paso de migración por versión. No la edites.
- Las claves que faltan se toman de los valores por defecto del jar, con sus comentarios. Se conservan los valores existentes y las claves desconocidas.
- El archivo actual se copia a `backups/config-<fecha>.yml` antes de escribir. Se guardan los 10 últimos.
- Un tipo incorrecto usa el valor por defecto y un número fuera de rango se ajusta al límite. Ambos registran un `WARN`.
- Con un error de sintaxis YAML el archivo no se toca y se registra el error del parser. `/bookui reload` conserva la configuración activa, y un arranque usa los valores por defecto.
- Una `config-version` más nueva que la del plugin se carga en modo de solo lectura.
