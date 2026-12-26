package dev.bookui;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Something drawn once whose animated pictures can be moved to any tick: only the characters of those pictures change,
 * so a frame costs a handful of objects instead of drawing the page again. Immutable: any thread may ask for frames.
 */
public final class Film {

    /** An animated picture: its text at a given tick. */
    public record Reel(Key font, IntFunction<String> at) {
        /** How a picture drawn at tick 0 is found again inside the page. */
        String key() {
            return key(font, at.apply(0));
        }

        static String key(Key font, String text) {
            return font.asString() + '|' + text;
        }
    }

    /** A component on the way to an animated picture: which one it is (or -1), and its children that lead to more. */
    private record Node(Component drawn, int reel, int[] at, Node[] kids, Node hover) {
    }

    private final Component base;
    private final Node root;
    private final List<Reel> reels = new ArrayList<>();
    private final List<Boolean> visible = new ArrayList<>();

    private Film(Component drawn, Map<String, Reel> known) {
        base = compact(drawn, known);
        root = known.isEmpty() ? null : find(base, null, known, true);
    }

    /** @param drawn what was drawn at tick 0; known = the animated pictures it may contain, by {@link Reel#key} */
    public static Film of(Component drawn, Map<String, Reel> known) {
        return new Film(drawn, known);
    }

    /** False when nothing moves on the page itself (a picture that only moves inside a tooltip does not count). */
    public boolean animated() {
        return visible.contains(true);
    }

    /** What every animated picture shows at this tick: two ticks with the same answer look the same. */
    public String[] texts(int tick) {
        String[] out = new String[reels.size()];
        for (int i = 0; i < out.length; i++) out[i] = reels.get(i).at().apply(tick);
        return out;
    }

    /** True when a picture on the page (not in a tooltip) differs. */
    public boolean moved(String[] a, String[] b) {
        for (int i = 0; i < a.length; i++) if (visible.get(i) && !a[i].equals(b[i])) return true;
        return false;
    }

    public Component at(String[] texts) {
        return root == null ? base : move(root, texts);
    }

    private static Component move(Node n, String[] texts) {
        Component c = n.drawn;
        if (n.reel >= 0) c = ((TextComponent) c).content(texts[n.reel]);
        if (n.at.length > 0) {
            List<Component> kids = new ArrayList<>(c.children());
            for (int i = 0; i < n.at.length; i++) kids.set(n.at[i], move(n.kids[i], texts));
            c = c.children(kids);
        }
        if (n.hover != null) c = c.hoverEvent(HoverEvent.showText(move(n.hover, texts)));
        return c;
    }

    private Node find(Component c, Key inherited, Map<String, Reel> known, boolean onPage) {
        Key font = c.font() != null ? c.font() : inherited;
        int reel = -1;
        if (font != null && c instanceof TextComponent t && !t.content().isEmpty()) {
            Reel r = known.get(Reel.key(font, t.content()));
            if (r != null) {
                reel = reels.indexOf(r);
                if (reel < 0) {
                    reel = reels.size();
                    reels.add(r);
                    visible.add(false);
                }
                if (onPage) visible.set(reel, true);
            }
        }
        List<Node> kids = new ArrayList<>();
        int[] at = new int[c.children().size()];
        int n = 0;
        for (int i = 0; i < at.length; i++) {
            Node k = find(c.children().get(i), font, known, onPage);
            if (k == null) continue;
            kids.add(k);
            at[n++] = i;
        }
        Node hover = c.hoverEvent() != null && c.hoverEvent().value() instanceof Component tip ? find(tip, null, known, false) : null;
        return reel < 0 && n == 0 && hover == null ? null : new Node(c, reel, Arrays.copyOf(at, n), kids.toArray(Node[]::new), hover);
    }

    // ------------------------------------------------------------------ fewer pieces, same look

    /**
     * The same text in fewer pieces: wrappers that add nothing disappear, neighbours with the same style become one, runs
     * of plain spaces are added up, and "not bold" goes where nothing above is bold. Less to send and less for the client
     * to read in every frame.
     */
    static Component compact(Component c, Map<String, Reel> known) {
        return compact(c, Style.empty(), known);
    }

    private static Component compact(Component c, Style above, Map<String, Reel> known) {
        Style style = c.style();
        for (var d : TextDecoration.values()) {
            if (style.decoration(d) == TextDecoration.State.FALSE && above.decoration(d) != TextDecoration.State.TRUE) {
                style = style.decoration(d, TextDecoration.State.NOT_SET);
            }
        }
        if (style.hoverEvent() != null && style.hoverEvent().value() instanceof Component tip) {
            style = style.hoverEvent(HoverEvent.showText(compact(tip, Style.empty(), known)));
        }
        Style here = above.merge(style);
        List<Component> kids = new ArrayList<>();
        for (Component k : c.children()) add(kids, compact(k, here, known), known);
        return c.style(style).children(kids);
    }

    private static void add(List<Component> out, Component c, Map<String, Reel> known) {
        if (c instanceof TextComponent t) {
            if (t.content().isEmpty()) {
                if (t.children().isEmpty()) return;
                if (t.style().isEmpty()) {
                    for (Component k : t.children()) add(out, k, known);
                    return;
                }
            }
            if (t.children().isEmpty() && !out.isEmpty() && out.getLast() instanceof TextComponent last && last.children().isEmpty()
                    && last.style().equals(t.style()) && !moves(last, known) && !moves(t, known)) {
                String joined = last.content() + t.content();
                Integer px = t.clickEvent() == null && t.hoverEvent() == null && ImageGlyphManager.FONT_SPACE.equals(t.font()) ? spaces(joined) : null;
                out.removeLast();
                if (px == null) out.add(last.content(joined));
                else if (px != 0) out.add(last.content(BookComponents.spaceText(px)));
                return;
            }
        }
        out.add(c);
    }

    private static boolean moves(TextComponent t, Map<String, Reel> known) {
        return t.font() != null && known.containsKey(Reel.key(t.font(), t.content()));
    }

    /** Total width of a run of the space font (U+F801.. = -1, -2, -4...; U+F821.. = +1, +2, +4...), or null. */
    private static Integer spaces(String s) {
        int px = 0;
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i);
            if (c >= 0xF801 && c <= 0xF808) px -= 1 << c - 0xF801;
            else if (c >= 0xF821 && c <= 0xF828) px += 1 << c - 0xF821;
            else return null;
        }
        return px;
    }
}
