package ch.voidline.ranks;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Eingefrorene Spieler werden zurückgesetzt, sobald sie laufen (umschauen geht). */
public final class Freeze {

    private static final Map<UUID, double[]> FROZEN = new ConcurrentHashMap<>();

    private Freeze() { }

    public static boolean isFrozen(UUID id) {
        return FROZEN.containsKey(id);
    }

    /** @return true = jetzt eingefroren, false = aufgetaut */
    public static boolean toggle(ServerPlayer p) {
        if (FROZEN.remove(p.getUUID()) != null) return false;
        FROZEN.put(p.getUUID(), new double[]{p.getX(), p.getY(), p.getZ()});
        return true;
    }

    /** Beim Verlassen bleibt der Status erhalten, Position wird beim nächsten Tick neu gesetzt. */
    public static void remember(ServerPlayer p, boolean ignored) {
        if (FROZEN.containsKey(p.getUUID())) FROZEN.put(p.getUUID(), new double[]{Double.NaN, 0, 0});
    }

    public static void tick(MinecraftServer server) {
        if (FROZEN.isEmpty()) return;
        for (Map.Entry<UUID, double[]> e : FROZEN.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            double[] pos = e.getValue();
            if (Double.isNaN(pos[0])) { // nach Rejoin: aktuelle Position merken
                e.setValue(new double[]{p.getX(), p.getY(), p.getZ()});
                continue;
            }
            double dx = p.getX() - pos[0], dy = p.getY() - pos[1], dz = p.getZ() - pos[2];
            if (dx * dx + dy * dy + dz * dz > 0.01) {
                AdminMenu.run(String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f", p.getScoreboardName(), pos[0], pos[1], pos[2]));
            }
        }
    }
}
