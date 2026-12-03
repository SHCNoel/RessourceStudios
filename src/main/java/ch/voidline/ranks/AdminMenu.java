package ch.voidline.ranks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.*;

/** Admin-Menü als Kisten-GUI (funktioniert ohne Client-Mod). */
public final class AdminMenu {

    enum Type { MAIN, PLAYER, RANKS }

    private AdminMenu() { }

    // ================= Menü-Klasse =================

    static final class VMenu extends ChestMenu {
        final Type type;
        final UUID target;
        final Map<Integer, UUID> heads = new HashMap<>();
        final Map<Integer, String> rankSlots = new HashMap<>();
        final boolean banArmed;
        final SimpleContainer box;

        VMenu(int id, Inventory inv, SimpleContainer box, int rows, Type type, UUID target, boolean banArmed) {
            super(rows == 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, id, inv, box, rows);
            this.box = box;
            this.type = type;
            this.target = target;
            this.banArmed = banArmed;
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput input, Player player) {
            // Nichts darf bewegt werden - Klick nur auswerten
            if (!(player instanceof ServerPlayer admin)) return;
            this.setCarried(ItemStack.EMPTY);
            this.sendAllDataToRemote();
            if (slotId < 0 || slotId >= box.getContainerSize()) return;
            if (!admin.createCommandSourceStack().checkPermission(RankCommands.PERM_ADMIN,
                    net.minecraft.server.permissions.PermissionLevel.GAMEMASTERS)) {
                admin.closeContainer();
                return;
            }
            try {
                switch (type) {
                    case MAIN -> clickMain(admin, this, slotId);
                    case PLAYER -> clickPlayer(admin, this, slotId);
                    case RANKS -> clickRanks(admin, this, slotId);
                }
            } catch (Exception e) {
                VoidlineRanks.LOGGER.error("Fehler im Admin-Menü", e);
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static void open(ServerPlayer admin, String title, int rows, Type type, UUID target, boolean banArmed,
                             java.util.function.Consumer<VMenu> fill) {
        SimpleContainer box = new SimpleContainer(rows * 9);
        admin.openMenu(new SimpleMenuProvider((id, inv, p) -> {
            VMenu m = new VMenu(id, inv, box, rows, type, target, banArmed);
            fill.accept(m);
            return m;
        }, VoidlineRanks.text(title)));
    }

    // ================= Menüs =================

    public static void openMain(ServerPlayer admin) {
        MinecraftServer s = VoidlineRanks.server();
        if (s == null) return;
        List<ServerPlayer> list = new ArrayList<>(s.getPlayerList().getPlayers());
        list.sort(Comparator.comparing(ServerPlayer::getScoreboardName, String.CASE_INSENSITIVE_ORDER));
        open(admin, "&5&lAdmin-Menü &8» &7Spieler", 6, Type.MAIN, null, false, m -> {
            int slot = 0;
            for (ServerPlayer p : list) {
                if (slot >= 45) break;
                ModConfig.RankDef r = VoidlineRanks.ranks().of(p.getUUID());
                ItemStack head = head(p);
                name(head, r.nameColor + p.getScoreboardName());
                lore(head,
                        "&7Rang: " + VoidlineRanks.ranks().prefix(r),
                        "&7Modus: &f" + modeName(p),
                        Freeze.isFrozen(p.getUUID()) ? "&b❄ Eingefroren" : "",
                        "&eKlicken zum Verwalten");
                m.box.setItem(slot, head);
                m.heads.put(slot, p.getUUID());
                slot++;
            }
            for (int i = 45; i < 54; i++) m.box.setItem(i, pane());
            m.box.setItem(45, item(Items.SUNFLOWER, "&eTag", "&7Setzt die Zeit auf Tag"));
            m.box.setItem(46, item(Items.CLOCK, "&9Nacht", "&7Setzt die Zeit auf Nacht"));
            m.box.setItem(47, item(Items.WATER_BUCKET, "&bWetter: Klar", "&7Stoppt Regen & Gewitter"));
            m.box.setItem(49, item(Items.BARRIER, "&cSchliessen"));
            m.box.setItem(53, item(Items.COMPASS, "&aAktualisieren", "&7" + list.size() + " Spieler online"));
        });
    }

    public static void openPlayer(ServerPlayer admin, ServerPlayer t, boolean banArmed) {
        ModConfig.RankDef r = VoidlineRanks.ranks().of(t.getUUID());
        boolean frozen = Freeze.isFrozen(t.getUUID());
        open(admin, "&5&lAdmin &8» &f" + t.getScoreboardName(), 3, Type.PLAYER, t.getUUID(), banArmed, m -> {
            for (int i = 0; i < 27; i++) m.box.setItem(i, pane());
            ItemStack head = head(t);
            name(head, r.nameColor + t.getScoreboardName());
            lore(head, "&7Rang: " + VoidlineRanks.ranks().prefix(r));
            m.box.setItem(4, head);
            m.box.setItem(10, item(Items.OAK_DOOR, "&6Kicken", "&7Wirft den Spieler vom Server"));
            m.box.setItem(11, banArmed
                    ? item(Items.REDSTONE_BLOCK, "&4&lWirklich bannen?", "&cNochmal klicken zum Bestätigen")
                    : item(Items.REDSTONE_BLOCK, "&cBannen", "&7Permanenter Bann", "&8(braucht Bestätigung)"));
            m.box.setItem(12, item(Items.GRASS_BLOCK, "&aSpielmodus", "&7Aktuell: &f" + modeName(t), "&eKlicken zum Wechseln"));
            m.box.setItem(13, item(Items.ENDER_PEARL, "&dHinteleportieren", "&7Du gehst zu " + t.getScoreboardName()));
            m.box.setItem(14, item(Items.ENDER_EYE, "&dHerholen", "&7" + t.getScoreboardName() + " kommt zu dir"));
            m.box.setItem(15, item(Items.GOLDEN_APPLE, "&eHeilen", "&7Leben & Hunger auffüllen"));
            m.box.setItem(16, item(Items.PACKED_ICE, frozen ? "&bAuftauen" : "&bEinfrieren",
                    frozen ? "&7Spieler kann sich wieder bewegen" : "&7Spieler kann nicht mehr laufen"));
            m.box.setItem(18, item(Items.ARROW, "&7« Zurück"));
            m.box.setItem(22, item(Items.NAME_TAG, "&5Rang ändern", "&7Aktuell: " + VoidlineRanks.ranks().prefix(r)));
        });
    }

    public static void openRanks(ServerPlayer admin, ServerPlayer t) {
        ModConfig.RankDef current = VoidlineRanks.ranks().of(t.getUUID());
        open(admin, "&5&lRang &8» &f" + t.getScoreboardName(), 3, Type.RANKS, t.getUUID(), false, m -> {
            int slot = 0;
            for (ModConfig.RankDef r : VoidlineRanks.ranks().sorted()) {
                if (slot >= 18) break;
                boolean cur = r.id.equals(current.id);
                m.box.setItem(slot, item(material(r.material), VoidlineRanks.ranks().prefix(r) + " &f" + r.name,
                        "&7ID: &f" + r.id, "&7Gewicht: &f" + r.weight,
                        cur ? "&a✔ Aktueller Rang" : "&eKlicken zum Vergeben"));
                m.rankSlots.put(slot, r.id);
                slot++;
            }
            m.box.setItem(18, item(Items.ARROW, "&7« Zurück"));
        });
    }

    // ================= Klicks =================

    private static void clickMain(ServerPlayer admin, VMenu m, int slot) {
        if (m.heads.containsKey(slot)) {
            ServerPlayer t = online(m.heads.get(slot));
            if (t == null) { admin.sendSystemMessage(VoidlineRanks.msg("player-offline")); openMain(admin); return; }
            openPlayer(admin, t, false);
            return;
        }
        switch (slot) {
            case 45 -> { run("time set day"); admin.sendSystemMessage(VoidlineRanks.msg("time-day")); }
            case 46 -> { run("time set night"); admin.sendSystemMessage(VoidlineRanks.msg("time-night")); }
            case 47 -> { run("weather clear"); admin.sendSystemMessage(VoidlineRanks.msg("weather-clear")); }
            case 49 -> admin.closeContainer();
            case 53 -> openMain(admin);
            default -> { }
        }
    }

    private static void clickPlayer(ServerPlayer admin, VMenu m, int slot) {
        if (slot == 18) { openMain(admin); return; }
        ServerPlayer t = online(m.target);
        if (t == null) { admin.sendSystemMessage(VoidlineRanks.msg("player-offline")); openMain(admin); return; }
        String name = t.getScoreboardName();
        switch (slot) {
            case 10 -> {
                admin.closeContainer();
                run("kick " + name + " " + VoidlineRanks.raw("kick-reason"));
                say(admin, "kicked", name);
                VoidlineRanks.LOGGER.info("{} hat {} gekickt.", admin.getScoreboardName(), name);
            }
            case 11 -> {
                if (!admin.createCommandSourceStack().checkPermission(RankCommands.PERM_BAN,
                        net.minecraft.server.permissions.PermissionLevel.ADMINS)) {
                    admin.sendSystemMessage(VoidlineRanks.msg("no-permission"));
                    return;
                }
                if (!m.banArmed) { openPlayer(admin, t, true); return; }
                admin.closeContainer();
                run("ban " + name + " " + VoidlineRanks.config().banReason + " (von " + admin.getScoreboardName() + ")");
                say(admin, "banned", name);
                VoidlineRanks.LOGGER.info("{} hat {} gebannt.", admin.getScoreboardName(), name);
            }
            case 12 -> {
                String next = t.isSpectator() ? "survival" : t.isCreative() ? "spectator" : "creative";
                run("gamemode " + next + " " + name);
                admin.sendSystemMessage(VoidlineRanks.text(VoidlineRanks.raw("prefix")
                        + VoidlineRanks.raw("gamemode").replace("{player}", name).replace("{mode}", modeLabel(next))));
                openPlayer(admin, t, false);
            }
            case 13 -> { admin.closeContainer(); run("tp " + admin.getScoreboardName() + " " + name); say(admin, "tp-to", name); }
            case 14 -> { admin.closeContainer(); run("tp " + name + " " + admin.getScoreboardName()); say(admin, "tp-here", name); }
            case 15 -> {
                run("effect give " + name + " minecraft:instant_health 1 10 true");
                run("effect give " + name + " minecraft:saturation 1 20 true");
                say(admin, "healed", name);
            }
            case 16 -> {
                if (Freeze.toggle(t)) {
                    say(admin, "frozen", name);
                    t.sendSystemMessage(VoidlineRanks.msg("you-frozen"));
                } else {
                    say(admin, "unfrozen", name);
                    t.sendSystemMessage(VoidlineRanks.msg("you-unfrozen"));
                }
                openPlayer(admin, t, false);
            }
            case 22 -> {
                if (!admin.createCommandSourceStack().checkPermission(RankCommands.PERM_MANAGE,
                        net.minecraft.server.permissions.PermissionLevel.ADMINS)) {
                    admin.sendSystemMessage(VoidlineRanks.msg("no-permission"));
                    return;
                }
                openRanks(admin, t);
            }
            default -> { }
        }
    }

    private static void clickRanks(ServerPlayer admin, VMenu m, int slot) {
        ServerPlayer t = online(m.target);
        if (slot == 18) {
            if (t != null) openPlayer(admin, t, false); else openMain(admin);
            return;
        }
        String id = m.rankSlots.get(slot);
        if (id == null) return;
        if (!admin.createCommandSourceStack().checkPermission(RankCommands.PERM_MANAGE,
                net.minecraft.server.permissions.PermissionLevel.ADMINS)) {
            admin.sendSystemMessage(VoidlineRanks.msg("no-permission"));
            return;
        }
        if (t == null) { admin.sendSystemMessage(VoidlineRanks.msg("player-offline")); openMain(admin); return; }
        ModConfig.RankDef r = VoidlineRanks.ranks().byId(id);
        if (r == null) return;
        VoidlineRanks.ranks().setRank(t.getUUID(), t.getScoreboardName(), r);
        String pre = VoidlineRanks.ranks().prefix(r);
        admin.sendSystemMessage(VoidlineRanks.text(VoidlineRanks.raw("prefix")
                + VoidlineRanks.raw("rank-set").replace("{player}", t.getScoreboardName()).replace("{rank}", pre)));
        if (t != admin) t.sendSystemMessage(VoidlineRanks.text(VoidlineRanks.raw("prefix") + VoidlineRanks.raw("rank-received").replace("{rank}", pre)));
        openPlayer(admin, t, false);
    }

    // ================= Helfer =================

    static void run(String command) {
        MinecraftServer s = VoidlineRanks.server();
        if (s == null) return;
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void say(ServerPlayer admin, String key, String player) {
        admin.sendSystemMessage(VoidlineRanks.text(VoidlineRanks.raw("prefix") + VoidlineRanks.raw(key).replace("{player}", player)));
    }

    private static ServerPlayer online(UUID id) {
        MinecraftServer s = VoidlineRanks.server();
        return s == null || id == null ? null : s.getPlayerList().getPlayer(id);
    }

    private static String modeName(ServerPlayer p) {
        if (p.isSpectator()) return "Zuschauer";
        if (p.isCreative()) return "Kreativ";
        return "Survival";
    }

    private static String modeLabel(String mode) {
        return switch (mode) {
            case "creative" -> "Kreativ";
            case "spectator" -> "Zuschauer";
            default -> "Survival";
        };
    }

    private static Item material(String id) {
        try {
            Item it = BuiltInRegistries.ITEM.getValue(Identifier.parse(id == null ? "minecraft:paper" : id));
            return it == Items.AIR ? Items.PAPER : it;
        } catch (Exception e) {
            return Items.PAPER;
        }
    }

    private static ItemStack head(ServerPlayer p) {
        ItemStack s = new ItemStack(Items.PLAYER_HEAD);
        s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
        return s;
    }

    private static ItemStack pane() {
        return item(Items.GRAY_STAINED_GLASS_PANE, " ");
    }

    private static ItemStack item(Item item, String name, String... lore) {
        ItemStack s = new ItemStack(item);
        name(s, name);
        lore(s, lore);
        return s;
    }

    private static void name(ItemStack s, String name) {
        s.set(DataComponents.CUSTOM_NAME, Component.literal(VoidlineRanks.color(name)).withStyle(st -> st.withItalic(false)));
    }

    private static void lore(ItemStack s, String... lines) {
        if (lines.length == 0) return;
        List<Component> l = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isEmpty()) continue;
            l.add(Component.literal(VoidlineRanks.color(line)).withStyle(st -> st.withItalic(false)));
        }
        s.set(DataComponents.LORE, new ItemLore(l));
    }
}
