# Languages

The messages are in `plugins/BookUI/lang/`: `en.yml` and `es.yml`. Set `language` in `config.yml`:

| Value | Result |
|---|---|
| `en`, `es` | Everybody reads that language |
| `auto` | Each player reads the language of their game, or English when there is no file for it |

## Change a message

Edit the file and run `/bookui reload`. The format is [MiniMessage](https://docs.advntr.dev/minimessage/format.html): `<red>`, `<bold>` and so on. Leave a message empty (`""`) to hide it.

## Add a language

Copy `en.yml` with another name, such as `fr.yml`, and translate it. New versions of the plugin add their new messages to your file and keep your texts.

The text of the books is not here: each book is written in its own language.
