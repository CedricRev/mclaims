package me.cedricrev.mclaims.api;

import java.util.Optional;
import org.bukkit.Bukkit;

public final class MClaimsProvider {

    private static volatile MClaimsAPI instance;

    private MClaimsProvider() {
    }

    public static Optional<MClaimsAPI> api() {
        MClaimsAPI current = instance;
        if (current != null) {
            return Optional.of(current);
        }
        if (Bukkit.getServer() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(Bukkit.getServicesManager().load(MClaimsAPI.class));
    }

    public static void register(MClaimsAPI api) {
        instance = api;
    }

    public static void unregister() {
        instance = null;
    }
}
