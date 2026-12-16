package me.cedricrev.mclaims.service;

import java.util.Objects;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.api.event.ClaimEnterEvent;
import me.cedricrev.mclaims.api.event.ClaimLeaveEvent;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.protection.ProtectionGuard;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public final class StandingListener implements Listener {

    private final StandingTracker tracker;
    private final ClaimService claims;
    private final ProtectionGuard guard;
    private final LocaleManager locales;

    public StandingListener(StandingTracker tracker, ClaimService claims, ProtectionGuard guard, LocaleManager locales) {
        this.tracker = tracker;
        this.claims = claims;
        this.guard = guard;
        this.locales = locales;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        this.claims.markSeen(player.getUniqueId());
        this.tracker.update(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()
                && Objects.equals(from.getWorld(), to.getWorld())) {
            return;
        }
        handleTransition(event.getPlayer(), to);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() != null) {
            handleTransition(event.getPlayer(), event.getTo());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        handleTransition(event.getPlayer(), event.getPlayer().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        this.tracker.remove(player.getUniqueId());
        this.guard.clearPlayer(player.getUniqueId());
    }

    private void handleTransition(Player player, Location to) {
        StandingState previous = this.tracker.get(player);
        StandingState next = this.tracker.compute(player.getUniqueId(), to);
        this.tracker.put(player.getUniqueId(), next);

        Long prevId = previous.claim() == null ? null : previous.claim().id();
        Long nextId = next.claim() == null ? null : next.claim().id();
        if (Objects.equals(prevId, nextId)) {
            return;
        }

        Settings.VisualRules visuals = this.guard.settings().visuals();
        if (previous.claim() != null) {
            Bukkit.getPluginManager().callEvent(new ClaimLeaveEvent(player, previous.claim()));
            if (next.claim() == null && visuals.enterLeaveActionbar()) {
                sendLeaveHud(player, previous.claim());
            }
        }
        if (next.claim() != null) {
            Bukkit.getPluginManager().callEvent(new ClaimEnterEvent(player, next.claim(), next));
            if (visuals.enterLeaveActionbar()) {
                sendEnterHud(player, next);
            }
        }
    }

    private void sendEnterHud(Player player, StandingState state) {
        ClaimSnapshot claim = state.claim();
        if (claim == null || this.locales == null) {
            return;
        }
        if (claim.greeting() != null && !claim.greeting().isBlank()) {
            this.locales.sendActionBarComponent(player, this.locales.get(player, "standing.greeting", Arg.of("msg", claim.greeting())));
            return;
        }
        String owner = resolveOwner(player, claim);
        String name = claim.customName().orElse(claim.isAdminClaim()
                ? this.locales.raw(player, "standing.admin-claim")
                : this.locales.raw(player, "standing.owner-claim").replace("<owner>", owner));
        if (claim.isAdminClaim()) {
            this.locales.sendActionBar(player, "hud.enter-admin", Arg.of("name", name));
        } else if (state.owner()) {
            this.locales.sendActionBar(player, "hud.enter-own", Arg.of("name", name));
        } else {
            this.locales.sendActionBar(player, "hud.enter-other", Arg.of("owner", owner), Arg.of("name", name));
        }
    }

    private void sendLeaveHud(Player player, ClaimSnapshot claim) {
        if (claim == null || this.locales == null) {
            return;
        }
        if (claim.farewell() != null && !claim.farewell().isBlank()) {
            this.locales.sendActionBarComponent(player, this.locales.get(player, "standing.farewell", Arg.of("msg", claim.farewell())));
            return;
        }
        String owner = resolveOwner(player, claim);
        String name = claim.customName().orElse(claim.isAdminClaim()
                ? this.locales.raw(player, "standing.admin-claim")
                : this.locales.raw(player, "standing.owner-claim").replace("<owner>", owner));
        this.locales.sendActionBar(player, "hud.leave", Arg.of("name", name), Arg.of("owner", owner));
    }

    private String resolveOwner(Player player, ClaimSnapshot claim) {
        return this.claims.claimById(claim.id())
                .map(this.guard::resolveOwnerName)
                .orElse(this.locales.raw(player, claim.isAdminClaim() ? "standing.admin-owner" : "standing.unknown-owner"));
    }
}
