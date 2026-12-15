package me.cedricrev.mclaims.api.event;

import me.cedricrev.mclaims.api.ClaimSnapshot;
import org.bukkit.event.Event;

public abstract class ClaimEvent extends Event {

    private final ClaimSnapshot claim;

    protected ClaimEvent(ClaimSnapshot claim) {
        this.claim = claim;
    }

    public ClaimSnapshot getClaim() {
        return this.claim;
    }
}
