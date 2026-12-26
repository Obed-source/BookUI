package dev.bookui.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A player is about to open a book. Cancel it and nothing opens. */
public class BookOpenEvent extends BookEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private int page;
    private boolean cancelled;

    public BookOpenEvent(@NotNull Player player, @NotNull String bookId, int page) {
        super(player, bookId);
        this.page = page;
    }

    /** 1 = the first page. */
    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = Math.max(1, page);
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
