package me.cedricrev.mclaims.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.config.SoundSpec;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class ScrollResizeSession {

    public record Active(long claimId, ClaimBounds original, ClaimBounds preview) {
    }

    private final ClaimService claims;
    private final BorderVisualizer visualizer;
    private final LocaleManager locales;
    private final Supplier<Settings> settingsSupplier;
    private final Map<UUID, Active> active = new ConcurrentHashMap<>();

    public ScrollResizeSession(ClaimService claims, BorderVisualizer visualizer, LocaleManager locales,
                               Supplier<Settings> settingsSupplier) {
        this.claims = claims;
        this.visualizer = visualizer;
        this.locales = locales;
        this.settingsSupplier = settingsSupplier;
    }

    public boolean isActive(UUID playerId) {
        return playerId != null && this.active.containsKey(playerId);
    }

    public Optional<Active> get(UUID playerId) {
        return playerId == null ? Optional.empty() : Optional.ofNullable(this.active.get(playerId));
    }

    public void start(Player player, Claim claim) {
        if (player == null || claim == null) {
            return;
        }
        Active session = new Active(claim.id(), claim.bounds(), claim.bounds());
        this.active.put(player.getUniqueId(), session);
        if (this.visualizer != null) {
            this.visualizer.showBounds(player, claim.bounds());
        }
        if (this.locales != null) {
            this.locales.send(player, "scroll.started", Arg.of("dims", claim.bounds().dimensionsLabel()));
        }
    }

    public boolean handleScroll(Player player, int prevSlot, int nextSlot) {
        Active current = this.active.get(player.getUniqueId());
        if (current == null) {
            return false;
        }
        int delta = slotDelta(prevSlot, nextSlot);
        if (delta == 0) {
            return false;
        }
        ClaimBounds.Face face = facingOf(player.getLocation(), current.preview().is3d());
        ClaimBounds updated = current.preview().expandFace(face, delta);
        if (updated == null) {
            return true;
        }
        Active next = new Active(current.claimId(), current.original(), updated);
        this.active.put(player.getUniqueId(), next);
        if (this.visualizer != null) {
            this.visualizer.showBounds(player, updated);
        }
        if (this.locales != null) {
            long costDelta = updated.area() - current.original().area();
            String deltaText = costDelta >= 0 ? "+" + costDelta : Long.toString(costDelta);
            this.locales.sendActionBar(player, "scroll.preview",
                    Arg.of("face", face.name()),
                    Arg.of("dims", updated.dimensionsLabel()),
                    Arg.of("area", updated.area()),
                    Arg.of("delta", deltaText));
        }
        return true;
    }

    public ClaimResult confirm(Player player) {
        Active current = this.active.remove(player.getUniqueId());
        if (current == null) {
            return ClaimResult.fail(ClaimResult.Status.NOT_FOUND);
        }
        Optional<Claim> target = this.claims.claimById(current.claimId());
        if (target.isEmpty() || !this.claims.canOwn(player, target.get())) {
            if (this.locales != null) {
                this.locales.send(player, "general.owner-only");
            }
            return ClaimResult.fail(ClaimResult.Status.NO_PERMISSION);
        }
        boolean adminBypass = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);
        ClaimResult result = this.claims.resizeClaim(current.claimId(), current.preview(),
                player.getUniqueId(), adminBypass);
        if (result.isSuccess()) {
            if (this.visualizer != null) {
                this.visualizer.showClaim(player, result.claim());
            }
            if (this.locales != null) {
                this.locales.send(player, "claims.resized",
                        Arg.of("name", claimLabel(result.claim())),
                        Arg.of("width", result.claim().bounds().width()),
                        Arg.of("length", result.claim().bounds().length()),
                        Arg.of("area", result.claim().bounds().area()));
            }
            playSound(player, "claim-created");
        } else {
            if (this.visualizer != null) {
                this.visualizer.showBounds(player, current.original());
            }
            sendFailure(player, result);
        }
        return result;
    }

    public void cancel(Player player) {
        if (player == null) {
            return;
        }
        Active removed = this.active.remove(player.getUniqueId());
        if (removed != null) {
            if (this.visualizer != null) {
                this.visualizer.clear(player.getUniqueId());
            }
            if (this.locales != null) {
                this.locales.send(player, "scroll.cancelled");
            }
        }
    }

    public void clear(UUID playerId) {
        if (playerId != null) {
            this.active.remove(playerId);
        }
    }

    public static int slotDelta(int prevSlot, int nextSlot) {
        int diff = nextSlot - prevSlot;
        if (diff == 0) {
            return 0;
        }
        if (diff > 4) {
            diff -= 9;
        } else if (diff < -4) {
            diff += 9;
        }
        return Integer.compare(diff, 0);
    }

    public static ClaimBounds.Face facingOf(Location location, boolean allowVertical) {
        if (allowVertical) {
            float pitch = location.getPitch();
            if (pitch <= -55.0f) {
                return ClaimBounds.Face.UP;
            }
            if (pitch >= 55.0f) {
                return ClaimBounds.Face.DOWN;
            }
        }
        float yaw = location.getYaw() % 360.0f;
        if (yaw < 0.0f) {
            yaw += 360.0f;
        }
        if (yaw >= 45.0f && yaw < 135.0f) {
            return ClaimBounds.Face.WEST;
        }
        if (yaw >= 135.0f && yaw < 225.0f) {
            return ClaimBounds.Face.NORTH;
        }
        if (yaw >= 225.0f && yaw < 315.0f) {
            return ClaimBounds.Face.EAST;
        }
        return ClaimBounds.Face.SOUTH;
    }

    private void sendFailure(Player player, ClaimResult result) {
        if (this.locales == null) {
            return;
        }
        Settings settings = this.settingsSupplier == null ? null : this.settingsSupplier.get();
        int minWidth = settings == null ? 5 : settings.claims().minWidth();
        int minArea = settings == null ? 100 : settings.claims().minArea();
        switch (result.status()) {
            case NOT_ENOUGH_BLOCKS -> this.locales.send(player, "claims.not-enough-blocks",
                    Arg.of("needed", result.neededBlocks()), Arg.of("available", result.availableBlocks()));
            case TOO_SMALL -> this.locales.send(player, "claims.too-small",
                    Arg.of("min_width", minWidth), Arg.of("min_area", minArea));
            case OVERLAPS -> this.locales.send(player, "claims.overlaps");
            case TOO_CLOSE -> this.locales.send(player, "claims.too-close", Arg.of("distance", result.minDistance()));
            case OUTSIDE_PARENT -> this.locales.send(player, "claims.outside-parent");
            case CHILDREN_OUTSIDE -> this.locales.send(player, "claims.children-outside");
            default -> this.locales.send(player, "general.no-permission");
        }
        playSound(player, "action-denied");
    }

    private void playSound(Player player, String key) {
        if (this.settingsSupplier == null || player == null) {
            return;
        }
        SoundSpec spec = this.settingsSupplier.get().sounds().get(key);
        if (spec != null) {
            VersionSafe.playSound(player, spec);
        }
    }

    private static String claimLabel(Claim claim) {
        return claim.customName().orElse("Claim #" + claim.id());
    }
}
