package dev.bookui;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the files people edit (config.yml, lang/*.yml) up to date with the ones of the jar: options that are missing are
 * added with their comments, the values already there stay, and the file that was there is copied to backups/ first. A
 * file that is not valid YAML is never written.
 */
final class YamlFiles {
    private YamlFiles() {
    }

    /** values: complete, whatever the file lacks. added: options it lacked. wrong: values of the wrong kind (default used). */
    record Merged(YamlConfiguration values, List<String> added, List<String> wrong) {
    }

    static YamlConfiguration parse(String text) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.options().width(4096);
        y.loadFromString(text);
        return y;
    }

    static YamlConfiguration read(Path file) throws IOException, InvalidConfigurationException {
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** The user's values on the layout and the comments of the defaults. Options only the user has are kept at the end. */
    static Merged merge(YamlConfiguration user, String defaults) {
        YamlConfiguration out;
        try {
            out = parse(defaults);
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException("broken file in the jar", e);
        }
        List<String> added = new ArrayList<>(), wrong = new ArrayList<>(), known = new ArrayList<>(out.getKeys(true));
        for (String k : known) {
            if (out.isConfigurationSection(k)) {
                if (user.isSet(k) && !user.isConfigurationSection(k)) wrong.add(k);
                continue;
            }
            Object def = out.get(k), v = user.get(k);
            if (v == null) added.add(k);
            else if (def instanceof String && !(v instanceof String) && !(v instanceof ConfigurationSection) && !(v instanceof List)) out.set(k, String.valueOf(v));
            else if (same(def, v)) out.set(k, v);
            else wrong.add(k);
        }
        for (String k : user.getKeys(true)) {
            if (known.contains(k) || user.isConfigurationSection(k) || known.stream().anyMatch(o -> !out.isConfigurationSection(o) && k.startsWith(o + "."))) continue;
            out.set(k, user.get(k));
            out.setComments(k, user.getComments(k));
        }
        return new Merged(out, added, wrong);
    }

    private static boolean same(Object def, Object v) {
        if (def instanceof Boolean) return v instanceof Boolean;
        if (def instanceof Number) return v instanceof Number;
        if (def instanceof List) return v instanceof List;
        return def instanceof String && v instanceof String;
    }

    /** Copies the file to backups/ (the last 10 of each file are kept) and writes the new one in a single step. */
    static void replace(Path file, YamlConfiguration values, Path backups) throws IOException {
        String name = file.getFileName().toString(), base = name.replaceFirst("\\.yml$", "");
        Files.createDirectories(backups);
        if (Files.exists(file)) {
            Files.copy(file, backups.resolve(base + "-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").format(LocalDateTime.now()) + ".yml"),
                    StandardCopyOption.REPLACE_EXISTING);
            try (var old = Files.list(backups)) {
                List<Path> all = old.filter(p -> p.getFileName().toString().matches(java.util.regex.Pattern.quote(base) + "-\\d{8}-\\d{6}-\\d{3}\\.yml")).sorted().toList();
                for (int i = 0; i < all.size() - 10; i++) Files.deleteIfExists(all.get(i));
            }
        }
        values.options().width(4096);
        Path tmp = file.resolveSibling(name + ".tmp");
        Files.writeString(tmp, values.saveToString(), StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
