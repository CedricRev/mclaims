package me.cedricrev.mclaims.service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;

public final class ToolSession {

    public enum Mode {
        BASIC,
        SUBDIVIDE_2D,
        SUBDIVIDE_3D,
        ADMIN_2D,
        ADMIN_3D
    }

    public record Selection(
            Mode mode,
            Location firstCorner,
            Long resizingClaimId,
            Long subdivisionParentId
    ) {

        public boolean isResizing() {
            return this.resizingClaimId != null;
        }
    }

    private final Map<UUID, Selection> sessions = new ConcurrentHashMap<>();

    public Mode mode(UUID playerId) {
        Selection sel = this.sessions.get(playerId);
        return sel == null ? Mode.BASIC : sel.mode();
    }

    public Selection get(UUID playerId) {
        return this.sessions.get(playerId);
    }

    public void setMode(UUID playerId, Mode mode) {
        setMode(playerId, mode, null);
    }

    public void setMode(UUID playerId, Mode mode, Long subdivisionParentId) {
        if (playerId == null) {
            return;
        }
        Mode target = mode == null ? Mode.BASIC : mode;
        if (target == Mode.BASIC && subdivisionParentId == null) {
            this.sessions.remove(playerId);
            return;
        }
        this.sessions.put(playerId, new Selection(target, null, null, subdivisionParentId));
    }

    public void setFirstCorner(UUID playerId, Location corner) {
        if (playerId == null || corner == null) {
            return;
        }
        Selection current = this.sessions.get(playerId);
        Mode mode = current == null ? Mode.BASIC : current.mode();
        Long parentId = current == null ? null : current.subdivisionParentId();
        this.sessions.put(playerId, new Selection(mode, corner.clone(), null, parentId));
    }

    public void startCornerResize(UUID playerId, long claimId, Location corner) {
        if (playerId == null || corner == null) {
            return;
        }
        Selection current = this.sessions.get(playerId);
        Mode mode = current == null ? Mode.BASIC : current.mode();
        this.sessions.put(playerId, new Selection(mode, corner.clone(), claimId, null));
    }

    public void clearSelection(UUID playerId) {
        if (playerId == null) {
            return;
        }
        Selection current = this.sessions.get(playerId);
        if (current == null || current.mode() == Mode.BASIC) {
            this.sessions.remove(playerId);
        } else {
            this.sessions.put(playerId, new Selection(current.mode(), null, null, current.subdivisionParentId()));
        }
    }

    public void clear(UUID playerId) {
        if (playerId != null) {
            this.sessions.remove(playerId);
        }
    }
}
