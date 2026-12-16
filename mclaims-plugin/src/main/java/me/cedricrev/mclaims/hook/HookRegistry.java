package me.cedricrev.mclaims.hook;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.StandingTracker;
import org.bukkit.plugin.Plugin;

public final class HookRegistry {

    private final Plugin plugin;
    private final WorldGuardHook worldGuard;
    private final EconomyHook economy;
    private final PlaceholderHook placeholders;
    private final BlueMapHook blueMap;

    public HookRegistry(Plugin plugin, ClaimService claims, StandingTracker standing, LocaleManager locales,
                        Supplier<Settings> settingsSupplier, Function<UUID, String> ownerNameResolver) {
        this.plugin = plugin;
        this.worldGuard = new WorldGuardHook(settingsSupplier);
        this.economy = new EconomyHook(plugin, claims, locales, settingsSupplier);
        this.placeholders = new PlaceholderHook(plugin, claims, standing, settingsSupplier, ownerNameResolver);
        this.blueMap = new BlueMapHook(claims, settingsSupplier, ownerNameResolver, plugin.getLogger());
    }

    public void enable() {
        this.plugin.getServer().getPluginManager().registerEvents(this.worldGuard, this.plugin);
        this.plugin.getServer().getPluginManager().registerEvents(this.blueMap, this.plugin);
        reload();
    }

    public void reload() {
        this.worldGuard.refresh();
        this.economy.refresh();
        this.placeholders.register();
        this.blueMap.disable();
        this.blueMap.enable();
    }

    public void disable() {
        this.placeholders.unregister();
        this.blueMap.disable();
    }

    public WorldGuardHook worldGuard() {
        return this.worldGuard;
    }

    public EconomyHook economy() {
        return this.economy;
    }

    public PlaceholderHook placeholders() {
        return this.placeholders;
    }

    public BlueMapHook blueMap() {
        return this.blueMap;
    }
}
