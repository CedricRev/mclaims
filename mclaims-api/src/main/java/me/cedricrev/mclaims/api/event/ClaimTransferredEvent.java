package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.HandlerList;

public final class ClaimTransferredEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID previousOwnerId;
    private final UUID newOwnerId;
    private final UUID actorId;

    public ClaimTransferredEvent(ClaimSnapshot claim, UUID previousOwnerId, UUID newOwnerId, UUID actorId) {
        super(claim);
        this.previousOwnerId = previousOwnerId;
        this.newOwnerId = newOwnerId;
        this.actorId = actorId;
    }

    public UUID getPreviousOwnerId() {
        return this.previousOwnerId;
    }

    public UUID getNewOwnerId() {
        return this.newOwnerId;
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
