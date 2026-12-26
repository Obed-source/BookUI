package dev.bookui;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.function.BiConsumer;

/** The Dialog screen of this server. What it makes (actions, dialogs) is its own business: they are only handed back to it. */
public interface Dialogs {

    /** Name of the text field, when a dialog has one. */
    String FIELD = "q";

    record Field(Component label, int width, int max, String initial) {
    }

    record Button(Component label, Component tooltip, int width, Object action) {
    }

    /** What a button does: run gets the player and what the text field says, or null. On the player's thread. */
    Object action(BiConsumer<Player, String> run);

    /** field and second may be null. With one button, it is also what Escape does; with two, the second. Any thread. */
    Object dialog(Component body, int width, boolean escape, Field field, Button first, Button second);

    void show(Player player, Object dialog);

    void close(Player player);
}
