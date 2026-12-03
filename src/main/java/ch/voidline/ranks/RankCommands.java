package ch.voidline.ranks;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;

import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class RankCommands {

    public static final Identifier PERM_ADMIN = Identifier.fromNamespaceAndPath("voidline", "admin");
    public static final Identifier PERM_BAN = Identifier.fromNamespaceAndPath("voidline", "ban");
    public static final Identifier PERM_MANAGE = Identifier.fromNamespaceAndPath("voidline", "rank_manage");

    private static final SuggestionProvider<CommandSourceStack> PLAYERS = (ctx, b) ->
            SharedSuggestionProvider.suggest(ctx.getSource().getServer().getPlayerList().getPlayerNamesArray(), b);
    private static final SuggestionProvider<CommandSourceStack> RANKS = (ctx, b) ->
            SharedSuggestionProvider.suggest(VoidlineRanks.ranks().sorted().stream().map(r -> r.id), b);

    private RankCommands() { }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        var rang = literal("rang")
                .executes(RankCommands::help)
                .then(literal("list").executes(RankCommands::list))
                .then(literal("info")
                        .executes(ctx -> info(ctx, null))
                        .then(argument("spieler", StringArgumentType.word()).suggests(PLAYERS)
                                .executes(ctx -> info(ctx, StringArgumentType.getString(ctx, "spieler")))))
                .then(literal("set")
                        .requires(PermissionPredicates.require(PERM_MANAGE, PermissionLevel.ADMINS))
                        .then(argument("spieler", StringArgumentType.word()).suggests(PLAYERS)
                                .then(argument("rang", StringArgumentType.word()).suggests(RANKS)
                                        .executes(RankCommands::set))))
                .then(literal("reload")
                        .requires(PermissionPredicates.require(PERM_MANAGE, PermissionLevel.ADMINS))
                        .executes(RankCommands::reload));
        d.register(rang);
        d.register(literal("rank").redirect(d.getRoot().getChild("rang")));

        var admin = literal("admin")
                .requires(PermissionPredicates.require(PERM_ADMIN, PermissionLevel.GAMEMASTERS))
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    AdminMenu.openMain(p);
                    return 1;
                });
        d.register(admin);
        d.register(literal("am").requires(PermissionPredicates.require(PERM_ADMIN, PermissionLevel.GAMEMASTERS))
                .redirect(d.getRoot().getChild("admin")));
    }

    private static void send(CommandContext<CommandSourceStack> ctx, Component c) {
        ctx.getSource().sendSystemMessage(c);
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        send(ctx, VoidlineRanks.text("&5&lVoidline Ränge &8(" + VoidlineRanks.VERSION + ")"));
        send(ctx, VoidlineRanks.text("&d/rang list &7- alle Ränge anzeigen"));
        send(ctx, VoidlineRanks.text("&d/rang info [spieler] &7- Rang eines Spielers"));
        send(ctx, VoidlineRanks.text("&d/rang set <spieler> <rang> &7- Rang vergeben"));
        send(ctx, VoidlineRanks.text("&d/rang reload &7- Konfiguration neu laden"));
        send(ctx, VoidlineRanks.text("&d/admin &7- Admin-Menü öffnen"));
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        send(ctx, VoidlineRanks.msg("rank-list-header"));
        for (ModConfig.RankDef r : VoidlineRanks.ranks().sorted()) {
            send(ctx, VoidlineRanks.text(" &8- " + VoidlineRanks.ranks().prefix(r) + " &7" + r.name + " &8(" + r.id + ", Gewicht " + r.weight + ")"));
        }
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx, String name) {
        UUID id;
        String shown;
        if (name == null) {
            ServerPlayer self = ctx.getSource().getPlayer();
            if (self == null) { send(ctx, VoidlineRanks.msg("player-not-found")); return 0; }
            id = self.getUUID();
            shown = self.getScoreboardName();
        } else {
            ServerPlayer t = ctx.getSource().getServer().getPlayerList().getPlayerByName(name);
            id = t != null ? t.getUUID() : VoidlineRanks.ranks().findByName(name);
            shown = t != null ? t.getScoreboardName() : name;
        }
        if (id == null) { send(ctx, VoidlineRanks.msg("player-not-found")); return 0; }
        ModConfig.RankDef r = VoidlineRanks.ranks().of(id);
        send(ctx, VoidlineRanks.text(VoidlineRanks.raw("prefix") + VoidlineRanks.raw("rank-info")
                .replace("{player}", shown).replace("{rank}", VoidlineRanks.ranks().prefix(r))));
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "spieler");
        String rankId = StringArgumentType.getString(ctx, "rang");
        ServerPlayer t = ctx.getSource().getServer().getPlayerList().getPlayerByName(name);
        UUID id = t != null ? t.getUUID() : VoidlineRanks.ranks().findByName(name);
        if (id == null) { send(ctx, VoidlineRanks.msg("player-not-found")); return 0; }
        ModConfig.RankDef r = VoidlineRanks.ranks().byId(rankId);
        if (r == null) {
            send(ctx, VoidlineRanks.text(VoidlineRanks.raw("prefix") + VoidlineRanks.raw("rank-not-found").replace("{rank}", rankId)));
            return 0;
        }
        String shown = t != null ? t.getScoreboardName() : name;
        VoidlineRanks.ranks().setRank(id, shown, r);
        String pre = VoidlineRanks.ranks().prefix(r);
        send(ctx, VoidlineRanks.text(VoidlineRanks.raw("prefix") + VoidlineRanks.raw("rank-set").replace("{player}", shown).replace("{rank}", pre)));
        if (t != null && t != ctx.getSource().getPlayer()) {
            t.sendSystemMessage(VoidlineRanks.text(VoidlineRanks.raw("prefix") + VoidlineRanks.raw("rank-received").replace("{rank}", pre)));
        }
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        VoidlineRanks.reload();
        VoidlineRanks.pack().start();
        send(ctx, VoidlineRanks.msg("reloaded"));
        return 1;
    }
}
