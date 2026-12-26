# Hacer libros

Lo más fácil es el [editor visual](https://github.com/Obed-source/BookUI-web): escribes el libro, lo ves como en el juego y lo exportas. También tiene [su propia wiki](https://github.com/Obed-source/BookUI-web/blob/master/wiki/es/index.md).

![Botones que reaccionan](../images/buttons.gif)

## Añadir un libro al servidor

1. Expórtalo desde el editor. Obtienes `<nombre>.bookui`.
2. Cópialo a `plugins/BookUI/books/`.
3. Ejecuta `/bookui reload`.
4. Ábrelo con `/bookui open <nombre>`.

El nombre del archivo, en minúsculas, es el nombre del libro.

## Dos tipos de archivo

| Archivo | Qué lleva |
|---|---|
| `.bookui` | Texto, tus imágenes y las texturas del juego que usa. Funciona en cualquier servidor |
| `.bb` | Solo texto. Las texturas salen de un cliente de Minecraft, que el plugin descarga de Mojang una vez |

Si dos archivos se llaman igual, se usa el `.bookui`.

## Escrito a mano

Un archivo `.bb` es texto normal:

```
[book title="Normas" author="Staff" lang=es]

[page id=indice]
[h1]Normas[/h1]
[center]Hola, %player_name%[/center]
[hr]
[link page=chat]Chat[/link]
[link cmd="/spawn" hover="Clic para ir"]Ir al spawn[/link]

[page id=chat]
[h3]Chat[/h3]
[img=book size=32 side]Sé amable.
Sin spam.
[clear]
[link page=indice]Volver[/link]
```

El lenguaje completo está en [SKILL.md](https://github.com/Obed-source/BookUI/blob/master/docs/ai/SKILL.md) (en inglés). Una IA también puede leer ese archivo y escribir el libro por ti.

## Tamaño de una página

| Edición | Ancho | Líneas |
|---|---|---|
| Doble página | 128 px | 19 |
| Libro normal | 114 px | 14 |

Lo que no cabe no se dibuja. `/bookui info` y la consola indican las páginas que necesitan un cambio.

## Listas en las que se puede buscar

![Búsqueda en una lista](../images/search.gif)

## Inventarios y mesas de trabajo

![Inventarios](../images/inventory.gif)

![Mesa de trabajo](../images/crafting.gif)

![Yunque](../images/anvil.gif)

![Mesa de encantamientos](../images/enchanting.gif)

![Soporte para pociones](../images/brewing.gif)
