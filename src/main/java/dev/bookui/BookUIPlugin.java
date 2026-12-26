package dev.bookui;

import dev.bookui.api.BookUIApi;
import dev.bookui.api.BooksLoadedEvent;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Interactive books: loads them, builds their resource pack and opens them. */
public final class BookUIPlugin extends JavaPlugin implements Listener {

    /** Not a command for people: clicks come back through it on Spigot before 1.21.6. */
    public static final String CLICK = "click";

    private final Tasks tasks = new Tasks(this);
    private Platform platform;
    private volatile Settings settings;
    private volatile Lang lang;
    private Placeholders placeholders;
    private ResourcePackManager packs;
    private ImageGlyphManager glyphs;
    private BookBuilder builder;
    private Updater updater;
    /** Reading books, drawing them and packing their pictures takes seconds: never on the server's thread. */
    private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BookUI-loader");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    /** False while the books are being loaded: nobody may read them. */
    private volatile boolean ready, loading;
    private boolean started;

    @Override
    public void onEnable() {
        try {
            platform = Platform.of(this);
        } catch (ReflectiveOperationException | LinkageError e) {
            getLogger().log(java.util.logging.Level.SEVERE, "this server is not supported", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        BookComponents.sprites = platform.sprites();
        String error = readSettings();
        if (error != null) {
            settings = Settings.defaults(jar("config.yml"), getLogger());
            lang = readLang();
        }
        placeholders = new Placeholders(getLogger(), platform);
        packs = new ResourcePackManager(this);
        glyphs = new ImageGlyphManager(getLogger());
        builder = new BookBuilder(this, glyphs);
        builder.setDialogView(loadDialogView());
        PluginCommand cmd = getCommand("bookui");
        if (cmd != null) {
            BookCommand command = new BookCommand(this);
            cmd.setExecutor(command);
            cmd.setTabCompleter(command);
        }
        getServer().getPluginManager().registerEvents(packs, this);
        getServer().getPluginManager().registerEvents(this, this);
        BookUIApi api = ApiImpl.of(this);
        BookUIApi.Holder.set(api);
        getServer().getServicesManager().register(BookUIApi.class, api, this, org.bukkit.plugin.ServicePriority.Normal);
        // once every plugin is enabled, so the books and placeholders they add are already there
        tasks.main(() -> {
            if (!loading && !ready) load(ok -> {
            });
        });
        loadingSoon = true;
        updater = new Updater(this, getFile().getName());
        updater.start();
        if (Tasks.REGIONS) watchWorlds();
    }

    private boolean loadingSoon;

    /** Reads config.yml and lang/. Null when it went well; otherwise what is wrong, and nothing changes. */
    private String readSettings() {
        try {
            settings = Settings.load(getDataFolder().toPath().resolve("config.yml"), jar("config.yml"), getLogger());
            lang = readLang();
            return null;
        } catch (Settings.Broken e) {
            getLogger().severe("[config] config.yml has a mistake and was not read" + (settings == null ? " (default settings in use)" : "") + ": " + e.getMessage());
            return e.getMessage();
        }
    }

    private Lang readLang() {
        return new Lang(platform, getDataFolder().toPath().resolve("lang"), settings.language, this::jar, getLogger());
    }

    /** A text file of the jar, or null. */
    private String jar(String name) {
        try (InputStream in = getResource(name)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    public Tasks tasks() {
        return tasks;
    }

    public Platform platform() {
        return platform;
    }

    public Settings settings() {
        return settings;
    }

    public Lang lang() {
        return lang;
    }

    public Placeholders placeholders() {
        return placeholders;
    }

    /** Only with debug: true in config.yml. */
    public void debug(String text) {
        if (settings.debug) getLogger().info(text);
    }

    // ------------------------------------------------------------------ players

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        tasks.locked(() -> builder.forget(e.getPlayer()));
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        if (ready) builder.changedWorld(e.getPlayer());
    }

    /** Folia says nothing when a player changes world. */
    private void watchWorlds() {
        java.util.Map<java.util.UUID, String> worlds = new java.util.HashMap<>();
        tasks.every(() -> {
            worlds.keySet().removeIf(id -> getServer().getPlayer(id) == null);
            for (Player p : getServer().getOnlinePlayers()) {
                String now = p.getWorld().getName(), before = worlds.put(p.getUniqueId(), now);
                if (before != null && !before.equals(now)) tasks.with(p, () -> {
                    if (ready) builder.changedWorld(p);
                });
            }
        }, 20, 20);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        tasks.locked(() -> joined(e));
    }

    private void joined(PlayerJoinEvent e) {
        if (!e.getPlayer().hasPlayedBefore()) newcomers.add(e.getPlayer().getUniqueId());
        welcome();
        updater.greet(e.getPlayer());
    }

    /** Players who joined for the first time and have not got their books yet (the books may still be loading). */
    private final java.util.Set<java.util.UUID> newcomers = new java.util.HashSet<>();

    private void welcome() {
        if (!ready) return;
        for (java.util.UUID id : newcomers) {
            Player p = getServer().getPlayer(id);
            if (p != null) tasks.with(p, () -> {
                for (String b : settings.firstJoinBooks) {
                    if (builder.has(b)) builder.give(p, b);
                    else getLogger().warning("[config] item.give-on-first-join: there is no book '" + b + "'");
                }
            });
        }
        newcomers.clear();
    }

    /** A right click on a book item opens the book of today, not the copy of its text that the item has. */
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        tasks.locked(() -> used(e));
    }

    private void used(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getItem() == null) return;
        if (!settings.itemOpensView || !ready || e.useItemInHand() == org.bukkit.event.Event.Result.DENY && e.getAction() == Action.RIGHT_CLICK_BLOCK) return;
        // a chest, a door or a lectern goes first, as always in the game
        if (e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !e.getPlayer().isSneaking()) return;
        String id = builder.bookOf(e.getItem());
        if (id == null || !builder.has(id)) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.OFF_HAND && builder.bookOf(e.getPlayer().getInventory().getItemInMainHand()) != null) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("bookui.command.open")) lang.send(p, "error.no-permission");
        else if (builder.allowed(p, id)) builder.open(p, id, -1);
    }

    /** What a plugin added through the API goes away with it. */
    @EventHandler
    public void onPluginDisable(PluginDisableEvent e) {
        if (e.getPlugin() == this) return;
        tasks.locked(() -> {
            placeholders.unregister(e.getPlugin());
            builder.unregister(e.getPlugin());
        });
    }

    // ------------------------------------------------------------------ loading

    public boolean ready() {
        return ready;
    }

    public boolean loading() {
        return loading || loadingSoon;
    }

    /** Loads everything on its own thread; then, on the server's: books open again, pack sent to who is online. */
    private void load(Consumer<Boolean> done) {
        ready = false;
        loading = true;
        loadingSoon = false;
        loader.execute(() -> {
            boolean ok = false;
            try {
                loadResources();
                ok = true;
            } catch (Throwable t) {
                getLogger().log(java.util.logging.Level.SEVERE, "[books] the books could not be loaded", t);
            }
            boolean fine = ok;
            if (!isEnabled()) return;
            tasks.main(() -> {
                ready = fine;
                loading = false;
                boolean send = started || settings.packOnJoin;
                started = true;
                if (fine && !"none".equalsIgnoreCase(packs.mode()) && send) {
                    getServer().getOnlinePlayers().forEach(packs::send);
                }
                if (fine) {
                    welcome();
                    getServer().getPluginManager().callEvent(new BooksLoadedEvent());
                }
                done.accept(fine);
            });
        });
    }

    private void loadResources() {
        DynamicAssets.close();       // a reload replaces the base pack: Windows does not let an open file go
        packs.load();
        Path base = packs.baseFile();
        if (base != null) glyphs.load(base);
        String icons = settings.icons;
        boolean vanilla = glyphs.setVanillaIcons(!icons.equals("custom"));
        debug("[icons] " + (vanilla ? "pictures of the game" : "pictures of the resource pack"));
        builder.load();
        // Books exported by the editor bring their textures; only plain .bb files need the game's jar.
        Path cache = getDataFolder().toPath().resolve("cache");
        Path newest = DynamicAssets.findNewest(settings.clientJar, cache,
                builder.needsGameFiles() && settings.downloadClient, getLogger());
        if (newest == null && builder.needsGameFiles()) getLogger().warning("[assets] there is no Minecraft on this machine: the .bb books "
                + "will have no game textures. Books exported from the editor (.bookui) do not need it.");
        DynamicAssets.open(newest, DynamicAssets.findVersion(platform.minecraft(), cache), base, getLogger());
        builder.rebuild();
        if (dialogView != null) dialogView.reload(base);
        if (base == null) return;
        try {
            packs.write(builder.usage().build(base, DynamicAssets.files(), getLogger()));
            DynamicAssets.trim();
            if (newest != null) debug("[assets] textures of Minecraft " + newest.getFileName());
        } catch (java.io.IOException | RuntimeException e) {
            getLogger().log(java.util.logging.Level.SEVERE, "[pack] the resource pack could not be made", e);
        }
    }

    private BookView dialogView;

    /** The view needs texts that Paper 1.20.6 does not know: only load it when the server has dialogs. */
    private BookView loadDialogView() {
        if (platform.dialogs() == null) {
            getLogger().info("[view] the double page view needs Minecraft 1.21.6 (Paper 1.21.7) or newer: books open as normal books");
            return null;
        }
        try {
            dialogView = (BookView) Class.forName("dev.bookui.dialog.DialogBookView")
                    .getConstructor(BookUIPlugin.class, Dialogs.class).newInstance(this, platform.dialogs());
            return dialogView;
        } catch (ReflectiveOperationException | LinkageError e) {
            getLogger().warning("[view] the double page view could not be loaded: " + e);
            return null;
        }
    }

    /**
     * Settings, messages, books and pack, again. When config.yml has a mistake the previous settings stay.
     *
     * @return what is wrong with config.yml, or null
     */
    public String reloadAll(Consumer<Boolean> done) {
        String error = readSettings();
        if (dialogView != null) dialogView.closeAll();
        load(done);
        updater.start();
        return error;
    }

    @Override
    public void onDisable() {
        ready = false;
        if (updater != null) updater.stop();
        BookUIApi.Holder.set(null);
        loader.shutdown();
        try {
            if (!loader.awaitTermination(20, TimeUnit.SECONDS)) loader.shutdownNow();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (dialogView != null) dialogView.dispose();
        if (packs != null) packs.shutdown();
        DynamicAssets.close();
    }

    Updater updater() {
        return updater;
    }

    public ResourcePackManager packs() {
        return packs;
    }

    public ImageGlyphManager glyphs() {
        return glyphs;
    }

    public BookBuilder builder() {
        return builder;
    }
}
