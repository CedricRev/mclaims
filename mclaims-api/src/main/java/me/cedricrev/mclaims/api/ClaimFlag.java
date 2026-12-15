package me.cedricrev.mclaims.api;

import java.util.Locale;

public enum ClaimFlag {
    EXPLOSIONS("explosions", false),
    WITHER_EXPLOSIONS("wither-explosions", false),
    FIRE_SPREAD("fire-spread", false),
    MOB_GRIEFING("mob-griefing", false),
    PVP("pvp", false),
    ALLOW_NEIGHBORS("allow-neighbors", false),
    BOUNDARY_ALERTS("boundary-alerts", true);

    private final String key;
    private final boolean defaultValue;

    ClaimFlag(String key, boolean defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
    }

    public String key() {
        return this.key;
    }

    public boolean defaultValue() {
        return this.defaultValue;
    }

    public static ClaimFlag fromKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        for (ClaimFlag flag : values()) {
            if (flag.key.equals(normalized)) {
                return flag;
            }
        }
        return null;
    }
}
