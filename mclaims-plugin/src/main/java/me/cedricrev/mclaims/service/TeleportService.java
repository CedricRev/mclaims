package me.cedricrev.mclaims.service;

import java.util.Optional;
import java.util.function.Supplier;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimSpawn;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.teleport.CombatTags;
import me.cedricrev.mseries.core.teleport.Cooldowns;
import me.cedricrev.mseries.core.teleport.TeleportResult;
import me.cedricrev.mseries.core.teleport.Teleports;
import me.cedricrev.mseries.core.teleport.Warmup;
import me.cedricrev.mseries.core.teleport.Warmups;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class TeleportService {

    private final ClaimService claims;
    private final Supplier<Settings> settingsSupplier;
    private final LocaleManager locales;
    private final Teleports teleports;
    private final Warmups warmups;
    private final CombatTags combatTags;
    private final Cooldowns tpCooldowns = new Cooldowns();
    private final Cooldowns trappedCooldowns = new Cooldowns();

    public TeleportService(Plugin plugin, Scheduler scheduler, ClaimService claims,
                           Supplier<Settings> settingsSupplier, LocaleManager locales) {
        this.claims = claims;
        this.settingsSupplier = settingsSupplier;
        this.locales = locales;
        this.teleports = Teleports.create(plugin, scheduler);
        this.warmups = Warmups.create(plugin, scheduler);
        this.combatTags = CombatTags.create(plugin, () -> this.settingsSupplier.get().teleport().combatLockSeconds());
    }

    public void teleportToClaim(Player player, Claim claim) {
        if (player == null || claim == null) {
            return;
        }
        Settings.TeleportRules rules = this.settingsSupplier.get().teleport();
        if (!rules.enabled()) {
            this.locales.send(player, "teleport.disabled");
            return;
        }
        boolean bypass = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);
        if (!bypass) {
            int combat = this.combatTags.remaining(player.getUniqueId());
            if (combat > 0) {
                this.locales.send(player, "teleport.combat", Arg.of("seconds", combat));
                return;
            }
            int cd = this.tpCooldowns.remaining(player.getUniqueId());
            if (cd > 0) {
                this.locales.send(player, "teleport.cooldown", Arg.of("seconds", cd));
                return;
            }
        }

        Location target = resolveTarget(claim);
        if (target == null) {
            this.locales.send(player, "teleport.no-world");
            return;
        }

        Warmup warmup = bypass
                ? Warmup.instant()
                : new Warmup(rules.warmupSeconds(), rules.cancelOnMove(), rules.cancelOnDamage());
        if (warmup.seconds() > 0) {
            this.locales.send(player, "teleport.warmup", Arg.of("seconds", warmup.seconds()));
        }
        this.warmups.start(player, warmup, () -> {
            this.teleports.teleport(player, target, rules.safeLandingRadius()).thenAccept(result -> {
                if (result == TeleportResult.SUCCESS) {
                    if (!bypass) {
                        this.tpCooldowns.start(player.getUniqueId(), rules.cooldownSeconds());
                    }
                    String name = claim.customName().orElse("Claim #" + claim.id());
                    this.locales.send(player, "teleport.success", Arg.of("name", name));
                } else {
                    sendFailure(player, result);
                }
            });
        }, reason -> sendCancelReason(player, reason));
    }

    public void escapeTrapped(Player player) {
        if (player == null || player.getWorld() == null) {
            return;
        }
        Location loc = player.getLocation();
        Optional<Claim> claimOpt = this.claims.topLevelClaimAt(
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (claimOpt.isEmpty()) {
            this.locales.send(player, "teleport.not-trapped");
            return;
        }
        Claim claim = claimOpt.get();
        Settings.TeleportRules rules = this.settingsSupplier.get().teleport();
        if (claim.isAdminClaim() && !rules.allowTrappedInAdminClaims()
                && !player.hasPermission(BypassRegistry.ADMIN_PERMISSION)) {
            this.locales.send(player, "teleport.trapped-admin-denied");
            return;
        }
        boolean bypass = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);
        if (!bypass) {
            int combat = this.combatTags.remaining(player.getUniqueId());
            if (combat > 0) {
                this.locales.send(player, "teleport.combat", Arg.of("seconds", combat));
                return;
            }
            int cd = this.trappedCooldowns.remaining(player.getUniqueId());
            if (cd > 0) {
                this.locales.send(player, "teleport.cooldown", Arg.of("seconds", cd));
                return;
            }
        }

        Location escape = findNearestEscape(loc, claim.bounds());
        if (escape == null) {
            this.locales.send(player, "teleport.unsafe");
            return;
        }
        this.teleports.teleport(player, escape, rules.safeLandingRadius()).thenAccept(result -> {
            if (result == TeleportResult.SUCCESS) {
                if (!bypass) {
                    this.trappedCooldowns.start(player.getUniqueId(), rules.trappedCooldownSeconds());
                }
                this.locales.send(player, "teleport.escaped");
            } else {
                sendFailure(player, result);
            }
        });
    }

    public void cancelAll() {
        this.warmups.cancelAll();
        this.tpCooldowns.clearAll();
        this.trappedCooldowns.clearAll();
    }

    private Location resolveTarget(Claim claim) {
        ClaimBounds bounds = claim.bounds();
        World world = Bukkit.getWorld(bounds.world());
        if (world == null) {
            return null;
        }
        ClaimSpawn custom = claim.spawn();
        if (custom != null) {
            return new Location(world, custom.x(), custom.y(), custom.z(), custom.yaw(), custom.pitch());
        }
        int cx = bounds.centerX();
        int cz = bounds.centerZ();
        int y = bounds.is3d()
                ? Math.max(bounds.minY() + 1, (bounds.minY() + bounds.maxY()) / 2)
                : world.getHighestBlockYAt(cx, cz) + 1;
        return new Location(world, cx + 0.5, y, cz + 0.5);
    }

    private Location findNearestEscape(Location from, ClaimBounds bounds) {
        World world = from.getWorld();
        if (world == null) {
            return null;
        }
        int px = from.getBlockX();
        int pz = from.getBlockZ();
        int[][] candidates = new int[][]{
                {bounds.minX() - 2, pz},
                {bounds.maxX() + 2, pz},
                {px, bounds.minZ() - 2},
                {px, bounds.maxZ() + 2}
        };
        Location best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int[] c : candidates) {
            int tx = c[0];
            int tz = c[1];
            int ty = world.getHighestBlockYAt(tx, tz) + 1;
            if (this.claims.claimAt(world.getName(), tx, ty, tz).isPresent()) {
                continue;
            }
            double dx = tx - px;
            double dz = tz - pz;
            double distSq = dx * dx + dz * dz;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = new Location(world, tx + 0.5, ty, tz + 0.5, from.getYaw(), from.getPitch());
            }
        }
        if (best != null) {
            return best;
        }
        int fx = bounds.maxX() + 3;
        int fz = bounds.maxZ() + 3;
        int fy = world.getHighestBlockYAt(fx, fz) + 1;
        return new Location(world, fx + 0.5, fy, fz + 0.5, from.getYaw(), from.getPitch());
    }

    private void sendFailure(Player player, TeleportResult result) {
        switch (result) {
            case UNSAFE -> this.locales.send(player, "teleport.unsafe");
            case NO_WORLD -> this.locales.send(player, "teleport.no-world");
            case FAILED -> this.locales.send(player, "teleport.failed");
            default -> {
            }
        }
    }

    private void sendCancelReason(Player player, Warmups.Reason reason) {
        if (reason == Warmups.Reason.MOVED) {
            this.locales.send(player, "teleport.cancelled-move");
        } else if (reason == Warmups.Reason.DAMAGED) {
            this.locales.send(player, "teleport.cancelled-damage");
        }
    }
}
