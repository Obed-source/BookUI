package dev.bookui;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.BookMeta;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Paper and what is made from it (Purpur, Folia...): it speaks Adventure. */
public final class PaperPlatform extends Platform {

    private Dialogs dialogs;

    public PaperPlatform(BookUIPlugin plugin) {
        super(plugin);
        // compiled against Paper 1.21.11: only where the server has the Dialog API
        if (Tasks.exists("io.papermc.paper.dialog.Dialog")) try {
            dialogs = (Dialogs) Class.forName("dev.bookui.dialog.PaperDialogs").getConstructor(BookUIPlugin.class).newInstance(plugin);
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().warning("[view] the double page view could not be loaded: " + e);
        }
    }

    @Override
    public String minecraft() {
        return plugin.getServer().getMinecraftVersion();
    }

    @Override
    public boolean sprites() {
        return true;                     // its Adventure knows what the game knows
    }

    @Override
    public void message(CommandSender who, Component text) {
        who.sendMessage(text);
    }

    @Override
    public void actionBar(Player player, Component text) {
        player.sendActionBar(text);
    }

    @Override
    public void openBook(Player player, String title, String author, List<Component> pages) {
        player.openBook(Book.book(Component.text(title), Component.text(author), pages));
    }

    @Override
    public void fill(BookMeta meta, Component name, String title, String author, List<Component> pages, List<Component> lore) {
        if (name != null) meta.displayName(name);
        meta.title(Component.text(title));
        meta.author(Component.text(author));
        meta.addPages(pages.toArray(Component[]::new));
        if (!lore.isEmpty()) meta.lore(lore);
    }

    @Override
    public void sendPack(Player player, UUID id, URI uri, String sha1, boolean required, Component prompt) {
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(ResourcePackInfo.resourcePackInfo(id, uri, sha1)).required(required).prompt(prompt).replace(false).build());
    }

    /** Paper 1.21.6+ sends it as a "custom" click; older ones, as a "/paper callback" command. */
    @Override
    public ClickEvent callback(Consumer<Player> run) {
        return ClickEvent.callback(audience -> {
            if (audience instanceof Player p) plugin.tasks().later(p, () -> run.accept(p));
        }, ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofDays(365)).build());
    }

    @Override
    public String displayName(Player player) {
        return PlainTextComponentSerializer.plainText().serialize(player.displayName());
    }

    @Override
    public Dialogs dialogs() {
        return dialogs;
    }

    @Override
    protected int serverProtocol(Player player) {
        return player.getProtocolVersion();
    }
}
