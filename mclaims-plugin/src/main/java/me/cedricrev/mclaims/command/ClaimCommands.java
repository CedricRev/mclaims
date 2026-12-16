package me.cedricrev.mclaims.command;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.api.event.ClaimDeleteEvent;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.config.SoundSpec;
import me.cedricrev.mclaims.hook.EconomyHook;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.menu.MenuController;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimSpawn;
import me.cedricrev.mclaims.service.ClaimResult;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.ScrollResizeSession;
import me.cedricrev.mclaims.service.TeleportService;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.player.NameResolver;
import me.cedricrev.mseries.core.player.Resolution;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public final class ClaimCommands {

    private final Scheduler scheduler;
    private final ClaimService claims;
    private final TeleportService teleports;
    private final BorderVisualizer visualizer;
    private final ToolSession toolSession;
    private final ScrollResizeSession scrollResize;
    private final MenuController menus;
    private final EconomyHook economy;
    private final NameResolver nameResolver;
    private final LocaleManager locales;
    private final Supplier<Settings> settingsSupplier;
    private final Function<UUID, String> ownerNameResolver;

    public ClaimCommands(Scheduler scheduler, ClaimService claims, TeleportService teleports,
                         BorderVisualizer visualizer, ToolSession toolSession, ScrollResizeSession scrollResize,
                         MenuController menus, EconomyHook economy, NameResolver nameResolver,
                         LocaleManager locales, Supplier<Settings> settingsSupplier,
                         Function<UUID, String> ownerNameResolver) {
        this.scheduler = scheduler;
        this.claims = claims;
        this.teleports = teleports;
        this.visualizer = visualizer;
        this.toolSession = toolSession;
        this.scrollResize = scrollResize;
        this.menus = menus;
        this.economy = economy;
        this.nameResolver = nameResolver;
        this.locales = locales;
        this.settingsSupplier = settingsSupplier;
        this.ownerNameResolver = ownerNameResolver;
    }

    public void openMenu(Player player) {
        this.menus.openContextMenu(player);
    }

    public void quickClaim(Player player, Integer radius) {
        if (radius == null) {
            this.menus.openQuickClaim(player);
            return;
        }
        if (radius < 2 || radius > 128) {
            this.locales.send(player, "claims.too-small",
                    Arg.of("min_width", this.settingsSupplier.get().claims().minWidth()),
                    Arg.of("min_area", this.settingsSupplier.get().claims().minArea()));
            return;
        }
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        Settings settings = this.settingsSupplier.get();
        int minY = Math.max(settings.claims().maxDepth(), loc.getBlockY() - settings.claims().extendIntoGround());
        int maxY = world.getMaxHeight() - 1;
        ClaimBounds bounds = ClaimBounds.around(world.getName(), loc.getBlockX(), loc.getBlockZ(), radius, minY, maxY);
        boolean bypass = player.hasPermission(Permissions.ADMIN);
        ClaimResult result = this.claims.createTopLevelClaim(player.getUniqueId(), bounds, false, !bypass,
                player.getUniqueId());
        if (result.isSuccess()) {
            Claim created = result.claim();
            this.visualizer.showClaim(player, created);
            this.locales.send(player, "claims.created",
                    Arg.of("name", labelOf(created)),
                    Arg.of("width", created.bounds().width()),
                    Arg.of("length", created.bounds().length()),
                    Arg.of("area", created.bounds().area()));
            playSound(player, "claim-created");
        } else {
            sendFailure(player, result);
        }
    }

    public void myClaims(Player player) {
        this.menus.openMyClaims(player);
    }

    public void grow(Player player, Integer amount) {
        Claim claim = requireOwnedStandingClaim(player);
        if (claim == null) {
            return;
        }
        if (amount == null) {
            this.menus.openResize(player, claim);
            return;
        }
        ClaimBounds.Face face = ScrollResizeSession.facingOf(player.getLocation(), claim.bounds().is3d());
        ClaimBounds next = claim.bounds().expandFace(face, amount);
        if (next == null) {
            sendFailure(player, ClaimResult.fail(ClaimResult.Status.TOO_SMALL));
            return;
        }
        boolean bypass = player.hasPermission(Permissions.ADMIN);
        ClaimResult result = this.claims.resizeClaim(claim.id(), next, player.getUniqueId(), bypass);
        if (result.isSuccess()) {
            Claim updated = result.claim();
            this.visualizer.showClaim(player, updated);
            this.locales.send(player, "claims.resized",
                    Arg.of("name", labelOf(updated)),
                    Arg.of("width", updated.bounds().width()),
                    Arg.of("length", updated.bounds().length()),
                    Arg.of("area", updated.bounds().area()));
            playSound(player, "claim-created");
        } else {
            sendFailure(player, result);
        }
    }

    public void scrollResize(Player player) {
        if (!this.settingsSupplier.get().tools().scrollResizeEnabled()) {
            this.locales.send(player, "general.no-permission");
            return;
        }
        if (this.scrollResize.isActive(player.getUniqueId())) {
            this.scrollResize.confirm(player);
            return;
        }
        Claim claim = requireOwnedStandingClaim(player);
        if (claim == null) {
            return;
        }
        this.scrollResize.start(player, claim);
    }

    public void merge(Player player) {
        if (!this.settingsSupplier.get().claims().allowMerge()) {
            this.locales.send(player, "general.no-permission");
            return;
        }
        Claim claim = requireOwnedStandingClaim(player);
        if (claim == null) {
            return;
        }
        Claim root = this.claims.index().rootOf(claim);
        this.menus.openMerge(player, root);
    }

    public void teleport(Player player, String query) {
        List<Claim> owned = this.claims.claimsOf(player.getUniqueId());
        if (owned.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return;
        }
        if (query == null || query.isBlank()) {
            if (owned.size() == 1) {
                this.teleports.teleportToClaim(player, owned.get(0));
            } else {
                this.menus.openMyClaims(player);
            }
            return;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        Claim match = null;
        for (Claim c : owned) {
            if (Long.toString(c.id()).equals(needle)
                    || c.customName().map(n -> n.toLowerCase(Locale.ROOT).equals(needle)).orElse(false)) {
                match = c;
                break;
            }
        }
        if (match == null) {
            for (Claim c : owned) {
                if (c.customName().map(n -> n.toLowerCase(Locale.ROOT).contains(needle)).orElse(false)) {
                    match = c;
                    break;
                }
            }
        }
        if (match == null) {
            this.locales.send(player, "general.not-in-claim");
            return;
        }
        this.teleports.teleportToClaim(player, match);
    }

    public void setSpawn(Player player) {
        Claim claim = requireOwnedStandingClaim(player);
        if (claim == null) {
            return;
        }
        Location l = player.getLocation();
        this.claims.setSpawn(claim.id(), new ClaimSpawn(l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
        this.locales.send(player, "teleport.spawn-set");
        playSound(player, "trust-updated");
    }

    public void info(Player player) {
        Optional<Claim> claimOpt = standingClaim(player);
        if (claimOpt.isEmpty()) {
            this.locales.send(player, "tool.inspect-wilderness");
            return;
        }
        Claim claim = claimOpt.get();
        this.visualizer.showClaim(player, claim);
        String owner = ownerLabel(claim);
        String name = claim.customName().orElse(claim.isAdminClaim() ? "Admin Claim" : owner + "'s Claim");
        TrustLevel trust = this.claims.effectiveTrust(player.getUniqueId(), claim);
        String trustLabel = this.locales.raw(player, "trust.level." + trust.name().toLowerCase(Locale.ROOT));
        this.locales.send(player, "tool.inspect-claim",
                Arg.of("name", name),
                Arg.of("owner", owner),
                Arg.of("dims", claim.bounds().dimensionsLabel()),
                Arg.of("area", claim.bounds().area()),
                Arg.of("trust", trustLabel));
    }

    public void nearby(Player player) {
        int count = this.visualizer.showNearby(player);
        if (count == 0) {
            this.locales.send(player, "visual.nearby-none");
        } else {
            this.locales.send(player, "visual.nearby-shown", Arg.of("count", count));
        }
    }

    public void visual(Player player, String mode) {
        boolean current = this.claims.playerData(player.getUniqueId()).visualEnabled();
        boolean next;
        if (mode == null || mode.isBlank()) {
            next = !current;
        } else if ("on".equalsIgnoreCase(mode) || "true".equalsIgnoreCase(mode)) {
            next = true;
        } else if ("off".equalsIgnoreCase(mode) || "false".equalsIgnoreCase(mode)) {
            next = false;
        } else {
            next = !current;
        }
        this.claims.setVisualEnabled(player.getUniqueId(), next);
        if (!next) {
            this.visualizer.clear(player.getUniqueId());
        }
        this.locales.send(player, next ? "visual.enabled" : "visual.disabled");
    }

    public void rename(Player player, String rawName) {
        Claim claim = requireOwnedStandingClaim(player);
        if (claim == null) {
            return;
        }
        String trimmed = rawName == null ? "" : rawName.trim();
        int maxLen = this.settingsSupplier.get().claims().maxNameLength();
        if (trimmed.length() > maxLen) {
            trimmed = trimmed.substring(0, maxLen);
        }
        this.claims.setName(claim.id(), trimmed.isEmpty() ? null : trimmed);
        this.locales.send(player, "claims.renamed",
                Arg.of("name", trimmed.isEmpty() ? "Claim #" + claim.id() : trimmed));
        playSound(player, "trust-updated");
    }

    public void toggleAlerts(Player player, String mode) {
        Claim claim = requireManagedStandingClaim(player);
        if (claim == null) {
            return;
        }
        if (!player.hasPermission(Permissions.ADMIN)
                && !this.settingsSupplier.get().flags().isEditable(ClaimFlag.BOUNDARY_ALERTS)) {
            this.locales.send(player, "general.no-permission");
            return;
        }
        boolean current = claim.flags().get(ClaimFlag.BOUNDARY_ALERTS);
        boolean next = parseToggle(mode, !current);
        this.claims.setFlag(claim.id(), ClaimFlag.BOUNDARY_ALERTS, next);
        this.locales.send(player, next ? "flags.alerts-on" : "flags.alerts-off");
        playSound(player, "trust-updated");
    }

    public void stuck(Player player) {
        this.teleports.escapeTrapped(player);
    }

    public void abandon(Player player) {
        Claim claim = requireOwnedStandingClaim(player);
        if (claim == null) {
            return;
        }
        this.menus.openAbandonConfirm(player, claim);
    }

    public void abandonTopLevel(Player player) {
        Optional<Claim> claimOpt = standingClaim(player);
        if (claimOpt.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return;
        }
        Claim root = this.claims.index().rootOf(claimOpt.get());
        if (!this.claims.canOwn(player, root)) {
            this.locales.send(player, "general.owner-only");
            return;
        }
        this.menus.openAbandonConfirm(player, root);
    }

    public void abandonAll(Player player) {
        List<Claim> owned = this.claims.claimsOf(player.getUniqueId());
        if (owned.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return;
        }
        int count = 0;
        long totalRefund = 0;
        double ratio = this.settingsSupplier.get().blocks().abandonReturnRatio();
        for (Claim claim : owned) {
            long area = claim.bounds().area();
            if (this.claims.deleteClaim(claim.id(), player.getUniqueId(), ClaimDeleteEvent.Reason.ABANDON).isSuccess()) {
                count++;
                totalRefund += Math.round(area * ratio);
            }
        }
        this.visualizer.clear(player.getUniqueId());
        this.locales.send(player, "claims.abandoned-all",
                Arg.of("count", count), Arg.of("refund", totalRefund));
        playSound(player, "claim-abandoned");
    }

    public void trust(Player player, String targetInput, TrustLevel level) {
        Optional<Claim> claimOpt = standingClaim(player);
        Claim targetClaim = null;
        if (claimOpt.isPresent()) {
            if (!canManage(player, claimOpt.get())) {
                this.locales.send(player, "general.not-owner");
                return;
            }
            targetClaim = claimOpt.get();
        }
        if (targetInput == null || targetInput.isBlank()) {
            if (targetClaim != null) {
                this.menus.openAddPlayer(player, targetClaim);
            } else {
                this.menus.openDefaultTrust(player);
            }
            return;
        }
        String trimmed = targetInput.trim();
        Claim finalClaim = targetClaim;
        if ("public".equalsIgnoreCase(trimmed) || "all".equalsIgnoreCase(trimmed) || "*".equals(trimmed)) {
            applyTrust(player, finalClaim, Claim.PUBLIC_TARGET, "Public", level);
            return;
        }
        this.nameResolver.resolve(trimmed).thenAccept(res -> this.scheduler.runFor(player, () -> {
            if (res.isFound()) {
                String key = res.uuid().toString().toLowerCase(Locale.ROOT);
                String name = this.ownerNameResolver.apply(res.uuid());
                applyTrust(player, finalClaim, key, name, level);
            } else if (res.status() == Resolution.Status.AMBIGUOUS) {
                this.locales.send(player, "trust.search-ambiguous",
                        Arg.of("matches", String.join(", ", res.candidates())));
            } else {
                this.locales.send(player, "trust.player-not-found", Arg.of("target", trimmed));
            }
        }));
    }

    public void untrust(Player player, String targetInput) {
        if ("all".equalsIgnoreCase(targetInput)) {
            untrustAll(player);
            return;
        }
        trust(player, targetInput, TrustLevel.NONE);
    }

    public void untrustAll(Player player) {
        Optional<Claim> claimOpt = standingClaim(player);
        if (claimOpt.isPresent()) {
            Claim claim = claimOpt.get();
            if (!canManage(player, claim)) {
                this.locales.send(player, "general.not-owner");
                return;
            }
            if (!this.claims.canOwn(player, claim)) {
                this.locales.send(player, "trust.manager-limit");
                return;
            }
            this.claims.clearTrust(claim.id());
            this.locales.send(player, "trust.revoked-all", Arg.of("claim", labelOf(claim)));
            playSound(player, "trust-updated");
            return;
        }
        this.claims.clearGlobalTrust(player.getUniqueId());
        this.locales.send(player, "trust.revoked-all", Arg.of("claim", "Default Trust"));
        playSound(player, "trust-updated");
    }

    public void trustList(Player player) {
        Optional<Claim> claimOpt = standingClaim(player);
        if (claimOpt.isPresent() && canManage(player, claimOpt.get())) {
            this.menus.openTrustList(player, claimOpt.get());
            return;
        }
        if (claimOpt.isPresent()) {
            Claim claim = claimOpt.get();
            Map<String, TrustLevel> direct = claim.directTrust();
            this.locales.send(player, "trust.list-summary",
                    Arg.of("claim", labelOf(claim)), Arg.of("count", direct.size()));
            return;
        }
        this.menus.openDefaultTrust(player);
    }

    public void setToolMode(Player player, ToolSession.Mode mode) {
        if (mode == ToolSession.Mode.SUBDIVIDE_3D && !this.settingsSupplier.get().claims().allow3dSubdivisions()) {
            this.locales.send(player, "general.no-permission");
            return;
        }
        this.toolSession.setMode(player.getUniqueId(), mode);
        switch (mode) {
            case SUBDIVIDE_2D -> this.locales.send(player, "tool.mode-subdivide-2d");
            case SUBDIVIDE_3D -> this.locales.send(player, "tool.mode-subdivide-3d");
            case BASIC -> this.locales.send(player, "tool.mode-basic");
            default -> {
            }
        }
    }

    public void restrictSubclaim(Player player) {
        Claim claim = requireManagedStandingClaim(player);
        if (claim == null) {
            return;
        }
        if (!claim.isSubdivision()) {
            this.locales.send(player, "claims.not-subdivision");
            return;
        }
        boolean next = !claim.inheritNothing();
        this.claims.setInheritNothing(claim.id(), next);
        this.locales.send(player, next ? "trust.restrict-on" : "trust.restrict-off");
        playSound(player, "trust-updated");
    }

    public void toggleExplosions(Player player) {
        Claim claim = requireManagedStandingClaim(player);
        if (claim == null) {
            return;
        }
        if (!player.hasPermission(Permissions.ADMIN)
                && !this.settingsSupplier.get().flags().isEditable(ClaimFlag.EXPLOSIONS)) {
            this.locales.send(player, "general.no-permission");
            return;
        }
        boolean next = !claim.flags().get(ClaimFlag.EXPLOSIONS);
        this.claims.setFlag(claim.id(), ClaimFlag.EXPLOSIONS, next);
        this.locales.send(player, next ? "flags.explosions-on" : "flags.explosions-off");
        playSound(player, "trust-updated");
    }

    public void buyBlocks(Player player, int amount) {
        this.economy.buyBlocks(player, amount);
    }

    public void sellBlocks(Player player, int amount) {
        this.economy.sellBlocks(player, amount);
    }

    private void applyTrust(Player player, Claim claim, String targetKey, String displayName, TrustLevel level) {
        String scope = claim == null ? "Default Trust" : labelOf(claim);
        if (claim != null && !this.claims.canChangeTrust(player, claim, targetKey, level)) {
            this.locales.send(player, "trust.manager-limit");
            return;
        }
        if (claim == null) {
            this.claims.setGlobalTrust(player.getUniqueId(), targetKey, level);
        } else {
            this.claims.setTrust(claim.id(), targetKey, level, player.getUniqueId());
        }
        if (level == TrustLevel.NONE) {
            this.locales.send(player, "trust.revoked", Arg.of("target", displayName), Arg.of("claim", scope));
        } else {
            String lvl = this.locales.raw(player, "trust.level." + level.name().toLowerCase(Locale.ROOT));
            this.locales.send(player, "trust.granted",
                    Arg.of("level", lvl), Arg.of("target", displayName), Arg.of("claim", scope));
        }
        playSound(player, "trust-updated");
    }

    private Optional<Claim> standingClaim(Player player) {
        Location loc = player.getLocation();
        if (loc.getWorld() == null) {
            return Optional.empty();
        }
        return this.claims.claimAt(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    private Claim requireOwnedStandingClaim(Player player) {
        Optional<Claim> claimOpt = standingClaim(player);
        if (claimOpt.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return null;
        }
        Claim claim = claimOpt.get();
        if (!this.claims.canOwn(player, claim)) {
            this.locales.send(player, "general.owner-only");
            return null;
        }
        return claim;
    }

    private Claim requireManagedStandingClaim(Player player) {
        Optional<Claim> claimOpt = standingClaim(player);
        if (claimOpt.isEmpty()) {
            this.locales.send(player, "general.not-in-claim");
            return null;
        }
        Claim claim = claimOpt.get();
        if (!canManage(player, claim)) {
            this.locales.send(player, "general.not-owner");
            return null;
        }
        return claim;
    }

    private boolean canManage(Player player, Claim claim) {
        if (player.hasPermission(Permissions.ADMIN)) {
            return true;
        }
        return this.claims.effectiveTrust(player.getUniqueId(), claim).includes(TrustLevel.MANAGE);
    }

    private String ownerLabel(Claim claim) {
        Claim root = this.claims.index().rootOf(claim);
        return root.ownerId() == null ? "Admin" : this.ownerNameResolver.apply(root.ownerId());
    }

    private static String labelOf(Claim claim) {
        return claim.customName().orElse(claim.isAdminClaim() ? "Admin Claim #" + claim.id() : "Claim #" + claim.id());
    }

    private static boolean parseToggle(String mode, boolean fallback) {
        if (mode == null || mode.isBlank()) {
            return fallback;
        }
        if ("on".equalsIgnoreCase(mode) || "true".equalsIgnoreCase(mode)) {
            return true;
        }
        if ("off".equalsIgnoreCase(mode) || "false".equalsIgnoreCase(mode)) {
            return false;
        }
        return fallback;
    }

    private void sendFailure(Player player, ClaimResult result) {
        Settings.ClaimRules rules = this.settingsSupplier.get().claims();
        switch (result.status()) {
            case NOT_ENOUGH_BLOCKS -> this.locales.send(player, "claims.not-enough-blocks",
                    Arg.of("needed", result.neededBlocks()), Arg.of("available", result.availableBlocks()));
            case TOO_SMALL -> this.locales.send(player, "claims.too-small",
                    Arg.of("min_width", rules.minWidth()), Arg.of("min_area", rules.minArea()));
            case OVERLAPS -> this.locales.send(player, "claims.overlaps");
            case TOO_CLOSE -> this.locales.send(player, "claims.too-close",
                    Arg.of("distance", rules.minimumClaimDistance()));
            case MAX_CLAIMS_REACHED -> this.locales.send(player, "claims.max-claims-reached",
                    Arg.of("max", rules.maxClaimsPerPlayer()));
            case OUTSIDE_PARENT -> this.locales.send(player, "claims.outside-parent");
            case MAX_NESTING -> this.locales.send(player, "claims.max-nesting",
                    Arg.of("max", rules.maxNestingDepth()));
            case CHILDREN_OUTSIDE -> this.locales.send(player, "claims.children-outside");
            case WORLD_DISABLED -> this.locales.send(player, "general.world-disabled");
            default -> this.locales.send(player, "general.no-permission");
        }
        playSound(player, "action-denied");
    }

    private void playSound(Player player, String key) {
        SoundSpec spec = this.settingsSupplier.get().sounds().get(key);
        if (spec != null) {
            VersionSafe.playSound(player, spec);
        }
    }
}
