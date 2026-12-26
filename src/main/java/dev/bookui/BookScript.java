package dev.bookui;

import dev.bookui.BookComponents.Line;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BookUI BBCode (.bb files in plugins/BookUI/books): the whole book as text. Spec: docs/FORMATO.md.
 *
 * <p>One source line = one line of the page; a line is as tall as its tallest piece (pictures, big titles,
 * paragraphs, tables...). Pages are separated by {@code [page]} lines. Everything is drawn with
 * {@link BookComponents.Line}, so widths are exact and the layout checker sees every page.
 */
public final class BookScript {

    // ================================================================== public model

    /** One [page] of the file. */
    public record PageDef(int index, String id, String cond, boolean hidden, String body, int line) {
        /** The same page with another text (placeholders replaced). */
        PageDef with(String text) {
            return new PageDef(index, id, cond, hidden, text, line);
        }
    }

    /** Server actions behind callbacks: open, close, toggle:var, show:pageId and the ones of other plugins. */
    public interface Actions {
        ClickEvent action(String spec, String pageId);
    }

    /** Without a server (checks, packing): something to click that does nothing. */
    public static final Actions COMMANDS = (spec, page) -> ClickEvent.runCommand("/" + spec);

    public final String fileName;
    public String title = "Book", author = "";
    /** [book lang=es]: language of the words the plugin writes in a page (the switches: [YES] or [SÍ]). */
    public String lang = "en";
    /** False: %names% are plain text (placeholders.enabled). */
    public boolean placeholders = true;
    public final Map<String, String> macros = new LinkedHashMap<>();
    public final Map<String, Boolean> vars = new LinkedHashMap<>();
    public final Map<String, TextColor> colors = new HashMap<>();
    public final List<PageDef> pages = new ArrayList<>();
    public final List<String> errors = new ArrayList<>();

    private BookScript(String fileName) {
        this.fileName = fileName;
    }

    // ================================================================== palette

    private static final Map<String, TextColor> PALETTE = new HashMap<>();

    static {
        PALETTE.put("ink", BookComponents.INK);
        PALETTE.put("muted", BookComponents.MUTED);
        PALETTE.put("title", BookComponents.TITLE);
        PALETTE.put("accent", BookComponents.ACCENT);
        PALETTE.put("link", BookComponents.LINK);
        PALETTE.put("faded", BookComponents.UNDISCOVERED);
        PALETTE.put("demo", BookComponents.DEMO);
        PALETTE.put("ok", BookComponents.OK);
        PALETTE.put("bad", BookComponents.BAD);
        PALETTE.put("warn", BookComponents.WARN);
        PALETTE.put("border", BookComponents.TABLE_BORDER);
        PALETTE.put("head", BookComponents.TABLE_HEAD);
        PALETTE.put("light", BookComponents.TABLE_LIGHT);
        PALETTE.put("mid", BookComponents.TABLE_MID);
        PALETTE.put("idle", BookComponents.TAB_IDLE);
        PALETTE.put("tab", TextColor.color(0x1F4E8C));
        PALETTE.put("heading", TextColor.color(0x7A4A12));
    }

    TextColor color(String v, TextColor def, List<String> issues) {
        if (v == null || v.isEmpty()) return def;
        String k = v.toLowerCase(Locale.ROOT);
        if (k.equals("none")) return null;
        if (colors.containsKey(k)) return colors.get(k);
        if (PALETTE.containsKey(k)) return PALETTE.get(k);
        NamedTextColor named = NamedTextColor.NAMES.value(k);
        if (named != null) return named;
        if (k.matches("#[0-9a-f]{6}")) return TextColor.color(Integer.parseInt(k.substring(1), 16));
        if (k.matches("#[0-9a-f]{3}")) {
            int r = Integer.parseInt(k.substring(1, 2), 16), g = Integer.parseInt(k.substring(2, 3), 16), b = Integer.parseInt(k.substring(3, 4), 16);
            return TextColor.color(r * 17, g * 17, b * 17);
        }
        issues.add("unknown colour '" + v + "'");
        return def;
    }

    // ================================================================== file parsing

    private static final Pattern PAGE = Pattern.compile("^\\s*\\[page(\\s[^\\]]*)?]\\s*$");
    private static final Pattern DIRECTIVE = Pattern.compile("^\\s*\\[(book|var|colors)(\\s[^\\]]*)?]\\s*$");
    private static final Pattern DEFINE_ONE = Pattern.compile("^\\s*\\[define ([\\w-]+)](.*)\\[/define]\\s*$");
    private static final Pattern DEFINE_OPEN = Pattern.compile("^\\s*\\[define ([\\w-]+)]\\s*$");

    /** Id of the book (its file name) and the author's pictures ([img=propia/name]). */
    public String id = "";
    public Map<String, DynamicAssets.Own> pictures = Map.of();

    /**
     * Draws every page in every state its variables can take (up to 64; beyond that: defaults, all on, all off and each
     * one flipped), so that whatever a player may see later is already in the pack.
     */
    public void everyPage(BookComponents bc, java.util.function.Consumer<Component> out) {
        Map<String, Integer> numbers = numbers(bc.wide());
        String shared = String.join("\n", macros.values());
        for (PageDef p : pages) {
            if (!cond(p.cond(), bc.wide(), vars)) continue;
            Set<String> names = new TreeSet<>();
            var m = Pattern.compile("\\b(?:on|off|var)=\"?([\\w-]+)").matcher(p.body() + "\n" + shared);
            while (m.find()) names.add(m.group(1));
            List<Map<String, Boolean>> states = states(new ArrayList<>(names));
            for (Map<String, Boolean> state : states) {
                Ctx ctx = new Ctx(bc, state, 0, COMMANDS, numbers);
                out.accept(render(sample(p, "100"), ctx, 0).build());
                // every row of a [search], and one with something typed
                for (int at = 1, end = ctx.searchEnd; ctx.searching && at <= end; at++) {
                    Ctx c = new Ctx(bc, state, 0, COMMANDS, numbers);
                    c.search = new Search("", at);
                    out.accept(render(sample(p, "100"), c, 0).build());
                }
                // a bar may show any value: every piece it can need
                if (live(p) && (states.size() <= 8 || state == states.get(0))) for (int v = 0; v < 100; v++)
                    out.accept(render(sample(p, String.valueOf(v)), new Ctx(bc, state, 0, COMMANDS, numbers), 0).build());
            }
        }
        bc.warnings().clear();
    }

    private List<Map<String, Boolean>> states(List<String> names) {
        List<Map<String, Boolean>> out = new ArrayList<>();
        out.add(new HashMap<>(vars));
        if (names.size() <= 6) {
            for (int bits = 0; !names.isEmpty() && bits < 1 << names.size(); bits++) {
                Map<String, Boolean> v = new HashMap<>(vars);
                for (int i = 0; i < names.size(); i++) v.put(names.get(i), (bits >> i & 1) == 1);
                out.add(v);
            }
            return out;
        }
        for (boolean on : new boolean[]{true, false}) {
            Map<String, Boolean> v = new HashMap<>(vars);
            names.forEach(n -> v.put(n, on));
            out.add(v);
        }
        for (String n : names) {
            Map<String, Boolean> v = new HashMap<>(vars);
            v.put(n, !v.getOrDefault(n, false));
            out.add(v);
        }
        return out;
    }

    private static final Pattern OWN_EN = Pattern.compile("(?<=[\\s=\"|])own/(?=[\\w{])");

    /** The English names of two words of the language: own/picture = propia/picture, :yes: = :si:. */
    private static String english(String src) {
        return OWN_EN.matcher(src).replaceAll(DynamicAssets.OWN).replace(":yes:", ":si:");
    }

    public static BookScript parse(String src, String fileName) {
        BookScript s = new BookScript(fileName);
        String[] lines = english(src.replace("﻿", "").replace("\r\n", "\n").replace('\r', '\n')).split("\n", -1);
        StringBuilder body = null;
        List<String> def = null;
        String defName = null;
        String[] pageHead = null;
        int pageLine = 0;
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i];
            if (def != null) {
                if (l.trim().equals("[/define]")) {
                    s.macros.put(defName, String.join("\n", def));
                    def = null;
                } else def.add(l);
                continue;
            }
            if (l.trim().startsWith("//")) continue;
            Matcher m;
            if ((m = DEFINE_ONE.matcher(l)).matches()) {
                s.macros.put(m.group(1), m.group(2));
                continue;
            }
            if ((m = DEFINE_OPEN.matcher(l)).matches()) {
                defName = m.group(1);
                def = new ArrayList<>();
                continue;
            }
            if ((m = DIRECTIVE.matcher(l)).matches()) {
                Map<String, String> a = attrs(m.group(2) == null ? "" : m.group(2));
                switch (m.group(1)) {
                    case "book" -> {
                        s.title = a.getOrDefault("title", s.title);
                        s.author = a.getOrDefault("author", s.author);
                        s.lang = a.getOrDefault("lang", s.lang).toLowerCase(Locale.ROOT);
                    }
                    case "var" -> a.forEach((k, v) -> s.vars.put(k, !v.equalsIgnoreCase("off") && !v.equalsIgnoreCase("false")));
                    default -> a.forEach((k, v) -> {
                        TextColor c = s.color(v, null, s.errors);
                        if (c != null) s.colors.put(k.toLowerCase(Locale.ROOT), c);
                    });
                }
                continue;
            }
            if ((m = PAGE.matcher(l)).matches()) {
                if (pageHead != null) s.addPage(pageHead, body.toString(), pageLine);
                pageHead = new String[]{m.group(1) == null ? "" : m.group(1)};
                body = new StringBuilder();
                pageLine = i + 2;
                continue;
            }
            if (body == null) {
                if (!l.isBlank()) s.errors.add(fileName + ":" + (i + 1) + ": text outside a page ([page] is missing)");
                continue;
            }
            body.append(l).append('\n');
        }
        if (def != null) s.errors.add(fileName + ": [define " + defName + "] without [/define]");
        if (pageHead != null) s.addPage(pageHead, body.toString(), pageLine);
        return s;
    }

    private void addPage(String[] head, String body, int line) {
        Map<String, String> a = attrs(head[0]);
        String b = body.replaceAll("\\s+$", "");   // trailing empty lines draw nothing
        int idx = pages.size();
        String id = a.getOrDefault("id", "#" + (idx + 1));
        String cond = a.get("if");
        pages.add(new PageDef(idx, id, cond, a.containsKey("hidden"), expand(b, 0, line), line));
    }

    private static final Pattern USE = Pattern.compile("\\[use=([\\w-]+)((?:\\s+[\\w-]+=(?:\"[^\"]*\"|[^\\s\\]]+))*)\\s*]");

    /** Macros: [use=name key=value] -> the [define name] text with {key} replaced. */
    String expand(String text, int depth, int line) {
        if (depth > 10 || !text.contains("[use=")) return text;
        Matcher m = USE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String body = macros.get(m.group(1));
            if (body == null) {
                errors.add(fileName + ":" + line + ": unknown macro '" + m.group(1) + "'");
                body = "";
            }
            for (Map.Entry<String, String> e : attrs(m.group(2)).entrySet()) body = body.replace("{" + e.getKey() + "}", e.getValue());
            m.appendReplacement(out, Matcher.quoteReplacement(expand(body, depth + 1, line)));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** key=value key="quoted value" flag */
    static Map<String, String> attrs(String s) {
        Map<String, String> out = new LinkedHashMap<>();
        int i = 0, n = s.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            int k = i;
            while (i < n && !Character.isWhitespace(s.charAt(i)) && s.charAt(i) != '=') i++;
            if (k == i) {
                i++;
                continue;
            }
            String key = s.substring(k, i);
            String val = "";
            if (i < n && s.charAt(i) == '=') {
                i++;
                StringBuilder v = new StringBuilder();
                i = readValue(s, i, v, false);
                val = v.toString();
            }
            out.put(key, val);
        }
        return out;
    }

    /** Reads a quoted ("...", \" escapes) or bare value; bare values end at whitespace (or ']' inside tags). */
    private static int readValue(String s, int i, StringBuilder v, boolean inTag) {
        int n = s.length();
        if (i < n && s.charAt(i) == '"') {
            i++;
            while (i < n && s.charAt(i) != '"') {
                if (s.charAt(i) == '\\' && i + 1 < n) {
                    char e = s.charAt(++i);
                    v.append(e == 'n' ? '\n' : e);
                    i++;
                    continue;
                }
                v.append(s.charAt(i++));
            }
            return Math.min(n, i + 1);
        }
        while (i < n && !Character.isWhitespace(s.charAt(i)) && !(inTag && s.charAt(i) == ']')) v.append(s.charAt(i++));
        return i;
    }

    // ================================================================== tokens and tree

    private static final Set<String> CONTAINERS = Set.of("b", "i", "u", "s", "obf", "color", "grad", "hover", "link", "url",
            "center", "right", "p", "cols", "table", "pics", "craft", "inv", "anvil", "enchant", "stonecutter", "smithing", "grindstone", "furnace", "brewing", "crafter", "hopper", "h1", "h2", "h3", "big", "box", "back", "if", "tabs", "search");
    /** Containers that draw something of their own: their closing tag keeps its line break. */
    private static final Set<String> BLOCKS = Set.of("p", "cols", "table", "pics", "craft", "inv", "anvil", "enchant", "stonecutter", "smithing", "grindstone", "furnace", "brewing", "crafter", "hopper", "h1", "h2", "big", "grad", "tabs", "search");
    /** What a [frame] tag says. color: dorado (default) and blanco are the game's own; any other tints the white one. */
    private record Framed(int shape, int k, boolean white, TextColor color, String icon, TextColor tint) {
        static Framed of(Node n, List<String> issues, java.util.function.Function<String, TextColor> col) {
            Map<String, String> a = n.attrs;
            String v = n.value == null ? "" : n.value.trim().toLowerCase(java.util.Locale.ROOT);
            int shape = switch (v) {
                case "", "cuadrado", "tarea", "task" -> 0;
                case "redondo", "meta", "goal" -> 1;
                case "puntas", "reto", "challenge" -> 2;
                default -> -1;
            };
            if (shape < 0) {
                issues.add("unknown frame '" + v + "' (task, goal, challenge)");
                shape = 0;
            }
            String z = a.getOrDefault("size", "").trim().toLowerCase(java.util.Locale.ROOT);
            int k = switch (z) {
                case "18", "s" -> 0;
                case "", "26", "m" -> 1;
                case "36", "l" -> 2;
                case "52", "xl" -> 3;
                default -> -1;
            };
            if (k < 0) {
                issues.add("frame size '" + z + "' not available (18, 26, 36, 52)");
                k = 1;
            }
            String c = a.getOrDefault("color", "").trim().toLowerCase(java.util.Locale.ROOT);
            boolean gold = Set.of("", "dorado", "oro", "gold").contains(c), white = Set.of("blanco", "white").contains(c);
            String icon = a.getOrDefault("icon", "").trim();
            if (icon.isEmpty()) icon = null;
            else {
                String sized = BookComponents.variant(icon, a) + "@" + BookComponents.FRAME_ICONS[k];
                if (DynamicAssets.ref(sized, (BookComponents.FRAME_SIZES[k] - BookComponents.FRAME_ICONS[k]) / 2) == null) {
                    issues.add("unknown picture '" + icon + "' in a frame");
                    icon = null;
                } else icon = sized;
            }
            TextColor w = NamedTextColor.WHITE;
            return new Framed(shape, k, !gold, gold || white ? w : col.apply(a.get("color")), icon, a.containsKey("tint") ? col.apply(a.get("tint")) : w);
        }
    }

    private static final Set<String> VOIDS = Set.of("img", "frame", "sp", "to", "br", "hr", "clear", "bar", "skin", "model", "sprite", "rule",
            "toprule", "fill", "cell", "tallcell", "sides", "toggle", "tooltip", "row", "leader", "else", "next", "r");

    static final class Node {
        String name, value, text;
        Map<String, String> attrs = Map.of();
        boolean close, nl;
        int line;
        List<Node> kids = new ArrayList<>(), elseKids;

        boolean isText() {
            return text != null;
        }
    }

    /** Tokens: text nodes, newline nodes and tags (close = "[/x]"). */
    static List<Node> tokenize(String s) {
        List<Node> out = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int line = 0, i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < n && s.charAt(i + 1) == '[') {
                text.append('[');
                i += 2;
                continue;
            }
            if (c == '\n') {
                flush(out, text, line);
                Node nl = new Node();
                nl.nl = true;
                nl.line = line++;
                out.add(nl);
                i++;
                continue;
            }
            if (c == '[') {
                Node t = new Node();
                int end = tag(s, i, t);
                if (end > 0) {
                    flush(out, text, line);
                    t.line = line;
                    for (int k = i; k < end; k++) if (s.charAt(k) == '\n') line++;
                    out.add(t);
                    i = end;
                    continue;
                }
            }
            text.append(c);
            i++;
        }
        flush(out, text, line);
        return ownLines(out);
    }

    private static void flush(List<Node> out, StringBuilder text, int line) {
        if (text.isEmpty()) return;
        Node t = new Node();
        t.text = text.toString();
        t.line = line;
        out.add(t);
        text.setLength(0);
    }

    /** Parses a tag at s[i] == '['. Returns the index after ']' or -1 if it is not one of our tags. */
    private static int tag(String s, int i, Node t) {
        int n = s.length(), j = i + 1;
        if (j < n && s.charAt(j) == '/') {
            t.close = true;
            j++;
        }
        int k = j;
        while (j < n && (Character.isLetterOrDigit(s.charAt(j)))) j++;
        String name = s.substring(k, j).toLowerCase(Locale.ROOT);
        if (!CONTAINERS.contains(name) && !VOIDS.contains(name)) return -1;
        t.name = name;
        if (t.close) return j < n && s.charAt(j) == ']' ? j + 1 : -1;
        if (name.equals("if")) {                       // raw condition up to ']'
            int e = s.indexOf(']', j);
            if (e < 0) return -1;
            t.value = s.substring(j, e).trim();
            return e + 1;
        }
        if (j < n && s.charAt(j) == '=') {
            StringBuilder v = new StringBuilder();
            j = readValue(s, j + 1, v, true);
            t.value = v.toString();
        }
        Map<String, String> a = new LinkedHashMap<>();
        while (j < n && s.charAt(j) != ']') {
            if (Character.isWhitespace(s.charAt(j))) {
                j++;
                continue;
            }
            int ks = j;
            while (j < n && !Character.isWhitespace(s.charAt(j)) && s.charAt(j) != '=' && s.charAt(j) != ']') j++;
            String key = s.substring(ks, j);
            String val = "";
            if (j < n && s.charAt(j) == '=') {
                StringBuilder v = new StringBuilder();
                j = readValue(s, j + 1, v, true);
                val = v.toString();
            }
            a.put(key.toLowerCase(Locale.ROOT), val);
        }
        if (j >= n) return -1;
        t.attrs = a;
        return j + 1;
    }

    private static boolean blank(Node t) {
        return t.isText() && t.text.isBlank();
    }

    /** A container tag alone on its source line takes no line of its own: its line break is dropped. */
    private static List<Node> ownLines(List<Node> in) {
        boolean[] drop = new boolean[in.size()];
        for (int k = 0; k < in.size(); k++) {
            Node t = in.get(k);
            if (t.name == null || !(CONTAINERS.contains(t.name) || t.name.equals("else") || t.name.equals("next"))) continue;
            if (t.close && BLOCKS.contains(t.name)) continue;
            int a = k - 1;
            if (a >= 0 && blank(in.get(a))) a--;
            if (!(a < 0 || in.get(a).nl)) continue;
            int b = k + 1;
            if (b < in.size() && blank(in.get(b))) b++;
            if (!(b >= in.size() || in.get(b).nl)) continue;
            for (int x = a + 1; x < k; x++) drop[x] = true;
            for (int x = k + 1; x <= Math.min(b, in.size() - 1); x++) drop[x] = true;
        }
        List<Node> out = new ArrayList<>();
        for (int k = 0; k < in.size(); k++) if (!drop[k]) out.add(in.get(k));
        return out;
    }

    static List<Node> tree(List<Node> tokens, List<String> issues) {
        Node root = new Node();
        root.name = "";
        Deque<Node> stack = new ArrayDeque<>();
        stack.push(root);
        Map<Node, Boolean> inElse = new IdentityHashMap<>();
        for (Node t : tokens) {
            Node top = stack.peek();
            List<Node> into = inElse.containsKey(top) ? top.elseKids : top.kids;
            if (t.name == null) {
                into.add(t);
            } else if (t.close) {
                boolean found = false;
                for (Node o : stack) if (o.name.equals(t.name)) found = true;
                if (!found) {
                    issues.add("line " + (t.line + 1) + ": [/" + t.name + "] was never opened");
                    continue;
                }
                while (!stack.peek().name.equals(t.name)) {
                    issues.add("line " + (t.line + 1) + ": [/" + stack.peek().name + "] is missing");
                    stack.pop();
                }
                stack.pop();
            } else if (t.name.equals("else")) {
                if (top.name.equals("if")) {
                    top.elseKids = new ArrayList<>();
                    inElse.put(top, true);
                } else issues.add("line " + (t.line + 1) + ": [else] outside [if]");
            } else if (CONTAINERS.contains(t.name)) {
                into.add(t);
                stack.push(t);
            } else {
                into.add(t);
            }
        }
        while (stack.size() > 1) issues.add("[/" + stack.pop().name + "] is missing");
        return root.kids;
    }

    static String plain(List<Node> nodes) {
        StringBuilder sb = new StringBuilder();
        for (Node n : nodes) {
            if (n.isText()) sb.append(n.text);
            else if (n.nl) sb.append('\n');
            else if (n.name != null && !n.name.equals("if")) sb.append(plain(n.kids));
        }
        return sb.toString();
    }

    // ================================================================== rendering context

    /** Everything a page needs to be drawn: edition, player state, animation frames, click targets. */
    static final TextColor BAR_TRACK = TextColor.color(0xC9B48A), STAR = TextColor.color(0xE0A000), STAR_OFF = TextColor.color(0xA08A64);

    /** What a player typed in the [search] of a page, and the first row on view. */
    public record Search(String query, int scroll) {
        public static final Search EMPTY = new Search("", 0);
    }

    public static final class Ctx {
        final BookComponents bc;
        final boolean dialog;
        final Map<String, Boolean> vars;
        final int glintFrame;
        final Actions actions;
        final Map<String, Integer> numbers;
        String pageId;
        /** Set while drawing: the page shows an animation (glint or animated model). */
        boolean animated;
        public Search search = Search.EMPTY;
        /** Set while drawing: the page has a [search], and how far its list goes down. */
        boolean searching;
        int searchEnd;

        public Ctx(BookComponents bc, Map<String, Boolean> vars, int glintFrame, Actions actions,
                   Map<String, Integer> numbers) {
            this.bc = bc;
            this.dialog = bc.wide();
            this.vars = vars;
            this.glintFrame = glintFrame;
            this.actions = actions;
            this.numbers = numbers;
        }
    }

    /** Pages of one edition: [page if=...] decides; hidden pages have no number. */
    public List<PageDef> edition(boolean dialog) {
        List<PageDef> out = new ArrayList<>();
        for (PageDef p : pages) if (!p.hidden() && cond(p.cond(), dialog, vars)) out.add(p);
        return out;
    }

    public Map<String, Integer> numbers(boolean dialog) {
        Map<String, Integer> m = new HashMap<>();
        List<PageDef> ed = edition(dialog);
        for (int i = 0; i < ed.size(); i++) m.put(ed.get(i).id(), i + 1);
        return m;
    }

    public PageDef page(String id, boolean dialog) {
        PageDef any = null;
        for (PageDef p : pages) {
            if (!p.id().equals(id)) continue;
            if (cond(p.cond(), dialog, vars)) return p;
            any = p;
        }
        return any;
    }

    /** True if the page depends on the player's own variables ([toggle var=x], [if on=x]). */
    public static boolean usesVars(PageDef p) {
        return p.body().matches("(?s).*(\\bon=|\\boff=|\\[toggle[^\\]]*var=|\\[search\\b).*");
    }

    /** The page has %placeholders%: it is drawn for each player. */
    public boolean live(PageDef p) {
        return placeholders && Placeholders.in(p.body());
    }

    /** The page with the same value in all of its placeholders, to draw it when there is no player. */
    public PageDef sample(PageDef p, String value) {
        return live(p) ? p.with(Placeholders.replace(p.body(), n -> value)) : p;
    }

    /** Is this the name of a tag? */
    static boolean isTag(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return CONTAINERS.contains(n) || VOIDS.contains(n);
    }

    private static final Pattern COMPARE = Pattern.compile("(.*?)(>=|<=|>|<)(.*)");

    /** a>=b with numbers ("1,250" and "85%" too); false when one of them is not a number. */
    private static boolean compare(String a, String op, String b) {
        try {
            double x = Double.parseDouble(a.replaceAll("[,%]", "")), y = Double.parseDouble(b.replaceAll("[,%]", ""));
            return switch (op) {
                case ">=" -> x >= y;
                case "<=" -> x <= y;
                case ">" -> x > y;
                default -> x < y;
            };
        } catch (NumberFormatException e) {
            return false;
        }
    }

    boolean cond(String expr, boolean dialog, Map<String, Boolean> v) {
        if (expr == null || expr.isBlank()) return true;
        for (String term : expr.trim().split("\\s+")) {
            boolean neg = term.startsWith("!");
            String t = neg ? term.substring(1) : term;
            boolean r;
            int eq = t.indexOf('=');
            if (t.equalsIgnoreCase("dialog")) r = dialog;
            else if (t.equalsIgnoreCase("book")) r = !dialog;
            else if (t.equalsIgnoreCase("sprites")) r = BookComponents.atlasSprite("minecraft:blocks", "x").isPresent();
            else if (eq > 0 && t.substring(0, eq).equals("on")) r = v.getOrDefault(t.substring(eq + 1), false);
            else if (eq > 0 && t.substring(0, eq).equals("off")) r = !v.getOrDefault(t.substring(eq + 1), false);
            else if (COMPARE.matcher(t).matches()) {
                Matcher m = COMPARE.matcher(t);
                r = m.matches() && compare(m.group(1), m.group(2), m.group(3));
            } else if (t.contains("!=")) r = !t.substring(0, t.indexOf("!=")).equals(t.substring(t.indexOf("!=") + 2));
            else if (eq >= 0) r = t.substring(0, eq).equals(t.substring(eq + 1));
            else r = false;
            if (r == neg) return false;
        }
        return true;
    }

    /** Draws one page. Issues (unknown names, overflows...) go to the BookComponents warnings with the page name. */
    public BookComponents.Page render(PageDef def, Ctx ctx, int number) {
        DynamicAssets.use(id, pictures);
        ctx.pageId = def.id();
        String name = (number > 0 ? number + "-" : "") + def.id();
        BookComponents.Page page = ctx.bc.page(name);
        List<String> issues = new ArrayList<>();
        List<Node> nodes = tree(tokenize(def.body()), issues);
        Canvas canvas = new Canvas();
        R r = new R(ctx, canvas, 0, ctx.bc.pageWidth(), 0, issues);
        r.walk(nodes);
        r.finish();
        int last = canvas.rows.isEmpty() ? -1 : canvas.rows.lastKey();
        for (int row = 0; row <= last; row++) {
            List<Piece> ps = canvas.rows.get(row);
            if (ps == null) {
                page.blank();
                continue;
            }
            ps.sort(Comparator.comparingInt(Piece::x));
            Line l = ctx.bc.line();
            for (Piece p : ps) if (!p.over()) l.to(p.x()).append(p.line());
            // overlay (stack counts): drawn after everything else, so it never pushes a slot, picture or word
            for (Piece p : ps) if (p.over()) l.sp(p.x() - l.width()).append(p.line());
            page.add(l);
        }
        for (String s : issues) ctx.bc.warnings().add(name + ": " + s);
        if (ctx.searching) page.search(def.id());
        return page;
    }

    record Piece(int x, Line line, boolean over) {
        Piece(int x, Line line) {
            this(x, line, false);
        }
    }

    static final class Canvas {
        final TreeMap<Integer, List<Piece>> rows = new TreeMap<>();

        void put(int row, int x, Line l) {
            put(row, x, l, false);
        }

        void put(int row, int x, Line l, boolean over) {
            if (row < 0 || l.isEmpty()) return;
            rows.computeIfAbsent(row, k -> new ArrayList<>()).add(new Piece(x, l, over));
        }
    }

    private static final class Style {
        TextColor color = BookComponents.INK;
        EnumSet<TextDecoration> deco = EnumSet.noneOf(TextDecoration.class);
        ClickEvent click;
        HoverEvent<?> hover;

        /** [r] (like &r): back to plain text; clicks and hovers are not formatting and stay. */
        Style reset() {
            Style s = new Style();
            s.click = click;
            s.hover = hover;
            return s;
        }

        Style copy() {
            Style s = new Style();
            s.color = color;
            s.deco = EnumSet.copyOf(deco.isEmpty() ? EnumSet.noneOf(TextDecoration.class) : deco);
            s.click = click;
            s.hover = hover;
            return s;
        }

        boolean bold() {
            return deco.contains(TextDecoration.BOLD);
        }
    }

    // ================================================================== the renderer

    /** Draws nodes into a region (x0, width) of the canvas from a row on; one instance per column. */
    private final class R {
        final Ctx ctx;
        final BookComponents bc;
        final Canvas canvas;
        final int x0, w;
        final List<String> issues;
        int row, lineH = 1, br;
        /** Something was put on the canvas for this line (pictures, tables...) besides the line itself. */
        boolean placed, blockDone;

        /** A piece of this line's picture for the line k below it (stack counts). */
        record Under(int k, int x, Line line) {
        }

        final List<Under> under = new ArrayList<>();
        /** The line so far is split in pieces at every forward [to=N] (like separate columns): cur starts at base. */
        int base, segDepth;
        final List<Piece> linePieces = new ArrayList<>();
        /** Tall pictures with hover/click: invisible areas on the lines they hang over. */
        record Zone(int x, int w, int lines, ClickEvent click, Component hover) {
        }

        final List<Zone> zones = new ArrayList<>();
        boolean center, rightAlign;
        int centerDepth, rightDepth;
        /** [img=… side]: lines above row sideUntil start at sideIndent (text beside the picture). */
        int sideUntil = -1, sideIndent;
        Integer sideRight;


        int shift() {
            if (center) return Math.max(0, (w - abs()) / 2);
            return rightAlign ? Math.max(0, w - 1 - abs()) : 0;
        }

        /** Text goes beside the picture just drawn, for the lines it covers (gap = side=N, 3 px by default). */
        void side(Map<String, String> a, int lines, int mark, int pw) {
            // inside a table cell or an aligned segment there is no page to run beside: the picture just takes its place
            if (segDepth > 0) return;
            String v = a.getOrDefault("side", "").trim().toLowerCase(java.util.Locale.ROOT);
            boolean left = v.equals("left") || v.equals("izquierda");
            int gap = px(a.getOrDefault("gap", left || v.equals("right") ? null : v), 3);
            sideUntil = row + lines;
            if (left) {
                // the picture goes to the right edge and the text runs on its left
                int at = abs() - pw, target = w - 1 - pw;
                cur.shiftTail(mark, target - at);
                zones.replaceAll(z -> z.x() == at ? new Zone(target, z.w(), z.lines(), z.click(), z.hover()) : z);
                cur.sp(at - abs());
                sideIndent = at;
                sideRight = target - gap;
            } else {
                cur.sp(gap);
                sideIndent = abs();
                sideRight = null;
            }
        }

        /** Right edge for text on this line: the page, or the picture when text runs beside one on its left. */
        int edge() {
            return row < sideUntil && sideRight != null ? sideRight : w;
        }

        /** The boss bar sprite for color=: the game's own, or the white one to be tinted. */
        private static String bossColor(Map<String, String> a) {
            String c = a.getOrDefault("color", "purple").trim().toLowerCase(java.util.Locale.ROOT);
            return !c.equals("exp") && BookComponents.BAR_SPRITES.contains(c) ? c : "white";
        }

        /**
         * [bar=65]: progress bar. style= boss (default) | exp | blocks | thin | seg | hearts | stars. Its width (w=, negative
         * = from the right) is measured from where it starts to the right edge, so it fits beside a picture. num shows
         * the percentage in the current text style (bold, colour...) or in num=colour.
         */
        void bar(Node n, Map<String, String> a) {
            double pct;
            try {
                pct = n.value == null ? 0 : Double.parseDouble(n.value.replace("%", "").trim()) / 100.0;
            } catch (NumberFormatException e) {
                issues.add("not a number: '" + n.value + "'");
                return;
            }
            double p = Math.max(0, Math.min(1, pct));
            String num = a.get("num");
            boolean lbl = num != null;
            int room = edge() - abs(), def = lbl ? room - 30 : room - 1;
            java.util.function.Function<String, Integer> bw = v -> {
                if (v == null || v.isEmpty()) return def;
                int k = px(v, def);
                return k < 0 ? room + k : k;
            };
            java.util.function.Function<TextColor, TextColor> fill = d -> col(a.get("color"), d);
            java.util.function.Function<TextColor, TextColor> track = d -> a.containsKey("track") ? col(a.get("track"), null) : d;
            java.util.function.BiFunction<Integer, Integer, Integer> count = (step, max) -> a.containsKey("of")
                    ? Math.max(1, px(a.get("of"), max)) : Math.max(1, Math.min(max, (def + 1) / step));
            String style = a.getOrDefault("style", "").trim().toLowerCase(java.util.Locale.ROOT);
            if (style.isEmpty()) style = a.containsKey("track") ? "blocks" : "boss";      // track= only exists in the flat ones
            if ((style.equals("boss") || style.equals("exp")) && DynamicAssets.bytes("assets/minecraft/textures/gui/sprites/"
                    + (style.equals("exp") ? "hud/experience_bar_progress" : "boss_bar/" + bossColor(a) + "_progress") + ".png") == null) {
                issues.add(style + " bar: the game textures are missing (drawn with blocks)");
                style = "blocks";
            }
            switch (style) {
                case "boss", "exp" -> {
                    // boss: the seven colours are the game's own sprites; any other colour tints the white one
                    boolean exp = style.equals("exp");
                    String sprite = exp ? "exp" : bossColor(a), name = a.getOrDefault("color", "purple").trim().toLowerCase(java.util.Locale.ROOT);
                    TextColor white = TextColor.color(0xFFFFFF), tint = white;
                    int k = BookComponents.BAR_SPRITES.indexOf(sprite);
                    if (exp && (a.containsKey("color") || a.containsKey("track")))
                        issues.add("the exp bar cannot change its colour: use style=boss");
                    if (!exp && !sprite.equals(name)) tint = col(name, white);
                    if (!exp && a.containsKey("track")) issues.add("the boss bar has no track: its background goes with its colour");
                    cur.gameBar(bw.apply(a.get("w")), p, k, tint, tint, exp ? 0 : Math.min(20, px(a.get("of"), 0)));
                }
                case "thin" -> {
                    int bwid = bw.apply(a.get("w"));
                    cur.groove(bwid, track.apply(BAR_TRACK));
                    cur.groove((int) Math.round(bwid * p), fill.apply(BookComponents.OK));
                    cur.sp(bwid);
                }
                case "seg" -> {
                    int of = Math.max(1, px(a.get("of"), 10)), sw = Math.max(2, (bw.apply(a.get("w")) + 1) / of);
                    int on = (int) Math.round(p * of);
                    for (int i = 0; i < of; i++) {
                        cur.blocks(sw - 1, i < on ? fill.apply(BookComponents.OK) : track.apply(BAR_TRACK));
                        if (i < of - 1) cur.sp(1);
                    }
                }
                case "hearts", "stars" -> {
                    String h = "minecraft:gui/sprites/hud/heart/";
                    boolean heart = style.equals("hearts");
                    DynamicAssets.Ref rc = heart ? BookComponents.picRef(h + "container", false) : null;
                    DynamicAssets.Ref rf = heart ? BookComponents.picRef(h + "full", false) : null;
                    DynamicAssets.Ref rh = heart ? BookComponents.picRef(h + "half", false) : null;
                    if (rc != null && rf != null && rh != null) {
                        // the game's own heart sprites: container, then the full or half heart over it, 8 px apart
                        int step = rc.advance() - 2, of = count.apply(step, 10), halves = (int) Math.round(p * of * 2);
                        for (int i = 0; i < of; i++) {
                            cur.pic(h + "container", null).sp(-rc.advance());
                            if (halves >= 2 * i + 2) cur.pic(h + "full", null).sp(-rf.advance());
                            else if (halves == 2 * i + 1) cur.pic(h + "half", null).sp(-rh.advance());
                            cur.sp(i < of - 1 ? step : rc.advance() - 1);
                        }
                    } else {
                        if (heart) issues.add("hearts: the game textures are missing (drawn with ♥)");
                        String on = heart ? "\u2665" : "\u2605", off = heart ? "\u2665" : "\u2606";
                        int step = BookComponents.width(on, false), of = count.apply(step, 10), k = (int) Math.round(p * of);
                        for (int i = 0; i < of; i++)
                            cur.t(i < k ? on : off, i < k ? fill.apply(heart ? BookComponents.BAD : STAR) : track.apply(STAR_OFF));
                    }
                }
                default -> {
                    if (!style.equals("blocks"))
                        issues.add("unknown bar style '" + style + "' (boss, exp, blocks, thin, seg, hearts, stars)");
                    cur.bar(bw.apply(a.get("w")), p, fill.apply(BookComponents.OK),
                            a.containsKey("track") ? col(a.get("track"), null) : null, null);
                }
            }
            if (lbl) {
                TextColor c = !num.isEmpty() ? col(num, null) : st.color.equals(BookComponents.INK) ? TextColor.color(0x5A4632) : st.color;
                cur.sp(3).t((int) Math.round(p * 100) + "%", c, st.deco.toArray(new TextDecoration[0]));
            }
        }
        Line cur;
        Style st = new Style();

        R(Ctx ctx, Canvas canvas, int x0, int w, int row, List<String> issues) {
            this.ctx = ctx;
            this.bc = ctx.bc;
            this.canvas = canvas;
            this.x0 = x0;
            this.w = w;
            this.row = row;
            this.issues = issues;
            this.cur = bc.line();
        }

        int abs() {
            return base + cur.width();
        }

        /** Cursor to column n of the region: forward jumps start a new piece, so later rows can interleave. */
        void toAbs(int n) {
            if (segDepth == 0 && n >= abs()) {
                if (!cur.isEmpty()) {
                    linePieces.add(new Piece(base, cur));
                    cur = bc.line();
                }
                base = n;
            } else cur.to(n - base);
        }

        boolean lineEmpty() {
            return cur.isEmpty() && linePieces.isEmpty();
        }

        void endLine() {
            // the line after a grid that already ended its own line: nothing followed it, so no extra blank line
            if (blockDone) {
                blockDone = false;
                if (lineEmpty() && !placed && lineH <= 1 && br == 0) return;
            }
            boolean empty = lineEmpty() && !placed && lineH <= 1;
            if (!cur.isEmpty()) linePieces.add(new Piece(base, cur));
            if (!linePieces.isEmpty()) {
                int shift = shift();
                for (Piece pc : linePieces) canvas.put(row, x0 + pc.x() + shift, pc.line());
            }
            // the game only finds a hover/click on the line the glyph belongs to: the rest of a tall picture gets an
            // invisible space carrying the same events on each line it covers
            for (Zone z : zones) {
                int shift = shift();
                for (int k = 1; k < z.lines(); k++) canvas.put(row + k, x0 + z.x() + shift, bc.line().hit(z.w(), z.click(), z.hover()));
            }
            zones.clear();
            for (Under u : under) canvas.put(row + u.k(), x0 + u.x() + shift(), u.line(), true);
            under.clear();
            linePieces.clear();
            base = 0;
            // a line holding only [br=N] is exactly N empty lines
            row += (empty && br > 0 ? 0 : Math.max(1, lineH)) + br;
            placed = false;
            cur = bc.line();
            lineH = 1;
            br = 0;
            center = centerDepth > 0;
            rightAlign = rightDepth > 0;
            if (row < sideUntil) base = sideIndent;
        }

        void finish() {
            if (!lineEmpty() || lineH > 1 || br > 0) endLine();
        }

        int px(String v, int def) {
            if (v == null || v.isEmpty()) return def;
            try {
                int n = Integer.parseInt(v.trim());
                return n;
            } catch (NumberFormatException e) {
                issues.add("not a number: '" + v + "'");
                return def;
            }
        }

        /** Widths: negative = region width minus that. */
        int width(String v, int def) {
            int n = px(v, def);
            return n < 0 ? w + n : n;
        }

        void put(int r, int x, Line l) {
            canvas.put(r, x, l);
            placed = true;
        }

        /** Text of nodes with [if] resolved (tables, picture lists, titles). */
        String plainOf(List<Node> nodes) {
            StringBuilder sb = new StringBuilder();
            for (Node n : nodes) {
                if (n.isText()) sb.append(n.text);
                else if (n.nl) sb.append('\n');
                else if ("if".equals(n.name)) {
                    if (cond(n.value, ctx.dialog, ctx.vars)) sb.append(plainOf(n.kids));
                    else if (n.elseKids != null) sb.append(plainOf(n.elseKids));
                } else if (n.name != null) sb.append(plainOf(n.kids));
            }
            return sb.toString();
        }

        TextColor col(String v, TextColor def) {
            return color(v, def, issues);
        }

        void walk(List<Node> nodes) {
            for (Node n : nodes) node(n);
        }

        void node(Node n) {
            if (n.isText()) {
                text(n.text);
                return;
            }
            if (n.nl) {
                endLine();
                return;
            }
            Style saved = st;
            Map<String, String> a = n.attrs;
            switch (n.name) {
                case "b" -> styled(n, TextDecoration.BOLD);
                case "i" -> styled(n, TextDecoration.ITALIC);
                case "u" -> styled(n, TextDecoration.UNDERLINED);
                case "s" -> styled(n, TextDecoration.STRIKETHROUGH);
                case "obf" -> styled(n, TextDecoration.OBFUSCATED);
                case "r" -> {
                    st = st.reset();
                    return;
                }
                case "h3" -> {
                    st = st.copy();
                    st.deco.add(TextDecoration.BOLD);
                    st.color = col(a.get("color"), BookComponents.INK);
                    walk(n.kids);
                }
                case "color" -> {
                    st = st.copy();
                    st.color = col(n.value, st.color);
                    walk(n.kids);
                }
                case "hover" -> {
                    st = st.copy();
                    if (n.value != null) a = merged(a, "hover", n.value);
                    HoverEvent<?> h = hover(a);
                    if (h != null) st.hover = h;
                    walk(n.kids);
                }
                case "link", "url" -> {
                    st = st.copy();
                    if (n.name.equals("url") && n.value != null) a = merged(a, "url", n.value);
                    if (!"none".equals(a.get("color"))) st.color = col(a.get("color"), BookComponents.LINK);
                    ClickEvent c = click(a);
                    if (c != null) st.click = c;
                    HoverEvent<?> h = hover(a);
                    if (h != null) st.hover = h;
                    walk(n.kids);
                }
                case "grad" -> grad(n);
                case "center" -> {
                    centerDepth++;
                    center = true;
                    walk(n.kids);
                    centerDepth--;
                    // a grid inside already went to the next line, which is outside [center]
                    if (blockDone && lineEmpty()) center = centerDepth > 0;
                }
                case "right" -> right(n);
                case "box" -> box(n);
                case "back" -> {
                    int from = cur.width();
                    segDepth++;
                    walk(n.kids);
                    segDepth--;
                    cur.sp(from - cur.width());
                }
                case "if" -> {
                    if (cond(n.value, ctx.dialog, ctx.vars)) walk(n.kids);
                    else if (n.elseKids != null) walk(n.elseKids);
                }
                case "p" -> paragraph(n);
                case "cols" -> cols(n);
                case "table" -> table(n);
                case "pics" -> pics(n);
                case "craft" -> craft(n);
                case "tooltip" -> toast(n);
                case "inv" -> inv(n);
                case "anvil", "enchant", "stonecutter", "smithing", "grindstone", "furnace", "brewing", "crafter", "hopper" -> station(n);
                case "tabs" -> tabs(n);
                case "search" -> search(n);
                case "h1" -> {
                    String s = plainOf(n.kids).trim();
                    cur.big(s, col(a.get("color"), BookComponents.TITLE));
                    center = true;
                    lineH = Math.max(lineH, 2);
                }
                case "big" -> {
                    String s = plainOf(n.kids);
                    cur.big(s, col(a.get("color"), st.color));
                    lineH = Math.max(lineH, 2);
                }
                case "h2" -> h2(n);
                case "next" -> issues.add("line " + (n.line + 1) + ": [next] outside [cols]");
                default -> leaf(n, a);
            }
            st = saved;
        }

        Map<String, String> merged(Map<String, String> a, String k, String v) {
            Map<String, String> m = new LinkedHashMap<>(a);
            m.put(k, v);
            return m;
        }

        void styled(Node n, TextDecoration d) {
            st = st.copy();
            st.deco.add(d);
            walk(n.kids);
        }

        Component comp(String s, Style style) {
            Component c = BookComponents.text(s, style.color, style.deco.toArray(TextDecoration[]::new));
            if (style.click != null) c = c.clickEvent(style.click);
            if (style.hover != null) c = c.hoverEvent(style.hover);
            return c;
        }

        void text(String s) {
            if (s.isEmpty()) return;
            boolean bold = st.bold();
            if (segDepth > 0) {
                cur.raw(comp(s, st), BookComponents.width(s, bold));
                return;
            }
            // text never leaves the page: it wraps at the last space that fits (a word longer than the page is cut)
            String rest = s;
            while (!rest.isEmpty()) {
                int free = edge() - abs();
                if (BookComponents.width(rest, bold) <= free) {
                    cur.raw(comp(rest, st), BookComponents.width(rest, bold));
                    return;
                }
                int cut = -1;
                for (int i = 1; i < rest.length(); i++) {
                    if (rest.charAt(i) != ' ') continue;
                    if (BookComponents.width(rest.substring(0, i), bold) <= free) cut = i;
                    else break;
                }
                if (cut > 0) {
                    String head = rest.substring(0, cut);
                    cur.raw(comp(head, st), BookComponents.width(head, bold));
                    rest = stripLeadingSpaces(rest.substring(cut));
                } else if (!lineEmpty()) {
                    rest = stripLeadingSpaces(rest);
                } else {
                    int k = 1;
                    while (k < rest.length() && BookComponents.width(rest.substring(0, k + 1), bold) <= free) k++;
                    String head = rest.substring(0, k);
                    cur.raw(comp(head, st), BookComponents.width(head, bold));
                    rest = rest.substring(k);
                }
                if (!rest.isEmpty()) softBreak();
            }
        }

        static String stripLeadingSpaces(String s) {
            int i = 0;
            while (i < s.length() && s.charAt(i) == ' ') i++;
            return s.substring(i);
        }

        /** A picture w px wide that does not fit in what is left of the line goes to the next one, like a word. */
        void room(int w, Map<String, String> a) {
            if (segDepth > 0 || inCell || a.containsKey("float") || lineEmpty() || abs() + w <= edge()) return;
            softBreak();
        }

        /** Wrapped text continues on the next row; a pending [br] stays for the end of the source line. */
        void softBreak() {
            int keep = br;
            br = 0;
            endLine();
            br = keep;
        }

        /** Click/hover of the current style on every part drawn since mark (pictures, skins, models...). */
        void decorate(int mark, ClickEvent click, HoverEvent<?> hover) {
            cur.decorateTail(mark, click != null ? click : st.click, hover != null ? hover : st.hover);
        }

        void leaf(Node n, Map<String, String> a) {
            if (n.name.equals("skin") && !BookComponents.skinRows(n.value).isEmpty()) room(BookComponents.skinWidth(n.value) - 1, a);
            else if (n.name.equals("model") && !BookComponents.model(n.value).frames().isEmpty()) room(BookComponents.model(n.value).width() - 1, a);
            int mark = cur.mark();
            switch (n.name) {
                case "sp" -> cur.sp(px(n.value, 0));
                case "to" -> toAbs(width(n.value, 0));
                case "br" -> br += Math.max(1, px(n.value, 1));
                case "row" -> {
                    if (!lineEmpty()) issues.add("line " + (n.line + 1) + ": [row] must be at the start of the line");
                    row = px(n.value, 0);
                }
                case "hr" -> {
                    // the divider has a fixed width: beside a picture it would run off the page, so it goes below the
                    // picture instead, and is left out when no line is left there
                    if (row < sideUntil) {
                        if (!lineEmpty()) endLine();
                        row = sideUntil;
                        base = 0;
                        sideUntil = -1;
                        if (row >= bc.pageLines()) return;
                    }
                    cur.g("divider");
                    center = true;
                }
                case "clear" -> {
                    // invisible break: what follows goes below the picture that text runs beside (on its own line it
                    // takes no line of its own there); with no such picture it is just a line break
                    if (row < sideUntil) {
                        if (!lineEmpty()) {
                            endLine();
                            row = sideUntil;
                        } else row = sideUntil - 1;
                        base = 0;
                        sideUntil = -1;
                        sideRight = null;
                    }
                }
                case "leader" -> cur.leader(width(n.value, w - 14) - base, col(a.get("color"), BookComponents.UNDISCOVERED));
                case "rule" -> cur.rule(width(a.getOrDefault("w", n.value), w - 2), col(a.get("color"), BookComponents.TABLE_BORDER));
                case "toprule" -> cur.topRule(width(a.getOrDefault("w", n.value), w - 2), col(a.get("color"), BookComponents.TABLE_BORDER));
                case "fill" -> cur.fill(width(a.getOrDefault("w", n.value), w - 2), col(a.get("color"), BookComponents.TABLE_LIGHT));
                case "cell" -> cur.cell(width(a.getOrDefault("w", n.value), w - 2), col(a.get("fill"), null),
                        col(a.get("border"), BookComponents.TABLE_BORDER));
                case "tallcell" -> cur.tallCell(width(a.getOrDefault("w", n.value), w - 2), col(a.get("fill"), BookComponents.TAB_IDLE),
                        col(a.get("border"), BookComponents.TABLE_BORDER));
                case "sides" -> cur.sides(width(a.getOrDefault("w", n.value), w - 2), col(a.get("color"), BookComponents.TABLE_BORDER));
                case "bar" -> bar(n, a);
                case "img" -> image(n.value, a);
                case "frame" -> frame(n, a);
                case "skin" -> {
                    String s = n.value;
                    if (BookComponents.skinRows(s).isEmpty()) {
                        issues.add("unknown skin '" + s + "'");
                        return;
                    }
                    cur.skin(s, hoverComp(a));
                    decorate(mark, click(a), null);
                    int lines = (7 - BookComponents.skinScale(s) + BookComponents.skinHeight(s) + 8) / 9;
                    if (a.containsKey("side")) side(a, lines, mark, BookComponents.skinWidth(s));
                    else if (!a.containsKey("float")) lineH = Math.max(lineH, lines);
                }
                case "model" -> {
                    BookComponents.Model m = BookComponents.model(n.value);
                    if (m.frames().isEmpty()) {
                        issues.add("unknown model '" + n.value + "'");
                        return;
                    }
                    boolean anim = a.containsKey("anim");
                    if (anim && m.frames().size() > 1) ctx.animated = true;
                    cur.model(n.value, anim ? -1 : Math.max(0, px(a.get("frame"), 0)), hoverComp(a));
                    decorate(mark, click(a), null);
                    int lines = (4 + m.height() + 8) / 9;
                    if (a.containsKey("side")) side(a, lines, mark, m.width());
                    else if (!a.containsKey("float")) lineH = Math.max(lineH, lines);
                }
                case "sprite" -> {
                    Optional<Component> sp = BookComponents.atlasSprite(a.getOrDefault("atlas", "minecraft:items"),
                            n.value == null ? a.getOrDefault("id", "") : n.value);
                    sp.ifPresent(c -> {
                        room(px(a.get("w"), 9) - 1, a);
                        HoverEvent<?> h = hover(a);
                        cur.raw(h != null ? c.hoverEvent(h) : c, px(a.get("w"), 9));
                    });
                }
                case "toggle" -> {
                    String var = a.get("var");
                    boolean on = var != null ? ctx.vars.getOrDefault(var, false)
                            : n.value != null && (n.value.equalsIgnoreCase("on") || n.value.equalsIgnoreCase("yes") || n.value.equalsIgnoreCase("si") || n.value.equalsIgnoreCase("sí"));
                    ClickEvent c = click(a);
                    if (c == null && var != null) c = ctx.actions.action("toggle:" + var, ctx.pageId);
                    if (c == null) c = st.click;
                    HoverEvent<?> h = hover(a);
                    if (h == null) h = st.hover;
                    String s = on ? (lang.startsWith("es") ? "[SÍ]" : "[YES]") : "[NO]";
                    toAbs(edge() - BookComponents.width(s, true) - 1);
                    Component comp = BookComponents.text(s, on ? BookComponents.OK : BookComponents.BAD, TextDecoration.BOLD);
                    if (c != null) comp = comp.clickEvent(c);
                    if (h != null) comp = comp.hoverEvent(h);
                    cur.raw(comp, BookComponents.width(s, true));
                }
                default -> issues.add("line " + (n.line + 1) + ": the tag [" + n.name + "] does nothing here");
            }
        }

        static final Key COUNT_SHADOW = Key.key("bookui", "count_sh");

        /**
         * Stack count over a picture, like the game: white digits with a dark shadow 1 px right and down. l: the line,
         * last: column (in l) of the picture's last pixel; small = the 3x5 digits whose bottom is row b (7 or 8) of the
         * line, else the game's digits (rows 0-6 of the line). The pen of l is left where it was.
         */
        void countOn(Line l, String str, int last, boolean small, int b, boolean outline) {
            int from = l.width(), w = small ? 4 * str.length() : BookComponents.width(str, false), pen = last + 2 - w;
            TextColor dark = TextColor.color(0x3F3F3F);
            java.util.function.Function<TextColor, Component> same = c -> (small
                    ? Component.text(str).font(Key.key("bookui", "count_s" + b)).color(c)
                    : BookComponents.text(str, c)).decoration(TextDecoration.BOLD, false);
            Component down = Component.text(str).font(small ? Key.key("bookui", "count_s" + (b + 1)) : COUNT_SHADOW).color(dark)
                    .decoration(TextDecoration.BOLD, false);
            l.sp(pen - l.width());
            if (outline) {
                // on the page: a dark outline all round (a shadow alone does not read on the parchment)
                l.sp(-1).raw(same.apply(dark), w).sp(2 - w).raw(same.apply(dark), w).sp(-1 - w);
                l.raw(Component.text(str).font(small ? Key.key("bookui", "count_s" + (b - 1)) : Key.key("bookui", "count_up"))
                        .color(dark).decoration(TextDecoration.BOLD, false), w).sp(-w);
                l.raw(down, w).sp(-w);
            } else l.sp(1).raw(down, w).sp(-w - 1);
            l.raw(same.apply(NamedTextColor.WHITE), w);
            l.sp(from - l.width());
        }

        /** count= of a picture drawn at `at` (cur), iw px wide, from row `top` of its line, h px tall. */
        void picCount(Map<String, String> a, int at, int zx, int iw, int top, int h) {
            String str = a.getOrDefault("count", "").trim();
            if (str.isEmpty()) return;
            if (segDepth > 0) {
                issues.add("count '" + str + "' ignored: pictures have no count inside a table");
                return;
            }
            if (!str.matches("\\d{1,3}")) {
                issues.add("count '" + str + "' is not a number from 1 to 999");
                return;
            }
            int bottom = top + h - 1;
            boolean small = h <= 12;
            int kb = small ? Math.floorDiv(bottom, 9) : Math.max(0, Math.round((bottom - 6) / 9f)), b = bottom - 9 * kb >= 8 ? 8 : 7;
            Line l = bc.line();
            countOn(l, str, iw - 1, small, b, true);
            under.add(new Under(kb, zx, l));
        }

        void image(String name, Map<String, String> a) {
            if (name == null || name.isEmpty()) {
                issues.add("[img] without a name");
                return;
            }
            name = BookComponents.variant(name, a);
            String size = a.get("size");
            if (size != null && !size.isBlank()) {
                String sized = BookComponents.sizedPic(name, size.trim());
                if (sized == null) {
                    issues.add("size " + size.trim() + " not available for '" + name + "' (sizes: 8 16 24 32 48 64; "
                            + "your own pictures, from 8 to 160; mobs and models have a fixed size)");
                } else name = sized;
            }
            if (ImageGlyphManager.known(name)) room(bc.glyphs().advance(name) - 1, a);
            else if (BookComponents.hasPic(name)) room(BookComponents.picWidth(name) - 1, a);
            int mark = cur.mark();
            TextColor tint = col(a.getOrDefault("tint", a.get("color")), NamedTextColor.WHITE);
            Component hover = hoverComp(a);
            boolean floating = a.containsKey("float");
            int zx = abs();
            ClickEvent click = click(a);
            java.util.function.BiConsumer<Integer, Integer> zone = (zw, lines) -> {
                if (!floating && segDepth == 0 && lines > 1 && (hover != null || click != null)) zones.add(new Zone(zx, zw, lines, click, hover));
            };
            if (ImageGlyphManager.known(name)) {
                if (a.containsKey("obf")) {
                    Component c = bc.glyphs().component(name, tint).decoration(TextDecoration.OBFUSCATED, true);
                    if (hover != null) c = c.hoverEvent(HoverEvent.showText(hover));
                    cur.raw(c, bc.glyphs().advance(name));
                } else {
                    cur.g(name, tint, null, hover);
                }
                decorate(mark, click, null);
                ImageGlyphManager.Glyph g = bc.glyphs().glyph(name);
                int adv = bc.glyphs().advance(name);
                picCount(a, cur.width() - adv, zx, adv - 1, 7 - g.ascent(), g.height());
                zone.accept(bc.glyphs().advance(name), bc.glyphs().glyph(name).linesCovered());
                if (a.containsKey("side")) side(a, bc.glyphs().glyph(name).linesCovered(), mark, bc.glyphs().advance(name));
                else if (!floating) lineH = Math.max(lineH, bc.glyphs().glyph(name).linesCovered());
                return;
            }
            if (BookComponents.hasPic(name)) {
                if (BookComponents.isAnimated(name)) ctx.animated = true;
                cur.pic(name, tint, hover, a.containsKey("slot"), ctx.glintFrame);
                decorate(mark, click, null);
                picCount(a, cur.width() - BookComponents.picWidth(name), zx, BookComponents.picWidth(name) - 1, 0, BookComponents.picHeight(name));
                zone.accept(BookComponents.picWidth(name), BookComponents.picLines(name));
                if (a.containsKey("side")) side(a, BookComponents.picLines(name), mark, BookComponents.picWidth(name));
                else if (!floating) lineH = Math.max(lineH, BookComponents.picLines(name));
                return;
            }
            issues.add("unknown picture '" + name + "'");
        }

        private boolean inCell;            // drawing a table cell: its row is always one line tall

        /** [frame=cuadrado|redondo|puntas icon= color= size=]: an advancement frame that behaves like an [img]. */
        void frame(Node n, Map<String, String> a) {
            if (inCell) {
                issues.add("frame ignored: they do not fit inside a table (each row is one line tall)");
                return;
            }
            Framed f = Framed.of(n, issues, v -> col(v, NamedTextColor.WHITE));
            room(BookComponents.FRAME_SIZES[f.k()], a);
            int mark = cur.mark(), zx = abs(), size = BookComponents.FRAME_SIZES[f.k()], lines = (size + 8) / 9;
            Component hover = hoverComp(a);
            ClickEvent click = click(a);
            boolean floating = a.containsKey("float");
            if (f.icon() != null && BookComponents.isAnimated(f.icon())) ctx.animated = true;
            cur.frame(f.shape(), f.k(), f.white(), f.color(), f.icon(), f.tint(), ctx.glintFrame);
            decorate(mark, click, hover == null ? null : HoverEvent.showText(hover));
            picCount(a, cur.width() - size - 1, zx, size - 2, 0, size - 2);
            if (!floating && segDepth == 0 && (hover != null || click != null)) zones.add(new Zone(zx, size + 1, lines, click, hover));
            if (a.containsKey("side")) side(a, lines, mark, size + 1);
            else if (!floating) lineH = Math.max(lineH, lines);
        }

        // -------------------------------------------------------------- clicks and hovers

        ClickEvent click(Map<String, String> a) {
            if (a.containsKey("page")) {
                String v = a.get("page");
                Integer num = v.matches("\\d+") ? Integer.valueOf(v) : ctx.numbers.get(v);
                if (num == null) {
                    issues.add("unknown page '" + v + "'");
                    return null;
                }
                return ClickEvent.changePage(num);
            }
            if (a.containsKey("cmd")) return ClickEvent.runCommand(a.get("cmd"));
            if (a.containsKey("url")) return ClickEvent.openUrl(a.get("url"));
            if (a.containsKey("copy")) return ClickEvent.copyToClipboard(a.get("copy"));
            if (a.containsKey("suggest")) return ClickEvent.suggestCommand(a.get("suggest"));
            if (a.containsKey("show")) return ctx.actions.action("show:" + a.get("show"), ctx.pageId);
            if (a.containsKey("action")) return ctx.actions.action(a.get("action"), ctx.pageId);
            return null;
        }

        HoverEvent<?> hover(Map<String, String> a) {
            if (a.containsKey("item")) return HoverEvent.showItem(Key.key(a.get("item")), 1);
            Component c = hoverComp(a);
            return c == null ? null : HoverEvent.showText(c);
        }

        Component hoverComp(Map<String, String> a) {
            String h = a.get("hover");
            if (h == null || h.isEmpty()) return null;
            if (h.startsWith("@")) {
                String m = macros.get(h.substring(1));
                if (m == null) {
                    issues.add("unknown hover macro '" + h + "'");
                    return null;
                }
                h = expand(m, 0, 0);
            }
            return inline(h, ctx, issues);
        }

        // -------------------------------------------------------------- inline layouts

        void grad(Node n) {
            String s = plainOf(n.kids);
            String[] c = n.value == null ? new String[0] : n.value.split(",");
            TextColor from = col(c.length > 0 ? c[0] : null, BookComponents.TITLE), to = col(c.length > 1 ? c[1] : null, from);
            Component g = BookComponents.gradient(s, from.value(), to.value(), st.deco.toArray(TextDecoration[]::new));
            if (st.click != null) g = g.clickEvent(st.click);
            if (st.hover != null) g = g.hoverEvent(st.hover);
            cur.c(g, s, st.bold());
        }

        /** [right]: what is inside ends at the right edge (1 px air), on every line it spans. */
        void right(Node n) {
            // a whole right-aligned line (the editor's "align right"): aligned when the line ends, like [center], so
            // long text wraps and pictures stay on the page
            if (!n.attrs.containsKey("at") && n.value == null && lineEmpty()) {
                rightDepth++;
                rightAlign = true;
                walk(n.kids);
                rightDepth--;
                if (blockDone && lineEmpty()) rightAlign = rightDepth > 0;
                return;
            }
            int edge = n.attrs.containsKey("at") ? width(n.attrs.get("at"), w) : w - px(n.value, 1);
            int mark = cur.mark(), from = cur.width();
            segDepth++;
            for (Node k : n.kids) {
                if (k.nl) {
                    placeRight(mark, from, edge);
                    endLine();
                    mark = cur.mark();
                    from = cur.width();
                } else node(k);
            }
            segDepth--;
            placeRight(mark, from, edge);
        }

        void placeRight(int mark, int from, int edge) {
            int segW = cur.width() - from, shift = edge - base - segW - from;
            if (shift < 0) cur.issue("overlap: right-aligned text needs " + (-shift) + " px more");
            cur.shiftTail(mark, shift);
        }

        /** [box=N align=center]: fixed-width box, content aligned inside; the cursor ends at its right edge. */
        void box(Node n) {
            int bw = px(n.value != null ? n.value : n.attrs.get("w"), 0);
            int mark = cur.mark(), from = cur.width();
            segDepth++;
            walk(n.kids);
            segDepth--;
            int segW = cur.width() - from;
            String al = n.attrs.getOrDefault("align", "left");
            int shift = al.equals("center") ? (bw - segW) / 2 : al.equals("right") ? bw - segW : 0;
            cur.shiftTail(mark, shift);
            cur.sp(from + bw - cur.width());
        }

        void h2(Node n) {
            String up = plainOf(n.kids).trim().toUpperCase(Locale.ROOT);
            int[] cps = up.codePoints().toArray();
            int tw = -1;
            for (int cp : cps) tw += BookComponents.width(new String(Character.toChars(cp)), true) + 1;
            cur.rule(tw, col(n.attrs.get("line"), BookComponents.ACCENT));
            TextColor c = col(n.attrs.get("color"), BookComponents.TITLE);
            for (int i = 0; i < cps.length; i++) {
                cur.t(new String(Character.toChars(cps[i])), c, TextDecoration.BOLD);
                if (i < cps.length - 1) cur.sp(1);
            }
            center = true;
        }

        /** Styled words of a paragraph: {text, style}. Whitespace separates words; a space takes the next word's style. */
        void words(List<Node> nodes, List<Object[]> out) {
            for (Node k : nodes) {
                if (k.isText() || k.nl) {
                    String t = k.nl ? " " : k.text;
                    StringBuilder word = new StringBuilder();
                    for (int i = 0; i < t.length(); i++) {
                        char c = t.charAt(i);
                        if (Character.isWhitespace(c)) {
                            if (!word.isEmpty()) out.add(new Object[]{word.toString(), st});
                            word.setLength(0);
                            out.add(null);   // break opportunity
                        } else word.append(c);
                    }
                    if (!word.isEmpty()) out.add(new Object[]{word.toString(), st});
                    continue;
                }
                Style saved = st;
                switch (k.name) {
                    case "b" -> { st = st.copy(); st.deco.add(TextDecoration.BOLD); }
                    case "i" -> { st = st.copy(); st.deco.add(TextDecoration.ITALIC); }
                    case "u" -> { st = st.copy(); st.deco.add(TextDecoration.UNDERLINED); }
                    case "s" -> { st = st.copy(); st.deco.add(TextDecoration.STRIKETHROUGH); }
                    case "obf" -> { st = st.copy(); st.deco.add(TextDecoration.OBFUSCATED); }
                    case "r" -> {
                        st = st.reset();
                        continue;
                    }
                    case "color" -> { st = st.copy(); st.color = col(k.value, st.color); }
                    case "hover" -> { st = st.copy(); st.hover = hover(k.value != null ? merged(k.attrs, "hover", k.value) : k.attrs); }
                    case "link", "url" -> {
                        st = st.copy();
                        Map<String, String> a = k.name.equals("url") && k.value != null ? merged(k.attrs, "url", k.value) : k.attrs;
                        if (!"none".equals(a.get("color"))) st.color = col(a.get("color"), BookComponents.LINK);
                        ClickEvent c = click(a);
                        if (c != null) st.click = c;
                        HoverEvent<?> h = hover(a);
                        if (h != null) st.hover = h;
                    }
                    case "if" -> {
                        if (cond(k.value, ctx.dialog, ctx.vars)) words(k.kids, out);
                        else if (k.elseKids != null) words(k.elseKids, out);
                        continue;
                    }
                    default -> issues.add("line " + (k.line + 1) + ": [" + k.name + "] cannot be used inside [p]");
                }
                words(k.kids, out);
                st = saved;
            }
        }

        /** Wrapped paragraph in [x, x + w): first line on this line, the rest on the lines below (same x). */
        void paragraph(Node n) {
            Map<String, String> a = n.attrs;
            int x = a.containsKey("x") ? px(a.get("x"), 0) : abs();
            int pw = a.containsKey("w") ? width(a.get("w"), w - x) : w - x;
            String al = a.getOrDefault("align", "left");
            List<Object[]> ws = new ArrayList<>();
            words(n.kids, ws);
            // greedy wrap, exactly like BookComponents.wrap: a word goes down when the line would be wider than pw
            List<List<Object[]>> lines = new ArrayList<>();
            List<Object[]> line = new ArrayList<>();
            int lw = 0;
            // pieces with no space between them ("[b]word[/b].") are one word: they wrap together and get no space
            List<List<Object[]>> groups = new ArrayList<>();
            for (int i = 0; i < ws.size(); i++) {
                if (ws.get(i) == null) continue;
                if (i == 0 || ws.get(i - 1) == null) groups.add(new ArrayList<>());
                groups.get(groups.size() - 1).add(ws.get(i));
            }
            for (List<Object[]> g : groups) {
                int ww = 0;
                for (Object[] word : g) ww += BookComponents.width((String) word[0], ((Style) word[1]).bold());
                int add = line.isEmpty() ? ww : BookComponents.width(" ", ((Style) g.get(0)[1]).bold()) + ww;
                if (!line.isEmpty() && lw + add > pw) {
                    lines.add(line);
                    line = new ArrayList<>();
                    lw = ww;
                } else lw += add;
                for (int i = 0; i < g.size(); i++) line.add(new Object[]{g.get(i)[0], g.get(i)[1], i > 0});
            }
            if (!line.isEmpty()) lines.add(line);
            for (int i = 0; i < lines.size(); i++) {
                Line seg = bc.line();
                Style runStyle = null;
                StringBuilder run = new StringBuilder();
                for (int k = 0; k < lines.get(i).size(); k++) {
                    Object[] word = lines.get(i).get(k);
                    Style s = (Style) word[1];
                    if (runStyle != null && !same(runStyle, s)) {
                        seg.raw(comp(run.toString(), runStyle), BookComponents.width(run.toString(), runStyle.bold()));
                        run.setLength(0);
                    }
                    runStyle = s;
                    if (k > 0 && !(boolean) word[2]) run.append(' ');
                    run.append((String) word[0]);
                }
                if (runStyle != null) seg.raw(comp(run.toString(), runStyle), BookComponents.width(run.toString(), runStyle.bold()));
                int tw = seg.width();
                int at = al.equals("center") ? x + (pw - tw) / 2 : al.equals("right") ? x + pw - tw : x;
                if (i == 0) {
                    toAbs(at);
                    cur.append(seg);
                } else {
                    put(row + i, x0 + at, seg);
                }
            }
            lineH = Math.max(lineH, lines.size());
        }

        boolean same(Style a, Style b) {
            return Objects.equals(a.color, b.color) && a.deco.equals(b.deco) && Objects.equals(a.click, b.click)
                    && Objects.equals(a.hover, b.hover);
        }

        void links(List<Node> nodes, List<Node> out) {
            for (Node k : nodes) {
                if ("link".equals(k.name)) out.add(k);
                else if ("if".equals(k.name)) {
                    if (cond(k.value, ctx.dialog, ctx.vars)) links(k.kids, out);
                    else if (k.elseKids != null) links(k.elseKids, out);
                }
            }
        }

        /** [cols=N]A[next]B[/cols]: N regions of equal width, each with its own lines; as tall as the tallest. */
        void cols(Node n) {
            List<List<Node>> parts = new ArrayList<>();
            parts.add(new ArrayList<>());
            for (Node k : n.kids) {
                if ("next".equals(k.name)) parts.add(new ArrayList<>());
                else parts.get(parts.size() - 1).add(k);
            }
            int count = Math.max(parts.size(), px(n.value, parts.size()));
            int cw = w / count, used = 1;
            for (int i = 0; i < parts.size(); i++) {
                R sub = new R(ctx, canvas, x0 + i * cw, cw, row, issues);
                sub.st = st.copy();
                sub.walk(parts.get(i));
                sub.finish();
                used = Math.max(used, sub.row - row);
            }
            placed = true;
            lineH = Math.max(lineH, used);
        }

        /**
         * [table]: markdown rows "| a | b |"; a row of dashes sets the alignment. Cells hold styled text and pictures
         * like any line (no wrapping); :si: / :no: anywhere in a cell are the check and cross icons.
         */
        void table(Node n) {
            List<List<Node>> lines = new ArrayList<>();
            lines.add(new ArrayList<>());
            flatRows(n.kids, lines);
            char[] align = null;
            List<List<List<Node>>> rows = new ArrayList<>();
            for (List<Node> l : lines) {
                if (!cellPlain(l).startsWith("|")) continue;
                List<List<Node>> cells = new ArrayList<>();
                cells.add(new ArrayList<>());
                for (Node k : l) {
                    if (!k.isText()) {
                        cells.get(cells.size() - 1).add(k);
                        continue;
                    }
                    String[] parts = k.text.split("\\|", -1);
                    for (int i = 0; i < parts.length; i++) {
                        if (i > 0) cells.add(new ArrayList<>());
                        if (!parts[i].isEmpty()) cells.get(cells.size() - 1).add(textNode(k, parts[i]));
                    }
                }
                cells.remove(0);
                if (cells.size() > 1 && cellPlain(cells.get(cells.size() - 1)).isEmpty()) cells.remove(cells.size() - 1);
                String first = cells.isEmpty() ? "" : cellPlain(cells.get(0));
                if (first.matches(":?-+:?")) {
                    align = new char[cells.size()];
                    for (int i = 0; i < cells.size(); i++) {
                        String c = cellPlain(cells.get(i));
                        boolean lft = c.startsWith(":"), rt = c.endsWith(":");
                        align[i] = lft && rt ? 'c' : rt ? 'r' : 'l';
                    }
                } else rows.add(cells);
            }
            if (rows.isEmpty()) return;
            int total = width(n.attrs.get("w"), w - 2), cols = rows.get(0).size(), tx = x0;
            List<List<Line>> drawn = new ArrayList<>();
            for (int ri = 0; ri < rows.size(); ri++) {
                List<Line> r = new ArrayList<>();
                for (List<Node> c : rows.get(ri)) r.add(cellLine(c, ri == 0));
                drawn.add(r);
            }
            int[] cw = new int[cols];
            for (List<Line> r : drawn) for (int i = 0; i < cols && i < r.size(); i++) cw[i] = Math.max(cw[i], r.get(i).width() + 8);
            if (row < sideUntil) {
                // beside a picture: in the gap when it fits there, else below the picture
                int avail = edge() - base - 2, natural = 0;
                for (int c : cw) natural += c;
                if (!n.attrs.containsKey("w") && natural <= avail) {
                    total = avail;
                    tx = x0 + base;
                } else {
                    if (!lineEmpty()) endLine();
                    row = sideUntil;
                    base = 0;
                    sideUntil = -1;
                }
            }
            int used = 0;
            for (int i = 0; i < cols - 1; i++) used += cw[i];
            if (used + cw[cols - 1] > total) bc.warnings().add("table table is wider than the page (" + (used + cw[cols - 1]) + " > " + total + " px)");
            cw[cols - 1] = total - used;
            for (int ri = 0; ri < drawn.size(); ri++) {
                List<Line> r = drawn.get(ri);
                TextColor fill = ri == 0 ? BookComponents.TABLE_HEAD : (ri % 2 == 1 ? BookComponents.TABLE_LIGHT : BookComponents.TABLE_MID);
                Line l = bc.line();
                int x = 0;
                for (int i = 0; i < cols; i++) {
                    l.to(x).cell(cw[i] + (i < cols - 1 ? 1 : 0), fill, BookComponents.TABLE_BORDER);
                    Line cl = i < r.size() ? r.get(i) : null;
                    int tw = cl == null ? 0 : cl.width();
                    char al = align != null && i < align.length ? align[i] : 'l';
                    // 3 px of air between the border and the ink on both sides (text width includes 1 px trailing gap)
                    l.to(al == 'c' ? x + 1 + (cw[i] - tw) / 2 : al == 'r' ? x + cw[i] - 3 - tw : x + 4);
                    if (cl != null) l.append(cl);
                    x += cw[i];
                }
                put(row + ri, tx, l.to(total));
            }
            lineH = Math.max(lineH, drawn.size());
        }

        /** Table lines with the [if] blocks that apply to this edition opened up. */
        private void flatRows(List<Node> kids, List<List<Node>> lines) {
            for (Node k : kids) {
                if ("if".equals(k.name)) {
                    List<Node> b = cond(k.value, ctx.dialog, ctx.vars) ? k.kids : k.elseKids;
                    if (b != null) flatRows(b, lines);
                } else if (k.nl) lines.add(new ArrayList<>());
                else lines.get(lines.size() - 1).add(k);
            }
        }

        private static String cellPlain(List<Node> c) {
            StringBuilder sb = new StringBuilder();
            for (Node k : c) sb.append(k.isText() ? k.text : "\u0001");
            return sb.toString().trim();
        }

        private static Node textNode(Node like, String text) {
            Node t = new Node();
            t.text = text;
            t.line = like.line;
            return t;
        }

        /** One table cell drawn on its own line: header cells white and bold, the others ink. */
        Line cellLine(List<Node> nodes, boolean head) {
            List<Node> out = new ArrayList<>();
            for (Node k : nodes) {
                if (!k.isText()) {
                    out.add(k);
                    continue;
                }
                for (String t : k.text.split("(?=:si:|:no:)|(?<=:si:|:no:)")) {
                    if (t.equals(":si:") || t.equals(":no:")) {
                        Node img = new Node();
                        img.name = "img";
                        img.value = t.equals(":si:") ? "icon_check" : "icon_cross";
                        img.line = k.line;
                        out.add(img);
                    } else if (!t.isEmpty()) out.add(textNode(k, t));
                }
            }
            if (!out.isEmpty() && out.get(0).isText()) out.set(0, textNode(out.get(0), out.get(0).text.replaceAll("^\\s+", "")));
            int z = out.size() - 1;
            if (z >= 0 && out.get(z).isText()) out.set(z, textNode(out.get(z), out.get(z).text.replaceAll("\\s+$", "")));
            out.removeIf(k -> k.isText() && k.text.isEmpty());
            Line keep = cur;
            Style saved = st;
            int lh = lineH, zl = zones.size();
            cur = bc.line();
            st = new Style();
            if (head) {
                st.color = NamedTextColor.WHITE;
                st.deco.add(TextDecoration.BOLD);
            }
            inCell = true;
            segDepth++;
            walk(out);
            segDepth--;
            inCell = false;
            Line l = cur;
            cur = keep;
            st = saved;
            lineH = lh;
            while (zones.size() > zl) zones.remove(zones.size() - 1);
            return l;
        }

        String pretty(String name) {
            String s = name.substring(name.lastIndexOf('/') + 1).replace("*", " (encantado)").replace('_', ' ').replace('-', ' ');
            if (s.isEmpty()) return name;
            return Character.toUpperCase(s.charAt(0)) + s.substring(1);
        }

        int align(String v, int x, int room, int iw) {
            return switch (v == null ? "center" : v) {
                case "left" -> x;
                case "right" -> x + room - iw;
                default -> x + (room - iw) / 2;
            };
        }

        /** Pictures left to right; one that does not fit goes to the next row (never shrunk). */
        void pics(Node n) {
            Map<String, String> a = n.attrs;
            int gap = px(a.getOrDefault("gap", n.value), 6);
            List<String> names = new ArrayList<>();
            for (String s : plainOf(n.kids).trim().split("\\s+")) {
                if (s.isEmpty()) continue;
                if (!BookComponents.hasPic(s)) issues.add("unknown picture '" + s + "'");
                else names.add(s);
            }
            List<int[]> spans = new ArrayList<>();
            int i = 0;
            while (i < names.size()) {
                int j = i, sw = BookComponents.picWidth(names.get(i)), lines = BookComponents.picLines(names.get(i));
                while (j + 1 < names.size() && sw + gap + BookComponents.picWidth(names.get(j + 1)) <= w) {
                    j++;
                    sw += gap + BookComponents.picWidth(names.get(j));
                    lines = Math.max(lines, BookComponents.picLines(names.get(j)));
                }
                spans.add(new int[]{i, j, sw, lines});
                i = j + 1;
            }
            int blockW = 0;
            for (int[] sp : spans) blockW = Math.max(blockW, sp[2]);
            int bx = align(a.get("block"), 0, w, blockW), r = row;
            boolean hovers = !"none".equals(a.get("hover"));
            for (int[] sp : spans) {
                int x = align(a.get("rows"), bx, blockW, sp[2]);
                for (int k = sp[0]; k <= sp[1]; k++) {
                    String nm = names.get(k);
                    if (BookComponents.isAnimated(nm)) ctx.animated = true;
                    Component h = hovers ? BookComponents.hoverLines(BookComponents.text(pretty(nm), BookComponents.ACCENT, TextDecoration.BOLD),
                            BookComponents.text(nm.endsWith("*") ? "enchanted" : nm.startsWith(DynamicAssets.OWN) ? "author's picture" : "game texture",
                                    BookComponents.MUTED)) : null;
                    put(r, x0 + x, bc.line().pic(nm, NamedTextColor.WHITE, h, false, ctx.glintFrame));
                    x += BookComponents.picWidth(nm) + gap;
                }
                r += sp[3];
            }
            lineH = Math.max(lineH, r - row);
        }

        /** Crafting grid: 9 names (- = empty), "->", result. 108 px wide, 6 lines. */
        /** One slot item: a picture name and the attributes of its [img] (hover, count). */
        record Item(String name, Map<String, String> attrs) {
        }

        /** Slots of a [craft] / [inv] body: plain names, '-' or '.' = empty, or [img=name* hover=".." count=N]. */
        void slotTokens(List<Node> nodes, List<Object> out) {
            for (Node n : nodes) {
                if (n.isText()) {
                    for (String w : n.text.trim().split("\\s+")) if (!w.isEmpty() && !w.equals("/")) out.add(w);
                } else if (n.nl) {
                    continue;
                } else if ("img".equals(n.name)) {
                    out.add(new Item(n.value == null ? "" : n.value, n.attrs));
                } else if ("if".equals(n.name)) {
                    if (cond(n.value, ctx.dialog, ctx.vars)) slotTokens(n.kids, out);
                    else if (n.elseKids != null) slotTokens(n.elseKids, out);
                } else if (n.name != null) slotTokens(n.kids, out);
            }
        }

        record Slots(List<Item> items, Item result) {
        }

        Slots slotItems(Node n) {
            List<Object> toks = new ArrayList<>();
            slotTokens(n.kids, toks);
            List<Item> items = new ArrayList<>();
            Item result = null;
            boolean res = false;
            for (Object t : toks) {
                if ("->".equals(t) || "=".equals(t)) {
                    res = !"inv".equals(n.name) && !"hopper".equals(n.name) && !"brewing".equals(n.name);
                    continue;
                }
                Item v;
                if (t instanceof String str) v = str.equals("-") || str.equals(".") ? null : new Item(str, Map.of());
                else v = (Item) t;
                if (v != null && !BookComponents.hasPic(v.name())) {
                    issues.add("unknown picture '" + v.name() + "'");
                    v = null;
                }
                if (res) result = v;
                else items.add(v);
            }
            return new Slots(items, result);
        }

        static String gridName(Node n) {
            return switch (n.name) {
                case "craft" -> "the crafting table";
                case "anvil" -> "the anvil";
                case "enchant" -> "the enchanting table";
                case "stonecutter" -> "the stonecutter";
                case "smithing" -> "the smithing table";
                case "grindstone" -> "the grindstone";
                case "furnace" -> "the furnace";
                case "brewing" -> "the brewing stand";
                case "crafter" -> "the crafter";
                case "hopper" -> "the hopper";
                default -> "the inventory";
            };
        }

        /** size=s|m|l -> lines per slot (9, 18 or 27 px). */
        int slotLines(Node n) {
            String z = n.attrs.getOrDefault("size", "m").toLowerCase(Locale.ROOT);
            if (z.equals("l") && !"inv".equals(n.name)) {
                issues.add(gridName(n) + " does not fit in the page in size L: drawn in M");
                return 2;
            }
            return z.equals("s") ? 1 : z.equals("l") ? 3 : 2;
        }

        /** Left edge of a grid wpx wide, like a picture: [center] / [right] of its line, or the right edge with side=left. */
        int alignX(Node n, int wpx, int from, int room) {
            if (n.attrs.containsKey("x")) return px(n.attrs.get("x"), 0);
            String sv = n.attrs.getOrDefault("side", "").toLowerCase(Locale.ROOT);
            if (n.attrs.containsKey("side") && (sv.equals("left") || sv.equals("izquierda"))) return from + room - 1 - wpx;
            if (center) return from + Math.max(0, (room - wpx) / 2);
            if (rightAlign) return from + Math.max(0, room - 1 - wpx);
            return from;
        }

        record At(int x, int k, boolean beside) {
        }

        /**
         * Where a grid goes: beside a picture when it fits in the gap, else below it; smaller sizes are tried when
         * the asked one does not fit in the rest of the page. dims(k) = {width px, lines}. Null = it does not fit.
         */
        At placeSlots(Node n, int k0, java.util.function.IntFunction<int[]> dims) {
            // with text beside it, a size that leaves at least 30 px for the text is preferred (else one letter per line)
            int textRoom = n.attrs.containsKey("side") && row >= sideUntil ? px(n.attrs.get("gap"), 3) + 30 : 0;
            for (int room : textRoom > 0 ? new int[] {textRoom, 0} : new int[] {0}) for (int k = k0; k >= 1; k--) {
                int[] d = dims.apply(k);
                if (row < sideUntil) {
                    int avail = edge() - base;
                    if (d[0] <= avail && row + d[1] <= bc.pageLines()) return new At(alignX(n, d[0], base, avail), k, true);
                }
                int top = row < sideUntil ? sideUntil : row;
                if (d[0] + room <= w && top + d[1] <= bc.pageLines()) {
                    belowSide();
                    return new At(alignX(n, d[0], 0, w), k, false);
                }
            }
            issues.add(gridName(n)
                    + " does not fit in the rest of the page (not even in size S): move it to another page");
            return null;
        }

        /** After a grid: it takes its lines, or with side / side=left the text that follows runs beside it. */
        void slotsDone(Node n, At at, int wpx, int h) {
            if (!n.attrs.containsKey("side") || at.beside() || segDepth > 0) {
                // like a picture without side: what follows on the same line goes below it
                lineH = Math.max(lineH, h);
                endLine();
                blockDone = true;
                return;
            }
            String v = n.attrs.getOrDefault("side", "").trim().toLowerCase(Locale.ROOT);
            boolean left = v.equals("left") || v.equals("izquierda");
            int gap = px(n.attrs.getOrDefault("gap", left || v.equals("right") || v.isEmpty() ? null : v), 3);
            sideUntil = row + h;
            if (left) {
                sideIndent = 0;
                sideRight = at.x() - gap;
            } else {
                sideIndent = at.x() + wpx + gap;
                sideRight = null;
            }
            if (cur.isEmpty()) base = sideIndent;
        }

        /** Below a picture that text runs beside. */
        void belowSide() {
            if (row >= sideUntil) return;
            if (!lineEmpty()) endLine();
            row = sideUntil;
            base = 0;
            sideUntil = -1;
        }

        /** [inv cols=5 rows=2 size=m]: grid of inventory slots with the items in order. */
        void inv(Node n) {
            List<Item> items = slotItems(n).items();
            int k0 = slotLines(n);
            int max = Math.max(1, w / (9 * k0));
            int cols = Math.max(1, px(n.attrs.get("cols"), Math.min(max, Math.max(1, items.size()))));
            int rows = Math.max(1, px(n.attrs.get("rows"), (items.size() + cols - 1) / cols));
            At at = placeSlots(n, k0, k -> new int[] {cols * 9 * k, rows * k});
            if (at == null) return;
            int s = 9 * at.k();
            boolean frame = !"none".equals(n.attrs.get("frame"));
            for (int i = 0; i < rows * cols; i++)
                slot(row + (i / cols) * at.k(), at.x() + (i % cols) * s, i < items.size() ? items.get(i) : null, at.k(), frame);
            slotsDone(n, at, cols * s, rows * at.k());
        }

        /** [tooltip]: fixed size in px and lines, and the widest title / summary. */
        static final int TOAST_W = 112, TOAST_LINES = 4, TOAST_TEXT = 78, TOAST_PAD = 7;

        /**
         * [tooltip=negro|blanco icon=diamond title="…" summary="…" titlecolor= summarycolor=]: the game's advancement
         * (black) or recipe (white) toast. Always TOAST_W x 32 px (4 lines), centred; the icon is always 16 px, on the
         * right or with iconpos=izquierda on the left, as it is in the game: same margins either way. Text that does not fit is cut, with a warning.
         */
        void toast(Node n) {
            Map<String, String> a = n.attrs;
            String v = n.value == null ? "" : n.value.trim().toLowerCase(Locale.ROOT);
            boolean light = v.equals("blanco") || v.equals("white");
            if (!v.isEmpty() && !light && !v.equals("negro") && !v.equals("black"))
                issues.add("unknown tooltip '" + n.value + "' (black, white)");
            for (String k : List.of("size", "w", "h", "tint", "anim"))
                if (a.containsKey(k)) issues.add("the tooltip does not take '" + k + "': its size and its icon are fixed");
            if (segDepth > 0 || w < TOAST_W) {
                issues.add("the tooltip does not fit here: put it on its own line, outside tables and columns");
                return;
            }
            belowSide();
            if (!lineEmpty()) endLine();
            if (row + TOAST_LINES > bc.pageLines()) {
                issues.add("the tooltip does not fit in the rest of the page (it takes 4 lines): move it to another page");
                return;
            }
            int x = x0 + (w - TOAST_W) / 2, base = light ? 0xE710 : 0xE700;
            StringBuilder s = new StringBuilder();
            for (int i : new int[] {0, 1, 2, 3, 4, 5, 9}) s.append((char) (base + i)).append((char) 0xE70F);
            put(row, x, bc.line().raw(BookComponents.text(s.toString(), NamedTextColor.WHITE)
                    .font(net.kyori.adventure.key.Key.key("bookui", "toast")), TOAST_W));
            String pos = a.getOrDefault("iconpos", "").trim().toLowerCase(Locale.ROOT);
            boolean left = pos.equals("izquierda") || pos.equals("left");
            if (!pos.isEmpty() && !left && !pos.equals("derecha") && !pos.equals("right"))
                issues.add("unknown iconpos '" + pos + "' (left, right)");
            String icon = a.getOrDefault("icon", "").trim();
            if (!icon.isEmpty() && "*~!".indexOf(icon.charAt(icon.length() - 1)) >= 0) {
                issues.add("the icon of the tooltip goes as it is: no glint or animation");
                icon = icon.substring(0, icon.length() - 1);
            }
            // a GIF shows its first frame here: the game's toasts do not move
            String pic = icon.isEmpty() ? null : BookComponents.sizedPic(icon.startsWith(DynamicAssets.OWN) ? icon + "!" : icon, "16");
            if (!icon.isEmpty() && pic == null) issues.add("unknown picture '" + icon + "'");
            else if (pic != null && BookComponents.picWidth(pic) > 17) {
                issues.add("'" + icon + "' is wider than the icon of the tooltip (16 px)");
                pic = null;
            }
            int mid = pic != null ? (17 - BookComponents.picWidth(pic)) / 2 : 0, tx = pic != null && left ? TOAST_PAD + 20 : TOAST_PAD;
            Line top = bc.line(), bottom = bc.line();
            if (pic != null && left) top.to(TOAST_PAD + mid).pic(pic, null);
            top.to(tx).t(toastText(a.get("title"), "title"),
                    col(a.get("titlecolor"), light ? TextColor.color(0x500050) : NamedTextColor.YELLOW));
            bottom.to(tx).t(toastText(a.get("summary"), "summary"),
                    col(a.get("summarycolor"), light ? NamedTextColor.BLACK : NamedTextColor.WHITE));
            if (pic != null && !left) top.to(TOAST_W - TOAST_PAD - 16 + mid).pic(pic, null);
            put(row + 1, x, top);
            put(row + 2, x, bottom);
            lineH = Math.max(lineH, TOAST_LINES);
            endLine();
            blockDone = true;
        }

        String toastText(String v, String what) {
            String s = v == null ? "" : v.trim().replaceAll("\\s+", " ");
            int px = BookComponents.width(s, false);
            if (px <= TOAST_TEXT) return s;
            issues.add("the " + what + " of the tooltip does not fit (" + px + " px, at most " + TOAST_TEXT + "): it is cut");
            while (!s.isEmpty() && BookComponents.width(s + "…", false) > TOAST_TEXT) s = s.substring(0, s.offsetByCodePoints(s.length(), -1));
            return s.stripTrailing() + "…";
        }

        void craft(Node n) {
            Slots sl = slotItems(n);
            // S: a text arrow and 2 px gaps, so it fits beside a picture
            java.util.function.IntUnaryOperator aw = k -> k == 1 ? BookComponents.width("→", false) : BookComponents.picWidth("craft_arrow");
            java.util.function.IntUnaryOperator g1 = k -> k == 1 ? 2 : 6, g2 = k -> k == 1 ? 2 : 5;
            At at = placeSlots(n, slotLines(n), k -> new int[] {3 * 9 * k + g1.applyAsInt(k) + aw.applyAsInt(k) + g2.applyAsInt(k) + 9 * k, 3 * k});
            if (at == null) return;
            int k = at.k(), s = 9 * k;
            int x = at.x();
            boolean frame = !"none".equals(n.attrs.get("frame"));
            for (int i = 0; i < 9; i++) slot(row + (i / 3) * k, x + (i % 3) * s, i < sl.items().size() ? sl.items().get(i) : null, k, frame);
            int ax = x + 3 * s + g1.applyAsInt(k);
            Line arrow = k == 1 ? bc.line().t("→", TextColor.color(0x8B8B8B)) : bc.line().pic("craft_arrow", TextColor.color(0xB4B4B4), null);
            put(row + (3 * k - 1) / 2, x0 + ax, arrow);
            slot(row + k, ax + aw.applyAsInt(k) + g2.applyAsInt(k), sl.result(), k, frame);
            slotsDone(n, at, 3 * s + g1.applyAsInt(k) + aw.applyAsInt(k) + g2.applyAsInt(k) + s, 3 * k);
        }

        // ------------------------------------------------------------------ workstations

        /** A drawing of the game's screen, `hang` px below the top of line r (half = size S). */
        void part(int r, int x, int hang, String name, boolean half) {
            DynamicAssets.Ref ref = DynamicAssets.station(name, half, hang);
            if (ref == null) {
                issues.add("the game textures are missing to draw '" + name + "'");
                return;
            }
            if (ref.animated()) ctx.animated = true;
            put(r, x0 + x, bc.line().raw(Component.text(bc.moving(ref, ctx.glintFrame)).font(ref.font())
                    .color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false), ref.advance()).sp(-ref.advance()));   // a layer: takes no room
        }

        /** Text of a workstation, cut (with a warning) to max px. */
        String fit(String v, int max, String what) {
            String s = v == null ? "" : v.trim().replaceAll("\\s+", " ");
            int px = BookComponents.width(s, false);
            if (px <= max) return s;
            issues.add(what + " does not fit (" + px + " px, at most " + max + "): it is cut");
            while (!s.isEmpty() && BookComponents.width(s + "…", false) > max) s = s.substring(0, s.offsetByCodePoints(s.length(), -1));
            return s.stripTrailing() + "…";
        }

        /** An empty slot shows what goes in it, like the game (container/slot/*). */
        void ghost(int r, int x, int k, String name) {
            String pic = "gui/sprites/container/slot/" + name + "@" + (k == 1 ? 8 : 16);
            if (BookComponents.hasPic(pic)) put(r + k - 1, x0 + x, bc.line().sp(1).pic(pic, NamedTextColor.WHITE, null, true, 0).sp(-1 - BookComponents.picRef(pic, true).advance()));
        }

        /** 0-100 of an attribute as a part name; `anim` plays it. */
        String pct(Node n, String key) {
            if (n.attrs.containsKey("anim")) return "a";
            return String.valueOf(Math.max(0, Math.min(100, px(n.attrs.getOrDefault(key, "").replace("%", ""), 0))));
        }

        static boolean has(String list, int n) {
            return list != null && List.of(list.trim().split("[,\\s]+")).contains(String.valueOf(n));
        }

        /**
         * The game's workstations: the slots of [inv] / [craft] (same items, counts and hovers) in the place of each
         * screen, with its arrows, flames... cut from the game's textures. The editor's copy is station (engine.js).
         */
        void station(Node n) {
            Map<String, String> a = n.attrs;
            Slots sl = slotItems(n);
            List<Item> it = sl.items();
            java.util.function.IntFunction<Item> item = i -> i < it.size() ? it.get(i) : null;
            String kind = n.name, title = a.getOrDefault("title", "").trim();
            boolean icon = !"none".equals(a.get("icon")), frame = !"none".equals(a.get("frame")), fail = a.containsKey("fail");
            boolean beside = kind.equals("smithing") && icon;                    // the title goes beside the hammer (M)
            String note = kind.equals("anvil") ? a.getOrDefault("cost", "").trim() : kind.equals("grindstone") ? a.getOrDefault("xp", "").trim() : "";
            int cols = Math.max(1, Math.min(4, px(a.get("cols"), 4))), rows = Math.max(1, Math.min(4, px(a.get("rows"), 3)));
            int bar = Math.min(108, w - 22);
            java.util.function.IntUnaryOperator top = k -> title.isEmpty() || beside && k == 2 ? 0 : 1;
            java.util.function.IntFunction<int[]> dims = k -> {
                boolean m = k == 2;
                int[] d = switch (kind) {
                    case "anvil" -> new int[] {m ? 106 : 72, (m ? 6 : 4) + (note.isEmpty() ? 0 : 1)};
                    case "enchant" -> new int[] {m ? 21 + bar : 81, m ? 7 : 3};
                    case "stonecutter" -> new int[] {m ? 44 + 16 * cols : 22 + 8 * cols, rows * k};
                    case "smithing" -> new int[] {m ? 104 : 52, m ? icon ? 6 : 2 : 1};
                    case "grindstone" -> new int[] {m ? 108 : 34, (m ? 7 : 3) + (m || note.isEmpty() ? 0 : 1)};
                    case "furnace" -> new int[] {m ? 76 : 36, 3 * k};
                    case "brewing" -> new int[] {m ? 103 : 52, m ? 7 : 3};
                    case "crafter" -> new int[] {m ? 100 : 48, 3 * k};
                    default -> new int[] {45 * k, k};
                };
                return new int[] {d[0], d[1] + top.applyAsInt(k)};
            };
            At at = placeSlots(n, slotLines(n), dims);
            if (at == null) return;
            int k = at.k(), s = 9 * k, x = at.x(), r = row + top.applyAsInt(k), W = dims.apply(k)[0], H = dims.apply(k)[1];
            boolean m = k == 2, half = !m;
            TextColor ink = col(a.get("titlecolor"), BookComponents.INK);
            if (!title.isEmpty()) {
                if (beside && m) {
                    List<String> ls = BookComponents.wrap(title, W - 35, false);
                    for (int i = 0; i < Math.min(2, ls.size()); i++)
                        put(row + 1 + i, x0 + x + 35, bc.line().t(fit(i == 1 ? String.join(" ", ls.subList(1, ls.size())) : ls.get(0), W - 35, "the title"), ink));
                } else put(row, x0 + x, bc.line().t(fit(title, W, "the title"), ink));
            }
            String arrow = a.containsKey("progress") || a.containsKey("anim") ? pct(n, "progress") : "0";
            switch (kind) {
                case "anvil" -> {
                    int fx = icon ? m ? 34 : 18 : 0, fw = W - fx, line = r + (m ? 4 : 3), sx = x + (m ? 0 : 9);
                    if (icon) part(r, x, m ? 0 : 5, "anvil", half);
                    part(r, x + fx, 5, "field:" + fw, false);
                    String text = a.getOrDefault("text", "").trim();
                    if (!text.isEmpty()) put(r + 1, x0 + x + fx + 4, bc.line().t(fit(text, fw - 8, "the text of the anvil"), col(a.get("textcolor"), NamedTextColor.WHITE)));
                    cell(line, sx, item.apply(0), k, frame);
                    part(line, sx + (m ? 20 : 10), m ? 1 : 0, "plus", half);
                    cell(line, sx + (m ? 38 : 19), item.apply(1), k, frame);
                    if (fail) part(line - 1, sx + (m ? 58 : 29), m ? 7 : 8, "error", half);
                    else part(line, sx + (m ? 60 : 30), m ? 1 : 0, "arrow:0", half);
                    cell(line, sx + (m ? 88 : 44), sl.result(), k, frame);
                    if (!note.isEmpty()) {
                        String c = fit(note.matches("\\d+") ? (lang.startsWith("es") ? "Coste: " : "Cost: ") + note : note, W, "the cost");
                        put(line + k, x0 + x + W - BookComponents.width(c, false), bc.line().t(c, col(a.get("costcolor"), fail ? BookComponents.BAD : BookComponents.OK)));
                    }
                }
                case "enchant" -> {
                    int bx = x + (m ? 21 : 11), bw = m ? bar : 70;
                    cell(r + (m ? 1 : 0), x, item.apply(0), k, frame);
                    cell(r + (m ? 3 : 1), x, item.apply(1), k, frame);
                    if (item.apply(1) == null && frame) ghost(r + (m ? 3 : 1), x, k, "lapis_lazuli");
                    for (int i = 1; i <= 3; i++) {
                        String name = a.getOrDefault("l" + i, "").trim(), cost = a.getOrDefault("c" + i, "").trim();
                        boolean on = !name.isEmpty() && !has(a.get("off"), i);
                        int line = r + (i - 1) * k, tx = bx + (m ? 19 : 10);
                        TextColor tc = on ? col(a.get("textcolor"), TextColor.color(0x2F2A1E)) : TextColor.color(0x9A8C6C);
                        if (m) part(line, bx, 4, "row:" + (on ? "on" : "off") + ":" + bw, false);
                        else put(line, x0 + bx, bc.line().fill(bw, TextColor.color(on ? 0xA09172 : 0x4F4738)).rule(bw, TextColor.color(on ? 0x5B5038 : 0x2A2619)));
                        if (name.isEmpty()) continue;
                        part(line, bx + 1, m ? 5 : 0, "lvl:" + i + ":" + (on ? "on" : "off"), half);
                        int cw = cost.isEmpty() ? 0 : BookComponents.width(cost, false);
                        Component tip = hoverComp(a.containsKey("h" + i) ? Map.of("hover", a.get("h" + i)) : Map.of());
                        String label = fit(name, bx + bw - 3 - tx - (cw > 0 ? cw + 2 : 0), "the enchantment " + i);
                        Component comp = BookComponents.text(label, tc);
                        put(line + k - 1, x0 + tx, bc.line().raw(tip == null ? comp : comp.hoverEvent(HoverEvent.showText(tip)), BookComponents.width(label, false)));
                        if (cw > 0) put(line + k - 1, x0 + bx + bw - 2 - cw, bc.line().t(cost, on ? TextColor.color(0x80FF20) : TextColor.color(0x407F10)));
                    }
                }
                case "stonecutter" -> {
                    int mid = r + (rows * k - k) / 2, gx = x + (m ? 22 : 11), sel = px(a.get("sel"), 0), t = 8 * k;
                    cell(mid, x, item.apply(0), k, frame);
                    if (it.size() - 1 > cols * rows) issues.add("the stonecutter shows " + cols * rows + " recipes and there are " + (it.size() - 1) + ": raise cols or rows");
                    for (int i = 0; i < cols * rows; i++) {
                        Item o = item.apply(i + 1);
                        int tx = gx + (i % cols) * t, line = r + (i / cols) * k;
                        // the button first and from the same column as its item, so the item is drawn over it
                        DynamicAssets.Ref ref = DynamicAssets.station("tile:" + (o == null ? "empty" : i + 1 == sel ? "on" : "off"), half, 0);
                        if (ref != null) put(line, x0 + tx - 1, bc.line().sp(1).raw(Component.text(new String(Character.toChars(ref.cp()))).font(ref.font())
                                .color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false), ref.advance()).sp(-ref.advance() - 1));
                        else if (i == 0) issues.add("the game textures are missing to draw the stonecutter");
                        if (o != null) cell(line, tx - 1, o, k, false);
                    }
                    cell(mid, gx + cols * t + (m ? 4 : 2), sl.result(), k, frame);
                }
                case "smithing" -> {
                    int line = r + (m && icon ? 4 : 0);
                    if (m && icon) part(r, x, 2, "smithing", false);
                    String[] g = {"smithing_template_netherite_upgrade", "chestplate", "ingot"};
                    for (int i = 0; i < 3; i++) {
                        cell(line, x + i * s, item.apply(i), k, frame);
                        if (item.apply(i) == null && frame) ghost(line, x + i * s, k, g[i]);
                    }
                    if (fail) part(line > 0 ? line - 1 : line, x + (m ? 56 : 28), line == 0 ? 0 : m ? 7 : 8, "error", half);
                    else part(line, x + (m ? 58 : 29), m ? 1 : 0, "arrow:0", half);
                    cell(line, x + (m ? 86 : 43), sl.result(), k, frame);
                }
                case "grindstone" -> {
                    int sx = x + (m ? 18 : 0), mid = r + (m ? 2 : 1);
                    if (m && icon) part(r, x, 6, "frame", false);
                    cell(r + (m ? 1 : 0), sx, item.apply(0), k, frame);
                    cell(r + (m ? 3 : 2), sx, item.apply(1), k, frame);
                    if (fail) part(mid - 1, x + (m ? 58 : 10), m ? 7 : 8, "error", half);
                    else part(mid, x + (m ? 60 : 11), m ? 1 : 0, "arrow:0", half);
                    cell(mid, x + (m ? 90 : 25), sl.result(), k, frame);
                    if (!note.isEmpty()) {
                        String c = fit(note.matches("\\d+") ? "+" + note + " exp" : note, m ? 50 : W + 8, "the experience");
                        put(m ? mid + 2 : r + 3, x0 + x + (m ? W - BookComponents.width(c, false) : 0), bc.line().t(c, col(a.get("costcolor"), BookComponents.OK)));
                    }
                }
                case "furnace" -> {
                    cell(r, x, item.apply(0), k, frame);
                    part(r + k, x + (m ? 1 : 0), m ? 1 : 0, "flame:" + pct(n, "fuel"), half);
                    cell(r + 2 * k, x, item.apply(1), k, frame);
                    part(r + k, x + (m ? 26 : 12), m ? 1 : 0, "arrow:" + arrow, half);
                    cell(r + k, x + (m ? 58 : 27), sl.result(), k, frame);
                }
                case "brewing" -> {
                    String p = pct(n, "progress"), f = px(a.getOrDefault("fuel", "").replace("%", ""), a.containsKey("anim") ? 100 : 0) + "";
                    part(r, x, 0, "brew:" + (m ? "pipes:" : "bare:") + Math.max(0, Math.min(100, Integer.parseInt(f))) + ":" + p, half);
                    int[] sx = m ? new int[] {0, 62, 39, 62, 85} : new int[] {0, 31, 20, 31, 42}, sy = m ? new int[] {0, 0, 4, 5, 4} : new int[] {0, 0, 2, 2, 2};
                    for (int i = 0; i < 5; i++) {
                        cell(r + sy[i], x + sx[i], item.apply(i), k, frame);
                        if (item.apply(i) == null && frame && i != 1) ghost(r + sy[i], x + sx[i], k, i == 0 ? "brewing_fuel" : "potion");
                    }
                }
                case "crafter" -> {
                    for (int i = 0; i < 9; i++) {
                        int cx = x + (i % 3) * s, line = r + (i / 3) * k;
                        if (has(a.get("off"), i + 1)) part(line, cx, 0, "off", half);
                        else cell(line, cx, item.apply(i), k, frame);
                    }
                    part(r + k, x + (m ? 60 : 29), m ? 1 : 0, "redstone:" + (a.containsKey("on") ? "on" : "off"), half);
                    cell(r + k, x + (m ? 82 : 39), sl.result(), k, frame);
                }
                default -> {
                    for (int i = 0; i < 5; i++) cell(r, x + i * s, item.apply(i), k, frame);
                }
            }
            slotsDone(n, at, W, H);
        }

        /** One slot k lines tall (S 9 px, M 18 px, L 27 px), drawn from line r; the item sits on its last line. */
        void slot(int r, int x, Item item, int k, boolean frame) {
            slot(r, x, item, k, frame, 9 * k);
        }

        /** A slot of a workstation: a layer that takes no room (its place is fixed, and drawings go over or under it). */
        void cell(int r, int x, Item item, int k, boolean frame) {
            slot(r, x, item, k, frame, 0);
        }

        void slot(int r, int x, Item item, int k, boolean frame, int room) {
            TextColor bg = TextColor.color(0x8B8B8B), dark = TextColor.color(0x373737), light = TextColor.color(0xFFFFFF);
            int s = 9 * k;
            for (int i = 0; i < k; i++) {
                Line l = bc.line();
                if (frame) {
                    l.fill(s, bg);
                    if (i == 0) l.topRule(s - 1, dark);
                    l.fill(1, dark);
                    if (k > 1) l.sp(s - 1).fill(1, light).sp(1 - s);
                    if (i == k - 1 && k > 1) l.sp(1).rule(s - 1, light).sp(-1);
                }
                if (i == k - 1) {
                    if (item != null) {
                        // always at the slot's own size (8 / 16 / 24 px): a picture's native size would not fill the slot
                        String name = BookComponents.variant(item.name(), item.attrs()) + "@" + (k == 1 ? 8 : k == 2 ? 16 : 24);
                        if (BookComponents.isAnimated(name)) ctx.animated = true;
                        Component tip = hoverComp(item.attrs());
                        if (tip == null) tip = BookComponents.hoverLines(BookComponents.text(pretty(item.name()), BookComponents.ACCENT, TextDecoration.BOLD));
                        int from = l.width();
                        l.sp(k == 3 ? 2 : 1).pic(name, NamedTextColor.WHITE, tip, true, ctx.glintFrame);
                        l.sp(from - l.width());
                    }
                    // S: the light inner edge goes over the 8 px item (it fills the slot)
                    if (frame && k == 1) l.sp(s - 1).fill(1, light).sp(2 - s).rule(s - 1, light).sp(-1);
                    String count = item != null ? item.attrs().getOrDefault("count", "").trim() : "";
                    if (count.matches("\\d{1,3}")) {
                        Line c = bc.line();
                        countOn(c, count, k == 1 ? 7 : k == 2 ? 16 : 25, k == 1, 7, !frame);
                        canvas.put(r + i, x0 + x, c, true);
                    }
                }
                l.sp(room - l.width());
                put(r + i, x0 + x, l);
            }
        }

        /**
         * [search rows=8 hint= empty=]: a list to look things up in, one [link] per row (icon=, note= on the right, tags=
         * more words that find it). The double page has the game's text field under the book; a normal book has no field
         * and shows the whole list. Longer lists get a bar: arrows and every part of its track are clicks.
         */
        void search(Node n) {
            if (ctx.searching) {
                issues.add("line " + (n.line + 1) + ": only one [search] per page");
                return;
            }
            if (!lineEmpty()) endLine();
            ctx.searching = true;
            boolean es = lang.startsWith("es");
            List<Node> items = new ArrayList<>(), found = new ArrayList<>();
            links(n.kids, items);
            String query = ctx.dialog ? ctx.search.query().strip() : "";
            String[] words = plainText(query).split("\\s+");
            boolean icons = false;
            for (Node k : items) {
                click(k.attrs);                                    // rows out of view say what is wrong with them too
                String icon = k.attrs.get("icon");
                if (icon != null) {
                    icons = true;
                    if (!BookComponents.hasPic(icon + "@8")) issues.add("unknown picture '" + icon + "'");
                }
                String hay = plainText(plainOf(k.kids) + " " + k.attrs.getOrDefault("tags", ""));
                boolean ok = true;
                for (String word : words) ok &= hay.contains(word);
                if (ok) found.add(k);
            }
            int rows = Math.max(4, Math.min(bc.pageLines() - 1, px(n.attrs.get("rows"), 8))), top = row, head = ctx.dialog ? 1 : 0;
            int max = Math.max(0, found.size() - rows), from = Math.max(0, Math.min(max, ctx.search.scroll()));
            ctx.searchEnd = max;
            TextColor border = BookComponents.TABLE_BORDER;
            int all = w - 2, listW = max > 0 ? all - 8 : all;
            if (ctx.dialog) {
                Line q = bc.line().cell(all, BookComponents.TABLE_LIGHT, border).sp(4);
                String count = found.size() == items.size() ? String.valueOf(items.size()) : found.size() + "/" + items.size();
                int right = all - 3 - BookComponents.width(count, false) - (query.isEmpty() ? 0 : 9);
                if (query.isEmpty()) q.t(cut(n.attrs.getOrDefault("hint", es ? "Buscar" : "Search"), right - 8, false), BookComponents.MUTED, TextDecoration.ITALIC);
                else q.t(cut(query, right - 8, true), BookComponents.TITLE, TextDecoration.BOLD);
                q.to(right).t(count, BookComponents.MUTED);
                if (!query.isEmpty()) q.to(all - 8).link("x", BookComponents.BAD, ctx.actions.action("search:clear", ctx.pageId),
                        BookComponents.text(es ? "Borrar" : "Clear", NamedTextColor.GRAY), TextDecoration.BOLD);
                put(top, x0, q);
            }
            if (top > 0) put(top - 1, x0, bc.line().rule(all, border));
            for (int i = 0; i < rows; i++) {
                Line l = bc.line().cell(listW, i % 2 == 0 ? BookComponents.TABLE_MID : BookComponents.TABLE_LIGHT, border).sp(4);
                if (from + i < found.size()) {
                    Node k = found.get(from + i);
                    String icon = k.attrs.get("icon"), note = k.attrs.getOrDefault("note", "");
                    if (icon != null && BookComponents.hasPic(icon + "@8")) l.sp(-1).pic(icon + "@8", null);
                    if (icons) l.to(14);
                    ClickEvent c = click(k.attrs);
                    int end = listW - 3 - (note.isEmpty() ? 0 : BookComponents.width(note, false));
                    l.t(cut(plainOf(k.kids).trim(), end - l.width() - (note.isEmpty() ? 0 : 4), false), c != null ? TextColor.color(0x1F4E8C) : BookComponents.INK);
                    if (!note.isEmpty()) l.to(end).t(note, BookComponents.TITLE);
                    l.to(listW).decorateTail(0, c, hover(k.attrs));
                } else if (i == 0) l.t(cut(n.attrs.getOrDefault("empty", es ? "Nada encontrado" : "Nothing found"), listW - 8, false), BookComponents.MUTED, TextDecoration.ITALIC);
                put(top + head + i, x0, l);
                if (max > 0) put(top + head + i, x0 + all - 6, scrollbar(i, rows, from, max, found.size()));
            }
            lineH = Math.max(lineH, head + rows);
            endLine();
            blockDone = true;
        }

        /** Row i of the bar beside a list: an arrow at each end, and the track, 6 px wide. */
        private Line scrollbar(int i, int rows, int from, int max, int size) {
            boolean es = lang.startsWith("es");
            Line l = bc.line();
            if (i == 0 || i == rows - 1) {
                int to = Math.max(0, Math.min(max, from + (i == 0 ? 1 - rows : rows - 1)));
                boolean on = to != from;
                l.t(i == 0 ? "\u25B2" : "\u25BC", on ? BookComponents.TABLE_HEAD : BookComponents.TABLE_MID);
                return on ? l.decorateTail(0, ctx.actions.action("search:to:" + to, ctx.pageId), HoverEvent.showText(
                        BookComponents.text(i == 0 ? es ? "Subir" : "Up" : es ? "Bajar" : "Down", NamedTextColor.GRAY))) : l;
            }
            int track = (rows - 2) * 9 - 1, h = Math.max(8, Math.round((float) track * rows / size)), y = Math.round((float) (track - h) * from / max), r = (i - 1) * 9;
            l.fill(5, BookComponents.TABLE_BORDER).sp(1).fill(3, BookComponents.TABLE_LIGHT);
            int a = Math.max(y, r), b = Math.min(y + h, r + 9);
            if (b > a) l.vbar(a - r, b - a, TextColor.color(0xC9A24A));
            l.sp(-1);
            if (i == 1) l.topRule(5, BookComponents.TABLE_BORDER);
            if (i == rows - 2) l.rule(5, BookComponents.TABLE_BORDER);
            l.sp(6);
            int to = rows <= 3 ? 0 : Math.round((float) (i - 1) * max / (rows - 3));
            return l.decorateTail(0, ctx.actions.action("search:to:" + to, ctx.pageId), HoverEvent.showText(
                    BookComponents.text((to + 1) + "-" + Math.min(size, to + rows) + " / " + size, NamedTextColor.GRAY)));
        }

        /** Text cut to room px, with "…" when something is missing. */
        private static String cut(String s, int room, boolean bold) {
            if (BookComponents.width(s, bold) <= room) return s;
            while (!s.isEmpty() && BookComponents.width(s + "\u2026", bold) > room) s = s.substring(0, s.length() - 1);
            return s.stripTrailing() + "\u2026";
        }

        /**
         * [tabs active=N]: tall framed tabs sized to their labels, one [link] per tab. The line above must be empty
         * (the cells reach into it). style=buttons: no base line, no active tab.
         */
        void tabs(Node n) {
            List<Node> items = new ArrayList<>();
            links(n.kids, items);
            if (items.isEmpty()) return;
            int count = items.size(), bw = w - 2, gap = px(n.attrs.get("gap"), 2), sum = 0;
            int active = px(n.attrs.get("active"), -1);
            boolean buttons = "buttons".equals(n.attrs.get("style"));
            String[] labels = new String[count];
            for (int i = 0; i < count; i++) sum += BookComponents.width(labels[i] = plainOf(items.get(i).kids).trim(), false);
            int pad = Math.max(1, Math.min(4, (bw - sum - (count - 1) * gap - count) / (2 * count)));
            if (!buttons) cur.rule(bw, BookComponents.TABLE_BORDER);
            int start = cur.width(), xx = 0;
            for (int i = 0; i < count; i++) {
                int cw = BookComponents.width(labels[i], false) + 2 * pad + 1;
                boolean on = i == active && !buttons;
                cur.sp(start + xx - cur.width()).tallCell(cw, on ? BookComponents.TABLE_HEAD
                        : buttons ? BookComponents.TABLE_LIGHT : BookComponents.TAB_IDLE, BookComponents.TABLE_BORDER);
                cur.sp(pad + 1);
                HoverEvent<?> h = hover(items.get(i).attrs);
                ClickEvent c = click(items.get(i).attrs);
                Component comp = BookComponents.text(labels[i], on ? NamedTextColor.WHITE : TextColor.color(0x1F4E8C));
                if (c != null) comp = comp.clickEvent(c);
                if (h != null) comp = comp.hoverEvent(h);
                cur.raw(comp, BookComponents.width(labels[i], false));
                xx += cw + gap;
            }
            cur.to(start + bw);
        }
    }

    /** Lower case and without accents, to look for what somebody typed. */
    static String plainText(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    // ================================================================== tooltips

    /** Tooltip text: styles, colours, pictures and line breaks (newlines or [br]); no positioning. */
    public Component inline(String bb, Ctx ctx, List<String> issues) {
        List<Node> nodes = tree(tokenize(bb), issues);
        List<Component> out = new ArrayList<>();
        inlineWalk(nodes, new Style(), ctx, new Tip(out, ctx.bc), issues);
        return Component.empty().children(out);
    }

    static final int TIP_W = 160, TIP_GAP = 3, TIP_ICON = 32;

    /**
     * Writes a tooltip and keeps track of where the pen is: lines wrap at TIP_W px at the last space, and a picture
     * taller than its line keeps the text of the lines it hangs over beside it (TIP_GAP px away) instead of under it.
     * An icon (up to TIP_ICON px wide) that opens the tooltip gives every line the same left margin.
     * Lines of a tooltip are 10 px apart, with 2 px more under the first one.
     */
    static final class Tip {
        record Block(int x0, int x1, int bottom) {
        }

        final List<Component> out;
        final BookComponents bc;
        final List<Block> blocks = new ArrayList<>();
        int line, x, from, max;
        /** The last thing written is a tall picture on the left: what follows keeps TIP_GAP px away, like the lines below. */
        boolean beside;
        StringBuilder buf = new StringBuilder();

        Tip(List<Component> out, BookComponents bc) {
            this.out = out;
            this.bc = bc;
            start();
        }

        /** Nothing around it in a tooltip is bold or underlined: only the font, to keep the page small. */
        Component space(int px) {
            return Component.text(((net.kyori.adventure.text.TextComponent) bc.space(px)).content()).font(ImageGlyphManager.FONT_SPACE);
        }

        int top(int k) {
            return k == 0 ? 0 : 10 * k + 2;
        }

        void start() {
            int ind = 0, m = TIP_W, t = top(line);
            for (Block b : blocks) {
                if (b.bottom() <= t) continue;
                if (b.x0() < TIP_W / 2) ind = Math.max(ind, b.x1() + TIP_GAP);
                else m = Math.min(m, b.x0() - TIP_GAP);
            }
            from = ind;
            max = m;
            beside = false;
            x = ind;
            if (ind > 0) out.add(space(ind));
        }

        boolean used() {
            return x > from;
        }

        void flush(TextColor color, TextDecoration[] deco) {
            if (buf.length() > 0) {
                out.add(BookComponents.text(buf.toString(), color, deco));
                buf.setLength(0);
            }
        }

        void nl() {
            out.add(Component.newline());
            line++;
            start();
        }

        void text(String s, TextColor color, TextDecoration[] deco) {
            boolean bold = Arrays.asList(deco).contains(TextDecoration.BOLD);
            String[] parts = s.split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    flush(color, deco);
                    nl();
                }
                String gap = "";
                for (String tok : parts[i].split("(?<= )(?! )|(?<! )(?= )")) {
                    if (tok.isEmpty()) continue;
                    if (tok.charAt(0) == ' ') {
                        gap += tok;
                        continue;
                    }
                    int w = BookComponents.width(tok, bold);
                    if (beside) {
                        gap = "";
                        away(TIP_GAP);
                    }
                    if (!used()) gap = "";
                    else if (x + BookComponents.width(gap, bold) + w > max) {
                        flush(color, deco);
                        nl();
                        gap = "";
                    }
                    buf.append(gap).append(tok);
                    x += BookComponents.width(gap, bold) + w;
                    gap = "";
                }
                if (!gap.isEmpty() && used() && !beside) {
                    buf.append(gap);
                    x += BookComponents.width(gap, bold);
                }
            }
            flush(color, deco);
        }

        void away(int px) {
            out.add(space(px));
            x += px;
            beside = false;
        }

        /** [sp=N]: beside a tall picture it is the margin of the lines below too. */
        void gap(int px) {
            if (!beside || px <= 0) {
                piece(List.of(space(px)), px);
                return;
            }
            Block b = blocks.remove(blocks.size() - 1);
            px = Math.max(px, TIP_GAP);
            blocks.add(new Block(b.x0(), x + px - TIP_GAP, b.bottom()));
            away(px);
        }

        void piece(List<Component> parts, int w) {
            if (used() && x + w > max) nl();
            if (beside) away(TIP_GAP);
            out.addAll(parts);
            x += w;
        }

        /** A picture h px tall from its line's top. */
        void pic(List<Component> parts, int w, int h) {
            if (used() && x + w > max) nl();
            boolean icon = line == 0 && x == 0 && h > 9 && w <= TIP_ICON;
            if (h > 9) blocks.add(new Block(x, x + w, icon ? Integer.MAX_VALUE : top(line) + h));
            beside = h > 9 && x < TIP_W / 2;
            out.addAll(parts);
            x += w;
        }
    }

    private void inlineWalk(List<Node> nodes, Style st, Ctx ctx, Tip out, List<String> issues) {
        for (Node n : nodes) {
            if (n.isText()) {
                out.text(n.text, st.color, st.deco.toArray(TextDecoration[]::new));
                continue;
            }
            if (n.nl) {
                out.nl();
                continue;
            }
            Style s = st.copy();
            switch (n.name) {
                case "b" -> s.deco.add(TextDecoration.BOLD);
                case "i" -> s.deco.add(TextDecoration.ITALIC);
                case "u" -> s.deco.add(TextDecoration.UNDERLINED);
                case "s" -> s.deco.add(TextDecoration.STRIKETHROUGH);
                case "obf" -> s.deco.add(TextDecoration.OBFUSCATED);
                case "r" -> {
                    st = st.reset();
                    continue;
                }
                case "color" -> s.color = color(n.value, s.color, issues);
                case "br" -> {
                    for (int i = 0; i < Math.max(1, n.value == null ? 1 : Integer.parseInt(n.value.trim())); i++) out.nl();
                    continue;
                }
                case "grad" -> {
                    String[] c = n.value == null ? new String[0] : n.value.split(",");
                    TextColor from = color(c.length > 0 ? c[0] : null, BookComponents.TITLE, issues), to = color(c.length > 1 ? c[1] : null, from, issues);
                    String str = plain(n.kids);
                    out.piece(List.of(BookComponents.gradient(str, from.value(), to.value(), s.deco.toArray(TextDecoration[]::new))),
                            BookComponents.width(str, s.deco.contains(TextDecoration.BOLD)));
                    continue;
                }
                case "img" -> {
                    TextColor tint = color(n.attrs.getOrDefault("tint", n.attrs.get("color")), NamedTextColor.WHITE, issues);
                    String name = BookComponents.variant(n.value == null ? "" : n.value, n.attrs);
                    String size = n.attrs.getOrDefault("size", "").trim();
                    if (!size.isEmpty()) {
                        String z = BookComponents.sizedPic(name, size);
                        if (z == null) issues.add("size " + size + " not available for '" + name + "' in a hover");
                        else name = z;
                    }
                    if (ImageGlyphManager.known(name)) {
                        ImageGlyphManager.Glyph g = ctx.bc.glyphs().glyph(name);
                        out.pic(List.of(ctx.bc.glyphs().component(name, tint)), ctx.bc.glyphs().advance(name), 7 - g.ascent() + g.height());
                    } else if (BookComponents.hasPic(name)) {
                        out.pic(ctx.bc.line().pic(name, tint, null, false, ctx.glintFrame).parts(), BookComponents.picWidth(name), BookComponents.picHeight(name));
                    } else issues.add("unknown picture '" + name + "' in a hover");
                    continue;
                }
                case "frame" -> {
                    Framed f = Framed.of(n, issues, v -> color(v, NamedTextColor.WHITE, issues));
                    int size = BookComponents.FRAME_SIZES[f.k()];
                    out.pic(ctx.bc.line().frame(f.shape(), f.k(), f.white(), f.color(), f.icon(), f.tint(), ctx.glintFrame).parts(), size + 1, size);
                    continue;
                }
                case "sp" -> {
                    int px = Integer.parseInt(n.value.trim());
                    out.gap(px);
                    continue;
                }
                case "if" -> {
                    if (cond(n.value, ctx.dialog, ctx.vars)) inlineWalk(n.kids, st, ctx, out, issues);
                    else if (n.elseKids != null) inlineWalk(n.elseKids, st, ctx, out, issues);
                    continue;
                }
                default -> {
                }
            }
            inlineWalk(n.kids, s, ctx, out, issues);
        }
    }
}
