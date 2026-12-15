package me.cedricrev.mclaims.model;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import me.cedricrev.mclaims.api.TrustLevel;

public final class Claim {

    public static final String PUBLIC_TARGET = "public";

    private final long id;
    private Long parentId;
    private ClaimBounds bounds;
    private UUID ownerId;
    private String name;
    private ClaimSpawn spawn;
    private boolean inheritNothing;
    private ClaimFlags flags;
    private final Map<String, TrustLevel> directTrust = new ConcurrentHashMap<>();
    private final long createdAt;
    private long updatedAt;

    public Claim(long id, Long parentId, ClaimBounds bounds, UUID ownerId, String name, ClaimSpawn spawn,
                 boolean inheritNothing, ClaimFlags flags, Map<String, TrustLevel> directTrust,
                 long createdAt, long updatedAt) {
        this.id = id;
        this.parentId = parentId;
        this.bounds = Objects.requireNonNull(bounds, "bounds");
        this.ownerId = ownerId;
        this.name = name == null || name.isBlank() ? null : name.trim();
        this.spawn = spawn;
        this.inheritNothing = inheritNothing;
        this.flags = flags == null ? ClaimFlags.DEFAULT : flags;
        if (directTrust != null) {
            directTrust.forEach((key, level) -> {
                if (key != null && !key.isBlank() && level != null && level != TrustLevel.NONE) {
                    this.directTrust.put(normalizeTarget(key), level);
                }
            });
        }
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static String normalizeTarget(String target) {
        return target.trim().toLowerCase();
    }

    public static String targetOf(UUID playerId) {
        return playerId.toString().toLowerCase();
    }

    public long id() {
        return this.id;
    }

    public Long parentId() {
        return this.parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public boolean isSubdivision() {
        return this.parentId != null;
    }

    public boolean isAdminClaim() {
        return this.ownerId == null;
    }

    public ClaimBounds bounds() {
        return this.bounds;
    }

    public void setBounds(ClaimBounds bounds) {
        this.bounds = Objects.requireNonNull(bounds, "bounds");
    }

    public UUID ownerId() {
        return this.ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public String name() {
        return this.name;
    }

    public Optional<String> customName() {
        return Optional.ofNullable(this.name);
    }

    public void setName(String name) {
        this.name = name == null || name.isBlank() ? null : name.trim();
    }

    public ClaimSpawn spawn() {
        return this.spawn;
    }

    public void setSpawn(ClaimSpawn spawn) {
        this.spawn = spawn;
    }

    public boolean inheritNothing() {
        return this.inheritNothing;
    }

    public void setInheritNothing(boolean inheritNothing) {
        this.inheritNothing = inheritNothing;
    }

    public ClaimFlags flags() {
        return this.flags;
    }

    public void setFlags(ClaimFlags flags) {
        this.flags = flags == null ? ClaimFlags.DEFAULT : flags;
    }

    public Map<String, TrustLevel> directTrust() {
        return Map.copyOf(this.directTrust);
    }

    public TrustLevel directTrustFor(String target) {
        if (target == null) {
            return TrustLevel.NONE;
        }
        return this.directTrust.getOrDefault(normalizeTarget(target), TrustLevel.NONE);
    }

    public TrustLevel directTrustFor(UUID playerId) {
        TrustLevel specific = directTrustFor(targetOf(playerId));
        TrustLevel publicLevel = directTrustFor(PUBLIC_TARGET);
        return specific.higher(publicLevel);
    }

    public void putTrust(String target, TrustLevel level) {
        String key = normalizeTarget(target);
        if (level == null || level == TrustLevel.NONE) {
            this.directTrust.remove(key);
        } else {
            this.directTrust.put(key, level);
        }
    }

    public void clearTrust() {
        this.directTrust.clear();
    }

    public long createdAt() {
        return this.createdAt;
    }

    public long updatedAt() {
        return this.updatedAt;
    }

    public void touch(long now) {
        this.updatedAt = now;
    }

    public ClaimSnapshot toSnapshot() {
        return new ClaimSnapshot(
                this.id,
                this.parentId,
                this.bounds.toSnapshot(),
                this.ownerId,
                this.name,
                this.inheritNothing,
                this.flags.values(),
                this.flags.greeting(),
                this.flags.farewell(),
                Map.copyOf(this.directTrust)
        );
    }
}
