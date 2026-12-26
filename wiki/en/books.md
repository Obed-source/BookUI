# Making books

The easiest way is the [visual editor](https://github.com/Obed-source/BookUI-web): you write the book, see it as in the game and export it. It also has [its own wiki](https://github.com/Obed-source/BookUI-web/blob/master/wiki/en/index.md).

![Buttons that react](../images/buttons.gif)

## Add a book to the server

1. Export it from the editor. You get `<name>.bookui`.
2. Copy it to `plugins/BookUI/books/`.
3. Run `/bookui reload`.
4. Open it with `/bookui open <name>`.

The name of the file, in lower case, is the name of the book.

## Two kinds of files

| File | What it has |
|---|---|
| `.bookui` | Text, your pictures and the textures of the game it uses. Works on any server |
| `.bb` | Only text. The textures come from a Minecraft client, which the plugin downloads from Mojang once |

When two files have the same name, the `.bookui` is used.

## Written by hand

A `.bb` file is plain text:

```
[book title="Rules" author="Staff"]

[page id=index]
[h1]Rules[/h1]
[center]Hello, %player_name%[/center]
[hr]
[link page=chat]Chat[/link]
[link cmd="/spawn" hover="Click to go"]Go to spawn[/link]

[page id=chat]
[h3]Chat[/h3]
[img=book size=32 side]Be kind.
No spam.
[clear]
[link page=index]Back[/link]
```

The whole language is in [SKILL.md](https://github.com/Obed-source/BookUI/blob/master/docs/ai/SKILL.md). An AI can also read that file and write the book for you.

## Size of a page

| Edition | Width | Lines |
|---|---|---|
| Double page | 128 px | 19 |
| Normal book | 114 px | 14 |

What does not fit is not drawn. `/bookui info` and the console list the pages that need a change.

## Lists that can be searched

![Searching in a list](../images/search.gif)

## Inventories and workstations

![Inventories](../images/inventory.gif)

![Crafting](../images/crafting.gif)

![Anvil](../images/anvil.gif)

![Enchanting table](../images/enchanting.gif)

![Brewing stand](../images/brewing.gif)
