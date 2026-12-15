package me.cedricrev.mclaims.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import me.cedricrev.mclaims.locale.LocaleManager;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

final class MenuThemeAndLocaleTest {

    @Test
    void menuThemePackToggles() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                MenuThemeAndLocaleTest.class.getResourceAsStream("/menus.yml"), StandardCharsets.UTF_8));
        MenuTheme plain = MenuTheme.load(yaml);
        assertEquals(MenuTheme.JavaMode.AUTO, plain.java().mode());
        assertFalse(plain.java().packEnabled());
        assertFalse(plain.bedrock().packEnabled());
        assertEquals("", plain.bedrock().layoutMarker("hub"));
        assertEquals("textures/items/gold_shovel", plain.icon("claim-here").bedrockImage(false));

        yaml.set("ui.bedrock.pack.enabled", true);
        yaml.set("ui.java.pack.enabled", true);
        yaml.set("ui.java.mode", "chest");
        MenuTheme packed = MenuTheme.load(yaml);
        assertEquals(MenuTheme.JavaMode.CHEST, packed.java().mode());
        assertTrue(packed.java().packEnabled());
        assertTrue(packed.bedrock().packEnabled());
        assertEquals("§r§0§a§r", packed.bedrock().layoutMarker("hub"));
        assertEquals("textures/mclaims/claim_here", packed.icon("claim-here").bedrockImage(true));
    }

    @Test
    void aliasesAndToolSettings() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                MenuThemeAndLocaleTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("commands.disabled-aliases", java.util.List.of("c", "trapped"));
        yaml.set("tools.claim-tool.require-pdc", true);
        yaml.set("tools.claim-tool.pdc-key", "mirana:claim_tool");

        Settings settings = Settings.load(yaml);
        assertFalse(settings.commands().isAliasEnabled("c", false));
        assertTrue(settings.commands().isAliasEnabled("claims", false));
        assertFalse(settings.commands().isAliasEnabled("trapped", true));
        assertTrue(settings.commands().isAliasEnabled("trust", true));
        assertTrue(settings.tools().claimTool().requirePdc());
        assertEquals("mirana:claim_tool", settings.tools().claimTool().pdcKey().toString());
    }

    @Test
    void localeFallback() {
        LocaleManager locales = LocaleManager.forTesting(
                Map.of(
                        "en_us", Map.of("claims.created", "Created", "general.reloaded", "Reloaded"),
                        "es_es", Map.of("claims.created", "Creado")
                ),
                "en_us",
                true
        );
        assertEquals("Creado", locales.raw("es_es", "claims.created"));
        assertEquals("Reloaded", locales.raw("es_es", "general.reloaded"));
        assertEquals("Created", locales.raw("fr_fr", "claims.created"));
    }
}
