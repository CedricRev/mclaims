package me.cedricrev.mclaims.storage;

public final class Tables {

    public static final String CLAIMS = "claims";
    public static final String CLAIM_TRUST = "claim_trust";
    public static final String PLAYER_DATA = "player_data";
    public static final String GLOBAL_TRUST = "global_trust";
    public static final String META = "meta";

    private Tables() {
    }

    public static String[] ordered() {
        return new String[] {
            CLAIMS,
            CLAIM_TRUST,
            PLAYER_DATA,
            GLOBAL_TRUST,
            META
        };
    }
}
