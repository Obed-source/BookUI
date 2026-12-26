# Problemas

| Qué pasa | Qué hacer |
|---|---|
| Cuadrados vacíos en el libro | El jugador no tiene el paquete de recursos. Ejecuta `/bookui pack` y revisa su [configuración](resource-pack.md) |
| El paquete no se descarga | Con `self-host`, revisa `public-address` y que el puerto esté abierto. Con `url`, que la dirección descargue el archivo directamente |
| Imágenes antiguas tras un cambio | El paquete ha cambiado. Con `mode: url`, sube el nuevo |
| Nada se mueve | El jugador ve el libro normal. La doble página necesita Spigot 1.21.6 o Paper 1.21.7, y un jugador en 1.21.6 |
| El juego avisa de una pantalla personalizada | Minecraft lo hace con todas las pantallas que envía un servidor. No se puede quitar |
| No existe el libro | El archivo tiene que estar en `plugins/BookUI/books/`. Ejecuta `/bookui reload` y lee la consola |
| Falta parte de una página | Tiene demasiadas líneas. `/bookui info` las indica |
| "config.yml has a mistake" | La consola indica la línea. Se conserva la configuración anterior hasta que lo corrijas |

## Pedir ayuda

Abre un [issue](https://github.com/Obed-source/BookUI/issues) con el resultado de `/bookui info`, la parte de la consola que nombra a BookUI y, si puedes, el libro.
