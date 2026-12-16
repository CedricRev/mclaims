package me.cedricrev.mclaims.tool;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.config.SoundSpec;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimResult;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.ScrollResizeSession;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.bedrock.BedrockBridge;
import me.cedricrev.mseries.core.bedrock.BedrockInputMode;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class ClaimToolListener implements Listener {

    private final ClaimService claims;
    private final ToolMatcher matcher;
    private final ToolSession sessions;
    private final ScrollResizeSession scrollResize;
    private final BorderVisualizer visualizer;
    private final LocaleManager locales;
    private final BedrockBridge bedrock;
    private final Supplier<Settings> settingsSupplier;
    private final Function<UUID, String> ownerNameResolver;
    private final Consumer<Player> menuOpener;

    public ClaimToolListener(ClaimService claims, ToolMatcher matcher, ToolSession sessions,
                             ScrollResizeSession scrollResize, BorderVisualizer visualizer, LocaleManager locales,
                             BedrockBridge bedrock, Supplier<Settings> settingsSupplier,
                             Function<UUID, String> ownerNameResolver, Consumer<Player> menuOpener) {
        this.claims = claims;
        this.matcher = matcher;
        this.sessions = sessions;
        this.scrollResize = scrollResize;
        this.visualizer = visualizer;
        this.locales = locales;
        this.bedrock = bedrock;
        this.settingsSupplier = settingsSupplier;
        this.ownerNameResolver = ownerNameResolver;
        this.menuOpener = menuOpener;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        Action action = event.getAction();

        if (this.scrollResize.isActive(player.getUniqueId())) {
            event.setCancelled(true);
            if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
                this.scrollResize.confirm(player);
            } else if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
                this.scrollResize.cancel(player);
            }
            return;
        }

        ItemStack item = event.getItem();
        if (item == null) {
            return;
        }

        Settings settings = this.settingsSupplier.get();
        boolean isClaimTool = this.matcher.isClaimTool(item);
        boolean isInspectTool = this.matcher.isInspectTool(item);

        if (!isClaimTool && !isInspectTool) {
            return;
        }

        if (isClaimTool && player.isSneaking()
                && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)
                && settings.tools().sneakUseOpensHub()) {
            event.setCancelled(true);
            this.menuOpener.accept(player);
            return;
        }

        Block clicked = event.getClickedBlock();
        if (clicked == null) {
            if (isClaimTool && (action == Action.LEFT_CLICK_AIR) && this.sessions.get(player.getUniqueId()) != null
                    && this.sessions.get(player.getUniqueId()).firstCorner() != null) {
                this.sessions.clearSelection(player.getUniqueId());
                this.visualizer.clear(player.getUniqueId());
                this.locales.send(player, "tool.selection-cleared");
                event.setCancelled(true);
            }
            return;
        }

        if (isClaimTool && settings.tools().combinedInspect() && action == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            inspectBlock(player, clicked);
            return;
        }

        if (!isClaimTool && isInspectTool && action == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            inspectBlock(player, clicked);
            return;
        }

        if (isClaimTool && action == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            handleClaimToolClick(player, clicked);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHotbarScroll(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!this.scrollResize.isActive(player.getUniqueId())) {
            return;
        }
        if (this.scrollResize.handleScroll(player, event.getPreviousSlot(), event.getNewSlot())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking() && this.scrollResize.isActive(event.getPlayer().getUniqueId())) {
            this.scrollResize.confirm(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (this.scrollResize.isActive(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            this.scrollResize.cancel(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        this.sessions.clear(id);
        this.scrollResize.clear(id);
        this.visualizer.clear(id);
    }

    public void inspectBlock(Player player, Block block) {
        Location loc = block.getLocation();
        Optional<Claim> claimOpt = this.claims.claimAt(
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (claimOpt.isEmpty()) {
            this.locales.send(player, "tool.inspect-wilderness");
            return;
        }
        Claim claim = claimOpt.get();
        this.visualizer.showClaim(player, claim);
        String owner = claim.isAdminClaim()
                ? "Admin"
                : this.ownerNameResolver.apply(this.claims.index().rootOf(claim).ownerId());
        String name = claim.customName().orElse(claim.isAdminClaim() ? "Admin Claim" : owner + "'s Claim");
        TrustLevel trust = this.claims.effectiveTrust(player.getUniqueId(), claim);
        String trustLabel = this.locales.raw(player, "trust.level." + trust.name().toLowerCase());
        this.locales.send(player, "tool.inspect-claim",
                Arg.of("name", name),
                Arg.of("owner", owner),
                Arg.of("dims", claim.bounds().dimensionsLabel()),
                Arg.of("area", claim.bounds().area()),
                Arg.of("trust", trustLabel));
    }

    private void handleClaimToolClick(Player player, Block clicked) {
        Settings settings = this.settingsSupplier.get();
        World world = clicked.getWorld();
        if (!settings.isWorldEnabled(world.getName())) {
            this.locales.send(player, "general.world-disabled");
            return;
        }

        UUID playerId = player.getUniqueId();
        Location loc = clicked.getLocation();
        ToolSession.Selection sel = this.sessions.get(playerId);
        ToolSession.Mode mode = sel == null ? ToolSession.Mode.BASIC : sel.mode();

        if (sel == null || sel.firstCorner() == null) {
            Optional<Claim> existing = this.claims.claimAt(
                    world.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            if (existing.isPresent() && existing.get().bounds().isCorner(loc.getBlockX(), loc.getBlockZ())
                    && this.claims.canOwn(player, existing.get())) {
                this.sessions.startCornerResize(playerId, existing.get().id(), loc);
                this.visualizer.showClaim(player, existing.get());
                this.locales.send(player, "tool.resize-corner-start",
                        Arg.of("action", inputHint(player)));
                return;
            }
            this.sessions.setFirstCorner(playerId, loc);
            this.visualizer.showSelectionCorner(player, loc);
            this.locales.send(player, "tool.corner-selected",
                    Arg.of("x", loc.getBlockX()),
                    Arg.of("y", loc.getBlockY()),
                    Arg.of("z", loc.getBlockZ()),
                    Arg.of("action", inputHint(player)));
            return;
        }

        Location first = sel.firstCorner();
        if (first.getWorld() == null || !first.getWorld().equals(world)) {
            this.sessions.setFirstCorner(playerId, loc);
            this.visualizer.showSelectionCorner(player, loc);
            this.locales.send(player, "tool.corner-selected",
                    Arg.of("x", loc.getBlockX()),
                    Arg.of("y", loc.getBlockY()),
                    Arg.of("z", loc.getBlockZ()),
                    Arg.of("action", inputHint(player)));
            return;
        }

        this.sessions.clearSelection(playerId);
        boolean adminBypass = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);

        if (sel.isResizing()) {
            Optional<Claim> targetOpt = this.claims.claimById(sel.resizingClaimId());
            if (targetOpt.isEmpty()) {
                this.locales.send(player, "general.not-in-claim");
                return;
            }
            Claim target = targetOpt.get();
            if (!this.claims.canOwn(player, target)) {
                this.locales.send(player, "general.owner-only");
                playSound(player, "action-denied");
                return;
            }
            ClaimBounds nextBounds = target.bounds().resizeCorner(
                    first.getBlockX(), first.getBlockY(), first.getBlockZ(),
                    loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            ClaimResult result = this.claims.resizeClaim(target.id(), nextBounds, playerId, adminBypass);
            reportMutation(player, result, "claims.resized");
            return;
        }

        ClaimResult result = createForMode(player, mode, sel.subdivisionParentId(), first, loc, adminBypass);
        reportMutation(player, result, "claims.created");
    }

    private ClaimResult createForMode(Player player, ToolSession.Mode mode, Long explicitParentId,
                                      Location a, Location b, boolean adminBypass) {
        Settings.ClaimRules rules = this.settingsSupplier.get().claims();
        World world = a.getWorld();
        int minY = Math.max(rules.maxDepth(), Math.min(a.getBlockY(), b.getBlockY()) - rules.extendIntoGround());
        int maxY = world.getMaxHeight() - 1;

        return switch (mode) {
            case BASIC -> this.claims.createTopLevelClaim(
                    player.getUniqueId(),
                    ClaimBounds.of2d(world.getName(), a.getBlockX(), a.getBlockZ(), b.getBlockX(), b.getBlockZ(),
                            minY, maxY),
                    false, !adminBypass, player.getUniqueId());
            case ADMIN_2D -> {
                if (!adminBypass) {
                    yield ClaimResult.fail(ClaimResult.Status.NO_PERMISSION);
                }
                yield this.claims.createTopLevelClaim(
                        null,
                        ClaimBounds.of2d(world.getName(), a.getBlockX(), a.getBlockZ(), b.getBlockX(), b.getBlockZ(),
                                world.getMinHeight(), maxY),
                        true, false, player.getUniqueId());
            }
            case ADMIN_3D -> {
                if (!adminBypass) {
                    yield ClaimResult.fail(ClaimResult.Status.NO_PERMISSION);
                }
                yield this.claims.createTopLevelClaim(
                        null,
                        ClaimBounds.of3d(world.getName(), a.getBlockX(), a.getBlockY(), a.getBlockZ(),
                                b.getBlockX(), b.getBlockY(), b.getBlockZ()),
                        true, false, player.getUniqueId());
            }
            case SUBDIVIDE_2D, SUBDIVIDE_3D -> {
                Optional<Claim> parentOpt = explicitParentId != null
                        ? this.claims.claimById(explicitParentId)
                        : this.claims.claimAt(world.getName(), a.getBlockX(), a.getBlockY(), a.getBlockZ());
                if (parentOpt.isEmpty()) {
                    yield ClaimResult.fail(ClaimResult.Status.OUTSIDE_PARENT);
                }
                Claim parent = parentOpt.get();
                if (!canManage(player, parent)) {
                    yield ClaimResult.fail(ClaimResult.Status.NO_PERMISSION);
                }
                ClaimBounds subBounds = mode == ToolSession.Mode.SUBDIVIDE_3D
                        ? ClaimBounds.of3d(world.getName(), a.getBlockX(), a.getBlockY(), a.getBlockZ(),
                                b.getBlockX(), b.getBlockY(), b.getBlockZ())
                        : ClaimBounds.of2d(world.getName(), a.getBlockX(), a.getBlockZ(), b.getBlockX(), b.getBlockZ(),
                                parent.bounds().minY(), parent.bounds().maxY());
                yield this.claims.createSubdivision(parent.id(), subBounds, player.getUniqueId());
            }
        };
    }

    private void reportMutation(Player player, ClaimResult result, String successKey) {
        if (result.isSuccess()) {
            Claim claim = result.claim();
            this.visualizer.showClaim(player, claim);
            String name = claim.customName().orElse("Claim #" + claim.id());
            this.locales.send(player, successKey,
                    Arg.of("name", name),
                    Arg.of("width", claim.bounds().width()),
                    Arg.of("length", claim.bounds().length()),
                    Arg.of("area", claim.bounds().area()));
            playSound(player, "claim-created");
            return;
        }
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
            case NO_PERMISSION -> this.locales.send(player, "general.no-permission");
            default -> this.locales.send(player, "general.no-permission");
        }
        playSound(player, "action-denied");
    }

    private boolean canManage(Player player, Claim claim) {
        if (player.hasPermission(BypassRegistry.ADMIN_PERMISSION)) {
            return true;
        }
        return this.claims.effectiveTrust(player.getUniqueId(), claim).includes(TrustLevel.MANAGE);
    }

    private String inputHint(Player player) {
        BedrockInputMode mode = this.bedrock == null
                ? BedrockInputMode.UNKNOWN
                : this.bedrock.client(player.getUniqueId()).inputMode();
        return switch (mode) {
            case TOUCH -> this.locales.raw(player, "hints.use-touch");
            case CONTROLLER -> this.locales.raw(player, "hints.use-controller");
            default -> this.locales.raw(player, "hints.use-mouse");
        };
    }

    private void playSound(Player player, String key) {
        SoundSpec spec = this.settingsSupplier.get().sounds().get(key);
        if (spec != null) {
            VersionSafe.playSound(player, spec);
        }
    }
}
