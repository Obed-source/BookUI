package dev.bookui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A book exported by the editor: {@code <name>.bookui}, a ZIP with
 * <pre>
 * manifest.json                         {"format":1, "game":"26.4", "resource":104, "images":{"logo":{"w":..,"h":..,"cols":..,"frames":..,"seq":[..]}}}
 * book.bb                               the text
 * images/&lt;name&gt;.png                     the author's pictures ([img=propia/&lt;name&gt;]); a GIF is a sheet of frames
 * assets/minecraft/textures/...         the game textures the book uses (so the server needs no Minecraft jar)
 * </pre>
 * Nothing is ever extracted to disk: entries are read by name.
 */
public record BookPackage(String text, Map<String, DynamicAssets.Own> images, Map<String, byte[]> textures, int resourceFormat,
                          String game) {

    private static final int MAX_ENTRY = 32 << 20, MAX_TOTAL = 256 << 20, MAX_SEQ = 20_000;

    /** A plain .bb file: only text. */
    public static BookPackage plain(String text) {
        return new BookPackage(text, Map.of(), Map.of(), 0, "");
    }

    public static BookPackage read(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            byte[] mf = entry(zip, "manifest.json"), bb = entry(zip, "book.bb");
            if (mf == null || bb == null) throw new IOException("it is not a book exported by the editor (manifest.json or book.bb is missing)");
            JsonObject m = JsonParser.parseString(new String(mf, StandardCharsets.UTF_8)).getAsJsonObject();
            int format = m.has("format") ? m.get("format").getAsInt() : 0;
            if (format != 1) throw new IOException("format " + format + " is not supported: update the plugin");
            long total = 0;
            Map<String, DynamicAssets.Own> images = new LinkedHashMap<>();
            if (m.has("images")) for (var e : m.getAsJsonObject("images").entrySet()) {
                String name = e.getKey();
                if (!name.matches("[a-z0-9_-]{1,64}")) throw new IOException("not a valid picture name: '" + name + "'");
                byte[] png = entry(zip, "images/" + name + ".png");
                if (png == null) throw new IOException("images/" + name + ".png is missing");
                total += png.length;
                JsonObject o = e.getValue().getAsJsonObject();
                int w = o.get("w").getAsInt(), h = o.get("h").getAsInt(), cols = o.get("cols").getAsInt(), frames = o.get("frames").getAsInt();
                if (w < 1 || h < 1 || w > 256 || h > 256 || cols < 1 || frames < 1 || frames > 1024)
                    throw new IOException("wrong size in the picture '" + name + "'");
                int[] seq = null;
                if (frames > 1) {
                    JsonArray a = o.getAsJsonArray("seq");
                    if (a == null || a.isEmpty() || a.size() > MAX_SEQ) throw new IOException("wrong animation in '" + name + "'");
                    seq = new int[a.size()];
                    for (int i = 0; i < seq.length; i++) seq[i] = Math.max(0, Math.min(frames - 1, a.get(i).getAsInt()));
                }
                images.put(name, new DynamicAssets.Own(name, w, h, cols, frames, seq, png));
            }
            Map<String, byte[]> textures = new HashMap<>();
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (!n.matches("assets/minecraft/(textures/[a-z0-9_/.-]+\\.png(\\.mcmeta)?|(items|models)/[a-z0-9_/.-]+\\.json)") || n.contains("..")) continue;
                byte[] b = entry(zip, n);
                total += b.length;
                if (total > MAX_TOTAL) throw new IOException("the package is too big");
                textures.put(n, b);
            }
            return new BookPackage(new String(bb, StandardCharsets.UTF_8), images, textures,
                    m.has("resource") ? m.get("resource").getAsInt() : 0, m.has("game") ? m.get("game").getAsString() : "");
        } catch (RuntimeException e) {
            throw new IOException("manifest.json is not valid: " + e.getMessage(), e);
        }
    }

    private static byte[] entry(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            byte[] b = in.readNBytes(MAX_ENTRY + 1);
            if (b.length > MAX_ENTRY) throw new IOException(name + " is too big");
            return b;
        }
    }
}
