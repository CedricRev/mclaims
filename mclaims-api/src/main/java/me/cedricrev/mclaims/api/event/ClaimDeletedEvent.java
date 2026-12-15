package me.cedricrev.mclaims.api.event;

import java.util.List;
import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.HandlerList;

public final class ClaimDeletedEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final List<ClaimSnapshot> deletedChildren;
    private final UUID actorId;
    private final ClaimDeleteEvent.Reason reason;

    public ClaimDeletedEvent(ClaimSnapshot claim, List<ClaimSnapshot> deletedChildren, UUID actorId,
                             ClaimDeleteEvent.Reason reason) {
        super(claim);
        this.deletedChildren = List.copyOf(deletedChildren);
        this.actorId = actorId;
        this.reason = reason;
    }

    public List<ClaimSnapshot> getDeletedChildren() {
        return this.deletedChildren;
    }

    public UUID getActorId() {
        return this.actorId;
    }

    public ClaimDeleteEvent.Reason getReason() {
        return this.reason;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
