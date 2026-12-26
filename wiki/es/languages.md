# Idiomas

Los mensajes están en `plugins/BookUI/lang/`: `en.yml` y `es.yml`. Pon `language` en `config.yml`:

| Valor | Resultado |
|---|---|
| `en`, `es` | Todos leen ese idioma |
| `auto` | Cada jugador lee el idioma de su juego, o inglés si no hay archivo para él |

## Cambiar un mensaje

Edita el archivo y ejecuta `/bookui reload`. El formato es [MiniMessage](https://docs.advntr.dev/minimessage/format.html): `<red>`, `<bold>` y demás. Deja un mensaje vacío (`""`) para ocultarlo.

## Añadir un idioma

Copia `en.yml` con otro nombre, como `fr.yml`, y tradúcelo. Las versiones nuevas del plugin añaden sus mensajes nuevos a tu archivo y conservan tus textos.

El texto de los libros no está aquí: cada libro se escribe en su idioma.
