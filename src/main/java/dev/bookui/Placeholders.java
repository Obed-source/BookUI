package dev.bookui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * %name_of_something% in the text of a page, replaced for the player who reads it. Looked for in this order: the ones
 * other plugins registered through the API, PlaceholderAPI (if installed), and a few basic ones of our own.
 */
public final class Placeholders {
    /** A name with "_", so "from 5 % to 10 %" is never taken for one. */
    static final Pattern NAME = Pattern.compile("%([A-Za-z][A-Za-z0-9.-]*_[^%\\s\\[\\]\"|=]+)%");
    private static final Pattern IF = Pattern.compile("\\[if [^\\]]*]");
    private static final Pattern TAG = Pattern.compile("\\[(?=/?([A-Za-z0-9]+))");
    private static final int MAX = 256;

    private record Own(Plugin plugin, Function<Player, String> value) {
    }

    private final Map<String, Own> own = new ConcurrentHashMap<>();
    private final java.util.logging.Logger log;
    private final java.util.Set<String> failed = ConcurrentHashMap.newKeySet();
    private MethodHandle papi;
    private Plugin papiPlugin;

    Placeholders(java.util.logging.Logger log) {
        this.log = log;
    }

    static boolean in(String text) {
        return text != null && text.indexOf('%') >= 0 && NAME.matcher(text).find();
    }

    void register(Plugin plugin, String name, Function<Player, String> value) {
        String k = name.toLowerCase(Locale.ROOT);
        if (!NAME.matcher("%" + k + "%").matches()) throw new IllegalArgumentException("placeholder names need a \"_\" and no spaces: myplugin_coins");
        own.put(k, new Own(plugin, value));
    }

    void unregister(Plugin plugin) {
        own.values().removeIf(o -> o.plugin().equals(plugin));
    }

    /** True when PlaceholderAPI is there. Looked up again if it is enabled later or replaced. */
    boolean papi() {
        Plugin p = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
        if (p == null || !p.isEnabled()) {
            papi = null;
            papiPlugin = null;
            return false;
        }
        if (p != papiPlugin) {
            papiPlugin = p;
            try {
                papi = MethodHandles.publicLookup().findStatic(Class.forName("me.clip.placeholderapi.PlaceholderAPI", true, p.getClass().getClassLoader()),
                        "setPlaceholders", MethodType.methodType(String.class, Player.class, String.class));
            } catch (ReflectiveOperationException e) {
                log.warning("[placeholders] this version of PlaceholderAPI is not supported: " + e);
                papi = null;
            }
        }
        return papi != null;
    }

    /** The text of a page for one player. Server thread. What nobody knows stays as it was written. */
    String fill(Player player, String text) {
        boolean api = papi();
        return replace(text, name -> value(player, name, api));
    }

    private String value(Player player, String name, boolean api) {
        try {
            Own o = own.get(name.toLowerCase(Locale.ROOT));
            if (o != null) {
                if (o.plugin().isEnabled()) return String.valueOf(o.value().apply(player));
            }
            if (api) {
                String asked = "%" + name + "%", got = (String) papi.invoke(player, asked);
                if (got != null && !got.equals(asked)) return got;
            }
            return basic(player, name.toLowerCase(Locale.ROOT));
        } catch (Throwable t) {
            if (failed.add(name)) log.log(java.util.logging.Level.WARNING, "[placeholders] %" + name + "% failed (said only once)", t);
            return "";
        }
    }

    private static String basic(Player p, String name) {
        return switch (name) {
            case "player_name" -> p.getName();
            case "player_displayname" -> net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(p.displayName());
            case "player_level" -> String.valueOf(p.getLevel());
            case "player_exp" -> String.valueOf(Math.round(p.getExp() * 100));
            case "player_health" -> String.valueOf((int) Math.ceil(p.getHealth()));
            case "player_food_level" -> String.valueOf(p.getFoodLevel());
            case "player_world" -> p.getWorld().getName();
            case "player_ping" -> String.valueOf(p.getPing());
            case "player_x" -> String.valueOf(p.getLocation().getBlockX());
            case "player_y" -> String.valueOf(p.getLocation().getBlockY());
            case "player_z" -> String.valueOf(p.getLocation().getBlockZ());
            case "server_online" -> String.valueOf(Bukkit.getOnlinePlayers().size());
            case "server_max_players" -> String.valueOf(Bukkit.getMaxPlayers());
            default -> null;
        };
    }

    /** Puts the values in; null = leave it as it is. Inside [if ...] a value is a single word, so it can be compared. */
    static String replace(String text, Function<String, String> value) {
        Matcher cond = IF.matcher(text);
        StringBuilder out = new StringBuilder();
        while (cond.find()) cond.appendReplacement(out, Matcher.quoteReplacement(put(cond.group(), n -> {
            String v = value.apply(n);
            return v == null ? null : clean(v).replace(' ', '_').replace(']', ')').replace('[', '(');
        })));
        cond.appendTail(out);
        return put(out.toString(), n -> {
            String v = value.apply(n);
            return v == null ? null : clean(v);
        });
    }

    private static String put(String text, Function<String, String> value) {
        Matcher m = NAME.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = value.apply(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(v == null ? m.group() : v));
        }
        return m.appendTail(out).toString();
    }

    /** A value is only text: it can bring no tags, lines, quotes or table cells of its own (a player's nickname, for one). */
    static String clean(String v) {
        v = v.replaceAll("§.", "").replaceAll("[\\p{Cntrl}\\s]+", " ").replace('"', '\'').replace('\\', '/').replace('|', '¦').strip();
        if (v.length() > MAX) v = v.substring(0, MAX);
        return TAG.matcher(v).replaceAll(r -> BookScript.isTag(r.group(1)) ? "(" : "[");
    }
}
