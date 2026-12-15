package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.HandlerList;

public final class ClaimCreatedEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID actorId;

    public ClaimCreatedEvent(ClaimSnapshot claim, UUID actorId) {
        super(claim);
        this.actorId = actorId;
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
