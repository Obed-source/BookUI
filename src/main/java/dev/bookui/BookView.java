package dev.bookui;

import org.bukkit.entity.Player;

import java.nio.file.Path;

/**
 * Alternative way of showing a book. The default is the vanilla book screen (Player#openBook).
 * The Dialog implementation (Paper 1.21.7+) lives in the "dialog" source set and is loaded by reflection,
 * so this jar still runs on 1.20.6 servers.
 */
public interface BookView {

    /** Shows a loaded book starting at page index {@code page} (0-based). Called on the main thread. */
    void show(Player player, BookBuilder.Pages book, int page);

    /** Shows a single page: on the side of the spread that was clicked or, without one, on its own. */
    void show(Player player, String bookId, BookComponents.Sheet page);

    /** Draws what the player has open again (new variables or placeholders). */
    void refresh(Player player);

    /** True when page index {@code page} of that book is on the player's screen. */
    boolean showing(Player player, String bookId, int page);

    /** Id of the book the player has open, or null. */
    String reading(Player player);

    /** Closes the player's book. */
    void close(Player player);

    /** Re-reads the pack metrics (book texture, arrows) after a reload or a theme change. Any thread. */
    void reload(Path packZip);

    /** Closes every open book and forgets what was drawn: the books are about to be loaded again. Main thread. */
    void closeAll();

    /** The plugin is being disabled. */
    void dispose();

    /** Forgets what the player had open, without touching their screen. */
    void forget(Player player);

    /** Books open, how many of them move, and the time each picture takes. */
    Stats stats();

    record Stats(int open, long moving, long micros) {
    }
}
