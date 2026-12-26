# Placeholders

Un placeholder en el texto de un libro muestra a cada jugador sus propios datos.

```
Hola, %player_name%
[bar=%player_exp% style=exp w=62]
[if %player_level%>=30]Puedes entrar en la mazmorra.[/if]
```

## Sin otros plugins

| Placeholder | Valor |
|---|---|
| `%player_name%`, `%player_displayname%` | Nombre |
| `%player_level%`, `%player_exp%` | Nivel, y porcentaje hasta el siguiente |
| `%player_health%`, `%player_food_level%` | Vida y comida, de 0 a 20 |
| `%player_world%` | Mundo |
| `%player_x%`, `%player_y%`, `%player_z%` | Posición |
| `%player_ping%` | Ping |
| `%server_online%`, `%server_max_players%` | Jugadores conectados y el máximo |

Con [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) instalado, también funcionan todos los suyos.

## Conviene saber

- En la doble página, una página abierta se actualiza cada `placeholders.refresh-seconds`. El libro normal muestra los valores del momento en que se abrió.
- Funcionan en texto, tooltips, comandos, barras y condiciones. No pueden elegir una imagen.
- Deja espacio: un valor largo puede sacar una línea del borde de la página.
