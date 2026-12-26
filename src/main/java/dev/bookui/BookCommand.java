package dev.bookui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /bookui (alias /bui). Every subcommand has its permission: bookui.command.&lt;name&gt;. */
public final class BookCommand implements TabExecutor {

    /** Subcommand -> what goes after it. */
    private static final Map<String, String> SUBS = new LinkedHashMap<>();

    static {
        SUBS.put("open", "[book] [page]");
        SUBS.put("list", "");
        SUBS.put("view", "<dialog|book|auto>");
        SUBS.put("pack", "");
        SUBS.put("give", "<player> <book>");
        SUBS.put("send", "<player> <book> [page]");
        SUBS.put("info", "");
        SUBS.put("reload", "");
    }

    private final BookUIPlugin plugin;

    public BookCommand(BookUIPlugin plugin) {
        this.plugin = plugin;
    }

    /** /bookui view does nothing while the server forces the type of book. */
    private boolean choosesView() {
        return plugin.settings().forceType == Settings.ForceType.PLAYER;
    }

    private boolean offered(CommandSender s, String sub) {
        return may(s, sub) && (!sub.equals("view") || choosesView());
    }

    private static boolean may(CommandSender s, String sub) {
        return s.hasPermission("bookui.command." + sub);
    }

    private static String usage(String label, String sub) {
        return ("/" + label + " " + sub + " " + SUBS.get(sub)).strip();
    }

    @Override
    public boolean onCommand(CommandSender s, Command command, String label, String[] args) {
        if (args.length == 2 && args[0].equals(BookUIPlugin.CLICK) && s instanceof Player p && plugin.platform().command(p, args[1])) return true;
        plugin.tasks().locked(() -> run(s, label, args));
        return true;
    }

    private boolean run(CommandSender s, String label, String[] args) {
        Lang lang = plugin.lang();
        String sub = args.length == 0 ? "open" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("help")) {
            lang.send(s, "help.header");
            SUBS.keySet().stream().filter(k -> offered(s, k)).forEach(k -> lang.send(s, "help.line", "usage", usage(label, k), "what", lang.plain(lang.of(s), "help." + k)));
            return true;
        }
        if (!SUBS.containsKey(sub)) {
            lang.send(s, "error.unknown-command");
            return true;
        }
        if (!may(s, sub)) {
            lang.send(s, "error.no-permission");
            return true;
        }
        if (!plugin.ready() && (plugin.loading() || !sub.equals("reload"))) {
            lang.send(s, plugin.loading() ? "error.loading" : "error.load-failed");
            return true;
        }
        BookBuilder books = plugin.builder();
        Player self = s instanceof Player p ? p : null;
        if (self == null && List.of("open", "view", "pack").contains(sub)) {
            lang.send(s, args.length == 0 ? "error.unknown-command" : "error.players-only");
            return true;
        }
        switch (sub) {
            case "open" -> {
                String id = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : books.defaultBook();
                open(s, self, id, args.length > 2 ? args[2] : null);
            }
            case "list" -> list(s, label);
            case "view" -> {
                Settings.View v = args.length < 2 ? null : switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "dialog" -> Settings.View.DIALOG;
                    case "book" -> Settings.View.BOOK;
                    case "auto" -> Settings.View.AUTO;
                    default -> null;
                };
                if (!choosesView()) lang.send(s, "view.forced");
                else if (v == null) lang.send(s, "error.usage", "usage", usage(label, sub));
                else if (v == Settings.View.DIALOG && !books.canDialog(self)) lang.send(s, "error.no-dialog");
                else {
                    books.prefer(self, v);
                    lang.send(s, "view." + v.name().toLowerCase(Locale.ROOT));
                }
            }
            case "pack" -> {
                if (!plugin.packs().send(self)) lang.send(s, "pack.disabled");
            }
            case "give", "send" -> {
                if (args.length < 3) {
                    lang.send(s, "error.usage", "usage", usage(label, sub));
                    return true;
                }
                String id = args[2].toLowerCase(Locale.ROOT);
                if (!books.has(id)) {
                    lang.send(s, "error.no-book", "book", args[2]);
                    return true;
                }
                List<Player> to = players(s, args[1]);
                if (to.isEmpty()) lang.send(s, "error.no-player", "player", args[1]);
                for (Player p : to) plugin.tasks().with(p, () -> {
                    if (sub.equals("give")) {
                        if (!books.give(p, id)) {
                            lang.send(s, "error.inventory-full", "player", p.getName());
                            return;
                        }
                        lang.send(p, "give.receiver", "title", books.title(id));
                        if (p != s) lang.send(s, "give.sender", "title", books.title(id), "player", p.getName());
                    } else if (page(s, p, id, args.length > 3 ? args[3] : null) && p != s) {
                        lang.send(s, "send.sender", "title", books.title(id), "player", p.getName());
                    }
                });
            }
            case "info" -> info(s);
            default -> {
                long t = System.nanoTime();
                lang.send(s, "reload.start");
                String error = plugin.reloadAll(ok -> plugin.lang().send(s, ok ? "reload.done" : "reload.failed", "time", (System.nanoTime() - t) / 1_000_000,
                        "books", books.bookIds().size(), "pages", books.pageCount(), "warnings", books.warnings().size()));
                if (error != null) lang.send(s, "reload.config", "error", error);
            }
        }
        return true;
    }

    /** A player opens a book on their own: permissions and worlds count. */
    private void open(CommandSender s, Player p, String id, String page) {
        BookBuilder books = plugin.builder();
        if (!books.has(id)) plugin.lang().send(s, "error.no-book", "book", id);
        else if (books.allowed(p, id)) page(s, p, id, page);
    }

    /** page: a number, the name of a page, or null. */
    private boolean page(CommandSender s, Player p, String id, String page) {
        BookBuilder books = plugin.builder();
        if (page == null) return books.open(p, id, -1);
        if (page.matches("\\d{1,5}")) return books.open(p, id, Integer.parseInt(page) - 1);
        if (books.hasPage(p, id, page)) return books.openPage(p, id, page);
        plugin.lang().send(s, "error.no-page", "page", page);
        return false;
    }

    private static List<Player> players(CommandSender s, String who) {
        if (who.equals("@a")) return List.copyOf(org.bukkit.Bukkit.getOnlinePlayers());
        if (who.startsWith("@")) {
            try {
                return org.bukkit.Bukkit.selectEntities(s, who).stream().filter(Player.class::isInstance).map(Player.class::cast).toList();
            } catch (IllegalArgumentException e) {
                return List.of();
            }
        }
        Player p = org.bukkit.Bukkit.getPlayerExact(who);
        return p == null ? List.of() : List.of(p);
    }

    private void list(CommandSender s, String label) {
        BookBuilder books = plugin.builder();
        Lang lang = plugin.lang();
        List<String> ids = books.bookIds().stream().filter(id -> books.canRead(s, id)).toList();
        lang.send(s, ids.isEmpty() ? "list.empty" : "list.header", "amount", ids.size());
        for (String id : ids) {
            Component line = lang.text(s, "list.line", "book", id, "title", books.title(id));
            plugin.platform().message(s, may(s, "open") ? line.clickEvent(ClickEvent.runCommand("/" + label + " open " + id)).hoverEvent(HoverEvent.showText(lang.text(s, "list.hover"))) : line);
        }
    }

    private void info(CommandSender s) {
        Lang lang = plugin.lang();
        BookBuilder books = plugin.builder();
        String l = lang.of(s);
        lang.send(s, "info.version", "version", plugin.getDescription().getVersion(), "minecraft", plugin.platform().minecraft());
        lang.send(s, "info.books", "books", String.join(", ", books.bookIds()), "pages", books.pageCount());
        lang.send(s, "info.pack", "mode", plugin.settings().packMode, "file", plugin.packs().zipName(), "sha1", plugin.packs().sha1());
        BookView.Stats st = books.dialogStats();
        if (st == null) lang.send(s, "info.no-view");
        else lang.send(s, "info.view", "open", st.open(), "moving", st.moving(), "micros", st.micros());
        lang.send(s, "info.placeholders", "state", lang.plain(l, plugin.placeholders().papi() ? "info.yes" : "info.no"));
        plugin.updater().tell(s);
        plugin.glyphs().problems().forEach(p -> lang.send(s, "info.warning", "text", p));
        books.warnings().stream().limit(20).forEach(w -> lang.send(s, "info.warning", "text", w));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command command, String alias, String[] args) {
        return plugin.tasks().locked(() -> complete(s, args));
    }

    private List<String> complete(CommandSender s, String[] args) {
        if (args.length == 1) {
            List<String> all = new ArrayList<>(SUBS.keySet().stream().filter(k -> offered(s, k)).toList());
            all.add("help");
            return start(all, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (!plugin.ready() || !SUBS.containsKey(sub) || !may(s, sub)) return List.of();
        BookBuilder books = plugin.builder();
        boolean other = sub.equals("give") || sub.equals("send");
        if (sub.equals("view") && args.length == 2) return start(List.of("dialog", "book", "auto"), args[1]);
        if (other && args.length == 2) return null;                       // the names of the players online
        int book = other ? 2 : sub.equals("open") ? 1 : -1;
        if (args.length == book + 1) return start(books.bookIds().stream().filter(id -> other || books.canRead(s, id)).toList(), args[book]);
        if (book > 0 && args.length == book + 2 && !sub.equals("give") && books.has(args[book].toLowerCase(Locale.ROOT)))
            return start(books.pageNames(args[book].toLowerCase(Locale.ROOT)), args[book + 1]);
        return List.of();
    }

    private static List<String> start(List<String> from, String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        return from.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(t)).toList();
    }
}
