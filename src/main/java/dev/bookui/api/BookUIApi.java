package dev.bookui.api;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * What other plugins can do with the books. Get it with {@link #get()} (or from Bukkit's ServicesManager) once BookUI is
 * enabled: add {@code depend: [BookUI]} or {@code softdepend: [BookUI]} to your plugin.yml.
 *
 * <p>Call every method from the server's thread, unless it says otherwise. Book ids are the file name without its
 * extension, in lower case. The books load in the background: until {@link #isReady()} there are none (see
 * {@link BooksLoadedEvent}).
 */
public interface BookUIApi {

    /** @throws IllegalStateException when the plugin is not enabled */
    static @NotNull BookUIApi get() {
        BookUIApi api = Holder.api;
        if (api == null) throw new IllegalStateException("BookUI is not enabled");
        return api;
    }

    /** True when the books are loaded. Any thread. */
    boolean isReady();

    /** Every loaded book. */
    @NotNull Collection<BookInfo> books();

    @NotNull Optional<BookInfo> book(@NotNull String bookId);

    // ---------------------------------------------------------------- opening

    /** Opens a book on its first page (or where the player left it, if the server is set up that way). */
    default boolean open(@NotNull Player player, @NotNull String bookId) {
        return open(player, bookId, 0);
    }

    /**
     * Opens a book the way the player reads them (double page or normal book). Permissions are not checked.
     * Where books.by-world of config.yml gives the player's world another book, that one opens.
     *
     * @param page 1 = the first one; 0 = where a book normally opens. The normal book of Minecraft always opens on page 1
     * @return false when there is no such book or another plugin cancelled the {@link BookOpenEvent}
     */
    boolean open(@NotNull Player player, @NotNull String bookId, int page);

    /**
     * Opens a page by the name it has in the book ({@code [page id=name]}), hidden pages too: those are shown on their own.
     *
     * @return false when there is no such book or page, or it was cancelled
     */
    boolean openPage(@NotNull Player player, @NotNull String bookId, @NotNull String pageId);

    /** Closes the book the player is reading. */
    void close(@NotNull Player player);

    /** The book the player has open as a double page. The server cannot know it for the normal book of Minecraft. */
    @NotNull Optional<String> reading(@NotNull Player player);

    /** Draws the open book again now, with new variables and placeholders. */
    void refresh(@NotNull Player player);

    // ---------------------------------------------------------------- items

    /** The book as an item. reader: whose data the text has if Minecraft itself opens it; null = nobody's. */
    @NotNull Optional<ItemStack> item(@NotNull String bookId, @Nullable Player reader);

    /** Puts the book in the player's inventory; false when there is no such book or no room for it. */
    boolean give(@NotNull Player player, @NotNull String bookId);

    /** Id of the book an item is. */
    @NotNull Optional<String> bookOf(@Nullable ItemStack item);

    // ---------------------------------------------------------------- content for each player

    /**
     * A switch of the book ({@code [var name=on]}), used by {@code [toggle var=name]} and {@code [if on=name]}. They are kept
     * in memory until the server stops: set them again when the player joins if you save them.
     */
    boolean variable(@NotNull Player player, @NotNull String bookId, @NotNull String name);

    /** Changes a switch. An open book shows it after {@link #refresh}. */
    void setVariable(@NotNull Player player, @NotNull String bookId, @NotNull String name, boolean value);

    /**
     * Adds {@code %name%} to the text of every book. The value is asked for on the server's thread each time a page is drawn, so
     * answer from memory. PlaceholderAPI is not needed.
     *
     * @param name with a "_" and no spaces, such as {@code myplugin_coins}. The same name again replaces it
     */
    void registerPlaceholder(@NotNull Plugin plugin, @NotNull String name, @NotNull Function<@NotNull Player, @Nullable Object> value);

    /**
     * Runs your code when a player clicks {@code [link action="name"]} or {@code [link action="name:anything"]}. The book stays open.
     *
     * @param name such as {@code myplugin_buy}: letters, numbers, "_", "-" and "."
     */
    void registerAction(@NotNull Plugin plugin, @NotNull String name, @NotNull ActionHandler handler);

    /** What to do when a button is clicked. argument: what follows the ":" ("" if nothing). */
    @FunctionalInterface
    interface ActionHandler {
        void run(@NotNull Player player, @NotNull String bookId, @NotNull String argument);
    }

    // ---------------------------------------------------------------- books of your plugin

    /**
     * Adds a book that is not in the "books" folder: a .bookui or .bb file. It is loaded with the others: if they were
     * already loaded, call {@link #reload()}. A book of the folder with the same id wins, so servers can change yours.
     * It goes away when your plugin is disabled.
     */
    void registerBook(@NotNull Plugin plugin, @NotNull String bookId, @NotNull Path file);

    /** Loads the books and the resource pack again, in the background. Ends on the server's thread: true if it went well. */
    @NotNull CompletableFuture<Boolean> reload();

    /** Internal. */
    final class Holder {
        private static volatile BookUIApi api;

        private Holder() {
        }

        /** Used by the plugin itself. */
        @org.jetbrains.annotations.ApiStatus.Internal
        public static void set(@Nullable BookUIApi value) {
            api = value;
        }
    }
}
