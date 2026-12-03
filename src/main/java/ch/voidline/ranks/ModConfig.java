package ch.voidline.ranks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** config/voidlineranks.json - wird beim ersten Start mit Standardwerten erstellt. */
public final class ModConfig {

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final class RankDef {
        public String id;
        public String name;
        public String badge;
        public String prefix;
        public String nameColor = "&f";
        public int weight;
        public String material = "minecraft:paper";
        public String inherits;
        public List<String> permissions = new ArrayList<>();

        RankDef() { }

        RankDef(String id, String name, String badge, String prefix, String nameColor, int weight,
                String material, String inherits, String... perms) {
            this.id = id; this.name = name; this.badge = badge; this.prefix = prefix; this.nameColor = nameColor;
            this.weight = weight; this.material = material; this.inherits = inherits;
            this.permissions = new ArrayList<>(List.of(perms));
        }
    }

    public static final class ResourcePack {
        public boolean enabled = true;
        public boolean builtInWebserver = true;
        public int port = 8164;
        public String publicAddress = "";
        public String url = "";
        public boolean force = false;
        public String prompt = "&5Voidline &7braucht ein kleines Paket für die Rang-Abzeichen.";
    }

    public String _info = "Farbcodes mit & (z.B. &a, &l). prefixStyle: badge = Pixel-Abzeichen, text = normale Text-Prefixe. Nach Änderungen: /rang reload";
    public String defaultRank = "spieler";
    public String prefixStyle = "badge";
    public boolean chatFormatEnabled = true;
    public String chatFormat = "{prefix} {namecolor}{name}&8: &f{message}";
    public String banReason = "Gebannt von einem Admin";
    public ResourcePack resourcePack = new ResourcePack();
    public List<RankDef> ranks = new ArrayList<>();
    public Map<String, String> messages = new LinkedHashMap<>();

    static ModConfig defaults() {
        ModConfig c = new ModConfig();
        c.ranks.add(new RankDef("spieler", "Spieler", "", "&7[Spieler]", "&7", 0, "minecraft:white_wool", null));
        c.ranks.add(new RankDef("vip", "VIP", "", "&a[VIP]", "&a", 10, "minecraft:emerald", "spieler", "voidline:chatcolor"));
        c.ranks.add(new RankDef("vipplus", "VIP+", "", "&2[VIP&6+&2]", "&2", 20, "minecraft:emerald_block", "vip"));
        c.ranks.add(new RankDef("mvp", "MVP", "", "&b[MVP]", "&b", 30, "minecraft:diamond", "vipplus"));
        c.ranks.add(new RankDef("tiktok", "TikTok", "", "&8[&bTik&dTok&8]", "&f", 35, "minecraft:music_disc_cat", "mvp"));
        c.ranks.add(new RankDef("twitch", "Twitch", "", "&5[Twitch]", "&d", 36, "minecraft:purple_dye", "mvp"));
        c.ranks.add(new RankDef("youtube", "YouTube", "", "&c[YouTube]", "&c", 37, "minecraft:red_dye", "mvp"));
        c.ranks.add(new RankDef("builder", "Builder", "", "&6[Builder]", "&6", 40, "minecraft:bricks", "vip"));
        c.ranks.add(new RankDef("helfer", "Helfer", "", "&a[Helfer]", "&a", 50, "minecraft:lime_dye", "vip"));
        c.ranks.add(new RankDef("moderator", "Moderator", "", "&9[Mod]", "&9", 60, "minecraft:iron_sword", "helfer", "voidline:admin"));
        c.ranks.add(new RankDef("dev", "Developer", "", "&3[Dev]", "&3", 70, "minecraft:command_block", "moderator"));
        c.ranks.add(new RankDef("admin", "Admin", "", "&c[Admin]", "&c", 90, "minecraft:diamond_sword", "dev", "voidline:rank_manage", "voidline:ban"));
        c.ranks.add(new RankDef("owner", "Owner", "", "&6&l[Owner]", "&e", 100, "minecraft:nether_star", "admin"));

        Map<String, String> m = c.messages;
        m.put("prefix", "&8[&5Voidline&8] &7");
        m.put("no-permission", "&cDafür hast du keine Rechte.");
        m.put("player-not-found", "&cSpieler nicht gefunden (muss online sein oder schon mal auf dem Server gewesen sein).");
        m.put("player-offline", "&cDer Spieler ist nicht mehr online.");
        m.put("rank-not-found", "&cRang &f{rank} &cgibt es nicht. &7/rang list");
        m.put("rank-set", "&f{player} &7hat jetzt den Rang {rank}&7.");
        m.put("rank-received", "&7Du hast den Rang {rank} &7bekommen!");
        m.put("rank-info", "&f{player} &7hat den Rang {rank}&7.");
        m.put("rank-list-header", "&7Alle Ränge:");
        m.put("reloaded", "&aKonfiguration neu geladen.");
        m.put("kick-reason", "Du wurdest von einem Admin gekickt.");
        m.put("kicked", "&f{player} &7wurde gekickt.");
        m.put("banned", "&f{player} &7wurde gebannt.");
        m.put("gamemode", "&f{player} &7ist jetzt im Modus &f{mode}&7.");
        m.put("tp-to", "&7Du wurdest zu &f{player} &7teleportiert.");
        m.put("tp-here", "&f{player} &7wurde zu dir geholt.");
        m.put("healed", "&f{player} &7wurde geheilt.");
        m.put("frozen", "&f{player} &7wurde eingefroren.");
        m.put("unfrozen", "&f{player} &7wurde aufgetaut.");
        m.put("you-frozen", "&bDu wurdest eingefroren.");
        m.put("you-unfrozen", "&aDu kannst dich wieder bewegen.");
        m.put("time-day", "&7Zeit auf &eTag &7gesetzt.");
        m.put("time-night", "&7Zeit auf &9Nacht &7gesetzt.");
        m.put("weather-clear", "&7Wetter auf &bklar &7gesetzt.");
        return c;
    }

    static ModConfig load(Path file) {
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    ModConfig c = GSON.fromJson(r, ModConfig.class);
                    if (c != null) {
                        ModConfig d = defaults();
                        if (c.ranks == null || c.ranks.isEmpty()) c.ranks = d.ranks;
                        if (c.messages == null) c.messages = new LinkedHashMap<>();
                        d.messages.forEach(c.messages::putIfAbsent); // neue Texte ergänzen
                        if (c.resourcePack == null) c.resourcePack = new ResourcePack();
                        return c;
                    }
                }
            }
        } catch (Exception e) {
            VoidlineRanks.LOGGER.error("voidlineranks.json ist kaputt - benutze Standardwerte: {}", e.getMessage());
            return defaults();
        }
        ModConfig c = defaults();
        save(file, c);
        return c;
    }

    static void save(Path file, Object obj) {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(obj, w);
            }
        } catch (Exception e) {
            VoidlineRanks.LOGGER.error("Konnte {} nicht speichern: {}", file, e.getMessage());
        }
    }
}
