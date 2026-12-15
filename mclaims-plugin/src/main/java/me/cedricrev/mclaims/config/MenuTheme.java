package me.cedricrev.mclaims.config;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public record MenuTheme(JavaUi java, BedrockUi bedrock, Map<String, IconSpec> icons) {

    public enum JavaMode {
        AUTO,
        CHEST,
        DIALOG;

        public static JavaMode parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return AUTO;
            }
            try {
                return JavaMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return AUTO;
            }
        }
    }

    public record JavaItemSpec(String material, String itemModel, int customModelData, String customItem) {
    }

    public record BedrockIconSpec(String texture, String packTexture) {
    }

    public record IconSpec(JavaItemSpec java, BedrockIconSpec bedrock) {

        public String bedrockImage(boolean packEnabled) {
            if (packEnabled && this.bedrock.packTexture() != null && !this.bedrock.packTexture().isBlank()) {
                return this.bedrock.packTexture();
            }
            return this.bedrock.texture();
        }
    }

    public record ScreenOverride(int rows, String title, Map<String, Integer> slots) {
    }

    public record JavaUi(
            JavaMode mode,
            boolean packEnabled,
            JavaItemSpec filler,
            Map<String, ScreenOverride> screens
    ) {

        public ScreenOverride screen(String id) {
            return this.screens.getOrDefault(id, new ScreenOverride(3, "", Map.of()));
        }
    }

    public record BedrockUi(
            boolean enabled,
            long chainDelayTicks,
            boolean packEnabled,
            Map<String, String> layouts,
            Map<String, String> styles
    ) {

        public String layoutMarker(String key) {
            return this.packEnabled ? this.layouts.getOrDefault(key, "") : "";
        }

        public String styleMarker(String key) {
            return this.packEnabled ? this.styles.getOrDefault(key, "") : "";
        }
    }

    public IconSpec icon(String id) {
        return this.icons.getOrDefault(id, new IconSpec(
                new JavaItemSpec("PAPER", "", 0, ""),
                new BedrockIconSpec("textures/items/paper", "")
        ));
    }

    public static MenuTheme load(YamlConfiguration yaml) {
        ConfigurationSection ui = yaml.getConfigurationSection("ui");
        ConfigurationSection javaSec = ui == null ? null : ui.getConfigurationSection("java");
        ConfigurationSection javaPack = javaSec == null ? null : javaSec.getConfigurationSection("pack");

        JavaMode mode = JavaMode.parse(javaSec == null ? "auto" : javaSec.getString("mode", "auto"));
        boolean javaPackEnabled = javaPack != null && javaPack.getBoolean("enabled", false);
        JavaItemSpec filler = loadJavaItem(javaPack == null ? null : javaPack.getConfigurationSection("filler"),
                "GRAY_STAINED_GLASS_PANE");

        Map<String, ScreenOverride> screens = new HashMap<>();
        ConfigurationSection screensSec = javaPack == null ? null : javaPack.getConfigurationSection("screens");
        if (screensSec != null) {
            for (String screenId : screensSec.getKeys(false)) {
                ConfigurationSection sc = screensSec.getConfigurationSection(screenId);
                if (sc == null) {
                    continue;
                }
                int rows = Math.max(1, Math.min(6, sc.getInt("rows", 3)));
                String title = sc.getString("title", "");
                Map<String, Integer> slots = new HashMap<>();
                ConfigurationSection slotSec = sc.getConfigurationSection("slots");
                if (slotSec != null) {
                    for (String buttonId : slotSec.getKeys(false)) {
                        slots.put(buttonId, slotSec.getInt(buttonId));
                    }
                }
                screens.put(screenId, new ScreenOverride(rows, title, Map.copyOf(slots)));
            }
        }
        JavaUi javaUi = new JavaUi(mode, javaPackEnabled, filler, Map.copyOf(screens));

        ConfigurationSection bedSec = ui == null ? null : ui.getConfigurationSection("bedrock");
        ConfigurationSection bedPack = bedSec == null ? null : bedSec.getConfigurationSection("pack");
        boolean bedEnabled = bedSec == null || bedSec.getBoolean("enabled", true);
        long chainDelay = bedSec == null ? 5L : Math.max(0L, bedSec.getLong("chain-delay-ticks", 5L));
        boolean bedPackEnabled = bedPack != null && bedPack.getBoolean("enabled", false);
        Map<String, String> layouts = readStringMap(bedPack == null ? null : bedPack.getConfigurationSection("layouts"));
        Map<String, String> styles = readStringMap(bedPack == null ? null : bedPack.getConfigurationSection("styles"));
        BedrockUi bedrockUi = new BedrockUi(bedEnabled, chainDelay, bedPackEnabled, layouts, styles);

        Map<String, IconSpec> icons = new HashMap<>();
        ConfigurationSection iconsSec = ui == null ? null : ui.getConfigurationSection("icons");
        if (iconsSec != null) {
            for (String iconId : iconsSec.getKeys(false)) {
                ConfigurationSection is = iconsSec.getConfigurationSection(iconId);
                if (is == null) {
                    continue;
                }
                JavaItemSpec jItem = loadJavaItem(is.getConfigurationSection("java"), "PAPER");
                ConfigurationSection bSec = is.getConfigurationSection("bedrock");
                String tex = bSec == null ? "" : bSec.getString("texture", "");
                String packTex = bSec == null ? "" : bSec.getString("pack-texture", "");
                icons.put(iconId, new IconSpec(jItem, new BedrockIconSpec(tex, packTex)));
            }
        }

        return new MenuTheme(javaUi, bedrockUi, Map.copyOf(icons));
    }

    private static JavaItemSpec loadJavaItem(ConfigurationSection sec, String defaultMaterial) {
        if (sec == null) {
            return new JavaItemSpec(defaultMaterial, "", 0, "");
        }
        return new JavaItemSpec(
                sec.getString("material", defaultMaterial).toUpperCase(Locale.ROOT),
                sec.getString("item-model", ""),
                sec.getInt("custom-model-data", 0),
                sec.getString("custom-item", "")
        );
    }

    private static Map<String, String> readStringMap(ConfigurationSection sec) {
        if (sec == null) {
            return Map.of();
        }
        Map<String, String> out = new HashMap<>();
        for (String key : sec.getKeys(false)) {
            out.put(key, sec.getString(key, ""));
        }
        return Map.copyOf(out);
    }
}
