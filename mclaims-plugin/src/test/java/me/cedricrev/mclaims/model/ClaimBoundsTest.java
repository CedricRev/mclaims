package me.cedricrev.mclaims.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class ClaimBoundsTest {

    @Test
    void normalizeAndArea() {
        ClaimBounds bounds = ClaimBounds.of2d("world", 20, 30, 10, 15, -64, 319);
        assertEquals(10, bounds.minX());
        assertEquals(20, bounds.maxX());
        assertEquals(15, bounds.minZ());
        assertEquals(30, bounds.maxZ());
        assertEquals(11, bounds.width());
        assertEquals(16, bounds.length());
        assertEquals(176L, bounds.area());
    }

    @Test
    void containmentAndOverlap3d() {
        ClaimBounds parent = ClaimBounds.of2d("world", 0, 0, 20, 20, 0, 319);
        ClaimBounds lower = ClaimBounds.of3d("world", 2, 10, 2, 10, 20, 10);
        ClaimBounds upper = ClaimBounds.of3d("world", 2, 25, 2, 10, 35, 10);
        ClaimBounds touching = ClaimBounds.of3d("world", 2, 20, 2, 10, 28, 10);

        assertTrue(parent.containsBounds(lower));
        assertTrue(parent.containsBounds(upper));
        assertFalse(lower.overlaps(upper));
        assertTrue(lower.overlaps(touching));
        assertTrue(lower.contains(5, 15, 5));
        assertFalse(lower.contains(5, 21, 5));
        assertEquals(9 * 9 * 11L, lower.volume());
    }

    @Test
    void distanceAndMerge() {
        ClaimBounds a = ClaimBounds.of2d("world", 0, 0, 9, 9, 0, 319);
        ClaimBounds adjacent = ClaimBounds.of2d("world", 10, 0, 19, 9, 0, 319);
        ClaimBounds gapped = ClaimBounds.of2d("world", 15, 0, 24, 9, 0, 319);

        assertEquals(0, a.horizontalDistanceTo(adjacent));
        assertEquals(5, a.horizontalDistanceTo(gapped));

        ClaimBounds merged = a.mergeWith(gapped);
        assertEquals(0, merged.minX());
        assertEquals(24, merged.maxX());
        assertEquals(250L, merged.area());
    }

    @Test
    void expandFaces() {
        ClaimBounds bounds = ClaimBounds.of2d("world", 10, 10, 19, 19, 0, 319);
        ClaimBounds north = bounds.expandFace(ClaimBounds.Face.NORTH, 5);
        assertEquals(5, north.minZ());
        assertEquals(19, north.maxZ());
        assertEquals(150L, north.area());

        ClaimBounds all = bounds.expandAllHorizontal(2);
        assertEquals(8, all.minX());
        assertEquals(21, all.maxX());
        assertEquals(196L, all.area());

        assertNull(bounds.expandFace(ClaimBounds.Face.EAST, -20));
    }
}
