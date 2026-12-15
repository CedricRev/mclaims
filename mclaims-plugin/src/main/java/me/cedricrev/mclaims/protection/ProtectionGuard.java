package me.cedricrev.mclaims.protection;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.config.SoundSpec;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Location;
import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.projectiles.ProjectileSource;

public final class ProtectionGuard {

    private final ClaimService claims;
    private final BypassRegistry bypass;
    private final Supplier<Settings> settingsSupplier;
    private final LocaleManager locales;
    private final Function<UUID, String> ownerNameResolver;
    private final Map<String, Long> throttleTimestamps = new ConcurrentHashMap<>();

    public ProtectionGuard(ClaimService claims, BypassRegistry bypass, Supplier<Settings> settingsSupplier,
                           LocaleManager locales, Function<UUID, String> ownerNameResolver) {
        this.claims = claims;
        this.bypass = bypass;
        this.settingsSupplier = settingsSupplier;
        this.locales = locales;
        this.ownerNameResolver = ownerNameResolver == null ? uuid -> uuid.toString().substring(0, 8) : ownerNameResolver;
    }

    public Settings settings() {
        return this.settingsSupplier.get();
    }

    public Settings.ProtectionRules rules() {
        return this.settingsSupplier.get().protection();
    }

    public boolean isIgnoring(Player player) {
        return this.bypass.isIgnoring(player);
    }

    public Optional<Claim> claimAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }
        return this.claims.claimAt(location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public Optional<Claim> topLevelClaimAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }
        return this.claims.topLevelClaimAt(location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public boolean checkBuild(Player player, Location location) {
        return check(player, location, TrustLevel.BUILD, "denials.no-build");
    }

    public boolean checkContainer(Player player, Location location) {
        return check(player, location, TrustLevel.CONTAINER, "denials.no-container");
    }

    public boolean checkAccess(Player player, Location location) {
        return check(player, location, TrustLevel.ACCESS, "denials.no-access");
    }

    public boolean checkSilent(Player player, Location location, TrustLevel required) {
        if (player == null || location == null || location.getWorld() == null) {
            return true;
        }
        if (this.bypass.isIgnoring(player)) {
            return true;
        }
        Optional<Claim> claimOpt = claimAt(location);
        if (claimOpt.isEmpty()) {
            return true;
        }
        return this.claims.effectiveTrust(player.getUniqueId(), claimOpt.get()).includes(required);
    }

    public boolean check(Player player, Location location, TrustLevel required, String denialKey) {
        if (player == null || location == null || location.getWorld() == null) {
            return true;
        }
        if (this.bypass.isIgnoring(player)) {
            return true;
        }
        Optional<Claim> claimOpt = claimAt(location);
        if (claimOpt.isEmpty()) {
            return true;
        }
        Claim claim = claimOpt.get();
        if (this.claims.effectiveTrust(player.getUniqueId(), claim).includes(required)) {
            return true;
        }
        sendDenied(player, claim, denialKey);
        return false;
    }

    public boolean checkPvpAllowed(Player attacker, Player victim) {
        if (attacker == null || victim == null || attacker.getUniqueId().equals(victim.getUniqueId())) {
            return true;
        }
        if (this.bypass.isIgnoring(attacker)) {
            return true;
        }
        Claim blocked = findPvpBlockingClaim(victim.getLocation())
                .or(() -> findPvpBlockingClaim(attacker.getLocation()))
                .orElse(null);
        if (blocked == null) {
            return true;
        }
        sendDenied(attacker, blocked, "denials.pvp-protected");
        return false;
    }

    public Optional<Claim> findPvpBlockingClaim(Location location) {
        Optional<Claim> claimOpt = claimAt(location);
        if (claimOpt.isEmpty()) {
            return Optional.empty();
        }
        Claim claim = claimOpt.get();
        if (claim.flags().get(ClaimFlag.PVP)) {
            return Optional.empty();
        }
        Settings.ProtectionRules rules = rules();
        boolean blocked = claim.isAdminClaim()
                ? rules.protectPlayersInAdminClaims()
                : rules.protectPlayersInClaims();
        return blocked ? Optional.of(claim) : Optional.empty();
    }

    public void maybeExtendDown(Player actor, Location location) {
        if (actor == null || location == null || location.getWorld() == null) {
            return;
        }
        String world = location.getWorld().getName();
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        int extend = settings().claims().extendIntoGround();
        int maxDepth = settings().claims().maxDepth();
        for (Claim candidate : this.claims.index().nearbyTopLevel(world, x, z, x, z, 0, null)) {
            ClaimBounds bounds = candidate.bounds();
            if (bounds.is3d() || !bounds.contains2d(x, z) || y >= bounds.minY()) {
                continue;
            }
            if (!this.claims.effectiveTrust(actor.getUniqueId(), candidate).includes(TrustLevel.BUILD)) {
                continue;
            }
            int targetMinY = Math.max(maxDepth, y - extend);
            if (targetMinY < bounds.minY()) {
                this.claims.resizeClaim(candidate.id(), bounds.extendDownTo(targetMinY), actor.getUniqueId(), true);
            }
            return;
        }
    }

    public boolean isSameClaimOwner(Claim source, Claim target) {
        if (target == null) {
            return true;
        }
        if (source == null) {
            return false;
        }
        Claim sourceRoot = this.claims.index().rootOf(source);
        Claim targetRoot = this.claims.index().rootOf(target);
        if (sourceRoot.id() == targetRoot.id()) {
            return true;
        }
        return sourceRoot.ownerId() != null && sourceRoot.ownerId().equals(targetRoot.ownerId());
    }

    public void sendBoundaryAlert(Player actor, Claim targetClaim, String messageKey) {
        if (actor == null || targetClaim == null || !targetClaim.flags().get(ClaimFlag.BOUNDARY_ALERTS)) {
            return;
        }
        sendDenied(actor, targetClaim, messageKey);
    }

    public void sendDenied(Player player, Claim claim, String messageKey) {
        if (player == null || this.locales == null || messageKey == null) {
            return;
        }
        if (!tryAcquireThrottle(player.getUniqueId(), messageKey)) {
            return;
        }
        String owner = resolveOwnerName(claim);
        if (rules().sendDenialsToActionbar()) {
            this.locales.sendActionBar(player, messageKey, Arg.of("owner", owner));
        } else {
            this.locales.send(player, messageKey, Arg.of("owner", owner));
        }
        SoundSpec sound = settings().sounds().get("action-denied");
        if (sound != null) {
            VersionSafe.playSound(player, sound);
        }
    }

    public String resolveOwnerName(Claim claim) {
        if (claim == null) {
            return "";
        }
        Claim root = this.claims.index().rootOf(claim);
        if (root.ownerId() == null) {
            return "Admin";
        }
        return this.ownerNameResolver.apply(root.ownerId());
    }

    public boolean tryAcquireThrottle(UUID playerId, String key) {
        int seconds = rules().denialThrottleSeconds();
        if (seconds <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        long windowMs = seconds * 1000L;
        String composite = playerId + ":" + key;
        Long previous = this.throttleTimestamps.get(composite);
        if (previous != null && now - previous < windowMs) {
            return false;
        }
        this.throttleTimestamps.put(composite, now);
        return true;
    }

    public void clearPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        String prefix = playerId + ":";
        this.throttleTimestamps.keySet().removeIf(k -> k.startsWith(prefix));
        this.bypass.remove(playerId);
    }

    public static Player resolvePlayerAttacker(Entity entity) {
        if (entity == null) {
            return null;
        }
        if (entity instanceof Player player) {
            return player;
        }
        if (entity instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            return shooter instanceof Player player ? player : null;
        }
        if (entity instanceof TNTPrimed tnt) {
            return resolvePlayerAttacker(tnt.getSource());
        }
        if (entity instanceof AreaEffectCloud cloud) {
            ProjectileSource source = cloud.getSource();
            return source instanceof Player player ? player : null;
        }
        if (entity instanceof Tameable tameable && tameable.isTamed()) {
            AnimalTamer owner = tameable.getOwner();
            return owner instanceof Player player ? player : null;
        }
        return null;
    }
}
