package dev.bookui.dialog;

import dev.bookui.BookBuilder;
import dev.bookui.BookComponents;
import dev.bookui.BookComponents.Sheet;
import dev.bookui.BookUIPlugin;
import dev.bookui.BookView;
import dev.bookui.Film;
import dev.bookui.Settings;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Shows an Adventure Book inside a 1.21.6+ Dialog as an open book with TWO pages.
 *
 * <ul>
 *   <li>Background: font bookui:dialog draws the theme's spread.png (300x200) from the first body line; each tile row
 *   is a provider with its own ascent.</li>
 *   <li>Dialog text is centred line by line, so every line is padded to exactly {@link #CONTENT_W} px.</li>
 *   <li>The plain_message widget draws a white outline when focused (after a click). The widget (content + 4 px
 *   padding) is kept INSIDE the opaque cover, and text is drawn after the outline, so the book hides it.</li>
 *   <li>Clicks keep working: CHANGE_PAGE becomes a callback (tab pages swap in place), and run_command / our callbacks
 *   are wrapped to remember which page slot they came from, so the result (tab book, settings, frames...) replaces
 *   that page instead of turning the page.</li>
 * </ul>
 */
public final class DialogBookView implements BookView, org.bukkit.event.Listener {

    /*
     * Geometry, 1x GUI px (see tools/GenerateAssets.java#Spread, 384x226). Two client rules drive it (seen in-game):
     *  - a line WRAPS as soon as its running width goes past the widget's text width (CONTENT_W), even if a later
     *    negative space would bring it back. Our text widths are estimates, so rows keep 20 px of SLACK below that
     *    limit; a wrapped row moves every row below it and makes the dialog taller.
     *  - each line is centred on its own: pen start = left + (CONTENT_W - lineWidth) / 2.
     * u = x inside the widget (u 0 = spread x 16). Widget (352 + 2*4 padding) = spread x 12..372: inside the opaque
     * cover, which is drawn after (over) the focus outline. Pages: Dialog edition, 128 px x 19 lines.
     * Lines: background (spread top 4 px above it = the widget's top edge: anything higher is clipped), 1 blank,
     * 19 text rows (y 22..), page numbers + arrows (y 193). Nothing after: the widget (and the white outline the client
     * draws around it once it has focus) is the book's own outline: the client clips outside it (measured in-game: it
     * ends ~226 px below the spread top with 23 lines), so the spread is that tall (226) and its edge rows are opaque.
     */
    private static final int CONTENT_W = 352, WIDGET_W = 360;
    private static final int ROW_W = 310;                    // text rows: pen at u = 21, running max 308
    private static final int[] TEXT_X = {0, 180};            // spread x 37 and 217 (centred on each paper)
    private static final int[] NUMBER_CENTER = {64, 244};    // centre of each 128 px column
    private static final int BG_W = 304, BG_X0 = -40;        // background row: pen at u = 24; spread x 0 at x = -40
    private static final int TILE_W = 96;                    // spread tile width (4 columns)
    private static final int BLANK_BEFORE = 1, BLANK_AFTER = 1;
    private static final int PAGE_LINES = BookComponents.DIALOG_PAGE_LINES;
    private static final Key FONT = Key.key("bookui", "dialog");
    private static final Key SPACE = Key.key("bookui", "space");
    private static final char TILE0 = '\uE300', ARROW_FWD = '\uE310', ARROW_BACK = '\uE311', PLAQUE = '\uE320';
    private static final int PLAQUE_W = 96, BUTTON_W = 100;   // button text area = width - 2*2 px
    private static final TextColor NUMBER = TextColor.color(0x8A7350);
    private static final ClickCallback.Options FOREVER =
            ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofDays(365)).build();

    private static final class State {
        BookBuilder.Pages book;                     // null: only the single page of slots[0]
        String id;                                  // the book it belongs to
        int base;                                   // index of the left page (even)
        final Sheet[] slots = new Sheet[2];         // a side replaced by a page of its own (show, toggles, frames)
        Integer lastSlot;                           // side of the last wrapped click: where the next single page goes
        Scene scene;                                // what is on screen now
        String[] sent;                              // and the pictures it was sent with
        int sentAt, turn;                           // tick of the last frame; ticks counted to slow down on a bad connection
        String search;                              // page on screen with a [search], and its side
        int searchSide;
        final String[] live = new String[2];        // text of the pages with placeholders, as they were drawn
        final List<List<String>> commands = List.of(new ArrayList<>(), new ArrayList<>());   // commands of the pages drawn for this player
    }

    /**
     * A spread, drawn once. Players looking at the same two pages share it, and with it every frame: it is made once per
     * tick however many of them there are.
     */
    private static final class Scene {
        final Film film;
        final Function<Component, Dialog> frame;    // the Dialog around the drawn body
        String[] still;                             // the frame made last, and what it shows
        Dialog dialog;
        int asked = -1;                             // tick being made on the other thread
        volatile Frame made;

        Scene(Film film, Function<Component, Dialog> frame) {
            this.film = film;
            this.frame = frame;
        }

        Frame make(int tick) {
            String[] texts = film.texts(tick);
            return new Frame(tick, texts, frame.apply(film.at(texts)));
        }
    }

    private record Frame(int tick, String[] texts, Dialog dialog) {
    }

    private org.bukkit.scheduler.BukkitTask animTask, liveTask;
    /** Frames are put together here, not on the server's thread. One thread: they are cheap and must keep their order. */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BookUI-animation");
        t.setDaemon(true);
        return t;
    });
    /** Scenes anybody can share (pages without variables), by book and left page. Only the ones used lately. */
    private final Map<SceneKey, Scene> scenes = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<SceneKey, Scene> e) {
            return size() > 48;
        }
    };

    private record SceneKey(BookBuilder.Pages book, int base, String language) {
    }

    private final BookUIPlugin plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<String, ClickEvent> callbacks = new HashMap<>();
    private final Map<String, DialogAction> actions = new HashMap<>();
    private final Map<Consumer<Player>, Integer> actionIds = new java.util.IdentityHashMap<>();
    private int[][] tiles = {{97, 97, 97, 97}, {97, 97, 97, 97}};
    private int advFwd = 6, advBack = 6, advPlaque = 97;
    private static final int ARROW_PAD = 4;   // clickable margin on each side of the small triangles

    public DialogBookView(BookUIPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /**
     * Another screen took over (a plugin opened an inventory): forget the Dialog, otherwise the animation would
     * re-show it on the next tick and steal the screen back.
     */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(org.bukkit.event.inventory.InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p) drop(p);
    }

    /** The death screen takes over too. */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        drop(e.getEntity());
    }

    /** The book is no longer on the player's screen. */
    private void drop(Player p) {
        State s = states.remove(p.getUniqueId());
        if (s != null) plugin.builder().closed(p, s.id);
    }

    // ------------------------------------------------------------------ metrics

    @Override
    public void reload(Path packZip) {
        if (packZip == null) return;
        try (ZipFile zip = new ZipFile(packZip.toFile())) {
            BufferedImage spread = read(zip, "assets/bookui/textures/gui/spread.png");
            if (spread == null) {
                plugin.getLogger().warning("[view] the pack has no bookui:gui/spread.png");
                return;
            }
            int cw = spread.getWidth() / 4, ch = spread.getHeight() / 2;
            int[][] t = new int[2][4];
            for (int r = 0; r < 2; r++)
                for (int c = 0; c < 4; c++) t[r][c] = advance(spread, c * cw, r * ch, cw, ch, 113f / ch);
            tiles = t;
            BufferedImage fwd = read(zip, "assets/bookui/textures/gui/arrow_right.png");
            BufferedImage back = read(zip, "assets/bookui/textures/gui/arrow_left.png");
            BufferedImage plaque = read(zip, "assets/bookui/textures/gui/plaque.png");
            if (fwd != null) advFwd = advance(fwd, 0, 0, fwd.getWidth(), fwd.getHeight(), 9f / fwd.getHeight());
            if (back != null) advBack = advance(back, 0, 0, back.getWidth(), back.getHeight(), 9f / back.getHeight());
            if (plaque != null) advPlaque = advance(plaque, 0, 0, plaque.getWidth(), plaque.getHeight(), 20f / plaque.getHeight());
        } catch (Exception e) {
            plugin.getLogger().warning("[view] the pack could not be measured: " + e);
        }
    }

    private static BufferedImage read(ZipFile zip, String path) throws java.io.IOException {
        ZipEntry e = zip.getEntry(path);
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            return ImageIO.read(in);
        }
    }

    /** Same rule as the client's bitmap provider: rightmost non-transparent column, scaled, +1. -1 = empty cell. */
    private static int advance(BufferedImage img, int x0, int y0, int w, int h, float scale) {
        for (int x = w - 1; x >= 0; x--)
            for (int y = 0; y < h; y++)
                if ((img.getRGB(x0 + x, y0 + y) >>> 24) != 0) return (int) (0.5f + (x + 1) * scale) + 1;
        return -1;
    }

    // ------------------------------------------------------------------ state

    @Override
    public void forget(Player player) {
        drop(player);
    }

    @Override
    public String reading(Player player) {
        State s = states.get(player.getUniqueId());
        return s == null ? null : s.id;
    }

    @Override
    public boolean showing(Player player, String bookId, int page) {
        State s = states.get(player.getUniqueId());
        return s != null && s.book != null && s.id.equals(bookId) && page >= 0 && (page & ~1) == s.base && s.slots[page & 1] == null;
    }

    @Override
    public void refresh(Player player) {
        State s = states.get(player.getUniqueId());
        if (s != null) render(player, s);
    }

    @Override
    public void close(Player player) {
        drop(player);
        player.closeDialog();
    }

    @Override
    public void closeAll() {
        for (UUID id : states.keySet()) {
            Player p = plugin.getServer().getPlayer(id);
            if (p == null) continue;
            p.closeDialog();
            if (plugin.isEnabled()) plugin.builder().closed(p, states.get(id).id);
        }
        states.clear();
        scenes.clear();
        if (liveTask != null) liveTask.cancel();          // the time between updates may have changed
        liveTask = null;
    }

    @Override
    public void dispose() {
        closeAll();
        worker.shutdown();
    }

    @Override
    public Stats stats() {
        long moving = states.values().stream().filter(s -> s.scene != null && s.scene.film.animated()).count(), made = framesMade.get();
        return new Stats(states.size(), moving, made == 0 ? 0 : frameNanos.get() / made / 1000);
    }

    /** Opens a book. A click inside the spread that opens the same book again only restores that side ("volver"). */
    @Override
    public void show(Player player, BookBuilder.Pages book, int page) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.lastSlot != null && s.book == book) {
            s.slots[s.lastSlot] = null;
            render(player, s);
            return;
        }
        s = new State();
        s.book = book;
        s.id = book.id();
        s.base = Math.max(0, Math.min(page, book.size() - 1)) & ~1;
        states.put(player.getUniqueId(), s);
        pageSound(player);
        render(player, s);
    }

    /** A single page: it replaces the side that was clicked. */
    @Override
    public void show(Player player, String bookId, Sheet page) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.lastSlot == null) {
            s = new State();
            s.id = bookId;
            s.slots[0] = page;
            states.put(player.getUniqueId(), s);
            pageSound(player);
        } else s.slots[s.lastSlot] = page;
        render(player, s);
    }

    /** The vanilla book's page-turn sound: arrows, links and shortcuts that change the spread. */
    private void pageSound(Player p) {
        Settings set = plugin.settings();
        if (!set.pageSound.isEmpty()) p.playSound(p.getLocation(), set.pageSound, org.bukkit.SoundCategory.PLAYERS, set.pageVolume, set.pagePitch);
    }

    private void turn(Player p, State s, int base) {
        if (s.book == null) return;
        int to = Math.max(0, Math.min(base, s.book.size() - 1)) & ~1;
        boolean moved = to != s.base;
        if (moved) pageSound(p);
        s.base = to;
        s.slots[0] = s.slots[1] = null;
        s.lastSlot = null;
        render(p, s);
        if (moved) plugin.builder().turned(p, s.id, to);
    }

    // ------------------------------------------------------------------ rendering

    /** Shows what the state says, now: a page was opened, turned or clicked. */
    private void render(Player player, State s) {
        s.search = null;                            // a spread drawn before (scenes) has none; compose finds it
        boolean shared = s.book != null && s.slots[0] == null && s.slots[1] == null;
        for (int side = 0; side < 2 && shared; side++) shared = !s.book.personal(s.base + side);
        s.scene = shared ? scenes.computeIfAbsent(new SceneKey(s.book, s.base, plugin.lang().of(player)), k -> compose(player, s)) : compose(player, s);
        int tick = BookComponents.glintFrame();
        String[] texts = s.scene.film.texts(tick);
        if (!Arrays.equals(texts, s.scene.still)) {
            s.scene.dialog = s.scene.frame.apply(s.scene.film.at(texts));
            s.scene.still = texts;
        }
        send(player, s, tick);
        if (s.scene.film.animated()) startAnimation();
        if (s.live[0] != null || s.live[1] != null) startLive();
    }

    private void send(Player player, State s, int tick) {
        s.sent = s.scene.still;
        s.sentAt = tick;
        framesSent++;
        player.showDialog(s.scene.dialog);
    }

    /** Draws the spread. */
    private Scene compose(Player player, State s) {
        int total = s.book == null ? 0 : s.book.size();
        Sheet[] sides = new Sheet[2];
        String[] numbers = new String[2];
        s.search = null;
        Map<String, Film.Reel> reels = new HashMap<>();
        for (int side = 0; side < 2; side++) {
            int idx = s.base + side;
            s.live[side] = null;
            if (s.slots[side] == null && idx >= total) continue;
            if (plugin.settings().pageNumbers && s.book != null) numbers[side] = String.valueOf(idx + 1);            // fixed: replacing a side never renumbers it
            String text = s.slots[side] == null && s.book.live(idx) ? s.book.text(player, idx) : null;
            s.live[side] = text;
            boolean mine = s.slots[side] != null || s.book.personal(idx);
            Sheet page = s.slots[side] != null ? s.slots[side] : s.book.sheet(player, idx, text);
            s.commands.get(side).clear();
            int at = side;
            sides[side] = new Sheet(page.lines().stream().map(l -> convertClicks(l, at, mine ? s.commands.get(at) : null)).toList(), page.widths(), page.reels(), page.search());
            if (page.search() != null && s.search == null) {
                s.search = page.search();
                s.searchSide = side;
            }
            reels.putAll(page.reels());
        }
        // with a text field on screen nothing moves: sending the dialog again would erase what is being typed
        if (!plugin.settings().animations || s.search != null) reels.clear();
        String lang = plugin.lang().of(player);

        List<Component> lines = new ArrayList<>();
        lines.add(background());
        for (int i = 0; i < BLANK_BEFORE; i++) lines.add(Component.empty());
        for (int i = 0; i < PAGE_LINES; i++) {
            lines.add(row(sides, i));
        }
        lines.add(navRow(numbers, s.base > 0, s.base + 2 < total, lang));
        for (int i = 0; i < BLANK_AFTER; i++) lines.add(Component.empty());

        Component body = Component.empty().color(NamedTextColor.BLACK).shadowColor(ShadowColor.none())
                .children(join(lines));

        // The Dialog footer cannot be removed (a dialog needs at least one button), so the button's label is a themed
        // plaque that covers the vanilla grey button (the label is drawn on top, clipped 2 px inside each side).
        ActionButton close = ActionButton.builder(plaqueLabel(plugin.lang().plain(lang, "book.close"))).width(BUTTON_W)
                .tooltip(plugin.lang().text(lang, "book.close-hover"))
                .action(action("close", (p, st) -> {
                    // a notice's button is also its exit action: Escape lands here too
                    drop(p);
                    p.closeDialog();
                })).build();
        List<DialogInput> inputs = List.of();
        DialogType type = DialogType.notice(close);
        if (s.search != null) {
            inputs = List.of(DialogInput.text("q", plugin.lang().text(lang, "book.search-label")).labelVisible(false)
                    .width(2 * BUTTON_W).maxLength(32).initial(plugin.builder().query(player, s.id, s.search)).build());
            ActionButton find = ActionButton.builder(plaqueLabel(plugin.lang().plain(lang, "book.search"))).width(BUTTON_W)
                    .tooltip(plugin.lang().text(lang, "book.search-hover"))
                    .action(actions.computeIfAbsent("search", k -> DialogAction.customClick((view, audience) -> {
                        String q = view.getText("q");
                        if (audience instanceof Player p) plugin.getServer().getScheduler().runTask(plugin, () -> {
                            State st = states.get(p.getUniqueId());
                            if (st == null || st.search == null) return;
                            st.lastSlot = st.searchSide;
                            plugin.builder().search(p, st.id, st.search, q);
                        });
                    }, FOREVER))).build();
            type = DialogType.confirmation(find, close);
        }
        List<DialogInput> fields = inputs;
        DialogType buttons = type;
        return new Scene(Film.of(body, reels), drawn -> {
            DialogBase base = DialogBase.builder(Component.empty())
                    .canCloseWithEscape(plugin.settings().closeWithEscape)
                    .pause(false)
                    .afterAction(DialogBase.DialogAfterAction.NONE)   // the server replaces or closes the dialog itself
                    .body(List.of(DialogBody.plainMessage(drawn, WIDGET_W)))
                    .inputs(fields)
                    .build();
            return Dialog.create(f -> f.empty().base(base).type(buttons));
        });
    }

    // ------------------------------------------------------------------ animation

    private final AtomicLong framesMade = new AtomicLong(), frameNanos = new AtomicLong();
    private long framesSent;

    /**
     * A dialog cannot animate by itself (font textures are static), so the server sends it again with the next pictures;
     * the client keeps the cursor where it is. It goes on for as long as the book is open, and only for the two pages on
     * screen. Every tick (20 fps, the most a server can do): what the other thread made since the last one is sent, and
     * the next frame is asked for. A tick in which no picture changes makes and sends nothing.
     */
    private void startAnimation() {
        if (animTask != null) return;
        animTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            int tick = BookComponents.glintFrame();
            Settings set = plugin.settings();
            boolean any = false;
            for (var it = states.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                Player p = plugin.getServer().getPlayer(e.getKey());
                State s = e.getValue();
                if (p == null) {
                    it.remove();
                    continue;
                }
                Scene c = s.scene;
                if (c == null || !c.film.animated()) continue;
                any = true;
                Frame f = c.made;
                if (f != null) {
                    c.made = null;
                    c.asked = -1;
                    if (Math.abs(tick - f.tick()) < 20) {            // not one left over from when somebody last looked
                        c.still = f.texts();
                        c.dialog = f.dialog();
                    }
                }
                // a slow connection gets fewer frames of the same animation, instead of a queue that grows
                int every = set.frameTicks * (!set.adaptToPing || p.getPing() < 250 ? 1 : p.getPing() < 500 ? 2 : 4);
                if (++s.turn % every == 0 && !Arrays.equals(c.still, s.sent)
                        && (c.film.moved(c.still, s.sent) || Math.abs(tick - s.sentAt) >= set.tooltipTicks)) send(p, s, tick);
                if (c.asked < 0) ask(c, tick + 1);
            }
            if (!any) {
                animTask.cancel();
                animTask = null;
            }
        }, 1L, 1L);
    }

    /** Pages with placeholders: from time to time they are asked for again, and the page is drawn if something changed. */
    private void startLive() {
        int every = plugin.settings().refreshTicks;
        if (liveTask != null || every <= 0) return;
        liveTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            boolean any = false;
            for (var e : List.copyOf(states.entrySet())) {
                State s = e.getValue();
                Player p = plugin.getServer().getPlayer(e.getKey());
                if (p == null || s.search != null || s.live[0] == null && s.live[1] == null) continue;
                any = true;
                for (int side = 0; side < 2; side++) {
                    if (s.live[side] == null || s.live[side].equals(s.book.text(p, s.base + side))) continue;
                    if (states.get(e.getKey()) == s) render(p, s);
                    break;
                }
            }
            if (!any) {
                liveTask.cancel();
                liveTask = null;
            }
        }, every, every);
    }

    private void ask(Scene c, int tick) {
        if (Arrays.equals(c.film.texts(tick), c.still)) return;
        c.asked = tick;
        worker.execute(() -> {
            long t = System.nanoTime();
            try {
                c.made = c.make(tick);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "[view] a frame was lost", e);
                c.made = new Frame(tick, c.still, c.dialog);
            }
            framesMade.incrementAndGet();
            frameNanos.addAndGet(System.nanoTime() - t);
        });
    }

    /** Line 0: the 4x2 tiles of spread.png, each at its exact x; the second row hangs down through its ascent. */
    private Component background() {
        List<Component> parts = new ArrayList<>();
        int x = 0;
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 4; c++) {
                int adv = tiles[r][c];
                if (adv < 0) continue;
                int target = BG_X0 + c * TILE_W;
                parts.add(space(target - x));
                parts.add(Component.text(String.valueOf((char) (TILE0 + r * 4 + c))).font(FONT).color(NamedTextColor.WHITE));
                x = target + adv;
            }
        }
        parts.add(space(BG_W - x));
        return Component.empty().children(parts);
    }

    /**
     * Bottom row, always at the same place: back arrow, left page number, right page number, forward arrow.
     * The arrows are small ink triangles (bookui:gui/arrow_*.png) on the page-number line, as tall as the digits;
     * a few px of clickable space on each side make them easy to hit.
     */
    private Component navRow(String[] texts, boolean prev, boolean next, String lang) {
        List<Component> parts = new ArrayList<>();
        int x = 0;
        if (prev) {
            parts.add(arrow(ARROW_BACK, cb("turn:-2", (p, s) -> turn(p, s, s.base - 2)), plugin.lang().text(lang, "book.previous")));
            x = advBack + 2 * ARROW_PAD;
        }
        for (int side = 0; side < 2; side++) {
            if (texts[side] == null) continue;
            int w = BookComponents.width(texts[side], false);
            int at = NUMBER_CENTER[side] - w / 2;
            parts.add(space(at - x));
            parts.add(Component.text(texts[side], NUMBER));
            x = at + w;
        }
        if (next) {
            int at = TEXT_X[1] + 128 - advFwd - 2 * ARROW_PAD;
            parts.add(space(at - x));
            parts.add(arrow(ARROW_FWD, cb("turn:+2", (p, s) -> turn(p, s, s.base + 2)), plugin.lang().text(lang, "book.next")));
            x = at + advFwd + 2 * ARROW_PAD;
        }
        parts.add(space(ROW_W - x));
        return Component.empty().children(parts);
    }

    /** Triangle glyph with ARROW_PAD px of clickable space on each side (the children inherit click and hover). */
    private Component arrow(char glyph, net.kyori.adventure.text.event.ClickEvent click, Component hover) {
        return Component.empty().clickEvent(click)
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(hover))
                .children(List.of(space(ARROW_PAD),
                        Component.text(String.valueOf(glyph)).font(FONT).color(NamedTextColor.WHITE),
                        space(ARROW_PAD)));
    }

    /** Plaque glyph exactly as wide as the button's text area, with the label centred on it. */
    private Component plaqueLabel(String txt) {
        int tw = BookComponents.width(txt, false);
        int off = (PLAQUE_W - tw) / 2;
        return Component.empty().children(List.of(
                Component.text(String.valueOf(PLAQUE)).font(FONT).color(NamedTextColor.WHITE),
                space(-advPlaque + off),
                Component.text(txt, TextColor.color(0xF6E7C1)),
                space(PLAQUE_W - off - tw)));
    }

    /** One text row: left page at spread x 37, right page at spread x 217, total ROW_W (under the wrap limit). */
    private Component row(Sheet[] sides, int line) {
        List<Component> parts = new ArrayList<>();
        int x = 0;
        for (int side = 0; side < 2; side++) {
            if (sides[side] == null || line >= sides[side].lines().size()) continue;
            parts.add(space(TEXT_X[side] - x));
            parts.add(sides[side].lines().get(line));
            x = TEXT_X[side] + sides[side].widths().get(line);
        }
        parts.add(space(ROW_W - x));
        return Component.empty().children(parts);
    }

    private static List<Component> join(List<Component> lines) {
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) out.add(Component.newline());
            out.add(lines.get(i));
        }
        return out;
    }

    // ------------------------------------------------------------------ clicks

    /**
     * Rewrites the clicks of one side of the spread:
     * CHANGE_PAGE -> callback that turns to the spread holding the target (tabs/toggles of the Dialog edition use
     * callbacks, so they never change page);
     * RUN_COMMAND and our own callbacks -> same action, but first remember the side it came from.
     * mine: the page was drawn for this player alone, so a command may have their data in it ("/pay Ann 250"). It is kept
     * here and the callback only says which one it is: a callback for each text would never stop piling up.
     */
    private Component convertClicks(Component c, int side, List<String> mine) {
        Component out = c;
        ClickEvent ev = c.clickEvent();
        if (ev != null) {
            ClickEvent repl = null;
            if (ev.action() == ClickEvent.Action.CHANGE_PAGE) {
                int target = (ev.payload() instanceof ClickEvent.Payload.Int i ? i.integer()
                        : Integer.parseInt(((ClickEvent.Payload.Text) ev.payload()).value())) - 1;
                repl = cb("goto:" + target, (p, s) -> turn(p, s, target));
            } else if (ev.action() == ClickEvent.Action.RUN_COMMAND) {
                String cmd = ((ClickEvent.Payload.Text) ev.payload()).value();
                if (mine != null) {
                    int n = mine.size();
                    mine.add(cmd);
                    repl = cb("mine:" + side + ":" + n, (p, s) -> {
                        s.lastSlot = side;
                        if (n >= s.commands.get(side).size()) return;
                        String now = s.commands.get(side).get(n);
                        p.performCommand(now.startsWith("/") ? now.substring(1) : now);
                    });
                } else repl = cb("cmd:" + side + ":" + cmd, (p, s) -> {
                    s.lastSlot = side;
                    p.performCommand(cmd.startsWith("/") ? cmd.substring(1) : cmd);
                });
            } else if (ev.action() == ClickEvent.Action.CUSTOM) {
                Consumer<Player> action = plugin.builder().callbackAction(ev);
                if (action != null) {
                    repl = cb("cb:" + side + ":" + actionIds.computeIfAbsent(action, a -> actionIds.size()), (p, s) -> {
                        s.lastSlot = side;
                        action.accept(p);
                    });
                }
            }
            if (repl != null) out = out.clickEvent(repl);
        }
        if (!c.children().isEmpty()) {
            List<Component> kids = new ArrayList<>(c.children().size());
            for (Component k : c.children()) kids.add(convertClicks(k, side, mine));
            out = out.children(kids);
        }
        return out;
    }

    /** Cached per id: every callback is registered server-side, never create them per render. */
    private ClickEvent cb(String id, BiConsumer<Player, State> run) {
        return callbacks.computeIfAbsent(id, k -> ClickEvent.callback(audience -> {
            if (audience instanceof Player p) plugin.getServer().getScheduler().runTask(plugin, () -> {
                State s = states.get(p.getUniqueId());
                if (s != null) run.accept(p, s);
            });
        }, FOREVER));
    }

    private DialogAction action(String id, BiConsumer<Player, State> run) {
        return actions.computeIfAbsent(id, k -> DialogAction.customClick((view, audience) -> {
            if (audience instanceof Player p) plugin.getServer().getScheduler().runTask(plugin, () -> {
                State s = states.get(p.getUniqueId());
                if (s != null || id.equals("close")) run.accept(p, s);
            });
        }, FOREVER));
    }

    private static Component space(int px) {
        if (px == 0) return Component.empty();
        return Component.text(BookComponents.spaceText(px)).font(SPACE).decoration(TextDecoration.BOLD, false);
    }
}
