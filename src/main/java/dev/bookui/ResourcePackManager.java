package dev.bookui;

import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * The resource pack: written after the books load, and sent to the players.
 *
 * <p>Modes (config.yml -> resource-pack.mode):
 * <ul>
 *   <li>{@code none}: nothing is sent. Install the ZIP manually (resourcepacks folder).</li>
 *   <li>{@code url}: send a pack hosted somewhere PUBLIC (direct download URL) + its SHA-1.</li>
 *   <li>{@code self-host}: tiny HTTP server from the JDK (com.sun.net.httpserver) serving the bundled ZIP.
 *       Only works if the client can reach {@code public-address:port} (localhost tests, open port, etc.).</li>
 * </ul>
 */
public final class ResourcePackManager implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("bookui:resourcepack".getBytes(StandardCharsets.UTF_8));
    private String zipName = "bookui-pack-template-1.zip";

    private final BookUIPlugin plugin;
    private Path packFile, baseFile;
    private String sha1 = "";
    private HttpServer server;
    private java.util.concurrent.ExecutorService serverPool;

    public ResourcePackManager(BookUIPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        stopServer();
        String theme = plugin.settings().theme;
        zipName = "bookui-pack-" + theme + ".zip";
        if (plugin.getResource(zipName) == null) {
            plugin.getLogger().warning("[config] resource-pack.theme: there is no '" + theme + "' theme. Using 'template-1'");
            zipName = "bookui-pack-template-1.zip";
        }
        Path dir = plugin.getDataFolder().toPath();
        packFile = dir.resolve(zipName);
        baseFile = dir.resolve("base").resolve(zipName);
        boolean extract = plugin.settings().packExtract;
        try {
            Files.createDirectories(baseFile.getParent());
            if (extract || !Files.exists(baseFile)) {
                try (InputStream in = plugin.getResource(zipName)) {
                    if (in == null) throw new IOException("bundled " + zipName + " not found in jar");
                    Files.copy(in, baseFile, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().severe("[pack] cannot prepare resource pack: " + e.getMessage());
            baseFile = null;
        }
    }

    /**
     * Writes the pack of the loaded books and starts the self-host server. Same books = same bytes = same SHA-1, so
     * clients only download it again when something changed.
     */
    public void write(java.util.Map<String, byte[]> files) throws IOException {
        Path tmp = packFile.resolveSibling(packFile.getFileName() + ".tmp");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(tmp))) {
            out.setLevel(java.util.zip.Deflater.BEST_SPEED);          // nearly all of it is PNG, already compressed
            for (var e : files.entrySet()) {
                var entry = new java.util.zip.ZipEntry(e.getKey());
                entry.setTimeLocal(java.time.LocalDateTime.of(2020, 1, 1, 0, 0));
                out.putNextEntry(entry);
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        Files.move(tmp, packFile, StandardCopyOption.REPLACE_EXISTING);
        try {
            sha1 = sha1(packFile);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        plugin.getLogger().info("[pack] " + packFile.getFileName() + ": " + files.size() + " files, " + (Files.size(packFile) + 1023) / 1024
                + " KB, SHA-1 " + sha1);
        if ("self-host".equalsIgnoreCase(mode())) startServer();
    }

    /** The complete pack of the jar (every glyph): metrics are read from it. */
    public Path baseFile() {
        return baseFile;
    }

    public Path packFile() {
        return packFile;
    }

    public String sha1() {
        return sha1;
    }

    public String zipName() {
        return zipName;
    }

    public String mode() {
        return plugin.settings().packMode;
    }

    /** URL that will be sent to the client, or null when mode = none / misconfigured. */
    public URI uri() {
        return switch (mode().toLowerCase()) {
            case "url" -> URI.create(plugin.settings().packUrl);
            case "self-host" -> URI.create("http://" + plugin.settings().hostAddress + ":"
                    + plugin.settings().hostPort + "/" + zipName + "?v=" + sha1.substring(0, Math.min(8, sha1.length())));
            default -> null;
        };
    }

    /** Hash sent to the client. For mode=url the configured one wins (it must be the hash of the HOSTED file). */
    public String hash() {
        String configured = plugin.settings().packSha1;
        return "url".equalsIgnoreCase(mode()) && !configured.isBlank() ? configured : sha1;
    }

    /** False when the server does not send the pack. */
    public boolean send(Player player) {
        URI uri = uri();
        if (uri == null) return false;
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(ResourcePackInfo.resourcePackInfo(PACK_ID, uri, hash()))
                .required(plugin.settings().packRequired)
                .prompt(plugin.lang().text(player, "pack.prompt"))
                .replace(false)
                .build());
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (plugin.ready() && !"none".equalsIgnoreCase(mode()) && plugin.settings().packOnJoin) send(event.getPlayer());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (PACK_ID.equals(event.getID())) plugin.debug("[pack] " + event.getPlayer().getName() + ": " + event.getStatus());
    }

    // ------------------------------------------------------------------ self host

    private void startServer() {
        String bind = plugin.settings().hostBind;
        int port = plugin.settings().hostPort;
        try {
            server = HttpServer.create(new InetSocketAddress(bind, port), 0);
            server.createContext("/" + zipName, exchange -> {
                try (exchange; InputStream in = Files.newInputStream(packFile)) {
                    exchange.getResponseHeaders().add("Content-Type", "application/zip");
                    exchange.sendResponseHeaders(200, Files.size(packFile));
                    in.transferTo(exchange.getResponseBody());
                }
            });
            // several players may download at once: one slow connection must not hold the others
            serverPool = java.util.concurrent.Executors.newFixedThreadPool(8, r -> {
                Thread t = new Thread(r, "BookUI-pack");
                t.setDaemon(true);
                return t;
            });
            server.setExecutor(serverPool);
            server.start();
            plugin.getLogger().info("[pack] self-host serving " + uri() + " (bind " + bind + ":" + port + ")");
        } catch (IOException e) {
            plugin.getLogger().severe("[pack] cannot start self-host server on port " + port + ": " + e.getMessage());
            server = null;
        }
    }

    private void stopServer() {
        if (server != null) {
            server.stop(0);
            serverPool.shutdownNow();
            server = null;
        }
    }

    public void shutdown() {
        stopServer();
    }

    private static String sha1(Path file) throws IOException, NoSuchAlgorithmException {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        md.update(Files.readAllBytes(file));
        return HexFormat.of().formatHex(md.digest());
    }
}
