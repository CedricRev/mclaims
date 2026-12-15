package me.cedricrev.mclaims.api;

import java.util.Locale;
import java.util.Optional;

public record StandingState(
        Kind kind,
        ClaimKind claimKind,
        ClaimSnapshot claim,
        TrustLevel trustLevel,
        boolean owner,
        int subdivisionDepth
) {

    public enum Kind {
        WILDERNESS,
        OWN_CLAIM,
        OWN_SUBDIVISION,
        TRUSTED_CLAIM,
        TRUSTED_SUBDIVISION,
        OTHER_CLAIM,
        OTHER_SUBDIVISION,
        ADMIN_CLAIM,
        ADMIN_SUBDIVISION;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum ClaimKind {
        WILDERNESS("wilderness"),
        CLAIM_2D("2d_claim"),
        SUBDIVISION_2D("2d_subdivision"),
        SUBDIVISION_3D("3d_subdivision"),
        ADMIN_2D("admin_2d"),
        ADMIN_3D("admin_3d");

        private final String key;

        ClaimKind(String key) {
            this.key = key;
        }

        public String key() {
            return this.key;
        }
    }

    public static final StandingState WILDERNESS = new StandingState(
            Kind.WILDERNESS,
            ClaimKind.WILDERNESS,
            null,
            TrustLevel.NONE,
            false,
            0
    );

    public boolean inClaim() {
        return this.claim != null;
    }

    public Optional<ClaimSnapshot> claimOptional() {
        return Optional.ofNullable(this.claim);
    }

    public boolean isSubdivision() {
        return this.claim != null && this.claim.isSubdivision();
    }

    public boolean is3d() {
        return this.claim != null && this.claim.bounds().is3d();
    }

    public boolean isAdminClaim() {
        return this.claim != null && this.claim.isAdminClaim();
    }
}
