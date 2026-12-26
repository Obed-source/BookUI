package dev.bookui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.logging.Logger;

/**
 * Offline evidence: builds the book from a file in both editions (no server, no
 * client) with the pack metrics, and reports per page the lines and the JSON size. Dumps every page to
 * build/bookui-dump/{book,dialog}NN.json (and hidden pages by id). Run: ./gradlew layoutCheck
 */
public final class LayoutCheck {
    public static void main(String[] args) throws Exception {
        ImageGlyphManager glyphs = new ImageGlyphManager(Logger.getLogger("BookUI"));
        glyphs.load(Path.of(args[0]));
        Path src = Path.of(args.length > 1 ? args[1] : "build/books/server.bookui");
        BookPackage pkg = !src.toString().endsWith(".bb") ? BookPackage.read(src) : BookPackage.plain(Files.readString(src));
        boolean packed = !pkg.game().isEmpty();            // it brings the game textures it uses
        // a .bookui must be complete on its own: no Minecraft jar at all, like a rented server
        DynamicAssets.open(packed ? null : DynamicAssets.findNewest(System.getProperty("bookui.clientJar", "auto"), Path.of("build/cache"),
                false, Logger.getLogger("BookUI")), null, Path.of(args[0]), Logger.getLogger("BookUI"));
        DynamicAssets.bundle(pkg.textures());
        if (args.length > 2) glyphs.setVanillaIcons(true);          // like a server (icons: auto)
        BookScript script = BookScript.parse(pkg.text(), src.getFileName().toString());
        script.id = "libro";
        script.pictures = pkg.images();
        System.out.println("Glyphs loaded: " + glyphs.loadedCount() + ", problems: " + glyphs.problems());
        System.out.println("Script " + src + ": " + script.pages.size() + " page blocks, " + script.macros.size()
                + " macros, errors: " + script.errors);
        Path dump = Path.of("build/bookui-dump");
        Files.createDirectories(dump);
        var gson = GsonComponentSerializer.gson();
        List<String> all = new ArrayList<>(script.errors);
        for (boolean dialog : new boolean[]{false, true}) {
            BookComponents bc = dialog ? BookComponents.dialogEdition(glyphs) : new BookComponents(glyphs);
            var numbers = script.numbers(dialog);
            var defs = script.edition(dialog);
            String ed = dialog ? "dialog" : "book";
            System.out.printf("%n[%s] %d pages (%d px x %d lines)%n%-5s %-22s %-6s %-10s%n", ed, defs.size(), bc.pageWidth(),
                    bc.pageLines(), "page", "id", "lines", "json-chars");
            for (int i = 0; i < defs.size(); i++) {
                BookScript.Ctx ctx = new BookScript.Ctx(bc, new HashMap<>(script.vars), 0, BookScript.COMMANDS, numbers);
                Component c = script.render(script.sample(defs.get(i), "100"), ctx, i + 1).build();
                String plain = PlainTextComponentSerializer.plainText().serialize(c);
                int lines = (int) plain.chars().filter(ch -> ch == '\n').count() + 1;
                String json = gson.serialize(c);
                // Paper refuses written-book pages over 32767 chars (CraftPlayer#openBook -> validatePageLength)
                if (!dialog && json.length() > 32767) bc.warnings().add("page " + (i + 1) + " is " + json.length() + " JSON chars (> 32767)");
                System.out.printf("%-5d %-22s %-6d %-10d%s%n", i + 1, defs.get(i).id(), lines, json.length(), ctx.animated ? " animated" : "");
                Files.writeString(dump.resolve(ed + String.format("%02d", i + 1) + ".json"), json);
            }
            // hidden pages (reachable with show:id)
            for (BookScript.PageDef p : script.pages) {
                if (!p.hidden() || !script.cond(p.cond(), dialog, script.vars)) continue;
                BookScript.Ctx ctx = new BookScript.Ctx(bc, new HashMap<>(script.vars), 0, BookScript.COMMANDS, numbers);
                Files.writeString(dump.resolve(ed + "-" + p.id() + ".json"), gson.serialize(script.render(script.sample(p, "100"), ctx, 0).build()));
            }
            bc.warnings().forEach(w -> all.add("[" + ed + "] " + w));
        }
        PackBuilder usage = new PackBuilder();
        script.everyPage(new BookComponents(glyphs), usage::use);
        script.everyPage(BookComponents.dialogEdition(glyphs), usage::use);
        usage.supports(pkg.resourceFormat());
        var files = usage.build(Path.of(args[0]), DynamicAssets.files(), Logger.getLogger("BookUI"));
        PackBuilder.badFonts(files).forEach(all::add);
        Path packDir = Path.of("build/bookui-pack");
        if (Files.isDirectory(packDir)) try (var old = Files.walk(packDir)) {
            for (Path f : old.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(f);
        }
        for (var f : files.entrySet()) {
            Files.createDirectories(packDir.resolve(f.getKey()).getParent());
            Files.write(packDir.resolve(f.getKey()), f.getValue());
        }
        System.out.println("\nPack: " + files.size() + " files, " + files.values().stream().mapToInt(b -> b.length).sum() / 1024 + " KB (build/bookui-pack)");
        System.out.println("\nLayout warnings: " + all.size());
        all.forEach(w -> System.out.println("  - " + w));
        if (!all.isEmpty()) System.exit(1);
    }
}
