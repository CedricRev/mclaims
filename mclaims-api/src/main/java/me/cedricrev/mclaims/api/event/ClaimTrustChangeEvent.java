package me.cedricrev.mclaims.api.event;

import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import me.cedricrev.mclaims.api.TrustLevel;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

public final class ClaimTrustChangeEvent extends ClaimEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String target;
    private final TrustLevel previousLevel;
    private final TrustLevel newLevel;
    private final UUID actorId;
    private boolean cancelled;

    public ClaimTrustChangeEvent(ClaimSnapshot claim, String target, TrustLevel previousLevel,
                                 TrustLevel newLevel, UUID actorId) {
        super(claim);
        this.target = target;
        this.previousLevel = previousLevel;
        this.newLevel = newLevel;
        this.actorId = actorId;
    }

    public String getTarget() {
        return this.target;
    }

    public TrustLevel getPreviousLevel() {
        return this.previousLevel;
    }

    public TrustLevel getNewLevel() {
        return this.newLevel;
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
