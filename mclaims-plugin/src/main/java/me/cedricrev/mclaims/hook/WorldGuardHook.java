package me.cedricrev.mclaims.hook;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;
import me.cedricrev.mclaims.api.event.ClaimCreateEvent;
import me.cedricrev.mclaims.api.event.ClaimMergeEvent;
import me.cedricrev.mclaims.api.event.ClaimResizeEvent;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.ClaimBounds;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class WorldGuardHook implements Listener {

    private final Supplier<Settings> settingsSupplier;
    private volatile boolean active;

    public WorldGuardHook(Supplier<Settings> settingsSupplier) {
        this.settingsSupplier = settingsSupplier;
    }

    public void refresh() {
        this.active = this.settingsSupplier.get().integrations().worldGuardEnabled()
                && Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
    }

    public boolean isActive() {
        return this.active;
    }

    public boolean conflicts(ClaimBounds bounds) {
        if (!this.active || bounds == null) {
            return false;
        }
        return conflicts(bounds.world(), bounds.minX(), bounds.minY(), bounds.minZ(),
                bounds.maxX(), bounds.maxY(), bounds.maxZ());
    }

    public boolean conflicts(ClaimBoundsSnapshot bounds) {
        if (!this.active || bounds == null) {
            return false;
        }
        return conflicts(bounds.world(), bounds.minX(), bounds.minY(), bounds.minZ(),
                bounds.maxX(), bounds.maxY(), bounds.maxZ());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClaimCreate(ClaimCreateEvent event) {
        if (event.getParentId() == null && event.getOwnerId() != null && conflicts(event.getBounds())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClaimResize(ClaimResizeEvent event) {
        if (!event.getClaim().isSubdivision() && !event.getClaim().isAdminClaim() && conflicts(event.getNewBounds())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClaimMerge(ClaimMergeEvent event) {
        if (!event.getClaim().isAdminClaim() && conflicts(event.getMergedBounds())) {
            event.setCancelled(true);
        }
    }

    private boolean conflicts(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return false;
        }
        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgClass.getMethod("getPlatform").invoke(wg);
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);

            Class<?> bukkitAdapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object adaptedWorld = bukkitAdapter.getMethod("adapt", World.class).invoke(null, world);
            Class<?> weWorldClass = Class.forName("com.sk89q.worldedit.world.World");
            Object regionManager = container.getClass().getMethod("get", weWorldClass).invoke(container, adaptedWorld);
            if (regionManager == null) {
                return false;
            }

            Class<?> blockVector3 = Class.forName("com.sk89q.worldedit.math.BlockVector3");
            Method at = blockVector3.getMethod("at", int.class, int.class, int.class);
            Object minVec = at.invoke(null, minX, minY, minZ);
            Object maxVec = at.invoke(null, maxX, maxY, maxZ);

            Class<?> cuboidClass = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion");
            Object probe = cuboidClass.getConstructor(String.class, blockVector3, blockVector3)
                    .newInstance("__mclaims_probe__", minVec, maxVec);

            Class<?> regionClass = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion");
            Object applicable = regionManager.getClass()
                    .getMethod("getApplicableRegions", regionClass)
                    .invoke(regionManager, probe);
            Object regionsObj = applicable.getClass().getMethod("getRegions").invoke(applicable);
            if (regionsObj instanceof Collection<?> regions) {
                for (Object region : regions) {
                    Object id = region.getClass().getMethod("getId").invoke(region);
                    if (id != null && !"__global__".equalsIgnoreCase(id.toString())) {
                        return true;
                    }
                }
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
