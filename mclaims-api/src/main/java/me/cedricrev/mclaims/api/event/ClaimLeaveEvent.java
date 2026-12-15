package me.cedricrev.mclaims.api.event;

import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

public final class ClaimLeaveEvent extends ClaimEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;

    public ClaimLeaveEvent(Player player, ClaimSnapshot claim) {
        super(claim);
        this.player = player;
    }

    public Player getPlayer() {
        return this.player;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
