package me.cedricrev.mclaims.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import me.cedricrev.mclaims.config.MenuTheme;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

final class ScreensModeTest {

    private static MenuTheme theme(String javaMode, boolean javaPack, boolean bedrockEnabled, boolean bedrockPack) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                ScreensModeTest.class.getResourceAsStream("/menus.yml"), StandardCharsets.UTF_8));
        yaml.set("ui.java.mode", javaMode);
        yaml.set("ui.java.pack.enabled", javaPack);
        yaml.set("ui.bedrock.enabled", bedrockEnabled);
        yaml.set("ui.bedrock.pack.enabled", bedrockPack);
        return MenuTheme.load(yaml);
    }

    @Test
    void bedrockModes() {
        assertEquals(Screens.RenderMode.BEDROCK_PACK,
                Screens.resolveMode(theme("auto", false, true, true), true, true));
        assertEquals(Screens.RenderMode.BEDROCK_PLAIN,
                Screens.resolveMode(theme("auto", false, true, false), true, true));
        assertEquals(Screens.RenderMode.JAVA_CHEST,
                Screens.resolveMode(theme("chest", false, false, false), true, true));
    }

    @Test
    void javaModes() {
        assertEquals(Screens.RenderMode.JAVA_PACK_CHEST,
                Screens.resolveMode(theme("auto", true, true, true), false, true));
        assertEquals(Screens.RenderMode.JAVA_DIALOG,
                Screens.resolveMode(theme("auto", false, true, true), false, true));
        assertEquals(Screens.RenderMode.JAVA_CHEST,
                Screens.resolveMode(theme("auto", false, true, true), false, false));
        assertEquals(Screens.RenderMode.JAVA_CHEST,
                Screens.resolveMode(theme("chest", false, true, true), false, true));
        assertEquals(Screens.RenderMode.JAVA_DIALOG,
                Screens.resolveMode(theme("dialog", false, true, true), false, true));
    }

    @Test
    void screenBuilder() {
        Screen screen = Screen.builder("hub", "hub", Component.text("Hub"))
                .rows(9)
                .body(Component.text("Line 1"))
                .info("status", Component.text("Status"), List.of(), "my-claims", Material.BOOK, "chip", 4)
                .button("claim", Component.text("Claim"), List.of(), "claim-here", Material.GOLDEN_SHOVEL, "primary", 10, p -> {
                })
                .build();

        assertEquals(6, screen.defaultRows());
        assertEquals(1, screen.body().size());
        assertEquals(2, screen.entries().size());
        assertTrue(screen.entries().get(0).infoOnly());
        assertEquals(10, screen.entries().get(1).defaultSlot());
    }
}
