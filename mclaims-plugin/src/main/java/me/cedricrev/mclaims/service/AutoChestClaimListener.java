package me.cedricrev.mclaims.service;

import java.util.function.Predicate;
import java.util.function.Supplier;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.config.SoundSpec;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

public final class AutoChestClaimListener implements Listener {

    private final ClaimService claims;
    private final BorderVisualizer visualizer;
    private final LocaleManager locales;
    private final Supplier<Settings> settingsSupplier;
    private final Predicate<ClaimBounds> externalOverlapCheck;

    public AutoChestClaimListener(ClaimService claims, BorderVisualizer visualizer, LocaleManager locales,
                                  Supplier<Settings> settingsSupplier, Predicate<ClaimBounds> externalOverlapCheck) {
        this.claims = claims;
        this.visualizer = visualizer;
        this.locales = locales;
        this.settingsSupplier = settingsSupplier;
        this.externalOverlapCheck = externalOverlapCheck;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChestPlace(BlockPlaceEvent event) {
        Block placed = event.getBlockPlaced();
        Material type = placed.getType();
        if (type != Material.CHEST && type != Material.TRAPPED_CHEST) {
            return;
        }
        Settings settings = this.settingsSupplier.get();
        int radius = effectiveRadius(settings.claims());
        if (radius <= 0) {
            return;
        }
        Player player = event.getPlayer();
        World world = placed.getWorld();
        if (!settings.isWorldEnabled(world.getName())) {
            return;
        }
        if (this.claims.hasClaim(player.getUniqueId())) {
            return;
        }
        if (this.claims.claimAt(world.getName(), placed.getX(), placed.getY(), placed.getZ()).isPresent()) {
            return;
        }

        int minY = Math.max(settings.claims().maxDepth(),
                placed.getY() - settings.claims().extendIntoGround());
        int maxY = world.getMaxHeight() - 1;
        ClaimBounds bounds = ClaimBounds.around(world.getName(), placed.getX(), placed.getZ(), radius, minY, maxY);

        if (this.externalOverlapCheck != null && this.externalOverlapCheck.test(bounds)) {
            return;
        }

        ClaimResult result = this.claims.createTopLevelClaim(
                player.getUniqueId(), bounds, false, true, player.getUniqueId());
        if (result.isSuccess()) {
            Claim created = result.claim();
            this.visualizer.showClaim(player, created);
            this.locales.send(player, "claims.auto-chest-created",
                    Arg.of("width", created.bounds().width()),
                    Arg.of("length", created.bounds().length()),
                    Arg.of("area", created.bounds().area()));
            SoundSpec sound = settings.sounds().get("claim-created");
            if (sound != null) {
                VersionSafe.playSound(player, sound);
            }
        }
    }

    public static int effectiveRadius(Settings.ClaimRules rules) {
        int radius = rules.autoChestClaimRadius();
        if (radius <= 0) {
            return 0;
        }
        while (radius * 2 + 1 < rules.minWidth() || (long) (radius * 2 + 1) * (radius * 2 + 1) < rules.minArea()) {
            radius++;
        }
        return radius;
    }
}
