package dev.bookui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Blocks as the inventory shows them: the item's own model (items/*.json, models/*.json), its GUI turn and the light of
 * the game's inventory, drawn at 96 px. The editor's copy is Inv (editor/parts/assets.js): same rules, same numbers.
 * Used by {@link DynamicAssets}, under its lock.
 */
final class InventoryIcons {

    static final int N = 96;
    static final String ID = "minecraft:inventory/";

    private record Dir(String name, double x, double y, double z) {
    }

    private static final List<Dir> DIRS = List.of(new Dir("down", 0, -1, 0), new Dir("up", 0, 1, 0), new Dir("north", 0, 0, -1),
            new Dir("south", 0, 0, 1), new Dir("west", -1, 0, 0), new Dir("east", 1, 0, 0));
    private static final Map<String, Integer> DYES = Map.ofEntries(Map.entry("white", 0xF9FFFE), Map.entry("orange", 0xF9801D),
            Map.entry("magenta", 0xC74EBD), Map.entry("light_blue", 0x3AB3DA), Map.entry("yellow", 0xFED83D), Map.entry("lime", 0x80C71F),
            Map.entry("pink", 0xF38BAA), Map.entry("gray", 0x474F52), Map.entry("light_gray", 0x9D9D97), Map.entry("cyan", 0x169C9C),
            Map.entry("purple", 0x8932B8), Map.entry("blue", 0x3C44AA), Map.entry("brown", 0x835432), Map.entry("green", 0x5E7C16),
            Map.entry("red", 0xB02E26), Map.entry("black", 0x1D1D21));
    private static final Map<String, String[]> HEADS = Map.of("skeleton", new String[]{"head", "skeleton/skeleton"},
            "wither_skeleton", new String[]{"head", "skeleton/wither_skeleton"}, "creeper", new String[]{"head", "creeper/creeper"},
            "zombie", new String[]{"head_humanoid", "zombie/zombie"}, "player", new String[]{"head_humanoid", "player/wide/steve"},
            "piglin", new String[]{"head_piglin", "piglin/piglin"}, "dragon", new String[]{"head_dragon", "enderdragon/dragon"});

    private record Box(double[] n, String face) {
    }

    /** entitymodels.txt: the boxes of the blocks the game draws as entities. */
    private static final Map<String, List<Box>> BOXES = new HashMap<>();

    static {
        try (var in = InventoryIcons.class.getResourceAsStream("/entitymodels.txt")) {
            if (in != null) for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] t = l.trim().split("\\s+");
                double[] n = new double[18];
                for (int i = 0; i < 18; i++) n[i] = Double.parseDouble(t[i + 1]);
                BOXES.computeIfAbsent(t[0], k -> new ArrayList<>()).add(new Box(n, t.length > 19 ? t[19] : null));
            }
        } catch (java.io.IOException ignored) {
        }
    }

    private record Layer(JsonObject d, double[] m, boolean moved, boolean special, Model model) {
    }

    /** A model with what it inherits. */
    private static final class Model {
        final Map<String, JsonElement> textures = new HashMap<>();
        JsonArray elements;
        JsonObject gui;
        String light;
        boolean flat;
    }

    private record Skin(String boxes, String texture, int color) {
    }

    private record Face(double[][] v, double[][] uv, double[] n, String tex, int tint) {
    }

    private record Quad(double[][] v, double[][] uv, String tex, int tint, double light) {
    }

    private record Hit(long z, int order, double r, double g, double b, double a) {
    }

    private static final Map<String, List<Layer>> PARTS = new HashMap<>();
    private static final Map<String, JsonObject> JSON = new HashMap<>();
    private static final Map<String, int[]> SEQS = new HashMap<>();

    private InventoryIcons() {
    }

    static void clear() {
        PARTS.clear();
        JSON.clear();
        SEQS.clear();
    }

    // ------------------------------------------------------------------ 3 x 4 matrices, by rows

    private static double[] mul(double[]... ms) {
        double[] a = ms[0];
        for (int k = 1; k < ms.length; k++) {
            double[] b = ms[k], r = new double[12];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 4; j++)
                r[i * 4 + j] = a[i * 4] * b[j] + a[i * 4 + 1] * b[4 + j] + a[i * 4 + 2] * b[8 + j] + (j == 3 ? a[i * 4 + 3] : 0);
            a = r;
        }
        return a;
    }

    private static double[] at(double[] m, double... p) {
        double[] r = dir(m, p);
        for (int i = 0; i < 3; i++) r[i] += m[i * 4 + 3];
        return r;
    }

    private static double[] dir(double[] m, double... p) {
        double[] r = new double[3];
        for (int i = 0; i < 3; i++) r[i] = m[i * 4] * p[0] + m[i * 4 + 1] * p[1] + m[i * 4 + 2] * p[2];
        return r;
    }

    private static double[] move(double x, double y, double z) {
        return new double[]{1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z};
    }

    private static double[] scale(double x, double y, double z) {
        return new double[]{x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0};
    }

    private static double[] rot(char axis, double rad) {
        double c = Math.cos(rad), s = Math.sin(rad);
        return axis == 'x' ? new double[]{1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0}
                : axis == 'y' ? new double[]{c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0} : new double[]{c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0};
    }

    private static double[] quat(double[] q) {
        double x = q[0], y = q[1], z = q[2], w = q[3];
        return new double[]{1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w), 0, 2 * (x * y + z * w), 1 - 2 * (x * x + z * z),
                2 * (y * z - x * w), 0, 2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y), 0};
    }

    private static double[] numbers(JsonObject o, String key, double... def) {
        if (o == null || !o.has(key)) return def;
        JsonArray a = o.getAsJsonArray(key);
        double[] r = new double[a.size()];
        for (int i = 0; i < r.length; i++) r[i] = a.get(i).getAsDouble();
        return r;
    }

    private static double[] transformation(JsonObject o) {
        double[] t = numbers(o, "translation", 0, 0, 0), s = numbers(o, "scale", 1, 1, 1);
        return mul(move(t[0], t[1], t[2]), quat(numbers(o, "left_rotation", 0, 0, 0, 1)), scale(s[0], s[1], s[2]),
                quat(numbers(o, "right_rotation", 0, 0, 0, 1)));
    }

    // ------------------------------------------------------------------ what the inventory shows of an item

    private static String text(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString().replaceFirst("^minecraft:", "") : "";
    }

    private static JsonObject json(String path) {
        if (JSON.containsKey(path)) return JSON.get(path);
        JsonObject o = null;
        byte[] b = DynamicAssets.bytes("assets/minecraft/" + path + ".json");
        if (b != null) try {
            o = JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException ignored) {
            // an unreadable model: the plain texture is used
        }
        JSON.put(path, o);
        return o;
    }

    private static void layers(JsonObject d, double[] m, boolean moved, List<Layer> out) {
        if (d == null) return;
        if (d.has("transformation") && d.get("transformation").isJsonObject()) {
            m = mul(m, transformation(d.getAsJsonObject("transformation")));
            moved = true;
        }
        switch (text(d, "type")) {
            case "model" -> out.add(new Layer(d, m, moved, false, model(text(d, "model"))));
            case "special" -> out.add(new Layer(d, m, moved, true, model(text(d, "base"))));
            case "composite" -> {
                for (JsonElement x : d.getAsJsonArray("models")) layers(x.getAsJsonObject(), m, moved, out);
            }
            case "condition" -> layers(d.getAsJsonObject("on_false"), m, moved, out);
            case "range_dispatch" -> {
                JsonArray e = d.getAsJsonArray("entries");
                layers(d.has("fallback") ? d.getAsJsonObject("fallback") : e == null || e.isEmpty() ? null
                        : e.get(0).getAsJsonObject().getAsJsonObject("model"), m, moved, out);
            }
            case "select" -> {
                JsonObject pick = d.getAsJsonObject("fallback");
                if (text(d, "property").equals("display_context")) for (JsonElement c : d.getAsJsonArray("cases")) {
                    JsonElement when = c.getAsJsonObject().get("when");
                    boolean gui = false;
                    if (when.isJsonArray()) for (JsonElement w : when.getAsJsonArray()) gui |= w.getAsString().equals("gui");
                    else gui = when.getAsString().equals("gui");
                    if (gui) {
                        pick = c.getAsJsonObject().getAsJsonObject("model");
                        break;
                    }
                }
                layers(pick, m, moved, out);
            }
            default -> {
            }
        }
    }

    private static Model model(String id) {
        Model r = new Model();
        for (int n = 0; !id.isEmpty() && n < 32; n++) {
            if (id.equals("builtin/generated")) {
                r.flat = r.elements == null;
                break;
            }
            JsonObject j = json("models/" + id);
            if (j == null) break;
            if (j.has("textures")) j.getAsJsonObject("textures").entrySet().forEach(e -> r.textures.putIfAbsent(e.getKey(), e.getValue()));
            if (r.elements == null && j.has("elements")) r.elements = j.getAsJsonArray("elements");
            if (r.gui == null && j.has("display")) r.gui = j.getAsJsonObject("display").getAsJsonObject("gui");
            if (r.light == null && j.has("gui_light")) r.light = text(j, "gui_light");
            id = text(j, "parent");
        }
        return r;
    }

    private static List<Layer> layersOf(String name) {
        List<Layer> out = new ArrayList<>();
        JsonObject it = name.matches("[a-z0-9_]+") ? json("items/" + name) : null;
        if (it != null) try {
            layers(it.getAsJsonObject("model"), move(0, 0, 0), false, out);
        } catch (RuntimeException e) {
            out.clear();                                       // a format this version does not know
        }
        return out;
    }

    /** The 3D parts of an item, or null when the inventory shows a plain picture. */
    private static List<Layer> parts(String name) {
        if (PARTS.containsKey(name)) return PARTS.get(name);
        List<Layer> ls = layersOf(name);
        boolean solid = !ls.isEmpty();
        for (Layer l : ls) solid &= l.special() ? special(l.d().getAsJsonObject("model")) != null : l.model().elements != null || dyed(l);
        PARTS.put(name, solid ? ls : null);
        return PARTS.get(name);
    }

    /** A plain picture the game colours: tall grass, ferns, vines... */
    private static boolean dyed(Layer l) {
        if (l.model().flat && l.d().has("tints")) for (JsonElement t : l.d().getAsJsonArray("tints")) {
            if (text(t.getAsJsonObject(), "type").matches("grass|constant")) return true;
        }
        return false;
    }

    private static List<String> sheets(Layer l) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 5; i++) if (l.model().textures.containsKey("layer" + i)) out.add(tex(l.model(), "#layer" + i));
        return out;
    }

    static boolean has(String name) {
        return !name.contains("/") && parts(name) != null;
    }

    /** The texture of an item whose picture is another file ("glass_pane" -> block/glass), or null. */
    static String flat(String name) {
        List<Layer> l = layersOf(name);
        if (l.size() != 1 || l.get(0).special() || l.get(0).d().has("tints")) return null;
        Model m = l.get(0).model();
        return m.flat && m.textures.containsKey("layer0") && !m.textures.containsKey("layer1") ? tex(m, "#layer0") : null;
    }

    private static String tex(Model m, String ref) {
        for (int n = 0; n < 16 && ref != null; n++) {
            if (!ref.startsWith("#")) return ref.contains(":") ? ref : "minecraft:" + ref;
            JsonElement e = m.textures.get(ref.substring(1));
            ref = e == null ? null : e.isJsonObject() ? e.getAsJsonObject().get("sprite").getAsString() : e.getAsString();
        }
        return null;
    }

    /** Boxes and textures of a block drawn as an entity, or null. */
    private static List<Skin> special(JsonObject d) {
        String t = "minecraft:entity/", kind = text(d, "type"), name = text(d, "texture");
        return switch (kind) {
            case "chest" -> List.of(new Skin("chest", t + "chest/" + name, -1));
            case "shulker_box" -> List.of(new Skin("shulker_box", t + "shulker/" + name, -1));
            case "conduit" -> List.of(new Skin("conduit", t + "conduit/base", -1));
            case "player_head", "head" -> {
                String[] h = HEADS.get(kind.equals("head") ? text(d, "kind") : "player");
                yield h == null ? null : List.of(new Skin(h[0], t + h[1], -1));
            }
            case "decorated_pot" -> List.of(new Skin("pot_base", t + "decorated_pot/decorated_pot_base", -1),
                    new Skin("pot_side", t + "decorated_pot/decorated_pot_side", -1));
            case "banner" -> List.of(new Skin("banner", t + "banner/banner_base", -1), new Skin("banner_flag", t + "banner/banner_base", -1),
                    new Skin("banner_flag", t + "banner/base", DYES.getOrDefault(text(d, "color"), -1)));
            case "shield" -> List.of(new Skin("shield", t + "shield/shield_base_nopattern", -1));
            case "copper_golem_statue" -> List.of(new Skin("copper_golem_statue",
                    "minecraft:" + name.replaceFirst("^textures/", "").replaceFirst("\\.png$", ""), -1));
            default -> null;
        };
    }

    private static Set<String> textures(String name) {
        Set<String> out = new LinkedHashSet<>();
        for (Layer l : parts(name)) {
            if (l.special()) {
                special(l.d().getAsJsonObject("model")).forEach(s -> out.add(s.texture()));
                continue;
            }
            if (l.model().elements == null) {
                out.addAll(sheets(l));
                continue;
            }
            for (JsonElement e : l.model().elements) {
                JsonObject f = e.getAsJsonObject().getAsJsonObject("faces");
                if (f != null) for (var x : f.entrySet()) {
                    String t = tex(l.model(), "#" + x.getValue().getAsJsonObject().get("texture").getAsString().replace("#", ""));
                    if (t != null) out.add(t);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ drawing

    private static List<Face> faces(Layer l) {
        List<Face> out = new ArrayList<>();
        if (l.special()) {
            JsonObject d = l.d().getAsJsonObject("model");
            double[] m = l.moved() ? l.m() : mul(l.m(), old(text(d, "type")));
            for (Skin s : special(d)) for (Box b : BOXES.getOrDefault(s.boxes(), List.of())) box(b, m, s, out);
            return out;
        }
        List<Integer> tints = new ArrayList<>();
        if (l.d().has("tints")) for (JsonElement t : l.d().getAsJsonArray("tints")) tints.add(tint(t.getAsJsonObject()));
        if (l.model().elements == null) {
            List<String> sheets = sheets(l);
            for (int i = 0; i < sheets.size(); i++) {
                double[][] v = {{0, 1, 0.5}, {0, 0, 0.5}, {1, 0, 0.5}, {1, 1, 0.5}};
                for (int j = 0; j < 4; j++) v[j] = at(l.m(), v[j]);
                out.add(new Face(v, new double[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}}, dir(l.m(), 0, 0, 1), sheets.get(i), i < tints.size() ? tints.get(i) : -1));
            }
            return out;
        }
        for (JsonElement el : l.model().elements) {
            JsonObject e = el.getAsJsonObject(), fs = e.getAsJsonObject("faces");
            if (fs == null) continue;
            double[] a = numbers(e, "from"), b = numbers(e, "to"), turn = null;
            double x0 = a[0], y0 = a[1], z0 = a[2], x1 = b[0], y1 = b[1], z1 = b[2];
            if (e.has("rotation") && e.getAsJsonObject("rotation").has("axis")) {
                JsonObject r = e.getAsJsonObject("rotation");
                double rad = r.get("angle").getAsDouble() * Math.PI / 180, o[] = numbers(r, "origin", 8, 8, 8);
                double k = r.has("rescale") && r.get("rescale").getAsBoolean() ? 1 / Math.max(Math.abs(Math.cos(rad)), Math.abs(Math.sin(rad))) : 1;
                char axis = r.get("axis").getAsString().charAt(0);
                turn = mul(move(o[0], o[1], o[2]), rot(axis, rad), scale(axis == 'x' ? 1 : k, axis == 'y' ? 1 : k, axis == 'z' ? 1 : k),
                        move(-o[0], -o[1], -o[2]));
            }
            for (Dir side : DIRS) {
                if (!fs.has(side.name())) continue;
                JsonObject f = fs.getAsJsonObject(side.name());
                String tex = tex(l.model(), "#" + f.get("texture").getAsString().replace("#", ""));
                if (tex == null) continue;
                double[][] v;
                double[] u;
                switch (side.name()) {
                    case "down" -> {
                        v = new double[][]{{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
                        u = new double[]{x0, 16 - z1, x1, 16 - z0};
                    }
                    case "up" -> {
                        v = new double[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
                        u = new double[]{x0, z0, x1, z1};
                    }
                    case "north" -> {
                        v = new double[][]{{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}};
                        u = new double[]{16 - x1, 16 - y1, 16 - x0, 16 - y0};
                    }
                    case "south" -> {
                        v = new double[][]{{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}};
                        u = new double[]{x0, 16 - y1, x1, 16 - y0};
                    }
                    case "west" -> {
                        v = new double[][]{{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}};
                        u = new double[]{z0, 16 - y1, z1, 16 - y0};
                    }
                    default -> {
                        v = new double[][]{{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}};
                        u = new double[]{16 - z1, 16 - y1, 16 - z0, 16 - y0};
                    }
                }
                u = numbers(f, "uv", u);
                int q = f.has("rotation") ? f.get("rotation").getAsInt() / 90 : 0;
                double[][] uv = new double[4][];
                for (int i = 0; i < 4; i++) {
                    if (turn != null) v[i] = at(turn, v[i]);
                    for (int c = 0; c < 3; c++) v[i][c] /= 16;
                    int j = (i + q) % 4;
                    uv[i] = new double[]{u[j < 2 ? 0 : 2] / 16, u[j == 0 || j == 3 ? 1 : 3] / 16};
                }
                // the light sees the side each face looks at most, like the game
                double[] g = cross(v);
                Dir near = null;
                double top = 0;
                for (Dir d : DIRS) {
                    double k = g[0] * d.x() + g[1] * d.y() + g[2] * d.z();
                    if (k > top + 1e-9) {
                        top = k;
                        near = d;
                    }
                }
                if (near == null) near = side;
                for (Dir d : DIRS) if (d.name().equals(text(e, "shade_direction_override"))) near = d;
                for (int i = 0; i < 4; i++) v[i] = at(l.m(), v[i]);
                int ti = f.has("tintindex") ? f.get("tintindex").getAsInt() : -1;
                out.add(new Face(v, uv, dir(l.m(), near.x(), near.y(), near.z()), tex, ti >= 0 && ti < tints.size() ? tints.get(ti) : -1));
            }
        }
        return out;
    }

    private static double[] cross(double[][] v) {
        double[] a = new double[3], b = new double[3];
        for (int i = 0; i < 3; i++) {
            a[i] = v[1][i] - v[0][i];
            b[i] = v[2][i] - v[0][i];
        }
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    /** Placement of the entity blocks in the versions whose files do not say it. */
    private static double[] old(String kind) {
        return switch (kind) {
            case "head", "player_head" -> mul(move(0.5, 0, 0.5), scale(1, -1, -1));
            case "shulker_box" -> mul(move(0.5, 1.4995, 0.5), scale(0.9995, -0.9995, -0.9995));
            case "conduit" -> move(0.5, 0.5, 0.5);
            case "banner" -> mul(move(0.5, 0, 0.5), scale(2 / 3.0, -2 / 3.0, -2 / 3.0));
            case "shield" -> scale(1, -1, -1);
            case "copper_golem_statue" -> mul(move(0.5, 1.5, 0.5), scale(1, -1, -1));
            default -> move(0, 0, 0);
        };
    }

    private static void box(Box b, double[] m, Skin s, List<Face> out) {
        double[] n = b.n();
        double tw = n[0], th = n[1], u = n[2], v = n[3], w = n[7], h = n[8], d = n[9], g = n[10], r = Math.PI / 180, k = n[17];
        m = mul(m, scale(1 / 16.0, 1 / 16.0, 1 / 16.0), move(n[11], n[12], n[13]), rot('z', n[16] * r), rot('y', n[15] * r), rot('x', n[14] * r),
                scale(k, k, k));
        double x0 = n[4] - g, y0 = n[5] - g, z0 = n[6] - g, x1 = n[4] + w + g, y1 = n[5] + h + g, z1 = n[6] + d + g;
        double[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] ix = {{5, 4, 0, 1}, {2, 3, 7, 6}, {1, 0, 3, 2}, {4, 5, 6, 7}, {0, 4, 7, 3}, {5, 1, 2, 6}};              // in the order of DIRS
        double[][] uv = {{u + d, v, u + d + w, v + d}, {u + d + w, v + d, u + d + w + w, v}, {u + d, v + d, u + d + w, v + d + h},
                {u + d + w + d, v + d, u + d + w + d + w, v + d + h}, {u, v + d, u + d, v + d + h}, {u + d + w, v + d, u + d + w + d, v + d + h}};
        for (int i = 0; i < 6; i++) {
            Dir side = DIRS.get(i);
            if (b.face() != null && !b.face().equals(side.name())) continue;
            double[][] q = new double[4][];
            for (int j = 0; j < 4; j++) q[j] = at(m, c[ix[i][j]]);
            double u0 = uv[i][0] / tw, v0 = uv[i][1] / th, u1 = uv[i][2] / tw, v1 = uv[i][3] / th;
            out.add(new Face(q, new double[][]{{u1, v0}, {u0, v0}, {u0, v1}, {u1, v1}}, dir(m, side.x(), side.y(), side.z()), s.texture(), s.color()));
        }
    }

    private static int tint(JsonObject t) {
        if (text(t, "type").equals("grass")) {
            BufferedImage g = DynamicAssets.image("minecraft:colormap/grass");
            if (g == null) return -1;
            double heat = t.get("temperature").getAsDouble(), rain = t.get("downfall").getAsDouble();
            return g.getRGB((int) ((1 - heat) * 255), (int) ((1 - rain * heat) * 255)) & 0xFFFFFF;
        }
        JsonElement c = t.get(text(t, "type").equals("constant") ? "value" : "default");
        return c != null && c.isJsonPrimitive() && c.getAsJsonPrimitive().isNumber() ? c.getAsInt() & 0xFFFFFF : -1;
    }

    /** Frame of every tick when the block moves (magma, prismarine...), or null. Known once drawn. */
    static int[] seq(String name) {
        return SEQS.get(name);
    }

    /** The picture: one frame of N x N under another, or null. */
    static BufferedImage draw(String name) {
        try {
            return render(name);
        } catch (RuntimeException e) {
            return null;                                       // a model this version writes in another way
        }
    }

    private static BufferedImage render(String name) {
        Map<String, BufferedImage> images = new LinkedHashMap<>();
        Map<String, DynamicAssets.Cell> cells = new HashMap<>();
        int[] seq = null;
        for (String id : textures(name)) {
            BufferedImage t = DynamicAssets.image(id);
            if (t == null) continue;
            images.put(id, t);
            cells.put(id, DynamicAssets.cell(id, t));
            if (seq == null) seq = cells.get(id).seq();
        }
        int frames = 1;
        if (seq != null) for (int f : seq) frames = Math.max(frames, f + 1);
        double[] flat = mul(rot('y', -0.3926991), rot('x', 2.3561945)), solid = mul(rot('y', 1.0821041), rot('x', 3.2375858), flat);
        double len = Math.sqrt(1.53);
        List<Quad> quads = new ArrayList<>();
        for (Layer l : parts(name)) {
            boolean front = "front".equals(l.model().light);
            double[] t = numbers(l.model().gui, "translation", 0, 0, 0), r = numbers(l.model().gui, "rotation", 0, 0, 0),
                    s = numbers(l.model().gui, "scale", 1, 1, 1), look = front ? flat : solid;
            double rad = Math.PI / 180;
            double[] pose = mul(move(t[0] / 16, t[1] / 16, t[2] / 16), rot('x', r[0] * rad), rot('y', r[1] * rad), rot('z', r[2] * rad),
                    scale(s[0], s[1], s[2]), move(-0.5, -0.5, -0.5));
            double[][] lights = {dir(look, 0.2 / len, 1 / len, -0.7 / len), dir(look, -0.2 / len, 1 / len, 0.7 / len)};
            for (Face f : faces(l)) {
                double[][] v = new double[4][];
                for (int i = 0; i < 4; i++) v[i] = at(pose, f.v()[i]);
                if (!images.containsKey(f.tex()) || cross(v)[2] <= 1e-7) continue;                   // it looks away
                double[] n = dir(pose, f.n());
                double nl = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]), sum = 0;
                // the game draws the inventory upside down and only turns the light of the "side" models with it
                for (double[] d : lights) sum += Math.max(0, (d[0] * n[0] + (front ? -1 : 1) * d[1] * n[1] + d[2] * n[2]) / nl);
                quads.add(new Quad(v, f.uv(), f.tex(), f.tint(), Math.min(1, sum * 0.6 + 0.4)));
            }
        }
        BufferedImage out = new BufferedImage(N, N * frames, BufferedImage.TYPE_INT_ARGB);
        for (int fr = 0; fr < frames; fr++) {
            Map<Integer, List<Hit>> px = new HashMap<>();
            for (int order = 0; order < quads.size(); order++) trace(quads.get(order), order, fr, images, cells, px);
            for (var e : px.entrySet()) {
                List<Hit> hits = e.getValue();
                hits.sort(Comparator.comparingLong(Hit::z).thenComparingInt(Hit::order));             // far to near
                double r = 0, g = 0, b = 0, a = 0;
                for (Hit h : hits) {
                    double k = 1 - h.a();
                    r = h.r() * h.a() + r * k;
                    g = h.g() * h.a() + g * k;
                    b = h.b() * h.a() + b * k;
                    a = h.a() + a * k;
                }
                int p = e.getKey();
                out.setRGB(p % N, fr * N + p / N, (int) Math.floor(a * 255 + 0.5) << 24 | (int) Math.floor(r / a + 0.5) << 16
                        | (int) Math.floor(g / a + 0.5) << 8 | (int) Math.floor(b / a + 0.5));
            }
        }
        SEQS.put(name, seq);
        return out;
    }

    private static void trace(Quad q, int order, int fr, Map<String, BufferedImage> images, Map<String, DynamicAssets.Cell> cells, Map<Integer, List<Hit>> px) {
        double[][] p = new double[4][];
        for (int i = 0; i < 4; i++) p[i] = new double[]{(0.5 + q.v()[i][0]) * N, (0.5 - q.v()[i][1]) * N, q.v()[i][2]};
        double[] a = p[0], e = {p[1][0] - a[0], p[1][1] - a[1], p[1][2] - a[2]}, g = {p[3][0] - a[0], p[3][1] - a[1], p[3][2] - a[2]};
        double det = e[0] * g[1] - e[1] * g[0];
        if (Math.abs(det) < 1e-9) return;
        double lx = Double.MAX_VALUE, ly = Double.MAX_VALUE, hx = -Double.MAX_VALUE, hy = -Double.MAX_VALUE;
        for (double[] c : p) {
            lx = Math.min(lx, c[0]);
            ly = Math.min(ly, c[1]);
            hx = Math.max(hx, c[0]);
            hy = Math.max(hy, c[1]);
        }
        BufferedImage t = images.get(q.tex());
        DynamicAssets.Cell c = cells.get(q.tex());
        int f = c.seq() != null ? fr % (c.cols() * c.rows()) : 0, ox = f % c.cols() * c.w(), oy = f / c.cols() * c.h();
        double tr = q.tint() < 0 ? 1 : (q.tint() >> 16 & 255) / 255.0, tg = q.tint() < 0 ? 1 : (q.tint() >> 8 & 255) / 255.0,
                tb = q.tint() < 0 ? 1 : (q.tint() & 255) / 255.0;
        double[][] uv = q.uv();
        for (int y = Math.max(0, (int) Math.floor(ly)); y < Math.min(N, Math.ceil(hy)); y++) {
            for (int x = Math.max(0, (int) Math.floor(lx)); x < Math.min(N, Math.ceil(hx)); x++) {
                double dx = x + 0.5 - a[0], dy = y + 0.5 - a[1], s = (dx * g[1] - dy * g[0]) / det, r = (e[0] * dy - e[1] * dx) / det;
                if (s < -1e-7 || r < -1e-7 || s > 1 + 1e-7 || r > 1 + 1e-7) continue;
                double u = uv[0][0] + s * (uv[1][0] - uv[0][0]) + r * (uv[3][0] - uv[0][0]), v = uv[0][1] + s * (uv[1][1] - uv[0][1]) + r * (uv[3][1] - uv[0][1]);
                int tx = Math.max(0, Math.min(c.w() - 1, (int) Math.floor(u * c.w()))), ty = Math.max(0, Math.min(c.h() - 1, (int) Math.floor(v * c.h())));
                int rgb = t.getRGB(ox + tx, oy + ty);
                if ((rgb >>> 24) < 26) continue;
                px.computeIfAbsent(y * N + x, k -> new ArrayList<>(2)).add(new Hit((long) Math.floor((a[2] + s * e[2] + r * g[2]) * 1e5 + 0.5), order,
                        (rgb >> 16 & 255) * tr * q.light(), (rgb >> 8 & 255) * tg * q.light(), (rgb & 255) * tb * q.light(), (rgb >>> 24) / 255.0));
            }
        }
    }
}
