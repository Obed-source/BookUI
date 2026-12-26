# template-1
It replaces the book screen of the game while the resource pack is on (Minecraft does not allow one background per book).

- `assets/minecraft/textures/gui/book.png`: 512x512, twice the size of the original. The book is at x 20-166, y 1-181 of the original size.
- `assets/minecraft/textures/gui/sprites/widget/page_{forward,backward}[_highlighted].png`: 46x26, twice the original.
- `assets/minecraft/textures/gui/sprites/widget/text_field[_highlighted].png`: every text field of the game while the pack is on.

Text area, in the original size: x 36-150, y 32-160. Keep it light, so the dark text can be read.
For a new template, copy this folder to `themes/<name>/`, change the pictures and build.
