package dev.bookui.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A player closed a book, or another screen took its place. Only in the double page view. */
public class BookCloseEvent extends BookEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public BookCloseEvent(@NotNull Player player, @NotNull String bookId) {
        super(player, bookId);
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
