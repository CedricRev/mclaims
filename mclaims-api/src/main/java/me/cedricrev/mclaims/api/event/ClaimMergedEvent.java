package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.HandlerList;

public final class ClaimMergedEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ClaimSnapshot absorbedClaim;
    private final UUID actorId;

    public ClaimMergedEvent(ClaimSnapshot mergedClaim, ClaimSnapshot absorbedClaim, UUID actorId) {
        super(mergedClaim);
        this.absorbedClaim = absorbedClaim;
        this.actorId = actorId;
    }

    public ClaimSnapshot getAbsorbedClaim() {
        return this.absorbedClaim;
    }

    public UUID getActorId() {
        return this.actorId;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
