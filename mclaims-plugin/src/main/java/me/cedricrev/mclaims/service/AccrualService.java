package me.cedricrev.mclaims.service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.scheduler.Task;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class AccrualService implements Listener {

    private static final long TICK_INTERVAL = 1200L;

    private final Scheduler scheduler;
    private final ClaimService claims;
    private final Supplier<Settings> settingsSupplier;
    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();
    private final Map<UUID, Double> fractional = new ConcurrentHashMap<>();
    private Task task;

    public AccrualService(Scheduler scheduler, ClaimService claims, Supplier<Settings> settingsSupplier) {
        this.scheduler = scheduler;
        this.claims = claims;
        this.settingsSupplier = settingsSupplier;
    }

    public void start() {
        stop();
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.lastActivity.put(player.getUniqueId(), now);
        }
        this.task = this.scheduler.runTimer(this::tickAll, TICK_INTERVAL, TICK_INTERVAL);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
    }

    public void tickAll() {
        Settings.BlockRules rules = this.settingsSupplier.get().blocks();
        if (rules.accruedPerHour() <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            accrueOneMinute(player, rules, now);
        }
    }

    public int accrueOneMinute(Player player, Settings.BlockRules rules, long nowMs) {
        if (player == null || rules.accruedPerHour() <= 0) {
            return 0;
        }
        UUID id = player.getUniqueId();
        int cap = rules.maxAccruedFor(player);
        int current = this.claims.accruedBlocks(id);
        if (current >= cap) {
            return 0;
        }
        double perMinute = rules.accruedPerHour() / 60.0;
        if (isAfk(id, rules, nowMs)) {
            perMinute = perMinute * (rules.afkAccrualPercent() / 100.0);
        }
        if (perMinute <= 0.0) {
            return 0;
        }
        double total = this.fractional.getOrDefault(id, 0.0) + perMinute;
        int whole = (int) Math.floor(total);
        this.fractional.put(id, total - whole);
        if (whole <= 0) {
            return 0;
        }
        int next = (int) Math.min((long) cap, (long) current + whole);
        int gained = next - current;
        if (gained > 0) {
            this.claims.setAccruedBlocks(id, next);
        }
        return gained;
    }

    public boolean isAfk(UUID playerId, Settings.BlockRules rules, long nowMs) {
        if (rules.afkIdleMinutes() <= 0) {
            return false;
        }
        Long seen = this.lastActivity.get(playerId);
        if (seen == null) {
            return false;
        }
        return nowMs - seen >= rules.afkIdleMinutes() * 60_000L;
    }

    public void recordActivity(UUID playerId, long nowMs) {
        if (playerId != null) {
            this.lastActivity.put(playerId, nowMs);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        this.lastActivity.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to != null && (from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ())) {
            this.lastActivity.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        this.lastActivity.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        this.lastActivity.remove(id);
        this.fractional.remove(id);
    }
}
