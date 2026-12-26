package dev.bookui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

/** The messages of lang/*.yml. English fills whatever another language lacks. */
public final class Lang {
    static final String[] BUNDLED = {"en", "es"};
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Map<String, Map<String, String>> languages = new HashMap<>();
    private final Platform platform;
    private final String chosen;            // null: each player's own

    /** jar: text of a file of the jar, or null. */
    Lang(Platform platform, Path dir, String language, Function<String, String> jar, Logger log) {
        this.platform = platform;
        String english = jar.apply("lang/en.yml");
        languages.put("en", flat(YamlFiles.merge(new YamlConfiguration(), english).values()));
        try {
            Files.createDirectories(dir);
            for (String l : BUNDLED) {
                Path f = dir.resolve(l + ".yml");
                if (!Files.exists(f)) Files.writeString(f, jar.apply("lang/" + l + ".yml"), StandardCharsets.UTF_8);
            }
            try (var files = Files.list(dir)) {
                for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".yml")).sorted().toList()) read(f, jar, english, log);
            }
        } catch (IOException e) {
            log.warning("[lang] the lang folder could not be read: " + e);
        }
        boolean auto = language.equals("auto");
        String base = language.replaceFirst("_.*", "");
        if (!auto && !languages.containsKey(language) && !languages.containsKey(base)) log.warning("[lang] there is no lang/" + language + ".yml: using English");
        chosen = auto ? null : languages.containsKey(language) ? language : languages.containsKey(base) ? base : "en";
    }

    private void read(Path f, Function<String, String> jar, String english, Logger log) {
        String name = f.getFileName().toString(), id = name.substring(0, name.length() - 4).toLowerCase(Locale.ROOT).replace('-', '_');
        String own = jar.apply("lang/" + name);
        try {
            YamlFiles.Merged m = YamlFiles.merge(YamlFiles.read(f), own != null ? own : english);
            m.wrong().forEach(k -> log.warning("[lang] " + name + ": " + k + " is not a text. Using the default one"));
            if (!m.added().isEmpty()) {
                YamlFiles.replace(f, m.values(), f.getParent().resolveSibling("backups"));
                log.info("[lang] " + name + " updated with " + m.added().size() + " new messages");
            }
            languages.put(id, flat(m.values()));
        } catch (InvalidConfigurationException e) {
            log.warning("[lang] " + name + " has a mistake and is not used: " + String.valueOf(e.getMessage()).strip().replaceAll("\\s*\\R\\s*", " "));
            if (own != null) languages.put(id, flat(YamlFiles.merge(new YamlConfiguration(), own).values()));
        } catch (IOException e) {
            log.warning("[lang] " + name + " could not be read: " + e);
        }
    }

    private static Map<String, String> flat(YamlConfiguration y) {
        Map<String, String> out = new HashMap<>();
        for (String k : y.getKeys(true)) if (!y.isConfigurationSection(k)) out.put(k, String.valueOf(y.get(k)));
        return out;
    }

    /** Language somebody reads the messages in. */
    public String of(CommandSender who) {
        if (chosen != null) return chosen;
        if (!(who instanceof Player p)) return "en";
        String full = p.getLocale().toLowerCase(Locale.ROOT), base = full.replaceFirst("_.*", "");
        return languages.containsKey(full) ? full : languages.containsKey(base) ? base : "en";
    }

    private String raw(String language, String key) {
        String s = languages.getOrDefault(language, languages.get("en")).get(key);
        return s != null ? s : languages.get("en").getOrDefault(key, key);
    }

    /** args: name, value, name, value... shown as they are (a value cannot bring its own colours or clicks). */
    public Component text(String language, String key, Object... args) {
        TagResolver.Builder tags = TagResolver.builder();
        if (!key.equals("prefix")) tags.resolver(Placeholder.component("prefix", MM.deserialize(raw(language, "prefix"))));
        for (int i = 0; i + 1 < args.length; i += 2) tags.resolver(Placeholder.unparsed((String) args[i], String.valueOf(args[i + 1])));
        String s = raw(language, key);
        try {
            return MM.deserialize(s, tags.build());
        } catch (RuntimeException e) {
            return Component.text(s);
        }
    }

    public String plain(String language, String key) {
        return PlainTextComponentSerializer.plainText().serialize(text(language, key));
    }

    public Component text(CommandSender who, String key, Object... args) {
        return text(of(who), key, args);
    }

    public void send(CommandSender who, String key, Object... args) {
        if (!raw(of(who), key).isEmpty()) platform.message(who, text(who, key, args));
    }
}
