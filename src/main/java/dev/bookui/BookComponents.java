package dev.bookui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Low-level building blocks: pixel widths, pixel-exact spacing, lines and pages.
 *
 * <p>Book page geometry (vanilla client, BookViewScreen): 114 px wide, 14 lines of 9 px.
 * Anything wider wraps, anything below line 14 is not drawn.
 */
public final class BookComponents {
    /** Bars of the game, in the order of the bookui:bars font: the boss bar's colours and the experience bar. */
    static final List<String> BAR_SPRITES = List.of("purple", "pink", "blue", "red", "green", "yellow", "white", "exp");
    static final int BAR_MAX = 182;
    /** [frame]: the game's advancement frames, in the order of the bookui:frames font, and the icon each size takes. */
    static final List<String> FRAME_SHAPES = List.of("cuadrado", "redondo", "puntas");
    static final int[] FRAME_SIZES = {18, 26, 36, 52}, FRAME_ICONS = {8, 16, 24, 32};
    /** Last painted column of each shape, of 26: the client trims what is empty on the right. */
    private static final int[] FRAME_RIGHT = {25, 24, 26};


    public static final int PAGE_WIDTH = 114;
    public static final int PAGE_LINES = 14;

    // ---- palette (dark tones read well on the parchment background) ----
    public static final TextColor INK = TextColor.color(0x2B2B2B);
    public static final TextColor MUTED = TextColor.color(0x6B6B6B);
    public static final TextColor TITLE = TextColor.color(0x5B2C06);
    public static final TextColor ACCENT = TextColor.color(0xB5651D);
    public static final TextColor LINK = TextColor.color(0x1565C0);
    public static final TextColor UNDISCOVERED = TextColor.color(0x9A9A9A);
    public static final TextColor DEMO = TextColor.color(0xC2185B);
    public static final TextColor OK = TextColor.color(0x2E7D32);
    public static final TextColor BAD = TextColor.color(0xC62828);
    public static final TextColor WARN = TextColor.color(0xE65100);
    /** Framed boxes and tables (font bookui:box). */
    public static final TextColor TABLE_BORDER = TextColor.color(0x5A3A1E), TABLE_HEAD = TextColor.color(0x3B2A1E),
            TABLE_LIGHT = TextColor.color(0xF1E6C8), TABLE_MID = TextColor.color(0xE2D0A6),
            TAB_IDLE = TextColor.color(0xD6C29A);

    private final ImageGlyphManager glyphs;
    private final List<String> warnings = new ArrayList<>();

    /**
     * Measured width of every built line (component -> px). The book screen does not need it, but the Dialog view
     * does: dialog text is centred line by line, so it pads each line to the same width to keep the page aligned.
     */
    public static final net.kyori.adventure.key.Key FONT_BOX = net.kyori.adventure.key.Key.key("bookui", "box");

    // ============================================================ real skins (client texture, assembled)

    /** Px per texel of the skin fonts (tools/GenerateAssets.java, Skins.S). */
    public static final int SKIN_SCALE = 3;
    private static final java.util.Map<String, List<String>> SKIN_ROWS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Rows of a skin render (one string per texel row), from /skins/<name>.txt in the plugin jar. */
    public static List<String> skinRows(String name) {
        return SKIN_ROWS.computeIfAbsent(name, n -> {
            try (var in = BookComponents.class.getResourceAsStream("/skins/" + n + ".txt")) {
                if (in == null) return List.of();
                List<String> rows = new ArrayList<>();
                for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                    if (!l.isEmpty() && !l.startsWith("#")) rows.add(l);
                }
                return rows;
            } catch (java.io.IOException e) {
                return List.of();
            }
        });
    }

    /** A 3D model render: frames (one string each) plus width/height in px, from /skins/<name>.frames. */
    public record Model(int width, int height, List<String> frames) {
    }

    private static final java.util.Map<String, Model> MODELS = new java.util.concurrent.ConcurrentHashMap<>();

    public static Model model(String name) {
        return MODELS.computeIfAbsent(name, n -> {
            try (var in = BookComponents.class.getResourceAsStream("/skins/" + n + ".frames")) {
                if (in == null) return new Model(0, 0, List.of());
                String[] lines = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n");
                String[] head = lines[0].substring(2).split(" ");
                List<String> frames = new ArrayList<>();
                for (int i = 1; i < lines.length; i++) if (!lines[i].isEmpty()) frames.add(lines[i]);
                return new Model(Integer.parseInt(head[0]), Integer.parseInt(head[1]), frames);
            } catch (java.io.IOException | RuntimeException e) {
                return new Model(0, 0, List.of());
            }
        });
    }

    /** Width in px of a skin render (every row has the same advance). */
    /** GUI px per texel of a skin render: 3, or 1 for the "_mini" variants. */
    public static int skinScale(String name) {
        return name.endsWith("_mini") ? 1 : SKIN_SCALE;
    }

    public static int skinWidth(String name) {
        List<String> rows = skinRows(name);
        return rows.isEmpty() ? 0 : (int) rows.get(0).codePoints().filter(c -> c != 0xF000).count() * skinScale(name);
    }

    /** Height in px of a skin render; it hangs from the line, starting 7 - SKIN_SCALE px below its top. */
    public static int skinHeight(String name) {
        return skinRows(name).size() * skinScale(name);
    }

    // STRONG map on purpose. A WeakHashMap keyed by value-equal components lost entries: put() keeps the FIRST key
    // object, and once that (e.g. one render's rewritten line) was collected, the width of a live, equal line vanished
    // -> rows padded as if 0 px wide -> misaligned tables and pages "pushed" sideways in the Dialog. Lines are
    // deterministic, so the map stays small.
    // ------------------------------------------------------------------ pictures and big titles

    public static final net.kyori.adventure.key.Key FONT_PICS = net.kyori.adventure.key.Key.key("bookui", "pics"),
            FONT_BIG = net.kyori.adventure.key.Key.key("bookui", "big"),
            FONT_GLINT = net.kyori.adventure.key.Key.key("bookui", "glint"),
            FONT_GLINT_SLOT = net.kyori.adventure.key.Key.key("bookui", "glint_slot");
    /** Enchanted items (name + "*"): name -> {first codepoint, frames, advance at 16 px}. Fonts bookui:glint*. */
    private static final java.util.Map<String, int[]> GLINTS = new java.util.HashMap<>();
    /** name -> {codepoint, advance, height} (font bookui:pics, client textures). */
    private static final java.util.Map<String, int[]> PICS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Integer> BIG_WIDTHS = new java.util.HashMap<>();

    static {
        readTable("/pics.txt", t -> {
            PICS.put(t[0], new int[]{Integer.parseInt(t[1], 16), Integer.parseInt(t[2]), Integer.parseInt(t[3])});
            if (t.length > 4) DynamicAssets.alias(t[0], t[4]);
        });
        readTable("/glints.txt", t -> GLINTS.put(t[0], new int[]{Integer.parseInt(t[1], 16), Integer.parseInt(t[2]), Integer.parseInt(t[3])}));
        readTable("/bigwidths.txt", t -> BIG_WIDTHS.put(Integer.parseInt(t[0], 16), Integer.parseInt(t[1])));
    }

    private static void readTable(String res, java.util.function.Consumer<String[]> row) {
        try (var in = BookComponents.class.getResourceAsStream(res)) {
            if (in == null) return;
            for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                row.accept(l.trim().split(" "));
            }
        } catch (java.io.IOException ignored) {
        }
    }

    /**
     * Glyph of a picture: bundled pictures (pics.txt), bundled glints (glints.txt), then anything generated for this
     * book ({@link DynamicAssets}: any game texture, any size, the glint of any item).
     */
    public static DynamicAssets.Ref picRef(String name, boolean slot) {
        int[] p = PICS.get(name);
        // in an inventory slot the picture sits on the slot's lower line: a book picture of a game item would be a line
        // too low, so the game texture generated for slots is used when there is one
        if (slot && p != null) {
            DynamicAssets.Ref d = DynamicAssets.ref(name, true);
            if (d != null) return d;
        }
        if (p != null) return new DynamicAssets.Ref(FONT_PICS, p[0], p[1], p[2], 1);
        if (name.endsWith("*") && GLINTS.containsKey(name.substring(0, name.length() - 1))) {
            int[] g = GLINTS.get(name.substring(0, name.length() - 1));
            return new DynamicAssets.Ref(slot ? FONT_GLINT_SLOT : FONT_GLINT, g[0], g[2], 16, g[1]);
        }
        return DynamicAssets.ref(name, slot);
    }

    /** The name of a picture at another height ("totem" + "24" -> "totem@24"), or null when there is none. */
    public static String sizedPic(String name, String size) {
        int s;
        try {
            s = Integer.parseInt(size);
        } catch (NumberFormatException e) {
            return null;
        }
        if (!DynamicAssets.validSize(name, s)) return null;
        int[] p = PICS.get(name);
        if (p != null && p[2] == s) return name;
        if (PICS.containsKey(name + "@" + s)) return name + "@" + s;
        return picRef(name + "@" + s, false) != null ? name + "@" + s : null;
    }

    public static boolean hasPic(String name) {
        return picRef(name, false) != null;
    }

    public static int picWidth(String name) {
        DynamicAssets.Ref r = picRef(name, false);
        return r == null ? 0 : r.advance();
    }

    public static int picHeight(String name) {
        DynamicAssets.Ref r = picRef(name, false);
        return r == null ? 0 : r.height();
    }

    /** An animated picture: "name*" (the item with its enchantment glint), a GIF, or "name~" (animated texture). */
    public static boolean isAnimated(String name) {
        DynamicAssets.Ref r = picRef(name, false);
        return r != null && r.animated();
    }

    /** [img=name anim | still] -> the name with its modifier: the texture's animation, or a GIF's first frame. */
    public static String variant(String name, java.util.Map<String, String> a) {
        if (name == null || name.isEmpty() || "*~!".indexOf(name.charAt(name.length() - 1)) >= 0) return name;
        return a.containsKey("still") && name.startsWith(DynamicAssets.OWN) ? name + "!"
                : a.containsKey("anim") && !name.startsWith(DynamicAssets.OWN) ? name + "~" : name;
    }

    /**
     * Glint frame for "now": the game moves the glint with real time (Util.getMillis), so the frame is taken from the
     * clock at 20 fps, not from a per-viewer counter: every viewer sees the same phase, as in-game.
     */
    public static int glintFrame() {
        return (int) ((System.currentTimeMillis() / 50) % (1650 * 1000));   // GIFs use it too: a long loop
    }

    public static int picLines(String name) {
        return Math.max(1, (picHeight(name) + 8) / 9);
    }

    /** Width of a title in the big font (letters 2x); -1 if a character is not in it. */
    public static int bigWidth(String s) {
        int w = 0;
        for (int cp : s.codePoints().toArray()) {
            Integer a = BIG_WIDTHS.get(cp);
            if (a == null) return -1;
            w += a;
        }
        return w;
    }

    /**
     * Greedy word wrap to maxW px (exact widths); words longer than a line are kept whole (the layout check warns).
     */
    public static List<String> wrap(String text, int maxW, boolean bold) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            String next = cur.isEmpty() ? word : cur + " " + word;
            if (!cur.isEmpty() && width(next, bold) > maxW) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(next);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        return out;
    }

    /** A drawn page, line by line, with the width of each line and the animated pictures it may contain. */
    /** search: id of the page when it has a [search], or null. */
    public record Sheet(List<Component> lines, List<Integer> widths, java.util.Map<String, Film.Reel> reels, String search) {
    }

    /** Animated pictures drawn so far, by {@link Film.Reel#key}. */
    private final java.util.Map<String, Film.Reel> reels = new java.util.HashMap<>();

    /** Every animated picture is drawn through here, so {@link Film} can find it and move it. */
    String moving(DynamicAssets.Ref r, int tick) {
        if (r.animated()) moving(new Film.Reel(r.font(), t -> new String(Character.toChars(r.at(t)))));
        return new String(Character.toChars(r.at(tick)));
    }

    private void moving(Film.Reel r) {
        reels.putIfAbsent(r.key(), r);
    }

    /** Tooltips have a dark background: the dark page colours become unreadable there (user report: &8 vs &7). */
    private static final java.util.Map<TextColor, TextColor> TOOLTIP = java.util.Map.of(
            INK, TextColor.color(0xE6E6E6),
            MUTED, TextColor.color(0xAAAAAA),          // &7
            TITLE, TextColor.color(0xE0A060),
            LINK, TextColor.color(0x6FB4FF),
            UNDISCOVERED, TextColor.color(0x8C8C8C));

    static Component tooltipColors(Component c) {
        Component out = c;
        TextColor col = c.color();
        if (col != null && TOOLTIP.containsKey(col)) out = out.color(TOOLTIP.get(col));
        if (!c.children().isEmpty()) {
            List<Component> kids = new ArrayList<>();
            for (Component k : c.children()) kids.add(tooltipColors(k));
            out = out.children(kids);
        }
        return out;
    }

    /** Neighbours with the same tooltip (icon, gap, name) share one copy of it: a written book may not pass 32767 characters. */
    static List<Component> sharedHovers(List<Component> parts) {
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            var h = parts.get(i).hoverEvent();
            int last = i;
            if (h != null) for (int j = i + 1; j < parts.size(); j++) {
                if (h.equals(parts.get(j).hoverEvent())) last = j;
                else if (parts.get(j).hoverEvent() != null || !ImageGlyphManager.FONT_SPACE.equals(parts.get(j).font())) break;
            }
            if (last == i) {
                out.add(parts.get(i));
                continue;
            }
            List<Component> kids = new ArrayList<>();
            for (Component k : parts.subList(i, last + 1)) kids.add(k.hoverEvent(null));
            out.add(Component.empty().hoverEvent(h).children(kids));
            i = last;
        }
        return out;
    }

    /** Recolours every show_text tooltip of a built line, wherever it was attached. */
    static Component fixHovers(Component c) {
        Component out = c;
        HoverEvent<?> h = c.hoverEvent();
        if (h != null && h.action() == HoverEvent.Action.SHOW_TEXT) {
            out = out.hoverEvent(HoverEvent.showText(tooltipColors((Component) h.value())));
        }
        if (!c.children().isEmpty()) {
            List<Component> kids = new ArrayList<>();
            for (Component k : c.children()) kids.add(fixHovers(k));
            out = out.children(kids);
        }
        return out;
    }

    /** Dialog edition (double page view): pages of its own, wider and taller than a book page. */
    public static final int DIALOG_PAGE_WIDTH = 128, DIALOG_PAGE_LINES = 19;

    private final int pageWidth, pageLines;

    /** Book edition: vanilla book page (114 px x 14 lines). */
    public BookComponents(ImageGlyphManager glyphs) {
        this(glyphs, PAGE_WIDTH, PAGE_LINES);
    }

    public BookComponents(ImageGlyphManager glyphs, int pageWidth, int pageLines) {
        this.glyphs = glyphs;
        this.pageWidth = pageWidth;
        this.pageLines = pageLines;
    }

    public static BookComponents dialogEdition(ImageGlyphManager glyphs) {
        return new BookComponents(glyphs, DIALOG_PAGE_WIDTH, DIALOG_PAGE_LINES);
    }

    public int pageWidth() {
        return pageWidth;
    }

    public int pageLines() {
        return pageLines;
    }

    /** True for the Dialog edition: pages may carry extra information. */
    public boolean wide() {
        return pageWidth > PAGE_WIDTH;
    }

    public ImageGlyphManager glyphs() {
        return glyphs;
    }

    public List<String> warnings() {
        return warnings;
    }

    // =================================================================== widths

    /**
     * Advance (px) of a character in the vanilla default font (ascii.png + accented.png), WITHOUT the
     * "Force Unicode Font" option. Bold adds 1 px per glyph. Unknown characters are assumed to be 6 px.
     */
    /** Exact advances of the client's default font (src/main/resources/charwidths.txt, generated from the client). */
    private static final java.util.Map<Integer, Integer> CHAR_WIDTHS = loadCharWidths();

    private static java.util.Map<Integer, Integer> loadCharWidths() {
        java.util.Map<Integer, Integer> m = new java.util.HashMap<>();
        try (var in = BookComponents.class.getResourceAsStream("/charwidths.txt")) {
            if (in == null) return m;
            for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] kv = l.trim().split(" ");
                m.put(Integer.parseInt(kv[0], 16), Integer.parseInt(kv[1]));
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // fall back to the approximate table below
        }
        return m;
    }

    public static int charWidth(int c) {
        Integer exact = CHAR_WIDTHS.get(c);
        if (exact != null) return exact;
        return switch (c) {
            case ' ' -> 4;
            case '!', '\'', ',', '.', ':', ';', '|', 'i', '·' -> 2;
            case '`', 'l', 'í', 'ì', 'ï' -> 3;
            case '"', 'I', '[', ']', 't', '\u00CD' -> 4;
            case '(', ')', '*', '<', '>', '{', '}', 'f', 'k' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
    }

    public static int width(String s, boolean bold) {
        int w = 0;
        for (int cp : s.codePoints().toArray()) {
            if (cp == '\n') continue;
            w += charWidth(cp) + (bold ? 1 : 0);
        }
        return w;
    }

    // =================================================================== spacing

    /**
     * Pixel-exact horizontal offset using the "space" font provider (bookui:space).
     * U+F801..F808 = -1,-2,-4..-128 px ; U+F821..F828 = +1,+2,+4..+128 px.
     */
    /** px pixels (negative = backwards) in the characters of the space font. */
    public static String spaceText(int px) {
        StringBuilder sb = new StringBuilder();
        int base = px < 0 ? 0xF801 : 0xF821, v = Math.abs(px);
        for (int bit = 7; bit >= 0; bit--) {
            while (v >= (1 << bit)) {
                sb.append((char) (base + bit));
                v -= (1 << bit);
            }
        }
        return sb.toString();
    }

    public Component space(int px) {
        if (px == 0) return Component.empty();
        return Component.text(spaceText(px))
                .font(ImageGlyphManager.FONT_SPACE)
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.UNDERLINED, false)
                .decoration(TextDecoration.STRIKETHROUGH, false);
    }

    // =================================================================== text helpers

    public static Component text(String s, TextColor color, TextDecoration... decorations) {
        Style.Builder style = Style.style().color(color);
        for (TextDecoration d : TextDecoration.values()) style.decoration(d, false);
        for (TextDecoration d : decorations) style.decoration(d, true);
        return Component.text(s, style.build());
    }

    /**
     * Glyph followed by text. NOT glyph.append(text): children inherit the parent's font, so the text would be
     * rendered with bookui:img and show up as boxes.
     */
    public static Component glyphThen(Component glyph, Component rest) {
        return Component.empty().append(glyph).append(rest);
    }

    public static Component hoverLines(Component... lines) {
        return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines);
    }

    /** Per-character RGB gradient (no MiniMessage, plain Adventure). */
    public static Component gradient(String s, int from, int to, TextDecoration... decorations) {
        int[] cps = s.codePoints().toArray();
        Component out = Component.empty();
        for (int i = 0; i < cps.length; i++) {
            float t = cps.length == 1 ? 0 : (float) i / (cps.length - 1);
            int r = (int) (((from >> 16) & 255) + t * (((to >> 16) & 255) - ((from >> 16) & 255)));
            int g = (int) (((from >> 8) & 255) + t * (((to >> 8) & 255) - ((from >> 8) & 255)));
            int b = (int) ((from & 255) + t * ((to & 255) - (from & 255)));
            out = out.append(text(new String(Character.toChars(cps[i])), TextColor.color(r, g, b), decorations));
        }
        return out;
    }

    /** False when the game does not know them, whatever the Adventure of the jar says. */
    static boolean sprites = true;

    /**
     * Tries to build a 1.21.9+ "object" text component that shows a sprite from a texture atlas.
     * Built from JSON on purpose: compiling against the 1.20.6 API keeps the plugin loadable on old servers,
     * and on servers whose Adventure does not know the type, deserialization fails -> empty Optional.
     */
    public static Optional<Component> atlasSprite(String atlas, String sprite) {
        if (!sprites) return Optional.empty();
        String json = "{\"type\":\"object\",\"object\":\"atlas\",\"atlas\":\"" + atlas + "\",\"sprite\":\"" + sprite + "\"}";
        try {
            Component c = GsonComponentSerializer.gson().deserialize(json);
            if (c instanceof net.kyori.adventure.text.TextComponent) return Optional.empty();
            return Optional.of(c);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Markdown table rows as lines (see Page#table), total px wide. */
    public List<Line> tableLines(int total, String name, String... md) {
        List<Line> out = new ArrayList<>();
        List<String[]> rows = new ArrayList<>();
        char[] align = null;
        for (String r : md) {
            String t = r.trim();
            if (t.startsWith("|")) t = t.substring(1);
            if (t.endsWith("|")) t = t.substring(0, t.length() - 1);
            String[] cells = t.split("\\|", -1);
            for (int i = 0; i < cells.length; i++) cells[i] = cells[i].trim();
            if (cells.length > 0 && cells[0].matches(":?-+:?")) {
                align = new char[cells.length];
                for (int i = 0; i < cells.length; i++) {
                    boolean l = cells[i].startsWith(":"), rr = cells[i].endsWith(":");
                    align[i] = l && rr ? 'c' : rr ? 'r' : 'l';
                }
            } else {
                rows.add(cells);
            }
        }
        int cols = rows.get(0).length;
        int[] w = new int[cols];
        for (int ri = 0; ri < rows.size(); ri++) {
            for (int i = 0; i < cols && i < rows.get(ri).length; i++) {
                w[i] = Math.max(w[i], tableCellWidth(rows.get(ri)[i], ri == 0) + 8);
            }
        }
        int used = 0;
        for (int i = 0; i < cols - 1; i++) used += w[i];
        if (used + w[cols - 1] > total) {
            warnings.add(name + " table is wider than the page (" + (used + w[cols - 1]) + " > " + total + " px)");
        }
        w[cols - 1] = total - used;
        for (int ri = 0; ri < rows.size(); ri++) {
            boolean head = ri == 0;
            TextColor fill = head ? TABLE_HEAD : (ri % 2 == 1 ? TABLE_LIGHT : TABLE_MID);
            Line l = line();
            int x0 = 0;
            for (int i = 0; i < cols; i++) {
                l.to(x0).cell(w[i] + (i < cols - 1 ? 1 : 0), fill, TABLE_BORDER);
                String txt = i < rows.get(ri).length ? rows.get(ri)[i] : "";
                int tw = tableCellWidth(txt, head);
                char a = align != null && i < align.length ? align[i] : 'l';
                // 3 px of air between the border and the ink on both sides (text width includes 1 px trailing gap)
                int tx = a == 'c' ? x0 + 1 + (w[i] - tw) / 2 : a == 'r' ? x0 + w[i] - 3 - tw : x0 + 4;
                l.to(tx);
                if (txt.equals(":si:")) l.g("icon_check");
                else if (txt.equals(":no:")) l.g("icon_cross");
                else if (head) l.t(txt, NamedTextColor.WHITE, TextDecoration.BOLD);
                else l.t(txt, INK);
                x0 += w[i];
            }
            out.add(l.to(total));
        }
        return out;
    }


    private int tableCellWidth(String txt, boolean head) {
        if (txt.equals(":si:")) return glyphs.advance("icon_check");
        if (txt.equals(":no:")) return glyphs.advance("icon_cross");
        return BookComponents.width(txt, head);
    }

    // =================================================================== Line / Page

    public Line line() {
        return new Line();
    }

    public Page page(String name) {
        return new Page(name);
    }

    /** One visual line. Tracks its own pixel width so we can pad, right-align and centre. */
    public final class Line {
        private final List<Component> parts = new ArrayList<>();
        private final List<String> issues = new ArrayList<>();
        private int x;

        public int width() {
            return x;
        }

        /** Plain styled text. */
        public Line t(String s, TextColor color, TextDecoration... deco) {
            boolean bold = List.of(deco).contains(TextDecoration.BOLD);
            parts.add(text(s, color, deco));
            x += BookComponents.width(s, bold);
            return this;
        }

        /** Any component; caller tells us its plain text and boldness for measuring. */
        public Line c(Component component, String plain, boolean bold) {
            parts.add(component);
            x += BookComponents.width(plain, bold);
            return this;
        }

        /** Any component with an explicitly known advance (glyphs with extra styling, 1.21.9 objects...). */
        public Line raw(Component component, int px) {
            parts.add(component);
            x += px;
            return this;
        }

        /** Text with click and/or hover. */
        public Line link(String s, TextColor color, ClickEvent click, Component hover, TextDecoration... deco) {
            Component comp = text(s, color, deco);
            if (click != null) comp = comp.clickEvent(click);
            if (hover != null) comp = comp.hoverEvent(HoverEvent.showText(hover));
            boolean bold = List.of(deco).contains(TextDecoration.BOLD);
            parts.add(comp);
            x += BookComponents.width(s, bold);
            return this;
        }

        public Line g(String glyph) {
            return g(glyph, NamedTextColor.WHITE, null, null);
        }

        public Line g(String glyph, TextColor tint) {
            return g(glyph, tint, null, null);
        }

        /** Glyph (image) with optional click/hover: images can be buttons too. */
        public Line g(String glyph, TextColor tint, ClickEvent click, Component hover) {
            Component comp = glyphs.component(glyph, tint);
            if (click != null) comp = comp.clickEvent(click);
            if (hover != null) comp = comp.hoverEvent(HoverEvent.showText(hover));
            parts.add(comp);
            x += glyphs.advance(glyph);
            return this;
        }

        // ---------------------------------------------------------- real boxes (font bookui:box)

        /** w px of box glyphs (power-of-two runs, each followed by -1 px to cancel the glyph spacing). Cursor returns. */
        private Line boxRun(int base, int w, TextColor color) {
            if (w <= 0) return this;
            // One component: each power-of-two glyph is followed by U+E450 (-1, the bitmap's extra pixel), then the
            // pen goes back w px with the box font's own negative spaces (U+E460+k). Decorations are not repeated:
            // line parts are siblings, nothing above them is bold or underlined.
            StringBuilder sb = new StringBuilder();
            for (int k = 7; k >= 0; k--) {
                if ((w & (1 << k)) != 0) sb.append((char) (base + k)).append('\uE450');
            }
            for (int k = 7; k >= 0; k--) {
                if ((w & (1 << k)) != 0) sb.append((char) (0xE460 + k));
            }
            parts.add(Component.text(sb.toString()).font(FONT_BOX).color(color));
            return this;
        }

        /** One box-font glyph of w px (its own +1 spacing cancelled), then back to the start. */
        private Line boxGlyph(char glyph, int w, TextColor color) {
            StringBuilder sb = new StringBuilder().append(glyph).append('\uE450');
            for (int k = 7; k >= 0; k--) if ((w & (1 << k)) != 0) sb.append((char) (0xE460 + k));
            parts.add(Component.text(sb.toString()).font(FONT_BOX).color(color));
            return this;
        }

        /** 3 px slider groove (rows 3-5). Cursor stays at the start. */
        public Line groove(int w, TextColor color) {
            return boxRun(0xE470, w, color);
        }

        /** 1 px line through the middle of the groove (row 4). Cursor stays at the start. */
        public Line core(int w, TextColor color) {
            return boxRun(0xE480, w, color);
        }

        /** 7 px brass slider handle (own colours), rows -1..8. Cursor stays at the start. */
        public Line knob() {
            return boxGlyph('\uE490', 7, NamedTextColor.WHITE);
        }

        /** 3 px wide vertical piece covering rows [top, top+h) of this line (0 <= top, top+h <= 9). Cursor stays. */
        public Line vbar(int top, int h, TextColor color) {
            if (h <= 0) return this;
            return boxGlyph((char) (0xE4A0 + top * 10 + h), 3, color);
        }

        /** Solid background, full line height (9 px) so stacked rows touch. Cursor stays at the start. */
        public Line fill(int w, TextColor color) {
            return boxRun(0xE400, w, color);
        }

        /** 1 px line on the TOP pixel row of this line. Cursor stays at the start. */
        public Line topRule(int w, TextColor color) {
            return boxRun(0xE500, w, color);
        }

        /** 1 px line on the bottom pixel row of this line: the top edge of whatever box starts on the next line. */
        public Line rule(int w, TextColor color) {
            return boxRun(0xE410, w, color);
        }

        /**
         * Tall framed cell for tabs/buttons: reaches 4 px into the previous line (which must be empty from its 5th
         * pixel row down), so the label has 3 px of air above and 1 px below. Cursor stays at the start.
         */
        public Line tallCell(int w, TextColor fill, TextColor border) {
            boxRun(0xE420, w, fill);
            boxRun(0xE430, w, border);
            boxRun(0xE440, 1, border);
            sp(w - 1);
            boxRun(0xE440, 1, border);
            sp(1 - w);
            return rule(w, border);
        }

        /**
         * A mob drawn from the client's own entity texture (font bookui:skin_&lt;name&gt;): every row of texels is one
         * string, then the pen goes back to the start for the next row. The image hangs from this line; the caller
         * keeps the lines below it free ({@link #skinHeight}).
         */
        public Line skin(String name, Component hover) {
            List<String> rows = skinRows(name);
            int w = skinWidth(name);
            net.kyori.adventure.key.Key font = net.kyori.adventure.key.Key.key("bookui", "skin_" + name);
            List<Component> kids = new ArrayList<>();
            for (String row : rows) {
                kids.add(Component.text(row).font(font));
                kids.add(space(-w));
            }
            kids.add(space(w));
            Component c = Component.text().color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.UNDERLINED, false)
                    .append(kids).build();
            if (hover != null) c = c.hoverEvent(HoverEvent.showText(hover));
            parts.add(c);
            x += w;
            return this;
        }

        /**
         * One frame of a 3D model render (font bookui:model_&lt;name&gt;): a single string that hangs from this line,
         * 4 px below its top. The caller keeps the lines below free (model(name).height()).
         */
        public Line model(String name, int frame, Component hover) {
            Model m = BookComponents.model(name);
            if (m.frames().isEmpty()) return this;
            if (frame < 0) {                 // -1 = animated: the page moves it
                moving(new Film.Reel(net.kyori.adventure.key.Key.key("bookui", "model_" + name), t -> m.frames().get(Math.floorMod(t, m.frames().size()))));
                frame = 0;
            }
            Component c = Component.text(m.frames().get(Math.floorMod(frame, m.frames().size())))
                    .font(net.kyori.adventure.key.Key.key("bookui", "model_" + name)).color(NamedTextColor.WHITE)
                    .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false)
                    .decoration(TextDecoration.UNDERLINED, false);
            if (hover != null) c = c.hoverEvent(HoverEvent.showText(hover));
            parts.add(c);
            x += m.width();
            return this;
        }

        /** Only the 1 px left and right borders of a w px box. Cursor stays at the start. */
        public Line sides(int w, TextColor border) {
            boxRun(0xE400, 1, border);
            sp(w - 1);
            boxRun(0xE400, 1, border);
            return sp(1 - w);
        }

        /**
         * Framed table cell from the cursor: optional fill, 1 px left/right borders and bottom border. The top border is
         * the previous line's {@link #rule}. Cursor stays at the start, so the cell's text is written next.
         */
        public Line cell(int w, TextColor fill, TextColor border) {
            if (fill != null) fill(w, fill);
            boxRun(0xE400, 1, border);
            sp(w - 1);
            boxRun(0xE400, 1, border);
            sp(1 - w);
            return rule(w, border);
        }

        /** A picture from font bookui:pics, hanging from this line (top = line top). */
        public Line pic(String name, Component hover) {
            return pic(name, NamedTextColor.WHITE, hover);
        }

        /** Picture tinted by the text colour (texture x colour). */
        public Line pic(String name, TextColor tint, Component hover) {
            return pic(name, tint, hover, false, 0);
        }

        /**
         * Picture; "name*" is the item with its enchantment glint at the given frame (slot = drawn from the lower line
         * of an 18 px slot, like the slot pictures).
         */
        public Line pic(String name, TextColor tint, Component hover, boolean slot, int frame) {
            DynamicAssets.Ref r = picRef(name, slot);
            if (r == null) {
                issues.add("unknown picture '" + name + "'");
                return this;
            }
            Component c = Component.text(moving(r, frame))
                    .font(r.font()).color(r.glint() ? NamedTextColor.WHITE : tint)
                    .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false);
            if (hover != null) c = c.hoverEvent(HoverEvent.showText(hover));
            parts.add(c);
            x += r.advance();
            return this;
        }

        /**
         * An advancement frame with a picture centred in it. Always size+1 px wide, whatever the shape, so frames line up
         * and centre. The frame comes first: the pointer finds it (and its hover) over the whole width, icon included.
         */
        public Line frame(int shape, int k, boolean white, TextColor color, String icon, TextColor tint, int tick) {
            int size = FRAME_SIZES[k], off = (size - FRAME_ICONS[k]) / 2;
            raw(Component.text(String.valueOf((char) (0xE000 + shape * 8 + (white ? 4 : 0) + k)))
                    .font(net.kyori.adventure.key.Key.key("bookui", "frames")).color(color)
                    .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false),
                    (int) (0.5F + FRAME_RIGHT[shape] * ((float) size / 26)) + 1);
            int end = x + size + 1 - ((int) (0.5F + FRAME_RIGHT[shape] * ((float) size / 26)) + 1);
            DynamicAssets.Ref r = icon == null ? null : DynamicAssets.ref(icon, off);
            if (r != null) {
                sp(end - size - 1 + off - x);
                raw(Component.text(moving(r, tick)).font(r.font()).color(r.glint() ? NamedTextColor.WHITE : tint)
                        .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false), r.advance());
            }
            return sp(end - x);
        }

        /** Title in the big font (16 px letters): it also covers the next line, which must stay free of text. */
        public Line big(String s, TextColor color) {
            int w = bigWidth(s);
            if (w < 0) {
                issues.add("big font has no glyph for some character of '" + s + "'");
                w = 0;
            }
            parts.add(Component.text(s).font(FONT_BIG).color(color).decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            x += w;
            return this;
        }

        /** Invisible clickable area of w px (a positive space carries the click): buttons drawn with the box font. */
        public Line hit(int w, ClickEvent click, Component hover) {
            Component c = space(w);
            if (click != null) c = c.clickEvent(click);
            if (hover != null) c = c.hoverEvent(HoverEvent.showText(hover));
            parts.add(c);
            x += w;
            return this;
        }

        /**
         * Progress bar (not interactive) made only of the game's own font glyphs: the full block (8x8 px, advance 9),
         * the left half block (4 px) and the box-drawing bar (2 px at offset 3), overlapped with negative spaces so
         * there is no 1 px gap between them. No texture of ours. Bar: w px wide, 8 px tall (rows 0..7 of the line).
         * The track is drawn first over the whole width, the fill on top of it; label = " NN%" after the bar.
         * Needs w + 1 px of room: each glyph advances 1 px past its pixels before the -1 space pulls back.
         */
        public Line bar(int w, double pct, TextColor fill, TextColor track, TextColor label) {
            double p = Math.max(0, Math.min(1, pct));
            int fw = (int) Math.round(w * p);
            if (fw == 1) fw = 2;                        // no 1 px column 8 px tall in the vanilla font
            if (fw == w - 1) fw = w;
            if (track != null) {
                blocks(w, track);
                sp(-w);
            }
            blocks(fw, fill);
            sp(w - fw);
            if (label != null) {
                sp(3);
                t((int) Math.round(p * 100) + "%", label);
            }
            return this;
        }

        /**
         * The game's own boss bar or experience bar, w px wide: the sprite is cut, never stretched, and keeps its right
         * end. sprite = index in BAR_SPRITES. The fill is cut where the value says, like the game does. notches = number
         * of parts split by the boss bar's notches (0 or 1 = none). One single text: a few characters of bookui:bars.
         */
        public Line gameBar(int w, double pct, int sprite, TextColor track, TextColor fill, int notches) {
            w = Math.max(8, Math.min(BAR_MAX, w));
            double p = Math.max(0, Math.min(1, pct));
            int fw = p >= 1 ? w : p <= 0 ? 0 : Math.max(3, Math.min(w - 2, (int) Math.round(w * p)));
            StringBuilder s = new StringBuilder();
            strip(s, sprite * 2, 0, w - 2);
            strip(s, sprite * 2, BAR_MAX - 2, 2);
            raw(barText(s, track), w);
            if (fw > 0) {
                s = new StringBuilder();
                barSpace(s, -w);
                strip(s, sprite * 2 + 1, 0, fw == w ? w - 2 : fw);
                if (fw == w) strip(s, sprite * 2 + 1, BAR_MAX - 2, 2);
                barSpace(s, w - fw);
                raw(barText(s, fill), 0);
            }
            if (notches > 1) {
                s = new StringBuilder();
                int at = w;
                for (int i = 1; i < notches; i++) {
                    int x = (int) Math.round((double) w * i / notches) - 2;
                    barSpace(s, x - at);
                    s.append('\uF381');
                    at = x + 6;
                }
                barSpace(s, w - at);
                raw(barText(s, TextColor.color(0xFFFFFF)), 0);
            }
            return this;
        }

        private static Component barText(StringBuilder s, TextColor c) {
            return Component.text(s.toString()).font(net.kyori.adventure.key.Key.key("bookui", "bars")).color(c)
                    .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false);
        }

        /** Columns from .. from+len of a sprite, with the widest cuts that start right there. */
        private static void strip(StringBuilder s, int sprite, int from, int len) {
            int[] cell = {14, 7, 2, 1}, first = {0, 13, 39, 130};
            while (len > 0) {
                int k = 0;
                while (from % cell[k] != 0 || cell[k] > len) k++;
                s.append((char) (0xE000 + sprite * 312 + first[k] + from / cell[k])).append('\uF400');
                from += cell[k];
                len -= cell[k];
            }
        }

        private static void barSpace(StringBuilder s, int px) {
            for (int i = 0, n = Math.abs(px); i < 8; i++) if ((n >> i & 1) != 0) s.append((char) ((px < 0 ? 0xF400 : 0xF410) + i));
        }

        /** Exactly len px of solid 8 px tall colour from the cursor; the cursor ends at start + len. */
        void blocks(int len, TextColor color) {
            if (len <= 0) return;
            if (len >= 8) {
                for (int i = 0; i < len / 8; i++) t("\u2588", color).sp(-1);
                int r = len % 8;
                if (r > 0) sp(r - 8).t("\u2588", color).sp(-1);        // last block overlaps the previous one
                return;
            }
            if (len >= 4) {
                t("\u258C", color).sp(-1);                               // 4 px
                if (len > 4) sp(len - 8).t("\u258C", color).sp(-1);      // overlapping second half block
                return;
            }
            sp(-3).t("\u2502", color).sp(-1);                            // 2 px (the bar sits 3 px into its cell)
            if (len == 3) sp(-4).t("\u2502", color).sp(-1);
        }

        public Line sp(int px) {
            if (px != 0) {
                parts.add(space(px));
                x += px;
            }
            return this;
        }

        /** Pads with exact spacing until the cursor is at column {@code px}. */
        public Line to(int px) {
            if (px < x) {
                issues.add("overlap: column " + px + " requested but text already reaches " + x + " px");
            }
            return sp(px - x);
        }

        /** "[SÍ]" green / "[NO]" red toggle, right-aligned. The click decides what "toggling" means. */
        public Line toggle(boolean on, ClickEvent click, Component hover) {
            return right(on ? "[SÍ]" : "[NO]", on ? OK : BAD, click, hover, TextDecoration.BOLD);
        }

        /** Places a right-aligned piece of plain text ending at the page edge. */
        public Line right(String s, TextColor color, ClickEvent click, Component hover, TextDecoration... deco) {
            boolean bold = List.of(deco).contains(TextDecoration.BOLD);
            to(pageWidth - BookComponents.width(s, bold) - 1);
            return link(s, color, click, hover, deco);
        }

        /** Dotted leader from the cursor to column {@code px} ('.' is exactly 2 px). */
        public Line leader(int px, TextColor color) {
            int gap = px - x;
            if (gap < 4) return this;
            int dots = (gap - 2) / 2;
            t(".".repeat(dots), color);
            return to(px);
        }

        /** True if nothing was drawn on this line yet. */
        public boolean isEmpty() {
            return parts.isEmpty();
        }

        /** Number of parts so far (a mark for {@link #shiftTail}). */
        public int mark() {
            return parts.size();
        }

        /** Everything of another line, after this one's cursor. */
        public Line append(Line other) {
            parts.addAll(other.parts);
            issues.addAll(other.issues);
            x += other.x;
            return this;
        }

        /** Moves the parts drawn since {@code mark} px to the right (a space inserted before them). */
        public Line shiftTail(int mark, int px) {
            if (px != 0) {
                parts.add(mark, space(px));
                x += px;
            }
            return this;
        }

        /** Click / hover on every part drawn since mark that has none of its own. */
        public Line decorateTail(int mark, ClickEvent click, HoverEvent<?> hover) {
            if (click == null && hover == null) return this;
            for (int i = mark; i < parts.size(); i++) {
                Component c = parts.get(i);
                if (click != null && c.clickEvent() == null) c = c.clickEvent(click);
                if (hover != null && c.hoverEvent() == null) c = c.hoverEvent(hover);
                parts.set(i, c);
            }
            return this;
        }

        public List<Component> parts() {
            return List.copyOf(parts);
        }

        public Line issue(String s) {
            issues.add(s);
            return this;
        }

        public Component build() {
            return fixHovers(Component.empty().children(sharedHovers(parts)));
        }

        /** Same line, horizontally centred in the page. */
        public Line center() {
            int pad = Math.max(0, (pageWidth - x) / 2);
            if (pad > 0) {
                parts.add(0, space(pad));
                x += pad;
            }
            return this;
        }
    }

    /** One book page made of lines. Warns when the content would wrap or overflow the 14 lines. */
    public final class Page {
        private String search;

        void search(String pageId) {
            search = pageId;
        }

        private final String name;
        private final List<Component> lines = new ArrayList<>();
        private final List<Integer> widths = new ArrayList<>();

        private Page(String name) {
            this.name = name;
        }

        public Page add(Line line) {
            for (String i : line.issues) warnings.add(name + " line " + (lines.size() + 1) + " " + i);
            if (line.width() > pageWidth) {
                warnings.add(name + " line " + (lines.size() + 1) + " is " + line.width() + " px (> " + pageWidth + ", will wrap)");
            }
            lines.add(line.build());
            widths.add(line.width());
            return this;
        }

        /** A line whose image glyph is taller than 9 px: reserves the lines the image paints over. */
        public Page image(Line line, String glyph) {
            add(line);
            return blank(glyphs.glyph(glyph).linesCovered() - 1);
        }

        /**
         * Markdown table drawn with real 1 px frames (font bookui:box), spanning the page width:
         * <pre>
         * p.add(bc.line().rule(bc.pageWidth() - 2, BORDER).t("TITLE", ...));   // top border = previous line's rule
         * p.table("| Drop | Prob. | Cant. |",
         *         "|:--|:-:|--:|",                                           // alignment: left, centre, right
         *         "| Ballesta | 8.5% | 1 |");
         * </pre>
         * The first row is the header. Cell tokens :si: / :no: become check / cross icons.
         * Column width = widest cell + 8 px (3 px of air each side); the last column takes the remaining width.
         */
        public Page table(String... md) {
            for (Line l : tableLines(pageWidth - 2, name, md)) add(l);
            return this;
        }

        private int cellWidth(String txt, boolean head) {
            if (txt.equals(":si:")) return glyphs.advance("icon_check");
            if (txt.equals(":no:")) return glyphs.advance("icon_cross");
            return BookComponents.width(txt, head);
        }

        public Page blank(int n) {
            for (int i = 0; i < n; i++) {
                lines.add(Component.empty());
                widths.add(0);
            }
            return this;
        }

        public Page blank() {
            return blank(1);
        }

        public int lineCount() {
            return lines.size();
        }

        /** The page for the Dialog, which places every line itself. */
        public Sheet sheet() {
            return new Sheet(List.copyOf(lines), List.copyOf(widths), java.util.Map.copyOf(reels), search);
        }

        public Component build() {
            // Trailing empty lines are harmless; just make sure we never exceed what the client draws.
            if (lines.size() > pageLines) {
                warnings.add(name + " has " + lines.size() + " lines (> " + pageLines + ", the rest is not drawn)");
            }
            return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines);
        }

        public String name() {
            return name;
        }
    }
}
