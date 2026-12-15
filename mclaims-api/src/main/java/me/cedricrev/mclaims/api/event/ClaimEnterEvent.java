package me.cedricrev.mclaims.api.event;

import me.cedricrev.mclaims.api.ClaimSnapshot;
import me.cedricrev.mclaims.api.StandingState;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

public final class ClaimEnterEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final StandingState standingState;

    public ClaimEnterEvent(Player player, ClaimSnapshot claim, StandingState standingState) {
        super(claim);
        this.player = player;
        this.standingState = standingState;
    }

    public Player getPlayer() {
        return this.player;
    }

    public StandingState getStandingState() {
        return this.standingState;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
