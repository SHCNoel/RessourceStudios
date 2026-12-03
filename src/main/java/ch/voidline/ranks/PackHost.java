package ch.voidline.ranks;

import com.sun.net.httpserver.HttpServer;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Optional;
import java.util.UUID;

/** Verteilt das Abzeichen-Ressourcenpaket über einen kleinen eingebauten Webserver. */
public final class PackHost {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("voidline-rank-badges".getBytes(StandardCharsets.UTF_8));

    private HttpServer server;
    private byte[] packBytes;
    private String sha1Hex;
    private boolean hintShown;

    public void start() {
        stop();
        ModConfig.ResourcePack rp = VoidlineRanks.config().resourcePack;
        try (InputStream in = PackHost.class.getResourceAsStream("/VoidlineRanks-Pack.zip")) {
            if (in == null) { VoidlineRanks.LOGGER.warn("Ressourcenpaket fehlt in der Mod!"); return; }
            packBytes = in.readAllBytes();
            Path out = VoidlineRanks.configDir().resolve("VoidlineRanks-Pack.zip");
            Files.write(out, packBytes);
            byte[] d = MessageDigest.getInstance("SHA-1").digest(packBytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            sha1Hex = sb.toString();
        } catch (Exception e) {
            VoidlineRanks.LOGGER.warn("Ressourcenpaket konnte nicht vorbereitet werden: {}", e.getMessage());
            return;
        }
        if (!rp.enabled || !rp.builtInWebserver || (rp.url != null && !rp.url.isBlank())) return;
        try {
            server = HttpServer.create(new InetSocketAddress(rp.port), 0);
            server.createContext("/", ex -> {
                try {
                    String path = ex.getRequestURI().getPath();
                    if (path.equals("/VoidlineRanks-Pack.zip")) {
                        ex.getResponseHeaders().add("Content-Type", "application/zip");
                        ex.sendResponseHeaders(200, packBytes.length);
                        try (OutputStream os = ex.getResponseBody()) { os.write(packBytes); }
                    } else {
                        byte[] msg = "VoidlineRanks Pack-Server".getBytes(StandardCharsets.UTF_8);
                        ex.sendResponseHeaders(404, msg.length);
                        try (OutputStream os = ex.getResponseBody()) { os.write(msg); }
                    }
                } finally {
                    ex.close();
                }
            });
            server.start();
            VoidlineRanks.LOGGER.info("Rang-Abzeichen-Paket läuft auf Port {} (SHA-1 {}).", rp.port, sha1Hex);
        } catch (Exception e) {
            server = null;
            VoidlineRanks.LOGGER.warn("Pack-Webserver auf Port {} konnte nicht starten: {} -> anderen Port oder resourcePack.url in config/voidlineranks.json setzen.", rp.port, e.getMessage());
        }
    }

    public void stop() {
        if (server != null) { server.stop(0); server = null; }
    }

    public void send(ServerGamePacketListenerImpl handler) {
        ModConfig.ResourcePack rp = VoidlineRanks.config().resourcePack;
        if (!rp.enabled || sha1Hex == null) return;
        String url = rp.url;
        if (url == null || url.isBlank()) {
            if (server == null) return;
            String host = rp.publicAddress;
            if (host == null || host.isBlank()) {
                host = "localhost";
                if (!hintShown) {
                    hintShown = true;
                    VoidlineRanks.LOGGER.info("resourcePack.publicAddress ist leer -> benutze localhost. Für deinen echten Server dort die Server-IP/Domain eintragen!");
                }
            }
            url = "http://" + host + ":" + rp.port + "/VoidlineRanks-Pack.zip?v=" + sha1Hex.substring(0, 8);
        }
        handler.send(new ClientboundResourcePackPushPacket(PACK_ID, url, sha1Hex, rp.force,
                Optional.of(VoidlineRanks.text(rp.prompt))));
    }
}
