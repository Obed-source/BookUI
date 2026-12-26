package dev.bookui.api;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/** Something happened with a book. */
public abstract class BookEvent extends PlayerEvent {
    private final String bookId;

    protected BookEvent(@NotNull Player player, @NotNull String bookId) {
        super(player);
        this.bookId = bookId;
    }

    public @NotNull String getBookId() {
        return bookId;
    }
}
