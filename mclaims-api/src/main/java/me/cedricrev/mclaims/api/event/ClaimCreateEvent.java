package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class ClaimCreateEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID ownerId;
    private final Long parentId;
    private final ClaimBoundsSnapshot bounds;
    private boolean cancelled;

    public ClaimCreateEvent(UUID ownerId, Long parentId, ClaimBoundsSnapshot bounds) {
        this.ownerId = ownerId;
        this.parentId = parentId;
        this.bounds = bounds;
    }

    public UUID getOwnerId() {
        return this.ownerId;
    }

    public Long getParentId() {
        return this.parentId;
    }

    public ClaimBoundsSnapshot getBounds() {
        return this.bounds;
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
