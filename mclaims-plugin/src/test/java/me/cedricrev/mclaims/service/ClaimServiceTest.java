package me.cedricrev.mclaims.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.api.event.ClaimDeleteEvent;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

final class ClaimServiceTest {

    private static Settings loadSettings(int minDistance) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                ClaimServiceTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("claims.minimum-claim-distance", minDistance);
        return Settings.load(yaml);
    }

    @Test
    void blockBudgetAndDistance() {
        Settings settings = loadSettings(10);
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        ClaimResult r1 = service.createTopLevelClaim(alice, ClaimBounds.of2d("world", 0, 0, 9, 9, 0, 319),
                false, true, alice);
        assertTrue(r1.isSuccess());
        assertEquals(400, service.remainingBlocks(alice));

        ClaimResult tooClose = service.createTopLevelClaim(bob, ClaimBounds.of2d("world", 14, 0, 23, 9, 0, 319),
                false, true, bob);
        assertEquals(ClaimResult.Status.TOO_CLOSE, tooClose.status());

        service.setTrust(r1.claim().id(), bob.toString(), TrustLevel.NEIGHBOR, alice);
        ClaimResult allowedNeighbor = service.createTopLevelClaim(bob, ClaimBounds.of2d("world", 14, 0, 23, 9, 0, 319),
                false, true, bob);
        assertTrue(allowedNeighbor.isSuccess());
        assertFalse(service.hasTrust(bob, "world", 5, 64, 5, TrustLevel.ACCESS));

        ClaimResult tooBig = service.createTopLevelClaim(alice, ClaimBounds.of2d("world", 100, 100, 129, 129, 0, 319),
                false, true, alice);
        assertEquals(ClaimResult.Status.NOT_ENOUGH_BLOCKS, tooBig.status());
    }

    @Test
    void trustInheritanceAndStanding() {
        Settings settings = loadSettings(0);
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID owner = UUID.randomUUID();
        UUID builder = UUID.randomUUID();
        UUID guest = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();

        service.adjustBonusBlocks(owner, 5000);
        Claim root = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 0, 0, 40, 40, -64, 319),
                false, true, owner).claim();
        service.setTrust(root.id(), builder.toString(), TrustLevel.BUILD, owner);
        service.setGlobalTrust(owner, guest.toString(), TrustLevel.ACCESS);

        Claim sub3d = service.createSubdivision(root.id(), ClaimBounds.of3d("world", 5, 40, 5, 15, 48, 15),
                owner).claim();
        assertEquals(TrustLevel.BUILD, service.effectiveTrust(builder, sub3d));
        assertEquals(TrustLevel.ACCESS, service.effectiveTrust(guest, sub3d));

        Map<String, TrustLevel> inherited = service.inheritedTrustOf(sub3d);
        assertEquals(TrustLevel.BUILD, inherited.get(builder.toString().toLowerCase()));
        assertEquals(TrustLevel.ACCESS, inherited.get(guest.toString().toLowerCase()));

        StandingState trustedSub = service.standingState(builder, "world", 10, 44, 10);
        assertEquals(StandingState.Kind.TRUSTED_SUBDIVISION, trustedSub.kind());
        assertEquals(StandingState.ClaimKind.SUBDIVISION_3D, trustedSub.claimKind());
        assertEquals(1, trustedSub.subdivisionDepth());

        service.setInheritNothing(sub3d.id(), true);
        assertEquals(TrustLevel.NONE, service.effectiveTrust(builder, sub3d));
        assertEquals(TrustLevel.NONE, service.effectiveTrust(guest, sub3d));
        assertEquals(TrustLevel.MANAGE, service.effectiveTrust(owner, sub3d));

        StandingState strangerState = service.standingState(stranger, "world", 10, 44, 10);
        assertEquals(StandingState.Kind.OTHER_SUBDIVISION, strangerState.kind());
    }

    @Test
    void mergeClaims() {
        Settings settings = loadSettings(0);
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        service.adjustBonusBlocks(owner, 5000);

        Claim first = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 0, 0, 9, 9, 0, 319),
                false, true, owner).claim();
        Claim second = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 12, 0, 21, 9, 0, 319),
                false, true, owner).claim();
        service.setTrust(first.id(), friend.toString(), TrustLevel.ACCESS, owner);
        service.setTrust(second.id(), friend.toString(), TrustLevel.BUILD, owner);
        Claim child = service.createSubdivision(second.id(), ClaimBounds.of3d("world", 13, 50, 1, 20, 60, 8),
                owner).claim();

        ClaimResult merged = service.mergeClaims(first.id(), second.id(), owner, false);
        assertTrue(merged.isSuccess());
        assertEquals(220L, merged.claim().bounds().area());
        assertTrue(service.claimById(second.id()).isEmpty());
        assertEquals(first.id(), service.claimById(child.id()).orElseThrow().parentId());
        assertEquals(TrustLevel.BUILD, service.effectiveTrust(friend, first));
    }

    @Test
    void resizeAndCascadeDelete() {
        Settings settings = loadSettings(0);
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID owner = UUID.randomUUID();
        service.adjustBonusBlocks(owner, 5000);

        Claim root = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 0, 0, 20, 20, 0, 319),
                false, true, owner).claim();
        Claim child = service.createSubdivision(root.id(), ClaimBounds.of3d("world", 12, 60, 12, 18, 70, 18),
                owner).claim();

        ClaimResult shrunk = service.resizeClaim(root.id(), ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319),
                owner, false);
        assertEquals(ClaimResult.Status.CHILDREN_OUTSIDE, shrunk.status());

        ClaimResult deleted = service.deleteClaim(root.id(), owner, ClaimDeleteEvent.Reason.ABANDON);
        assertTrue(deleted.isSuccess());
        assertTrue(service.claimById(root.id()).isEmpty());
        assertTrue(service.claimById(child.id()).isEmpty());
    }

    @Test
    void adminTransferAndFlags() {
        Settings settings = loadSettings(0);
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID owner = UUID.randomUUID();

        Claim claim = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 0, 0, 9, 9, 0, 319),
                false, true, owner).claim();
        service.setFlag(claim.id(), ClaimFlag.EXPLOSIONS, true);
        assertTrue(claim.flags().get(ClaimFlag.EXPLOSIONS));

        assertTrue(service.transferClaim(claim.id(), null, owner).isSuccess());
        assertTrue(claim.isAdminClaim());
        StandingState adminState = service.standingState(owner, "world", 5, 64, 5);
        assertEquals(StandingState.Kind.ADMIN_CLAIM, adminState.kind());
        assertEquals(StandingState.ClaimKind.ADMIN_2D, adminState.claimKind());
    }

    @Test
    void autoChestClaimWithDefaultConfigIsNotTooSmall() {
        Settings settings = loadSettings(0);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        UUID newcomer = UUID.randomUUID();
        int radius = AutoChestClaimListener.effectiveRadius(settings.claims());
        ClaimBounds bounds = ClaimBounds.around("world", 0, 0, radius, 59, 319);
        assertTrue(claims.createTopLevelClaim(newcomer, bounds, false, true, newcomer).isSuccess());
        assertEquals(1, claims.claimsOf(newcomer).size());
    }
}
