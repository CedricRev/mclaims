package me.cedricrev.mclaims.protection;

import java.util.List;
import java.util.Optional;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.model.Claim;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.world.StructureGrowEvent;

public final class CrossBorderListener implements Listener {

    private final ProtectionGuard guard;

    public CrossBorderListener(ProtectionGuard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (isPistonBlocked(event.getBlock(), event.getBlocks(), event.getDirection(), true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (isPistonBlocked(event.getBlock(), event.getBlocks(), event.getDirection(), false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        Optional<Claim> destOpt = this.guard.claimAt(event.getToBlock().getLocation());
        if (destOpt.isEmpty()) {
            return;
        }
        Optional<Claim> srcOpt = this.guard.claimAt(event.getBlock().getLocation());
        if (!this.guard.isSameClaimOwner(srcOpt.orElse(null), destOpt.get())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        Block source = event.getBlock();
        if (!(source.getBlockData() instanceof Directional directional)) {
            return;
        }
        Block target = source.getRelative(directional.getFacing());
        Optional<Claim> destOpt = this.guard.claimAt(target.getLocation());
        if (destOpt.isEmpty()) {
            return;
        }
        Optional<Claim> srcOpt = this.guard.claimAt(source.getLocation());
        if (!this.guard.isSameClaimOwner(srcOpt.orElse(null), destOpt.get())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockSpread(BlockSpreadEvent event) {
        Optional<Claim> destOpt = this.guard.claimAt(event.getBlock().getLocation());
        if (destOpt.isEmpty()) {
            return;
        }
        Claim dest = destOpt.get();
        Material newType = event.getNewState().getType();
        if (newType == Material.FIRE || newType == Material.SOUL_FIRE) {
            if (!dest.flags().get(ClaimFlag.FIRE_SPREAD) && !this.guard.rules().fireSpreadsInClaims()) {
                event.setCancelled(true);
            }
            return;
        }
        Optional<Claim> srcOpt = this.guard.claimAt(event.getSource().getLocation());
        if (!this.guard.isSameClaimOwner(srcOpt.orElse(null), dest)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        Optional<Claim> claimOpt = this.guard.claimAt(event.getBlock().getLocation());
        if (claimOpt.isEmpty()) {
            return;
        }
        Claim claim = claimOpt.get();
        if (!claim.flags().get(ClaimFlag.FIRE_SPREAD) && !this.guard.rules().fireDamagesInClaims()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStructureGrow(StructureGrowEvent event) {
        Player player = event.getPlayer();
        Claim origin = this.guard.claimAt(event.getLocation()).orElse(null);
        event.getBlocks().removeIf(state -> {
            Optional<Claim> targetOpt = this.guard.claimAt(state.getLocation());
            if (targetOpt.isEmpty()) {
                return false;
            }
            if (player != null) {
                return !this.guard.checkSilent(player, state.getLocation(), me.cedricrev.mclaims.api.TrustLevel.BUILD);
            }
            return !this.guard.isSameClaimOwner(origin, targetOpt.get());
        });
    }

    private boolean isPistonBlocked(Block piston, List<Block> movedBlocks, BlockFace direction, boolean extending) {
        String mode = this.guard.rules().pistonMovement();
        if ("IGNORED".equals(mode)) {
            return false;
        }
        Claim pistonClaim = this.guard.claimAt(piston.getLocation()).orElse(null);
        Block headBlock = extending ? piston.getRelative(direction) : piston.getRelative(direction.getOppositeFace());
        Claim headClaim = this.guard.claimAt(headBlock.getLocation()).orElse(null);
        if (!this.guard.isSameClaimOwner(pistonClaim, headClaim)) {
            return true;
        }
        for (Block block : movedBlocks) {
            Claim blockClaim = this.guard.claimAt(block.getLocation()).orElse(null);
            if (!this.guard.isSameClaimOwner(pistonClaim, blockClaim)) {
                return true;
            }
            Block target = block.getRelative(direction);
            Claim targetClaim = this.guard.claimAt(target.getLocation()).orElse(null);
            if (!this.guard.isSameClaimOwner(pistonClaim, targetClaim)) {
                return true;
            }
        }
        return false;
    }
}
