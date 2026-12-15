package me.cedricrev.mclaims.config;

import java.util.Locale;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;

public record ToolSettings(
        ToolSpec claimTool,
        ToolSpec inspectTool,
        boolean combinedInspect,
        boolean giveButtonEnabled,
        boolean scrollResizeEnabled,
        boolean sneakUseOpensHub
) {

    public record ToolSpec(
            boolean enabled,
            String materialName,
            boolean requirePdc,
            boolean matchMaterialWithPdc,
            NamespacedKey pdcKey
    ) {
    }

    public static ToolSettings load(ConfigurationSection section) {
        if (section == null) {
            return defaults();
        }
        ConfigurationSection claimSec = section.getConfigurationSection("claim-tool");
        ConfigurationSection inspectSec = section.getConfigurationSection("inspect-tool");

        ToolSpec claim = new ToolSpec(
                true,
                claimSec == null ? "GOLDEN_SHOVEL" : claimSec.getString("material", "GOLDEN_SHOVEL").toUpperCase(Locale.ROOT),
                claimSec != null && claimSec.getBoolean("require-pdc", false),
                claimSec != null && claimSec.getBoolean("match-material-with-pdc", false),
                parseKey(claimSec == null ? null : claimSec.getString("pdc-key"), "mclaims:claim_tool")
        );

        ToolSpec inspect = new ToolSpec(
                inspectSec == null || inspectSec.getBoolean("enabled", true),
                inspectSec == null ? "STICK" : inspectSec.getString("material", "STICK").toUpperCase(Locale.ROOT),
                inspectSec != null && inspectSec.getBoolean("require-pdc", false),
                inspectSec != null && inspectSec.getBoolean("match-material-with-pdc", false),
                parseKey(inspectSec == null ? null : inspectSec.getString("pdc-key"), "mclaims:inspect_tool")
        );

        boolean combined = claimSec != null && claimSec.getBoolean("combined-inspect", false);
        boolean giveBtn = claimSec == null || claimSec.getBoolean("give-button-enabled", true);
        boolean scroll = claimSec == null || claimSec.getBoolean("scroll-resize-enabled", true);
        boolean sneakHub = claimSec == null || claimSec.getBoolean("sneak-use-opens-hub", true);

        return new ToolSettings(claim, inspect, combined, giveBtn, scroll, sneakHub);
    }

    public static ToolSettings defaults() {
        return new ToolSettings(
                new ToolSpec(true, "GOLDEN_SHOVEL", false, false, parseKey("mclaims:claim_tool", "mclaims:claim_tool")),
                new ToolSpec(true, "STICK", false, false, parseKey("mclaims:inspect_tool", "mclaims:inspect_tool")),
                false,
                true,
                true,
                true
        );
    }

    public static NamespacedKey parseKey(String raw, String fallback) {
        String candidate = (raw == null || raw.isBlank()) ? fallback : raw.trim().toLowerCase(Locale.ROOT);
        NamespacedKey parsed = NamespacedKey.fromString(candidate);
        if (parsed != null) {
            return parsed;
        }
        return NamespacedKey.fromString(fallback);
    }
}
