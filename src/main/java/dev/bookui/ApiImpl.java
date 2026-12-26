package dev.bookui;

import dev.bookui.api.BookInfo;
import dev.bookui.api.BookUIApi;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

final class ApiImpl implements BookUIApi {
    private final BookUIPlugin plugin;

    private ApiImpl(BookUIPlugin plugin) {
        this.plugin = plugin;
    }

    /** On Folia the calls come from many threads: each one waits for the others. */
    static BookUIApi of(BookUIPlugin plugin) {
        ApiImpl api = new ApiImpl(plugin);
        if (!Tasks.REGIONS) return api;
        return (BookUIApi) java.lang.reflect.Proxy.newProxyInstance(BookUIApi.class.getClassLoader(), new Class<?>[]{BookUIApi.class}, (proxy, method, args) -> {
            synchronized (plugin.tasks()) {
                try {
                    return method.invoke(api, args);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause();
                }
            }
        });
    }

    /** The books, or null while they load. */
    private BookBuilder loaded() {
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("BookUI's API must be used from the server's thread");
        return plugin.ready() ? plugin.builder() : null;
    }

    private static String id(String bookId) {
        return Objects.requireNonNull(bookId, "bookId").toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean isReady() {
        return plugin.ready();
    }

    @Override
    public Collection<BookInfo> books() {
        BookBuilder b = loaded();
        return b == null ? List.of() : b.bookIds().stream().map(b::info).toList();
    }

    @Override
    public Optional<BookInfo> book(String bookId) {
        BookBuilder b = loaded();
        return b == null || !b.has(id(bookId)) ? Optional.empty() : Optional.of(b.info(id(bookId)));
    }

    @Override
    public boolean open(Player player, String bookId, int page) {
        BookBuilder b = loaded();
        return b != null && b.has(id(bookId)) && b.open(player, id(bookId), page - 1);
    }

    @Override
    public boolean openPage(Player player, String bookId, String pageId) {
        BookBuilder b = loaded();
        return b != null && b.has(id(bookId)) && b.openPage(player, id(bookId), pageId);
    }

    @Override
    public void close(Player player) {
        BookBuilder b = loaded();
        if (b != null) b.close(player);
    }

    @Override
    public Optional<String> reading(Player player) {
        BookBuilder b = loaded();
        return b == null ? Optional.empty() : Optional.ofNullable(b.reading(player));
    }

    @Override
    public void refresh(Player player) {
        BookBuilder b = loaded();
        if (b != null) b.refresh(player);
    }

    @Override
    public Optional<ItemStack> item(String bookId, Player reader) {
        BookBuilder b = loaded();
        return b == null || !b.has(id(bookId)) ? Optional.empty() : Optional.of(b.item(id(bookId), reader));
    }

    @Override
    public boolean give(Player player, String bookId) {
        BookBuilder b = loaded();
        return b != null && b.has(id(bookId)) && b.give(player, id(bookId));
    }

    @Override
    public Optional<String> bookOf(ItemStack item) {
        return Optional.ofNullable(plugin.builder().bookOf(item));
    }

    @Override
    public boolean variable(Player player, String bookId, String name) {
        BookBuilder b = loaded();
        return b != null && b.has(id(bookId)) && b.vars(player, id(bookId)).getOrDefault(name, false);
    }

    @Override
    public void setVariable(Player player, String bookId, String name, boolean value) {
        BookBuilder b = loaded();
        if (b != null && b.has(id(bookId))) b.vars(player, id(bookId)).put(Objects.requireNonNull(name, "name"), value);
    }

    @Override
    public void registerPlaceholder(Plugin owner, String name, Function<Player, Object> value) {
        Objects.requireNonNull(value, "value");
        plugin.placeholders().register(Objects.requireNonNull(owner, "plugin"), name, p -> {
            Object v = value.apply(p);
            return v == null ? "" : v.toString();
        });
    }

    @Override
    public void registerAction(Plugin owner, String name, ActionHandler handler) {
        plugin.builder().registerAction(Objects.requireNonNull(owner, "plugin"), name, Objects.requireNonNull(handler, "handler"));
    }

    @Override
    public void registerBook(Plugin owner, String bookId, Path file) {
        plugin.builder().registerBook(Objects.requireNonNull(owner, "plugin"), id(bookId), Objects.requireNonNull(file, "file"));
    }

    @Override
    public CompletableFuture<Boolean> reload() {
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("BookUI's API must be used from the server's thread");
        CompletableFuture<Boolean> done = new CompletableFuture<>();
        plugin.reloadAll(done::complete);
        return done;
    }
}
