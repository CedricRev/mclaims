package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

public final class ClaimResizeEvent extends ClaimEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ClaimBoundsSnapshot newBounds;
    private final UUID actorId;
    private boolean cancelled;

    public ClaimResizeEvent(ClaimSnapshot claim, ClaimBoundsSnapshot newBounds, UUID actorId) {
        super(claim);
        this.newBounds = newBounds;
        this.actorId = actorId;
    }

    public ClaimBoundsSnapshot getNewBounds() {
        return this.newBounds;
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
