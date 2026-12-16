package me.cedricrev.mclaims.protection;

import java.util.Optional;
import me.cedricrev.mclaims.compat.BlockClassifier;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.player.PlayerUnleashEntityEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class InteractProtectionListener implements Listener {

    private final ProtectionGuard guard;

    public InteractProtectionListener(ProtectionGuard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        Player player = event.getPlayer();
        Settings.ProtectionRules rules = this.guard.rules();
        Material type = block.getType();

        if (BlockClassifier.isIgnored(type, rules)) {
            return;
        }

        Action action = event.getAction();
        if (action == Action.PHYSICAL) {
            if (BlockProtectionListener.isSoilTrample(type)) {
                if (!this.guard.checkBuild(player, block.getLocation())) {
                    event.setCancelled(true);
                }
                return;
            }
            if (BlockClassifier.requiresAccessOnInteract(block, rules)
                    && !this.guard.checkAccess(player, block.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }

        if (action == Action.LEFT_CLICK_BLOCK) {
            if (type == Material.DRAGON_EGG && !this.guard.checkBuild(player, block.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }

        if (action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        if (type == Material.DRAGON_EGG) {
            if (!this.guard.checkBuild(player, block.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }

        if (BlockClassifier.isSign(block)) {
            ItemStack held = event.getItem();
            if (held != null && BlockClassifier.isBuildPlacementItem(held.getType())) {
                Block placeAt = block.getRelative(event.getBlockFace());
                if (!this.guard.checkBuild(player, placeAt.getLocation())
                        || !this.guard.checkBuild(player, block.getLocation())) {
                    event.setCancelled(true);
                }
                return;
            }
            if (held == null || !isSignModifyingItem(held.getType())) {
                return;
            }
            boolean allowed = rules.signsRequireBuildTrust()
                    ? this.guard.checkBuild(player, block.getLocation())
                    : this.guard.checkContainer(player, block.getLocation());
            if (!allowed) {
                event.setCancelled(true);
            }
            return;
        }

        if (BlockClassifier.isHopper(type)) {
            boolean allowed = rules.hoppersRequireBuildTrust()
                    ? this.guard.checkBuild(player, block.getLocation())
                    : (!rules.preventTheft() || this.guard.checkContainer(player, block.getLocation()));
            if (!allowed) {
                event.setCancelled(true);
            }
            return;
        }

        if (rules.preventTheft() && BlockClassifier.isContainer(block, rules)) {
            if (!this.guard.checkContainer(player, block.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }

        if (BlockClassifier.requiresAccessOnInteract(block, rules)) {
            if (!this.guard.checkAccess(player, block.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }

        ItemStack item = event.getItem();
        if (item != null && !item.getType().isAir()) {
            Material itemType = item.getType();
            if (BlockClassifier.isBuildPlacementItem(itemType)) {
                Block placeAt = block.getRelative(event.getBlockFace());
                if (!this.guard.checkBuild(player, placeAt.getLocation())
                        || !this.guard.checkBuild(player, block.getLocation())) {
                    event.setCancelled(true);
                }
                return;
            }
            if (isBlockModifyingTool(itemType) && !this.guard.checkBuild(player, block.getLocation())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        checkEntityInteract(event.getPlayer(), event.getRightClicked(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        checkEntityInteract(event.getPlayer(), event.getRightClicked(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        if (!this.guard.checkContainer(event.getPlayer(), event.getRightClicked().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTakeLecternBook(PlayerTakeLecternBookEvent event) {
        if (!this.guard.checkContainer(event.getPlayer(), event.getLectern().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHangingBreakByEntity(HangingBreakByEntityEvent event) {
        Player actor = ProtectionGuard.resolvePlayerAttacker(event.getRemover());
        if (actor != null) {
            if (!this.guard.checkBuild(actor, event.getEntity().getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        Optional<Claim> claim = this.guard.claimAt(event.getEntity().getLocation());
        if (claim.isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        Player player = event.getPlayer();
        if (player != null && !this.guard.checkBuild(player, event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) {
        if (!this.guard.checkContainer(event.getPlayer(), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onUnleash(PlayerUnleashEntityEvent event) {
        if (!this.guard.checkContainer(event.getPlayer(), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        if (!this.guard.checkContainer(event.getPlayer(), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        Entity caught = event.getCaught();
        if (caught == null) {
            return;
        }
        if (BlockClassifier.isProtectedEntity(caught, this.guard.rules())
                && !this.guard.checkContainer(event.getPlayer(), caught.getLocation())) {
            event.setCancelled(true);
        }
    }

    private void checkEntityInteract(Player player, Entity target, org.bukkit.event.Cancellable event) {
        if (target == null || target instanceof Player) {
            return;
        }
        Settings.ProtectionRules rules = this.guard.rules();
        if (target instanceof ArmorStand || target instanceof Hanging) {
            if (!this.guard.checkContainer(player, target.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        if (target instanceof AbstractVillager) {
            if (rules.villagerTradingRequiresTrust() && !this.guard.checkAccess(player, target.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        if (target instanceof Vehicle && !(target instanceof org.bukkit.entity.LivingEntity)) {
            boolean allowed = (target instanceof InventoryHolder)
                    ? this.guard.checkContainer(player, target.getLocation())
                    : this.guard.checkAccess(player, target.getLocation());
            if (!allowed) {
                event.setCancelled(true);
            }
            return;
        }
        if (BlockClassifier.isProtectedEntity(target, rules)
                && !this.guard.checkContainer(player, target.getLocation())) {
            event.setCancelled(true);
        }
    }

    private static boolean isSignModifyingItem(Material material) {
        String name = material.name();
        return material == Material.INK_SAC
                || material == Material.GLOW_INK_SAC
                || material == Material.HONEYCOMB
                || name.endsWith("_DYE")
                || name.endsWith("_AXE");
    }

    private static boolean isBlockModifyingTool(Material material) {
        String name = material.name();
        return material == Material.HONEYCOMB
                || name.endsWith("_AXE")
                || name.endsWith("_HOE")
                || name.endsWith("_SHOVEL");
    }
}
