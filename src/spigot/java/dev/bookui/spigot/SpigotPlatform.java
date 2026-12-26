package dev.bookui.spigot;

import com.google.gson.JsonElement;
import dev.bookui.BookUIPlugin;
import dev.bookui.Dialogs;
import dev.bookui.Platform;
import dev.bookui.Tasks;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.json.JSONOptions;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.chat.ComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Spigot: it does not know Adventure, which comes in the jar, so texts reach the game as the JSON it reads itself. Its own
 * chat API is only used for messages: it loses what it does not know (sprites, some fonts and hovers).
 */
public final class SpigotPlatform extends Platform {

    /** What a click runs: the names are random, so a player cannot run what they have not been shown. */
    private final Map<String, BiConsumer<Player, String>> clicks = new HashMap<>();
    private final GsonComponentSerializer json;
    private final int data = Bukkit.getUnsafe().getDataVersion();
    private final String craft = Bukkit.getServer().getClass().getPackageName();
    private final boolean custom = Tasks.exists("org.bukkit.event.player.PlayerCustomClickEvent");
    private final Method fromJson;
    private Dialogs dialogs;

    public SpigotPlatform(BookUIPlugin plugin) throws ReflectiveOperationException {
        super(plugin);
        json = GsonComponentSerializer.builder().options(JSONOptions.byDataVersion().at(data)).build();
        fromJson = Class.forName(craft + ".util.CraftChatMessage").getMethod("fromJSON", String.class);
        if (custom) {
            new CustomClicks(plugin, this);
            try {
                dialogs = new SpigotDialogs(this, craft);
            } catch (ReflectiveOperationException | LinkageError e) {
                plugin.getLogger().warning("[view] the double page view could not be loaded: " + e);
            }
        }
    }

    JsonElement tree(Component text) {
        return json.serializeToTree(text);
    }

    /** The text as the game's own class. */
    private Object game(Component text) {
        try {
            return fromJson.invoke(null, json.serialize(text));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the server did not take a text", e);
        }
    }

    /** Remembers what to run; gives the name to ask for it by. */
    String remember(BiConsumer<Player, String> run) {
        String id = UUID.randomUUID().toString();
        plugin.tasks().locked(() -> clicks.put(id, run));
        return id;
    }

    void clicked(Player player, String id, String typed) {
        plugin.tasks().later(player, () -> {
            BiConsumer<Player, String> run = clicks.get(id);
            if (run != null) run.accept(player, typed);
        });
    }

    @Override
    public String minecraft() {
        return Bukkit.getBukkitVersion().replaceFirst("-.*", "");
    }

    @Override
    public boolean sprites() {
        return data >= 4554;                 // 1.21.9
    }

    private static BaseComponent[] chat(Component text) {
        return ComponentSerializer.parse(GsonComponentSerializer.builder().options(JSONOptions.byDataVersion().at(3700)).build().serialize(text));
    }

    @Override
    public void message(CommandSender who, Component text) {
        if (who instanceof ConsoleCommandSender) who.sendMessage(legacy(text));
        else who.spigot().sendMessage(chat(text));
    }

    private static String legacy(Component text) {
        return BaseComponent.toLegacyText(chat(text));
    }

    @Override
    public void actionBar(Player player, Component text) {
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, chat(text));
    }

    @Override
    public void openBook(Player player, String title, String author, List<Component> pages) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        fill(meta, null, title.length() > 32 ? title.substring(0, 32) : title, author, pages, List.of());
        book.setItemMeta(meta);
        player.openBook(book);
    }

    @Override
    public void fill(BookMeta meta, Component name, String title, String author, List<Component> pages, List<Component> lore) {
        meta.setTitle(title);
        meta.setAuthor(author);
        put(meta, "pages", new ArrayList<>(pages.stream().map(this::game).toList()));
        if (name != null) put(meta, "displayName", game(name));
        if (!lore.isEmpty()) put(meta, "lore", new ArrayList<>(lore.stream().map(this::game).toList()));
    }

    /** The API only takes old coloured texts here; the item keeps the game's own ones. */
    private static void put(BookMeta meta, String field, Object value) {
        for (Class<?> c = meta.getClass(); c != null; c = c.getSuperclass()) try {
            Field f = c.getDeclaredField(field);
            f.setAccessible(true);
            f.set(meta, value);
            return;
        } catch (NoSuchFieldException e) {
            // in the class it extends
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("this version of Spigot keeps the " + field + " of a book somewhere else");
    }

    @Override
    public void sendPack(Player player, UUID id, URI uri, String sha1, boolean required, Component prompt) {
        byte[] hash = sha1.matches("[0-9a-fA-F]{40}") ? HexFormat.of().parseHex(sha1.toLowerCase(java.util.Locale.ROOT)) : null;
        player.addResourcePack(id, uri.toString(), hash, legacy(prompt), required);
    }

    @Override
    public ClickEvent callback(Consumer<Player> run) {
        String id = remember((p, typed) -> run.accept(p));
        return custom ? CustomClicks.event(id) : ClickEvent.runCommand("/bookui " + BookUIPlugin.CLICK + " " + id);
    }

    @Override
    public boolean command(Player player, String id) {
        if (custom) return false;
        clicked(player, id, null);
        return true;
    }

    @Override
    public String displayName(Player player) {
        return ChatColor.stripColor(player.getDisplayName());
    }

    @Override
    public Dialogs dialogs() {
        return dialogs;
    }

    @Override
    protected int serverProtocol(Player player) {
        return -1;                           // without ViaVersion everybody has the version of the server
    }
}
