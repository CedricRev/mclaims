package me.cedricrev.mclaims.model;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.cedricrev.mclaims.api.TrustLevel;

public final class PlayerClaimData {

    private final UUID uuid;
    private int accruedBlocks;
    private int bonusBlocks;
    private boolean visualEnabled;
    private long lastSeen;
    private final Map<String, TrustLevel> globalTrust = new ConcurrentHashMap<>();

    public PlayerClaimData(UUID uuid, int accruedBlocks, int bonusBlocks, boolean visualEnabled,
                           long lastSeen, Map<String, TrustLevel> globalTrust) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.accruedBlocks = Math.max(0, accruedBlocks);
        this.bonusBlocks = bonusBlocks;
        this.visualEnabled = visualEnabled;
        this.lastSeen = lastSeen;
        if (globalTrust != null) {
            globalTrust.forEach((key, level) -> {
                if (key != null && !key.isBlank() && level != null && level != TrustLevel.NONE) {
                    this.globalTrust.put(Claim.normalizeTarget(key), level);
                }
            });
        }
    }

    public UUID uuid() {
        return this.uuid;
    }

    public int accruedBlocks() {
        return this.accruedBlocks;
    }

    public void setAccruedBlocks(int accruedBlocks) {
        this.accruedBlocks = Math.max(0, accruedBlocks);
    }

    public int bonusBlocks() {
        return this.bonusBlocks;
    }

    public void setBonusBlocks(int bonusBlocks) {
        this.bonusBlocks = bonusBlocks;
    }

    public void adjustBonusBlocks(int delta) {
        this.bonusBlocks += delta;
    }

    public int totalBlocks() {
        return Math.max(0, this.accruedBlocks + this.bonusBlocks);
    }

    public boolean visualEnabled() {
        return this.visualEnabled;
    }

    public void setVisualEnabled(boolean visualEnabled) {
        this.visualEnabled = visualEnabled;
    }

    public long lastSeen() {
        return this.lastSeen;
    }

    public void setLastSeen(long lastSeen) {
        this.lastSeen = lastSeen;
    }

    public Map<String, TrustLevel> globalTrust() {
        return Map.copyOf(this.globalTrust);
    }

    public TrustLevel globalTrustFor(UUID targetId) {
        TrustLevel specific = this.globalTrust.getOrDefault(Claim.targetOf(targetId), TrustLevel.NONE);
        TrustLevel pub = this.globalTrust.getOrDefault(Claim.PUBLIC_TARGET, TrustLevel.NONE);
        return specific.higher(pub);
    }

    public void putGlobalTrust(String target, TrustLevel level) {
        String key = Claim.normalizeTarget(target);
        if (level == null || level == TrustLevel.NONE) {
            this.globalTrust.remove(key);
        } else {
            this.globalTrust.put(key, level);
        }
    }

    public void clearGlobalTrust() {
        this.globalTrust.clear();
    }
}
