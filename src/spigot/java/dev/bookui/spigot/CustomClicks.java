package dev.bookui.spigot;

import dev.bookui.BookUIPlugin;
import dev.bookui.Dialogs;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCustomClickEvent;

/** Clicks the game sends to the server without a command (1.21.6+). */
final class CustomClicks implements Listener {

    static final String SPACE = "bookui", PATH = "click/";
    private final SpigotPlatform platform;

    CustomClicks(BookUIPlugin plugin, SpigotPlatform platform) {
        this.platform = platform;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    static ClickEvent event(String id) {
        return ClickEvent.custom(Key.key(SPACE, PATH + id), BinaryTagHolder.binaryTagHolder("{}"));
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent e) {
        if (!e.getId().getNamespace().equals(SPACE) || !e.getId().getKey().startsWith(PATH)) return;
        String typed = e.getData() != null && e.getData().isJsonObject() && e.getData().getAsJsonObject().get(Dialogs.FIELD) != null
                && e.getData().getAsJsonObject().get(Dialogs.FIELD).isJsonPrimitive() ? e.getData().getAsJsonObject().get(Dialogs.FIELD).getAsString() : null;
        platform.clicked(e.getPlayer(), e.getId().getKey().substring(PATH.length()), typed);
    }
}
