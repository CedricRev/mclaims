package me.cedricrev.mclaims;

import me.cedricrev.mclaims.api.ApiBridge;
import me.cedricrev.mclaims.api.MClaimsAPI;
import me.cedricrev.mclaims.api.MClaimsProvider;
import me.cedricrev.mclaims.config.MenuTheme;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.StandingTracker;
import me.cedricrev.mclaims.storage.ClaimStore;
import me.cedricrev.mclaims.storage.PlayerStore;
import me.cedricrev.mclaims.storage.Tables;
import me.cedricrev.mclaims.tool.ToolMatcher;
import me.cedricrev.mseries.core.bedrock.BedrockBridge;
import me.cedricrev.mseries.core.config.ConfigFile;
import me.cedricrev.mseries.core.player.NameResolver;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.storage.Storage;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class MClaimsPlugin extends JavaPlugin {

    private Scheduler scheduler;
    private ConfigFile configFile;
    private ConfigFile menusFile;
    private volatile Settings settings;
    private volatile MenuTheme menuTheme;
    private LocaleManager locales;
    private Storage storage;
    private NameResolver nameResolver;
    private ClaimStore claimStore;
    private PlayerStore playerStore;
    private ClaimService claimService;
    private StandingTracker standingTracker;
    private ToolMatcher toolMatcher;
    private BedrockBridge bedrockBridge;
    private MClaimsAPI api;

    @Override
    public void onEnable() {
        this.scheduler = Scheduler.create(this);
        this.configFile = ConfigFile.load(this, "config.yml", "worlds", "blocks.max-accrued-tiers",
                "integrations.placeholderapi.hud-labels", "sounds");
        this.menusFile = ConfigFile.load(this, "menus.yml", "ui.java.pack.screens", "ui.icons");
        this.settings = Settings.load(this.configFile.yaml());
        this.menuTheme = MenuTheme.load(this.menusFile.yaml());
        this.locales = new LocaleManager(this, this.settings.locale());

        this.storage = Storage.open(this, this.settings.storage(), Tables.ordered());
        this.storage.warnIfSwitched("/mclaims migrate");
        this.nameResolver = NameResolver.create(this, this.storage);
        this.claimStore = new ClaimStore(this.storage);
        this.playerStore = new PlayerStore(this.storage);

        this.claimService = new ClaimService(
                this::settings,
                this.claimStore,
                this.playerStore,
                event -> getServer().getPluginManager().callEvent(event)
        );
        this.claimService.loadAll().join();

        this.standingTracker = new StandingTracker(this.claimService);
        this.toolMatcher = new ToolMatcher(() -> this.settings.tools());
        this.bedrockBridge = BedrockBridge.create();
        this.api = new ApiBridge(this.claimService, this.standingTracker, this.toolMatcher);

        MClaimsProvider.register(this.api);
        getServer().getServicesManager().register(MClaimsAPI.class, this.api, this, ServicePriority.Normal);
        getLogger().info("Loaded " + this.claimService.allClaims().size() + " claims.");
    }

    @Override
    public void onDisable() {
        MClaimsProvider.unregister();
        if (this.api != null) {
            getServer().getServicesManager().unregister(MClaimsAPI.class, this.api);
        }
        if (this.scheduler != null) {
            this.scheduler.cancelAll();
        }
        if (this.locales != null) {
            this.locales.close();
        }
        if (this.storage != null) {
            this.storage.close();
        }
    }

    public void reloadConfigs() {
        this.configFile.reload();
        this.menusFile.reload();
        this.settings = Settings.load(this.configFile.yaml());
        this.menuTheme = MenuTheme.load(this.menusFile.yaml());
        this.locales.reload(this.settings.locale());
        this.standingTracker.invalidateAll();
    }

    public Scheduler scheduler() {
        return this.scheduler;
    }

    public Settings settings() {
        return this.settings;
    }

    public MenuTheme menuTheme() {
        return this.menuTheme;
    }

    public LocaleManager locales() {
        return this.locales;
    }

    public Storage storage() {
        return this.storage;
    }

    public NameResolver nameResolver() {
        return this.nameResolver;
    }

    public ClaimService claimService() {
        return this.claimService;
    }

    public StandingTracker standingTracker() {
        return this.standingTracker;
    }

    public ToolMatcher toolMatcher() {
        return this.toolMatcher;
    }

    public BedrockBridge bedrockBridge() {
        return this.bedrockBridge;
    }

    public MClaimsAPI api() {
        return this.api;
    }
}
