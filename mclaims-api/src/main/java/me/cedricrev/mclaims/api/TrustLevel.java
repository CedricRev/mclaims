package me.cedricrev.mclaims.api;

import java.util.Locale;

public enum TrustLevel {
    NONE(0),
    NEIGHBOR(1),
    ACCESS(2),
    CONTAINER(3),
    BUILD(4),
    MANAGE(5);

    private final int rank;

    TrustLevel(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return this.rank;
    }

    public boolean includes(TrustLevel required) {
        if (required == null || required == NONE) {
            return true;
        }
        return this.rank >= required.rank;
    }

    public TrustLevel higher(TrustLevel other) {
        if (other == null) {
            return this;
        }
        return other.rank > this.rank ? other : this;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static TrustLevel parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return NONE;
        }
        try {
            return TrustLevel.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }
}
