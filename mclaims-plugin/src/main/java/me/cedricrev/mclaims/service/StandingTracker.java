package me.cedricrev.mclaims.service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.cedricrev.mclaims.api.StandingState;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class StandingTracker {

    private final ClaimService claims;
    private final Map<UUID, StandingState> cache = new ConcurrentHashMap<>();

    public StandingTracker(ClaimService claims) {
        this.claims = claims;
    }

    public StandingState get(Player player) {
        if (player == null) {
            return StandingState.WILDERNESS;
        }
        return this.cache.computeIfAbsent(player.getUniqueId(), id -> compute(id, player.getLocation()));
    }

    public StandingState update(Player player) {
        if (player == null) {
            return StandingState.WILDERNESS;
        }
        StandingState next = compute(player.getUniqueId(), player.getLocation());
        this.cache.put(player.getUniqueId(), next);
        return next;
    }

    public StandingState compute(UUID playerId, Location location) {
        if (playerId == null || location == null || location.getWorld() == null) {
            return StandingState.WILDERNESS;
        }
        return this.claims.standingState(playerId, location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public void put(UUID playerId, StandingState state) {
        if (playerId == null) {
            return;
        }
        if (state == null) {
            this.cache.remove(playerId);
        } else {
            this.cache.put(playerId, state);
        }
    }

    public void remove(UUID playerId) {
        if (playerId != null) {
            this.cache.remove(playerId);
        }
    }

    public void invalidateAll() {
        this.cache.clear();
    }
}
