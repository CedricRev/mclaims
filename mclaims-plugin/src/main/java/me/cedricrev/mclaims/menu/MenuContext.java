package me.cedricrev.mclaims.menu;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.config.SoundSpec;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimResult;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.ScrollResizeSession;
import me.cedricrev.mclaims.service.StandingTracker;
import me.cedricrev.mclaims.service.TeleportService;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mclaims.tool.ToolMatcher;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.player.NameResolver;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.entity.Player;

public final class MenuContext {

    private final ClaimService claims;
    private final StandingTracker standing;
    private final TeleportService teleports;
    private final BorderVisualizer visualizer;
    private final ToolMatcher toolMatcher;
    private final ToolSession toolSession;
    private final ScrollResizeSession scrollResize;
    private final LocaleManager locales;
    private final Screens screens;
    private final NameResolver nameResolver;
    private final Supplier<Settings> settingsSupplier;
    private final Function<UUID, String> ownerNameResolver;

    public MenuContext(ClaimService claims, StandingTracker standing, TeleportService teleports,
                       BorderVisualizer visualizer, ToolMatcher toolMatcher, ToolSession toolSession,
                       ScrollResizeSession scrollResize, LocaleManager locales, Screens screens,
                       NameResolver nameResolver, Supplier<Settings> settingsSupplier,
                       Function<UUID, String> ownerNameResolver) {
        this.claims = claims;
        this.standing = standing;
        this.teleports = teleports;
        this.visualizer = visualizer;
        this.toolMatcher = toolMatcher;
        this.toolSession = toolSession;
        this.scrollResize = scrollResize;
        this.locales = locales;
        this.screens = screens;
        this.nameResolver = nameResolver;
        this.settingsSupplier = settingsSupplier;
        this.ownerNameResolver = ownerNameResolver;
    }

    public ClaimService claims() {
        return this.claims;
    }

    public StandingTracker standing() {
        return this.standing;
    }

    public TeleportService teleports() {
        return this.teleports;
    }

    public BorderVisualizer visualizer() {
        return this.visualizer;
    }

    public ToolMatcher toolMatcher() {
        return this.toolMatcher;
    }

    public ToolSession toolSession() {
        return this.toolSession;
    }

    public ScrollResizeSession scrollResize() {
        return this.scrollResize;
    }

    public LocaleManager locales() {
        return this.locales;
    }

    public Screens screens() {
        return this.screens;
    }

    public NameResolver nameResolver() {
        return this.nameResolver;
    }

    public Settings settings() {
        return this.settingsSupplier.get();
    }

    public String ownerName(Claim claim) {
        if (claim == null) {
            return "";
        }
        Claim root = this.claims.index().rootOf(claim);
        if (root.ownerId() == null) {
            return "Admin";
        }
        return this.ownerNameResolver.apply(root.ownerId());
    }

    public String displayName(UUID uuid) {
        if (uuid == null) {
            return "Admin";
        }
        return this.ownerNameResolver.apply(uuid);
    }

    public String claimLabel(Claim claim) {
        if (claim == null) {
            return "";
        }
        return claim.customName().orElse(claim.isAdminClaim() ? "Admin Claim #" + claim.id() : "Claim #" + claim.id());
    }

    public boolean canManage(Player player, Claim claim) {
        if (player == null || claim == null) {
            return false;
        }
        if (player.hasPermission(BypassRegistry.ADMIN_PERMISSION)) {
            return true;
        }
        return this.claims.effectiveTrust(player.getUniqueId(), claim).includes(TrustLevel.MANAGE);
    }

    public String trustLabel(Player viewer, TrustLevel level) {
        return this.locales.raw(viewer, "trust.level." + level.name().toLowerCase());
    }

    public void playSound(Player player, String key) {
        SoundSpec spec = settings().sounds().get(key);
        if (spec != null) {
            VersionSafe.playSound(player, spec);
        }
    }

    public void sendFailure(Player player, ClaimResult result) {
        Settings.ClaimRules rules = settings().claims();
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
}
