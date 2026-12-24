package dev.phantom.cycle;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.Executors;

/**
 * Keeps both resource packs inside the plugin jar:
 *  - Java pack: served by a tiny built-in web server (or by your own URL), sent to Java players on join.
 *  - Bedrock pack: copied into plugins/Geyser-Spigot/packs/ so Geyser offers it to Bedrock players.
 */
public final class PackHost {
    private final SmpPlugin plugin;
    private byte[] javaPack;
    private byte[] sha1;
    private String url;
    private HttpServer server;

    public PackHost(SmpPlugin plugin) { this.plugin = plugin; }

    public String url() { return url; }

    public byte[] sha1() { return sha1; }

    private byte[] read(String path) {
        try (InputStream in = plugin.getResource(path)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) { return null; }
    }

    public void start() {
        javaPack = read("packs/java-pack.zip");
        if (javaPack != null) {
            try { sha1 = MessageDigest.getInstance("SHA-1").digest(javaPack); } catch (Exception ignored) {}
        }
        installBedrockPack();

        var cfg = plugin.getConfig();
        if (javaPack == null || sha1 == null) return;

        if (cfg.getBoolean("resource-pack.host.enabled", false)) {
            String addr = cfg.getString("resource-pack.host.public-address", "");
            int port = cfg.getInt("resource-pack.host.port", 8123);
            if (addr == null || addr.isBlank()) {
                plugin.getLogger().warning("resource-pack.host.public-address is empty - set it to your server's public IP/domain.");
                return;
            }
            try {
                server = HttpServer.create(new InetSocketAddress(port), 0);
                server.createContext("/pack.zip", ex -> {
                    ex.getResponseHeaders().add("Content-Type", "application/zip");
                    ex.sendResponseHeaders(200, javaPack.length);
                    try (OutputStream os = ex.getResponseBody()) { os.write(javaPack); }
                });
                server.setExecutor(Executors.newFixedThreadPool(2));
                server.start();
                url = "http://" + addr + ":" + port + "/pack.zip";
                plugin.getLogger().info("Serving the Java resource pack at " + url + " (port " + port + " must be open).");
            } catch (IOException e) {
                plugin.getLogger().warning("Could not start the pack web server on port " + port + ": " + e.getMessage());
            }
        } else {
            String u = cfg.getString("resource-pack.url", "");
            if (u != null && !u.isBlank()) url = u; // you host the same zip yourself; the hash is computed from the embedded copy
        }
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    /** Drops the Bedrock pack into Geyser's packs folder if Geyser is installed. */
    private void installBedrockPack() {
        if (!plugin.getConfig().getBoolean("resource-pack.install-bedrock-pack", true)) return;
        byte[] pack = read("packs/bedrock-pack.mcpack");
        Path geyser = plugin.getDataFolder().getParentFile().toPath().resolve("Geyser-Spigot");
        if (pack == null || !Files.isDirectory(geyser)) return;
        try {
            Path dir = geyser.resolve("packs");
            Files.createDirectories(dir);
            Path out = dir.resolve("ErrorSMPspecial-Bedrock.mcpack");
            if (!Files.exists(out) || !Arrays.equals(Files.readAllBytes(out), pack)) {
                Files.write(out, pack);
                plugin.getLogger().info("Installed the Bedrock resource pack into Geyser's packs folder (restart Geyser to load it).");
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Could not install the Bedrock pack: " + e.getMessage());
        }
    }
}
