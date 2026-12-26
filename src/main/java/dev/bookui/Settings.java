package dev.bookui;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** config.yml, read once and checked: every value is there and within its limits. Immutable. */
public final class Settings {
    /** Raise it when an option changes its name or meaning, and add the step to {@link #migrate}. New options need nothing. */
    static final int VERSION = 5;

    /** What a player asks for with /bookui view. */
    public enum View {AUTO, DIALOG, BOOK}

    /** Who decides between the dialog and the written book: the versions of server and player, always the book, or the player. */
    public enum ForceType {AUTO, BOOK, PLAYER}

    public final String language;
    public final boolean debug, updateCheck, autoUpdate;
    public final String defaultBook;
    public final ForceType forceType;
    public final boolean rememberPage;
    public final Set<String> disabledBooks, disabledWorlds;
    /** books.by-world: book -> world (or a pattern with *) -> the book that opens there instead. */
    public final Map<String, Map<String, String>> byWorld;
    /** books.permissions: book (or *) -> permission, "" = none is needed. */
    private final Map<String, String> permissions;
    public final boolean itemOpensView, replaceOldCopies, itemGlow;
    public final List<String> firstJoinBooks, itemLore;
    public final boolean animations, adaptToPing;
    /** Ticks between two pictures, on the page and inside tooltips. */
    public final int frameTicks, tooltipTicks;
    public final boolean closeWithEscape, pageNumbers;
    public final String pageSound;
    public final float pageVolume, pagePitch;
    public final boolean placeholders;
    public final int refreshTicks;
    public final String icons, clientJar;
    public final boolean downloadClient;
    public final String theme, packMode, packUrl, packSha1, hostBind, hostAddress;
    public final boolean packRequired, packOnJoin, packExtract;
    public final int hostPort;

    private Settings(YamlConfiguration y, Logger log) {
        language = y.getString("language").trim().toLowerCase(Locale.ROOT).replace('-', '_');
        debug = y.getBoolean("debug");
        updateCheck = y.getBoolean("updates.check");
        autoUpdate = y.getBoolean("updates.auto-update");
        defaultBook = y.getString("books.default").trim().replaceFirst("(?i)\\.(bb|bookui|booklab)$", "");
        forceType = ForceType.valueOf(oneOf(y, "books.force-type", log, "auto", "book", "player").toUpperCase(Locale.ROOT));
        rememberPage = y.getBoolean("books.remember-page");
        byWorld = byWorld(y, log);
        permissions = permissions(y);
        disabledBooks = names(y, "books.disabled");
        disabledWorlds = names(y, "books.disabled-worlds");
        itemOpensView = y.getBoolean("item.open-with-view");
        replaceOldCopies = y.getBoolean("item.replace-old-copies");
        firstJoinBooks = List.copyOf(names(y, "item.give-on-first-join"));
        itemGlow = y.getBoolean("item.glow");
        itemLore = List.copyOf(y.getStringList("item.lore"));
        animations = y.getBoolean("animations.enabled");
        frameTicks = (int) Math.round(20 / number(y, "animations.max-fps", 1, 20, log));
        tooltipTicks = (int) Math.round(20 / number(y, "animations.tooltip-fps", 1, 20, log));
        adaptToPing = y.getBoolean("animations.adapt-to-ping");
        closeWithEscape = y.getBoolean("dialog.close-with-escape");
        pageNumbers = y.getBoolean("dialog.page-numbers");
        String sound = y.getString("dialog.page-sound.name").trim().toLowerCase(Locale.ROOT);
        if (!sound.isEmpty() && !net.kyori.adventure.key.Key.parseable(sound)) {
            log.warning("[config] dialog.page-sound.name: '" + sound + "' is not a sound name, no sound will be played");
            sound = "";
        }
        pageSound = sound;
        pageVolume = (float) number(y, "dialog.page-sound.volume", 0, 10, log);
        pagePitch = (float) number(y, "dialog.page-sound.pitch", 0.5, 2, log);
        placeholders = y.getBoolean("placeholders.enabled");
        refreshTicks = (int) Math.round(number(y, "placeholders.refresh-seconds", 0, 3600, log) * 20);
        icons = oneOf(y, "icons", log, "auto", "vanilla", "custom");
        clientJar = y.getString("assets.client-jar");
        downloadClient = y.getBoolean("assets.download-client");
        theme = y.getString("resource-pack.theme").trim().toLowerCase(Locale.ROOT);
        String mode = oneOf(y, "resource-pack.mode", log, "none", "url", "self-host");
        String url = y.getString("resource-pack.url").trim();
        if (mode.equals("url") && !url.matches("(?i)https?://\\S+")) {
            log.warning("[config] resource-pack.url: '" + url + "' is not an http(s) address, the pack will not be sent");
            mode = "none";
        }
        packMode = mode;
        packUrl = url;
        String sha = y.getString("resource-pack.sha1").trim().toLowerCase(Locale.ROOT);
        if (!sha.isEmpty() && !sha.matches("[0-9a-f]{40}")) {
            log.warning("[config] resource-pack.sha1 must have 40 characters (0-9, a-f): the one of the plugin's zip is used");
            sha = "";
        }
        packSha1 = sha;
        packRequired = y.getBoolean("resource-pack.required");
        packOnJoin = y.getBoolean("resource-pack.send-on-join");
        packExtract = y.getBoolean("resource-pack.extract-bundled");
        hostBind = y.getString("resource-pack.self-host.bind").trim();
        hostPort = (int) number(y, "resource-pack.self-host.port", 1, 65535, log);
        hostAddress = y.getString("resource-pack.self-host.public-address").trim();
    }

    private static String oneOf(YamlConfiguration y, String key, Logger log, String... options) {
        String v = y.getString(key).trim().toLowerCase(Locale.ROOT);
        if (List.of(options).contains(v)) return v;
        log.warning("[config] " + key + ": '" + v + "' is not one of " + String.join(", ", options) + ". Using " + options[0]);
        return options[0];
    }

    private static double number(YamlConfiguration y, String key, double min, double max, Logger log) {
        double v = y.getDouble(key), ok = Math.max(min, Math.min(max, v));
        if (v != ok) log.warning("[config] " + key + ": " + v + " is out of range (" + min + " to " + max + "). Using " + ok);
        return ok;
    }

    private static Set<String> names(YamlConfiguration y, String key) {
        Set<String> out = new TreeSet<>();
        for (String s : y.getStringList(key)) if (s != null && !s.isBlank()) out.add(s.trim().toLowerCase(Locale.ROOT).replaceFirst("\\.(bb|bookui|booklab)$", ""));
        return out;
    }

    /** Values of a section, whatever its depth: Bukkit splits a name with dots, such as the world "world.v2". */
    private static Map<String, Object> leaves(ConfigurationSection s) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (s != null) for (String k : s.getKeys(true)) if (!s.isConfigurationSection(k)) out.put(k, s.get(k));
        return out;
    }

    private static Map<String, Map<String, String>> byWorld(YamlConfiguration y, Logger log) {
        Map<String, Map<String, String>> out = new TreeMap<>();
        ConfigurationSection all = y.getConfigurationSection("books.by-world");
        if (all == null) return out;
        for (String book : all.getKeys(false)) {
            if (!all.isConfigurationSection(book)) {
                log.warning("[config] books.by-world." + book + " must be a list of 'world: book' lines. It is ignored");
                continue;
            }
            Map<String, String> worlds = new LinkedHashMap<>();
            leaves(all.getConfigurationSection(book)).forEach((world, to) -> {
                if (to instanceof String || to instanceof Number) worlds.put(world.trim().toLowerCase(Locale.ROOT), bookId(String.valueOf(to)));
                else log.warning("[config] books.by-world." + book + "." + world + " must be the name of a book. It is ignored");
            });
            out.put(bookId(book), worlds);
        }
        return out;
    }

    /** A value that is not understood closes the book with its usual permission: never leaves it open by mistake. */
    private static Map<String, String> permissions(YamlConfiguration y) {
        Map<String, String> out = new TreeMap<>();
        leaves(y.getConfigurationSection("books.permissions")).forEach((book, v) -> {
            String node = v instanceof String s ? s.trim() : String.valueOf(v);
            if (node.equalsIgnoreCase("false")) node = "";
            else if (!(v instanceof String) || node.isEmpty() || node.equalsIgnoreCase("true")) node = "bookui.book.{book}";
            out.put(book.trim().equals("*") ? "*" : bookId(book), node);
        });
        return out;
    }

    private static String bookId(String name) {
        return DynamicAssets.fileName(name.trim().replaceFirst("(?i)\\.(bb|bookui|booklab)$", ""));
    }

    /** Books named in books.permissions. */
    Set<String> booksWithPermission() {
        return permissions.keySet();
    }

    /** Permission needed to read a book, or null when anybody may. */
    public String permission(String book) {
        String node = permissions.getOrDefault(book, permissions.getOrDefault("*", ""));
        return node.isEmpty() ? null : node.replace("{book}", book);
    }

    /** The book that books.by-world gives for this world, or the same one. An exact name wins, then the longest pattern. */
    public String inWorld(String book, String world) {
        Map<String, String> worlds = byWorld.get(book);
        if (worlds == null) return book;
        String w = world.toLowerCase(Locale.ROOT), best = null;
        if (worlds.containsKey(w)) return worlds.get(w);
        for (String p : worlds.keySet()) {
            if (p.contains("*") && (best == null || p.length() > best.length())
                    && w.matches(Arrays.stream(p.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*")))) best = p;
        }
        return best == null ? book : worlds.get(best);
    }

    /** config.yml could not be read: the message says where the mistake is. */
    public static final class Broken extends Exception {
        Broken(String message) {
            super(message);
        }
    }

    /** The settings of the jar, when there is nothing better. */
    static Settings defaults(String jar, Logger log) {
        return new Settings(YamlFiles.merge(new YamlConfiguration(), jar).values(), log);
    }

    /** Reads the file, creating or updating it when needed. The file is not touched when it has a mistake. */
    static Settings load(Path file, String jar, Logger log) throws Broken {
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, jar, StandardCharsets.UTF_8);
            }
            YamlConfiguration user = YamlFiles.read(file);
            boolean empty = user.getKeys(false).isEmpty();
            int from = empty ? VERSION : user.isInt("config-version") ? user.getInt("config-version") : 1;
            if (from > VERSION) log.warning("[config] config.yml is from a newer version of the plugin (" + from + "): it is read, but not updated");
            for (int v = Math.max(1, from); v < VERSION; v++) migrate(user, v);
            YamlFiles.Merged m = YamlFiles.merge(user, jar);
            m.wrong().forEach(k -> log.warning("[config] " + k + " has a value of the wrong kind. Using the default one"));
            if (from <= VERSION && (from < VERSION || !m.added().isEmpty())) {
                m.values().set("config-version", VERSION);
                try {
                    YamlFiles.replace(file, m.values(), file.resolveSibling("backups"));
                    log.info("[config] config.yml updated" + (m.added().isEmpty() ? "" : " with " + m.added().size() + " new options")
                            + ". The previous one is in backups/");
                } catch (IOException e) {
                    log.warning("[config] config.yml could not be updated (" + e.getMessage() + "): the new options use their default values");
                }
            }
            return new Settings(m.values(), log);
        } catch (InvalidConfigurationException e) {
            throw new Broken(String.valueOf(e.getMessage()).strip().replaceAll("\\s*\\R\\s*", " "));
        } catch (IOException e) {
            throw new Broken(e.toString());
        }
    }

    /** What changed its name from version v to v + 1. */
    private static void migrate(YamlConfiguration y, int v) {
        if (v == 1) move(y, "book", "books.default");
        if (v == 2 && y.isString("resource-pack.theme")) {
            String t = y.getString("resource-pack.theme").trim().toLowerCase(Locale.ROOT);
            if (t.equals("medieval")) y.set("resource-pack.theme", "template-1");
            if (t.equals("vanilla")) y.set("resource-pack.theme", "template-2");
        }
        if (v == 3 && y.isSet("books.view")) {
            if (!y.isSet("books.force-type")) y.set("books.force-type", "book".equalsIgnoreCase(String.valueOf(y.get("books.view")).trim()) ? "book" : "auto");
            y.set("books.view", null);
        }
        if (v == 4 && y.isSet("books.per-book-permissions")) {
            if (y.getBoolean("books.per-book-permissions") && !y.isSet("books.permissions")) y.set("books.permissions.*", true);
            y.set("books.per-book-permissions", null);
        }
    }

    private static void move(YamlConfiguration y, String from, String to) {
        if (!y.isSet(from)) return;
        if (!y.isSet(to)) y.set(to, y.get(from));
        y.set(from, null);
    }
}
