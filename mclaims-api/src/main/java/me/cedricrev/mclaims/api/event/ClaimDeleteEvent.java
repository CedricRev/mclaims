package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

public final class ClaimDeleteEvent extends ClaimEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID actorId;
    private final Reason reason;
    private boolean cancelled;

    public enum Reason {
        ABANDON,
        ADMIN_DELETE,
        EXPIRED,
        MERGE,
        API
    }

    public ClaimDeleteEvent(ClaimSnapshot claim, UUID actorId, Reason reason) {
        super(claim);
        this.actorId = actorId;
        this.reason = reason;
    }

    public UUID getActorId() {
        return this.actorId;
    }

    public Reason getReason() {
        return this.reason;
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
