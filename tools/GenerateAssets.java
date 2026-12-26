import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/**
 * Generates every texture and font definition of the BookUI resource pack.
 *
 * Run with:  java tools/GenerateAssets.java resourcepack
 * (or ./gradlew generateAssets)
 *
 * All illustrations are ORIGINAL vector drawings made with Java2D (no Mojang textures).
 * Rule used everywhere: texture size = rendered GUI height * 4, so at GUI scale 4 one texel = one screen pixel.
 */
public class GenerateAssets {

    static Path root;
    static final List<String> imgProviders = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        root = Path.of(args.length > 0 ? args[0] : "resourcepack");
        Path fontTex = root.resolve("assets/bookui/textures/font");
        Files.createDirectories(fontTex);
        Files.createDirectories(root.resolve("assets/bookui/font"));
        Files.createDirectories(root.resolve("assets/bookui/textures/block"));

        // ---------- Large illustrations (one texture, several glyph sizes) ----------
        save(mob("allay", 0, 252), "allay");
        save(mob("piglin", 0, 252), "piglin");
        save(mob("warden", 0, 252), "warden");
        bitmap("allay", 63, 7, "\\uE000");
        bitmap("piglin", 63, 7, "\\uE001");
        bitmap("warden", 63, 7, "\\uE002");
        bitmap("allay", 36, 7, "\\uE003");
        bitmap("piglin", 36, 7, "\\uE004");
        bitmap("warden", 36, 7, "\\uE005");

        // ---------- Mosaic: breeze split into a 3x3 grid of 9px tiles ----------
        save(mob("breeze", 0, 108), "breeze_grid");
        imgProviders.add(provider("breeze_grid", 9, 7,
                "\"\\uE010\\uE011\\uE012\",\"\\uE013\\uE014\\uE015\",\"\\uE016\\uE017\\uE018\""));

        // ---------- UI pieces ----------
        // NOTE: font glyph cells must fit the client's 256x256 font atlas page. Wider textures render as a
        // white box (seen in-game with the first 448 px versions). Wide UI pieces are therefore drawn at 2x (224 px).
        save(half(divider()), "divider");
        bitmap("divider", 5, 5, "\\uE020");
        for (int i = 0; i < 3; i++) {
            save(half(tabBar(i)), "tabbar_" + i);
            bitmap("tabbar_" + i, 3, 2, "\\uE02" + (1 + i));
        }
        save(half(tabBar(-1)), "tabbar_none");
        bitmap("tabbar_none", 3, 2, "\\uE026");
        // Box/table pieces. vline: 1x9 GUI px, spans a whole text line, so stacked lines form a continuous border.
        // hline: 112x1 GUI px at the LAST pixel row of the line (ascent -1 -> top = 7 - (-1) = 8), below the text.
        // fill: 8x8 white block, tinted by text colour; used for backgrounds (layering test).
        save(solid(4, 36, 0x5A3A1E), "vline");
        bitmap("vline", 9, 7, "\\uE027");
        save(solid(224, 2, 0x5A3A1E), "hline");
        bitmap("hline", 1, -1, "\\uE028");
        save(solid(32, 32, 0xFFFFFF), "fill");
        bitmap("fill", 8, 7, "\\uE029");
        save(segment(), "segment");
        bitmap("segment", 5, 5, "\\uE024");
        save(button(), "button");
        bitmap("button", 11, 9, "\\uE025");

        // ---------- 8px icons ----------
        String[] icons = {"heart", "sword", "boot", "shield", "star", "map", "chest", "eye", "lock", "check", "clock", "pin", "gold", "cross"};
        for (int i = 0; i < icons.length; i++) {
            save(icon(icons[i]), "icon_" + icons[i]);
            bitmap("icon_" + icons[i], 8, 7, String.format("\\uE%03X", 0x40 + i));
        }
        String[] heads = {"allay", "piglin", "warden", "enderman", "breeze", "creeper"};
        for (int i = 0; i < heads.length; i++) {
            save(head(heads[i]), "head_" + heads[i]);
            bitmap("head_" + heads[i], 8, 7, String.format("\\uE%03X", 0x60 + i));
        }

        // ---------- Animation experiment A: font texture WITH .png.mcmeta ----------
        BufferedImage strip = new BufferedImage(64, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D sg = strip.createGraphics();
        for (int f = 0; f < 4; f++) sg.drawImage(mob("allay", f, 64), 0, f * 64, null);
        sg.dispose();
        save(strip, "allay_mcmeta_strip");
        Files.writeString(fontTex.resolve("allay_mcmeta_strip.png.mcmeta"),
                "{\n  \"animation\": { \"frametime\": 4 }\n}\n");
        bitmap("allay_mcmeta_strip", 36, 7, "\\uE070");

        // ---------- Animation experiment B: obfuscated font (4 frames, same advance) ----------
        BufferedImage frames = new BufferedImage(108 * 4, 108, BufferedImage.TYPE_INT_ARGB);
        Graphics2D fg = frames.createGraphics();
        for (int f = 0; f < 4; f++) fg.drawImage(mob("allay", f, 108), f * 108, 0, null);
        fg.dispose();
        // Force identical "actual width" in every cell: alpha=1 pixel in the last column of each frame.
        for (int f = 0; f < 4; f++) frames.setRGB(f * 108 + 107, 107, 0x01FFFFFF);
        save(frames, "allay_frames");
        writeFont("anim", List.of(provider("allay_frames", 27, 7, "\"\\uE100\\uE101\\uE102\\uE103\"")));
        // Same frames, visible side by side in the normal image font
        imgProviders.add(provider("allay_frames", 27, 7, "\"\\uE071\\uE072\\uE073\\uE074\""));

        // ---------- Animation experiment C: block-atlas sprite for 1.21.9+ "object" components ----------
        BufferedImage atlasStrip = new BufferedImage(32, 128, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ag = atlasStrip.createGraphics();
        for (int f = 0; f < 4; f++) ag.drawImage(mob("allay", f, 32), 0, f * 32, null);
        ag.dispose();
        ImageIO.write(atlasStrip, "png", root.resolve("assets/bookui/textures/block/allay_wings.png").toFile());
        Files.writeString(root.resolve("assets/bookui/textures/block/allay_wings.png.mcmeta"),
                "{\n  \"animation\": { \"frametime\": 3 }\n}\n");

        writeFont("img", imgProviders);
        writeDialogFont();
        writeSpaceFont();
        writePackMeta();
        MedievalTheme.write(root.resolveSibling("themes").resolve("template-1"));
        Spread.write(root.resolveSibling("themes").resolve("template-1"), true);
        Spread.write(root.resolveSibling("themes").resolve("template-2"), false);
        writeBoxFont();
        Skins.write(root);
        Models.write(root);
        CharWidths.write(root);
        VanillaIcons.write(root);
        Rig.write(root);
        Pictures.write(root);
        Glint.write(root);
        System.out.println("Assets generated in " + root.toAbsolutePath());
    }

    /**
     * "Real skins": a mob drawn from the CLIENT'S OWN entity texture, assembled from the faces of its model (front
     * view). Nothing of Mojang's is copied into the pack: each font provider points at minecraft:entity/...png and cuts
     * it into 1-texel cells, so every texel is a character. One provider per output row (its ascent places the row);
     * a row is one string: texel glyph + (-1) or a transparent gap of S px. Works with HD packs too (cells scale).
     *
     * Needs the client jar only to know which texels are transparent (alpha); without it the skins are not regenerated.
     */
    /**
     * 3D renders (oblique projection) and animations from the client's own entity textures, like {@link Skins}.
     * Every model is a list of boxes with the vanilla cube UV layout; we draw the front (-z), right (+x) and top (-y)
     * faces, texel by texel, far to near (painter's algorithm). One texel = an S x S glyph; depth goes 2 px right and
     * 1 px up per texel. Because a glyph's height is fixed by its font provider, a character is (texel, screen row):
     * one provider per screen row. A whole frame is ONE string: pen moves (space chars of this font) + glyphs.
     */
    static final class Models {
        static final int S = 3, DX = 2, DY = 1;

        /** Vanilla cube: texture offset (u,v), size (w,h,d), min corner (x,y,z) in model px (y down, front = -z). */
        record Box(int u, int v, int w, int h, int d, double x, double y, double z) {}

        record Sq(int u, int v, int sx, int sy, double key) {}

        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[models] client jar not found: models NOT regenerated");
                return;
            }
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                // Creeper (CreeperModel): head, body, 4 legs
                List<Box> creeper = List.of(
                        new Box(0, 0, 8, 8, 8, -4, -2, -4),
                        new Box(16, 16, 8, 12, 4, -4, 6, -2),
                        new Box(0, 16, 4, 6, 4, -4, 18, 2), new Box(0, 16, 4, 6, 4, 0, 18, 2),
                        new Box(0, 16, 4, 6, 4, -4, 18, -6), new Box(0, 16, 4, 6, 4, 0, 18, -6));
                render(root, zip, "creeper3d", "entity/creeper/creeper", List.of(creeper));
                // Blaze (BlazeModel.setupAnim): 3 rings of 4 rods spinning and bobbing around the head.
                // One frame per tick (20 fps); speeds rounded so that 120 frames (6 s) loop seamlessly.
                List<List<Box>> frames = new ArrayList<>();
                for (int i = 0; i < 120; i++) frames.add(blaze(i));
                render(root, zip, "blaze", "entity/blaze/blaze", frames);
            }
        }

        static List<Box> blaze(double t) {
            List<Box> b = new ArrayList<>();
            b.add(new Box(0, 0, 8, 8, 8, -4, -4, -4));
            double f = t * Math.PI * -0.1;                     // vanilla: period 20 ticks
            for (int i = 0; i < 4; i++, f++) {
                b.add(new Box(0, 16, 2, 8, 2, Math.cos(f) * 9, -2 + Math.cos((i * 2 + t) * Math.PI / 12), Math.sin(f) * 9));
            }
            f = Math.PI / 4 + t * Math.PI / 60;                // vanilla 0.03*PI, rounded to loop in 120 ticks
            for (int j = 4; j < 8; j++, f++) {
                b.add(new Box(0, 16, 2, 8, 2, Math.cos(f) * 7, 2 + Math.cos((j * 2 + t) * Math.PI / 12), Math.sin(f) * 7));
            }
            f = 0.47123894 + t * Math.PI * -0.05;              // vanilla: period 40 ticks
            for (int k = 8; k < 12; k++, f++) {
                b.add(new Box(0, 16, 2, 8, 2, Math.cos(f) * 5, 11 + Math.cos((k * 1.5 + t) * Math.PI / 6), Math.sin(f) * 5));
            }
            return b;
        }

        static List<Sq> project(List<Box> boxes, BufferedImage tex) {
            List<Sq> out = new ArrayList<>();
            for (Box b : boxes) {
                int ox = (int) Math.round(S * b.x() + DX * b.z()), oy = (int) Math.round(S * b.y() - DY * b.z());
                for (int j = 0; j < b.h(); j++) for (int i = 0; i < b.w(); i++)          // front
                    add(out, tex, b.u() + b.d() + i, b.v() + b.d() + j, ox + S * i, oy + S * j, b.z());
                for (int j = 0; j < b.h(); j++) for (int k = 0; k < b.d(); k++)          // right side (+x)
                    add(out, tex, b.u() + b.d() + b.w() + k, b.v() + b.d() + j,
                            ox + S * b.w() + DX * k - 1, oy + S * j - DY * k, b.z() + k + 0.5);
                for (int j = 0; j < b.d(); j++) for (int i = 0; i < b.w(); i++) {        // top (-y); row d-1 = front
                    int kz = b.d() - 1 - j;
                    add(out, tex, b.u() + b.d() + i, b.v() + j, ox + S * i + DX * kz, oy - DY * kz - 1, b.z() + kz + 0.5);
                }
            }
            out.sort((p, q) -> Double.compare(q.key(), p.key()));   // far first
            return out;
        }

        static void add(List<Sq> out, BufferedImage tex, int u, int v, int sx, int sy, double key) {
            if ((tex.getRGB(u, v) >>> 24) == 0) return;
            out.add(new Sq(u, v, sx, sy, key));
        }

        static void render(Path root, java.util.zip.ZipFile zip, String name, String texture, List<List<Box>> frames) throws IOException {
            BufferedImage tex;
            try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/" + texture + ".png"))) {
                tex = ImageIO.read(in);
            }
            List<List<Sq>> fs = new ArrayList<>();
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            for (List<Box> f : frames) {
                List<Sq> sq = project(f, tex);
                fs.add(sq);
                for (Sq q : sq) {
                    minX = Math.min(minX, q.sx()); minY = Math.min(minY, q.sy());
                    maxX = Math.max(maxX, q.sx() + S); maxY = Math.max(maxY, q.sy() + S);
                }
            }
            int width = maxX - minX, height = maxY - minY;
            Map<Long, Integer> cps = new HashMap<>();       // (row, texel) -> codepoint
            int[] next = {0xE000};
            List<String> lines = new ArrayList<>();
            for (List<Sq> f : fs) {
                StringBuilder sb = new StringBuilder();
                int pen = 0;
                for (Sq q : f) {
                    int x = q.sx() - minX, row = q.sy() - minY;
                    long key = ((long) row << 32) | ((long) q.v() << 16) | q.u();
                    int cp = cps.computeIfAbsent(key, k -> next[0]++);
                    move(sb, x - pen);
                    sb.appendCodePoint(cp);
                    pen = x + S + 1;                         // glyph advance = S*1 texel + 1
                }
                move(sb, width - pen);
                lines.add(sb.toString());
            }
            if (next[0] > 0xF7FF) throw new IllegalStateException(name + ": too many glyphs " + (next[0] - 0xE000));
            // providers: one per screen row
            List<String> ps = new ArrayList<>();
            StringBuilder adv = new StringBuilder();
            for (int k = 0; k < 8; k++) {
                adv.append(k == 0 ? "" : ", ").append(String.format("\"\\u%04X\": %d, \"\\u%04X\": %d", 0xF800 + k, -(1 << k), 0xF810 + k, 1 << k));
            }
            ps.add("    {\n      \"type\": \"space\",\n      \"advances\": { " + adv + " }\n    }");
            int tw = tex.getWidth(), th = tex.getHeight();
            for (int row = 0; row < height; row++) {
                int[][] grid = new int[th][tw];
                boolean any = false;
                for (Map.Entry<Long, Integer> e : cps.entrySet()) {
                    if ((int) (e.getKey() >>> 32) != row) continue;
                    int v = (int) ((e.getKey() >>> 16) & 0xFFFF), u = (int) (e.getKey() & 0xFFFF);
                    grid[v][u] = e.getValue();
                    any = true;
                }
                if (!any) continue;
                StringBuilder chars = new StringBuilder();
                for (int y = 0; y < th; y++) {
                    chars.append(y == 0 ? "\"" : ", \"");
                    for (int x = 0; x < tw; x++) chars.append(String.format("\\u%04X", grid[y][x]));
                    chars.append('"');
                }
                ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:" + texture + ".png\",\n"
                        + "      \"height\": " + S + ",\n      \"ascent\": " + (S - row) + ",\n      \"chars\": [" + chars + "]\n    }");
            }
            writeFont("model_" + name, ps);
            Path rt = root.resolveSibling("src/main/resources/skins");
            Files.createDirectories(rt);
            Files.writeString(rt.resolve(name + ".frames"), "# " + width + " " + height + " " + name
                    + " (font bookui:model_" + name + ", one frame per line; generated by tools/GenerateAssets.java)\n"
                    + String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
            System.out.println("[models] " + name + ": " + width + "x" + height + " px, " + frames.size() + " frames, "
                    + (next[0] - 0xE000) + " glyphs, " + (ps.size() - 1) + " providers");
        }

        static void move(StringBuilder sb, int px) {
            int v = Math.abs(px), base = px < 0 ? 0xF800 : 0xF810;
            for (int k = 7; k >= 0; k--) {
                while (v >= (1 << k)) { sb.append((char) (base + k)); v -= 1 << k; }
            }
        }
    }

    /**
     * Exact advance of every character of the client's default font, computed like the client does
     * (bitmap: rightmost non-transparent column + 1, scaled, + 1; first provider that defines a char wins).
     * A guessed width table mis-centred whole Dialog rows (each row is centred on its total width) and shifted
     * table borders by a pixel after '%', 'ñ', 'í'... Output: src/main/resources/charwidths.txt (metrics only).
     */
    /**
     * Icons that are REAL client textures (items / GUI sprites), as a font whose providers point at the client's own
     * files: nothing is shipped, and unlike 1.21.9 "object" sprite components the advance is EXACT and known
     * (an object sprite's width depends on the sprite's aspect, e.g. the 9x8 checkmark, which shifted Dialog rows).
     * Output: font bookui:vanilla + src/main/resources/vanillaicons.txt (name, codepoint, advance).
     */
    /**
     * Posed 3D models drawn on the SAME clean grid as Models (creeper / blaze): every texel is a 3x3 px square of an
     * axis-aligned box in the oblique projection, so there is no aliasing. To keep that:
     *  - parts only turn in right angles (quarter turns, exact), and move by translation (any amount: the whole box
     *    moves, its texels stay a perfect grid);
     *  - armor layers are inflated by whole units: an 8-texel face becomes 10 cells and its edge texels are doubled
     *    (the game stretches 8 texels over 10 units = 3.75 px each, which a 3 px grid cannot draw cleanly).
     * Pieces are mixed per frame (texture per layer), so any armor combination is just another list of layers.
     * Codepoints live in plane 15 (U+F0000+).
     */
    static final class Rig {
        static final int S = 3, DX = 2, DY = 1;

        /**
         * Vanilla cube (texOffs u,v; size w,h,d; mirror), box origin relative to the pivot, whole-unit inflation g,
         * pivot (any position), quarter turns around X / Y / Z (vanilla order Z*Y*X), draw priority on ties.
         */
        record Cube(String tex, int u, int v, int w, int h, int d, boolean mirror, double ox, double oy, double oz,
                    int g, double[] pivot, int[] turns, int layer) {}

        record Sq(String tex, int u, int v, int size, int sx, int sy, double key) {}

        static Map<String, BufferedImage> textures = new HashMap<>();

        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[rig] client jar not found: rigs NOT regenerated");
                return;
            }
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                for (String t : List.of("entity/zombie/zombie", "entity/equipment/humanoid/iron",
                        "entity/equipment/humanoid/diamond", "entity/equipment/humanoid_leggings/gold")) {
                    try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/" + t + ".png"))) {
                        textures.put(t, ImageIO.read(in));
                    }
                }
            }
            emit(root, "zombie", List.of(zombie(true, true)));       // armored, arms forward, still
            emit(root, "zombie3d", List.of(zombie(false, false)));   // reference: plain, no turns (like creeper3d)
        }

        /**
         * Still zombie. armsForward: arms turned exactly -90 deg around X (the game pose is ~80 deg); otherwise no part
         * is turned at all, exactly like creeper3d. Armor: iron helmet, diamond chestplate, gold leggings, iron boots.
         */
        static List<Cube> zombie(boolean armor, boolean armsForward) {
            double[] head = {0, 0, 0}, body = {0, 0, 0};
            double[] rArmP = {-5, 2, 0}, lArmP = {5, 2, 0}, rLegP = {-2, 12, 0}, lLegP = {2, 12, 0};
            int[] none = {0, 0, 0}, fwd = armsForward ? new int[]{-1, 0, 0} : none;
            String z = "entity/zombie/zombie", helm = "entity/equipment/humanoid/iron", chest = "entity/equipment/humanoid/diamond",
                    legs = "entity/equipment/humanoid_leggings/gold", boots = "entity/equipment/humanoid/iron";
            List<Cube> c = new ArrayList<>();
            c.add(new Cube(z, 0, 0, 8, 8, 8, false, -4, -8, -4, 0, head, none, 0));
            c.add(new Cube(z, 16, 16, 8, 12, 4, false, -4, 0, -2, 0, body, none, 0));
            c.add(new Cube(z, 40, 16, 4, 12, 4, false, -3, -2, -2, 0, rArmP, fwd, 0));
            c.add(new Cube(z, 40, 16, 4, 12, 4, true, -1, -2, -2, 0, lArmP, fwd, 0));
            c.add(new Cube(z, 0, 16, 4, 12, 4, false, -2, 0, -2, 0, rLegP, none, 0));
            c.add(new Cube(z, 0, 16, 4, 12, 4, true, -2, 0, -2, 0, lLegP, none, 0));
            if (!armor) return c;
            // armor: outer layer +1 (game: +1, helmet hat +1.5 skipped), leggings flush (game: +0.5) drawn over the body
            c.add(new Cube(helm, 0, 0, 8, 8, 8, false, -4, -8, -4, 1, head, none, 3));
            c.add(new Cube(chest, 16, 16, 8, 12, 4, false, -4, 0, -2, 1, body, none, 3));
            c.add(new Cube(chest, 40, 16, 4, 12, 4, false, -3, -2, -2, 1, rArmP, fwd, 3));
            c.add(new Cube(chest, 40, 16, 4, 12, 4, true, -1, -2, -2, 1, lArmP, fwd, 3));
            c.add(new Cube(legs, 16, 16, 8, 12, 4, false, -4, 0, -2, 0, body, none, 1));
            c.add(new Cube(legs, 0, 16, 4, 12, 4, false, -2, 0, -2, 0, rLegP, none, 1));
            c.add(new Cube(legs, 0, 16, 4, 12, 4, true, -2, 0, -2, 0, lLegP, none, 1));
            c.add(new Cube(boots, 0, 16, 4, 12, 4, false, -2, 0, -2, 1, rLegP, none, 2));
            c.add(new Cube(boots, 0, 16, 4, 12, 4, true, -2, 0, -2, 1, lLegP, none, 2));
            return c;
        }

        /** Exact quarter-turn rotation, vanilla order R = Rz * Ry * Rx. */
        static double[] turn(double[] v, int[] q) {
            double x = v[0], y = v[1], z = v[2];
            for (int k = 0; k < Math.floorMod(q[0], 4); k++) { double t = y; y = -z; z = t; }   // +90 around X
            for (int k = 0; k < Math.floorMod(q[1], 4); k++) { double t = x; x = z; z = -t; }   // +90 around Y
            for (int k = 0; k < Math.floorMod(q[2], 4); k++) { double t = x; x = -y; y = t; }   // +90 around Z
            return new double[]{x, y, z};
        }

        static void place(Cube c, List<Sq> out) {
            BufferedImage tex = textures.get(c.tex());
            int w = c.w(), h = c.h(), d = c.d(), u = c.u(), v = c.v(), g = c.g();
            double[] pv = c.pivot();
            // world bounding box of the inflated, turned cube
            double x0 = 1e9, y0 = 1e9, z0 = 1e9, x1 = -1e9;
            for (int k = 0; k < 8; k++) {
                double[] p = turn(new double[]{c.ox() - g + ((k & 1) == 0 ? 0 : w + 2 * g),
                        c.oy() - g + ((k & 2) == 0 ? 0 : h + 2 * g), c.oz() - g + ((k & 4) == 0 ? 0 : d + 2 * g)}, c.turns());
                x0 = Math.min(x0, p[0] + pv[0]); y0 = Math.min(y0, p[1] + pv[1]); z0 = Math.min(z0, p[2] + pv[2]);
                x1 = Math.max(x1, p[0] + pv[0]);
            }
            int W = (int) Math.round(x1 - x0);
            int ox = (int) Math.round(S * x0 + DX * z0), oy = (int) Math.round(S * y0 - DY * z0);
            int[][] uvx = c.mirror() ? new int[][]{{u, v + d}, {u + d + w, v + d}} : new int[][]{{u + d + w, v + d}, {u, v + d}};
            Object[][] faces = {   // local normal, uv origin, texels across, texels down, name
                    {new double[]{0, 0, -1}, new int[]{u + d, v + d}, w, h, "front"},
                    {new double[]{0, 0, 1}, new int[]{u + 2 * d + w, v + d}, w, h, "back"},
                    {new double[]{1, 0, 0}, uvx[0], d, h, "east"},
                    {new double[]{-1, 0, 0}, uvx[1], d, h, "west"},
                    {new double[]{0, -1, 0}, new int[]{u + d, v}, w, d, "top"},
                    {new double[]{0, 1, 0}, new int[]{u + d + w, v}, w, d, "bottom"}};
            for (Object[] f : faces) {
                double[] n = turn((double[]) f[0], c.turns());
                int side = n[2] < -0.5 ? 0 : n[0] > 0.5 ? 1 : n[1] < -0.5 ? 2 : -1;   // front / right / top on screen
                if (side < 0) continue;
                int[] o = (int[]) f[1];
                int cols = (Integer) f[2], rows = (Integer) f[3];
                String name = (String) f[4];
                for (int j = 0; j < rows + 2 * g; j++) {
                    for (int i = 0; i < cols + 2 * g; i++) {
                        int ti = Math.max(0, Math.min(cols - 1, i - g)), tj = Math.max(0, Math.min(rows - 1, j - g));
                        int tu = o[0] + (c.mirror() ? cols - 1 - ti : ti), tv = o[1] + tj;
                        if (tu >= tex.getWidth() || tv >= tex.getHeight() || (tex.getRGB(tu, tv) >>> 24) == 0) continue;
                        double a = -g + i + .5, b = -g + j + .5;   // cell centre along the face
                        double lx, ly, lz;
                        switch (name) {
                            case "front" -> { lx = a; ly = b; lz = -g; }
                            case "back" -> { lx = w + g - (i + .5); ly = b; lz = d + g; }
                            case "east" -> { lx = w + g; ly = b; lz = a; }
                            case "west" -> { lx = -g; ly = b; lz = d + g - (i + .5); }
                            case "top" -> { lx = a; ly = -g; lz = d + g - (j + .5); }
                            default -> { lx = a; ly = h + g; lz = b; }
                        }
                        double[] p = turn(new double[]{c.ox() + lx, c.oy() + ly, c.oz() + lz}, c.turns());
                        int ci = (int) Math.round(p[0] + pv[0] - x0 - .5), cj = (int) Math.round(p[1] + pv[1] - y0 - .5);
                        int ck = (int) Math.round(p[2] + pv[2] - z0 - .5);
                        double key = p[2] + pv[2] - c.layer() * 1e-3;
                        int sx, sy;
                        if (side == 0) { sx = ox + S * ci; sy = oy + S * cj; }
                        else if (side == 1) { sx = ox + S * W + DX * ck - 1; sy = oy + S * cj - DY * ck; }
                        else { sx = ox + S * ci + DX * ck; sy = oy - DY * ck - 1; }
                        out.add(new Sq(c.tex(), tu, tv, S, sx, sy, key));
                    }
                }
            }
        }

        static void emit(Path root, String name, List<List<Cube>> frames) throws IOException {
            List<List<Sq>> fs = new ArrayList<>();
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            for (List<Cube> cubes : frames) {
                List<Sq> sq = new ArrayList<>();
                for (Cube c : cubes) place(c, sq);
                sq.sort((a, b) -> Double.compare(b.key(), a.key()));   // far first, stable
                fs.add(sq);
                for (Sq q : sq) {
                    minX = Math.min(minX, q.sx()); minY = Math.min(minY, q.sy());
                    maxX = Math.max(maxX, q.sx() + q.size()); maxY = Math.max(maxY, q.sy() + q.size());
                }
            }
            int width = maxX - minX, height = maxY - minY;
            Map<String, Integer> cps = new java.util.LinkedHashMap<>();   // tex|size|row|u|v -> codepoint
            int[] next = {0xF0000};
            List<String> lines = new ArrayList<>();
            for (List<Sq> f : fs) {
                StringBuilder sb = new StringBuilder();
                int pen = 0;
                for (Sq q : f) {
                    int x = q.sx() - minX, row = q.sy() - minY;
                    int cp = cps.computeIfAbsent(q.tex() + "|" + q.size() + "|" + row + "|" + q.u() + "|" + q.v(), k -> next[0]++);
                    Models.move(sb, x - pen);
                    sb.appendCodePoint(cp);
                    pen = x + q.size() + 1;
                }
                Models.move(sb, width - pen);
                lines.add(sb.toString());
            }
            if (next[0] > 0x10FFFD) throw new IllegalStateException(name + ": too many glyphs");
            Map<String, Map<Integer, Integer>> groups = new java.util.LinkedHashMap<>();   // tex|size|row -> (v<<16|u -> cp)
            for (var e : cps.entrySet()) {
                String[] k = e.getKey().split("\\|");
                groups.computeIfAbsent(k[0] + "|" + k[1] + "|" + k[2], x -> new HashMap<>())
                        .put(Integer.parseInt(k[4]) << 16 | Integer.parseInt(k[3]), e.getValue());
            }
            List<String> ps = new ArrayList<>();
            StringBuilder adv = new StringBuilder();
            for (int k = 0; k < 8; k++) {
                adv.append(k == 0 ? "" : ", ").append(String.format("\"\\u%04X\": %d, \"\\u%04X\": %d", 0xF800 + k, -(1 << k), 0xF810 + k, 1 << k));
            }
            ps.add("    {\n      \"type\": \"space\",\n      \"advances\": { " + adv + " }\n    }");
            for (var gp : groups.entrySet()) {
                String[] k = gp.getKey().split("\\|");
                BufferedImage tex = textures.get(k[0]);
                int size = Integer.parseInt(k[1]), row = Integer.parseInt(k[2]);
                StringBuilder chars = new StringBuilder();
                for (int y = 0; y < tex.getHeight(); y++) {
                    chars.append(y == 0 ? "\"" : ", \"");
                    for (int x = 0; x < tex.getWidth(); x++) {
                        Integer cp = gp.getValue().get(y << 16 | x);
                        if (cp == null) chars.append("\\u0000");
                        else for (char ch : Character.toChars(cp)) chars.append(String.format("\\u%04X", (int) ch));
                    }
                    chars.append('"');
                }
                String file = k[0].contains(":") ? k[0] + ".png" : "minecraft:" + k[0] + ".png";
                // every glyph is S px tall: row 0 has ascent S -> the image starts 4 px below the line top
                ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"" + file + "\",\n"
                        + "      \"height\": " + size + ",\n      \"ascent\": " + (S - row) + ",\n      \"chars\": [" + chars + "]\n    }");
            }
            writeFont("model_" + name, ps);
            Path rt = root.resolveSibling("src/main/resources/skins");
            Files.createDirectories(rt);
            Files.writeString(rt.resolve(name + ".frames"), "# " + width + " " + height + " 4 " + name
                    + " (W H top; font bookui:model_" + name + ", one frame per line; generated by tools/GenerateAssets.java)\n"
                    + String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
            int glyphs = 0;
            for (List<Sq> f : fs) glyphs = Math.max(glyphs, f.size());
            System.out.println("[rig] " + name + ": " + width + "x" + height + " px, " + frames.size() + " frames, "
                    + (next[0] - 0xF0000) + " characters, <= " + glyphs + " glyphs/frame, " + (ps.size() - 1) + " providers");
        }
    }

    /**
     * Pictures and big titles, all from the client's own textures (nothing shipped):
     * - font bookui:pics: paintings and items at a chosen height (whole multiples / native size, so pixels stay even);
     *   the image hangs from its line (top on the line's top) and covers ceil(height / 9) lines;
     * - font bookui:big: the client's ascii.png at 16 px (exactly 2x), for titles.
     * Output: src/main/resources/pics.txt (name codepoint advance height) and bigwidths.txt (codepoint advance).
     */
    /**
     * Enchantment glint, frame by frame, with the exact 1.21.11 maths (RenderStateShard.setupGlintTexturing +
     * shaders/core/glint.fsh + the GLINT blend): for a GUI item the glint texture is sampled at
     *   T(-g, h) * Rz(10 deg) * S(8) * atlasUV,   l = millis * glintSpeed(0.5) * 8,
     *   g = (l % 110000) / 110000,  h = (l % 30000) / 30000,
     * bilinear (enchanted_glint_item.png.mcmeta: blur) and repeating; colour = tex * glintStrength(0.75); blend
     * SRC_COLOR, ONE: out = item + colour^2, only where the item is opaque (EQUAL depth test). atlasUV spans 16/1024 x
     * 16/512 (the client's items atlas, from its log). One loop: l repeats every 330000 = 82.5 s = 1650 frames at 20 fps.
     * Frames are drawn at 2 samples per item pixel (pixel exact at GUI scale 2) and stored as one sheet per item.
     */
    static final class Glint {
        // none bundled any more: the plugin draws the glint of the items a book uses (DynamicAssets), when it starts
        static final String[] ITEMS = {};
        static final int FRAMES = 1650, SS = 2, COLS = 50;

        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[glint] client jar not found: NOT regenerated");
                return;
            }
            Path rt = root.resolveSibling("src/main/resources");
            try (var old = Files.newDirectoryStream(root.resolve("assets/bookui/textures/font"), "glint_*.png")) {
                for (Path f : old) Files.delete(f);
            }
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                BufferedImage glint = read(zip, "misc/enchanted_glint_item");
                List<String> small = new ArrayList<>(), slot = new ArrayList<>(), big = new ArrayList<>();
                StringBuilder table = new StringBuilder("# name firstCodepoint frames advance16\n");
                int base = 0xE000;
                for (String name : ITEMS) {
                    BufferedImage item = read(zip, "item/" + name);
                    BufferedImage sheet = sheet(item, glint);
                    ImageIO.write(sheet, "png", root.resolve("assets/bookui/textures/font/glint_" + name + ".png").toFile());
                    StringBuilder rows = new StringBuilder();
                    for (int r = 0; r < FRAMES / COLS; r++) {
                        if (r > 0) rows.append(", ");
                        rows.append('"');
                        for (int c = 0; c < COLS; c++) rows.append(String.format("\\u%04X", base + r * COLS + c));
                        rows.append('"');
                    }
                    small.add(provider("glint_" + name, 16, 7, rows.toString()));
                    slot.add(provider("glint_" + name, 16, 15, rows.toString()));
                    big.add(provider("glint_" + name, 32, 7, rows.toString()));
                    int right = 0;
                    for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if ((item.getRGB(x, y) >>> 24) != 0) right = x + 1;
                    table.append(name).append(' ').append(Integer.toHexString(base)).append(' ').append(FRAMES).append(' ').append(right + 1).append('\n');
                    base += FRAMES;
                }
                writeFont("glint", small);
                writeFont("glint_slot", slot);
                writeFont("glint_big", big);
                Files.writeString(rt.resolve("glints.txt"), table.toString(), StandardCharsets.UTF_8);
                System.out.println("[glint] " + ITEMS.length + " items x " + FRAMES + " frames");
            }
        }

        static BufferedImage read(java.util.zip.ZipFile zip, String tex) throws IOException {
            try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/" + tex + ".png"))) {
                return ImageIO.read(in);
            }
        }

        static BufferedImage sheet(BufferedImage item, BufferedImage glint) {
            int n = 16 * SS, T = glint.getWidth();
            double th = Math.PI / 18, cos = Math.cos(th), sin = Math.sin(th);
            float[][][] gt = new float[T][T][3];
            for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
                int c = glint.getRGB(x, y);
                gt[y][x] = new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
            }
            BufferedImage out = new BufferedImage(COLS * n, (FRAMES / COLS) * n, BufferedImage.TYPE_INT_ARGB);
            for (int f = 0; f < FRAMES; f++) {
                long l = 200L * f;                                   // 50 ms * 0.5 * 8
                double g = (l % 110000) / 110000.0, h = (l % 30000) / 30000.0;
                int ox = (f % COLS) * n, oy = (f / COLS) * n;
                for (int py = 0; py < n; py++) for (int px = 0; px < n; px++) {
                    int c = item.getRGB(px / SS, py / SS);
                    if ((c >>> 24) < 26) continue;                    // alpha < 0.1: no item, no glint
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
                        int o = (int) Math.round(Math.min(1, d + gl * gl) * 255);
                        rgb |= o << (16 - 8 * k);
                    }
                    out.setRGB(ox + px, oy + py, (c & 0xFF000000) | rgb);
                }
            }
            return out;
        }
    }

    static final class Pictures {
        /** ascent 7: top on the line's top; 15: top 8 px ABOVE the line (slot items, drawn from the slot's lower line). */
        record Pic(String name, String texture, int height, int ascent) {
            Pic(String name, String texture, int height) {
                this(name, texture, height, 7);
            }
        }

        static final List<Pic> PICS = List.of(
                new Pic("earth", "painting/earth", 32), new Pic("fire", "painting/fire", 32),
                new Pic("water", "painting/water", 32), new Pic("wind", "painting/wind", 32),
                new Pic("sunset", "painting/sunset", 16), new Pic("sea", "painting/sea", 16),
                new Pic("pool", "painting/pool", 16), new Pic("courbet", "painting/courbet", 16),
                new Pic("totem", "item/totem_of_undying", 32), new Pic("enchanted_book", "item/enchanted_book", 32),
                // crafting grid: items / block faces at 16 px, drawn from the slot's LOWER line (later lines would paint
                // over anything hanging down from the upper one), so the top is 8 px above that line = 1 px into the slot
                new Pic("amethyst_shard", "item/amethyst_shard", 16, 15), new Pic("nether_star", "item/nether_star", 16, 15),
                new Pic("blaze_rod", "item/blaze_rod", 16, 15), new Pic("heart_of_the_sea", "item/heart_of_the_sea", 16, 15),
                new Pic("diamond_sword", "item/diamond_sword", 16), new Pic("bow", "item/bow", 16),
                new Pic("book", "item/enchanted_book", 16),
                new Pic("craft_arrow", "gui/sprites/container/villager/trade_arrow", 18, 7));   // 10x9 at 2x, transparent

        /** Heights offered by [img=name size=N] (multiples of 8, so the texels stay square and even). */
        static final int[] SIZES = {8, 16, 24, 32, 48, 64};

        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[pics] client jar not found: pictures NOT regenerated");
                return;
            }
            Path rt = root.resolveSibling("src/main/resources");
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                List<String> ps = new ArrayList<>();
                StringBuilder out = new StringBuilder("# name codepoint(hex) advance(px) height(px) texture - font bookui:pics, generated by tools/GenerateAssets.java\n");
                for (int i = 0; i < PICS.size(); i++) {
                    Pic pic = PICS.get(i);
                    BufferedImage img;
                    try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/" + pic.texture() + ".png"))) {
                        img = ImageIO.read(in);
                    }
                    int right = 0;
                    for (int x = 0; x < img.getWidth(); x++) for (int y = 0; y < img.getHeight(); y++)
                        if ((img.getRGB(x, y) >>> 24) != 0) right = x + 1;
                    int adv = (int) (0.5 + right * (double) pic.height() / img.getHeight()) + 1;
                    int cp = 0xE600 + i;
                    ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:" + pic.texture() + ".png\",\n"
                            + "      \"height\": " + pic.height() + ",\n      \"ascent\": " + pic.ascent() + ",\n      \"chars\": [\"" + String.format("\\u%04X", cp) + "\"]\n    }");
                    out.append(pic.name()).append(' ').append(Integer.toHexString(cp)).append(' ').append(adv).append(' ').append(pic.height())
                            .append(' ').append(pic.texture()).append('\n');
                }
                // other sizes ([img=name size=N]) are generated by the plugin for the sizes a book uses (DynamicAssets)
                writeFont("pics", ps);
                Files.writeString(rt.resolve("pics.txt"), out.toString(), StandardCharsets.UTF_8);

                // big font: the ascii.png provider of the client's default font, at height 16
                com.google.gson.JsonObject def;
                try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/font/include/default.json"))) {
                    def = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                }
                com.google.gson.JsonArray chars = null;
                for (var e : def.getAsJsonArray("providers")) {
                    var o = e.getAsJsonObject();
                    if (o.has("file") && o.get("file").getAsString().endsWith("font/ascii.png")) chars = o.getAsJsonArray("chars");
                }
                BufferedImage ascii;
                try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/font/ascii.png"))) {
                    ascii = ImageIO.read(in);
                }
                int rows = chars.size(), cols = chars.get(0).getAsString().codePointCount(0, chars.get(0).getAsString().length());
                int cw = ascii.getWidth() / cols, ch = ascii.getHeight() / rows;
                StringBuilder widths = new StringBuilder("# codepoint(hex) advance(px) - font bookui:big (ascii.png at 16 px), generated by tools/GenerateAssets.java\n20 8\n");
                StringBuilder rowsJson = new StringBuilder();
                for (int r = 0; r < rows; r++) {
                    int[] cps = chars.get(r).getAsString().codePoints().toArray();
                    rowsJson.append(r == 0 ? "\"" : ", \"");
                    for (int c = 0; c < cps.length; c++) {
                        rowsJson.append(String.format("\\u%04X", cps[c]));
                        if (cps[c] == 0 || cps[c] == ' ') continue;
                        int right = 0;
                        for (int x = 0; x < cw; x++) for (int y = 0; y < ch; y++)
                            if ((ascii.getRGB(c * cw + x, r * ch + y) >>> 24) != 0) right = x + 1;
                        widths.append(Integer.toHexString(cps[c])).append(' ').append((int) (0.5 + right * 16.0 / ch) + 1).append('\n');
                    }
                    rowsJson.append('"');
                }
                writeFont("big", List.of(
                        "    {\n      \"type\": \"space\",\n      \"advances\": { \" \": 8 }\n    }",
                        "    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:font/ascii.png\",\n"
                                + "      \"height\": 16,\n      \"ascent\": 7,\n      \"chars\": [" + rowsJson + "]\n    }"));
                Files.writeString(rt.resolve("bigwidths.txt"), widths.toString(), StandardCharsets.UTF_8);
                System.out.println("[pics] " + PICS.size() + " pictures, big font from ascii.png (" + rows * cols + " cells)");
            }
        }
    }

    static final class VanillaIcons {
        static final String[][] ICONS = {
                {"icon_heart", "gui/sprites/hud/heart/full"},
                {"icon_check", "gui/sprites/icon/checkmark"},
                {"icon_sword", "item/iron_sword"}, {"icon_boot", "item/iron_boots"},
                {"icon_shield", "item/iron_chestplate"}, {"icon_star", "item/nether_star"},
                {"icon_map", "item/map"}, {"icon_chest", "item/bundle"}, {"icon_eye", "item/ender_eye"},
                {"icon_lock", "item/trial_key"}, {"icon_clock", "item/clock_00"}, {"icon_pin", "item/compass_16"},
                {"icon_gold", "item/gold_ingot"},
                {"head_allay", "item/allay_spawn_egg"}, {"head_piglin", "item/piglin_spawn_egg"},
                {"head_warden", "item/warden_spawn_egg"}, {"head_enderman", "item/enderman_spawn_egg"},
                {"head_breeze", "item/breeze_spawn_egg"}, {"head_creeper", "item/creeper_spawn_egg"}};

        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[vanilla-icons] client jar not found: NOT regenerated");
                return;
            }
            List<String> ps = new ArrayList<>();
            StringBuilder out = new StringBuilder("# name codepoint(hex) advance(px) - font bookui:vanilla (client textures), generated\n");
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                for (int i = 0; i < ICONS.length; i++) {
                    String path = "assets/minecraft/textures/" + ICONS[i][1] + ".png";
                    var entry = zip.getEntry(path);
                    if (entry == null) { System.out.println("[vanilla-icons] missing " + path); continue; }
                    BufferedImage img;
                    try (var in = zip.getInputStream(entry)) { img = ImageIO.read(in); }
                    int fh = img.getHeight();        // the provider's single cell is the whole texture
                    int actual = 0;
                    for (int x = img.getWidth() - 1; x >= 0 && actual == 0; x--)
                        for (int y = 0; y < fh; y++) if ((img.getRGB(x, y) >>> 24) != 0) { actual = x + 1; break; }
                    float scale = 8f / fh;
                    int adv = (int) (0.5 + actual * scale) + 1;
                    int cp = 0xE500 + i;
                    ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:" + ICONS[i][1] + ".png\",\n"
                            + "      \"height\": 8,\n      \"ascent\": 7,\n      \"chars\": [\"" + String.format("\\u%04X", cp) + "\"]\n    }");
                    out.append(ICONS[i][0]).append(' ').append(Integer.toHexString(cp)).append(' ').append(adv).append('\n');
                }
            }
            writeFont("vanilla", ps);
            Files.writeString(root.resolveSibling("src/main/resources").resolve("vanillaicons.txt"), out.toString(), StandardCharsets.UTF_8);
            System.out.println("[vanilla-icons] " + ps.size() + " icons");
        }
    }

    static final class CharWidths {
        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[widths] client jar not found: char widths NOT regenerated");
                return;
            }
            Map<Integer, Integer> w = new java.util.TreeMap<>();
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                for (String inc : List.of("space", "default")) {
                    String json;
                    try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/font/include/" + inc + ".json"))) {
                        json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    }
                    com.google.gson.JsonObject root2 = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
                    for (var pe : root2.getAsJsonArray("providers")) {
                        var p = pe.getAsJsonObject();
                        String type = p.get("type").getAsString();
                        if (type.equals("space")) {
                            for (var e : p.getAsJsonObject("advances").entrySet()) {
                                w.putIfAbsent(e.getKey().codePointAt(0), Math.round(e.getValue().getAsFloat()));
                            }
                        } else if (type.equals("bitmap")) {
                            String file = p.get("file").getAsString().replace("minecraft:", "");
                            BufferedImage img;
                            try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/" + file))) {
                                img = ImageIO.read(in);
                            }
                            var chars = p.getAsJsonArray("chars");
                            int rows = chars.size(), cols = chars.get(0).getAsString().codePointCount(0, chars.get(0).getAsString().length());
                            int cw = img.getWidth() / cols, ch = img.getHeight() / rows;
                            int height = p.has("height") ? p.get("height").getAsInt() : 8;
                            float scale = (float) height / ch;
                            for (int r = 0; r < rows; r++) {
                                int[] cps = chars.get(r).getAsString().codePoints().toArray();
                                for (int c = 0; c < cps.length; c++) {
                                    if (cps[c] == 0 || w.containsKey(cps[c])) continue;
                                    int actual = 0;
                                    for (int x = cw - 1; x >= 0 && actual == 0; x--)
                                        for (int y = 0; y < ch; y++)
                                            if ((img.getRGB(c * cw + x, r * ch + y) >>> 24) != 0) { actual = x + 1; break; }
                                    w.put(cps[c], (int) (0.5 + actual * scale) + 1);
                                }
                            }
                        }
                    }
                }
            }
            StringBuilder sb = new StringBuilder("# codepoint(hex) advance(px) - default font of the client, generated by tools/GenerateAssets.java\n");
            for (var e : w.entrySet()) sb.append(Integer.toHexString(e.getKey())).append(' ').append(e.getValue()).append('\n');
            Path rt = root.resolveSibling("src/main/resources");
            Files.writeString(rt.resolve("charwidths.txt"), sb.toString(), StandardCharsets.UTF_8);
            System.out.println("[widths] " + w.size() + " characters measured");
        }
    }

    static final class Skins {
        static final int S = 3;   // GUI px per texel

        /** part = {srcX, srcY, w, h, dstX, dstY}; later parts draw over earlier ones. */
        record Skin(String name, String texture, int texW, int texH, int w, int h, int[][] parts, int[][] ears, int s) {
            Skin(String name, String texture, int texW, int texH, int w, int h, int[][] parts, int[][] ears) {
                this(name, texture, texW, texH, w, h, parts, ears, S);
            }

            Skin mini() {   // same parts, 1 px per texel (font bookui:skin_<name>_mini)
                return new Skin(name + "_mini", texture, texW, texH, w, h, parts, ears, 1);
            }
        }

        static final Skin ZOMBIE = new Skin("zombie", "entity/zombie/zombie", 64, 64, 16, 32, new int[][]{
                {8, 8, 8, 8, 4, 0}, {40, 8, 8, 8, 4, 0},          // head + hat layer
                {20, 20, 8, 12, 4, 8},                            // body
                {44, 20, 4, 12, 0, 8}, {44, 20, 4, 12, 12, 8},    // arms (left = right arm, not mirrored)
                {4, 20, 4, 12, 4, 20}, {4, 20, 4, 12, 8, 20}}, new int[0][], 1);
        static final Skin SKELETON = new Skin("skeleton", "entity/skeleton/skeleton", 64, 32, 12, 32, new int[][]{
                {8, 8, 8, 8, 2, 0},                               // head
                {20, 20, 8, 12, 2, 8},                            // body
                {42, 18, 2, 12, 0, 8}, {42, 18, 2, 12, 10, 8},    // thin arms
                {2, 18, 2, 12, 3, 20}, {2, 18, 2, 12, 7, 20}}, new int[0][], 1);

        static final List<Skin> SKINS = List.of(
                new Skin("creeper", "entity/creeper/creeper", 64, 32, 8, 26, new int[][]{
                        {8, 8, 8, 8, 0, 0},       // head front
                        {20, 20, 8, 12, 0, 8},    // body front
                        {4, 20, 4, 6, 0, 20},     // front legs
                        {4, 20, 4, 6, 4, 20}}, new int[0][]),
                new Skin("piglin", "entity/piglin/piglin", 64, 64, 20, 32, new int[][]{
                        {8, 8, 10, 8, 5, 0},      // head front (10x8)
                        {32, 2, 4, 4, 8, 4},      // snout
                        {3, 5, 1, 2, 11, 6},      // tusks
                        {3, 1, 1, 2, 7, 6},
                        {20, 20, 8, 12, 6, 8},    // body
                        {44, 20, 4, 12, 2, 8},    // right arm (viewer's left)
                        {36, 52, 4, 12, 14, 8},   // left arm
                        {4, 20, 4, 12, 6, 20},    // right leg
                        {20, 52, 4, 12, 10, 20}}, // left leg
                        // ears (approximation): 4x5 side face as a flap hanging outwards. {srcX, srcY, dstX, dstY}
                        new int[][]{{39, 10, 1, 1}, {51, 10, 15, 1}}));

        static void write(Path root) throws IOException {
            Path jar = newestJar();
            if (!Files.exists(jar)) {
                System.out.println("[skins] client jar not found (" + jar + "): skins NOT regenerated");
                return;
            }
            Path rt = root.resolveSibling("src/main/resources/skins");
            Files.createDirectories(rt);
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
                List<Skin> all = new ArrayList<>(SKINS);
                for (Skin sk : SKINS) all.add(sk.mini());
                all.add(new Skin("zombie_mini", ZOMBIE.texture(), 64, 64, 16, 32, ZOMBIE.parts(), ZOMBIE.ears(), 1));
                all.add(new Skin("skeleton_mini", SKELETON.texture(), 64, 32, 12, 32, SKELETON.parts(), SKELETON.ears(), 1));
                for (Skin sk : all) {
                    BufferedImage tex;
                    try (var in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/" + sk.texture() + ".png"))) {
                        tex = ImageIO.read(in);
                    }
                    int[][] src = new int[sk.h()][sk.w()];   // (sy << 16 | sx) + 1, 0 = empty
                    for (int[] p : sk.parts()) {
                        for (int y = 0; y < p[3]; y++) for (int x = 0; x < p[2]; x++) put(src, tex, p[4] + x, p[5] + y, p[0] + x, p[1] + y);
                    }
                    for (int[] e : sk.ears()) {
                        boolean right = e[2] > sk.w() / 2;
                        for (int c = 0; c < 4; c++) {
                            int k = right ? c : 3 - c;   // distance from the head
                            for (int y = 0; y < 5; y++) put(src, tex, e[2] + c, e[3] + k / 2 + y, e[0] + c, e[1] + y);
                        }
                    }
                    writeSkin(root, rt, sk, src);
                }
            }
        }

        static void put(int[][] src, BufferedImage tex, int dx, int dy, int sx, int sy) {
            if (dy < 0 || dy >= src.length || dx < 0 || dx >= src[0].length) return;
            if ((tex.getRGB(sx, sy) >>> 24) == 0) return;   // transparent texel: keep what is below
            src[dy][dx] = (sy << 16 | sx) + 1;
        }

        static void writeSkin(Path root, Path rt, Skin sk, int[][] src) throws IOException {
            List<String> ps = new ArrayList<>();
            int S = sk.s();
            ps.add("    {\n      \"type\": \"space\",\n      \"advances\": { \"\\uF000\": -1, \"\\uF001\": " + S + " }\n    }");
            StringBuilder rows = new StringBuilder();
            int next = 0xE000, glyphs = 0;
            for (int oy = 0; oy < sk.h(); oy++) {
                int[][] grid = new int[sk.texH()][sk.texW()];
                StringBuilder row = new StringBuilder();
                for (int ox = 0; ox < sk.w(); ox++) {
                    int v = src[oy][ox];
                    if (v == 0) { row.append('\uF001'); continue; }
                    int sx = (v - 1) & 0xFFFF, sy = (v - 1) >>> 16;
                    if (grid[sy][sx] == 0) { grid[sy][sx] = next++; glyphs++; }
                    row.appendCodePoint(grid[sy][sx]).append('\uF000');
                }
                rows.append(row).append('\n');
                StringBuilder chars = new StringBuilder();
                for (int y = 0; y < sk.texH(); y++) {
                    chars.append(y == 0 ? "\"" : ", \"");
                    for (int x = 0; x < sk.texW(); x++) chars.append(String.format("\\u%04X", grid[y][x]));
                    chars.append('"');
                }
                ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:" + sk.texture() + ".png\",\n"
                        + "      \"height\": " + S + ",\n      \"ascent\": " + (S - oy * S) + ",\n      \"chars\": [" + chars + "]\n    }");
            }
            writeFont("skin_" + sk.name(), ps);
            Files.writeString(rt.resolve(sk.name() + ".txt"),
                    "# " + sk.name() + " " + sk.w() + "x" + sk.h() + " texels, " + S + " px each, font bookui:skin_" + sk.name()
                            + " (generated by tools/GenerateAssets.java)\n" + rows, StandardCharsets.UTF_8);
            System.out.println("[skins] " + sk.name() + ": " + glyphs + " texel glyphs, " + sk.h() + " providers");
        }
    }

    // ================================================================ font json

    static void bitmap(String file, int height, int ascent, String ch) {
        imgProviders.add(provider(file, height, ascent, "\"" + ch + "\""));
    }

    static String provider(String file, int height, int ascent, String charsRows) {
        return "    {\n      \"type\": \"bitmap\",\n      \"file\": \"bookui:font/" + file + ".png\",\n"
                + "      \"height\": " + height + ",\n      \"ascent\": " + ascent + ",\n"
                + "      \"chars\": [" + charsRows + "]\n    }";
    }

    /**
     * Font bookui:dialog. It does NOT ship any texture: it points at the vanilla paths of the book screen
     * (gui/book.png and the page arrow sprites), so it always shows whatever book the client has, vanilla or
     * a theme. book.png is cut in a 4x4 grid (cells <= 256 px for any resolution, see the font atlas limit);
     * each row of tiles is a provider with its own ascent so the whole book is drawn from a single text line.
     */
    /**
     * Font bookui:dialog for the Dialog view (/bookui dialog). Spread tiles come from the theme
     * (bookui:gui/spread.png, 384x230 GUI px drawn at 2x, cut in a 4x2 grid so every cell is <= 256 px).
     * Each tile row is a provider with its own ascent: the whole open book hangs from one text line.
     * The page arrows point at the client's own sprites, so they follow the active theme too.
     */
    static void writeDialogFont() throws IOException {
        List<String> ps = new ArrayList<>();
        int[] ascents = {11, -102};  // spread top 4 px above its body line = the widget top (covers its focus outline); rows 113 px apart
        for (int r = 0; r < 2; r++) {
            StringBuilder rows = new StringBuilder();
            for (int gr = 0; gr < 2; gr++) {
                rows.append(gr == 0 ? "\"" : ", \"");
                for (int c = 0; c < 4; c++) {
                    rows.append(gr == r ? String.format("\\u%04X", 0xE300 + r * 4 + c) : "\\u0000");
                }
                rows.append("\"");
            }
            ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"bookui:gui/spread.png\",\n"
                    + "      \"height\": 113,\n      \"ascent\": " + ascents[r] + ",\n      \"chars\": [" + rows + "]\n    }");
        }
        // U+E310 / U+E311: page-turn pyramids, 7x9 GUI px (drawn at 2x) on the page-number line,
        // centred on the digits (ascent 8: one px above the line top, so its middle row is the digits' middle row).
        Files.createDirectories(root.resolve("assets/bookui/textures/gui"));
        String[][] arrows = {{"arrow_right", "E310"}, {"arrow_left", "E311"}};
        for (String[] a : arrows) {
            ImageIO.write(triangle(a[0].endsWith("right")), "png", root.resolve("assets/bookui/textures/gui/" + a[0] + ".png").toFile());
            ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"bookui:gui/" + a[0] + ".png\",\n"
                    + "      \"height\": 9,\n      \"ascent\": 8,\n      \"chars\": [\"\\u" + a[1] + "\"]\n    }");
        }
        // U+E320: close-button plaque. Covers the vanilla grey Dialog button: a button label is drawn 6 px below the
        // button top and clipped 2 px inside each side, so a 96x20 glyph with ascent 13 fills the 100 px button exactly.
        Files.createDirectories(root.resolve("assets/bookui/textures/gui"));
        ImageIO.write(plaque(), "png", root.resolve("assets/bookui/textures/gui/plaque.png").toFile());
        ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"bookui:gui/plaque.png\",\n"
                + "      \"height\": 20,\n      \"ascent\": 13,\n      \"chars\": [\"\\uE320\"]\n    }");
        writeFont("dialog", ps);
    }

    /**
     * Solid triangle pointing right (or left), 5x9 GUI px at 2x: dark brown ink like the book's titles, a lighter upper
     * edge and a darker lower edge, so it reads as a pressed-in mark on the paper (no button frame).
     */
    static BufferedImage triangle(boolean right) {
        // 7x9 GUI px at 2x (14x18): a raised pyramid. A ridge runs from the middle of the back edge to the tip; the
        // upper facet faces the light (warm, lighter towards the ridge), the lower one is in shade; a bright bevel
        // on the upper edges, a dark one on the lower edges. No drop shadow: the volume is in the facets.
        int S = 2, w = 7 * S, h = 9 * S;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        double mid = h / 2.0;
        java.util.function.BiPredicate<Double, Double> in = (px, py) -> {
            double ax = right ? px : w - px;
            return ax >= 0 && ax <= w && Math.abs(py - mid) <= mid * (1 - ax / w);
        };
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double px = x + 0.5, py = y + 0.5;
            if (!in.test(px, py)) continue;
            double ax = right ? px : w - px;
            double half = mid * (1 - ax / w);                       // half height of the column at this x
            double d = half <= 0 ? 0 : Math.abs(py - mid) / half;   // 0 on the ridge, 1 on the outer edge
            boolean upper = py < mid;
            int c;
            if (upper) c = Spread.blend(0xFFD9A866, 0xFF9C6630, d);  // lit facet: bright at the ridge
            else c = Spread.blend(0xFF6E4220, 0xFF3E2410, d);        // shaded facet: darker to the edge
            boolean outer = !in.test(px, py - 1.5) || !in.test(px, py + 1.5) || !in.test(px + (right ? 1.5 : -1.5), py)
                    || !in.test(px - (right ? 1.5 : -1.5), py);
            if (outer) c = upper ? 0xFFF0C890 : 0xFF2A1608;
            if (Math.abs(py - mid) < 0.6) c = 0xFFF6D9A6;               // ridge highlight
            img.setRGB(x, y, c);
        }
        return img;
    }

    /** Leather plaque with a gold rim, 96x20 GUI px drawn at 2x (white text colour keeps the texture as is). */
    static BufferedImage plaque() {
        int S = 2, W = 96 * S, H = 20 * S;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int gx = x / S, gy = y / S;
                int edge = Math.min(Math.min(gx, 95 - gx), Math.min(gy, 19 - gy));
                boolean corner = (gx == 0 || gx == 95) && (gy == 0 || gy == 19);
                int rgb;
                if (corner) rgb = -1;
                else if (edge == 0) rgb = 0x3A2410;                    // dark outline
                else if (edge == 1) rgb = gy <= 1 || gx <= 1 ? 0xE8C872 : 0xA8822E;   // gold rim, lit from top-left
                else if (edge == 2) rgb = 0x2E1C0C;                    // inner shadow
                else {
                    int n = ((gx * 7 + gy * 13) ^ (gx * gy)) % 5;      // subtle leather grain
                    rgb = gy < 9 ? 0x6B4423 + n * 0x010100 : 0x5A381C + n * 0x010100;
                }
                img.setRGB(x, y, rgb == -1 ? 0 : 0xFF000000 | rgb);
            }
        }
        return img;
    }

    /**
     * Font bookui:box: real 1 px frames and fills with exact widths. Power-of-two runs (1..128 px) like the space
     * font, so any width is a few glyphs. fill = 9 px tall (the whole line, so stacked rows touch);
     * rule = 1 px line on the bottom pixel row of the line (never over the text, whose pixels use rows 0-7).
     */
    static void writeBoxFont() throws IOException {
        List<String> ps = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            int w = 1 << k;
            ImageIO.write(solid(w, 9, 0xFFFFFF), "png", root.resolve("assets/bookui/textures/font/box_fill_" + w + ".png").toFile());
            ImageIO.write(solid(w, 1, 0xFFFFFF), "png", root.resolve("assets/bookui/textures/font/box_rule_" + w + ".png").toFile());
            ps.add(provider("box_fill_" + w, 9, 7, String.format("\"\\u%04X\"", 0xE400 + k)));
            ps.add(provider("box_rule_" + w, 1, -1, String.format("\"\\u%04X\"", 0xE410 + k)));
            // Tall cells (tabs / buttons): they reach 3-4 px into the previous line, so the label gets air above it.
            // fill: rows -3..8 of the line; col: rows -4..8 (side borders); top: only row -4 (top border).
            BufferedImage top = new BufferedImage(w, 13, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < w; x++) top.setRGB(x, 0, 0xFFFFFFFF);
            ImageIO.write(solid(w, 12, 0xFFFFFF), "png", root.resolve("assets/bookui/textures/font/box_tall_fill_" + w + ".png").toFile());
            ImageIO.write(top, "png", root.resolve("assets/bookui/textures/font/box_tall_top_" + w + ".png").toFile());
            ImageIO.write(solid(w, 13, 0xFFFFFF), "png", root.resolve("assets/bookui/textures/font/box_tall_col_" + w + ".png").toFile());
            ps.add(provider("box_tall_fill_" + w, 12, 10, String.format("\"\\u%04X\"", 0xE420 + k)));
            ps.add(provider("box_tall_top_" + w, 13, 11, String.format("\"\\u%04X\"", 0xE430 + k)));
            ps.add(provider("box_tall_col_" + w, 13, 11, String.format("\"\\u%04X\"", 0xE440 + k)));
        }
        // Slider and scrollbar pieces (the drawn controls of pages 27-28):
        //  groove E470+k: w px, rows 3-5 of the line; line E480+k: w px, row 4 (the filled part / the groove's core);
        //  knob E490: 7x10 brass handle (own colours, drawn WHITE), rows -1..8;
        //  thumb E4A0 + o*10 + h: 3 px wide, rows o..o+h-1 of the line, so a scrollbar thumb moves pixel by pixel.
        for (int k = 0; k < 8; k++) {
            int w = 1 << k;
            BufferedImage groove = new BufferedImage(w, 9, BufferedImage.TYPE_INT_ARGB), core = new BufferedImage(w, 9, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < w; x++) {
                for (int y = 3; y <= 5; y++) groove.setRGB(x, y, 0xFFFFFFFF);
                core.setRGB(x, 4, 0xFFFFFFFF);
            }
            ImageIO.write(groove, "png", root.resolve("assets/bookui/textures/font/box_groove_" + w + ".png").toFile());
            ImageIO.write(core, "png", root.resolve("assets/bookui/textures/font/box_core_" + w + ".png").toFile());
            ps.add(provider("box_groove_" + w, 9, 7, String.format("\"\\u%04X\"", 0xE470 + k)));
            ps.add(provider("box_core_" + w, 9, 7, String.format("\"\\u%04X\"", 0xE480 + k)));
        }
        BufferedImage knob = new BufferedImage(7, 10, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 7; x++) {
                boolean corner = (x == 0 || x == 6) && (y == 0 || y == 9);
                int rgb;
                if (corner) continue;
                if (x == 0 || x == 6 || y == 0 || y == 9) rgb = 0x3A2410;
                else if (x == 1 || y == 1) rgb = 0xF0D27A;
                else if (x == 5 || y == 8) rgb = 0x8A6420;
                else rgb = x == 3 && y >= 3 && y <= 6 ? 0x8A6420 : 0xC9A24A;   // grip line
                knob.setRGB(x, y, 0xFF000000 | rgb);
            }
        }
        ImageIO.write(knob, "png", root.resolve("assets/bookui/textures/font/box_knob.png").toFile());
        ps.add(provider("box_knob", 10, 8, "\"\\uE490\""));
        for (int o = 0; o < 9; o++) {
            for (int h = 1; o + h <= 9; h++) {
                BufferedImage t = new BufferedImage(3, 9, BufferedImage.TYPE_INT_ARGB);
                for (int y = o; y < o + h; y++) for (int x = 0; x < 3; x++) t.setRGB(x, y, 0xFFFFFFFF);
                String f = "box_thumb_" + o + "_" + h;
                ImageIO.write(t, "png", root.resolve("assets/bookui/textures/font/" + f + ".png").toFile());
                ps.add(provider(f, 9, 7, String.format("\"\\u%04X\"", 0xE4A0 + o * 10 + h)));
            }
        }
        // top rule E500+k: w px on row 0 of the line (top edge of a box that starts on this line, e.g. a slot)
        for (int k = 0; k < 8; k++) {
            int w = 1 << k;
            BufferedImage top = new BufferedImage(w, 9, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < w; x++) top.setRGB(x, 0, 0xFFFFFFFF);
            ImageIO.write(top, "png", root.resolve("assets/bookui/textures/font/box_top_" + w + ".png").toFile());
            ps.add(provider("box_top_" + w, 9, 7, String.format("\"\\u%04X\"", 0xE500 + k)));
        }
        // spaces inside the box font: a whole run (glyph, -1, glyph, -1, ..., back) is ONE text component.
        // U+E450 = -1; U+E460+k = -(2^k). Keeps big tables under Paper's 32767-char page limit.
        StringBuilder adv = new StringBuilder("\"\\uE450\": -1");
        for (int k = 0; k < 8; k++) adv.append(String.format(", \"\\u%04X\": %d", 0xE460 + k, -(1 << k)));
        ps.add(0, "    {\n      \"type\": \"space\",\n      \"advances\": { " + adv + " }\n    }");
        writeFont("box", ps);
        writeToastFont();
        writeBarsFont();
        writeFramesFont();
    }

    /**
     * [tooltip]: the game's advancement (black) and recipe (white) toasts, 160x32, cut in 10 columns of 16 px. The book
     * draws the first 6 and the last one: 112 px, with the borders untouched. U+E70F = -1.
     */
    static void writeToastFont() throws IOException {
        List<String> ps = new ArrayList<>();
        ps.add("    {\n      \"type\": \"space\",\n      \"advances\": { \"\\uE70F\": -1 }\n    }");
        String[] files = {"advancement", "recipe"};
        for (int v = 0; v < files.length; v++) {
            StringBuilder row = new StringBuilder();
            for (int i = 0; i < 10; i++) row.append(String.format("\\u%04X", 0xE700 + v * 16 + i));
            ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:gui/sprites/toast/" + files[v]
                    + ".png\",\n      \"height\": 32,\n      \"ascent\": 6,\n      \"chars\": [\"" + row + "\"]\n    }");
        }
        writeFont("toast", ps);
    }

    /**
     * [bar style=boss|exp]: the game's own boss bars and experience bar (182x5 px sprites). Each sprite is offered cut
     * in columns of 14, 7, 2 and 1 px, so any stretch of it can be written with a few characters: sprite n starts at
     * U+E000 + n*312 (13 + 26 + 91 + 182 characters), in the order of BookComponents.BAR_SPRITES. U+F381 = one notch.
     * U+F400+i = -(2^i) px, U+F410+i = +(2^i) px.
     */
    static void writeBarsFont() throws IOException {
        List<String> ps = new ArrayList<>(), adv = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            adv.add(String.format("\"\\u%04X\": %d", 0xF400 + i, -(1 << i)));
            adv.add(String.format("\"\\u%04X\": %d", 0xF410 + i, 1 << i));
        }
        ps.add("    {\n      \"type\": \"space\",\n      \"advances\": { " + String.join(", ", adv) + " }\n    }");
        List<String> files = new ArrayList<>();
        for (String c : new String[] {"purple", "pink", "blue", "red", "green", "yellow", "white"}) {
            files.add("boss_bar/" + c + "_background");
            files.add("boss_bar/" + c + "_progress");
        }
        files.add("hud/experience_bar_background");
        files.add("hud/experience_bar_progress");
        int cp = 0xE000;
        for (String f : files) for (int cell : new int[] {14, 7, 2, 1}) {
            StringBuilder row = new StringBuilder();
            for (int i = 0; i < 182 / cell; i++) row.append(String.format("\\u%04X", cp++));
            ps.add(barProvider(f, row.toString()));
        }
        // the second 7 px column of this sprite holds exactly one whole notch (5 px, translucent)
        StringBuilder row = new StringBuilder("\\u0000\\uF381");
        for (int i = 2; i < 26; i++) row.append("\\u0000");
        ps.add(barProvider("boss_bar/notched_20_progress", row.toString()));
        writeFont("bars", ps);
    }

    /**
     * [frame]: the game's advancement frames (26x26 px sprites), hanging from their line at 18, 26, 36 and 52 px.
     * U+E000 + shape*8 + (white ? 4 : 0) + size, in the order of BookComponents.FRAME_SHAPES / FRAME_SIZES.
     */
    static void writeFramesFont() throws IOException {
        List<String> ps = new ArrayList<>();
        int cp = 0xE000;
        for (String shape : new String[] {"task", "goal", "challenge"}) for (String c : new String[] {"obtained", "unobtained"})
            for (int size : new int[] {18, 26, 36, 52})
                ps.add("    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:gui/sprites/advancements/" + shape + "_frame_" + c
                        + ".png\",\n      \"height\": " + size + ",\n      \"ascent\": 7,\n      \"chars\": [\"" + String.format("\\u%04X", cp++) + "\"]\n    }");
        writeFont("frames", ps);
    }

    private static String barProvider(String sprite, String row) {
        return "    {\n      \"type\": \"bitmap\",\n      \"file\": \"minecraft:gui/sprites/" + sprite
                + ".png\",\n      \"height\": 5,\n      \"ascent\": 5,\n      \"chars\": [\"" + row + "\"]\n    }";
    }

    static void writeFont(String name, List<String> providers) throws IOException {
        String json = "{\n  \"providers\": [\n" + String.join(",\n", providers) + "\n  ]\n}\n";
        Files.writeString(root.resolve("assets/bookui/font/" + name + ".json"), json, StandardCharsets.UTF_8);
    }

    static void writeSpaceFont() throws IOException {
        StringBuilder sb = new StringBuilder("{\n  \"providers\": [\n    {\n      \"type\": \"space\",\n      \"advances\": {\n");
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            entries.add(String.format("        \"\\uF8%02X\": %d", 0x01 + i, -(1 << i)));
            entries.add(String.format("        \"\\uF8%02X\": %d", 0x21 + i, (1 << i)));
        }
        sb.append(String.join(",\n", entries)).append("\n      }\n    }\n  ]\n}\n");
        Files.writeString(root.resolve("assets/bookui/font/space.json"), sb.toString(), StandardCharsets.UTF_8);
    }

    private static Path newest;
    private static int newestFormat = 75;

    /**
     * The newest RELEASE of Minecraft whose .jar is in .minecraft/versions (by world_version in its version.json), or
     * BOOKUI_MC_JAR. Snapshots, pre-releases and release candidates are skipped; modded copies count as their version.
     */
    static Path newestJar() throws IOException {
        if (newest != null) return newest;
        String env = System.getenv("BOOKUI_MC_JAR");
        long best = -1;
        List<Path> jars = new ArrayList<>();
        if (env != null) jars.add(Path.of(env));
        else {
            Path versions = Path.of(System.getenv("APPDATA") != null ? System.getenv("APPDATA") : System.getProperty("user.home"), ".minecraft", "versions");
            if (Files.isDirectory(versions)) try (var dirs = Files.list(versions)) {
                dirs.map(d -> d.resolve(d.getFileName() + ".jar")).filter(Files::isRegularFile).sorted().forEach(jars::add);
            }
        }
        for (Path j : jars) {
            try (var zip = new java.util.zip.ZipFile(j.toFile())) {
                var e = zip.getEntry("version.json");
                if (e == null) continue;
                var v = com.google.gson.JsonParser.parseString(new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (env == null && !v.get("id").getAsString().matches("\\d+(\\.\\d+)+")) continue;
                long w = v.get("world_version").getAsLong();
                if (w <= best) continue;
                best = w;
                newest = j;
                var pv = v.get("pack_version");
                if (pv.isJsonObject()) newestFormat = pv.getAsJsonObject().get(pv.getAsJsonObject().has("resource_major") ? "resource_major" : "resource").getAsInt();
            } catch (IOException | RuntimeException ex) {
                System.out.println("  (no se pudo leer " + j + ": " + ex + ")");
            }
        }
        if (newest == null) throw new IOException("No hay ninguna versión de Minecraft con .jar en .minecraft/versions: ábrela una vez en el launcher");
        System.out.println("Minecraft: " + newest.getFileName() + " (resource format " + newestFormat + ")");
        return newest;
    }

    static void writePackMeta() throws IOException {
        newestJar();
        // pack_format 32 = 1.20.5/1.20.6. supported_formats is read by 1.20.2 - 1.21.8.
        // min_format/max_format is the 1.21.9+ syntax (max = the newest version found). Both are kept so one zip covers the range.
        String json = """
                {
                  "pack": {
                    "description": "BookUI - experimental book glyphs (1.20.6+)",
                    "pack_format": 32,
                    "supported_formats": [32, @],
                    "min_format": 32,
                    "max_format": @
                  }
                }
                """;
        Files.writeString(root.resolve("pack.mcmeta"), json.replace("@", String.valueOf(newestFormat)), StandardCharsets.UTF_8);
        BufferedImage icon = mob("allay", 0, 128);
        ImageIO.write(icon, "png", root.resolve("pack.png").toFile());
    }

    static void save(BufferedImage img, String name) throws IOException {
        ImageIO.write(img, "png", root.resolve("assets/bookui/textures/font/" + name + ".png").toFile());
    }

    // ================================================================ drawing helpers

    static Graphics2D g(BufferedImage img, double logical) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(img.getWidth() / logical, img.getHeight() / logical);
        return g;
    }

    static Color c(int rgb) { return new Color(rgb); }
    static Color c(int rgb, int a) { return new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a); }

    static void rr(Graphics2D g, double x, double y, double w, double h, double r, Paint fill, Color stroke, float sw) {
        RoundRectangle2D s = new RoundRectangle2D.Double(x, y, w, h, r, r);
        g.setPaint(fill); g.fill(s);
        if (stroke != null) { g.setStroke(new BasicStroke(sw)); g.setColor(stroke); g.draw(s); }
    }

    static void oval(Graphics2D g, double x, double y, double w, double h, Paint fill) {
        g.setPaint(fill); g.fill(new Ellipse2D.Double(x, y, w, h));
    }

    static Paint vgrad(double y1, int c1, double y2, int c2) {
        return new GradientPaint(0, (float) y1, c(c1), 0, (float) y2, c(c2));
    }

    static void glow(Graphics2D g, double cx, double cy, double r, int rgb, int alpha) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) r,
                new float[]{0f, 1f}, new Color[]{c(rgb, alpha), c(rgb, 0)}));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    }

    // ================================================================ mobs (logical canvas 100x100)

    static BufferedImage mob(String name, int frame, int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g(img, 100);
        switch (name) {
            case "allay" -> allay(g, frame);
            case "piglin" -> piglin(g);
            case "warden" -> warden(g);
            case "breeze" -> breeze(g);
            default -> throw new IllegalArgumentException(name);
        }
        g.dispose();
        return img;
    }

    static void allay(Graphics2D g, int frame) {
        glow(g, 50, 52, 48, 0x8FE3FF, 90);
        double[] angles = {-28, -10, 8, -10};
        double a = angles[frame % 4];
        // wings (semi-transparent = alpha test)
        for (int side = -1; side <= 1; side += 2) {
            AffineTransform old = g.getTransform();
            g.translate(50 + side * 8, 58);
            g.rotate(Math.toRadians(side * (35 + a)));
            Shape wing = new Ellipse2D.Double(side > 0 ? 0 : -40, -12, 40, 22);
            g.setPaint(c(0xDDF6FF, 150)); g.fill(wing);
            g.setStroke(new BasicStroke(1.6f)); g.setColor(c(0xFFFFFF, 220)); g.draw(wing);
            g.setColor(c(0x9AD8F5, 170));
            g.draw(new Line2D.Double(0, 0, side * 34, -2));
            g.draw(new Line2D.Double(0, 0, side * 28, 6));
            g.setTransform(old);
        }
        // body
        rr(g, 40, 56, 20, 24, 10, vgrad(56, 0x6CCBF7, 80, 0x2E9BD6), c(0x1C6F9E), 1.4f);
        // arms
        rr(g, 33, 58, 8, 16, 6, c(0x55B9EC), c(0x1C6F9E), 1.2f);
        rr(g, 59, 58, 8, 16, 6, c(0x55B9EC), c(0x1C6F9E), 1.2f);
        // head
        rr(g, 30, 22, 40, 36, 16, vgrad(22, 0xC7F0FF, 58, 0x6FCBF4), c(0x1C6F9E), 1.8f);
        oval(g, 38, 27, 14, 8, c(0xFFFFFF, 140)); // highlight
        // eyes
        oval(g, 39, 37, 7, 12, c(0x16335E));
        oval(g, 54, 37, 7, 12, c(0x16335E));
        oval(g, 41, 39, 2.6, 3.6, c(0xFFFFFF));
        oval(g, 56, 39, 2.6, 3.6, c(0xFFFFFF));
        oval(g, 46.5, 50, 7, 3, c(0x2B7FB4, 180));
        // sparkles
        g.setColor(c(0xFFFFFF, 230));
        for (double[] p : new double[][]{{18, 24}, {82, 30}, {76, 84}, {22, 80}}) {
            double s = 2.2 + (frame % 2) * 0.8;
            g.fill(new Rectangle2D.Double(p[0] - s / 2, p[1] - s * 1.6, s, s * 3.2));
            g.fill(new Rectangle2D.Double(p[0] - s * 1.6, p[1] - s / 2, s * 3.2, s));
        }
    }

    static void piglin(Graphics2D g) {
        // shoulders / tunic
        rr(g, 14, 78, 72, 24, 12, vgrad(78, 0x7A4A2A, 100, 0x4F2E18), c(0x2F1A0C), 1.6f);
        g.setColor(c(0xF2C230)); g.setStroke(new BasicStroke(3f));
        g.draw(new Line2D.Double(30, 80, 50, 96)); g.draw(new Line2D.Double(70, 80, 50, 96));
        // ears (floppy)
        Path2D le = new Path2D.Double(); le.moveTo(20, 32); le.lineTo(4, 54); le.lineTo(16, 56); le.lineTo(24, 44); le.closePath();
        Path2D re = new Path2D.Double(); re.moveTo(80, 32); re.lineTo(96, 54); re.lineTo(84, 56); re.lineTo(76, 44); re.closePath();
        for (Path2D e : new Path2D[]{le, re}) {
            g.setColor(c(0xE48C88)); g.fill(e); g.setColor(c(0x8C3F3C)); g.setStroke(new BasicStroke(1.4f)); g.draw(e);
        }
        oval(g, 6, 50, 7, 7, c(0xF2C230)); // gold earring
        // head
        rr(g, 20, 14, 60, 66, 14, vgrad(14, 0xF7B8B1, 80, 0xD9837E), c(0x8C3F3C), 2f);
        // hair band
        rr(g, 20, 14, 60, 10, 10, vgrad(14, 0x5A3A22, 24, 0x3A2414), null, 0);
        // brow
        rr(g, 28, 32, 16, 4, 3, c(0x5A3A22), null, 0);
        rr(g, 56, 32, 16, 4, 3, c(0x5A3A22), null, 0);
        // eyes
        rr(g, 30, 38, 12, 8, 3, c(0xFFFFFF), c(0x5A2A28), 1f);
        rr(g, 58, 38, 12, 8, 3, c(0xFFFFFF), c(0x5A2A28), 1f);
        oval(g, 35, 39, 6, 6, c(0x2B1A10));
        oval(g, 59, 39, 6, 6, c(0x2B1A10));
        // snout
        rr(g, 34, 50, 32, 20, 10, vgrad(50, 0xF0A19C, 70, 0xC9706B), c(0x8C3F3C), 1.6f);
        oval(g, 40, 56, 6, 8, c(0x6B2E2B));
        oval(g, 54, 56, 6, 8, c(0x6B2E2B));
        // tusks
        rr(g, 28, 66, 5, 9, 2, c(0xF2E6C0), c(0x9C8A56), 1f);
        rr(g, 67, 66, 5, 9, 2, c(0xF2E6C0), c(0x9C8A56), 1f);
        oval(g, 30, 18, 18, 5, c(0xFFFFFF, 60));
    }

    static void warden(Graphics2D g) {
        glow(g, 50, 70, 40, 0x2EF2E0, 70);
        // horns / ear fans
        for (int side = -1; side <= 1; side += 2) {
            Path2D h = new Path2D.Double();
            h.moveTo(50 + side * 22, 26); h.lineTo(50 + side * 46, 6); h.lineTo(50 + side * 42, 22);
            h.lineTo(50 + side * 48, 30); h.lineTo(50 + side * 26, 38); h.closePath();
            g.setPaint(vgrad(6, 0x3FE3D4, 38, 0x127F7A)); g.fill(h);
            g.setColor(c(0x06363A)); g.setStroke(new BasicStroke(1.5f)); g.draw(h);
        }
        // body
        rr(g, 16, 58, 68, 44, 14, vgrad(58, 0x123E46, 100, 0x071C21), c(0x03100F), 1.8f);
        // glowing ribs
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 3; i++) {
            g.setColor(c(0x5CFFF0, 220 - i * 40));
            double y = 68 + i * 8;
            g.draw(new QuadCurve2D.Double(30, y, 50, y + 6, 70, y));
        }
        oval(g, 44, 64, 12, 12, c(0x9FFFF7, 200));
        glow(g, 50, 70, 14, 0xBFFFFA, 160);
        // head
        rr(g, 24, 18, 52, 46, 12, vgrad(18, 0x1D5560, 64, 0x0B2B31), c(0x03100F), 2f);
        // no eyes: sculk patches
        oval(g, 32, 30, 12, 7, c(0x0A1F24));
        oval(g, 56, 30, 12, 7, c(0x0A1F24));
        oval(g, 34, 31, 4, 3, c(0x2EF2E0, 140));
        oval(g, 62, 32, 4, 3, c(0x2EF2E0, 140));
        // jaw
        rr(g, 34, 46, 32, 12, 6, c(0x061517), null, 0);
        g.setColor(c(0x2A6670)); g.setStroke(new BasicStroke(1.2f));
        for (int i = 0; i < 5; i++) g.draw(new Line2D.Double(38 + i * 6, 46, 38 + i * 6, 51));
    }

    static void breeze(Graphics2D g) {
        // background disc so the 3x3 mosaic shows its seams clearly if misaligned
        oval(g, 4, 4, 92, 92, c(0xE9ECFF, 255));
        g.setColor(c(0x5C6BC0)); g.setStroke(new BasicStroke(2f)); g.draw(new Ellipse2D.Double(4, 4, 92, 92));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 4; i++) {
            g.setColor(c(i % 2 == 0 ? 0x8E9BE8 : 0xB7C2FF, 230));
            double y = 56 + i * 9;
            double w = 52 - i * 9;
            g.draw(new Arc2D.Double(50 - w / 2, y - 6, w, 14, 200, 300, Arc2D.OPEN));
        }
        rr(g, 32, 16, 36, 34, 12, vgrad(16, 0xC9D1FF, 50, 0x7C89DA), c(0x2E3A8C), 1.8f);
        rr(g, 38, 30, 9, 6, 2, c(0x14204F), null, 0);
        rr(g, 53, 30, 9, 6, 2, c(0x14204F), null, 0);
        oval(g, 38, 20, 14, 5, c(0xFFFFFF, 120));
    }

    // ================================================================ UI

    static BufferedImage divider() {
        BufferedImage img = new BufferedImage(448, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new LinearGradientPaint(0, 0, 448, 0, new float[]{0f, 0.5f, 1f},
                new Color[]{c(0x8B5A2B, 0), c(0x8B5A2B, 255), c(0x8B5A2B, 0)}));
        g.fill(new Rectangle2D.Double(0, 9, 448, 3));
        Path2D d = new Path2D.Double();
        d.moveTo(224, 0); d.lineTo(236, 10); d.lineTo(224, 20); d.lineTo(212, 10); d.closePath();
        g.setColor(c(0xC9932E)); g.fill(d);
        g.setColor(c(0x6B3F17)); g.setStroke(new BasicStroke(2f)); g.draw(d);
        oval(g, 196, 7, 6, 6, c(0x8B5A2B));
        oval(g, 246, 7, 6, 6, c(0x8B5A2B));
        g.dispose();
        return img;
    }

    static BufferedImage tabBar(int active) {
        // 448x12 texture -> 112x3 GUI px. Long separator = bottom 4 texels (1 GUI px) across the whole width;
        // active tab = 8 texels (2 GUI px) above it. active = -1 -> separator only.
        BufferedImage img = new BufferedImage(448, 12, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(c(0x7A5C3A)); g.fillRect(0, 8, 448, 4);
        if (active >= 0) {
            // Tab cells in GUI px: INFO [0,28) STATS [28,64) DISCOVER [64,112). Texture = x4. Must match BookPages.TAB_CELLS.
            int[] cells = {0, 28, 64, 112};
            int x0 = cells[active] * 4, x1 = cells[active + 1] * 4;
            g.setColor(c(0xB5651D)); g.fillRect(x0 + 6, 0, x1 - x0 - 12, 8);
        }
        g.dispose();
        return img;
    }

    static BufferedImage segment() {
        BufferedImage img = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE); g.fillRect(0, 0, 20, 20);          // pure white -> tinted by text color
        g.setColor(new Color(200, 200, 200)); g.fillRect(0, 16, 20, 4); // subtle bevel (also tinted)
        g.dispose();
        return img;
    }

    static BufferedImage button() {
        BufferedImage img = new BufferedImage(200, 44, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g(img, 200 / 4.0 * 4); // logical == pixels
        g.scale(1, 1);
        rr(g, 2, 2, 196, 40, 14, vgrad(2, 0x8A5A2E, 42, 0x5A3517), c(0x2E1A08), 3f);
        rr(g, 8, 6, 184, 10, 8, c(0xFFFFFF, 50), null, 0);
        g.dispose();
        return img;
    }

    // ================================================================ icons (logical 16x16, texture 32x32)

    static BufferedImage icon(String name) {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g(img, 16);
        g.setStroke(new BasicStroke(1f));
        switch (name) {
            case "heart" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(8, 14); p.curveTo(1, 9, 0, 4, 4, 2.5); p.curveTo(6, 2, 7.5, 3, 8, 4.5);
                p.curveTo(8.5, 3, 10, 2, 12, 2.5); p.curveTo(16, 4, 15, 9, 8, 14); p.closePath();
                g.setColor(c(0xD62F2F)); g.fill(p); g.setColor(c(0x6E1010)); g.draw(p);
                oval(g, 3.5, 4, 3, 2, c(0xFFFFFF, 170));
            }
            case "sword" -> {
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(c(0xC9D3DC)); g.draw(new Line2D.Double(4, 12, 13, 3));
                g.setColor(c(0x7B5A2E)); g.draw(new Line2D.Double(2, 14, 4.5, 11.5));
                g.setColor(c(0xE0B43A)); g.draw(new Line2D.Double(3, 9.5, 6.5, 13));
            }
            case "boot" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(4, 2); p.lineTo(9, 2); p.lineTo(9, 9); p.lineTo(14, 10); p.lineTo(14, 14); p.lineTo(4, 14); p.closePath();
                g.setColor(c(0x8B5A2B)); g.fill(p); g.setColor(c(0x3E2410)); g.draw(p);
                g.setColor(c(0x5BC0EB)); g.draw(new Line2D.Double(0.5, 6, 3, 6)); g.draw(new Line2D.Double(0.5, 9, 3, 9));
            }
            case "shield" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(8, 1.5); p.lineTo(14, 3.5); p.curveTo(14, 10, 11, 13, 8, 14.5); p.curveTo(5, 13, 2, 10, 2, 3.5); p.closePath();
                g.setColor(c(0x3A6EA5)); g.fill(p); g.setColor(c(0x1B3355)); g.draw(p);
                g.setColor(c(0xD8DEE6)); g.fill(new Rectangle2D.Double(7, 3, 2, 10));
            }
            case "star" -> {
                Path2D p = new Path2D.Double();
                for (int i = 0; i < 10; i++) {
                    double r = i % 2 == 0 ? 7 : 3, an = Math.PI / 2 + i * Math.PI / 5;
                    double x = 8 + r * Math.cos(an), y = 8.5 - r * Math.sin(an);
                    if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                p.closePath();
                g.setColor(c(0xF2C230)); g.fill(p); g.setColor(c(0x8A6A10)); g.draw(p);
            }
            case "map" -> {
                rr(g, 1.5, 2.5, 13, 11, 2, c(0xE8D9A8), c(0x7A6638), 1f);
                g.setColor(c(0x6DA34D)); g.fill(new Ellipse2D.Double(3, 4.5, 5, 4));
                g.setColor(c(0xC62828)); g.setStroke(new BasicStroke(1.5f));
                g.draw(new Line2D.Double(9, 8, 12.5, 11.5)); g.draw(new Line2D.Double(12.5, 8, 9, 11.5));
            }
            case "chest" -> {
                rr(g, 1.5, 3.5, 13, 10, 2, c(0xA0682E), c(0x3E2410), 1f);
                g.setColor(c(0x3E2410)); g.draw(new Line2D.Double(1.5, 7, 14.5, 7));
                g.setColor(c(0xE0B43A)); g.fill(new Rectangle2D.Double(7, 6, 2, 3));
            }
            case "eye" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(1, 8); p.quadTo(8, 1, 15, 8); p.quadTo(8, 15, 1, 8); p.closePath();
                g.setColor(c(0xFFFFFF)); g.fill(p); g.setColor(c(0x333333)); g.draw(p);
                oval(g, 5, 5, 6, 6, c(0x7B3FB0)); oval(g, 7, 7, 2, 2, c(0x111111));
            }
            case "lock" -> {
                g.setStroke(new BasicStroke(1.8f)); g.setColor(c(0x8A8A8A));
                g.draw(new Arc2D.Double(4.5, 1.5, 7, 9, 0, 180, Arc2D.OPEN));
                g.draw(new Line2D.Double(4.5, 6, 4.5, 8)); g.draw(new Line2D.Double(11.5, 6, 11.5, 8));
                rr(g, 2.5, 7, 11, 8, 2, c(0xC9A227), c(0x6B5410), 1f);
                oval(g, 7, 9.5, 2, 2, c(0x3A2A05));
            }
            case "check" -> {
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(c(0x2E8B3A)); Path2D p = new Path2D.Double();
                p.moveTo(2.5, 8.5); p.lineTo(6.5, 12.5); p.lineTo(13.5, 3.5); g.draw(p);
            }
            case "clock" -> {
                oval(g, 1.5, 1.5, 13, 13, c(0xE0B43A)); g.setColor(c(0x6B5410)); g.draw(new Ellipse2D.Double(1.5, 1.5, 13, 13));
                oval(g, 3.5, 3.5, 9, 9, c(0xFFF6D5));
                g.setColor(c(0x333333)); g.draw(new Line2D.Double(8, 8, 8, 4.5)); g.draw(new Line2D.Double(8, 8, 10.5, 9));
            }
            case "pin" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(8, 15); p.curveTo(3, 9, 2.5, 6, 3, 5); p.curveTo(4, 0.5, 12, 0.5, 13, 5); p.curveTo(13.5, 6, 13, 9, 8, 15); p.closePath();
                g.setColor(c(0xD62F2F)); g.fill(p); g.setColor(c(0x6E1010)); g.draw(p);
                oval(g, 6, 4, 4, 4, c(0xFFFFFF));
            }
            case "gold" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(1, 12); p.lineTo(4, 5); p.lineTo(12, 5); p.lineTo(15, 12); p.closePath();
                g.setColor(c(0xF2C230)); g.fill(p); g.setColor(c(0x8A6A10)); g.draw(p);
                g.setColor(c(0xFFF3B0)); g.draw(new Line2D.Double(5, 7, 10, 7));
            }
            case "cross" -> {
                g.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(c(0xD32F2F));
                g.draw(new Line2D.Double(3.5, 3.5, 12.5, 12.5)); g.draw(new Line2D.Double(12.5, 3.5, 3.5, 12.5));
            }
            default -> throw new IllegalArgumentException(name);
        }
        g.dispose();
        return img;
    }

    /** Downscale x0.5 with bilinear filtering (keeps the drawing code in 4x coordinates). */
    static BufferedImage half(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth() / 2, src.getHeight() / 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), null);
        g.dispose();
        return out;
    }

    static BufferedImage solid(int w, int h, int rgb) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(c(rgb)); g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    static BufferedImage head(String name) {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g(img, 16);
        switch (name) {
            case "allay" -> {
                rr(g, 1.5, 1.5, 13, 13, 6, vgrad(1, 0xC7F0FF, 15, 0x5DB9EA), c(0x1C6F9E), 1f);
                oval(g, 4, 6, 3, 5, c(0x16335E)); oval(g, 9, 6, 3, 5, c(0x16335E));
            }
            case "piglin" -> {
                rr(g, 1.5, 1.5, 13, 13, 3, vgrad(1, 0xF7B8B1, 15, 0xD9837E), c(0x8C3F3C), 1f);
                rr(g, 4.5, 8, 7, 5, 3, c(0xC9706B), null, 0);
                oval(g, 5.5, 9.5, 1.6, 2, c(0x6B2E2B)); oval(g, 9, 9.5, 1.6, 2, c(0x6B2E2B));
                g.setColor(c(0x2B1A10)); g.fill(new Rectangle2D.Double(4, 5, 2, 2)); g.fill(new Rectangle2D.Double(10, 5, 2, 2));
            }
            case "warden" -> {
                rr(g, 1.5, 3, 13, 11.5, 3, vgrad(1, 0x1D5560, 15, 0x0B2B31), c(0x03100F), 1f);
                g.setColor(c(0x3FE3D4)); g.fill(new Polygon(new int[]{0, 3, 4}, new int[]{0, 5, 3}, 3));
                g.fill(new Polygon(new int[]{16, 13, 12}, new int[]{0, 5, 3}, 3));
                oval(g, 6, 9, 4, 3, c(0x2EF2E0, 200));
            }
            case "enderman" -> {
                rr(g, 1.5, 1.5, 13, 13, 2, c(0x161616), c(0x000000), 1f);
                g.setColor(c(0xD27BFF)); g.fill(new Rectangle2D.Double(3, 8, 4, 1.6)); g.fill(new Rectangle2D.Double(9, 8, 4, 1.6));
                g.setColor(c(0xF3D1FF)); g.fill(new Rectangle2D.Double(4.5, 8, 1.4, 1.6)); g.fill(new Rectangle2D.Double(10.1, 8, 1.4, 1.6));
            }
            case "breeze" -> {
                rr(g, 2.5, 1.5, 11, 9, 3, vgrad(1, 0xC9D1FF, 11, 0x7C89DA), c(0x2E3A8C), 1f);
                g.setColor(c(0x14204F)); g.fill(new Rectangle2D.Double(4.5, 5, 2.5, 2)); g.fill(new Rectangle2D.Double(9, 5, 2.5, 2));
                g.setColor(c(0x8E9BE8)); g.setStroke(new BasicStroke(1.4f)); g.draw(new Arc2D.Double(3, 10, 10, 4, 180, 270, Arc2D.OPEN));
            }
            case "creeper" -> {
                rr(g, 1.5, 1.5, 13, 13, 1.5, c(0x4CAF50), c(0x1B5E20), 1f);
                g.setColor(c(0x7BCB7E));
                g.fill(new Rectangle2D.Double(3, 3, 2, 2)); g.fill(new Rectangle2D.Double(11, 11, 2, 2));
                g.setColor(c(0x10260F));
                g.fill(new Rectangle2D.Double(3.5, 5, 3, 3)); g.fill(new Rectangle2D.Double(9.5, 5, 3, 3));
                g.fill(new Rectangle2D.Double(6.5, 8, 3, 2)); g.fill(new Rectangle2D.Double(5.5, 10, 5, 3));
            }
            default -> throw new IllegalArgumentException(name);
        }
        g.dispose();
        return img;
    }
}

/**
 * Book theme template: overrides the vanilla book screen texture and page-turn arrows.
 * Layout (in the vanilla 256x256 UV space, drawn here at 2x = 512x512):
 *   cover x 20..166, y 1..181 · text area x 36..150, y 32..160 (keep it light!) · arrows 23x13 sprites.
 * The game reads the texture with normalized UVs, so a 2x texture works and looks sharper.
 */
class MedievalTheme {
    static final int S = 2;   // scale factor vs the 256 layout

    static void write(java.nio.file.Path dir) throws java.io.IOException {
        java.nio.file.Path gui = dir.resolve("assets/minecraft/textures/gui");
        java.nio.file.Files.createDirectories(gui.resolve("sprites/widget"));
        javax.imageio.ImageIO.write(book(), "png", gui.resolve("book.png").toFile());
        for (boolean hi : new boolean[]{false, true}) {
            BufferedImage fwd = arrow(hi);
            javax.imageio.ImageIO.write(fwd, "png", gui.resolve("sprites/widget/page_forward" + (hi ? "_highlighted" : "") + ".png").toFile());
            javax.imageio.ImageIO.write(mirror(fwd), "png", gui.resolve("sprites/widget/page_backward" + (hi ? "_highlighted" : "") + ".png").toFile());
            // Text field (the Dialog's search box): dark leather with a gold rim, like the "Cerrar" plaque. The field's
            // text is drawn light grey by the client, so the field must be dark. Affects every text field while this
            // server's pack is loaded (servers packs are removed when leaving the server).
            String tf = "sprites/widget/text_field" + (hi ? "_highlighted" : "");
            javax.imageio.ImageIO.write(textField(hi), "png", gui.resolve(tf + ".png").toFile());
            java.nio.file.Files.writeString(gui.resolve(tf + ".png.mcmeta"), """
                    {
                      "gui": { "scaling": { "type": "nine_slice", "width": 200, "height": 20, "border": 3 } }
                    }
                    """);
        }
        java.nio.file.Files.writeString(dir.resolve("THEME.md"), """
                # Tema: template-1
                Sobrescribe la pantalla de TODOS los libros del cliente (vanilla no permite un fondo por libro).
                Archivos:
                - assets/minecraft/textures/gui/book.png  (512x512 = 2x de la plantilla 256; libro en x20-166, y1-181 a 1x)
                - assets/minecraft/textures/gui/sprites/widget/page_{forward,backward}[_highlighted].png  (46x26 = 2x de 23x13)
                - assets/minecraft/textures/gui/sprites/widget/text_field[_highlighted].png (+ .mcmeta nine_slice 200x20, borde 3):
                  campo de texto de cuero; afecta a todos los campos mientras el pack del servidor esté cargado
                Zona de texto (1x): x36-150, y32-160 -> debe ser clara para que el texto oscuro se lea.
                Para crear otro tema: copia esta carpeta a themes/<nombre>/, cambia los PNG y compila.
                """);
    }

    /** 200x20 nine-slice (border 3): outline, gold rim (brighter when focused), inner shadow, leather. */
    static BufferedImage textField(boolean hi) {
        BufferedImage img = new BufferedImage(200, 20, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 200; x++) {
                int edge = Math.min(Math.min(x, 199 - x), Math.min(y, 19 - y));
                boolean corner = (x == 0 || x == 199) && (y == 0 || y == 19);
                int rgb;
                if (corner) rgb = -1;
                else if (edge == 0) rgb = 0x3A2410;
                else if (edge == 1) rgb = hi ? (y <= 1 || x <= 1 ? 0xFFE9A0 : 0xD9AE4A) : (y <= 1 || x <= 1 ? 0xB8964E : 0x7E6128);
                else if (edge == 2) rgb = 0x24160A;
                else rgb = 0x3B2614;   // flat: the nine-slice centre is stretched
                img.setRGB(x, y, rgb == -1 ? 0 : 0xFF000000 | rgb);
            }
        }
        return img;
    }

    static Color c(int rgb) { return new Color(rgb); }
    static Color c(int rgb, int a) { return new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a); }

    static BufferedImage book() {
        BufferedImage img = new BufferedImage(256 * S, 256 * S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(S, S);
        java.util.Random rnd = new java.util.Random(42);
        // --- leather cover
        Shape cover = new RoundRectangle2D.Double(20, 1, 146, 180, 6, 6);
        g.setPaint(new GradientPaint(20, 1, c(0x5A2418), 166, 181, c(0x2A0F0A)));
        g.fill(cover);
        for (int i = 0; i < 2600; i++) {               // leather grain
            double x = 20 + rnd.nextDouble() * 146, y = 1 + rnd.nextDouble() * 180;
            g.setColor(rnd.nextBoolean() ? c(0x000000, 28) : c(0xA0603A, 22));
            g.fill(new Ellipse2D.Double(x, y, 0.6, 0.6));
        }
        g.setStroke(new BasicStroke(0.8f));
        g.setColor(c(0x1A0805)); g.draw(cover);
        g.setColor(c(0xA88A4A, 150));                   // tooled gold border
        g.draw(new RoundRectangle2D.Double(22.5, 3.5, 141, 175, 4, 4));
        // --- spine cords (left binding)
        g.setPaint(new GradientPaint(20, 0, c(0x2A0F0A), 27, 0, c(0x4A1C12)));
        g.fill(new Rectangle2D.Double(20.5, 2, 6.5, 178));
        for (int y = 14; y < 176; y += 22) {
            g.setPaint(new GradientPaint(0, y, c(0x7A4A2A), 0, y + 3, c(0x3A1A0E)));
            g.fill(new RoundRectangle2D.Double(19.5, y, 8.5, 3, 2, 2));
        }
        // --- parchment page with a slightly irregular (deckled) edge
        Path2D page = new Path2D.Double();
        double x0 = 28, y0 = 6, x1 = 161, y1 = 176;
        page.moveTo(x0, y0);
        for (double x = x0; x < x1; x += 4) page.lineTo(x, y0 + rnd.nextDouble() * 0.9);
        for (double y = y0; y < y1; y += 4) page.lineTo(x1 - rnd.nextDouble() * 0.9, y);
        for (double x = x1; x > x0; x -= 4) page.lineTo(x, y1 - rnd.nextDouble() * 0.9);
        page.closePath();
        g.setPaint(new RadialGradientPaint(new Point2D.Double(95, 92), 105, new float[]{0f, 0.65f, 1f},
                new Color[]{c(0xF1E3BF), c(0xE6D2A4), c(0xC4A673)}));
        g.fill(page);
        Shape oldClip = g.getClip();
        g.setClip(page);
        for (int i = 0; i < 18; i++) {                  // faint stains, kept soft so text stays readable
            double x = x0 + rnd.nextDouble() * (x1 - x0), y = y0 + rnd.nextDouble() * (y1 - y0), r = 4 + rnd.nextDouble() * 12;
            g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[]{0f, 1f},
                    new Color[]{c(0x9A7340, 26), c(0x9A7340, 0)}));
            g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
        }
        for (int i = 0; i < 1800; i++) {                // paper fibres
            double x = x0 + rnd.nextDouble() * (x1 - x0), y = y0 + rnd.nextDouble() * (y1 - y0);
            g.setColor(rnd.nextBoolean() ? c(0x7A5A30, 16) : c(0xFFFFFF, 30));
            g.fill(new Rectangle2D.Double(x, y, 0.5 + rnd.nextDouble(), 0.5));
        }
        g.setPaint(new GradientPaint(28, 0, c(0x6A4A26, 70), 36, 0, c(0x6A4A26, 0)));  // gutter shadow
        g.fill(new Rectangle2D.Double(28, 6, 8, 170));
        g.setClip(oldClip);
        g.setColor(c(0x8A6A3A)); g.setStroke(new BasicStroke(0.6f)); g.draw(page);
        // --- brass corner guards
        corner(g, 20, 1, 1, 1);
        corner(g, 166, 1, -1, 1);
        corner(g, 20, 181, 1, -1);
        corner(g, 166, 181, -1, -1);
        // --- red ribbon bookmark hanging below the book
        Path2D rib = new Path2D.Double();
        rib.moveTo(140, 170); rib.lineTo(146, 170); rib.lineTo(146, 190); rib.lineTo(143, 187); rib.lineTo(140, 190); rib.closePath();
        g.setPaint(new GradientPaint(140, 0, c(0x9E1B1B), 146, 0, c(0x5E0D0D)));
        g.fill(rib);
        g.dispose();
        return img;
    }

    static void corner(Graphics2D g, double x, double y, int dx, int dy) {
        Path2D p = new Path2D.Double();
        p.moveTo(x, y); p.lineTo(x + dx * 14, y); p.lineTo(x, y + dy * 14); p.closePath();
        g.setPaint(new GradientPaint((float) x, (float) y, c(0xE2C27A), (float) (x + dx * 14), (float) (y + dy * 14), c(0x8A6A2A)));
        g.fill(p);
        g.setColor(c(0x4A3510)); g.setStroke(new BasicStroke(0.6f)); g.draw(p);
        g.setColor(c(0xFFF0C0));
        g.fill(new Ellipse2D.Double(x + dx * 3.5 - 0.9, y + dy * 3.5 - 0.9, 1.8, 1.8));
    }

    static BufferedImage arrow(boolean highlighted) {
        BufferedImage img = new BufferedImage(23 * S, 13 * S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(S, S);
        Path2D a = new Path2D.Double();
        a.moveTo(1.5, 4.5); a.lineTo(13, 4.5); a.lineTo(13, 1.2); a.lineTo(21.5, 6.5); a.lineTo(13, 11.8); a.lineTo(13, 8.5); a.lineTo(1.5, 8.5); a.closePath();
        g.setPaint(new GradientPaint(0, 1, c(highlighted ? 0xFFE7A0 : 0xD9B66A), 0, 12, c(highlighted ? 0xC9962E : 0x8A6A2A)));
        g.fill(a);
        g.setColor(c(highlighted ? 0x5A3A0A : 0x3A2608)); g.setStroke(new BasicStroke(0.9f)); g.draw(a);
        g.dispose();
        return img;
    }

    static BufferedImage mirror(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, src.getWidth(), 0, -src.getWidth(), src.getHeight(), null);
        g.dispose();
        return out;
    }
}

/**
 * Open-book spread (two pages) for the Dialog view. 384x226 GUI px at 2x (768x452, 4x2 cells of 192x226 <= 256).
 * The height is the Dialog body's (widget) height: the client clips anything outside it and draws its white focus
 * outline on its edge, so the book fills it exactly and its edge rows are opaque.
 * Medieval: the user's book art (tools/art/spread_medieval.png, resampled to 768x460). Vanilla: drawn here with the same
 * geometry. Paper: left x17..186, right x196..366, y6..216; text columns x37..165 and x217..345 from y18 (19 lines),
 * page numbers / arrows on y189.
 */
class Spread {
    static final int S = 2, W = 384, H = 226;

    static void write(java.nio.file.Path themeDir, boolean medieval) throws java.io.IOException {
        java.nio.file.Path out = themeDir.resolve("assets/bookui/textures/gui/spread.png");
        java.nio.file.Files.createDirectories(out.getParent());
        if (medieval) {
            java.nio.file.Path art = themeDir.getParent().resolveSibling("tools/art/spread_medieval.png");
            BufferedImage img = javax.imageio.ImageIO.read(art.toFile());
            // The Dialog's focus outline (1 GUI px, white) runs along the top and bottom rows of the spread. Where the
            // covers dip at the spine, a flat line of the cover's edge colour closes the gap on those rows only.
            int hh = img.getHeight();
            for (int y = 0; y < 2; y++)
                for (int x = 340; x < 428; x++)
                    if ((img.getRGB(x, y) >>> 24) < 250) img.setRGB(x, y, 0xFF240B02);
            for (int y = hh - 6; y < hh; y++)
                for (int x = 24; x < 744; x++)
                    if ((img.getRGB(x, y) >>> 24) < 250) img.setRGB(x, y, 0xFF240B02);
            javax.imageio.ImageIO.write(img, "png", out.toFile());
            return;
        }
        javax.imageio.ImageIO.write(draw(medieval), "png", out.toFile());
    }

    static Color c(int rgb) { return new Color(rgb); }
    static Color c(int rgb, int a) { return new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a); }

    /**
     * Geometry (1x): cover 0..352 x 0..184 (the Dialog focus outline, x12..340 y4..174, is hidden under it);
     * left page 12..175, right page 177..340, y 6..178; text columns x26..154 and x192..320 from y17
     * (16 lines of 128 px: the Dialog edition); small page numbers on y161..170.
     */
    static int blend(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    static BufferedImage draw(boolean medieval) {
        BufferedImage img = new BufferedImage(W * S, H * S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(S, S);
        java.util.Random rnd = new java.util.Random(7);
        Shape cover = new RoundRectangle2D.Double(0, 0, W, H, 6, 6);
        if (medieval) {
            g.setPaint(new GradientPaint(0, 0, c(0x5A2418), W, H, c(0x2A0F0A)));
            g.fill(cover);
            for (int i = 0; i < 5000; i++) {
                double x = rnd.nextDouble() * W, y = rnd.nextDouble() * H;
                g.setColor(rnd.nextBoolean() ? c(0x000000, 28) : c(0xA0603A, 22));
                g.fill(new Ellipse2D.Double(x, y, 0.6, 0.6));
            }
            g.setColor(c(0xA88A4A, 150));
            g.setStroke(new BasicStroke(0.8f));
            g.draw(new RoundRectangle2D.Double(2.5, 2.5, W - 5, H - 5, 4, 4));
        } else {
            g.setColor(c(0x6B4423));
            g.fill(cover);
            g.setColor(c(0x3E2410)); g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Double(0.5, 0.5, W - 1, H - 1, 6, 6));
            g.setColor(c(0x8A5A30));
            g.draw(new RoundRectangle2D.Double(2, 2, W - 4, H - 4, 4, 4));
        }
        page(g, rnd, 17, 186, medieval, true);
        page(g, rnd, 196, 366, medieval, false);
        // gutter: dark fold between both pages
        g.setPaint(new GradientPaint(184, 0, c(0x3A2410, 0), 191, 0, c(0x3A2410, medieval ? 150 : 110)));
        g.fill(new Rectangle2D.Double(184, 6, 7, 206));
        g.setPaint(new GradientPaint(191, 0, c(0x3A2410, medieval ? 150 : 110), 198, 0, c(0x3A2410, 0)));
        g.fill(new Rectangle2D.Double(191, 6, 7, 206));
        if (medieval) {
            MedievalTheme.corner(g, 0, 0, 1, 1);
            MedievalTheme.corner(g, W, 0, -1, 1);
            MedievalTheme.corner(g, 0, H, 1, -1);
            MedievalTheme.corner(g, W, H, -1, -1);
            Path2D rib = new Path2D.Double();      // ribbon bookmark peeking out under the right page
            rib.moveTo(150, 170); rib.lineTo(156, 170); rib.lineTo(156, 183); rib.lineTo(153, 179); rib.lineTo(150, 183); rib.closePath();
            g.setPaint(new GradientPaint(150, 0, c(0x9E1B1B), 156, 0, c(0x5E0D0D)));
            g.fill(rib);
        }
        g.dispose();
        return img;
    }

    static void page(Graphics2D g, java.util.Random rnd, double x0, double x1, boolean medieval, boolean left) {
        double y0 = 6, y1 = 212;
        Path2D page = new Path2D.Double();
        if (medieval) {
            page.moveTo(x0, y0);
            for (double x = x0; x < x1; x += 4) page.lineTo(x, y0 + rnd.nextDouble() * 0.9);
            for (double y = y0; y < y1; y += 4) page.lineTo(x1 - (left ? 0 : rnd.nextDouble() * 0.9), y);
            for (double x = x1; x > x0; x -= 4) page.lineTo(x, y1 - rnd.nextDouble() * 0.9);
            for (double y = y1; y > y0; y -= 4) page.lineTo(x0 + (left ? rnd.nextDouble() * 0.9 : 0), y);
            page.closePath();
            g.setPaint(new RadialGradientPaint(new Point2D.Double((x0 + x1) / 2, 109), 130, new float[]{0f, 0.65f, 1f},
                    new Color[]{c(0xF1E3BF), c(0xE6D2A4), c(0xC4A673)}));
        } else {
            page.append(new Rectangle2D.Double(x0, y0, x1 - x0, y1 - y0), false);
            g.setPaint(new GradientPaint((float) (left ? x0 : x1), 0, c(0xE8DCC0), (float) ((x0 + x1) / 2), 0, c(0xF6EFDD)));
        }
        g.fill(page);
        Shape clip = g.getClip();
        g.setClip(page);
        if (medieval) {
            for (int i = 0; i < 12; i++) {
                double x = x0 + rnd.nextDouble() * (x1 - x0), y = y0 + rnd.nextDouble() * (y1 - y0), r = 4 + rnd.nextDouble() * 12;
                g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[]{0f, 1f},
                        new Color[]{c(0x9A7340, 24), c(0x9A7340, 0)}));
                g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
            }
            for (int i = 0; i < 1500; i++) {
                double x = x0 + rnd.nextDouble() * (x1 - x0), y = y0 + rnd.nextDouble() * (y1 - y0);
                g.setColor(rnd.nextBoolean() ? c(0x7A5A30, 16) : c(0xFFFFFF, 30));
                g.fill(new Rectangle2D.Double(x, y, 0.5 + rnd.nextDouble(), 0.5));
            }
        }
        g.setClip(clip);
        g.setStroke(new BasicStroke(0.6f));
        g.setColor(medieval ? c(0x8A6A3A) : c(0xBFAE8A));
        g.draw(page);
    }
}
