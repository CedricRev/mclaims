package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.HandlerList;

public final class ClaimResizedEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ClaimBoundsSnapshot previousBounds;
    private final UUID actorId;

    public ClaimResizedEvent(ClaimSnapshot claim, ClaimBoundsSnapshot previousBounds, UUID actorId) {
        super(claim);
        this.previousBounds = previousBounds;
        this.actorId = actorId;
    }

    public ClaimBoundsSnapshot getPreviousBounds() {
        return this.previousBounds;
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
