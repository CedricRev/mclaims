package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

public final class ClaimMergeEvent extends ClaimEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ClaimSnapshot secondaryClaim;
    private final ClaimBoundsSnapshot mergedBounds;
    private final UUID actorId;
    private boolean cancelled;

    public ClaimMergeEvent(ClaimSnapshot primaryClaim, ClaimSnapshot secondaryClaim,
                           ClaimBoundsSnapshot mergedBounds, UUID actorId) {
        super(primaryClaim);
        this.secondaryClaim = secondaryClaim;
        this.mergedBounds = mergedBounds;
        this.actorId = actorId;
    }

    public ClaimSnapshot getSecondaryClaim() {
        return this.secondaryClaim;
    }

    public ClaimBoundsSnapshot getMergedBounds() {
        return this.mergedBounds;
    }

    public UUID getActorId() {
        return this.actorId;
    }

    @Override
    public boolean isCancelled() {
        return this.cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
