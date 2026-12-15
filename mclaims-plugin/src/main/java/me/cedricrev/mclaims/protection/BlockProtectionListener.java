package me.cedricrev.mclaims.protection;

import java.util.Optional;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.compat.BlockClassifier;
import me.cedricrev.mclaims.model.Claim;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;

public final class BlockProtectionListener implements Listener {

    private final ProtectionGuard guard;

    public BlockProtectionListener(ProtectionGuard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (BlockClassifier.isIgnored(event.getBlock().getType(), this.guard.rules())) {
            return;
        }
        if (!this.guard.checkBuild(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (BlockClassifier.isIgnored(event.getBlockPlaced().getType(), this.guard.rules())) {
            return;
        }
        if (!this.guard.checkBuild(event.getPlayer(), event.getBlockPlaced().getLocation())) {
            event.setCancelled(true);
            return;
        }
        this.guard.maybeExtendDown(event.getPlayer(), event.getBlockPlaced().getLocation());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockMultiPlace(BlockMultiPlaceEvent event) {
        for (BlockState state : event.getReplacedBlockStates()) {
            if (!this.guard.checkBuild(event.getPlayer(), state.getLocation())) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        if (!this.guard.checkBuild(event.getPlayer(), target.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!this.guard.checkBuild(event.getPlayer(), event.getBlockClicked().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent event) {
        if (!this.guard.checkContainer(event.getPlayer(), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        Player actor = event.getPlayer();
        if (actor == null) {
            actor = ProtectionGuard.resolvePlayerAttacker(event.getIgnitingEntity());
        }
        if (actor != null) {
            if (!this.guard.checkBuild(actor, event.getBlock().getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        Optional<Claim> claimOpt = this.guard.claimAt(event.getBlock().getLocation());
        if (claimOpt.isEmpty()) {
            return;
        }
        Claim claim = claimOpt.get();
        if (!claim.flags().get(ClaimFlag.FIRE_SPREAD) && !this.guard.rules().fireSpreadsInClaims()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockFertilize(BlockFertilizeEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        event.getBlocks().removeIf(state -> !this.guard.checkBuild(player, state.getLocation()));
        if (event.getBlocks().isEmpty() && !this.guard.checkBuild(player, event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityBlockForm(EntityBlockFormEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Player player) {
            if (!this.guard.checkBuild(player, event.getBlock().getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        Optional<Claim> claimOpt = this.guard.claimAt(event.getBlock().getLocation());
        if (claimOpt.isPresent() && !claimOpt.get().flags().get(ClaimFlag.MOB_GRIEFING)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof FallingBlock) {
            return;
        }
        Player actor = ProtectionGuard.resolvePlayerAttacker(entity);
        if (actor != null) {
            if (!this.guard.checkBuild(actor, event.getBlock().getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        Optional<Claim> claimOpt = this.guard.claimAt(event.getBlock().getLocation());
        if (claimOpt.isEmpty()) {
            return;
        }
        if (!claimOpt.get().flags().get(ClaimFlag.MOB_GRIEFING)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent event) {
        boolean requireBuild = this.guard.rules().signsRequireBuildTrust();
        boolean allowed = requireBuild
                ? this.guard.checkBuild(event.getPlayer(), event.getBlock().getLocation())
                : this.guard.checkContainer(event.getPlayer(), event.getBlock().getLocation());
        if (!allowed) {
            event.setCancelled(true);
        }
    }

    public static boolean isSoilTrample(Material material) {
        return material == Material.FARMLAND || material == Material.TURTLE_EGG || material == Material.SNIFFER_EGG;
    }
}
