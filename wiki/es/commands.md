# Comandos y permisos

`/bui` es la forma corta de `/bookui`. `<jugador>` también acepta selectores como `@a`.

| Comando | Permiso | Qué hace |
|---|---|---|
| `/bookui` | `bookui.command.open` | Abre el libro por defecto |
| `/bookui help` | ninguno | Comandos que puedes usar |
| `/bookui open [libro] [página]` | `bookui.command.open` | Abre un libro. La página es un número o su nombre |
| `/bookui list` | `bookui.command.list` | Libros que puedes leer |
| `/bookui view <dialog\|book\|auto>` | `bookui.command.view` | Cambia entre dialog y libro escrito. Solo con `books.force-type: player` |
| `/bookui pack` | `bookui.command.pack` | Te envía otra vez el paquete de recursos |
| `/bookui give <jugador> <libro>` | `bookui.command.give` | Da el libro como objeto |
| `/bookui send <jugador> <libro> [página]` | `bookui.command.send` | Abre un libro en la pantalla de un jugador |
| `/bookui info` | `bookui.command.info` | Estado del plugin y avisos |
| `/bookui reload` | `bookui.command.reload` | Lee de nuevo la configuración, los mensajes, los libros y el paquete |

`give` y `send` no miran los permisos del libro ni del mundo: decide quien los ejecuta.

## Grupos de permisos

| Permiso | Quién lo tiene | Incluye |
|---|---|---|
| `bookui.player` | todos | open, list, view, pack |
| `bookui.admin` | operadores | give, send, info, reload, avisos de versiones, todos los libros, todos los mundos |
| `bookui.*` | nadie | los dos |

## Otros permisos

| Permiso | Para qué sirve |
|---|---|
| `bookui.book.<libro>` | Leer ese libro, cuando [`books.permissions`](configuration.md#permisos-por-libro) lo pide |
| `bookui.book.*` | Leer todos los libros |
| `bookui.bypass.worlds` | Abrir libros en los mundos de `books.disabled-worlds` |
| `bookui.update.notify` | Enterarse de las [versiones nuevas](updates.md) |
