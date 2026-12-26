# Placeholders

A placeholder in the text of a book shows each player their own data.

```
Hello, %player_name%
[bar=%player_exp% style=exp w=62]
[if %player_level%>=30]You can enter the dungeon.[/if]
```

## Without other plugins

| Placeholder | Value |
|---|---|
| `%player_name%`, `%player_displayname%` | Name |
| `%player_level%`, `%player_exp%` | Level, and percentage to the next one |
| `%player_health%`, `%player_food_level%` | Health and food, from 0 to 20 |
| `%player_world%` | World |
| `%player_x%`, `%player_y%`, `%player_z%` | Position |
| `%player_ping%` | Ping |
| `%server_online%`, `%server_max_players%` | Players online, and the maximum |

With [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) installed, all of its placeholders work too.

## Good to know

- In the double page an open page is updated every `placeholders.refresh-seconds`. The normal book shows the values of the moment it was opened.
- They work in text, tooltips, commands, bars and conditions. They cannot choose a picture.
- Leave room: a long value can push a line past the edge of the page.
