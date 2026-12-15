package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

public final class ClaimTransferEvent extends ClaimEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID previousOwnerId;
    private final UUID newOwnerId;
    private final UUID actorId;
    private boolean cancelled;

    public ClaimTransferEvent(ClaimSnapshot claim, UUID previousOwnerId, UUID newOwnerId, UUID actorId) {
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
