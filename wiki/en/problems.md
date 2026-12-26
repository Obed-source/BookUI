# Problems

| What happens | What to do |
|---|---|
| Empty squares in the book | The player does not have the resource pack. Run `/bookui pack`, and check its [settings](resource-pack.md) |
| The pack does not download | With `self-host`, check `public-address` and that the port is open. With `url`, that the address downloads the file directly |
| Old pictures after a change | The pack changed. With `mode: url`, upload the new one |
| Nothing moves | The player sees the normal book. The double page needs Spigot 1.21.6 or Paper 1.21.7, and a player on 1.21.6 |
| The game warns about a custom screen | Minecraft does it with every screen that a server sends. It cannot be removed |
| There is no such book | The file must be in `plugins/BookUI/books/`. Run `/bookui reload` and read the console |
| Part of a page is missing | The page has too many lines. `/bookui info` lists them |
| "config.yml has a mistake" | The console says the line. The previous settings stay until you correct it |

## Ask for help

Open an [issue](https://github.com/Obed-source/BookUI/issues) with the output of `/bookui info`, the part of the console that names BookUI and, when possible, the book.
