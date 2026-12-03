package ch.voidline.ranks;

import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionNode;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class RankManager implements PermissionEvents.OnRequest {

    public static final class PlayerEntry {
        public String name;
        public String rank;
        PlayerEntry() { }
        PlayerEntry(String name, String rank) { this.name = name; this.rank = rank; }
    }

    private final Map<String, ModConfig.RankDef> ranks = new LinkedHashMap<>();
    private final Map<String, Set<String>> effectivePerms = new HashMap<>();
    private Map<UUID, PlayerEntry> players = new ConcurrentHashMap<>();
    private String defaultRank = "spieler";
    private boolean badges = true;
    private Path dataFile;

    public void load(ModConfig cfg) {
        ranks.clear();
        for (ModConfig.RankDef r : cfg.ranks) {
            if (r.id == null) continue;
            r.id = r.id.toLowerCase(Locale.ROOT);
            ranks.put(r.id, r);
        }
        defaultRank = cfg.defaultRank == null ? "spieler" : cfg.defaultRank.toLowerCase(Locale.ROOT);
        if (!ranks.containsKey(defaultRank)) {
            ranks.put(defaultRank, new ModConfig.RankDef(defaultRank, "Spieler", null, "&7[Spieler]", "&7", 0, "minecraft:paper", null));
        }
        badges = !"text".equalsIgnoreCase(cfg.prefixStyle);

        effectivePerms.clear();
        for (ModConfig.RankDef r : ranks.values()) effectivePerms.put(r.id, collect(r));

        dataFile = VoidlineRanks.configDir().resolve("voidlineranks-players.json");
        players = new ConcurrentHashMap<>();
        try {
            if (Files.exists(dataFile)) {
                try (Reader rd = Files.newBufferedReader(dataFile, StandardCharsets.UTF_8)) {
                    Map<String, PlayerEntry> m = ModConfig.GSON.fromJson(rd, new TypeToken<Map<String, PlayerEntry>>() { }.getType());
                    if (m != null) m.forEach((k, v) -> {
                        try { players.put(UUID.fromString(k), v); } catch (IllegalArgumentException ignored) { }
                    });
                }
            }
        } catch (Exception e) {
            VoidlineRanks.LOGGER.error("voidlineranks-players.json konnte nicht gelesen werden: {}", e.getMessage());
        }

        MinecraftServer s = VoidlineRanks.server();
        if (s != null) for (ServerPlayer p : s.getPlayerList().getPlayers()) applyTeam(p);
    }

    private Set<String> collect(ModConfig.RankDef rank) {
        Deque<ModConfig.RankDef> chain = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        ModConfig.RankDef cur = rank;
        while (cur != null && seen.add(cur.id)) {
            chain.push(cur);
            cur = cur.inherits == null ? null : ranks.get(cur.inherits.toLowerCase(Locale.ROOT));
        }
        Set<String> out = new HashSet<>();
        for (ModConfig.RankDef r : chain) {
            if (r.permissions == null) continue;
            for (String p : r.permissions) {
                if (p == null || p.isBlank()) continue;
                if (p.startsWith("-")) out.remove(p.substring(1)); else out.add(p);
            }
        }
        return out;
    }

    private void save() {
        Map<String, PlayerEntry> m = new TreeMap<>();
        players.forEach((k, v) -> m.put(k.toString(), v));
        ModConfig.save(dataFile, m);
    }

    // ---------- Abfragen ----------

    public List<ModConfig.RankDef> sorted() {
        List<ModConfig.RankDef> l = new ArrayList<>(ranks.values());
        l.sort((a, b) -> Integer.compare(b.weight, a.weight));
        return l;
    }

    public ModConfig.@Nullable RankDef byId(String id) {
        return id == null ? null : ranks.get(id.toLowerCase(Locale.ROOT));
    }

    public ModConfig.RankDef of(UUID uuid) {
        PlayerEntry e = players.get(uuid);
        ModConfig.RankDef r = e == null ? null : ranks.get(e.rank);
        return r != null ? r : ranks.get(defaultRank);
    }

    public @Nullable UUID findByName(String name) {
        for (Map.Entry<UUID, PlayerEntry> e : players.entrySet()) {
            if (e.getValue().name != null && e.getValue().name.equalsIgnoreCase(name)) return e.getKey();
        }
        return null;
    }

    public @Nullable String knownName(UUID id) {
        PlayerEntry e = players.get(id);
        return e == null ? null : e.name;
    }

    /** Der Prefix, so wie er angezeigt wird (Abzeichen oder Text). */
    public String prefix(ModConfig.RankDef r) {
        if (badges && r.badge != null && !r.badge.isEmpty()) return "&f" + r.badge + "&r";
        return r.prefix == null ? "" : r.prefix;
    }

    public boolean has(UUID uuid, String perm) {
        Set<String> s = effectivePerms.get(of(uuid).id);
        return s != null && (s.contains(perm) || s.contains("*"));
    }

    // ---------- Ändern ----------

    public void setRank(UUID uuid, String name, ModConfig.RankDef rank) {
        players.put(uuid, new PlayerEntry(name, rank.id));
        save();
        MinecraftServer s = VoidlineRanks.server();
        if (s != null) {
            ServerPlayer p = s.getPlayerList().getPlayer(uuid);
            if (p != null) {
                applyTeam(p);
                s.getPlayerList().sendPlayerPermissionLevel(p); // Befehle/Tab-Vervollständigung neu schicken
            }
        }
    }

    public void onJoin(ServerPlayer p) {
        PlayerEntry e = players.get(p.getUUID());
        String name = p.getScoreboardName();
        if (e == null) {
            players.put(p.getUUID(), new PlayerEntry(name, defaultRank));
            save();
        } else if (!name.equals(e.name)) {
            e.name = name;
            save();
        }
        applyTeam(p);
    }

    /** Scoreboard-Team pro Rang: Prefix in Tabliste + über dem Kopf, Sortierung nach Gewicht. */
    public void applyTeam(ServerPlayer p) {
        MinecraftServer s = VoidlineRanks.server();
        if (s == null) return;
        Scoreboard sb = s.getScoreboard();
        ModConfig.RankDef r = of(p.getUUID());
        String teamName = String.format("vr%03d_%s", Math.max(0, 999 - r.weight), r.id);
        if (teamName.length() > 16) teamName = teamName.substring(0, 16);
        PlayerTeam team = sb.getPlayerTeam(teamName);
        if (team == null) team = sb.addPlayerTeam(teamName);
        team.setPlayerPrefix(VoidlineRanks.text(prefix(r) + " "));
        ChatFormatting fmt = colorOf(r.nameColor);
        if (fmt != null) team.setColor(fmt);
        sb.addPlayerToTeam(p.getScoreboardName(), team);
    }

    private static @Nullable ChatFormatting colorOf(String code) {
        if (code == null) return null;
        String c = VoidlineRanks.color(code);
        for (int i = c.length() - 2; i >= 0; i--) {
            if (c.charAt(i) == '§') {
                ChatFormatting f = ChatFormatting.getByCode(c.charAt(i + 1));
                if (f != null && f.isColor()) return f;
            }
        }
        return null;
    }

    public Component formatChat(ServerPlayer p, String message) {
        ModConfig.RankDef r = of(p.getUUID());
        String msg = message.replace('§', '&');
        if (has(p.getUUID(), "voidline:chatcolor")) msg = VoidlineRanks.color(msg);
        else msg = msg.replace("&", "&​"); // keine Farbcodes für normale Spieler
        String fmt = VoidlineRanks.config().chatFormat;
        String line = VoidlineRanks.color(fmt
                .replace("{prefix}", prefix(r))
                .replace("{namecolor}", r.nameColor == null ? "" : r.nameColor)
                .replace("{rank}", r.name == null ? r.id : r.name)
                .replace("{name}", p.getScoreboardName()));
        int at = line.indexOf("{message}");
        if (at < 0) return Component.literal(line + " " + msg);
        return Component.literal(line.substring(0, at) + msg + line.substring(at + "{message}".length()));
    }

    // ---------- Fabric Permission API ----------

    @Override
    @SuppressWarnings("unchecked")
    public <T> @Nullable T handlePermissionRequest(PermissionContext context, PermissionNode<T> permission) {
        if (context.type() != PermissionContext.Type.PLAYER) return null;
        if (permission.codec() != Codec.BOOL) return null;
        if (has(context.uuid(), permission.key().toString())) return permission.cast(Boolean.TRUE);
        return null;
    }
}
