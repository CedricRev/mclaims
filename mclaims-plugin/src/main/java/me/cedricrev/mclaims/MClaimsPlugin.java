package me.cedricrev.mclaims;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.cedricrev.mclaims.api.ApiBridge;
import me.cedricrev.mclaims.api.MClaimsAPI;
import me.cedricrev.mclaims.api.MClaimsProvider;
import me.cedricrev.mclaims.command.AdminCommands;
import me.cedricrev.mclaims.command.ClaimCommands;
import me.cedricrev.mclaims.command.CommandRegistrar;
import me.cedricrev.mclaims.config.MenuTheme;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.hook.HookRegistry;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.menu.MenuContext;
import me.cedricrev.mclaims.menu.MenuController;
import me.cedricrev.mclaims.menu.Screens;
import me.cedricrev.mclaims.protection.BlockProtectionListener;
import me.cedricrev.mclaims.protection.CrossBorderListener;
import me.cedricrev.mclaims.protection.EntityProtectionListener;
import me.cedricrev.mclaims.protection.ExplosionProtectionListener;
import me.cedricrev.mclaims.protection.InteractProtectionListener;
import me.cedricrev.mclaims.protection.ProtectionGuard;
import me.cedricrev.mclaims.service.AccrualService;
import me.cedricrev.mclaims.service.AutoChestClaimListener;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.ExpiryService;
import me.cedricrev.mclaims.service.ScrollResizeSession;
import me.cedricrev.mclaims.service.StandingListener;
import me.cedricrev.mclaims.service.StandingTracker;
import me.cedricrev.mclaims.service.TeleportService;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mclaims.storage.ClaimStore;
import me.cedricrev.mclaims.storage.PlayerStore;
import me.cedricrev.mclaims.storage.Tables;
import me.cedricrev.mclaims.tool.ClaimToolListener;
import me.cedricrev.mclaims.tool.ToolMatcher;
import me.cedricrev.mclaims.visual.BorderVisualizer;
import me.cedricrev.mseries.core.bedrock.BedrockBridge;
import me.cedricrev.mseries.core.command.CommandService;
import me.cedricrev.mseries.core.config.ConfigFile;
import me.cedricrev.mseries.core.menu.Menus;
import me.cedricrev.mseries.core.player.NameResolver;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.storage.Storage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class MClaimsPlugin extends JavaPlugin {

    private final Map<UUID, String> ownerNameCache = new ConcurrentHashMap<>();
    private Scheduler scheduler;
    private CommandService commandService;
    private Menus coreMenus;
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
    private BypassRegistry bypassRegistry;
    private ProtectionGuard protectionGuard;
    private TeleportService teleportService;
    private BorderVisualizer borderVisualizer;
    private ToolMatcher toolMatcher;
    private ToolSession toolSession;
    private ScrollResizeSession scrollResizeSession;
    private AccrualService accrualService;
    private ExpiryService expiryService;
    private HookRegistry hookRegistry;
    private BedrockBridge bedrockBridge;
    private Screens screens;
    private MenuController menuController;
    private MClaimsAPI api;

    @Override
    public void onEnable() {
        this.scheduler = Scheduler.create(this);
        this.commandService = CommandService.create(this);
        this.coreMenus = Menus.create(this, this.scheduler, this.commandService);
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
        this.bypassRegistry = new BypassRegistry();
        this.protectionGuard = new ProtectionGuard(
                this.claimService,
                this.bypassRegistry,
                this::settings,
                this.locales,
                this::resolveDisplayName
        );
        this.teleportService = new TeleportService(this, this.scheduler, this.claimService, this::settings, this.locales);
        this.borderVisualizer = new BorderVisualizer(this.scheduler, this.claimService, this::settings);
        this.toolMatcher = new ToolMatcher(() -> this.settings.tools());
        this.toolSession = new ToolSession();
        this.scrollResizeSession = new ScrollResizeSession(this.claimService, this.borderVisualizer,
                this.locales, this::settings);
        this.accrualService = new AccrualService(this.scheduler, this.claimService, this::settings);
        this.expiryService = new ExpiryService(this.scheduler, this.claimService, this::settings, getLogger());
        this.hookRegistry = new HookRegistry(this, this.claimService, this.standingTracker, this.locales,
                this::settings, this::resolveDisplayName);
        this.bedrockBridge = BedrockBridge.create();
        this.screens = new Screens(this.scheduler, this.coreMenus, this.bedrockBridge, this::menuTheme);
        MenuContext menuContext = new MenuContext(
                this.claimService,
                this.standingTracker,
                this.teleportService,
                this.borderVisualizer,
                this.toolMatcher,
                this.toolSession,
                this.scrollResizeSession,
                this.locales,
                this.screens,
                this.nameResolver,
                this::settings,
                this::resolveDisplayName
        );
        this.menuController = new MenuController(menuContext);
        this.api = new ApiBridge(this.claimService, this.standingTracker, this.toolMatcher);

        registerListeners();
        this.hookRegistry.enable();
        this.accrualService.start();
        this.expiryService.start();
        registerCommands();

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
        if (this.accrualService != null) {
            this.accrualService.stop();
        }
        if (this.expiryService != null) {
            this.expiryService.stop();
        }
        if (this.hookRegistry != null) {
            this.hookRegistry.disable();
        }
        if (this.borderVisualizer != null) {
            this.borderVisualizer.clearAll();
        }
        if (this.teleportService != null) {
            this.teleportService.cancelAll();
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
        if (this.hookRegistry != null) {
            this.hookRegistry.reload();
        }
        if (this.expiryService != null) {
            this.expiryService.start();
        }
    }

    public String resolveDisplayName(UUID playerId) {
        if (playerId == null) {
            return "Admin";
        }
        Player online = getServer().getPlayer(playerId);
        if (online != null) {
            String display = this.nameResolver.displayName(online);
            this.ownerNameCache.put(playerId, display);
            return display;
        }
        String cached = this.ownerNameCache.get(playerId);
        if (cached != null) {
            return cached;
        }
        OfflinePlayer offline = getServer().getOfflinePlayer(playerId);
        String fallback = offline.getName() != null ? offline.getName() : playerId.toString().substring(0, 8);
        this.ownerNameCache.put(playerId, fallback);
        this.nameResolver.displayName(playerId, fallback)
                .thenAccept(resolved -> {
                    if (resolved != null && !resolved.isBlank()) {
                        this.ownerNameCache.put(playerId, resolved);
                    }
                });
        return fallback;
    }

    private void registerListeners() {
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new BlockProtectionListener(this.protectionGuard), this);
        pm.registerEvents(new InteractProtectionListener(this.protectionGuard), this);
        pm.registerEvents(new CrossBorderListener(this.protectionGuard), this);
        pm.registerEvents(new ExplosionProtectionListener(this.protectionGuard), this);
        pm.registerEvents(new EntityProtectionListener(this.protectionGuard), this);
        pm.registerEvents(new StandingListener(this.standingTracker, this.claimService, this.protectionGuard, this.locales), this);
        pm.registerEvents(this.accrualService, this);
        pm.registerEvents(new AutoChestClaimListener(
                this.claimService,
                this.borderVisualizer,
                this.locales,
                this::settings,
                bounds -> this.hookRegistry.worldGuard().conflicts(bounds)
        ), this);
        pm.registerEvents(this.screens, this);
        pm.registerEvents(new ClaimToolListener(
                this.claimService,
                this.toolMatcher,
                this.toolSession,
                this.scrollResizeSession,
                this.borderVisualizer,
                this.locales,
                this.bedrockBridge,
                this::settings,
                this::resolveDisplayName,
                this.menuController::openContextMenu
        ), this);
    }

    private void registerCommands() {
        ClaimCommands playerCmds = new ClaimCommands(
                this.scheduler,
                this.claimService,
                this.teleportService,
                this.borderVisualizer,
                this.toolSession,
                this.scrollResizeSession,
                this.menuController,
                this.hookRegistry.economy(),
                this.nameResolver,
                this.locales,
                this::settings,
                this::resolveDisplayName
        );
        me.cedricrev.mclaims.importer.gp.GpImporter gpImporter = new me.cedricrev.mclaims.importer.gp.GpImporter(
                this.claimService,
                () -> {
                    this.standingTracker.invalidateAll();
                    this.hookRegistry.blueMap().syncAll();
                },
                world -> Bukkit.getWorld(world) != null
        );
        java.nio.file.Path pluginsDir = getDataFolder().toPath().toAbsolutePath().getParent();
        AdminCommands adminCmds = new AdminCommands(
                this.scheduler,
                this.claimService,
                this.bypassRegistry,
                this.toolSession,
                this.borderVisualizer,
                this.nameResolver,
                this.locales,
                this.storage,
                gpImporter,
                pluginsDir,
                this::reloadConfigs,
                this::resolveDisplayName
        );
        new CommandRegistrar(this.commandService, this.settings.commands(), playerCmds, adminCmds, this.locales)
                .registerAll();
    }

    public Scheduler scheduler() {
        return this.scheduler;
    }

    public CommandService commandService() {
        return this.commandService;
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

    public BypassRegistry bypassRegistry() {
        return this.bypassRegistry;
    }

    public ProtectionGuard protectionGuard() {
        return this.protectionGuard;
    }

    public TeleportService teleportService() {
        return this.teleportService;
    }

    public BorderVisualizer borderVisualizer() {
        return this.borderVisualizer;
    }

    public ToolMatcher toolMatcher() {
        return this.toolMatcher;
    }

    public ToolSession toolSession() {
        return this.toolSession;
    }

    public ScrollResizeSession scrollResizeSession() {
        return this.scrollResizeSession;
    }

    public AccrualService accrualService() {
        return this.accrualService;
    }

    public ExpiryService expiryService() {
        return this.expiryService;
    }

    public HookRegistry hookRegistry() {
        return this.hookRegistry;
    }

    public BedrockBridge bedrockBridge() {
        return this.bedrockBridge;
    }

    public Screens screens() {
        return this.screens;
    }

    public MenuController menuController() {
        return this.menuController;
    }

    public MClaimsAPI api() {
        return this.api;
    }
}
