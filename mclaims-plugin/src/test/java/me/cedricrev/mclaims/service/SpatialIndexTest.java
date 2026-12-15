package me.cedricrev.mclaims.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimFlags;
import org.junit.jupiter.api.Test;

final class SpatialIndexTest {

    @Test
    void nestedSubdivisionLookup() {
        SpatialIndex index = new SpatialIndex();
        UUID owner = UUID.randomUUID();
        Claim root = new Claim(1L, null, ClaimBounds.of2d("world", 0, 0, 50, 50, -64, 319),
                owner, "Town", null, false, ClaimFlags.DEFAULT, Map.of(), 1L, 1L);
        Claim market = new Claim(2L, 1L, ClaimBounds.of2d("world", 5, 5, 30, 30, -64, 319),
                owner, "Market", null, false, ClaimFlags.DEFAULT, Map.of(), 1L, 1L);
        Claim stall = new Claim(3L, 2L, ClaimBounds.of3d("world", 10, 60, 10, 15, 68, 15),
                owner, "Stall", null, false, ClaimFlags.DEFAULT, Map.of(), 1L, 1L);

        index.add(root);
        index.add(market);
        index.add(stall);

        assertEquals(3L, index.claimAt("world", 12, 64, 12).orElseThrow().id());
        assertEquals(2L, index.claimAt("world", 12, 75, 12).orElseThrow().id());
        assertEquals(1L, index.claimAt("world", 40, 64, 40).orElseThrow().id());
        assertEquals(Optional.empty(), index.claimAt("world", 60, 64, 60));
        assertEquals(2, index.depthOf(stall));
        assertEquals(1L, index.rootOf(stall).id());
    }

    @Test
    void resizeAndNearbyQuery() {
        SpatialIndex index = new SpatialIndex();
        UUID owner = UUID.randomUUID();
        Claim claim = new Claim(10L, null, ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319),
                owner, null, null, false, ClaimFlags.DEFAULT, Map.of(), 1L, 1L);
        index.add(claim);

        assertTrue(index.claimAt("world", 35, 64, 5).isEmpty());
        index.updateBounds(claim, ClaimBounds.of2d("world", 0, 0, 40, 10, 0, 319));
        assertEquals(10L, index.claimAt("world", 35, 64, 5).orElseThrow().id());

        List<Claim> nearby = index.nearbyTopLevel("world", 50, 0, 55, 5, 16, Set.of());
        assertEquals(1, nearby.size());
        assertEquals(10L, nearby.get(0).id());
    }
}
