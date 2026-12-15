package me.cedricrev.mclaims.api;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public record ClaimSnapshot(
        long id,
        Long parentId,
        ClaimBoundsSnapshot bounds,
        UUID ownerId,
        String name,
        boolean inheritNothing,
        Map<ClaimFlag, Boolean> flags,
        String greeting,
        String farewell,
        Map<String, TrustLevel> directTrust
) {

    public ClaimSnapshot {
        flags = flags == null ? Map.of() : Map.copyOf(flags);
        directTrust = directTrust == null ? Map.of() : Map.copyOf(directTrust);
    }

    public boolean isAdminClaim() {
        return this.ownerId == null;
    }

    public boolean isSubdivision() {
        return this.parentId != null;
    }

    public Optional<Long> parent() {
        return Optional.ofNullable(this.parentId);
    }

    public Optional<UUID> owner() {
        return Optional.ofNullable(this.ownerId);
    }

    public Optional<String> customName() {
        return this.name == null || this.name.isBlank() ? Optional.empty() : Optional.of(this.name);
    }

    public boolean flag(ClaimFlag flag) {
        return this.flags.getOrDefault(flag, flag.defaultValue());
    }
}
