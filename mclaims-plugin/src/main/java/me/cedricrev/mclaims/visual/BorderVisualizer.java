package me.cedricrev.mclaims.visual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.scheduler.Task;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

public final class BorderVisualizer {

    private static final long PERIOD_TICKS = 10L;
    private static final int MAX_EDGE_POINTS = 140;

    private final Scheduler scheduler;
    private final ClaimService claims;
    private final Supplier<Settings> settingsSupplier;
    private final Map<UUID, Task> active = new ConcurrentHashMap<>();

    public BorderVisualizer(Scheduler scheduler, ClaimService claims, Supplier<Settings> settingsSupplier) {
        this.scheduler = scheduler;
        this.claims = claims;
        this.settingsSupplier = settingsSupplier;
    }

    public void showClaim(Player player, Claim claim) {
        if (player == null || claim == null || !this.claims.playerData(player.getUniqueId()).visualEnabled()) {
            return;
        }
        showBounds(player, List.of(claim.bounds()));
    }

    public void showBounds(Player player, ClaimBounds bounds) {
        if (player == null || bounds == null || !this.claims.playerData(player.getUniqueId()).visualEnabled()) {
            return;
        }
        showBounds(player, List.of(bounds));
    }

    public int showNearby(Player player) {
        if (player == null || player.getWorld() == null) {
            return 0;
        }
        int radius = this.settingsSupplier.get().visuals().nearbyRadius();
        int px = player.getLocation().getBlockX();
        int pz = player.getLocation().getBlockZ();
        List<Claim> nearby = this.claims.index().nearbyTopLevel(
                player.getWorld().getName(), px - radius, pz - radius, px + radius, pz + radius, 0, null);
        if (nearby.isEmpty()) {
            return 0;
        }
        List<ClaimBounds> bounds = new ArrayList<>(nearby.size());
        for (Claim claim : nearby) {
            bounds.add(claim.bounds());
        }
        showBounds(player, bounds);
        return bounds.size();
    }

    public void showSelectionCorner(Player player, Location corner) {
        if (player == null || corner == null || corner.getWorld() == null) {
            return;
        }
        if (!this.claims.playerData(player.getUniqueId()).visualEnabled()) {
            return;
        }
        clear(player.getUniqueId());
        Settings.VisualRules rules = this.settingsSupplier.get().visuals();
        Particle cornerParticle = VersionSafe.particle(rules.cornerParticle(), Particle.FLAME);
        int height = rules.pillarHeight();
        int ticksRemaining = Math.max(1, (rules.durationSeconds() * 20) / (int) PERIOD_TICKS);
        UUID playerId = player.getUniqueId();
        int[] counter = new int[]{ticksRemaining};
        Task task = this.scheduler.runForTimer(player, () -> {
            Player online = Bukkit.getPlayer(playerId);
            if (online == null || !online.isOnline() || !online.getWorld().equals(corner.getWorld())
                    || counter[0]-- <= 0) {
                clear(playerId);
                return;
            }
            spawnPillar(online, cornerParticle, corner.getBlockX(), corner.getBlockY(), corner.getBlockZ(), height);
        }, 0L, PERIOD_TICKS);
        this.active.put(playerId, task);
    }

    public void clear(UUID playerId) {
        if (playerId == null) {
            return;
        }
        Task old = this.active.remove(playerId);
        if (old != null) {
            old.cancel();
        }
    }

    public void clearAll() {
        this.active.values().forEach(Task::cancel);
        this.active.clear();
    }

    private void showBounds(Player player, List<ClaimBounds> list) {
        clear(player.getUniqueId());
        Settings.VisualRules rules = this.settingsSupplier.get().visuals();
        Particle borderParticle = VersionSafe.particle(rules.borderParticle(), Particle.END_ROD);
        Particle cornerParticle = VersionSafe.particle(rules.cornerParticle(), Particle.FLAME);
        int pillarHeight = rules.pillarHeight();
        int iterations = Math.max(1, (rules.durationSeconds() * 20) / (int) PERIOD_TICKS);
        UUID playerId = player.getUniqueId();
        int[] counter = new int[]{iterations};

        Task task = this.scheduler.runForTimer(player, () -> {
            Player online = Bukkit.getPlayer(playerId);
            if (online == null || !online.isOnline() || counter[0]-- <= 0) {
                clear(playerId);
                return;
            }
            World world = online.getWorld();
            String worldName = world.getName();
            int baseY = online.getLocation().getBlockY();
            for (ClaimBounds b : list) {
                if (!b.world().equals(worldName)) {
                    continue;
                }
                renderBounds(online, b, baseY, borderParticle, cornerParticle, pillarHeight);
            }
        }, 0L, PERIOD_TICKS);
        this.active.put(playerId, task);
    }

    private void renderBounds(Player player, ClaimBounds b, int playerY,
                              Particle border, Particle corner, int pillarHeight) {
        int yLow = b.is3d() ? b.minY() : playerY;
        int yHigh = b.is3d() ? b.maxY() : playerY + pillarHeight;

        spawnPillar(player, corner, b.minX(), yLow, b.minZ(), Math.min(pillarHeight, Math.max(1, yHigh - yLow + 1)));
        spawnPillar(player, corner, b.maxX(), yLow, b.minZ(), Math.min(pillarHeight, Math.max(1, yHigh - yLow + 1)));
        spawnPillar(player, corner, b.minX(), yLow, b.maxZ(), Math.min(pillarHeight, Math.max(1, yHigh - yLow + 1)));
        spawnPillar(player, corner, b.maxX(), yLow, b.maxZ(), Math.min(pillarHeight, Math.max(1, yHigh - yLow + 1)));

        int perimeter = Math.max(1, 2 * (b.width() + b.length()));
        int step = Math.max(1, perimeter / MAX_EDGE_POINTS);

        drawHorizontalEdge(player, border, b.minX(), b.maxX(), b.minZ(), yLow, step, true);
        drawHorizontalEdge(player, border, b.minX(), b.maxX(), b.maxZ(), yLow, step, true);
        drawHorizontalEdge(player, border, b.minZ(), b.maxZ(), b.minX(), yLow, step, false);
        drawHorizontalEdge(player, border, b.minZ(), b.maxZ(), b.maxX(), yLow, step, false);

        if (b.is3d() && b.maxY() > b.minY()) {
            drawHorizontalEdge(player, border, b.minX(), b.maxX(), b.minZ(), b.maxY(), step, true);
            drawHorizontalEdge(player, border, b.minX(), b.maxX(), b.maxZ(), b.maxY(), step, true);
            drawHorizontalEdge(player, border, b.minZ(), b.maxZ(), b.minX(), b.maxY(), step, false);
            drawHorizontalEdge(player, border, b.minZ(), b.maxZ(), b.maxX(), b.maxY(), step, false);
        }
    }

    private void drawHorizontalEdge(Player player, Particle particle, int from, int to,
                                    int fixed, int y, int step, boolean alongX) {
        double py = y + 0.5;
        for (int i = from; i <= to; i += step) {
            double x = alongX ? i + 0.5 : fixed + 0.5;
            double z = alongX ? fixed + 0.5 : i + 0.5;
            player.spawnParticle(particle, x, py, z, 1, 0, 0, 0, 0);
        }
    }

    private void spawnPillar(Player player, Particle particle, int x, int baseY, int z, int height) {
        for (int dy = 0; dy < height; dy++) {
            player.spawnParticle(particle, x + 0.5, baseY + dy + 0.5, z + 0.5, 1, 0, 0, 0, 0);
        }
    }
}
