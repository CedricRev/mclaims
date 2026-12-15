package me.cedricrev.mclaims.config;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mseries.core.storage.StorageSettings;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public record Settings(
        StorageSettings storage,
        WorldMode defaultWorldMode,
        Map<String, WorldEntry> worlds,
        ClaimRules claims,
        BlockRules blocks,
        ExpirationRules expiration,
        ToolSettings tools,
        TeleportRules teleport,
        ProtectionRules protection,
        FlagRules flags,
        VisualRules visuals,
        CommandRules commands,
        LocaleRules locale,
        IntegrationRules integrations,
        Map<String, SoundSpec> sounds
) {

    public enum WorldMode {
        SURVIVAL,
        DISABLED;

        public static WorldMode parse(String raw, WorldMode fallback) {
            if (raw == null || raw.isBlank()) {
                return fallback;
            }
            try {
                return WorldMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return fallback;
            }
        }
    }

    public record WorldEntry(WorldMode mode, String displayName) {
    }

    public record ClaimRules(
            int minWidth,
            int minArea,
            int extendIntoGround,
            int maxDepth,
            int maxClaimsPerPlayer,
            boolean allow3dSubdivisions,
            boolean allowNestedSubdivisions,
            int maxNestingDepth,
            boolean allowMerge,
            int minimumClaimDistance,
            int autoChestClaimRadius,
            boolean remoteManagement,
            int maxNameLength
    ) {
    }

    public record BlockTier(String permission, int limit) {
    }

    public record BlockRules(
            int initialBlocks,
            int accruedPerHour,
            int maxAccruedDefault,
            List<BlockTier> maxAccruedTiers,
            int afkIdleMinutes,
            int afkAccrualPercent,
            double abandonReturnRatio,
            double purchaseCost,
            double sellValue
    ) {

        public int maxAccruedFor(Player player) {
            int best = this.maxAccruedDefault;
            if (player == null) {
                return best;
            }
            for (BlockTier tier : this.maxAccruedTiers) {
                if (tier.permission().isEmpty() || !player.hasPermission(tier.permission())) {
                    continue;
                }
                if (tier.limit() < 0) {
                    return Integer.MAX_VALUE;
                }
                if (tier.limit() > best) {
                    best = tier.limit();
                }
            }
            return best;
        }
    }

    public record ExpirationRules(
            int checkIntervalMinutes,
            int chestClaimDays,
            int unusedClaimDays,
            int inactiveDays,
            int exemptTotalBlocks,
            int exemptBonusBlocks
    ) {
    }

    public record TeleportRules(
            boolean enabled,
            int warmupSeconds,
            int cooldownSeconds,
            boolean cancelOnDamage,
            boolean cancelOnMove,
            int combatLockSeconds,
            int safeLandingRadius,
            int trappedCooldownSeconds,
            boolean allowTrappedInAdminClaims
    ) {
    }

    public record ProtectionRules(
            boolean preventTheft,
            boolean hoppersRequireBuildTrust,
            boolean preventButtonsSwitches,
            boolean lockWoodenDoors,
            boolean lockTrapdoors,
            boolean lockFenceGates,
            boolean lecternReadingRequiresAccess,
            boolean villagerTradingRequiresTrust,
            boolean signsRequireBuildTrust,
            boolean enderPearlsRequireAccess,
            boolean refundDeniedEnderPearls,
            boolean raidTriggersRequireBuild,
            boolean protectCreatures,
            boolean protectHorses,
            boolean protectDonkeys,
            boolean protectLlamas,
            String pistonMovement,
            boolean blockClaimExplosions,
            boolean fireSpreadsInClaims,
            boolean fireDamagesInClaims,
            boolean protectPlayersInClaims,
            boolean protectPlayersInAdminClaims,
            int denialThrottleSeconds,
            boolean sendDenialsToActionbar,
            Set<String> extraContainers,
            Set<String> extraAccessBlocks,
            Set<String> extraProtectedEntities,
            Set<String> ignoredBlocks
    ) {
    }

    public record FlagRules(
            int maxGreetingLength,
            Map<ClaimFlag, Boolean> playerEditable,
            boolean greetingEditable,
            boolean farewellEditable
    ) {

        public boolean isEditable(ClaimFlag flag) {
            return this.playerEditable.getOrDefault(flag, false);
        }
    }

    public record VisualRules(
            String borderParticle,
            String cornerParticle,
            int pillarHeight,
            int durationSeconds,
            int nearbyRadius,
            boolean enterLeaveActionbar
    ) {
    }

    public record CommandRules(
            boolean shortAliasesEnabled,
            boolean legacyGpAliasesEnabled,
            Set<String> disabledAliases
    ) {

        public boolean isAliasEnabled(String alias, boolean legacyGp) {
            if (legacyGp && !this.legacyGpAliasesEnabled) {
                return false;
            }
            if (!legacyGp && !this.shortAliasesEnabled) {
                return false;
            }
            return !this.disabledAliases.contains(alias.toLowerCase(Locale.ROOT));
        }
    }

    public record LocaleRules(String defaultLocale, boolean perPlayerLocale) {
    }

    public record PlaceholderRules(
            boolean enabled,
            boolean standingPlaceholders,
            boolean griefPreventionCompat,
            Map<String, String> hudLabels
    ) {
    }

    public record BlueMapRules(
            boolean enabled,
            String layerLabel,
            boolean defaultHidden,
            String playerClaimColor,
            String adminClaimColor
    ) {
    }

    public record IntegrationRules(
            boolean floodgateEnabled,
            boolean floodgateGamertagDisplay,
            boolean floodgateForms,
            PlaceholderRules placeholderApi,
            BlueMapRules blueMap,
            boolean vaultEnabled,
            boolean worldGuardEnabled
    ) {
    }

    public WorldMode worldMode(String worldName) {
        if (worldName == null) {
            return WorldMode.DISABLED;
        }
        WorldEntry entry = this.worlds.get(worldName);
        return entry != null ? entry.mode() : this.defaultWorldMode;
    }

    public boolean isWorldEnabled(String worldName) {
        return worldMode(worldName) == WorldMode.SURVIVAL;
    }

    public String worldDisplayName(String worldName) {
        WorldEntry entry = this.worlds.get(worldName);
        return entry != null && !entry.displayName().isBlank() ? entry.displayName() : worldName;
    }

    public static Settings load(YamlConfiguration yaml) {
        StorageSettings storage = StorageSettings.from(yaml.getConfigurationSection("storage"));
        WorldMode defaultMode = WorldMode.parse(yaml.getString("default-world-mode"), WorldMode.SURVIVAL);

        Map<String, WorldEntry> worlds = new HashMap<>();
        ConfigurationSection worldsSec = yaml.getConfigurationSection("worlds");
        if (worldsSec != null) {
            for (String key : worldsSec.getKeys(false)) {
                ConfigurationSection ws = worldsSec.getConfigurationSection(key);
                if (ws != null) {
                    WorldMode mode = WorldMode.parse(ws.getString("mode"), defaultMode);
                    String name = ws.getString("name", key);
                    worlds.put(key, new WorldEntry(mode, name));
                }
            }
        }

        ConfigurationSection claimsSec = yaml.getConfigurationSection("claims");
        ClaimRules claims = new ClaimRules(
                Math.max(1, getInt(claimsSec, "min-width", 5)),
                Math.max(1, getInt(claimsSec, "min-area", 100)),
                Math.max(0, getInt(claimsSec, "extend-into-ground", 5)),
                getInt(claimsSec, "max-depth", Integer.MIN_VALUE),
                Math.max(0, getInt(claimsSec, "max-claims-per-player", 0)),
                getBool(claimsSec, "allow-3d-subdivisions", true),
                getBool(claimsSec, "allow-nested-subdivisions", true),
                Math.max(1, getInt(claimsSec, "max-nesting-depth", 3)),
                getBool(claimsSec, "allow-merge", true),
                Math.max(0, getInt(claimsSec, "minimum-claim-distance", 0)),
                Math.max(0, getInt(claimsSec, "auto-chest-claim-radius", 4)),
                getBool(claimsSec, "remote-management", true),
                Math.max(4, getInt(claimsSec, "max-name-length", 32))
        );

        ConfigurationSection blocksSec = yaml.getConfigurationSection("blocks");
        List<BlockTier> tiers = new ArrayList<>();
        if (blocksSec != null) {
            for (Map<?, ?> raw : blocksSec.getMapList("max-accrued-tiers")) {
                Object permObj = raw.get("permission");
                Object limitObj = raw.get("limit");
                if (permObj != null && limitObj instanceof Number num) {
                    tiers.add(new BlockTier(String.valueOf(permObj).trim(), num.intValue()));
                }
            }
        }
        BlockRules blocks = new BlockRules(
                Math.max(0, getInt(blocksSec, "initial-blocks", 500)),
                Math.max(0, getInt(blocksSec, "accrued-per-hour", 100)),
                Math.max(0, getInt(blocksSec, "max-accrued-default", 80000)),
                List.copyOf(tiers),
                Math.max(0, getInt(blocksSec, "afk-idle-minutes", 0)),
                Math.max(0, Math.min(100, getInt(blocksSec, "afk-accrual-percent", 0))),
                Math.max(0.0, Math.min(1.0, getDouble(blocksSec, "abandon-return-ratio", 1.0))),
                Math.max(0.0, getDouble(blocksSec, "purchase-cost", 0.0)),
                Math.max(0.0, getDouble(blocksSec, "sell-value", 0.0))
        );

        ConfigurationSection expSec = yaml.getConfigurationSection("expiration");
        ExpirationRules expiration = new ExpirationRules(
                Math.max(1, getInt(expSec, "check-interval-minutes", 60)),
                Math.max(0, getInt(expSec, "chest-claim-days", 30)),
                Math.max(0, getInt(expSec, "unused-claim-days", 30)),
                Math.max(0, getInt(expSec, "inactive-days", 0)),
                Math.max(0, getInt(expSec, "exempt-total-blocks", 10000)),
                Math.max(0, getInt(expSec, "exempt-bonus-blocks", 5000))
        );

        ToolSettings tools = ToolSettings.load(yaml.getConfigurationSection("tools"));

        ConfigurationSection tpSec = yaml.getConfigurationSection("teleport");
        TeleportRules teleport = new TeleportRules(
                getBool(tpSec, "enabled", true),
                Math.max(0, getInt(tpSec, "warmup-seconds", 3)),
                Math.max(0, getInt(tpSec, "cooldown-seconds", 5)),
                getBool(tpSec, "cancel-on-damage", true),
                getBool(tpSec, "cancel-on-move", false),
                Math.max(0, getInt(tpSec, "combat-lock-seconds", 10)),
                Math.max(1, getInt(tpSec, "safe-landing-radius", 5)),
                Math.max(0, getInt(tpSec, "trapped-cooldown-seconds", 300)),
                getBool(tpSec, "allow-trapped-in-admin-claims", false)
        );

        ConfigurationSection protSec = yaml.getConfigurationSection("protection");
        ProtectionRules protection = new ProtectionRules(
                getBool(protSec, "prevent-theft", true),
                getBool(protSec, "hoppers-require-build-trust", false),
                getBool(protSec, "prevent-buttons-switches", true),
                getBool(protSec, "lock-wooden-doors", false),
                getBool(protSec, "lock-trapdoors", false),
                getBool(protSec, "lock-fence-gates", true),
                getBool(protSec, "lectern-reading-requires-access", true),
                getBool(protSec, "villager-trading-requires-trust", true),
                getBool(protSec, "signs-require-build-trust", false),
                getBool(protSec, "ender-pearls-require-access", true),
                getBool(protSec, "refund-denied-ender-pearls", true),
                getBool(protSec, "raid-triggers-require-build", true),
                getBool(protSec, "protect-creatures", true),
                getBool(protSec, "protect-horses", true),
                getBool(protSec, "protect-donkeys", true),
                getBool(protSec, "protect-llamas", true),
                getString(protSec, "piston-movement", "CLAIMS_ONLY").toUpperCase(Locale.ROOT),
                getBool(protSec, "block-claim-explosions", true),
                getBool(protSec, "fire-spreads-in-claims", false),
                getBool(protSec, "fire-damages-in-claims", false),
                getBool(protSec, "protect-players-in-claims", true),
                getBool(protSec, "protect-players-in-admin-claims", true),
                Math.max(0, getInt(protSec, "denial-throttle-seconds", 5)),
                getBool(protSec, "send-denials-to-actionbar", true),
                stringSet(protSec, "extra-containers"),
                stringSet(protSec, "extra-access-blocks"),
                stringSet(protSec, "extra-protected-entities"),
                stringSet(protSec, "ignored-blocks")
        );

        ConfigurationSection flagsSec = yaml.getConfigurationSection("flags");
        ConfigurationSection editSec = flagsSec == null ? null : flagsSec.getConfigurationSection("player-editable");
        EnumMap<ClaimFlag, Boolean> editableMap = new EnumMap<>(ClaimFlag.class);
        for (ClaimFlag flag : ClaimFlag.values()) {
            boolean def = flag != ClaimFlag.PVP;
            editableMap.put(flag, getBool(editSec, flag.key(), def));
        }
        FlagRules flags = new FlagRules(
                Math.max(8, getInt(flagsSec, "max-greeting-length", 64)),
                Map.copyOf(editableMap),
                getBool(editSec, "greeting", true),
                getBool(editSec, "farewell", true)
        );

        ConfigurationSection visSec = yaml.getConfigurationSection("visuals");
        VisualRules visuals = new VisualRules(
                getString(visSec, "border-particle", "END_ROD"),
                getString(visSec, "corner-particle", "FLAME"),
                Math.max(1, getInt(visSec, "pillar-height", 4)),
                Math.max(5, getInt(visSec, "duration-seconds", 30)),
                Math.max(16, getInt(visSec, "nearby-radius", 64)),
                getBool(visSec, "enter-leave-actionbar", true)
        );

        ConfigurationSection cmdSec = yaml.getConfigurationSection("commands");
        CommandRules commands = new CommandRules(
                getBool(cmdSec, "short-aliases.enabled", true),
                getBool(cmdSec, "legacy-gp-aliases.enabled", true),
                stringSet(cmdSec, "disabled-aliases")
        );

        ConfigurationSection locSec = yaml.getConfigurationSection("locale");
        LocaleRules locale = new LocaleRules(
                getString(locSec, "default-locale", "en_us").toLowerCase(Locale.ROOT),
                getBool(locSec, "per-player-locale", true)
        );

        ConfigurationSection intSec = yaml.getConfigurationSection("integrations");
        ConfigurationSection fgSec = intSec == null ? null : intSec.getConfigurationSection("floodgate");
        ConfigurationSection papiSec = intSec == null ? null : intSec.getConfigurationSection("placeholderapi");
        ConfigurationSection bmSec = intSec == null ? null : intSec.getConfigurationSection("bluemap");
        Map<String, String> hudLabels = new HashMap<>();
        ConfigurationSection hudSec = papiSec == null ? null : papiSec.getConfigurationSection("hud-labels");
        if (hudSec != null) {
            for (String key : hudSec.getKeys(false)) {
                hudLabels.put(key.toLowerCase(Locale.ROOT), hudSec.getString(key, ""));
            }
        }
        IntegrationRules integrations = new IntegrationRules(
                getBool(fgSec, "enabled", true),
                getBool(fgSec, "use-gamertag-display", true),
                getBool(fgSec, "use-forms", true),
                new PlaceholderRules(
                        getBool(papiSec, "enabled", true),
                        getBool(papiSec, "standing-placeholders", true),
                        getBool(papiSec, "griefprevention-compat", true),
                        Map.copyOf(hudLabels)
                ),
                new BlueMapRules(
                        getBool(bmSec, "enabled", true),
                        getString(bmSec, "layer-label", "Claims"),
                        getBool(bmSec, "default-hidden", false),
                        getString(bmSec, "player-claim-color", "#3b82f6"),
                        getString(bmSec, "admin-claim-color", "#f59e0b")
                ),
                getBool(intSec, "vault.enabled", true),
                getBool(intSec, "worldguard.enabled", true)
        );

        Map<String, SoundSpec> sounds = new HashMap<>();
        ConfigurationSection soundsSec = yaml.getConfigurationSection("sounds");
        if (soundsSec != null) {
            for (String key : soundsSec.getKeys(false)) {
                SoundSpec spec = SoundSpec.load(soundsSec.getConfigurationSection(key));
                if (spec != null) {
                    sounds.put(key, spec);
                }
            }
        }

        return new Settings(
                storage,
                defaultMode,
                Map.copyOf(worlds),
                claims,
                blocks,
                expiration,
                tools,
                teleport,
                protection,
                flags,
                visuals,
                commands,
                locale,
                integrations,
                Map.copyOf(sounds)
        );
    }

    private static int getInt(ConfigurationSection sec, String path, int def) {
        return sec == null ? def : sec.getInt(path, def);
    }

    private static double getDouble(ConfigurationSection sec, String path, double def) {
        return sec == null ? def : sec.getDouble(path, def);
    }

    private static boolean getBool(ConfigurationSection sec, String path, boolean def) {
        return sec == null ? def : sec.getBoolean(path, def);
    }

    private static String getString(ConfigurationSection sec, String path, String def) {
        return sec == null ? def : sec.getString(path, def);
    }

    private static Set<String> stringSet(ConfigurationSection sec, String path) {
        if (sec == null) {
            return Set.of();
        }
        Set<String> set = new HashSet<>();
        for (String item : sec.getStringList(path)) {
            if (item != null && !item.isBlank()) {
                set.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        return Set.copyOf(set);
    }
}
