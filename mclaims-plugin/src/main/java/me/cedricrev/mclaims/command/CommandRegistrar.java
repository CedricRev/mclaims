package me.cedricrev.mclaims.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mseries.core.command.CommandActor;
import me.cedricrev.mseries.core.command.CommandService;
import org.bukkit.entity.Player;
import org.incendo.cloud.Command;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.parser.standard.IntegerParser;
import org.incendo.cloud.parser.standard.StringParser;

public final class CommandRegistrar {

    private final CommandManager<CommandActor> manager;
    private final Settings.CommandRules rules;
    private final ClaimCommands playerCommands;
    private final AdminCommands adminCommands;
    private final LocaleManager locales;

    public CommandRegistrar(CommandService service, Settings.CommandRules rules,
                            ClaimCommands playerCommands, AdminCommands adminCommands,
                            LocaleManager locales) {
        this.manager = service.manager();
        this.rules = rules;
        this.playerCommands = playerCommands;
        this.adminCommands = adminCommands;
        this.locales = locales;
    }

    public void registerAll() {
        List<String> roots = new ArrayList<>();
        roots.add("mclaims");
        for (String shortRoot : List.of("c", "claim", "claims")) {
            if (this.rules.isAliasEnabled(shortRoot, false)) {
                roots.add(shortRoot);
            }
        }
        for (String root : roots) {
            registerRootTree(root);
        }
        registerLegacyGpAliases();
    }

    private void registerRootTree(String root) {
        reg(this.manager.commandBuilder(root)
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::openMenu)));

        reg(this.manager.commandBuilder(root)
                .literal("new")
                .permission(Permissions.USE)
                .optional("radius", IntegerParser.integerParser(2, 128))
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.quickClaim(p, ctx.<Integer>optional("radius").orElse(null)))));

        if ("claim".equals(root)) {
            reg(this.manager.commandBuilder(root)
                    .permission(Permissions.USE)
                    .required("radius", IntegerParser.integerParser(2, 128))
                    .handler(ctx -> withPlayer(ctx.sender(), p ->
                            this.playerCommands.quickClaim(p, ctx.get("radius")))));
        }

        reg(this.manager.commandBuilder(root)
                .literal("list", "my")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::myClaims)));

        reg(this.manager.commandBuilder(root)
                .literal("grow", "extend")
                .permission(Permissions.USE)
                .optional("blocks", IntegerParser.integerParser(-256, 256))
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.grow(p, ctx.<Integer>optional("blocks").orElse(null)))));

        reg(this.manager.commandBuilder(root)
                .literal("scrollresize", "scroll")
                .permission(Permissions.SCROLL_RESIZE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::scrollResize)));

        reg(this.manager.commandBuilder(root)
                .literal("merge")
                .permission(Permissions.MERGE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::merge)));

        reg(this.manager.commandBuilder(root)
                .literal("tp", "teleport")
                .permission(Permissions.TELEPORT)
                .optional("claim", StringParser.greedyStringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.teleport(p, ctx.<String>optional("claim").orElse(null)))));

        reg(this.manager.commandBuilder(root)
                .literal("setspawn")
                .permission(Permissions.TELEPORT)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::setSpawn)));

        reg(this.manager.commandBuilder(root)
                .literal("info", "check")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::info)));

        reg(this.manager.commandBuilder(root)
                .literal("nearby")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::nearby)));

        reg(this.manager.commandBuilder(root)
                .literal("visual", "glow")
                .permission(Permissions.USE)
                .optional("state", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.visual(p, ctx.<String>optional("state").orElse(null)))));

        reg(this.manager.commandBuilder(root)
                .literal("name", "rename")
                .permission(Permissions.USE)
                .required("name", StringParser.greedyStringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.rename(p, ctx.get("name")))));

        reg(this.manager.commandBuilder(root)
                .literal("alerts")
                .permission(Permissions.USE)
                .optional("state", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.toggleAlerts(p, ctx.<String>optional("state").orElse(null)))));

        reg(this.manager.commandBuilder(root)
                .literal("stuck", "trapped")
                .permission(Permissions.TRAPPED)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::stuck)));

        reg(this.manager.commandBuilder(root)
                .literal("abandon", "del")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::abandon)));

        reg(this.manager.commandBuilder(root)
                .literal("abandonall")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::abandonAll)));

        reg(this.manager.commandBuilder(root)
                .literal("abandontoplevel")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::abandonTopLevel)));

        reg(this.manager.commandBuilder(root)
                .literal("trust", "add")
                .permission(Permissions.USE)
                .optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.BUILD))));

        reg(this.manager.commandBuilder(root)
                .literal("containertrust")
                .permission(Permissions.USE)
                .optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.CONTAINER))));

        reg(this.manager.commandBuilder(root)
                .literal("accesstrust")
                .permission(Permissions.USE)
                .optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.ACCESS))));

        reg(this.manager.commandBuilder(root)
                .literal("permissiontrust", "managetrust")
                .permission(Permissions.USE)
                .optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.MANAGE))));

        reg(this.manager.commandBuilder(root)
                .literal("neighbortrust")
                .permission(Permissions.USE)
                .optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.NEIGHBOR))));

        reg(this.manager.commandBuilder(root)
                .literal("untrust", "remove")
                .permission(Permissions.USE)
                .required("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.untrust(p, ctx.get("target")))));

        reg(this.manager.commandBuilder(root)
                .literal("untrustall")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::untrustAll)));

        reg(this.manager.commandBuilder(root)
                .literal("trustlist")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::trustList)));

        reg(this.manager.commandBuilder(root)
                .literal("subdivide", "sub")
                .permission(Permissions.SUBDIVIDE)
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.setToolMode(p, ToolSession.Mode.SUBDIVIDE_2D))));

        reg(this.manager.commandBuilder(root)
                .literal("subdivide3d", "sub3d")
                .permission(Permissions.SUBDIVIDE)
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.setToolMode(p, ToolSession.Mode.SUBDIVIDE_3D))));

        reg(this.manager.commandBuilder(root)
                .literal("basic")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.setToolMode(p, ToolSession.Mode.BASIC))));

        reg(this.manager.commandBuilder(root)
                .literal("restrict")
                .permission(Permissions.SUBDIVIDE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::restrictSubclaim)));

        reg(this.manager.commandBuilder(root)
                .literal("explosions")
                .permission(Permissions.USE)
                .handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::toggleExplosions)));

        reg(this.manager.commandBuilder(root)
                .literal("buyblocks")
                .permission(Permissions.USE)
                .required("amount", IntegerParser.integerParser(1))
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.buyBlocks(p, ctx.get("amount")))));

        reg(this.manager.commandBuilder(root)
                .literal("sellblocks")
                .permission(Permissions.USE)
                .required("amount", IntegerParser.integerParser(1))
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.sellBlocks(p, ctx.get("amount")))));

        reg(this.manager.commandBuilder(root)
                .literal("adminclaims")
                .permission(Permissions.ADMIN)
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.adminCommands.setAdminToolMode(p, false))));

        reg(this.manager.commandBuilder(root)
                .literal("adminclaims3d")
                .permission(Permissions.ADMIN)
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.adminCommands.setAdminToolMode(p, true))));

        reg(this.manager.commandBuilder(root)
                .literal("makeadmin")
                .permission(Permissions.ADMIN)
                .handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::makeAdmin)));

        reg(this.manager.commandBuilder(root)
                .literal("makebasic")
                .permission(Permissions.ADMIN)
                .handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::makeBasic)));

        reg(this.manager.commandBuilder(root)
                .literal("ignore")
                .permission(Permissions.ADMIN)
                .handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::toggleIgnore)));

        reg(this.manager.commandBuilder(root)
                .literal("delete")
                .permission(Permissions.ADMIN)
                .handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::deleteStanding)));

        reg(this.manager.commandBuilder(root)
                .literal("deleteall")
                .permission(Permissions.ADMIN)
                .required("player", StringParser.stringParser())
                .handler(ctx -> this.adminCommands.deleteAll(ctx.sender(), ctx.get("player"))));

        reg(this.manager.commandBuilder(root)
                .literal("transfer")
                .permission(Permissions.ADMIN)
                .required("player", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.adminCommands.transfer(p, ctx.get("player")))));

        reg(this.manager.commandBuilder(root)
                .literal("adjustbonus")
                .permission(Permissions.ADMIN)
                .required("player", StringParser.stringParser())
                .required("amount", IntegerParser.integerParser())
                .handler(ctx -> this.adminCommands.adjustBonus(ctx.sender(), ctx.get("player"), ctx.get("amount"))));

        reg(this.manager.commandBuilder(root)
                .literal("setaccrued")
                .permission(Permissions.ADMIN)
                .required("player", StringParser.stringParser())
                .required("amount", IntegerParser.integerParser(0))
                .handler(ctx -> this.adminCommands.setAccrued(ctx.sender(), ctx.get("player"), ctx.get("amount"))));

        reg(this.manager.commandBuilder(root)
                .literal("reload")
                .permission(Permissions.ADMIN)
                .handler(ctx -> this.adminCommands.reload(ctx.sender())));

        reg(this.manager.commandBuilder(root)
                .literal("migrate")
                .permission(Permissions.ADMIN)
                .handler(ctx -> this.adminCommands.migrateInfo(ctx.sender())));

        reg(this.manager.commandBuilder(root)
                .literal("import")
                .literal("griefprevention", "gp")
                .permission(Permissions.ADMIN)
                .optional("flags", StringParser.greedyStringParser())
                .handler(ctx -> this.adminCommands.importGriefPrevention(
                        ctx.sender(), ctx.<String>optional("flags").orElse(""))));
    }

    private void registerLegacyGpAliases() {
        registerGp("claimslist", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::myClaims)));
        registerGp("extendclaim", Permissions.USE, b -> b.optional("blocks", IntegerParser.integerParser(-256, 256))
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.grow(p, ctx.<Integer>optional("blocks").orElse(null)))));
        registerGp("scrollresize", Permissions.SCROLL_RESIZE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::scrollResize)));
        registerGp("mergeclaims", Permissions.MERGE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::merge)));
        registerGp("trapped", Permissions.TRAPPED, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::stuck)));
        registerGp("abandonclaim", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::abandon)));
        registerGp("abandonallclaims", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::abandonAll)));
        registerGp("abandontoplevelclaim", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::abandonTopLevel)));
        registerGp("trust", Permissions.USE, b -> b.optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.BUILD))));
        registerGp("containertrust", Permissions.USE, b -> b.optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.CONTAINER))));
        registerGp("accesstrust", Permissions.USE, b -> b.optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.ACCESS))));
        registerGp("permissiontrust", Permissions.USE, b -> b.optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.MANAGE))));
        registerGp("managetrust", Permissions.USE, b -> b.optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.MANAGE))));
        registerGp("neighbortrust", Permissions.USE, b -> b.optional("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.trust(p, ctx.<String>optional("target").orElse(null), TrustLevel.NEIGHBOR))));
        registerGp("untrust", Permissions.USE, b -> b.required("target", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.playerCommands.untrust(p, ctx.get("target")))));
        registerGp("untrustall", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::untrustAll)));
        registerGp("trustlist", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::trustList)));
        registerGp("subdivideclaims", Permissions.SUBDIVIDE, b -> b.handler(ctx -> withPlayer(ctx.sender(), p ->
                this.playerCommands.setToolMode(p, ToolSession.Mode.SUBDIVIDE_2D))));
        registerGp("3dsubdivideclaims", Permissions.SUBDIVIDE, b -> b.handler(ctx -> withPlayer(ctx.sender(), p ->
                this.playerCommands.setToolMode(p, ToolSession.Mode.SUBDIVIDE_3D))));
        registerGp("basicclaims", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), p ->
                this.playerCommands.setToolMode(p, ToolSession.Mode.BASIC))));
        registerGp("restrictsubclaim", Permissions.SUBDIVIDE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::restrictSubclaim)));
        registerGp("claimexplosions", Permissions.USE, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.playerCommands::toggleExplosions)));
        registerGp("claimglow", Permissions.USE, b -> b.optional("state", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.visual(p, ctx.<String>optional("state").orElse(null)))));
        registerGp("claimtogglealerts", Permissions.USE, b -> b.optional("state", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p ->
                        this.playerCommands.toggleAlerts(p, ctx.<String>optional("state").orElse(null)))));
        registerGp("buyclaimblocks", Permissions.USE, b -> b.required("amount", IntegerParser.integerParser(1))
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.playerCommands.buyBlocks(p, ctx.get("amount")))));
        registerGp("sellclaimblocks", Permissions.USE, b -> b.required("amount", IntegerParser.integerParser(1))
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.playerCommands.sellBlocks(p, ctx.get("amount")))));

        registerGp("adminclaims", Permissions.ADMIN, b -> b.handler(ctx -> withPlayer(ctx.sender(), p ->
                this.adminCommands.setAdminToolMode(p, false))));
        registerGp("ignoreclaims", Permissions.ADMIN, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::toggleIgnore)));
        registerGp("makeadmin", Permissions.ADMIN, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::makeAdmin)));
        registerGp("makebasic", Permissions.ADMIN, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::makeBasic)));
        registerGp("deleteclaim", Permissions.ADMIN, b -> b.handler(ctx -> withPlayer(ctx.sender(), this.adminCommands::deleteStanding)));
        registerGp("deleteallclaims", Permissions.ADMIN, b -> b.required("player", StringParser.stringParser())
                .handler(ctx -> this.adminCommands.deleteAll(ctx.sender(), ctx.get("player"))));
        registerGp("transferclaim", Permissions.ADMIN, b -> b.required("player", StringParser.stringParser())
                .handler(ctx -> withPlayer(ctx.sender(), p -> this.adminCommands.transfer(p, ctx.get("player")))));
        registerGp("adjustbonusclaimblocks", Permissions.ADMIN, b -> b
                .required("player", StringParser.stringParser())
                .required("amount", IntegerParser.integerParser())
                .handler(ctx -> this.adminCommands.adjustBonus(ctx.sender(), ctx.get("player"), ctx.get("amount"))));
        registerGp("setaccruedclaimblocks", Permissions.ADMIN, b -> b
                .required("player", StringParser.stringParser())
                .required("amount", IntegerParser.integerParser(0))
                .handler(ctx -> this.adminCommands.setAccrued(ctx.sender(), ctx.get("player"), ctx.get("amount"))));
    }

    private void registerGp(String name, String permission,
                            java.util.function.Function<Command.Builder<CommandActor>, Command.Builder<CommandActor>> config) {
        if (!this.rules.isAliasEnabled(name, true)) {
            return;
        }
        reg(config.apply(this.manager.commandBuilder(name).permission(permission)));
    }

    private void reg(Command.Builder<CommandActor> builder) {
        this.manager.command(builder);
    }

    private void withPlayer(CommandActor actor, Consumer<Player> action) {
        actor.player().ifPresentOrElse(action, () -> this.locales.send(actor.sender(), "general.player-only"));
    }
}
