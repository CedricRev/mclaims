package me.cedricrev.mclaims.command;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import me.cedricrev.mclaims.api.event.ClaimDeleteEvent;
import me.cedricrev.mclaims.importer.ClaimImporter;
import me.cedricrev.mclaims.importer.gp.GpImporter;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimResult;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.command.CommandActor;
import me.cedricrev.mseries.core.player.NameResolver;
import me.cedricrev.mseries.core.player.Resolution;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.storage.Storage;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class AdminCommands {

    private final Scheduler scheduler;
    private final ClaimService claims;
    private final BypassRegistry bypass;
    private final ToolSession toolSession;
    private final BorderVisualizer visualizer;
    private final NameResolver nameResolver;
    private final LocaleManager locales;
    private final Storage storage;
    private final GpImporter gpImporter;
    private final Path pluginsDir;
    private final Runnable reloadAction;
    private final Function<UUID, String> ownerNameResolver;

    public AdminCommands(Scheduler scheduler, ClaimService claims, BypassRegistry bypass,
                         ToolSession toolSession, BorderVisualizer visualizer, NameResolver nameResolver,
                         LocaleManager locales, Storage storage, GpImporter gpImporter, Path pluginsDir,
                         Runnable reloadAction, Function<UUID, String> ownerNameResolver) {
        this.scheduler = scheduler;
        this.claims = claims;
        this.bypass = bypass;
        this.toolSession = toolSession;
        this.visualizer = visualizer;
        this.nameResolver = nameResolver;
        this.locales = locales;
        this.storage = storage;
        this.gpImporter = gpImporter;
        this.pluginsDir = pluginsDir;
        this.reloadAction = reloadAction;
        this.ownerNameResolver = ownerNameResolver;
    }

    public void setAdminToolMode(Player player, boolean is3d) {
        this.toolSession.setMode(player.getUniqueId(), is3d ? ToolSession.Mode.ADMIN_3D : ToolSession.Mode.ADMIN_2D);
        this.locales.send(player, is3d ? "admin.mode-3d" : "admin.mode-2d");
    }

    public void makeAdmin(Player player) {
        Claim claim = standingTopLevel(player);
        if (claim == null) {
            return;
        }
        ClaimResult res = this.claims.transferClaim(claim.id(), null, player.getUniqueId());
        if (res.isSuccess()) {
            this.locales.send(player, "admin.converted-admin", Arg.of("id", claim.id()));
        } else {
            this.locales.send(player, "general.no-permission");
        }
    }

    public void makeBasic(Player player) {
        Claim claim = standingTopLevel(player);
        if (claim == null) {
            return;
        }
        ClaimResult res = this.claims.transferClaim(claim.id(), player.getUniqueId(), player.getUniqueId());
        if (res.isSuccess()) {
            this.locales.send(player, "admin.converted-basic", Arg.of("id", claim.id()));
        } else {
            this.locales.send(player, "general.no-permission");
        }
    }

    public void toggleIgnore(Player player) {
        boolean next = this.bypass.toggle(player.getUniqueId());
        this.locales.send(player, next ? "admin.ignore-on" : "admin.ignore-off");
    }

    public void deleteStanding(Player player) {
        Location loc = player.getLocation();
        if (loc.getWorld() == null) {
            return;
        }
        Optional<Claim> opt = this.claims.claimAt(
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (opt.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return;
        }
        Claim claim = opt.get();
        if (this.claims.deleteClaim(claim.id(), player.getUniqueId(), ClaimDeleteEvent.Reason.ADMIN_DELETE).isSuccess()) {
            this.visualizer.clear(player.getUniqueId());
            this.locales.send(player, "admin.deleted", Arg.of("id", claim.id()));
        }
    }

    public void deleteAll(CommandActor actor, String targetName) {
        this.nameResolver.resolve(targetName).thenAccept(res -> this.scheduler.run(() -> {
            if (!res.isFound()) {
                sendResolutionFailure(actor, targetName, res);
                return;
            }
            UUID targetId = res.uuid();
            List<Claim> owned = this.claims.claimsOf(targetId);
            int removed = 0;
            UUID actorId = actor.player().map(Player::getUniqueId).orElse(null);
            for (Claim claim : owned) {
                if (this.claims.deleteClaim(claim.id(), actorId, ClaimDeleteEvent.Reason.ADMIN_DELETE).isSuccess()) {
                    removed++;
                }
            }
            this.locales.send(actor.sender(), "admin.deleted-all",
                    Arg.of("count", removed), Arg.of("target", this.ownerNameResolver.apply(targetId)));
        }));
    }

    public void transfer(Player player, String targetName) {
        Claim claim = standingTopLevel(player);
        if (claim == null) {
            return;
        }
        this.nameResolver.resolve(targetName).thenAccept(res -> this.scheduler.runFor(player, () -> {
            if (!res.isFound()) {
                this.locales.send(player, "trust.player-not-found", Arg.of("target", targetName));
                return;
            }
            ClaimResult result = this.claims.transferClaim(claim.id(), res.uuid(), player.getUniqueId());
            if (result.isSuccess()) {
                this.locales.send(player, "claims.transferred",
                        Arg.of("target", this.ownerNameResolver.apply(res.uuid())));
            } else {
                this.locales.send(player, "general.no-permission");
            }
        }));
    }

    public void adjustBonus(CommandActor actor, String targetName, int delta) {
        this.nameResolver.resolve(targetName).thenAccept(res -> this.scheduler.run(() -> {
            if (!res.isFound()) {
                sendResolutionFailure(actor, targetName, res);
                return;
            }
            UUID id = res.uuid();
            this.claims.adjustBonusBlocks(id, delta);
            String name = this.ownerNameResolver.apply(id);
            this.locales.send(actor.sender(), "admin.bonus-adjusted",
                    Arg.of("target", name),
                    Arg.of("delta", delta >= 0 ? "+" + delta : Integer.toString(delta)),
                    Arg.of("total", this.claims.bonusBlocks(id)));
        }));
    }

    public void setAccrued(CommandActor actor, String targetName, int amount) {
        this.nameResolver.resolve(targetName).thenAccept(res -> this.scheduler.run(() -> {
            if (!res.isFound()) {
                sendResolutionFailure(actor, targetName, res);
                return;
            }
            UUID id = res.uuid();
            this.claims.setAccruedBlocks(id, amount);
            String name = this.ownerNameResolver.apply(id);
            this.locales.send(actor.sender(), "admin.accrued-set",
                    Arg.of("target", name),
                    Arg.of("amount", this.claims.accruedBlocks(id)));
        }));
    }

    public void importGriefPrevention(CommandActor actor, String rawFlags) {
        String flags = rawFlags == null ? "" : rawFlags.toLowerCase(Locale.ROOT);
        boolean dryRun = flags.contains("--dry-run");
        boolean force = flags.contains("--force");
        Path sourceDir = this.pluginsDir.resolve("GriefPreventionData");
        this.locales.send(actor.sender(), dryRun ? "admin.import-dry-start" : "admin.import-start",
                Arg.of("path", sourceDir.toString()));

        this.scheduler.runAsync(() -> {
            ClaimImporter.ImportReport report = this.gpImporter.run(
                    new ClaimImporter.ImportOptions(sourceDir, dryRun, force));
            this.scheduler.run(() -> {
                if (report.aborted()) {
                    this.locales.send(actor.sender(), "admin.import-aborted",
                            Arg.of("reason", report.abortReason()));
                    return;
                }
                if (report.dryRun()) {
                    this.locales.send(actor.sender(), "admin.import-dry-done",
                            Arg.of("claims", report.claimsParsed()),
                            Arg.of("subdivisions", report.subdivisionsParsed()),
                            Arg.of("admin", report.adminClaimsParsed()),
                            Arg.of("players", report.playersParsed()),
                            Arg.of("next_id", report.nextClaimId()),
                            Arg.of("warnings", report.warnings().size()));
                } else {
                    this.locales.send(actor.sender(), "admin.import-done",
                            Arg.of("claims", report.claimsImported()),
                            Arg.of("subdivisions", report.subdivisionsParsed()),
                            Arg.of("players", report.playersImported()),
                            Arg.of("next_id", report.nextClaimId()),
                            Arg.of("warnings", report.warnings().size()));
                }
                int shown = Math.min(5, report.warnings().size());
                for (int i = 0; i < shown; i++) {
                    this.locales.send(actor.sender(), "admin.import-warning",
                            Arg.of("warning", report.warnings().get(i)));
                }
            });
        });
    }

    public void reload(CommandActor actor) {
        this.reloadAction.run();
        this.locales.send(actor.sender(), "general.reloaded");
    }

    public void migrateInfo(CommandActor actor) {
        String type = this.storage == null ? "unknown" : this.storage.type().name();
        this.locales.send(actor.sender(), "admin.storage-info",
                Arg.of("type", type),
                Arg.of("claims", this.claims.allClaims().size()));
    }

    private Claim standingTopLevel(Player player) {
        Location loc = player.getLocation();
        if (loc.getWorld() == null) {
            return null;
        }
        Optional<Claim> opt = this.claims.topLevelClaimAt(
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (opt.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return null;
        }
        return opt.get();
    }

    private void sendResolutionFailure(CommandActor actor, String targetName, Resolution res) {
        if (res.status() == Resolution.Status.AMBIGUOUS) {
            this.locales.send(actor.sender(), "trust.search-ambiguous",
                    Arg.of("matches", String.join(", ", res.candidates())));
        } else {
            this.locales.send(actor.sender(), "trust.player-not-found", Arg.of("target", targetName));
        }
    }
}
