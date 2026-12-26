package dev.bookui;

import net.kyori.adventure.key.Key;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.ZipFile;

/**
 * Pictures generated for what the books USE, and nothing else: any game texture ({@code [img=golden_apple]},
 * {@code [img=painting/earth]}), the author's own pictures ({@code [img=propia/logo]}, from the .bookui package), any
 * size ({@code size=24}), animations (GIFs and the game's animated textures) and the enchantment glint of any item
 * ({@code golden_apple*}). While the books render, every name they ask for is registered here; then {@link #files()}
 * gives the fonts and sheets, and {@link PackBuilder} keeps the ones that ended up on a page.
 *
 * <p>Name modifiers: {@code name*} glint, {@code name~} animated, {@code name!} first frame only, {@code name@24} size.
 * Pixels come, in this order, from the base pack, the .bookui packages, the newest client jar found and the jar of the
 * server's version. The editor's copy of this class is Dyn (editor/parts/assets.js): same rules, same numbers.
 */
public final class DynamicAssets {

    /** Heights for size= of game textures (multiples of 8: texels stay square). Own pictures take any of 8..160. */
    public static final int[] SIZES = {8, 16, 24, 32, 48, 64};
    public static final int OWN_MIN = 8, OWN_MAX = 160;
    public static final String OWN = "propia/";
    /** Where a package keeps the mobs the editor drew: entity/cow/cow_warm -> entity3d/cow/cow_warm. */
    static final String MOBS = "minecraft:entity3d/";
    public static final Key FONT = Key.key("bookui", "dyn");
    static final int GLINT_FRAMES = 1650, SS = 2, COLS = 50, CELL = 16 * SS;

    /**
     * A glyph ready to draw: font + first code point. seq != null: an animation, seq[tick % length] = frame (code point
     * + frame); seq == null and frames > 1: the glint (code point + tick).
     */
    public record Ref(Key font, int cp, int advance, int height, int frames, int[] seq) {
        public Ref(Key font, int cp, int advance, int height, int frames) {
            this(font, cp, advance, height, frames, null);
        }

        public int lines() {
            return Math.max(1, (height + 8) / 9);
        }

        public boolean animated() {
            return frames > 1;
        }

        public boolean glint() {
            return frames > 1 && seq == null;
        }

        public int at(int tick) {
            return cp + (seq != null ? seq[Math.floorMod(tick, seq.length)] : frames > 1 ? Math.floorMod(tick, frames) : 0);
        }
    }

    /** One of the author's pictures: a sheet of `frames` cells of w x h px, `cols` per row; seq = frame of every tick. */
    public record Own(String name, int w, int h, int cols, int frames, int[] seq, byte[] png) {
    }

    private record Pic(String texture, int cp, int height, int ascent, String chars) {
    }

    private record Glint(String item, String texture, int height, int ascent, Key font) {
    }

    /** The cell of a texture: a whole picture, or one frame of an animated strip (.mcmeta), with its sequence. */
    record Cell(int w, int h, int cols, int rows, int[] seq) {
    }

    private static Logger log = Logger.getLogger("BookUI");
    private static ZipFile client, server, pack;
    private static final Map<String, byte[]> BUNDLED = new HashMap<>();
    private static final Map<String, Ref> REFS = new HashMap<>();
    private static final Map<String, Pic> PICS = new LinkedHashMap<>();
    /** The same drawing (texture, size, place) asked for by another book or under another name: one glyph for all. */
    private static final Map<String, Ref> SHARED = new HashMap<>();
    /** Own picture -> its texture, named after what it shows: two books with the same picture share it. */
    private static final Map<Own, String> OWN_IDS = new java.util.IdentityHashMap<>();
    private static final Map<String, Glint> GLINTS = new LinkedHashMap<>();
    private static final Map<String, BufferedImage> TEXTURES = new HashMap<>();
    private static final Map<String, String> ALIASES = new HashMap<>();
    /** Particles the game keeps as numbered pictures (particle/generic_0..7): "ns:path" without the number -> frames. */
    private static final Map<String, java.util.List<String>> SERIES = new HashMap<>();
    /** Sheets drawn here (path in the pack -> PNG): own pictures, animations, pictures squared for a slot. */
    private static final Map<String, byte[]> SHEETS = new LinkedHashMap<>();
    /** The book being drawn: its own pictures are visible under propia/. */
    private static String book = "";
    private static Map<String, Own> own = Map.of();
    private static int nextCp;

    private DynamicAssets() {
    }

    /**
     * Opens the texture sources and forgets what the previous books used.
     *
     * @param newest    client jar of the newest version at hand (any texture a book may name), or null
     * @param players   client jar of the server's version (to know what the players already have), or null
     */
    public static synchronized void open(Path newest, Path players, Path packZip, Logger logger) {
        log = logger;
        close();
        client = zip(newest);
        server = players == null || players.equals(newest) ? null : zip(players);
        pack = zip(packZip);
        BUNDLED.clear();
        REFS.clear();
        PICS.clear();
        SHARED.clear();
        OWN_IDS.clear();
        GLINTS.clear();
        TEXTURES.clear();
        SERIES.clear();
        InventoryIcons.clear();
        SHEETS.clear();
        nextCp = 0xE000;
        use("", Map.of());
        samePlayers = players != null && players.equals(newest);
    }

    private static boolean samePlayers;

    private static ZipFile zip(Path p) {
        if (p == null) return null;
        try {
            return new ZipFile(p.toFile());
        } catch (IOException e) {
            log.warning("[assets] could not open " + p + ": " + e.getMessage());
            return null;
        }
    }

    public static synchronized void close() {
        for (ZipFile z : new ZipFile[]{client, server, pack}) {
            if (z == null) continue;
            try {
                z.close();
            } catch (IOException ignored) {
            }
        }
        client = server = pack = null;
    }

    public static boolean hasClient() {
        return client != null;
    }

    /** Game textures and models that travel in a .bookui package ("assets/minecraft/..." -> bytes). */
    public static synchronized void bundle(Map<String, byte[]> textures) {
        // every book brings its own copy of what it uses: equal files are kept once in memory
        if (!textures.isEmpty()) textures.replaceAll((path, b) -> {
            byte[] first = BUNDLED.putIfAbsent(path, b);
            return first != null && java.util.Arrays.equals(first, b) ? first : b;
        });
        SERIES.clear();
        InventoryIcons.clear();
    }

    /** From now on names are resolved for this book (its own pictures). Called by every render. */
    public static synchronized void use(String id, Map<String, Own> pictures) {
        book = id;
        own = pictures;
    }

    /** Short names of the bundled pictures (totem -> item/totem_of_undying), from pics.txt. */
    static void alias(String name, String texture) {
        ALIASES.put(name, texture);
    }

    // ------------------------------------------------------------------ names

    static boolean validSize(String name, int size) {
        if (name.startsWith(OWN)) return size >= OWN_MIN && size <= OWN_MAX;
        for (int s : SIZES) if (s == size) return true;
        return false;
    }

    /** "ns:path" of a picture name, or null: aliases, icons, "item/x", then item/name and block/name. */
    static String texture(String name) {
        if (ALIASES.containsKey(name)) return "minecraft:" + ALIASES.get(name);
        String icon = ImageGlyphManager.iconTexture(name);
        if (icon != null) return exists(icon) ? icon : null;
        if (name.contains(":")) return exists(name) ? name : null;
        if (InventoryIcons.has(name)) return InventoryIcons.ID + name;           // a block: as the inventory shows it
        for (String p : name.contains("/") ? new String[]{name} : new String[]{"item/" + name, "block/" + name}) {
            // the editor exports the textures of the mobs already drawn in 3D
            if (p.startsWith("entity/") && exists(MOBS + p.substring(7))) return MOBS + p.substring(7);
            if (exists("minecraft:" + p)) return "minecraft:" + p;
        }
        if (series("minecraft:" + name) != null) return "minecraft:" + name;
        String flat = InventoryIcons.flat(name);
        return flat != null && exists(flat) ? flat : null;
    }

    /**
     * Frames of a particle whose pictures are numbered, in the order the game plays them, or null. The game shrinks most
     * of its small particles (generic_7 -> generic_0); leaves are four turns in three shades, and one shade is enough.
     */
    static java.util.List<String> series(String id) {
        if (!id.startsWith("minecraft:particle/")) return null;
        if (SERIES.containsKey(id)) return SERIES.get(id);
        java.util.List<String> all = new java.util.ArrayList<>();
        if (!exists(id)) for (String format : new String[]{"%s_%d", "%s_%02d"}) for (int from = 0; from < 2 && all.isEmpty(); from++) {
            for (int i = from; i < 100 && exists(String.format(format, id, i)); i++) all.add(String.format(format, id, i));
        }
        if (all.size() > 1) switch (id.substring(id.indexOf('/') + 1)) {
            case "effect", "generic", "glitter", "spark", "spell" -> java.util.Collections.reverse(all);
            case "leaf", "pale_oak" -> all = all.subList(0, Math.min(4, all.size()));
            case "cherry" -> {
                java.util.List<String> one = new java.util.ArrayList<>();
                for (int i = 0; i < all.size(); i += 3) one.add(all.get(i));
                all = one;
            }
            default -> {
            }
        }
        SERIES.put(id, all.size() > 1 ? all : null);
        return SERIES.get(id);
    }

    /** Ticks each frame of a particle stays: blasts are quick, smoke and leaves slow. */
    private static int seriesTicks(String id) {
        return switch (id.substring(id.indexOf('/') + 1)) {
            case "explosion", "sonic_boom" -> 1;
            case "big_smoke", "geyser_base", "geyser_plume", "geyser_poof", "noxious_gas", "cherry", "leaf", "pale_oak",
                 "orange_poplar", "red_poplar", "yellow_poplar" -> 4;
            default -> 2;
        };
    }

    private static boolean exists(String id) {
        return bytes(path(id)) != null;
    }

    private static String path(String id) {
        return "assets/" + id.substring(0, id.indexOf(':')) + "/textures/" + id.substring(id.indexOf(':') + 1) + ".png";
    }

    /** A file of the game or the base pack, or null. */
    static synchronized byte[] bytes(String path) {
        byte[] b = read(pack, path);
        if (b == null) b = BUNDLED.get(path);
        if (b == null && path.startsWith("assets/minecraft/")) {
            b = read(client, path);
            if (b == null) b = read(server, path);
        }
        return b;
    }

    /** True when the players' own game has exactly this file, so the pack only needs to point at it. */
    static synchronized boolean playersHave(String path, byte[] content) {
        byte[] b = samePlayers ? read(client, path) : read(server, path);
        return b != null && java.util.Arrays.equals(b, content);
    }

    private static byte[] read(ZipFile z, String path) {
        if (z == null) return null;
        var e = z.getEntry(path);
        if (e == null) return null;
        try (InputStream in = z.getInputStream(e)) {
            return in.readAllBytes();
        } catch (IOException ex) {
            return null;
        }
    }

    static BufferedImage image(String id) {
        if (TEXTURES.containsKey(id)) return TEXTURES.get(id);
        BufferedImage img = id.startsWith(InventoryIcons.ID) ? InventoryIcons.draw(id.substring(InventoryIcons.ID.length())) : series(id) != null ? stack(series(id)) : decode(bytes(path(id)));
        TEXTURES.put(id, img);
        return img;
    }

    /** The frames of a particle one under the other, centred in equal cells. */
    private static BufferedImage stack(java.util.List<String> ids) {
        int w = 1, h = 1;
        for (String i : ids) {
            BufferedImage f = image(i);
            if (f == null) return null;
            w = Math.max(w, f.getWidth());
            h = Math.max(h, f.getHeight());
        }
        BufferedImage out = new BufferedImage(w, h * ids.size(), BufferedImage.TYPE_INT_ARGB);
        for (int n = 0; n < ids.size(); n++) {
            BufferedImage f = image(ids.get(n));
            for (int y = 0; y < f.getHeight(); y++) for (int x = 0; x < f.getWidth(); x++)
                out.setRGB((w - f.getWidth()) / 2 + x, n * h + (h - f.getHeight()) / 2 + y, f.getRGB(x, y));
        }
        return out;
    }

    private static BufferedImage decode(byte[] b) {
        if (b == null) return null;
        try {
            BufferedImage img = ImageIO.read(new java.io.ByteArrayInputStream(b));
            if (img == null || img.getColorModel().getColorSpace().getType() != java.awt.color.ColorSpace.TYPE_GRAY) return img;
            // getRGB brightens grey PNGs (linear grey to sRGB): the game takes their values as they are
            var data = img.getRaster();
            int bits = img.getColorModel().getComponentSize(0), bands = data.getNumBands();
            BufferedImage out = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
                int g = data.getSample(x, y, 0) >> bits - 8, a = bands > 1 ? data.getSample(x, y, bands - 1) >> bits - 8 : 255;
                out.setRGB(x, y, a << 24 | g << 16 | g << 8 | g);
            }
            return out;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Glyph for a name with its modifiers (slot = drawn from the lower line of an 18 px slot, in a square), or null when
     * there is no such texture or size.
     */
    public static Ref ref(String name, boolean slot) {
        return ref(name, slot ? SLOT : 0);
    }

    /** hang: 0 = from the top of its line, SLOT, or n = n px below the top of its line, in a square (inside a [frame]). */
    static final int SLOT = -1;

    public static synchronized Ref ref(String name, int hang) {
        String key = (name.startsWith(OWN) ? book + "|" : "") + name + (hang == SLOT ? "#slot" : hang > 0 ? "#in" + hang : "");
        if (REFS.containsKey(key)) return REFS.get(key);
        Ref r = make(name, hang, key);
        REFS.put(key, r);
        return r;
    }

    /**
     * A drawing of a workstation screen ({@link StationParts}), n px below the top of its line; half = size S. Null when
     * the game at hand lacks its textures. The screens' grey background (C6C6C6) stays out.
     */
    static synchronized Ref station(String name, boolean half, int hang) {
        String key = "mesa|" + name + (half ? "|s" : "") + "#" + hang;
        if (REFS.containsKey(key)) return REFS.get(key);
        Ref r = null;
        StationParts.Part p = StationParts.of(name);
        if (p != null) {
            int n = p.frames().size();
            String tex = "bookui:font/gen/mesa_" + fileName(name.replace(':', '_'));
            BufferedImage out = new BufferedImage(p.w(), p.h() * n, BufferedImage.TYPE_INT_ARGB);
            boolean ok = true;
            for (int i = 0; i < n && ok; i++) for (StationParts.Blit b : p.frames().get(i)) {
                BufferedImage src = image("minecraft:" + b.tex());
                if (src == null) {
                    ok = false;
                    break;
                }
                boolean screen = !b.tex().endsWith("disabled_slot");     // the sprites carry that background too
                for (int y = 0; y < b.h(); y++) for (int x = 0; x < b.w(); x++) {
                    if (b.sx() + x >= src.getWidth() || b.sy() + y >= src.getHeight()) continue;
                    int c = src.getRGB(b.sx() + x, b.sy() + y);
                    if ((c >>> 24) != 0 && !(screen && (c & 0xFFFFFF) == 0xC6C6C6)) out.setRGB(b.dx() + x, i * p.h() + b.dy() + y, c);
                }
            }
            if (ok) try {
                int[] seq = null;
                if (n > 1) {
                    seq = new int[n * p.ticks()];
                    for (int i = 0; i < seq.length; i++) seq[i] = i / p.ticks();
                } else SHEETS.put(path(tex), png(out));
                r = glyphs(key, tex, out, new Cell(p.w(), p.h(), 1, n, seq), n > 1, half ? p.h() / 2 : p.h(), 7 - hang, false);
            } catch (IOException e) {
                ok = false;
            }
        }
        REFS.put(key, r);
        return r;
    }

    /** Height without size=: own size, reduced to fit 100 x 64 px. */
    static int natural(int w, int h) {
        double k = Math.min(1, Math.min(100.0 / w, 64.0 / h));
        return Math.max(OWN_MIN, (int) Math.floor(h * k + 0.5));
    }

    private static int ascent(int hang, int size) {
        // in a slot the picture hangs from the slot's last line: 1 px below the slot top (S: 1 px, L: 2 px)
        return hang == SLOT ? (size == 8 ? 6 : size - 1) : 7 - hang;
    }

    private static Ref make(String name, int hang, String key) {
        int size = 0, at = name.lastIndexOf('@');
        if (at > 0) {
            try {
                size = Integer.parseInt(name.substring(at + 1));
            } catch (NumberFormatException e) {
                return null;
            }
            if (!validSize(name, size)) return null;
            name = name.substring(0, at);
        }
        char mod = name.isEmpty() ? 0 : name.charAt(name.length() - 1);
        if (mod == '*' || mod == '~' || mod == '!') name = name.substring(0, name.length() - 1);
        else mod = 0;
        if (name.startsWith(OWN)) return makeOwn(name.substring(OWN.length()), mod, size, hang, key);
        String tex = texture(name);
        if (tex == null) return null;
        BufferedImage img = image(tex);
        if (img == null) return null;
        Cell c = cell(tex, img);
        if (c.w() > 256 || c.h() > 256) return null;           // the client's font atlas pages are 256 px
        // icons 8 px; items and blocks 16 px; mobs 48 px; everything else (interface, paintings...) its own size, if it fits
        if (size == 0) {
            size = ImageGlyphManager.iconTexture(name) != null ? 8
                    : tex.startsWith("minecraft:item/") || tex.startsWith("minecraft:block/") || tex.startsWith(InventoryIcons.ID) ? 16 : tex.startsWith(MOBS) ? 48 : natural(c.w(), c.h());
        }
        int ascent = ascent(hang, size);
        if (mod == '*') {
            if (!tex.startsWith("minecraft:") || c.w() != c.h()) return null;
            int tw = c.w();
            // named after the texture, not after what the book wrote: stone_sword and item/stone_sword are one sheet
            String gname = tex.substring(tex.indexOf(':') + 1).replaceFirst("^item/", "").replaceAll("[^a-z0-9_]", "_");
            Key font = Key.key("bookui", "glint/" + gname + "_" + size + (hang == SLOT ? "_slot" : hang > 0 ? "_in" + hang : ""));
            GLINTS.put(font.value(), new Glint(gname, tex, size, ascent, font));
            int right = 0;
            for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) {
                if ((img.getRGB(x * tw / CELL, y * tw / CELL) >>> 24) >= 26) right = Math.max(right, x + 1);
            }
            return new Ref(font, 0xE000, (int) (0.5F + right * ((float) size / CELL)) + 1, size, GLINT_FRAMES);
        }
        return glyphs(key, tex, img, c, mod == '~' && c.seq() != null, size, ascent, hang != 0);
    }

    private static Ref makeOwn(String name, char mod, int size, int hang, String key) {
        Own o = own.get(name);
        if (o == null || mod == '*') return null;
        String known = OWN_IDS.get(o);
        BufferedImage read = known == null || !TEXTURES.containsKey(known) ? decode(o.png()) : null;
        if (known == null && read == null) return null;
        String id = known != null ? known : "bookui:font/propia/" + fingerprint(o, read);
        OWN_IDS.put(o, id);
        BufferedImage img = TEXTURES.computeIfAbsent(id, k -> read);
        if (img == null || img.getWidth() < o.w() * o.cols() || o.w() > 256 || o.h() > 256) return null;
        SHEETS.putIfAbsent(path(id), o.png());
        if (size == 0) size = natural(o.w(), o.h());
        int ascent = ascent(hang, size);
        return glyphs(key, id, img, new Cell(o.w(), o.h(), o.cols(), img.getHeight() / o.h(), o.seq()),
                mod != '!' && o.frames() > 1, size, ascent, hang != 0);
    }

    /** The pixels, cells and timing of a picture in 20 letters: equal for equal pictures, whatever file they come from. */
    private static String fingerprint(Own o, BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight(), n = o.seq() == null ? 0 : o.seq().length;
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(4 * (7 + n + w * h));
        for (int v : new int[]{w, h, o.w(), o.h(), o.cols(), o.frames(), n}) b.putInt(v);
        for (int i = 0; i < n; i++) b.putInt(o.seq()[i]);
        for (int p : img.getRGB(0, 0, w, h, null, 0, w)) b.putInt((p >>> 24) == 0 ? 0 : p);
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1").digest(b.array())).substring(0, 20);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Lower-case ASCII name usable as a path in a resource pack. */
    static String fileName(String s) {
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_");
        return n.isEmpty() ? "libro" : n;
    }

    private static Ref glyphs(String key, String tex, BufferedImage img, Cell c, boolean anim, int size, int ascent, boolean slot) {
        String what = tex + "|" + size + "|" + ascent + (anim ? "|anim" : "") + (slot && c.w() != c.h() ? "|sq" : "");
        Ref r = SHARED.get(what);
        if (r == null) {
            r = newGlyphs(key, tex, img, c, anim, size, ascent, slot);
            if (r != null) SHARED.put(what, r);
        }
        return r;
    }

    private static Ref newGlyphs(String key, String tex, BufferedImage img, Cell c, boolean anim, int size, int ascent, boolean slot) {
        int n = 1;
        if (anim) for (int f : c.seq()) n = Math.max(n, f + 1);
        // an animation gets its own sheet: every frame must be equally wide for the client (a last column that is almost
        // transparent), or what follows it would dance; a slot is square, so the picture is centred in a square
        if (anim || series(tex) != null || tex.startsWith(InventoryIcons.ID) || slot && c.w() != c.h()) {
            int side = Math.max(c.w(), c.h()), cw = slot ? side : c.w(), ch = slot ? side : c.h();
            int cols = (int) Math.ceil(Math.sqrt(n)), rows = (n + cols - 1) / cols;
            BufferedImage out = new BufferedImage(cw * cols, ch * rows, BufferedImage.TYPE_INT_ARGB);
            for (int i = 0; i < n; i++) {
                int sx = i % c.cols() * c.w(), sy = i / c.cols() * c.h(), dx = i % cols * cw, dy = i / cols * ch;
                for (int y = 0; y < c.h(); y++) for (int x = 0; x < c.w(); x++) {
                    if (sx + x < img.getWidth() && sy + y < img.getHeight())
                        out.setRGB(dx + (cw - c.w()) / 2 + x, dy + (ch - c.h()) / 2 + y, img.getRGB(sx + x, sy + y));
                }
                int lx = dx + cw - 1, ly = dy + ch - 1;
                if (anim && (out.getRGB(lx, ly) >>> 24) == 0) out.setRGB(lx, ly, 0x01FFFFFF);
            }
            tex = "bookui:font/gen/" + fileName(tex.substring(tex.indexOf(':') + 1).replace("font/", "")) + (anim ? "_anim" : "") + (slot && c.w() != c.h() ? "_sq" : "");
            try {
                SHEETS.put(path(tex), png(out));
            } catch (IOException e) {
                return null;
            }
            img = out;
            c = new Cell(cw, ch, cols, rows, c.seq());
        }
        int right = anim ? c.w() : 0;
        for (int x = 0; x < c.w() && !anim; x++) for (int y = 0; y < c.h(); y++) if ((img.getRGB(x, y) >>> 24) != 0) right = x + 1;
        if (nextCp < 0xF0000 && nextCp + n > 0xF8FF) nextCp = 0xF0000;
        int cp = nextCp;
        nextCp += n;
        StringBuilder chars = new StringBuilder();
        for (int i = 0, k = 0; i < c.rows(); i++) {
            chars.append(i > 0 ? ", \"" : "\"");
            for (int j = 0; j < c.cols(); j++, k++) chars.append(k < n ? esc(cp + k) : "\\u0000");
            chars.append('"');
        }
        PICS.put(key, new Pic(tex, cp, size, ascent, chars.toString()));
        return new Ref(FONT, cp, (int) (0.5F + right * ((float) size / c.h())) + 1, size, n, n > 1 ? c.seq() : null);
    }

    /** The cell of a texture: animated strips (.mcmeta "animation") have one per frame, one column. */
    static Cell cell(String id, BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        if (id.startsWith(InventoryIcons.ID)) return new Cell(w, w, 1, h / w, InventoryIcons.seq(id.substring(InventoryIcons.ID.length())));
        if (series(id) != null) {
            int n = series(id).size(), ticks = seriesTicks(id);
            int[] seq = new int[n * ticks];
            for (int i = 0; i < seq.length; i++) seq[i] = i / ticks;
            return new Cell(w, h / n, 1, n, seq);
        }
        byte[] meta = bytes(path(id) + ".mcmeta");
        if (meta != null) try {
            var root = com.google.gson.JsonParser.parseString(new String(meta, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("animation")) {
                var a = root.getAsJsonObject("animation");
                boolean mw = a.has("width"), mh = a.has("height");
                int fw = mw ? a.get("width").getAsInt() : mh ? w : Math.min(w, h);
                int fh = mh ? a.get("height").getAsInt() : mw ? h : Math.min(w, h);
                int cols = Math.max(1, w / fw), rows = Math.max(1, h / fh), time = a.has("frametime") ? a.get("frametime").getAsInt() : 1;
                java.util.List<Integer> seq = new java.util.ArrayList<>();
                if (a.has("frames")) {
                    for (var f : a.getAsJsonArray("frames")) {
                        int i = f.isJsonObject() ? f.getAsJsonObject().get("index").getAsInt() : f.getAsInt();
                        int t = f.isJsonObject() && f.getAsJsonObject().has("time") ? f.getAsJsonObject().get("time").getAsInt() : time;
                        for (int k = 0; k < t && i < cols * rows; k++) seq.add(i);
                    }
                } else for (int i = 0; i < cols * rows; i++) for (int k = 0; k < time; k++) seq.add(i);
                return new Cell(fw, fh, cols, rows, seq.isEmpty() ? null : seq.stream().mapToInt(Integer::intValue).toArray());
            }
        } catch (RuntimeException ignored) {
            // unreadable .mcmeta: a plain picture
        }
        return new Cell(w, h, 1, 1, null);
    }

    // ------------------------------------------------------------------ pack files

    /** Fonts and sheets for everything registered so far (path in the pack -> bytes). */
    public static synchronized Map<String, byte[]> files() throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        StringBuilder dyn = new StringBuilder("{\n  \"providers\": [");
        boolean first = true;
        for (Pic p : PICS.values()) {
            dyn.append(first ? "\n" : ",\n").append(provider(p.texture(), p.height(), p.ascent(), p.chars()));
            first = false;
        }
        out.put("assets/bookui/font/dyn.json", dyn.append("\n  ]\n}\n").toString().getBytes(StandardCharsets.UTF_8));
        out.putAll(SHEETS);
        // every enchanted item is 1650 pictures to calculate: one item per processor, on what is left of them
        Map<String, BufferedImage> items = new LinkedHashMap<>();
        for (Glint g : GLINTS.values()) items.putIfAbsent(g.item(), image(g.texture()));
        BufferedImage shine = items.isEmpty() ? null : image("minecraft:misc/enchanted_glint_item");
        if (!items.isEmpty() && shine == null) throw new IOException("misc/enchanted_glint_item is not in the client jar");
        Map<String, byte[]> sheets = new java.util.concurrent.ConcurrentHashMap<>();
        java.util.concurrent.ForkJoinPool pool = new java.util.concurrent.ForkJoinPool(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
        try {
            pool.submit(() -> items.entrySet().parallelStream().forEach(i -> {
                try {
                    sheets.put(i.getKey(), png(glintSheet(i.getValue(), shine)));
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            })).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IOException(e.getCause());
        } finally {
            pool.shutdownNow();
        }
        for (String k : items.keySet()) out.put("assets/bookui/textures/font/glint/" + k + ".png", sheets.get(k));
        for (Glint g : GLINTS.values()) {
            String sheet = "bookui:font/glint/" + g.item();
            StringBuilder rows = new StringBuilder();
            for (int r = 0; r < GLINT_FRAMES / COLS; r++) {
                if (r > 0) rows.append(", ");
                rows.append('"');
                for (int c = 0; c < COLS; c++) rows.append(esc(0xE000 + r * COLS + c));
                rows.append('"');
            }
            out.put("assets/bookui/font/" + g.font().value() + ".json", ("{\n  \"providers\": [\n"
                    + provider(sheet, g.height(), g.ascent(), rows.toString())
                    + "\n  ]\n}\n").getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    /** The pack is written: the pictures it was made from are tens of MB nobody needs until the next reload. */
    public static synchronized void trim() {
        SHEETS.clear();
        TEXTURES.clear();
        InventoryIcons.clear();
    }

    public static synchronized String summary() {
        return PICS.size() + " pictures, " + GLINTS.size() + " glints";
    }

    private static String provider(String texture, int height, int ascent, String chars) {
        String file = texture.substring(0, texture.indexOf(':') + 1) + texture.substring(texture.indexOf(':') + 1) + ".png";
        return "    {\n      \"type\": \"bitmap\",\n      \"file\": \"" + file + "\",\n      \"height\": " + height
                + ",\n      \"ascent\": " + ascent + ",\n      \"chars\": [" + chars + "]\n    }";
    }

    private static String esc(int cp) {
        StringBuilder b = new StringBuilder();
        for (char c : Character.toChars(cp)) b.append(String.format("\\u%04X", (int) c));
        return b.toString();
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bo);
        return bo.toByteArray();
    }

    /**
     * The glint, frame by frame, with the exact 1.21.11 maths (RenderStateShard.setupGlintTexturing +
     * shaders/core/glint.fsh + the GLINT blend): the glint texture is sampled at T(-g, h) * Rz(10 deg) * S(8) * atlasUV,
     * l = millis * 0.5 * 8, g = (l % 110000) / 110000, h = (l % 30000) / 30000, bilinear and repeating; colour =
     * tex * 0.75; out = item + colour^2 where the item is opaque. 1650 frames = one loop (82.5 s at 20 fps), 2 samples per
     * item pixel (exact at GUI scale 2).
     */
    static BufferedImage glintSheet(BufferedImage item, BufferedImage glint) {
        int n = CELL, T = glint.getWidth(), tw = item.getWidth();
        double th = Math.PI / 18, cos = Math.cos(th), sin = Math.sin(th);
        float[][][] gt = new float[T][T][3];
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int c = glint.getRGB(x, y);
            gt[y][x] = new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
        }
        BufferedImage out = new BufferedImage(COLS * n, (GLINT_FRAMES / COLS) * n, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < GLINT_FRAMES; f++) {
            long l = 200L * f;
            double g = (l % 110000) / 110000.0, h = (l % 30000) / 30000.0;
            int ox = (f % COLS) * n, oy = (f / COLS) * n;
            for (int py = 0; py < n; py++) for (int px = 0; px < n; px++) {
                int c = item.getRGB(px * tw / n, py * tw / n);
                if ((c >>> 24) < 26) continue;
                double x = (px + 0.5) / SS, y = (py + 0.5) / SS;
                double u = 8 * x / 1024, v = 8 * y / 512;
                double su = u * cos - v * sin - g, sv = u * sin + v * cos + h;
                double gx = su * T - 0.5, gy = sv * T - 0.5;
                int x0 = (int) Math.floor(gx), y0 = (int) Math.floor(gy);
                double fx = gx - x0, fy = gy - y0;
                int a0 = Math.floorMod(x0, T), a1 = Math.floorMod(x0 + 1, T), b0 = Math.floorMod(y0, T), b1 = Math.floorMod(y0 + 1, T);
                int rgb = 0;
                for (int k = 0; k < 3; k++) {
                    double gl = (gt[b0][a0][k] * (1 - fx) * (1 - fy) + gt[b0][a1][k] * fx * (1 - fy)
                            + gt[b1][a0][k] * (1 - fx) * fy + gt[b1][a1][k] * fx * fy) * 0.75;
                    double d = ((c >> (16 - 8 * k)) & 255) / 255.0;
                    rgb |= (int) Math.round(Math.min(1, d + gl * gl) * 255) << (16 - 8 * k);
                }
                out.setRGB(ox + px, oy + py, (c & 0xFF000000) | rgb);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ client jar

    /** .minecraft folders of the launcher on this machine. */
    private static java.util.List<Path> launcherVersions() {
        String home = System.getProperty("user.home"), appdata = System.getenv("APPDATA");
        java.util.List<Path> out = new java.util.ArrayList<>();
        for (String base : new String[]{appdata == null ? null : appdata + "/.minecraft", home + "/.minecraft",
                home + "/Library/Application Support/minecraft"}) {
            if (base != null && Files.isDirectory(Path.of(base, "versions"))) out.add(Path.of(base, "versions"));
        }
        return out;
    }

    /** The jar of one exact version (launcher or cache), or null. Never downloads. */
    public static Path findVersion(String version, Path cacheDir) {
        Path cached = cacheDir.resolve("client-" + version + ".jar");
        if (Files.isRegularFile(cached)) return cached;
        for (Path v : launcherVersions()) {
            Path p = v.resolve(version).resolve(version + ".jar");
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }

    /** world_version of a client jar's version.json, or -1 (older than 1.14, or not a release: snapshots, -pre, -rc). */
    private static long worldVersion(Path jar) {
        try (ZipFile z = new ZipFile(jar.toFile())) {
            byte[] b = read(z, "version.json");
            if (b == null) return -1;
            var v = com.google.gson.JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
            return v.get("id").getAsString().matches("\\d+(\\.\\d+)+") ? v.get("world_version").getAsLong() : -1;
        } catch (IOException | RuntimeException e) {
            return -1;
        }
    }

    /**
     * The client jar of the NEWEST Minecraft release at hand: the configured path, else the newest one in the launcher's
     * folder or plugins/BookUI/cache, else (download = true) the latest release from Mojang, cached and checked
     * against its SHA-1.
     */
    public static Path findNewest(String configured, Path cacheDir, boolean download, Logger log) {
        if (configured != null && !configured.isBlank() && !configured.equalsIgnoreCase("auto")) {
            Path p = Path.of(configured);
            if (Files.isRegularFile(p)) return p;
            log.warning("[assets] client-jar '" + configured + "' does not exist");
        }
        java.util.List<Path> jars = new java.util.ArrayList<>();
        for (Path v : launcherVersions()) {
            try (var dirs = Files.list(v)) {
                dirs.map(d -> d.resolve(d.getFileName() + ".jar")).filter(Files::isRegularFile).sorted().forEach(jars::add);
            } catch (IOException ignored) {
            }
        }
        if (Files.isDirectory(cacheDir)) try (var files = Files.list(cacheDir)) {
            files.filter(f -> f.getFileName().toString().matches("client-.+\\.jar")).sorted().forEach(jars::add);
        } catch (IOException ignored) {
        }
        Path best = null;
        long top = -1;
        for (Path j : jars) {
            long w = worldVersion(j);
            if (w > top) {
                top = w;
                best = j;
            }
        }
        if (best != null || !download) return best;
        try {
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
            com.google.gson.JsonObject manifest = json(http, "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
            String version = manifest.getAsJsonObject("latest").get("release").getAsString(), url = null;
            log.info("[assets] downloading the " + version + " client from Mojang (only once)...");
            for (var v : manifest.getAsJsonArray("versions")) {
                if (v.getAsJsonObject().get("id").getAsString().equals(version)) url = v.getAsJsonObject().get("url").getAsString();
            }
            if (url == null) throw new IOException("version " + version + " is not in Mojang's list");
            com.google.gson.JsonObject dl = json(http, url).getAsJsonObject("downloads").getAsJsonObject("client");
            Files.createDirectories(cacheDir);
            Path cached = cacheDir.resolve("client-" + version + ".jar"), tmp = cacheDir.resolve("client-" + version + ".jar.part");
            http.send(HttpRequest.newBuilder(URI.create(dl.get("url").getAsString())).build(), HttpResponse.BodyHandlers.ofFile(tmp));
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
            String sha = java.util.HexFormat.of().formatHex(md.digest(Files.readAllBytes(tmp)));
            if (!sha.equalsIgnoreCase(dl.get("sha1").getAsString())) {
                Files.deleteIfExists(tmp);
                throw new IOException("the SHA-1 of the downloaded client does not match");
            }
            Files.move(tmp, cached, StandardCopyOption.REPLACE_EXISTING);
            return cached;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warning("[assets] the client could not be downloaded: " + e.getMessage());
            return null;
        }
    }

    private static com.google.gson.JsonObject json(HttpClient http, String url) throws IOException, InterruptedException {
        String body = http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString()).body();
        return com.google.gson.JsonParser.parseString(body).getAsJsonObject();
    }
}
