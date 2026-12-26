package dev.bookui;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

/**
 * Builds the book from plugins/BookUI/books/&lt;book&gt;.bb (BookUI BBCode, see {@link BookScript}) in two editions:
 * the written book (114 px x 14 lines) and the Dialog view (128 px x 19 lines). Opens books, runs the callbacks of
 * the pages (open, close, toggle:var, show:page and the ones of other plugins) and keeps the per-player variables in memory.
 */
public final class BookBuilder {

    /** Books shipped inside the jar, copied to plugins/BookUI/books on first start. */
    public static final String[] BUNDLED = {"server.bookui", "classes.bookui", "technomagic.bookui"};

    private final BookUIPlugin plugin;
    private final ImageGlyphManager glyphs;
    private final NamespacedKey bookKey, bookIdKey;
    /** Per-player variables ([var], [toggle var=x]). In memory only (no persistence, by design). */
    private final Map<UUID, Map<String, Map<String, Boolean>>> vars = new HashMap<>();

    /** One callback per action, created once: callbacks receive the clicking Audience, so they are not per-player. */
    private final Map<String, ClickEvent> callbacks = new HashMap<>();
    /** Reverse map, so the Dialog view can wrap a callback (to learn which page slot it was clicked from). */
    private final Map<ClickEvent, Consumer<Player>> callbackActions = new HashMap<>();
    /** /bookui view: what each player chose. Only with books.force-type: player. */
    private final Map<UUID, Settings.View> views = new HashMap<>();
    /** Page index each player left each book at (books.remember-page). */
    private final Map<UUID, Map<String, Integer>> left = new HashMap<>();

    private record Action(Plugin plugin, dev.bookui.api.BookUIApi.ActionHandler handler) {
    }

    private record Extra(Plugin plugin, Path file) {
    }

    /** What other plugins added through the API. */
    private final Map<String, Action> actions = new HashMap<>();
    /** What each player typed in the [search] of a page: player -> "book|page". Forgotten when they leave. */
    private final Map<UUID, Map<String, BookScript.Search>> searches = new HashMap<>();
    private final Map<String, Extra> extras = new java.util.concurrent.ConcurrentHashMap<>();
    private BookView dialogView;

    /** Every book in plugins/BookUI/books, by id (file name without extension). */
    private final Map<String, Loaded> books = new TreeMap<>();
    /** The book each player opened last: the clicks of its pages act on it. */
    private final Map<UUID, String> current = new HashMap<>();
    /** What was asked for when it was opened: books.by-world may have changed it for another book. */
    private final Map<UUID, String> asked = new HashMap<>();
    private String defaultBook = "";
    private List<String> warnings = List.of();
    private PackBuilder usage = new PackBuilder();

    private static final class Loaded {
        final String id;
        final BookScript script;
        final BookPackage pkg;
        Edition book, dialog;
        Pages pages;

        Loaded(String id, String file, BookPackage pkg, boolean placeholders) {
            this.id = id;
            this.pkg = pkg;
            script = BookScript.parse(pkg.text(), file);
            script.id = id;
            script.pictures = pkg.images();
            script.placeholders = placeholders;
        }
    }

    /** One edition of the book: its pages and what each one needs at display time. */
    private record Edition(boolean dialog, List<BookScript.PageDef> defs, Map<String, Integer> numbers, Book book,
                           List<BookComponents.Sheet> sheets, boolean[] dynamic) {
    }

    /** The Dialog edition of a loaded book, as the Dialog view reads it. Main thread. */
    public final class Pages {
        private final Loaded b;

        private Pages(Loaded b) {
            this.b = b;
        }

        public int size() {
            return b.dialog.defs().size();
        }

        /** True when the page depends on the player's variables or data, so its drawing cannot be shared. */
        public boolean personal(int idx) {
            return idx < size() && b.dialog.dynamic()[idx];
        }

        public String id() {
            return b.id;
        }

        /** True when the page has %placeholders%: what it says can change while it is open. */
        public boolean live(int idx) {
            return idx < size() && b.script.live(b.dialog.defs().get(idx));
        }

        /** The text of a page for this player, placeholders already replaced. */
        public String text(Player player, int idx) {
            return plugin.placeholders().fill(player, b.dialog.defs().get(idx).body());
        }

        /** text: what {@link #text} gave, or null for a page without placeholders. */
        public BookComponents.Sheet sheet(Player player, int idx, String text) {
            if (!personal(idx)) return b.dialog.sheets().get(idx);
            BookScript.PageDef def = b.dialog.defs().get(idx);
            return draw(player, b, b.dialog, text == null ? def : def.with(text), idx + 1).sheet();
        }
    }

    public BookBuilder(BookUIPlugin plugin, ImageGlyphManager glyphs) {
        this.plugin = plugin;
        this.glyphs = glyphs;
        this.bookKey = new NamespacedKey(plugin, "book");
        this.bookIdKey = new NamespacedKey(plugin, "book_id");
    }

    // ------------------------------------------------------------------ loading

    public Path booksDir() {
        return plugin.getDataFolder().toPath().resolve("books");
    }

    /**
     * Reads every book of the folder: .bookui (exported by the editor; .booklab in older ones) and .bb (plain text). The folder is created with
     * the bundled book the first time; delete that file and it is gone, from the resource pack too.
     */
    public void load() {
        Settings settings = plugin.settings();
        books.clear();
        Path dir = booksDir();
        List<Path> files = new ArrayList<>();
        try {
            if (!Files.isDirectory(dir)) {
                Files.createDirectories(dir);
                for (String b : BUNDLED) {
                    try (InputStream in = BookBuilder.class.getResourceAsStream("/books/" + b)) {
                        if (in != null) Files.copy(in, dir.resolve(b));
                    }
                }
            }
            try (var list = Files.list(dir)) {
                list.filter(Files::isRegularFile).sorted().forEach(files::add);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("[books] the books folder could not be read: " + e);
        }
        for (String ext : new String[]{".bookui", ".booklab", ".bb"}) for (Path f : files) {
            String name = f.getFileName().toString();
            if (!name.toLowerCase(Locale.ROOT).endsWith(ext)) continue;
            String id = DynamicAssets.fileName(name.substring(0, name.length() - ext.length()));
            if (settings.disabledBooks.contains(id)) continue;
            if (books.containsKey(id)) {
                plugin.getLogger().warning("[books] " + name + " is not loaded: there is already a book '" + id + "' ("
                        + books.get(id).script.fileName + ")");
                continue;
            }
            read(id, f, ext.equals(".bb"));
        }
        extras.forEach((id, x) -> {
            if (!settings.disabledBooks.contains(id) && !books.containsKey(id)) read(id, x.file(), x.file().toString().toLowerCase(Locale.ROOT).endsWith(".bb"));
        });
        if (books.isEmpty()) {
            plugin.getLogger().warning("[books] there are no books in " + dir + ": using the one of the plugin");
            books.put("server", new Loaded("server", BUNDLED[0], bundled(), settings.placeholders));
        }
        String wanted = DynamicAssets.fileName(settings.defaultBook);
        defaultBook = books.containsKey(wanted) ? wanted : books.keySet().iterator().next();
        if (!defaultBook.equals(wanted)) plugin.getLogger().warning("[config] books.default: there is no book '" + settings.defaultBook + "'. Using '" + defaultBook + "'");
        settings.byWorld.forEach((id, worlds) -> {
            if (!books.containsKey(id)) plugin.getLogger().warning("[config] books.by-world: there is no book '" + id + "'");
            worlds.forEach((world, to) -> {
                if (!books.containsKey(to)) plugin.getLogger().warning("[config] books.by-world." + id + "." + world + ": there is no book '" + to + "'. '" + id + "' opens instead");
            });
        });
        for (String id : settings.booksWithPermission()) {
            if (!id.equals("*") && !books.containsKey(id)) plugin.getLogger().warning("[config] books.permissions: there is no book '" + id + "'");
        }
    }

    private void read(String id, Path f, boolean plain) {
        try {
            books.put(id, new Loaded(id, f.getFileName().toString(), plain ? BookPackage.plain(Files.readString(f, StandardCharsets.UTF_8)) : BookPackage.read(f),
                    plugin.settings().placeholders));
        } catch (IOException e) {
            plugin.getLogger().warning("[books] " + f.getFileName() + " could not be read: " + e.getMessage());
        }
    }

    /** Plain .bb books name game textures but do not bring them. */
    public boolean needsGameFiles() {
        return books.values().stream().anyMatch(b -> b.pkg.game().isEmpty());
    }

    private static BookPackage bundled() {
        try (InputStream in = BookBuilder.class.getResourceAsStream("/books/" + BUNDLED[0])) {
            if (in == null) return BookPackage.plain("");
            Path tmp = Files.createTempFile("bookui", ".bookui");
            try {
                Files.copy(in, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return BookPackage.read(tmp);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            return BookPackage.plain("");
        }
    }

    /** Draws every loaded book (after {@link #load} and once the textures are open) and notes what each page uses. */
    public void rebuild() {
        List<String> all = new ArrayList<>();
        usage = new PackBuilder();
        books.values().forEach(b -> DynamicAssets.bundle(b.pkg.textures()));
        for (Loaded b : books.values()) {
            List<String> own = new ArrayList<>(b.script.errors);
            BookComponents bc = new BookComponents(glyphs), dbc = BookComponents.dialogEdition(glyphs);
            b.book = edition(b, bc, false);
            b.dialog = edition(b, dbc, true);
            b.pages = new Pages(b);
            bc.warnings().forEach(own::add);
            dbc.warnings().forEach(w -> own.add("[dialog] " + w));
            plugin.getLogger().info("[books] " + b.script.fileName + ": " + b.dialog.defs().size() + " pages"
                    + (own.isEmpty() ? "" : ", " + own.size() + " warnings"));
            own.forEach(w -> all.add(b.id + ": " + w));
            usage.supports(b.pkg.resourceFormat());
            b.script.everyPage(new BookComponents(glyphs), usage::use);
            b.script.everyPage(BookComponents.dialogEdition(glyphs), usage::use);
            if (b.script.pages.stream().anyMatch(b.script::live)) usage.useWhole("big");      // a title may have any letter
            if (b.pkg.text().contains("allay_wings")) usage.useAtlasSprite();
        }
        warnings = List.copyOf(all);
        warnings.forEach(w -> plugin.getLogger().warning("[books] " + w));
    }

    /** What the loaded books draw: the resource pack is built from it. */
    public PackBuilder usage() {
        return usage;
    }

    private BookScript.Actions actions(String id) {
        return (spec, pageId) -> callback(id + "|" + (spec.startsWith("toggle:") ? spec + "@" + pageId : spec), p -> {
            current.put(p.getUniqueId(), id);
            run(p, spec, pageId);
        });
    }

    private Edition edition(Loaded b, BookComponents bc, boolean dialog) {
        BookScript script = b.script;
        List<BookScript.PageDef> defs = script.edition(dialog);
        Map<String, Integer> numbers = script.numbers(dialog);
        List<Component> pages = new ArrayList<>();
        List<BookComponents.Sheet> sheets = new ArrayList<>();
        boolean[] dynamic = new boolean[defs.size()];
        for (int i = 0; i < defs.size(); i++) {
            BookScript.Ctx ctx = new BookScript.Ctx(bc, script.vars, 0, actions(b.id), numbers);
            BookComponents.Page page = script.render(script.sample(defs.get(i), "100"), ctx, i + 1);
            pages.add(page.build());
            if (dialog) sheets.add(page.sheet());
            dynamic[i] = BookScript.usesVars(defs.get(i)) || script.live(defs.get(i));
        }
        Book book = Book.book(Component.text(script.title), Component.text(script.author), pages);
        return new Edition(dialog, defs, numbers, book, sheets, dynamic);
    }

    public List<String> warnings() {
        return warnings;
    }

    public int pageCount() {
        return books.values().stream().mapToInt(b -> b.book == null ? 0 : b.book.defs().size()).sum();
    }

    /** Ids of the loaded books. */
    public Collection<String> bookIds() {
        return Collections.unmodifiableSet(books.keySet());
    }

    public String title(String id) {
        return books.get(id).script.title;
    }

    public boolean has(String id) {
        return books.containsKey(id);
    }

    public String defaultBook() {
        return defaultBook;
    }

    dev.bookui.api.BookInfo info(String id) {
        Loaded b = books.get(id);
        return new dev.bookui.api.BookInfo(id, b.script.title, b.script.author, b.book.defs().size(), b.dialog.defs().size());
    }

    /** Pages with a name of their own, hidden ones too. */
    public List<String> pageNames(String id) {
        return books.get(id).script.pages.stream().map(BookScript.PageDef::id).filter(x -> !x.startsWith("#")).distinct().toList();
    }

    public boolean hasPage(Player player, String id, String page) {
        boolean dialog = inDialog(player);
        return books.get(route(player, id)).script.page(page, dialog) != null || books.get(id).script.page(page, dialog) != null;
    }

    private Loaded of(Player player) {
        Loaded b = books.get(current.getOrDefault(player.getUniqueId(), defaultBook));
        return b != null ? b : books.get(defaultBook);
    }

    // ------------------------------------------------------------------ who may read

    public boolean canRead(org.bukkit.command.CommandSender who, String id) {
        String node = plugin.settings().permission(who instanceof Player p ? route(p, id) : id);
        return node == null || who.hasPermission("bookui.book.*") || who.hasPermission(node);
    }

    /** The book that opens when this player asks for id: another one in the worlds of books.by-world. */
    private String route(Player player, String id) {
        String to = plugin.settings().inWorld(id, player.getWorld().getName());
        return books.containsKey(to) ? to : id;
    }

    /** The player is in another world: a book that is a different one there is closed. */
    public void changedWorld(Player player) {
        String open = reading(player), id = asked.get(player.getUniqueId());
        if (open != null && id != null && books.containsKey(id) && !route(player, id).equals(open)) close(player);
    }

    /** Permission of the book and world, when the player opens it by themselves. Says why not. */
    public boolean allowed(Player player, String id) {
        if (plugin.settings().disabledWorlds.contains(player.getWorld().getName().toLowerCase(Locale.ROOT)) && !player.hasPermission("bookui.bypass.worlds")) {
            plugin.lang().send(player, "error.world");
            return false;
        }
        if (canRead(player, id)) return true;
        plugin.lang().send(player, "error.book-locked");
        return false;
    }

    // ------------------------------------------------------------------ item

    /** Real WRITTEN_BOOK item (BookMeta), marked with the id of its book. reader: whose data its text has, or null. */
    public ItemStack item(String id, Player reader) {
        Loaded b = books.get(id);
        Settings set = plugin.settings();
        ItemStack stack = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) stack.getItemMeta();
        Book text = reader == null ? b.book.book() : written(reader, b);
        // the title of an item is at most 32 letters; the whole one is its name
        String title = b.script.title;
        if (title.length() > 32) meta.displayName(Component.text(title).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.title(Component.text(title.length() > 32 ? title.substring(0, 32) : title));
        meta.author(Component.text(b.script.author));
        meta.addPages(text.pages().toArray(Component[]::new));
        if (!set.itemLore.isEmpty()) meta.lore(set.itemLore.stream().map(l -> net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(l)
                .decorationIfAbsent(net.kyori.adventure.text.format.TextDecoration.ITALIC, net.kyori.adventure.text.format.TextDecoration.State.FALSE)).toList());
        if (!set.itemGlow) meta.setEnchantmentGlintOverride(false);
        meta.getPersistentDataContainer().set(bookKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(bookIdKey, PersistentDataType.STRING, b.id);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Id of the book an item is, or null. */
    public String bookOf(ItemStack it) {
        return it == null || it.getType() != Material.WRITTEN_BOOK || !it.hasItemMeta() ? null
                : it.getItemMeta().getPersistentDataContainer().get(bookIdKey, PersistentDataType.STRING);
    }

    /** False when it does not fit in the inventory. */
    public boolean give(Player player, String id) {
        if (plugin.settings().replaceOldCopies) {
            ItemStack[] all = player.getInventory().getContents();
            for (int i = 0; i < all.length; i++) if (id.equals(bookOf(all[i]))) player.getInventory().setItem(i, null);
        }
        return player.getInventory().addItem(item(id, player)).isEmpty();
    }

    // ------------------------------------------------------------------ opening

    /**
     * Opens a book the way the player reads them: the one of their world, if it has its own.
     *
     * @param page index of the page (0 = the first), or -1: where a book normally opens
     */
    public boolean open(Player player, String id, int page) {
        String to = route(player, id);
        Loaded b = books.get(to);
        if (!to.equals(id) && page >= (inDialog(player) ? b.dialog : b.book).defs().size()) page = 0;
        return open(player, id, to, page);
    }

    private boolean open(Player player, String wanted, String id, int page) {
        Loaded b = books.get(id);
        if (page < 0) page = plugin.settings().rememberPage ? left.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(id, 0) : 0;
        var event = new dev.bookui.api.BookOpenEvent(player, id, page + 1);
        if (!event.callEvent()) return false;
        current.put(player.getUniqueId(), id);
        asked.put(player.getUniqueId(), wanted);
        if (inDialog(player)) {
            dialogView.show(player, b.pages, event.getPage() - 1);
        } else player.openBook(written(player, b));
        return true;
    }

    /** Opens a page by its name; a hidden one, on its own. */
    public boolean openPage(Player player, String wanted, String page) {
        String id = route(player, wanted);
        Loaded b = books.get(id);
        boolean dialog = inDialog(player);
        BookScript.PageDef def = b.script.page(page, dialog);
        // the book of this world lacks a page that the usual one has: its first page
        if (def == null) return !id.equals(wanted) && books.get(wanted).script.page(page, dialog) != null && open(player, wanted, id, 0);
        int idx = (dialog ? b.dialog : b.book).defs().indexOf(def);
        if (idx >= 0 && dialog) return open(player, wanted, id, idx);
        if (!new dev.bookui.api.BookOpenEvent(player, id, idx + 1).callEvent()) return false;
        current.put(player.getUniqueId(), id);
        asked.put(player.getUniqueId(), wanted);
        if (dialog) dialogView.forget(player);
        return showPage(player, page);
    }

    public void close(Player player) {
        if (dialogView != null && dialogView.reading(player) != null) dialogView.close(player);
        else player.closeInventory();
    }

    public String reading(Player player) {
        return dialogView == null ? null : dialogView.reading(player);
    }

    public void refresh(Player player) {
        if (dialogView != null) dialogView.refresh(player);
    }

    /** The Dialog view tells: the player turned to another spread / closed the book. */
    public void turned(Player player, String id, int page) {
        if (plugin.settings().rememberPage) left.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).put(id, page);
        new dev.bookui.api.BookPageEvent(player, id, page + 1).callEvent();
    }

    public void closed(Player player, String id) {
        new dev.bookui.api.BookCloseEvent(player, id).callEvent();
    }

    /** The normal book. Pages with the player's own data are drawn now, the rest are already made. */
    private Book written(Player player, Loaded b) {
        Edition ed = b.book;
        boolean any = false;
        for (boolean d : ed.dynamic()) any |= d;
        if (!any) return ed.book();
        List<Component> pages = new ArrayList<>(ed.book().pages());
        for (int i = 0; i < pages.size(); i++) if (ed.dynamic()[i]) pages.set(i, draw(player, b, ed, filled(player, b, ed.defs().get(i)), i + 1).build());
        return Book.book(ed.book().title(), ed.book().author(), pages);
    }

    private BookScript.PageDef filled(Player player, Loaded b, BookScript.PageDef def) {
        return b.script.live(def) ? def.with(plugin.placeholders().fill(player, def.body())) : def;
    }

    /** The double page exists on this server and the player's game has it (1.21.6, protocol 771). */
    public boolean canDialog(Player player) {
        return dialogView != null && (player.getProtocolVersion() < 0 || player.getProtocolVersion() >= 771);
    }

    private boolean inDialog(Player player) {
        boolean book = switch (plugin.settings().forceType) {
            case AUTO -> false;
            case BOOK -> true;
            case PLAYER -> views.get(player.getUniqueId()) == Settings.View.BOOK;
        };
        return !book && canDialog(player);
    }

    public void prefer(Player player, Settings.View view) {
        if (view == Settings.View.AUTO) views.remove(player.getUniqueId());
        else views.put(player.getUniqueId(), view);
    }

    public void setDialogView(BookView view) {
        this.dialogView = view;
    }

    public BookView.Stats dialogStats() {
        return dialogView == null ? null : dialogView.stats();
    }

    /** A player left: only their switches stay, until the server stops. */
    public void forget(Player player) {
        UUID id = player.getUniqueId();
        views.remove(id);
        searches.remove(id);
        left.remove(id);
        current.remove(id);
        asked.remove(id);
        if (dialogView != null) dialogView.forget(player);
    }

    /**
     * One page on its own, drawn for this player: [link show=id]. In the Dialog it takes the side that was clicked; in the
     * written book it is a new one-page book.
     */
    private boolean showPage(Player player, String id) {
        boolean dialog = inDialog(player);
        Loaded b = of(player);
        BookScript.PageDef def = b.script.page(id, dialog);
        if (def == null) return false;
        Edition ed = dialog ? b.dialog : b.book;
        BookComponents.Page page = draw(player, b, ed, filled(player, b, def), ed.defs().indexOf(def) + 1);
        if (dialog) dialogView.show(player, b.id, page.sheet());
        else player.openBook(Book.book(Component.text(b.script.title), Component.text(b.script.author), List.of(page.build())));
        return true;
    }

    private BookComponents.Page draw(Player player, Loaded b, Edition ed, BookScript.PageDef def, int number) {
        BookComponents bc = ed.dialog() ? BookComponents.dialogEdition(glyphs) : new BookComponents(glyphs);
        BookScript.Ctx ctx = new BookScript.Ctx(bc, vars(player, b.id), 0, actions(b.id), ed.numbers());
        ctx.search = searches.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(b.id + "|" + def.id(), BookScript.Search.EMPTY);
        return b.script.render(def, ctx, number);
    }

    // ------------------------------------------------------------------ actions

    void registerAction(Plugin owner, String name, dev.bookui.api.BookUIApi.ActionHandler handler) {
        if (!name.matches("[A-Za-z0-9_.-]+") || Set.of("open", "close", "toggle", "show", "search").contains(name))
            throw new IllegalArgumentException("not a valid action name: " + name);
        actions.put(name, new Action(owner, handler));
    }

    void registerBook(Plugin owner, String id, Path file) {
        if (!id.equals(DynamicAssets.fileName(id))) throw new IllegalArgumentException("not a valid book id: " + id);
        extras.put(id, new Extra(owner, file));
    }

    /** Another plugin was disabled: what it had added goes away. */
    void unregister(Plugin owner) {
        actions.values().removeIf(a -> a.plugin().equals(owner));
        extras.values().removeIf(x -> x.plugin().equals(owner));
    }

    private void run(Player p, String spec, String pageId) {
        int colon = spec.indexOf(':');
        String name = colon < 0 ? spec : spec.substring(0, colon), arg = colon < 0 ? "" : spec.substring(colon + 1);
        Loaded b = of(p);
        switch (name) {
            case "open" -> open(p, b.id, 0);
            case "close" -> close(p);
            case "toggle" -> {
                Map<String, Boolean> v = vars(p, b.id);
                v.put(arg, !v.getOrDefault(arg, false));
                redraw(p, b, pageId);
            }
            case "search" -> {
                BookScript.Search s = search(p, b.id, pageId);
                try {
                    s = arg.startsWith("to:") ? new BookScript.Search(s.query(), Math.max(0, Integer.parseInt(arg.substring(3)))) : BookScript.Search.EMPTY;
                } catch (NumberFormatException e) {
                    return;
                }
                searches.get(p.getUniqueId()).put(b.id + "|" + pageId, s);
                redraw(p, b, pageId);
            }
            case "show" -> {
                if (!showPage(p, arg)) plugin.lang().send(p, "error.no-page", "page", arg);
            }
            default -> {
                Action a = actions.get(name);
                if (a == null) {
                    p.sendActionBar(plugin.lang().text(p, "error.unknown-action", "action", spec));
                    return;
                }
                try {
                    a.handler().run(p, b.id, arg);
                } catch (RuntimeException e) {
                    a.plugin().getLogger().log(java.util.logging.Level.SEVERE, "The book action '" + name + "' failed", e);
                }
            }
        }
    }

    /** Something the page depends on changed: it is drawn again where it is. */
    private void redraw(Player p, Loaded b, String pageId) {
        if (inDialog(p) && dialogView.showing(p, b.id, b.dialog.numbers().getOrDefault(pageId, 0) - 1)) dialogView.refresh(p);
        else showPage(p, pageId);
    }

    private BookScript.Search search(Player p, String id, String pageId) {
        return searches.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).computeIfAbsent(id + "|" + pageId, k -> BookScript.Search.EMPTY);
    }

    /** What the player typed in the [search] of that page. */
    public String query(Player p, String id, String pageId) {
        return search(p, id, pageId).query();
    }

    /** The player looks for something in the [search] of a page. */
    public void search(Player p, String id, String pageId, String query) {
        Loaded b = books.get(id);
        if (b == null) return;
        search(p, id, pageId);
        searches.get(p.getUniqueId()).put(id + "|" + pageId, new BookScript.Search(query == null ? "" : query.strip(), 0));
        redraw(p, b, pageId);
    }

    Map<String, Boolean> vars(Player player, String id) {
        return vars.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).computeIfAbsent(id, k -> new HashMap<>(books.get(id).script.vars));
    }

    /**
     * Adventure click callback. Paper 1.21.6+ sends it as a "custom" click (no command, no confirmation screen);
     * older Paper uses a "/paper callback <uuid>" command. Callbacks live in server memory only: after a restart,
     * books that were already handed out point to callbacks that no longer exist.
     */
    private ClickEvent callback(String id, Consumer<Player> action) {
        return callbacks.computeIfAbsent(id, k -> {
            ClickEvent ev = ClickEvent.callback(audience -> {
                if (audience instanceof Player p) plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (plugin.ready()) action.accept(p);
                });
            }, ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofDays(365)).build());
            callbackActions.put(ev, action);
            return ev;
        });
    }

    /** The action behind one of our callbacks (null for anything else). Runs on the main thread. */
    public Consumer<Player> callbackAction(ClickEvent ev) {
        return callbackActions.get(ev);
    }

}
