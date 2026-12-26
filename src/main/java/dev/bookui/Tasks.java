package dev.bookui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Work on the server's thread. On Folia there are many of them: what touches a player runs on the thread of that player,
 * and everything of the plugin runs with this object locked, so two of them are never in its data at once.
 */
public final class Tasks {

    /** Folia, or a server made from it. */
    public static final boolean REGIONS = exists("io.papermc.paper.threadedregions.RegionizedServer");

    public interface Task {
        void cancel();
    }

    private final BookUIPlugin plugin;

    Tasks(BookUIPlugin plugin) {
        this.plugin = plugin;
    }

    public static boolean exists(String type) {
        try {
            Class.forName(type, false, Tasks.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public synchronized void locked(Runnable work) {
        work.run();
    }

    public synchronized <T> T locked(Supplier<T> work) {
        return work.get();
    }

    /** Next tick, for what belongs to no player. */
    public void main(Runnable work) {
        if (!plugin.isEnabled()) return;
        if (REGIONS) Regions.main(plugin, () -> locked(work));
        else Bukkit.getScheduler().runTask(plugin, work);
    }

    /** Next tick, on the player's thread. From any thread. */
    public void later(Player player, Runnable work) {
        if (!plugin.isEnabled()) return;
        if (REGIONS) Regions.of(plugin, player, () -> locked(work));
        else Bukkit.getScheduler().runTask(plugin, work);
    }

    /** On the player's thread: now, when this is it. */
    public void with(Player player, Runnable work) {
        if (!REGIONS || Regions.here(player)) locked(work);
        else later(player, work);
    }

    /** Every few ticks, for what belongs to no player. */
    public Task every(Runnable work, long first, long ticks) {
        if (REGIONS) return Regions.every(plugin, () -> locked(work), first, ticks);
        return Bukkit.getScheduler().runTaskTimer(plugin, work, first, ticks)::cancel;
    }

    /** Away from the server's threads. */
    Task async(Runnable work, long first, long ticks) {
        if (REGIONS) return Regions.async(plugin, work, first, ticks);
        return Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, work, first, ticks)::cancel;
    }

    /** Apart, so a server without these classes never looks for them. */
    private static final class Regions {
        static void main(BookUIPlugin plugin, Runnable work) {
            Bukkit.getGlobalRegionScheduler().run(plugin, t -> work.run());
        }

        static void of(BookUIPlugin plugin, Player player, Runnable work) {
            player.getScheduler().run(plugin, t -> work.run(), null);
        }

        static boolean here(Player player) {
            return Bukkit.isOwnedByCurrentRegion(player);
        }

        static Task every(BookUIPlugin plugin, Runnable work, long first, long ticks) {
            return Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> work.run(), first, ticks)::cancel;
        }

        static Task async(BookUIPlugin plugin, Runnable work, long first, long ticks) {
            return Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> work.run(), first * 50, ticks * 50, TimeUnit.MILLISECONDS)::cancel;
        }
    }
}
