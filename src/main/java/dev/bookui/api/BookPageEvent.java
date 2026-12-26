package dev.bookui.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A player turned to other pages. Only in the double page view: Minecraft does not tell the server otherwise. */
public class BookPageEvent extends BookEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final int page;

    public BookPageEvent(@NotNull Player player, @NotNull String bookId, int page) {
        super(player, bookId);
        this.page = page;
    }

    /** Number of the page on the left. */
    public int getPage() {
        return page;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
