package me.cedricrev.mclaims.hook;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import me.cedricrev.mclaims.api.event.ClaimCreatedEvent;
import me.cedricrev.mclaims.api.event.ClaimDeletedEvent;
import me.cedricrev.mclaims.api.event.ClaimMergedEvent;
import me.cedricrev.mclaims.api.event.ClaimResizedEvent;
import me.cedricrev.mclaims.api.event.ClaimTransferredEvent;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.ClaimService;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class BlueMapHook implements Listener {

    private static final String MARKER_SET_ID = "mclaims";

    private final ClaimService claims;
    private final Supplier<Settings> settingsSupplier;
    private final Function<UUID, String> ownerNameResolver;
    private final Logger logger;
    private volatile Object blueMapApi;
    private Consumer<Object> enableCallback;
    private Consumer<Object> disableCallback;

    public BlueMapHook(ClaimService claims, Supplier<Settings> settingsSupplier,
                       Function<UUID, String> ownerNameResolver, Logger logger) {
        this.claims = claims;
        this.settingsSupplier = settingsSupplier;
        this.ownerNameResolver = ownerNameResolver;
        this.logger = logger;
    }

    public void enable() {
        if (!this.settingsSupplier.get().integrations().blueMap().enabled()
                || !Bukkit.getPluginManager().isPluginEnabled("BlueMap")) {
            return;
        }
        try {
            Class<?> apiClass = Class.forName("de.bluecolored.bluemap.api.BlueMapAPI");
            this.enableCallback = api -> {
                this.blueMapApi = api;
                syncAll();
            };
            this.disableCallback = api -> this.blueMapApi = null;
            apiClass.getMethod("onEnable", Consumer.class).invoke(null, this.enableCallback);
            apiClass.getMethod("onDisable", Consumer.class).invoke(null, this.disableCallback);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (this.logger != null) {
                this.logger.warning("Could not hook BlueMap: " + e.getMessage());
            }
        }
    }

    public void disable() {
        try {
            if (this.enableCallback != null || this.disableCallback != null) {
                Class<?> apiClass = Class.forName("de.bluecolored.bluemap.api.BlueMapAPI");
                if (this.enableCallback != null) {
                    apiClass.getMethod("unregisterListener", Consumer.class).invoke(null, this.enableCallback);
                }
                if (this.disableCallback != null) {
                    apiClass.getMethod("unregisterListener", Consumer.class).invoke(null, this.disableCallback);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        this.enableCallback = null;
        this.disableCallback = null;
        this.blueMapApi = null;
    }

    public void syncAll() {
        Object api = this.blueMapApi;
        Settings.BlueMapRules rules = this.settingsSupplier.get().integrations().blueMap();
        if (api == null || !rules.enabled()) {
            return;
        }
        try {
            Class<?> markerSetClass = Class.forName("de.bluecolored.bluemap.api.markers.MarkerSet");
            Class<?> shapeClass = Class.forName("de.bluecolored.bluemap.api.math.Shape");
            Class<?> colorClass = Class.forName("de.bluecolored.bluemap.api.math.Color");
            Class<?> extrudeClass = Class.forName("de.bluecolored.bluemap.api.markers.ExtrudeMarker");

            Method createRect = shapeClass.getMethod("createRect", double.class, double.class, double.class, double.class);
            Object playerFill = parseColor(colorClass, rules.playerClaimColor(), 0.25f);
            Object playerLine = parseColor(colorClass, rules.playerClaimColor(), 0.9f);
            Object adminFill = parseColor(colorClass, rules.adminClaimColor(), 0.25f);
            Object adminLine = parseColor(colorClass, rules.adminClaimColor(), 0.9f);

            Method getWorld = api.getClass().getMethod("getWorld", Object.class);
            for (World world : Bukkit.getWorlds()) {
                Object optWorld = getWorld.invoke(api, world.getUID());
                if (!(optWorld instanceof Optional<?> opt) || opt.isEmpty()) {
                    continue;
                }
                Object bmWorld = opt.get();
                Object mapsObj = bmWorld.getClass().getMethod("getMaps").invoke(bmWorld);
                if (!(mapsObj instanceof Collection<?> maps)) {
                    continue;
                }
                Object setBuilder = markerSetClass.getMethod("builder").invoke(null);
                setBuilder.getClass().getMethod("label", String.class).invoke(setBuilder, rules.layerLabel());
                setBuilder.getClass().getMethod("defaultHidden", boolean.class).invoke(setBuilder, rules.defaultHidden());
                Object markerSet = setBuilder.getClass().getMethod("build").invoke(setBuilder);
                Object markersObj = markerSet.getClass().getMethod("getMarkers").invoke(markerSet);
                if (markersObj instanceof Map<?, ?> rawMap) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> markers = (Map<String, Object>) rawMap;
                    for (Claim claim : this.claims.claimsInWorld(world.getName())) {
                        if (claim.isSubdivision()) {
                            continue;
                        }
                        ClaimBounds b = claim.bounds();
                        Object rect = createRect.invoke(null, (double) b.minX(), (double) b.minZ(),
                                (double) b.maxX() + 1.0, (double) b.maxZ() + 1.0);
                        String owner = claim.isAdminClaim()
                                ? "Admin"
                                : this.ownerNameResolver.apply(claim.ownerId());
                        String label = claim.customName().orElse(claim.isAdminClaim() ? "Admin Claim" : owner + "'s Claim");
                        float minY = b.is3d() ? (float) b.minY() : 62.0f;
                        float maxY = b.is3d() ? (float) b.maxY() + 1.0f : 66.0f;

                        Object mb = extrudeClass.getMethod("builder").invoke(null);
                        mb.getClass().getMethod("label", String.class).invoke(mb, label);
                        mb.getClass().getMethod("detail", String.class).invoke(mb,
                                label + " (" + owner + ", " + b.dimensionsLabel() + ")");
                        mb.getClass().getMethod("shape", shapeClass, float.class, float.class)
                                .invoke(mb, rect, minY, maxY);
                        mb.getClass().getMethod("fillColor", colorClass)
                                .invoke(mb, claim.isAdminClaim() ? adminFill : playerFill);
                        mb.getClass().getMethod("lineColor", colorClass)
                                .invoke(mb, claim.isAdminClaim() ? adminLine : playerLine);
                        mb.getClass().getMethod("lineWidth", int.class).invoke(mb, 2);
                        Object marker = mb.getClass().getMethod("build").invoke(mb);
                        markers.put("claim-" + claim.id(), marker);
                    }
                }
                for (Object bmMap : maps) {
                    Object setsObj = bmMap.getClass().getMethod("getMarkerSets").invoke(bmMap);
                    if (setsObj instanceof Map<?, ?> rawSets) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> sets = (Map<String, Object>) rawSets;
                        sets.put(MARKER_SET_ID, markerSet);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (this.logger != null) {
                this.logger.warning("Failed to update BlueMap claim layer: " + e.getMessage());
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreated(ClaimCreatedEvent event) {
        syncAll();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeleted(ClaimDeletedEvent event) {
        syncAll();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onResized(ClaimResizedEvent event) {
        syncAll();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMerged(ClaimMergedEvent event) {
        syncAll();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTransferred(ClaimTransferredEvent event) {
        syncAll();
    }

    private static Object parseColor(Class<?> colorClass, String hex, float alpha)
            throws ReflectiveOperationException {
        String clean = hex == null ? "3b82f6" : hex.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        }
        int rgb;
        try {
            rgb = Integer.parseInt(clean, 16);
        } catch (NumberFormatException e) {
            rgb = 0x3b82f6;
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return colorClass.getConstructor(int.class, int.class, int.class, float.class)
                .newInstance(r, g, b, alpha);
    }
}
