package dev.bookui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.logging.Logger;

/**
 * Offline proof that {@link Film} shows exactly what drawing the page again would show: every animated Dialog page of the
 * given books, at the first ticks and at random ones. Also measures both. Args: pack.zip book.bookui...
 */
public final class FilmCheck {
    public static void main(String[] args) throws Exception {
        Logger log = Logger.getLogger("BookUI");
        ImageGlyphManager glyphs = new ImageGlyphManager(log);
        glyphs.load(Path.of(args[0]));
        glyphs.setVanillaIcons(true);
        int bad = 0, compared = 0, pages = 0;
        for (int a = 1; a < args.length; a++) {
            BookPackage pkg = BookPackage.read(Path.of(args[a]));
            DynamicAssets.open(pkg.game().isEmpty() ? DynamicAssets.findNewest("auto", Path.of("build/cache"), false, log) : null, null, Path.of(args[0]), log);
            DynamicAssets.bundle(pkg.textures());
            BookScript script = BookScript.parse(pkg.text(), "libro");
            script.id = "libro";
            script.pictures = pkg.images();
            var numbers = script.numbers(true);
            var defs = script.edition(true).stream().map(d -> script.sample(d, "100")).toList();
            long before = 0, after = 0, drawNs = 0, filmNs = 0, chars0 = 0, chars1 = 0;
            int n = 0, moves = 0, ticks = 0;
            Random rnd = new Random(7);
            for (var def : defs) {
                BookComponents.Page page = draw(script, glyphs, def, numbers, 0);
                Film film = Film.of(page.build(), page.sheet().reels());
                boolean says = animated(script, glyphs, def, numbers);
                if (film.animated() != says) {
                    System.out.println("  " + Path.of(args[a]).getFileName() + " " + def.id() + ": animada=" + says + " pero la película dice " + film.animated());
                    bad++;
                }
                compare: for (int i = 0; i < 90; i++) {
                    int t = i < 45 ? i : rnd.nextInt(1650 * 1000);
                    if (!film.animated() && i > 0) break;
                    int at = film.animated() ? t : 0;
                    long t0 = System.nanoTime();
                    Component whole = draw(script, glyphs, def, numbers, at).build();
                    long t1 = System.nanoTime();
                    Component moved = film.at(film.texts(at));
                    long t2 = System.nanoTime();
                    if (i >= 10) {
                        drawNs += t1 - t0;
                        filmNs += t2 - t1;
                        n++;
                    }
                    compared++;
                    if (i < 45 && film.animated()) {
                        ticks++;
                        if (film.moved(film.texts(t), film.texts(t + 1))) moves++;
                    }
                    List<String> x = seen(whole), y = seen(moved);
                    if (!x.equals(y)) {
                        bad++;
                        int k = 0;
                        while (k < x.size() && k < y.size() && x.get(k).equals(y.get(k))) k++;
                        System.out.println("  " + Path.of(args[a]).getFileName() + " " + def.id() + " tick " + at + " pieza " + k + "\n    antes " + (k < x.size() ? x.get(k) : "-") + "\n    ahora " + (k < y.size() ? y.get(k) : "-"));
                        break compare;
                    }
                    if (i == 0) {
                        chars0 += GsonComponentSerializer.gson().serialize(whole).length();
                        chars1 += GsonComponentSerializer.gson().serialize(moved).length();
                        before += count(whole);
                        after += count(moved);
                    }
                }
                if (film.animated()) pages++;
            }
            System.out.printf("%-28s dibujar %5.0f us, mover %4.1f us | piezas %d -> %d | texto %d -> %d KB | cambia en %d de %d ticks%n",
                    Path.of(args[a]).getFileName(), n == 0 ? 0 : drawNs / 1e3 / n, n == 0 ? 0 : filmNs / 1e3 / n, before, after, chars0 / 1024, chars1 / 1024, moves, ticks);
        }
        System.out.println("Paginas animadas: " + pages + ", comparaciones: " + compared + ", distintas: " + bad);
        if (bad > 0) System.exit(1);
    }

    private static BookComponents.Page draw(BookScript s, ImageGlyphManager g, BookScript.PageDef def, java.util.Map<String, Integer> numbers, int tick) {
        return s.render(def, new BookScript.Ctx(BookComponents.dialogEdition(g), new HashMap<>(s.vars), tick, BookScript.COMMANDS, numbers), 1);
    }

    private static boolean animated(BookScript s, ImageGlyphManager g, BookScript.PageDef def, java.util.Map<String, Integer> numbers) {
        BookScript.Ctx ctx = new BookScript.Ctx(BookComponents.dialogEdition(g), new HashMap<>(s.vars), 0, BookScript.COMMANDS, numbers);
        s.render(def, ctx, 1);
        return ctx.animated;
    }

    private static int count(Component c) {
        int n = 1;
        for (Component k : c.children()) n += count(k);
        return n;
    }

    /** What the player sees: every character with its final style; runs of plain space as one width. */
    private static List<String> seen(Component c) {
        List<String> out = new ArrayList<>();
        walk(c, Style.empty(), out);
        List<String> joined = new ArrayList<>();
        int px = 0;
        for (String s : out) {
            if (s.startsWith("sp ")) {
                px += Integer.parseInt(s.substring(3));
                continue;
            }
            if (px != 0) joined.add("sp " + px);
            px = 0;
            joined.add(s);
        }
        if (px != 0) joined.add("sp " + px);
        return joined;
    }

    private static void walk(Component c, Style above, List<String> out) {
        Style s = above.merge(c.style());
        if (c instanceof TextComponent t && !t.content().isEmpty()) {
            boolean space = ImageGlyphManager.FONT_SPACE.equals(s.font());
            HoverEvent<?> h = s.hoverEvent();
            StringBuilder look = new StringBuilder().append(s.font()).append(' ').append(space ? "" : s.color()).append(' ').append(s.clickEvent()).append(' ')
                    .append(h == null ? "" : h.value() instanceof Component tip ? seen(tip) : h.value());
            if (!space) for (TextDecoration d : TextDecoration.values()) if (s.hasDecoration(d)) look.append(' ').append(d);
            t.content().codePoints().forEach(cp -> {
                if (space && s.clickEvent() == null && h == null) out.add("sp " + (cp < 0xF821 ? -(1 << cp - 0xF801) : 1 << cp - 0xF821));
                else out.add(Integer.toHexString(cp) + " " + look);
            });
        } else if (!(c instanceof TextComponent)) out.add(c.getClass().getSimpleName() + c.style());
        for (Component k : c.children()) walk(k, s, out);
    }
}
