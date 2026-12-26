# Actualizaciones

El plugin busca versiones oficiales nuevas en sus [releases](https://github.com/Obed-source/BookUI/releases), al arrancar y cada 12 horas.

```yaml
updates:
  check: true
  auto-update: false
```

| `check` | `auto-update` | Qué pasa |
|---|---|---|
| `true` | `false` | Avisa a la consola y a los operadores, con el enlace |
| `true` | `true` | Además la descarga, y se instala la próxima vez que arranque el servidor |
| `false` | cualquiera | Nada. El plugin no se conecta a GitHub |

`/bookui info` también lo muestra.

## Cómo se instala

La descarga se compara con el SHA-256 que da GitHub, y se deja en `plugins/update/` con el nombre del jar que tienes. El propio servidor la pone en su sitio en el siguiente arranque. El plugin nunca reinicia el servidor.

Se conservan tu configuración, tus mensajes y tus libros. En [Configuración](configuration.md) se explica cómo se añaden las opciones nuevas.

## A mano

Para el servidor, sustituye el jar de `plugins/` y arráncalo otra vez.

## Snapshots

Las releases marcadas como **Pre-release** son compilaciones de prueba. El plugin nunca las ofrece ni las instala. A quien usa una snapshot se le ofrece la versión oficial cuando sale.
