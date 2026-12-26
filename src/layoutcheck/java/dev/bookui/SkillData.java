package dev.bookui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.zip.ZipFile;

/**
 * Every picture name a book can use, as the plugin itself resolves it: name, width, height, frames, and whether it takes
 * the glint. One per line in build/skill-names.tsv; tools/skill_data.py turns it into the lists of the AI skill.
 */
public final class SkillData {
    public static void main(String[] args) throws Exception {
        ImageGlyphManager glyphs = new ImageGlyphManager(Logger.getLogger("BookUI"));
        glyphs.load(Path.of(args[0]));
        Path jar = DynamicAssets.findNewest(System.getProperty("bookui.clientJar", "auto"), Path.of("build/cache"), false, Logger.getLogger("BookUI"));
        DynamicAssets.open(jar, null, Path.of(args[0]), Logger.getLogger("BookUI"));
        TreeSet<String> ids = new TreeSet<>(), paths = new TreeSet<>();
        try (ZipFile z = new ZipFile(jar.toFile())) {
            z.stream().map(e -> e.getName()).forEach(n -> {
                if (n.matches("assets/minecraft/items/[a-z0-9_]+\\.json")) ids.add(n.substring(23, n.length() - 5));
                if (n.matches("assets/minecraft/textures/.+\\.png")) paths.add(n.substring(26, n.length() - 4));
            });
        }
        List<String> out = new ArrayList<>();
        out.add("#jar\t" + jar.getFileName());
        for (String n : ids) line(out, "id", n);
        for (String n : paths) line(out, "path", n);
        TreeSet<String> series = new TreeSet<>();
        for (String n : paths) if (n.startsWith("particle/") && n.matches(".*_\\d+")) series.add(n.replaceFirst("_\\d+$", ""));
        for (String n : series) if (!paths.contains(n)) line(out, "series", n);
        for (String f : new String[]{"pics.txt", "vanillaicons.txt"})
            for (String l : Files.readAllLines(Path.of("src/main/resources", f))) if (!l.startsWith("#") && !l.isBlank()) line(out, "short", l.split(" ")[0]);
        for (String n : new String[]{"icon_cross", "allay_63", "piglin_63", "warden_63", "allay_36", "piglin_36", "warden_36", "divider", "segment", "button",
                "vline", "hline", "fill", "tabbar_0", "tabbar_1", "tabbar_2", "tabbar_none", "allay_frame_0", "anim_frame_0", "breeze_tile_0", "allay_mcmeta_strip"})
            out.add("glyph\t" + n + "\t" + (ImageGlyphManager.known(n) ? glyphs.advance(n) + "\t" + glyphs.glyph(n).height() + "\t1\t0" : "?\t?\t1\t0"));
        Files.writeString(Path.of("build/skill-names.tsv"), String.join("\n", out) + "\n");
        System.out.println(out.size() + " names from " + jar);
    }

    private static void line(List<String> out, String kind, String n) {
        DynamicAssets.Ref r = BookComponents.picRef(n, false), a = BookComponents.picRef(n + "~", false);
        if (r == null) {
            out.add(kind + "\t" + n + "\t0\t0\t0\t0");
            return;
        }
        boolean glint = !kind.equals("series") && BookComponents.picRef(n + "*", false) != null;
        out.add(kind + "\t" + n + "\t" + r.advance() + "\t" + r.height() + "\t" + (a == null ? 1 : a.frames()) + "\t" + (glint ? 1 : 0));
    }
}
