# Paquete de recursos

El paquete lleva el aspecto del libro y las imágenes de todos tus libros. El plugin lo crea al arrancar y en cada `/bookui reload`. Sin él, los jugadores ven cuadrados vacíos.

## Cómo enviarlo

Pon `resource-pack.mode` en `config.yml`:

| Modo | Qué pasa |
|---|---|
| `none` | El plugin no envía nada. Dales tú `plugins/BookUI/bookui-pack-<plantilla>.zip` a los jugadores |
| `self-host` | El plugin sirve el archivo desde tu servidor. Necesitas un puerto abierto |
| `url` | Los jugadores lo descargan de una dirección donde subes el archivo |

### self-host

```yaml
resource-pack:
  mode: self-host
  self-host:
    bind: 0.0.0.0
    port: 8765
    public-address: play.example.com
```

`public-address` es la dirección con la que entran los jugadores, sin el puerto. Abre el puerto 8765 (TCP) en tu cortafuegos o en el panel de tu alojamiento.

### url

```yaml
resource-pack:
  mode: url
  url: "https://example.com/bookui-pack.zip"
```

La dirección tiene que descargar el archivo directamente, no abrir una página. Cuando cambian los libros cambia el paquete: súbelo otra vez.

## Otras opciones

| Opción | Qué hace |
|---|---|
| `sha1` | SHA-1 del archivo de `url`. Vacío: el del paquete que creó el plugin |
| `required` | Desconecta a quien rechaza el paquete |
| `send-on-join` | Lo envía cuando entra un jugador |
| `extract-bundled` | `false` te deja editar los archivos de `plugins/BookUI/base/` |

## Aspecto del libro

`resource-pack.theme` tiene cuatro valores: `template-1` (pergamino gastado), `template-2` (el libro del juego), `template-3` (cuero rojo con cinta) y `template-4` (cuero marrón con esquinas de oro).

![template-3 y template-4](../images/templates.png)

Minecraft usa un solo aspecto para todos los libros del servidor.
