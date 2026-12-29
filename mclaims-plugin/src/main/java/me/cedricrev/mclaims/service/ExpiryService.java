package me.cedricrev.mclaims.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Logger;
import me.cedricrev.mclaims.api.event.ClaimDeleteEvent;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.PlayerClaimData;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.scheduler.Task;
import org.bukkit.Bukkit;

public final class ExpiryService {

    private static final long DAY_MS = 86_400_000L;

    private final Scheduler scheduler;
    private final ClaimService claims;
    private final Supplier<Settings> settingsSupplier;
    private final Logger logger;
    private Task task;

    public ExpiryService(Scheduler scheduler, ClaimService claims, Supplier<Settings> settingsSupplier, Logger logger) {
        this.scheduler = scheduler;
        this.claims = claims;
        this.settingsSupplier = settingsSupplier;
        this.logger = logger;
    }

    public void start() {
        stop();
        int intervalMinutes = this.settingsSupplier.get().expiration().checkIntervalMinutes();
        long ticks = Math.max(1L, intervalMinutes) * 1200L;
        this.task = this.scheduler.runTimer(() -> sweep(System.currentTimeMillis()), ticks, ticks);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
    }

    public int sweep(long nowMs) {
        Settings.ExpirationRules rules = this.settingsSupplier.get().expiration();
        if (rules.inactiveDays() <= 0 && rules.unusedClaimDays() <= 0 && rules.chestClaimDays() <= 0) {
            return 0;
        }
        List<Long> expiredIds = new ArrayList<>();
        for (Claim claim : this.claims.allClaims()) {
            if (claim.isSubdivision() || claim.isAdminClaim() || claim.ownerId() == null) {
                continue;
            }
            if (shouldExpire(claim, rules, nowMs)) {
                expiredIds.add(claim.id());
            }
        }
        int removed = 0;
        for (long id : expiredIds) {
            if (this.claims.deleteClaim(id, null, ClaimDeleteEvent.Reason.EXPIRED).isSuccess()) {
                removed++;
            }
        }
        if (removed > 0 && this.logger != null) {
            this.logger.info("Expired " + removed + " inactive claim(s).");
        }
        return removed;
    }

    public boolean shouldExpire(Claim claim, Settings.ExpirationRules rules, long nowMs) {
        UUID ownerId = claim.ownerId();
        if (ownerId == null || claim.isSubdivision()) {
            return false;
        }
        if (Bukkit.getServer() != null && Bukkit.getPlayer(ownerId) != null) {
            return false;
        }
        PlayerClaimData data = this.claims.playerData(ownerId);
        int totalBlocks = data.accruedBlocks() + data.bonusBlocks();
        if (rules.exemptTotalBlocks() > 0 && totalBlocks >= rules.exemptTotalBlocks()) {
            return false;
        }
        if (rules.exemptBonusBlocks() > 0 && data.bonusBlocks() >= rules.exemptBonusBlocks()) {
            return false;
        }
        long idleMs = Math.max(0L, nowMs - data.lastSeen());
        if (rules.inactiveDays() > 0 && idleMs >= rules.inactiveDays() * DAY_MS) {
            return true;
        }
        int chestArea = chestClaimMaxArea();
        if (rules.chestClaimDays() > 0 && claim.bounds().area() <= chestArea
                && this.claims.claimsOf(ownerId).size() == 1
                && idleMs >= rules.chestClaimDays() * DAY_MS) {
            return true;
        }
        if (rules.unusedClaimDays() > 0 && claim.directTrust().isEmpty()
                && claim.customName().isEmpty()
                && idleMs >= rules.unusedClaimDays() * DAY_MS) {
            return true;
        }
        return false;
    }

    private int chestClaimMaxArea() {
        int radius = this.settingsSupplier.get().claims().autoChestClaimRadius();
        int side = radius > 0 ? (radius * 2 + 1) : 9;
        return side * side;
    }
}
