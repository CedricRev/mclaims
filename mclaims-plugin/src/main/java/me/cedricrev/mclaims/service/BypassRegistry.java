package me.cedricrev.mclaims.service;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;

public final class BypassRegistry {

    public static final String ADMIN_PERMISSION = "mclaims.admin";

    private final Set<UUID> ignoring = ConcurrentHashMap.newKeySet();

    public boolean isIgnoring(Player player) {
        if (player == null) {
            return false;
        }
        return this.ignoring.contains(player.getUniqueId()) && player.hasPermission(ADMIN_PERMISSION);
    }

    public boolean toggle(UUID playerId) {
        if (this.ignoring.remove(playerId)) {
            return false;
        }
        this.ignoring.add(playerId);
        return true;
    }

    public void setIgnoring(UUID playerId, boolean value) {
        if (value) {
            this.ignoring.add(playerId);
        } else {
            this.ignoring.remove(playerId);
        }
    }

    public void remove(UUID playerId) {
        this.ignoring.remove(playerId);
    }
}
