package ch.voidline.ranks;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class VoidlineRanks implements ModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger("VoidlineRanks");
    public static final String VERSION = "v3";

    private static ModConfig config;
    private static RankManager ranks;
    private static PackHost pack;
    private static MinecraftServer server;

    public static Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
    public static ModConfig config() { return config; }
    public static RankManager ranks() { return ranks; }
    public static PackHost pack() { return pack; }
    public static MinecraftServer server() { return server; }

    @Override
    public void onInitialize() {
        reload();

        PermissionEvents.ON_REQUEST.register(ranks);
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, selection) -> RankCommands.register(dispatcher));

        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            pack.start();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            pack.stop();
            server = null;
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
            ServerPlayer p = handler.player;
            ranks.onJoin(p);
            pack.send(handler);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> Freeze.remember(handler.player, false));

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, bound) -> {
            if (!config.chatFormatEnabled) return true;
            String raw = message.signedContent();
            Component line = ranks.formatChat(sender, raw);
            server.getPlayerList().broadcastSystemMessage(line, false);
            LOGGER.info("[Chat] {}: {}", sender.getScoreboardName(), raw);
            return false; // eigene, formatierte Nachricht statt der normalen
        });

        ServerTickEvents.END_SERVER_TICK.register(Freeze::tick);

        LOGGER.info("VoidlineRanks {} geladen - {} Ränge.", VERSION, config.ranks.size());
    }

    public static void reload() {
        config = ModConfig.load(configDir().resolve("voidlineranks.json"));
        if (ranks == null) ranks = new RankManager();
        ranks.load(config);
        if (pack == null) pack = new PackHost();
    }

    /** &-Farbcodes in §-Codes umwandeln (Minecraft zeigt die direkt farbig an). */
    public static String color(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length() && "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(s.charAt(i + 1)) >= 0) {
                b.append('§').append(Character.toLowerCase(s.charAt(++i)));
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    public static Component text(String s) {
        return Component.literal(color(s));
    }

    public static Component msg(String key) {
        String p = config.messages.getOrDefault("prefix", "");
        return text(p + config.messages.getOrDefault(key, key));
    }

    public static String raw(String key) {
        return config.messages.getOrDefault(key, key);
    }
}
