package dev.bookui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** What Paper and Spigot do each in their own way: everything that takes a text, and the Dialog screen. */
public abstract class Platform {

    protected final BookUIPlugin plugin;

    protected Platform(BookUIPlugin plugin) {
        this.plugin = plugin;
    }

    static Platform of(BookUIPlugin plugin) throws ReflectiveOperationException {
        boolean paper = Tasks.exists("io.papermc.paper.text.PaperComponents") || Tasks.exists("io.papermc.paper.adventure.PaperAdventure");
        return (Platform) Class.forName(paper ? "dev.bookui.PaperPlatform" : "dev.bookui.spigot.SpigotPlatform").getConstructor(BookUIPlugin.class).newInstance(plugin);
    }

    /** Version of the game: "1.21.11". */
    public abstract String minecraft();

    /** The game knows sprites inside a text (1.21.9). */
    public abstract boolean sprites();

    public abstract void message(CommandSender who, Component text);

    public abstract void actionBar(Player player, Component text);

    public abstract void openBook(Player player, String title, String author, List<Component> pages);

    /** name: null leaves the title as the name of the item. */
    public abstract void fill(BookMeta meta, Component name, String title, String author, List<Component> pages, List<Component> lore);

    public abstract void sendPack(Player player, UUID id, URI uri, String sha1, boolean required, Component prompt);

    /** Click that runs something here, for as long as the server is on. On the player's thread. */
    public abstract ClickEvent callback(Consumer<Player> run);

    /** A click that came back as a command (Spigot before 1.21.6). */
    public boolean command(Player player, String id) {
        return false;
    }

    public abstract String displayName(Player player);

    /** Null when this server has no dialogs. */
    public abstract Dialogs dialogs();

    protected abstract int serverProtocol(Player player);

    /** Protocol of the player's game, or -1. ViaVersion hides the old ones from the server, so it is asked first. */
    public final int protocol(Player player) {
        Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
        if (via != null && via.isEnabled()) try {
            Object api = Class.forName("com.viaversion.viaversion.api.Via", true, via.getClass().getClassLoader()).getMethod("getAPI").invoke(null);
            Method m = Class.forName("com.viaversion.viaversion.api.ViaAPI", true, via.getClass().getClassLoader()).getMethod("getPlayerVersion", UUID.class);
            int v = (int) m.invoke(api, player.getUniqueId());
            if (v > 0) return v;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            plugin.debug("[view] ViaVersion does not say the version of " + player.getName() + ": " + e);
        }
        return serverProtocol(player);
    }
}
