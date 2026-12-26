package dev.bookui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Looks for a newer official version among the releases of GitHub. Snapshots are pre-releases there: they are never read.
 * With updates.auto-update the new jar goes to the server's update folder, and the server puts it in place at its next start.
 */
final class Updater {
    static final String REPOSITORY = "Obed-source/BookUI";
    /** GitHub leaves drafts and pre-releases out of this address. */
    private static final URI LATEST = URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases/latest");
    private static final long MAX_SIZE = 64L << 20, EVERY = 20L * 60 * 60 * 12;

    enum State {NONE, AVAILABLE, INSTALLED}

    /** What is known of the newest version. */
    record Status(State state, String version, String page) {
    }

    /** The three numbers of a version; a snapshot goes before the version with its same numbers. */
    record Version(int major, int minor, int patch, boolean snapshot) implements Comparable<Version> {
        private static final Pattern FORM = Pattern.compile("v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})(-.+)?");

        /** Null when the text is not a version. */
        static Version of(String text) {
            Matcher m = FORM.matcher(text);
            return m.matches() ? new Version(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), m.group(4) != null) : null;
        }

        @Override
        public int compareTo(Version o) {
            int c = Integer.compare(major, o.major);
            if (c == 0) c = Integer.compare(minor, o.minor);
            if (c == 0) c = Integer.compare(patch, o.patch);
            return c != 0 ? c : Boolean.compare(o.snapshot, snapshot);
        }

        @Override
        public String toString() {
            return major + "." + minor + "." + patch;
        }
    }

    private final BookUIPlugin plugin;
    private final Path jar;             // where the server looks for the new version: same name as the installed file
    private volatile Status status = new Status(State.NONE, "", "");
    private BukkitTask task;

    Updater(BookUIPlugin plugin, String jarName) {
        this.plugin = plugin;
        this.jar = plugin.getServer().getUpdateFolderFile().toPath().resolve(jarName);
    }

    Status status() {
        return status;
    }

    /** At start and after /bookui reload: checks now and then twice a day, never on the server's thread. */
    void start() {
        stop();
        if (!plugin.settings().updateCheck) return;
        task = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, this::check, 100, EVERY);
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    private synchronized void check() {
        Version mine = Version.of(plugin.getPluginMeta().getVersion());
        if (mine == null) return;
        try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build()) {
            HttpResponse<String> r = http.send(request(LATEST, 30).header("Accept", "application/vnd.github+json").build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) throw new IOException("GitHub answered " + r.statusCode());
            JsonObject release = JsonParser.parseString(r.body()).getAsJsonObject();
            Version newest = Version.of(release.get("tag_name").getAsString());
            if (newest == null || newest.snapshot() || release.get("prerelease").getAsBoolean() || release.get("draft").getAsBoolean()
                    || newest.compareTo(mine) <= 0) return;
            String version = newest.toString(), page = "https://github.com/" + REPOSITORY + "/releases/tag/v" + version;
            if (status.version().equals(version) && (status.state() == State.INSTALLED || !plugin.settings().autoUpdate)) return;      // already said
            State state = State.AVAILABLE;
            if (plugin.settings().autoUpdate) {
                try {
                    download(http, release, version);
                    state = State.INSTALLED;
                } catch (IOException | RuntimeException e) {
                    plugin.getLogger().warning("[updates] version " + version + " could not be installed: " + reason(e));
                }
            }
            status = new Status(state, version, page);
            if (!plugin.isEnabled()) return;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                tell(plugin.getServer().getConsoleSender());
                for (Player p : plugin.getServer().getOnlinePlayers()) greet(p);
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("[updates] GitHub could not be asked for new versions: " + reason(e));
        }
    }

    private static String reason(Exception e) {
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    private static HttpRequest.Builder request(URI address, int seconds) {
        return HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(seconds)).header("User-Agent", "BookUI");
    }

    /** The jar of the release, checked against the SHA-256 that GitHub gives for it, to the update folder. */
    private void download(HttpClient http, JsonObject release, String version) throws IOException, InterruptedException {
        String name = "BookUI-" + version + ".jar";
        JsonObject asset = null;
        for (JsonElement a : release.getAsJsonArray("assets")) if (a.getAsJsonObject().get("name").getAsString().equals(name)) asset = a.getAsJsonObject();
        if (asset == null) throw new IOException("the release has no " + name);
        String url = asset.get("browser_download_url").getAsString();
        if (!url.startsWith("https://github.com/" + REPOSITORY + "/releases/download/")) throw new IOException("unexpected address " + url);
        String digest = asset.has("digest") && !asset.get("digest").isJsonNull() ? asset.get("digest").getAsString() : "";
        if (!digest.matches("sha256:[0-9a-f]{64}")) throw new IOException("GitHub gives no SHA-256 for " + name);
        long size = asset.get("size").getAsLong();
        if (size <= 0 || size > MAX_SIZE) throw new IOException("unexpected size of " + name + ": " + size);
        Files.createDirectories(jar.getParent());
        Path part = Files.createTempFile(plugin.getDataFolder().toPath(), "update", ".part");
        try {
            HttpResponse<InputStream> r = http.send(request(URI.create(url), 300).build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = r.body(); var out = Files.newOutputStream(part)) {
                if (r.statusCode() != 200) throw new IOException("GitHub answered " + r.statusCode());
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] buffer = new byte[1 << 16];
                long read = 0;
                for (int n; (n = in.read(buffer)) > 0; ) {
                    if ((read += n) > size) throw new IOException(name + " is larger than announced");
                    md.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
                if (read != size || !digest.equals("sha256:" + HexFormat.of().formatHex(md.digest()))) throw new IOException("the SHA-256 of " + name + " does not match");
            } catch (NoSuchAlgorithmException e) {
                throw new IOException(e);
            }
            verify(part, version);
            Files.move(part, jar, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private static void verify(Path file, String version) throws IOException {
        try (ZipFile z = new ZipFile(file.toFile())) {
            ZipEntry e = z.getEntry("plugin.yml");
            if (e == null) throw new IOException("the download is not a plugin");
            try (InputStream in = z.getInputStream(e)) {
                YamlConfiguration y = YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
                if (!"BookUI".equals(y.getString("name")) || !version.equals(y.getString("version"))) throw new IOException("the download is not BookUI " + version);
            }
        }
    }

    // ------------------------------------------------------------------ who hears about it

    void greet(Player p) {
        if (p.hasPermission("bookui.update.notify")) tell(p);
    }

    void tell(org.bukkit.command.CommandSender who) {
        Status s = status;
        if (s.state() == State.NONE) return;
        Component text = plugin.lang().text(who, s.state() == State.INSTALLED ? "update.installed" : "update.available",
                "new", s.version(), "current", plugin.getPluginMeta().getVersion(), "page", s.page());
        if (!text.equals(Component.empty())) who.sendMessage(text.clickEvent(ClickEvent.openUrl(s.page())));
    }
}
