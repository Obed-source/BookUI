package dev.bookui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Knows every custom glyph of the resource pack.
 *
 * <p>The plugin cannot ask the client how wide a glyph is, so this class reads the SAME font JSON and PNGs
 * that the client will load (from the pack ZIP) and reproduces the vanilla bitmap-provider math:
 * <pre>
 *   scale   = height / cellHeight
 *   width   = last non-transparent column of the cell + 1      (transparent right margin is trimmed!)
 *   advance = (int)(0.5 + width * scale) + 1
 * </pre>
 * With exact advances we can centre images, align table columns and tile mosaics pixel-perfectly.
 */
public final class ImageGlyphManager {

    public static final Key FONT_IMG = Key.key("bookui", "img");
    public static final Key FONT_ANIM = Key.key("bookui", "anim");
    public static final Key FONT_SPACE = Key.key("bookui", "space");

    /** Logical names used by the book -> code point declared in the font JSON. */
    private static final Map<String, Integer> NAMES = new LinkedHashMap<>();

    static {
        NAMES.put("allay_63", 0xE000);
        NAMES.put("piglin_63", 0xE001);
        NAMES.put("warden_63", 0xE002);
        NAMES.put("allay_36", 0xE003);
        NAMES.put("piglin_36", 0xE004);
        NAMES.put("warden_36", 0xE005);
        for (int i = 0; i < 9; i++) NAMES.put("breeze_tile_" + i, 0xE010 + i);
        NAMES.put("divider", 0xE020);
        for (int i = 0; i < 3; i++) NAMES.put("tabbar_" + i, 0xE021 + i);
        NAMES.put("segment", 0xE024);
        NAMES.put("button", 0xE025);
        NAMES.put("tabbar_none", 0xE026);
        NAMES.put("vline", 0xE027);
        NAMES.put("hline", 0xE028);
        NAMES.put("fill", 0xE029);
        String[] icons = {"heart", "sword", "boot", "shield", "star", "map", "chest", "eye", "lock", "check", "clock", "pin", "gold", "cross"};
        for (int i = 0; i < icons.length; i++) NAMES.put("icon_" + icons[i], 0xE040 + i);
        String[] heads = {"allay", "piglin", "warden", "enderman", "breeze", "creeper"};
        for (int i = 0; i < heads.length; i++) NAMES.put("head_" + heads[i], 0xE060 + i);
        NAMES.put("allay_mcmeta_strip", 0xE070);
        for (int i = 0; i < 4; i++) NAMES.put("allay_frame_" + i, 0xE071 + i);
        for (int i = 0; i < 4; i++) NAMES.put("anim_frame_" + i, 0xE100 + i);
    }

    /**
     * Icons that exist as REAL game textures in vanilla atlases (1.21.11 names). With vanilla icons enabled they are
     * sent as 1.21.9+ "object" sprite components: no resource pack bytes, always the player's own textures.
     */
    private static final Map<String, String[]> VANILLA = new LinkedHashMap<>();

    static {
        VANILLA.put("icon_heart", new String[]{"minecraft:gui", "hud/heart/full"});
        VANILLA.put("icon_check", new String[]{"minecraft:gui", "icon/checkmark"});
        VANILLA.put("icon_sword", new String[]{"minecraft:items", "item/iron_sword"});
        VANILLA.put("icon_boot", new String[]{"minecraft:items", "item/iron_boots"});
        VANILLA.put("icon_shield", new String[]{"minecraft:items", "item/iron_chestplate"});
        VANILLA.put("icon_star", new String[]{"minecraft:items", "item/nether_star"});
        VANILLA.put("icon_map", new String[]{"minecraft:items", "item/map"});
        VANILLA.put("icon_chest", new String[]{"minecraft:items", "item/bundle"});
        VANILLA.put("icon_eye", new String[]{"minecraft:items", "item/ender_eye"});
        VANILLA.put("icon_lock", new String[]{"minecraft:items", "item/trial_key"});
        VANILLA.put("icon_clock", new String[]{"minecraft:items", "item/clock_00"});
        VANILLA.put("icon_pin", new String[]{"minecraft:items", "item/compass_16"});
        VANILLA.put("icon_gold", new String[]{"minecraft:items", "item/gold_ingot"});
        for (String mob : new String[]{"allay", "piglin", "warden", "enderman", "breeze", "creeper"}) {
            VANILLA.put("head_" + mob, new String[]{"minecraft:items", "item/" + mob + "_spawn_egg"});
        }
    }

    /** Assumed advance of an 8x8 object sprite (8 px + 1 px spacing, like a custom 8 px icon). */
    public static final int SPRITE_ADVANCE = 9;

    private boolean vanillaIcons;

    /**
     * Vanilla icons through font bookui:vanilla (providers pointing at the client's own textures) with EXACT advances
     * measured from those textures (vanillaicons.txt). Object sprite components are no longer used: their width
     * depends on the sprite (the 9x8 checkmark is 10 px, not 9) and mis-centred whole Dialog rows.
     */
    private static final Key FONT_VANILLA = Key.key("bookui", "vanilla");
    private static final Map<String, int[]> VANILLA_FONT = loadVanillaFont();

    private static Map<String, int[]> loadVanillaFont() {
        Map<String, int[]> m = new LinkedHashMap<>();
        try (var in = ImageGlyphManager.class.getResourceAsStream("/vanillaicons.txt")) {
            if (in == null) return m;
            for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] p = l.trim().split(" ");
                m.put(p[0], new int[]{Integer.parseInt(p[1], 16), Integer.parseInt(p[2])});
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // no vanilla icons: the pack's own glyphs are used
        }
        return m;
    }

    /** @return true if vanilla icons are now active (needs vanillaicons.txt in the plugin jar). */
    public boolean setVanillaIcons(boolean wanted) {
        vanillaIcons = wanted && !VANILLA_FONT.isEmpty();
        vanillaActive = vanillaIcons;
        return vanillaIcons;
    }

    private static volatile boolean vanillaActive;

    /**
     * Texture ("ns:path") of an icon, for drawing it at other sizes: the game's own texture when vanilla icons are on,
     * the pack's glyph otherwise; null for names that are not icons.
     */
    public static String iconTexture(String name) {
        if (!name.startsWith("icon_") && !name.startsWith("head_")) return null;
        if (!NAMES.containsKey(name)) return null;
        String[] v = VANILLA.get(name);
        if (vanillaActive && v != null) return "minecraft:" + (v[0].equals("minecraft:gui") ? "gui/sprites/" : "") + v[1];
        return "bookui:font/" + name;
    }

    public boolean vanillaIcons() {
        return vanillaIcons;
    }

    private boolean useVanilla(String name) {
        return vanillaIcons && VANILLA_FONT.containsKey(name);
    }

    public record Glyph(String name, int codePoint, Key font, int height, int ascent, int advance) {
        /** Text lines (9 px each) covered by a glyph whose top is aligned with the line top (ascent 7). */
        public int linesCovered() {
            int top = 7 - ascent;               // offset from the line top
            return Math.max(1, (int) Math.ceil((top + height) / 9.0));
        }
    }

    private final Logger logger;
    private final Map<Integer, Glyph> byCodePoint = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();

    public ImageGlyphManager(Logger logger) {
        this.logger = logger;
    }

    /** (Re)loads glyph metrics from the resource pack ZIP. Safe to call on /bookui reload. */
    public void load(Path packZip) {
        byCodePoint.clear();
        problems.clear();
        try (ZipFile zip = new ZipFile(packZip.toFile())) {
            readFont(zip, FONT_IMG);
            readFont(zip, FONT_ANIM);
        } catch (IOException e) {
            problems.add("Cannot read resource pack " + packZip + ": " + e.getMessage());
        }
        for (Map.Entry<String, Integer> e : NAMES.entrySet()) {
            if (!byCodePoint.containsKey(e.getValue())) {
                problems.add("Glyph '" + e.getKey() + "' (U+" + Integer.toHexString(e.getValue()).toUpperCase() + ") missing in pack");
            }
        }
        problems.forEach(p -> logger.warning("[glyphs] " + p));
        logger.info("[glyphs] loaded " + byCodePoint.size() + " glyphs from " + packZip.getFileName());
    }

    private void readFont(ZipFile zip, Key font) throws IOException {
        String path = "assets/" + font.namespace() + "/font/" + font.value() + ".json";
        ZipEntry entry = zip.getEntry(path);
        if (entry == null) {
            problems.add("Font file missing: " + path);
            return;
        }
        JsonObject root;
        try (InputStream in = zip.getInputStream(entry)) {
            root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (JsonElement el : root.getAsJsonArray("providers")) {
            JsonObject p = el.getAsJsonObject();
            if (!"bitmap".equals(p.get("type").getAsString())) continue;
            String file = p.get("file").getAsString();                 // bookui:font/allay.png
            String ns = file.contains(":") ? file.substring(0, file.indexOf(':')) : "minecraft";
            String texPath = "assets/" + ns + "/textures/" + file.substring(file.indexOf(':') + 1);
            int height = p.has("height") ? p.get("height").getAsInt() : 8;
            int ascent = p.get("ascent").getAsInt();
            if (ascent > height) {
                // The client rejects the WHOLE font (every glyph becomes a box) with "Ascent X higher than height Y".
                problems.add(font.asString() + ": provider " + file + " has ascent " + ascent + " > height " + height
                        + " -> el cliente descarta TODA la fuente");
            }
            ZipEntry tex = zip.getEntry(texPath);
            if (tex == null) {
                problems.add("Texture missing: " + texPath);
                continue;
            }
            BufferedImage img;
            try (InputStream in = zip.getInputStream(tex)) {
                img = ImageIO.read(in);
            }
            JsonArray rows = p.getAsJsonArray("chars");
            int rowCount = rows.size();
            int colCount = rows.get(0).getAsString().codePointCount(0, rows.get(0).getAsString().length());
            int cellW = img.getWidth() / colCount;
            int cellH = img.getHeight() / rowCount;
            if (cellW > 256 || cellH > 256) {
                // Confirmed in the 1.21.11 client: such glyphs render as a white box (font atlas pages are 256 px).
                problems.add(font.asString() + ": " + file + " cell " + cellW + "x" + cellH
                        + " > 256 px -> el cliente lo dibuja como cuadro blanco");
            }
            float scale = (float) height / (float) cellH;
            for (int r = 0; r < rowCount; r++) {
                int[] cps = rows.get(r).getAsString().codePoints().toArray();
                for (int c = 0; c < cps.length; c++) {
                    if (cps[c] == 0 || cps[c] == ' ') continue;
                    int actual = actualWidth(img, c * cellW, r * cellH, cellW, cellH);
                    int advance = (int) (0.5F + actual * scale) + 1;
                    String name = nameOf(cps[c]);
                    byCodePoint.put(cps[c], new Glyph(name, cps[c], font, height, ascent, advance));
                }
            }
        }
    }

    /** Same scan as vanilla BitmapProvider: rightmost column containing any pixel with alpha != 0. */
    private static int actualWidth(BufferedImage img, int x0, int y0, int w, int h) {
        for (int x = w - 1; x >= 0; x--) {
            for (int y = 0; y < h; y++) {
                if ((img.getRGB(x0 + x, y0 + y) >>> 24) != 0) return x + 1;
            }
        }
        return 0;
    }

    private static String nameOf(int cp) {
        for (Map.Entry<String, Integer> e : NAMES.entrySet()) if (e.getValue() == cp) return e.getKey();
        return "U+" + Integer.toHexString(cp);
    }

    // ------------------------------------------------------------------ queries

    /** True if the book knows a glyph of this name (pack font bookui:img / bookui:anim). */
    public static boolean known(String name) {
        return NAMES.containsKey(name);
    }

    public Glyph glyph(String name) {
        Integer cp = NAMES.get(name);
        if (cp == null) throw new IllegalArgumentException("Unknown glyph name " + name);
        Glyph g = byCodePoint.get(cp);
        if (g != null) return g;
        // Pack not readable: fall back to a plausible guess so the layout still builds.
        Key font = cp >= 0xE100 ? FONT_ANIM : FONT_IMG;
        return new Glyph(name, cp, font, 8, 7, 9);
    }

    public int advance(String name) {
        return useVanilla(name) ? VANILLA_FONT.get(name)[1] : glyph(name).advance();
    }

    /** White colour = untinted. Book text is black by default, and glyphs are MULTIPLIED by the text colour. */
    public Component component(String name) {
        return component(name, NamedTextColor.WHITE);
    }

    public Component component(String name, TextColor tint) {
        int cp;
        Key font;
        if (useVanilla(name)) {
            cp = VANILLA_FONT.get(name)[0];
            font = FONT_VANILLA;
        } else {
            Glyph g = glyph(name);
            cp = g.codePoint();
            font = g.font();
        }
        return Component.text(new String(Character.toChars(cp)))
                .font(font)
                .color(tint)
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.ITALIC, false)
                .decoration(TextDecoration.UNDERLINED, false)
                .decoration(TextDecoration.OBFUSCATED, false);
    }

    public int loadedCount() {
        return byCodePoint.size();
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }
}
