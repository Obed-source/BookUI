package dev.bookui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;

/**
 * Several books in one pack, like the server does: nothing may be stored twice. Writes a print of what every page draws
 * (pixels, height and position of each picture, whatever its name or character), to compare before and after a change.
 * Args: base pack, file for the print, books. Run: ./gradlew packCheck -Pbooks=a.bb,b.bookui
 */
public final class PackCheck {
    public static void main(String[] args) throws Exception {
        Logger log = Logger.getLogger("BookUI");
        Path base = Path.of(args[0]);
        ImageGlyphManager glyphs = new ImageGlyphManager(log);
        glyphs.load(base);
        glyphs.setVanillaIcons(true);
        List<BookPackage> pkgs = new ArrayList<>();
        List<BookScript> scripts = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            Path f = Path.of(args[i]);
            BookPackage p = f.toString().endsWith(".bb") ? BookPackage.plain(Files.readString(f)) : BookPackage.read(f);
            BookScript s = BookScript.parse(p.text(), f.getFileName().toString());
            s.id = f.getFileName().toString().replaceAll("\\.\\w+$", "");
            s.pictures = p.images();
            pkgs.add(p);
            scripts.add(s);
        }
        DynamicAssets.open(DynamicAssets.findNewest("auto", Path.of("build/cache"), false, log),
                DynamicAssets.findVersion("1.21.11", Path.of("build/cache")), base, log);
        pkgs.forEach(p -> DynamicAssets.bundle(p.textures()));
        PackBuilder usage = new PackBuilder();
        Map<String, List<Component>> pages = new TreeMap<>();
        for (BookScript s : scripts) for (boolean dialog : new boolean[]{false, true}) {
            List<Component> list = pages.computeIfAbsent(s.id + (dialog ? " dialog" : " book"), k -> new ArrayList<>());
            s.everyPage(dialog ? BookComponents.dialogEdition(glyphs) : new BookComponents(glyphs), c -> {
                usage.use(c);
                list.add(c);
            });
        }
        Map<String, byte[]> files = usage.build(base, DynamicAssets.files(), log);
        List<String> bad = new ArrayList<>(PackBuilder.badFonts(files));

        Map<String, String> pixels = new HashMap<>();
        Map<String, List<String>> same = new TreeMap<>();
        long size = 0;
        for (var f : files.entrySet()) {
            size += f.getValue().length;
            if (!f.getKey().endsWith(".png")) continue;
            String h = hash(ImageIO.read(new ByteArrayInputStream(f.getValue())), 0, 0, 0, 0);
            pixels.put(f.getKey(), h);
            if (f.getKey().startsWith("assets/bookui/textures/")) same.computeIfAbsent(h, k -> new ArrayList<>()).add(f.getKey());
        }
        same.values().removeIf(l -> l.size() < 2);
        same.values().forEach(l -> bad.add("same picture " + l.size() + " times: " + l));
        Map<String, String> cells = new HashMap<>();
        Map<String, Integer> providers = new HashMap<>();
        for (var f : files.entrySet()) {
            if (!f.getKey().equals("assets/bookui/font/dyn.json") && !f.getKey().startsWith("assets/bookui/font/glint/")) continue;
            String font = f.getKey().substring("assets/bookui/font/".length()).replace(".json", "");
            JsonArray a = JsonParser.parseString(new String(f.getValue(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers");
            for (var e : a) {
                JsonObject p = e.getAsJsonObject();
                String file = p.get("file").getAsString(), at = p.get("height") + "/" + p.get("ascent");
                String path = "assets/" + file.replace(":", "/textures/");
                JsonArray rows = p.getAsJsonArray("chars");
                byte[] png = files.get(path);
                BufferedImage img = png == null ? null : ImageIO.read(new ByteArrayInputStream(png));
                boolean glint = font.startsWith("glint/");
                providers.merge(file + " " + at + " x" + rows.size(), 1, Integer::sum);
                for (int r = 0; r < rows.size(); r++) {
                    int[] cps = rows.get(r).getAsString().codePoints().toArray();
                    for (int c = 0; c < cps.length; c++) if (cps[c] != 0) {
                        String what = img == null ? file + "#" + r + "," + c : glint ? pixels.get(path) + "#" + r + "," + c
                                : hash(img, img.getWidth() / cps.length * c, img.getHeight() / rows.size() * r, img.getWidth() / cps.length, img.getHeight() / rows.size());
                        cells.put(font + "|" + cps[c], what + " " + at);
                    }
                }
            }
        }
        providers.forEach((k, n) -> {
            if (n > 1) bad.add("same glyph " + n + " times: " + k);
        });
        List<String> print = new ArrayList<>();
        pages.forEach((k, list) -> {
            for (int i = 0; i < list.size(); i++) {
                StringBuilder b = new StringBuilder();
                walk(list.get(i), null, cells, b);
                print.add(k + " " + i + " " + sha(b.toString().getBytes(StandardCharsets.UTF_8)));
            }
        });
        Files.write(Path.of(args[1]), print);
        System.out.println("Pack: " + scripts.size() + " books, " + files.size() + " files, " + size / 1024 + " KB; " + print.size() + " drawings; "
                + DynamicAssets.summary());
        System.out.println("Problems: " + bad.size());
        bad.forEach(b -> System.out.println("  - " + b));
        if (!bad.isEmpty()) System.exit(1);
    }

    private static void walk(Component c, Key inherited, Map<String, String> cells, StringBuilder out) {
        Key font = c.style().font() != null ? c.style().font() : inherited;
        out.append('{').append(c.style().color()).append(c.style().clickEvent() != null ? "click" : "");
        if (c instanceof TextComponent t) {
            boolean dyn = font != null && font.namespace().equals("bookui") && (font.value().equals("dyn") || font.value().startsWith("glint/"));
            if (!dyn) out.append(font).append(t.content());
            else t.content().codePoints().forEach(p -> out.append('<').append(cells.getOrDefault(font.value() + "|" + p, "MISSING")).append('>'));
        }
        if (c.style().hoverEvent() != null && c.style().hoverEvent().value() instanceof Component tip) walk(tip, null, cells, out.append("hover"));
        for (Component k : c.children()) walk(k, font, cells, out);
        out.append('}');
    }

    private static String hash(BufferedImage img, int x, int y, int w, int h) {
        if (w == 0) {
            w = img.getWidth();
            h = img.getHeight();
        }
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(8 + w * h * 4).putInt(w).putInt(h);
        for (int p : img.getRGB(x, y, w, h, null, 0, w)) b.putInt((p >>> 24) == 0 ? 0 : p);
        return sha(b.array());
    }

    private static String sha(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(b)).substring(0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
