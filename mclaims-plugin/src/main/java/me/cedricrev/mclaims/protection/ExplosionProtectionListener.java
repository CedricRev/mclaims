package me.cedricrev.mclaims.protection;

import java.util.List;
import java.util.Optional;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.model.Claim;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

public final class ExplosionProtectionListener implements Listener {

    private final ProtectionGuard guard;

    public ExplosionProtectionListener(ProtectionGuard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        boolean wither = isWitherExplosion(event.getEntity());
        filterBlocks(event.blockList(), wither);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filterBlocks(event.blockList(), false);
    }

    private void filterBlocks(List<Block> blocks, boolean wither) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        boolean globalBlock = this.guard.rules().blockClaimExplosions();
        blocks.removeIf(block -> {
            Optional<Claim> claimOpt = this.guard.claimAt(block.getLocation());
            if (claimOpt.isEmpty()) {
                return false;
            }
            Claim claim = claimOpt.get();
            if (wither) {
                return !claim.flags().get(ClaimFlag.WITHER_EXPLOSIONS);
            }
            return globalBlock && !claim.flags().get(ClaimFlag.EXPLOSIONS);
        });
    }

    public static boolean isWitherExplosion(Entity entity) {
        return entity instanceof Wither || entity instanceof WitherSkull;
    }
}
