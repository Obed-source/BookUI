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
| `books.view` | `auto` | `auto`: doble página cuando se puede. `book`: siempre el libro normal |
| `books.remember-page` | `false` | El libro se abre en la página donde lo dejó el jugador, hasta que se desconecta |
| `books.per-book-permissions` | `false` | Cada libro necesita `bookui.book.<libro>` |
| `books.disabled` | vacío | Libros que no se cargan |
| `books.disabled-worlds` | vacío | Mundos donde no se pueden abrir libros |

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

## Cuando se actualiza el plugin

- Las opciones nuevas se añaden a tu archivo, con sus comentarios. Se conservan tus valores y las claves que el plugin no conoce.
- El archivo anterior va a `backups/`.
- Un valor de otro tipo, o fuera de rango, se sustituye por uno seguro, con un aviso en la consola.
- Un archivo con un error de YAML no se toca nunca. La consola indica la línea y se conserva la configuración anterior.

`config-version` es del plugin: no lo edites.
