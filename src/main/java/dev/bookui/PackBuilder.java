package dev.bookui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * The resource pack of the loaded books: only the glyphs their pages draw, and only the textures of those glyphs.
 * {@link #use} walks every page (all editions and variable states); {@link #build} takes the base pack of the jar plus
 * what {@link DynamicAssets} generated and leaves out the rest. The theme (book screen, arrows...) is always kept.
 *
 * <p>Game textures: when the players' version has exactly the same file, the font points at it and nothing is copied;
 * otherwise (a newer object, a texture Mojang moved, or an unknown version) that one texture goes in the pack.
 */
public final class PackBuilder {

    /** Fonts taken whole when used: their characters change with the frame, the width or the value drawn. */
    private static final Pattern WHOLE = Pattern.compile("(space|dialog|box|count_.*|skin_.*|model_.*|glint.*)");
    private static final Set<String> ALWAYS = Set.of("space", "dialog");

    private final Map<String, Set<Integer>> used = new HashMap<>();
    private final Set<String> whole = new HashSet<>(ALWAYS);
    /** Content of every font texture already in the pack -> its name: an equal one is not written again. */
    private final Map<java.nio.ByteBuffer, String> stored = new HashMap<>();
    private boolean atlasSprite;
    private int maxFormat;

    /** Registers what a page draws: every character of every bookui font, tooltips included. */
    public void use(Component c) {
        walk(c, null);
    }

    /** A font that must be complete (pages whose content is only known while the player uses them). */
    public void useWhole(String font) {
        whole.add(font);
    }

    public void useAtlasSprite() {
        atlasSprite = true;
    }

    public void supports(int resourceFormat) {
        maxFormat = Math.max(maxFormat, resourceFormat);
    }

    private void walk(Component c, Key inherited) {
        Key font = c.style().font() != null ? c.style().font() : inherited;
        if (font != null && font.namespace().equals("bookui") && c instanceof TextComponent t && !t.content().isEmpty()) {
            Set<Integer> set = used.computeIfAbsent(font.value(), k -> new HashSet<>());
            t.content().codePoints().forEach(set::add);
        }
        HoverEvent<?> h = c.style().hoverEvent();
        if (h != null && h.value() instanceof Component tip) walk(tip, null);
        for (Component k : c.children()) walk(k, font);
    }

    /** path in the pack -> bytes. */
    public Map<String, byte[]> build(Path base, Map<String, byte[]> generated, Logger log) throws IOException {
        Map<String, byte[]> out = new TreeMap<>();
        stored.clear();
        try (ZipFile zip = new ZipFile(base.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                var e = en.nextElement();
                String n = e.getName();
                boolean keep = n.startsWith("assets/minecraft/") || n.startsWith("assets/bookui/textures/gui/") || n.equals("pack.png")
                        || atlasSprite && n.startsWith("assets/bookui/textures/block/");
                if (!e.isDirectory() && keep) out.put(n, read(zip, n));
            }
            out.put("pack.mcmeta", meta(read(zip, "pack.mcmeta")));
            Set<String> fonts = new HashSet<>(used.keySet());
            fonts.addAll(whole);
            for (String f : fonts) {
                String path = "assets/bookui/font/" + f + ".json";
                byte[] json = generated.containsKey(path) ? generated.get(path) : read(zip, path);
                if (json == null) continue;
                boolean all = whole.contains(f) || WHOLE.matcher(f).matches();
                Set<Integer> chars = used.getOrDefault(f, Set.of());
                JsonObject root = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonArray kept = new JsonArray();
                for (JsonElement el : root.getAsJsonArray("providers")) {
                    JsonObject p = el.getAsJsonObject();
                    if ("bitmap".equals(p.get("type").getAsString())) {
                        if (!all && !draws(p, chars)) continue;
                        texture(p, zip, generated, out, log);
                    }
                    kept.add(p);
                }
                if (kept.isEmpty()) continue;
                root.add("providers", kept);
                out.put(path, root.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        for (String s : badFonts(out)) log.warning("[pack] the game will reject this font: " + s);
        return out;
    }

    /**
     * What makes the client drop a whole font (every glyph of it becomes a box): a picture that rises more than it is
     * tall, rows of different length, or a character given twice in the same picture.
     */
    public static java.util.List<String> badFonts(Map<String, byte[]> files) {
        java.util.List<String> bad = new java.util.ArrayList<>();
        files.forEach((path, b) -> {
            if (!path.contains("/font/") || !path.endsWith(".json")) return;
            for (JsonElement el : JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers")) {
                JsonObject p = el.getAsJsonObject();
                if (!"bitmap".equals(p.get("type").getAsString())) continue;
                int h = p.has("height") ? p.get("height").getAsInt() : 8, a = p.get("ascent").getAsInt();
                String at = path + " (" + p.get("file").getAsString() + ")";
                if (a > h) bad.add(at + ": ascent " + a + " > height " + h);
                Set<Integer> widths = new HashSet<>(), seen = new HashSet<>();
                for (JsonElement row : p.getAsJsonArray("chars")) {
                    String s = row.getAsString();
                    widths.add(s.codePointCount(0, s.length()));
                    s.codePoints().filter(c -> c != 0 && !seen.add(c)).forEach(c -> bad.add(at + ": U+" + Integer.toHexString(c) + " repeated"));
                }
                if (widths.size() != 1 || widths.contains(0)) bad.add(at + ": rows of different length");
            }
        });
        return bad;
    }

    private static boolean draws(JsonObject provider, Set<Integer> chars) {
        for (JsonElement row : provider.getAsJsonArray("chars")) {
            if (row.getAsString().codePoints().anyMatch(cp -> cp != 0 && chars.contains(cp))) return true;
        }
        return false;
    }

    /** Puts the provider's texture in the pack, unless the players' game already has it. */
    private void texture(JsonObject p, ZipFile zip, Map<String, byte[]> generated, Map<String, byte[]> out, Logger log) {
        String file = p.get("file").getAsString();
        int colon = file.indexOf(':');
        String ns = colon < 0 ? "minecraft" : file.substring(0, colon), name = file.substring(colon + 1);
        String path = "assets/" + ns + "/textures/" + name;
        if (out.containsKey(path)) return;
        if (ns.equals("bookui")) {
            byte[] b = generated.containsKey(path) ? generated.get(path) : read(zip, path);
            if (b != null) store(p, name, b, out);
            else log.warning("[pack] missing texture " + file);
            return;
        }
        if (name.startsWith("font/")) return;                        // the game's own letters: every version has them
        byte[] b = DynamicAssets.bytes(path);
        if (b == null) {
            log.warning("[pack] cannot find " + file + ": export the book again from the editor");
            return;
        }
        if (DynamicAssets.playersHave(path, b)) return;
        store(p, "mc/" + name, b, out);
    }

    /** Writes a texture once; a provider whose texture is already there under another name points at that one. */
    private void store(JsonObject p, String name, byte[] b, Map<String, byte[]> out) {
        String first = stored.putIfAbsent(java.nio.ByteBuffer.wrap(b), name);
        if (first == null) out.put("assets/bookui/textures/" + name, b);
        p.addProperty("file", "bookui:" + (first == null ? name : first));
    }

    /** pack.mcmeta, valid up to the newest version the books were made with. */
    private byte[] meta(byte[] json) {
        JsonObject root = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject(), pack = root.getAsJsonObject("pack");
        int max = Math.max(maxFormat, pack.get("max_format").getAsInt());
        pack.addProperty("max_format", max);
        JsonArray range = new JsonArray();
        range.add(pack.get("pack_format").getAsInt());
        range.add(max);
        pack.add("supported_formats", range);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] read(ZipFile zip, String name) {
        var e = zip.getEntry(name);
        if (e == null) return null;
        try (var in = zip.getInputStream(e)) {
            return in.readAllBytes();
        } catch (IOException ex) {
            return null;
        }
    }
}
