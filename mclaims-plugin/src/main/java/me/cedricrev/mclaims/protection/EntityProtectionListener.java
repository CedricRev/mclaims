package me.cedricrev.mclaims.protection;

import java.util.Optional;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.compat.BlockClassifier;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.raid.RaidTriggerEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class EntityProtectionListener implements Listener {

    private final ProtectionGuard guard;

    public EntityProtectionListener(ProtectionGuard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Entity damager = event.getDamager();
        Player attacker = ProtectionGuard.resolvePlayerAttacker(damager);

        if (victim instanceof Player victimPlayer) {
            if (attacker != null && !this.guard.checkPvpAllowed(attacker, victimPlayer)) {
                event.setCancelled(true);
            }
            return;
        }

        if (victim instanceof ExplosiveMinecart && damager instanceof Projectile) {
            Optional<Claim> claimOpt = this.guard.claimAt(victim.getLocation());
            if (claimOpt.isPresent()) {
                if (attacker == null || !this.guard.checkBuild(attacker, victim.getLocation())) {
                    event.setCancelled(true);
                    return;
                }
            }
        }

        Settings.ProtectionRules rules = this.guard.rules();
        if (!BlockClassifier.isProtectedEntity(victim, rules)) {
            return;
        }

        Optional<Claim> claimOpt = this.guard.claimAt(victim.getLocation());
        if (claimOpt.isEmpty()) {
            return;
        }

        if (attacker != null) {
            boolean allowed = (victim instanceof org.bukkit.entity.ArmorStand
                    || victim instanceof org.bukkit.entity.Hanging)
                    ? this.guard.checkBuild(attacker, victim.getLocation())
                    : this.guard.checkContainer(attacker, victim.getLocation());
            if (!allowed) {
                event.setCancelled(true);
            }
            return;
        }

        Claim claim = claimOpt.get();
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                || cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) {
            boolean wither = ExplosionProtectionListener.isWitherExplosion(damager);
            boolean allowExplosion = wither
                    ? claim.flags().get(ClaimFlag.WITHER_EXPLOSIONS)
                    : (!rules.blockClaimExplosions() || claim.flags().get(ClaimFlag.EXPLOSIONS));
            if (!allowExplosion) {
                event.setCancelled(true);
            }
            return;
        }

        if (damager instanceof Projectile && !claim.flags().get(ClaimFlag.MOB_GRIEFING)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event instanceof EntityDamageByEntityEvent) {
            return;
        }
        Entity victim = event.getEntity();
        if (victim instanceof Player) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                && cause != EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            return;
        }
        if (!BlockClassifier.isProtectedEntity(victim, this.guard.rules())) {
            return;
        }
        Optional<Claim> claimOpt = this.guard.claimAt(victim.getLocation());
        if (claimOpt.isPresent() && this.guard.rules().blockClaimExplosions()
                && !claimOpt.get().flags().get(ClaimFlag.EXPLOSIONS)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent event) {
        Entity attackerEntity = event.getAttacker();
        if (attackerEntity == null) {
            return;
        }
        if (isVehicleActionBlocked(event.getVehicle(), attackerEntity)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStorageVehiclePush(VehicleEntityCollisionEvent event) {
        Vehicle vehicle = event.getVehicle();
        if (!(vehicle instanceof InventoryHolder)) {
            return;
        }
        Player pusher = pushingPlayer(event.getEntity());
        if (pusher != null && !this.guard.checkSilent(pusher, vehicle.getLocation(), TrustLevel.CONTAINER)) {
            event.setCancelled(true);
        }
    }

    private static Player pushingPlayer(Entity entity) {
        if (entity instanceof Player player) {
            return player;
        }
        if (entity != null) {
            for (Entity passenger : entity.getPassengers()) {
                if (passenger instanceof Player player) {
                    return player;
                }
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        Entity attackerEntity = event.getAttacker();
        if (attackerEntity == null) {
            return;
        }
        if (isVehicleActionBlocked(event.getVehicle(), attackerEntity)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEnderPearlTeleport(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL) {
            return;
        }
        Settings.ProtectionRules rules = this.guard.rules();
        if (!rules.enderPearlsRequireAccess() || event.getTo() == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!this.guard.checkAccess(player, event.getTo())) {
            event.setCancelled(true);
            if (rules.refundDeniedEnderPearls()) {
                player.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 1));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onRaidTrigger(RaidTriggerEvent event) {
        if (!this.guard.rules().raidTriggersRequireBuild()) {
            return;
        }
        if (!this.guard.checkBuild(event.getPlayer(), event.getPlayer().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        if (!isHarmfulPotion(event)) {
            return;
        }
        Player thrower = ProtectionGuard.resolvePlayerAttacker(event.getEntity());
        Settings.ProtectionRules rules = this.guard.rules();
        for (LivingEntity affected : event.getAffectedEntities()) {
            if (affected instanceof Player victim) {
                if (thrower != null && !this.guard.checkPvpAllowed(thrower, victim)) {
                    event.setIntensity(affected, 0.0);
                }
                continue;
            }
            if (!BlockClassifier.isProtectedEntity(affected, rules)) {
                continue;
            }
            if (this.guard.claimAt(affected.getLocation()).isEmpty()) {
                continue;
            }
            if (thrower == null || !this.guard.checkSilent(thrower, affected.getLocation(), TrustLevel.CONTAINER)) {
                event.setIntensity(affected, 0.0);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Block hitBlock = event.getHitBlock();
        if (hitBlock == null) {
            return;
        }
        Optional<Claim> claimOpt = this.guard.claimAt(hitBlock.getLocation());
        if (claimOpt.isEmpty()) {
            return;
        }
        Player shooter = ProtectionGuard.resolvePlayerAttacker(event.getEntity());
        Material type = hitBlock.getType();
        if (type == Material.DECORATED_POT || type == Material.TNT || type == Material.CHORUS_FLOWER
                || type == Material.POINTED_DRIPSTONE || type == Material.CAMPFIRE
                || type == Material.SOUL_CAMPFIRE) {
            if (shooter == null) {
                if (!claimOpt.get().flags().get(ClaimFlag.MOB_GRIEFING)) {
                    event.setCancelled(true);
                }
            } else if (!this.guard.checkBuild(shooter, hitBlock.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        if (BlockClassifier.requiresAccessOnInteract(hitBlock, this.guard.rules()) || type == Material.TARGET) {
            if (shooter != null && !this.guard.checkAccess(shooter, hitBlock.getLocation())) {
                event.setCancelled(true);
            }
        }
    }

    private boolean isVehicleActionBlocked(Vehicle vehicle, Entity attackerEntity) {
        Optional<Claim> claimOpt = this.guard.claimAt(vehicle.getLocation());
        if (claimOpt.isEmpty()) {
            return false;
        }
        Player attacker = ProtectionGuard.resolvePlayerAttacker(attackerEntity);
        if (attacker != null) {
            return !this.guard.checkContainer(attacker, vehicle.getLocation());
        }
        if (attackerEntity instanceof Projectile) {
            return !claimOpt.get().flags().get(ClaimFlag.MOB_GRIEFING);
        }
        return false;
    }

    private static boolean isHarmfulPotion(PotionSplashEvent event) {
        for (PotionEffect effect : event.getPotion().getEffects()) {
            PotionEffectType type = effect.getType();
            if (type.equals(PotionEffectType.INSTANT_DAMAGE)
                    || type.equals(PotionEffectType.POISON)
                    || type.equals(PotionEffectType.WITHER)
                    || type.equals(PotionEffectType.SLOWNESS)
                    || type.equals(PotionEffectType.WEAKNESS)
                    || type.equals(PotionEffectType.BLINDNESS)
                    || type.equals(PotionEffectType.MINING_FATIGUE)
                    || type.equals(PotionEffectType.NAUSEA)
                    || type.equals(PotionEffectType.HUNGER)
                    || type.equals(PotionEffectType.LEVITATION)
                    || type.equals(PotionEffectType.DARKNESS)) {
                return true;
            }
        }
        return false;
    }
}
