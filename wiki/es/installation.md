# Instalación

1. Descarga `BookUI-<versión>.jar` de la [última versión](https://github.com/Obed-source/BookUI/releases/latest).
2. Ponlo en la carpeta `plugins` y arranca el servidor.
3. Entra y ejecuta `/bookui`. Se abre la guía de bienvenida.

`BookUI-API-<versión>.jar` es solo para quien programa plugins. No lo pongas en el servidor.

## Archivos del plugin

| En `plugins/BookUI/` | Qué es |
|---|---|
| `config.yml` | [Configuración](configuration.md) |
| `lang/` | [Mensajes](languages.md) |
| `books/` | Los libros: archivos `.bookui` y `.bb` |
| `bookui-pack-<plantilla>.zip` | El [paquete de recursos](resource-pack.md), listo para enviar |
| `backups/` | Las últimas 10 versiones de los archivos que cambió una actualización |

## Libros de ejemplo

| Libro | Tema |
|---|---|
| `server` | Guía de bienvenida para un servidor |
| `classes` | Las clases de un RPG |
| `technomagic` | Contenido propio: máquinas, hechizos y materiales |

![Una página de la guía de bienvenida](../images/server-1.gif)

Copia de ellos lo que te guste. Para ocultar uno, añade su nombre a `books.disabled` en la configuración.

## Desinstalar

Para el servidor, y borra el jar y `plugins/BookUI/`. El plugin no deja nada en tus mundos.
