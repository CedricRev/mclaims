package me.cedricrev.mclaims.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import me.cedricrev.mclaims.config.ToolSettings;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.ScrollResizeSession;
import me.cedricrev.mclaims.service.ToolSession;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;

final class ToolAndScrollTest {

    private static World fakeWorld(String name) {
        return (World) Proxy.newProxyInstance(
                ToolAndScrollTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> "getName".equals(method.getName()) ? name : null
        );
    }

    private static ItemStack stubItem(Material material, NamespacedKey... presentKeys) {
        Set<NamespacedKey> keys = new HashSet<>();
        for (NamespacedKey key : presentKeys) {
            keys.add(key);
        }
        PersistentDataContainer pdc = (PersistentDataContainer) Proxy.newProxyInstance(
                ToolAndScrollTest.class.getClassLoader(),
                new Class<?>[]{PersistentDataContainer.class},
                (proxy, method, args) -> "has".equals(method.getName()) && args.length >= 1 && keys.contains(args[0])
        );
        ItemMeta meta = (ItemMeta) Proxy.newProxyInstance(
                ToolAndScrollTest.class.getClassLoader(),
                new Class<?>[]{ItemMeta.class},
                (proxy, method, args) -> "getPersistentDataContainer".equals(method.getName()) ? pdc : null
        );
        return new ItemStack(material) {
            @Override
            public boolean hasItemMeta() {
                return true;
            }

            @Override
            public ItemMeta getItemMeta() {
                return meta;
            }
        };
    }

    @Test
    void scrollSlotDelta() {
        assertEquals(1, ScrollResizeSession.slotDelta(0, 1));
        assertEquals(-1, ScrollResizeSession.slotDelta(1, 0));
        assertEquals(1, ScrollResizeSession.slotDelta(8, 0));
        assertEquals(-1, ScrollResizeSession.slotDelta(0, 8));
        assertEquals(0, ScrollResizeSession.slotDelta(4, 4));
    }

    @Test
    void facingDirection() {
        World world = fakeWorld("world");
        assertEquals(ClaimBounds.Face.SOUTH, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 0f, 0f), false));
        assertEquals(ClaimBounds.Face.WEST, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 90f, 0f), false));
        assertEquals(ClaimBounds.Face.NORTH, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 180f, 0f), false));
        assertEquals(ClaimBounds.Face.EAST, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 270f, 0f), false));
        assertEquals(ClaimBounds.Face.UP, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 0f, -70f), true));
        assertEquals(ClaimBounds.Face.DOWN, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 0f, 70f), true));
        assertEquals(ClaimBounds.Face.SOUTH, ScrollResizeSession.facingOf(new Location(world, 0, 64, 0, 0f, -70f), false));
    }

    @Test
    void toolSessionLifecycle() {
        ToolSession sessions = new ToolSession();
        UUID player = UUID.randomUUID();
        World world = fakeWorld("world");

        assertEquals(ToolSession.Mode.BASIC, sessions.mode(player));
        sessions.setMode(player, ToolSession.Mode.SUBDIVIDE_3D, 42L);
        assertEquals(ToolSession.Mode.SUBDIVIDE_3D, sessions.mode(player));

        Location corner = new Location(world, 10, 64, 10);
        sessions.setFirstCorner(player, corner);
        assertNotNull(sessions.get(player).firstCorner());
        assertEquals(42L, sessions.get(player).subdivisionParentId());

        sessions.clearSelection(player);
        assertNull(sessions.get(player).firstCorner());
        assertEquals(ToolSession.Mode.SUBDIVIDE_3D, sessions.mode(player));

        sessions.startCornerResize(player, 7L, corner);
        assertTrue(sessions.get(player).isResizing());
        assertEquals(7L, sessions.get(player).resizingClaimId());

        sessions.clear(player);
        assertNull(sessions.get(player));
        assertEquals(ToolSession.Mode.BASIC, sessions.mode(player));
    }

    @Test
    void boundsCornerResize() {
        ClaimBounds b2d = ClaimBounds.of2d("world", 0, 0, 10, 10, 50, 319);
        assertEquals(5, b2d.centerX());
        assertEquals(5, b2d.centerZ());
        assertTrue(b2d.isCorner(0, 0));
        assertTrue(b2d.isCorner(10, 10));
        assertFalse(b2d.isCorner(5, 5));
        assertEquals("11x11", b2d.dimensionsLabel());

        ClaimBounds stretched = b2d.resizeCorner(10, 64, 10, 15, 40, 15);
        assertEquals(0, stretched.minX());
        assertEquals(15, stretched.maxX());
        assertEquals(40, stretched.minY());
        assertEquals("16x16", stretched.dimensionsLabel());

        ClaimBounds b3d = ClaimBounds.of3d("world", 0, 60, 0, 10, 70, 10);
        assertEquals("11x11x11", b3d.dimensionsLabel());
        ClaimBounds stretched3d = b3d.resizeCorner(10, 70, 10, 12, 75, 12);
        assertEquals(60, stretched3d.minY());
        assertEquals(75, stretched3d.maxY());
    }

    @Test
    void toolMatcherPdc() {
        NamespacedKey key = NamespacedKey.fromString("mclaims:claim_tool");
        ToolSettings.ToolSpec vanilla = new ToolSettings.ToolSpec(true, "GOLDEN_SHOVEL", false, false, key);
        ToolSettings.ToolSpec pdcAny = new ToolSettings.ToolSpec(true, "GOLDEN_SHOVEL", true, false, key);
        ToolSettings.ToolSpec pdcStrict = new ToolSettings.ToolSpec(true, "GOLDEN_SHOVEL", true, true, key);

        ItemStack plainShovel = stubItem(Material.GOLDEN_SHOVEL);
        ItemStack taggedBook = stubItem(Material.BOOK, key);
        ItemStack taggedShovel = stubItem(Material.GOLDEN_SHOVEL, key);

        assertTrue(ToolMatcher.matches(plainShovel, vanilla));
        assertFalse(ToolMatcher.matches(taggedBook, vanilla));

        assertFalse(ToolMatcher.matches(plainShovel, pdcAny));
        assertTrue(ToolMatcher.matches(taggedBook, pdcAny));
        assertTrue(ToolMatcher.matches(taggedShovel, pdcAny));

        assertFalse(ToolMatcher.matches(plainShovel, pdcStrict));
        assertFalse(ToolMatcher.matches(taggedBook, pdcStrict));
        assertTrue(ToolMatcher.matches(taggedShovel, pdcStrict));
    }
}
