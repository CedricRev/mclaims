package me.cedricrev.mclaims.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.protection.BlockProtectionListener;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Llama;
import org.bukkit.entity.Villager;
import org.junit.jupiter.api.Test;

final class BlockClassifierTest {

    private static Settings.ProtectionRules rulesWith(List<String> extraContainers,
                                                      List<String> extraAccess,
                                                      List<String> extraEntities,
                                                      List<String> ignoredBlocks,
                                                      boolean protectCreatures,
                                                      boolean protectHorses,
                                                      boolean protectDonkeys,
                                                      boolean protectLlamas) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                BlockClassifierTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("protection.extra-containers", extraContainers);
        yaml.set("protection.extra-access-blocks", extraAccess);
        yaml.set("protection.extra-protected-entities", extraEntities);
        yaml.set("protection.ignored-blocks", ignoredBlocks);
        yaml.set("protection.protect-creatures", protectCreatures);
        yaml.set("protection.protect-horses", protectHorses);
        yaml.set("protection.protect-donkeys", protectDonkeys);
        yaml.set("protection.protect-llamas", protectLlamas);
        return Settings.load(yaml).protection();
    }

    private static Block fakeBlock(Material type, Class<?> stateInterface) {
        BlockState state = (BlockState) Proxy.newProxyInstance(
                BlockClassifierTest.class.getClassLoader(),
                new Class<?>[]{stateInterface},
                (proxy, method, args) -> null
        );
        return (Block) Proxy.newProxyInstance(
                BlockClassifierTest.class.getClassLoader(),
                new Class<?>[]{Block.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getType" -> type;
                    case "getState" -> state;
                    default -> null;
                }
        );
    }

    private static <T extends Entity> T fakeEntity(Class<T> iface, EntityType type) {
        return iface.cast(Proxy.newProxyInstance(
                BlockClassifierTest.class.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getType" -> type;
                    case "isTamed" -> false;
                    default -> null;
                }
        ));
    }

    @Test
    void parseKeys() {
        assertEquals(NamespacedKey.minecraft("chest"), VersionSafe.parseKey("CHEST"));
        assertEquals(NamespacedKey.minecraft("diamond_block"), VersionSafe.parseKey("minecraft:diamond_block"));
        assertEquals("nexo:custom_crate", VersionSafe.parseKey("nexo:custom_crate").toString());
        assertNull(VersionSafe.parseKey(""));
        assertNull(VersionSafe.parseKey("   "));
        assertNull(VersionSafe.parseKey(null));
    }

    @Test
    void keyMatching() {
        Set<String> configured = Set.of("minecraft:chest", "barrel", "nexo:vault");
        assertTrue(BlockClassifier.matchesKeySet(NamespacedKey.minecraft("chest"), configured));
        assertTrue(BlockClassifier.matchesKeySet(NamespacedKey.minecraft("barrel"), configured));
        assertTrue(BlockClassifier.matchesKeySet(NamespacedKey.fromString("nexo:vault"), configured));
        assertFalse(BlockClassifier.matchesKeySet(NamespacedKey.minecraft("stone"), configured));
        assertFalse(BlockClassifier.matchesKeySet(null, configured));
        assertFalse(BlockClassifier.matchesKeySet(NamespacedKey.minecraft("chest"), Set.of()));
    }

    @Test
    void ignoredAndOverrideSets() {
        Settings.ProtectionRules rules = rulesWith(
                List.of("minecraft:obsidian"),
                List.of("emerald_block"),
                List.of(),
                List.of("minecraft:tall_grass", "short_grass"),
                true, true, true, true
        );

        assertTrue(BlockClassifier.isIgnored(Material.TALL_GRASS, rules));
        assertTrue(BlockClassifier.isIgnored(Material.SHORT_GRASS, rules));
        assertFalse(BlockClassifier.isIgnored(Material.STONE, rules));

        assertTrue(BlockClassifier.isContainer(fakeBlock(Material.OBSIDIAN, BlockState.class), rules));
        assertTrue(BlockClassifier.isContainer(fakeBlock(Material.STONE, Container.class), rules));
        assertTrue(BlockClassifier.isContainer(fakeBlock(Material.ANVIL, BlockState.class), rules));
        assertFalse(BlockClassifier.isContainer(fakeBlock(Material.STONE, BlockState.class), rules));

        assertTrue(BlockClassifier.requiresAccessOnInteract(fakeBlock(Material.EMERALD_BLOCK, BlockState.class), rules));
    }

    @Test
    void buildPlacementItems() {
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.ARMOR_STAND));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.END_CRYSTAL));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.FLINT_AND_STEEL));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.BONE_MEAL));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.OAK_BOAT));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.BAMBOO_RAFT));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.CHEST_MINECART));
        assertTrue(BlockClassifier.isBuildPlacementItem(Material.VILLAGER_SPAWN_EGG));

        assertFalse(BlockClassifier.isBuildPlacementItem(Material.STONE));
        assertFalse(BlockClassifier.isBuildPlacementItem(Material.APPLE));
        assertFalse(BlockClassifier.isBuildPlacementItem(Material.AIR));
        assertFalse(BlockClassifier.isBuildPlacementItem(null));
    }

    @Test
    void protectedEntities() {
        Settings.ProtectionRules strict = rulesWith(
                List.of(), List.of(), List.of("minecraft:zombie"), List.of(),
                true, true, false, true
        );
        Settings.ProtectionRules relaxed = rulesWith(
                List.of(), List.of(), List.of(), List.of(),
                false, false, false, false
        );

        assertTrue(BlockClassifier.isProtectedEntity(fakeEntity(ArmorStand.class, EntityType.ARMOR_STAND), relaxed));
        assertTrue(BlockClassifier.isProtectedEntity(fakeEntity(Villager.class, EntityType.VILLAGER), strict));
        assertFalse(BlockClassifier.isProtectedEntity(fakeEntity(Villager.class, EntityType.VILLAGER), relaxed));
        assertTrue(BlockClassifier.isProtectedEntity(fakeEntity(Animals.class, EntityType.COW), strict));
        assertTrue(BlockClassifier.isProtectedEntity(fakeEntity(Horse.class, EntityType.HORSE), strict));
        assertFalse(BlockClassifier.isProtectedEntity(fakeEntity(Donkey.class, EntityType.DONKEY), strict));
        assertTrue(BlockClassifier.isProtectedEntity(fakeEntity(Llama.class, EntityType.LLAMA), strict));
        assertTrue(BlockClassifier.isProtectedEntity(fakeEntity(Enemy.class, EntityType.ZOMBIE), strict));
        assertFalse(BlockClassifier.isProtectedEntity(fakeEntity(Enemy.class, EntityType.SKELETON), strict));
    }

    @Test
    void soilTrample() {
        assertTrue(BlockProtectionListener.isSoilTrample(Material.FARMLAND));
        assertTrue(BlockProtectionListener.isSoilTrample(Material.TURTLE_EGG));
        assertTrue(BlockProtectionListener.isSoilTrample(Material.SNIFFER_EGG));
        assertFalse(BlockProtectionListener.isSoilTrample(Material.DIRT));
    }
}
