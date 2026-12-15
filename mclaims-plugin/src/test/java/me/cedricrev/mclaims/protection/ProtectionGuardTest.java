package me.cedricrev.mclaims.protection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.junit.jupiter.api.Test;

final class ProtectionGuardTest {

    private static Settings loadSettings(boolean protectPlayers, boolean protectAdminPlayers, int throttleSeconds) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                ProtectionGuardTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("protection.protect-players-in-claims", protectPlayers);
        yaml.set("protection.protect-players-in-admin-claims", protectAdminPlayers);
        yaml.set("protection.denial-throttle-seconds", throttleSeconds);
        return Settings.load(yaml);
    }

    private static World fakeWorld(String name) {
        return (World) Proxy.newProxyInstance(
                ProtectionGuardTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> name;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> null;
                }
        );
    }

    private static Player fakePlayer(UUID uuid, Location location, boolean adminPerm) {
        return (Player) Proxy.newProxyInstance(
                ProtectionGuardTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "getLocation" -> location;
                    case "hasPermission" -> adminPerm && BypassRegistry.ADMIN_PERMISSION.equals(args[0]);
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> uuid.hashCode();
                    default -> null;
                }
        );
    }

    @Test
    void trustAndBypass() {
        Settings settings = loadSettings(true, true, 5);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        BypassRegistry bypass = new BypassRegistry();
        ProtectionGuard guard = new ProtectionGuard(claims, bypass, () -> settings, null, null);

        World world = fakeWorld("world");
        UUID ownerId = UUID.randomUUID();
        UUID accessId = UUID.randomUUID();
        UUID containerId = UUID.randomUUID();
        UUID builderId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        Claim claim = claims.createTopLevelClaim(ownerId, ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319),
                false, true, ownerId).claim();
        claims.setTrust(claim.id(), accessId.toString(), TrustLevel.ACCESS, ownerId);
        claims.setTrust(claim.id(), containerId.toString(), TrustLevel.CONTAINER, ownerId);
        claims.setTrust(claim.id(), builderId.toString(), TrustLevel.BUILD, ownerId);

        Location inside = new Location(world, 5, 64, 5);
        Location outside = new Location(world, 50, 64, 50);

        Player owner = fakePlayer(ownerId, inside, false);
        Player visitor = fakePlayer(accessId, inside, false);
        Player container = fakePlayer(containerId, inside, false);
        Player builder = fakePlayer(builderId, inside, false);
        Player stranger = fakePlayer(strangerId, inside, false);
        Player admin = fakePlayer(adminId, inside, true);

        assertTrue(guard.checkBuild(owner, inside));
        assertTrue(guard.checkBuild(builder, inside));
        assertTrue(guard.checkContainer(container, inside));
        assertFalse(guard.checkBuild(container, inside));
        assertTrue(guard.checkAccess(visitor, inside));
        assertFalse(guard.checkContainer(visitor, inside));
        assertFalse(guard.checkAccess(stranger, inside));
        assertTrue(guard.checkBuild(stranger, outside));

        bypass.setIgnoring(strangerId, true);
        assertFalse(guard.checkBuild(stranger, inside));

        assertFalse(guard.checkBuild(admin, inside));
        assertTrue(bypass.toggle(adminId));
        assertTrue(guard.checkBuild(admin, inside));
        assertFalse(bypass.toggle(adminId));
        assertFalse(guard.checkBuild(admin, inside));
    }

    @Test
    void pvpRulesAndFlag() {
        Settings settings = loadSettings(true, true, 5);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        BypassRegistry bypass = new BypassRegistry();
        ProtectionGuard guard = new ProtectionGuard(claims, bypass, () -> settings, null, null);

        World world = fakeWorld("world");
        UUID ownerId = UUID.randomUUID();
        Claim playerClaim = claims.createTopLevelClaim(ownerId, ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319),
                false, true, ownerId).claim();
        Claim adminClaim = claims.createTopLevelClaim(null, ClaimBounds.of2d("world", 30, 30, 40, 40, 0, 319),
                true, true, ownerId).claim();

        Location inClaim = new Location(world, 5, 64, 5);
        Location inAdmin = new Location(world, 35, 64, 35);
        Location wild = new Location(world, 100, 64, 100);

        Player attackerWild = fakePlayer(UUID.randomUUID(), wild, false);
        Player victimWild = fakePlayer(UUID.randomUUID(), wild, false);
        Player victimClaim = fakePlayer(UUID.randomUUID(), inClaim, false);
        Player attackerClaim = fakePlayer(UUID.randomUUID(), inClaim, false);
        Player victimAdmin = fakePlayer(UUID.randomUUID(), inAdmin, false);

        assertTrue(guard.checkPvpAllowed(attackerWild, victimWild));
        assertTrue(guard.checkPvpAllowed(victimClaim, victimClaim));
        assertFalse(guard.checkPvpAllowed(attackerWild, victimClaim));
        assertFalse(guard.checkPvpAllowed(attackerClaim, victimWild));
        assertFalse(guard.checkPvpAllowed(attackerWild, victimAdmin));

        claims.setFlag(playerClaim.id(), ClaimFlag.PVP, true);
        assertTrue(guard.checkPvpAllowed(attackerWild, victimClaim));

        claims.setFlag(adminClaim.id(), ClaimFlag.PVP, true);
        assertTrue(guard.checkPvpAllowed(attackerWild, victimAdmin));
    }

    @Test
    void denialThrottle() {
        Settings throttled = loadSettings(true, true, 10);
        ClaimService claims = new ClaimService(() -> throttled, null, null, null);
        BypassRegistry bypass = new BypassRegistry();
        ProtectionGuard guard = new ProtectionGuard(claims, bypass, () -> throttled, null, null);

        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();

        assertTrue(guard.tryAcquireThrottle(playerA, "denials.no-build"));
        assertFalse(guard.tryAcquireThrottle(playerA, "denials.no-build"));
        assertTrue(guard.tryAcquireThrottle(playerA, "denials.no-access"));
        assertTrue(guard.tryAcquireThrottle(playerB, "denials.no-build"));

        bypass.setIgnoring(playerA, true);
        guard.clearPlayer(playerA);
        assertTrue(guard.tryAcquireThrottle(playerA, "denials.no-build"));

        Settings unthrottled = loadSettings(true, true, 0);
        ProtectionGuard openGuard = new ProtectionGuard(claims, bypass, () -> unthrottled, null, null);
        assertTrue(openGuard.tryAcquireThrottle(playerA, "denials.no-build"));
        assertTrue(openGuard.tryAcquireThrottle(playerA, "denials.no-build"));
    }

    @Test
    void downwardExtend2d() {
        Settings settings = loadSettings(true, true, 5);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        ProtectionGuard guard = new ProtectionGuard(claims, new BypassRegistry(), () -> settings, null, null);

        World world = fakeWorld("world");
        UUID ownerId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();

        Claim claim = claims.createTopLevelClaim(ownerId, ClaimBounds.of2d("world", 0, 0, 10, 10, 50, 319),
                false, true, ownerId).claim();

        Player stranger = fakePlayer(strangerId, new Location(world, 5, 40, 5), false);
        guard.maybeExtendDown(stranger, new Location(world, 5, 40, 5));
        assertEquals(50, claim.bounds().minY());

        Player owner = fakePlayer(ownerId, new Location(world, 5, 40, 5), false);
        guard.maybeExtendDown(owner, new Location(world, 5, 40, 5));
        assertEquals(35, claim.bounds().minY());
    }

    @Test
    void sameClaimOwner() {
        Settings settings = loadSettings(true, true, 5);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        ProtectionGuard guard = new ProtectionGuard(claims, new BypassRegistry(), () -> settings, null, null);

        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        claims.adjustBonusBlocks(alice, 5000);
        claims.adjustBonusBlocks(bob, 5000);

        Claim a1 = claims.createTopLevelClaim(alice, ClaimBounds.of2d("world", 0, 0, 20, 20, 0, 319),
                false, true, alice).claim();
        Claim aSub = claims.createSubdivision(a1.id(), ClaimBounds.of3d("world", 2, 60, 2, 10, 70, 10), alice).claim();
        Claim a2 = claims.createTopLevelClaim(alice, ClaimBounds.of2d("world", 30, 0, 40, 10, 0, 319),
                false, true, alice).claim();
        Claim b1 = claims.createTopLevelClaim(bob, ClaimBounds.of2d("world", 60, 0, 70, 10, 0, 319),
                false, true, bob).claim();
        Claim admin1 = claims.createTopLevelClaim(null, ClaimBounds.of2d("world", 90, 0, 100, 10, 0, 319),
                true, true, alice).claim();
        Claim admin2 = claims.createTopLevelClaim(null, ClaimBounds.of2d("world", 120, 0, 130, 10, 0, 319),
                true, true, alice).claim();

        assertTrue(guard.isSameClaimOwner(a1, null));
        assertFalse(guard.isSameClaimOwner(null, a1));
        assertTrue(guard.isSameClaimOwner(a1, aSub));
        assertTrue(guard.isSameClaimOwner(aSub, a1));
        assertTrue(guard.isSameClaimOwner(a1, a2));
        assertFalse(guard.isSameClaimOwner(a1, b1));
        assertTrue(guard.isSameClaimOwner(admin1, admin1));
        assertFalse(guard.isSameClaimOwner(admin1, admin2));
    }

    @Test
    void resolveAttacker() {
        World world = fakeWorld("world");
        Player player = fakePlayer(UUID.randomUUID(), new Location(world, 0, 64, 0), false);

        Projectile projectile = (Projectile) Proxy.newProxyInstance(
                ProtectionGuardTest.class.getClassLoader(),
                new Class<?>[]{Projectile.class},
                (proxy, method, args) -> "getShooter".equals(method.getName()) ? player : null
        );
        TNTPrimed tnt = (TNTPrimed) Proxy.newProxyInstance(
                ProtectionGuardTest.class.getClassLoader(),
                new Class<?>[]{TNTPrimed.class},
                (proxy, method, args) -> "getSource".equals(method.getName()) ? projectile : null
        );
        AreaEffectCloud cloud = (AreaEffectCloud) Proxy.newProxyInstance(
                ProtectionGuardTest.class.getClassLoader(),
                new Class<?>[]{AreaEffectCloud.class},
                (proxy, method, args) -> "getSource".equals(method.getName()) ? player : null
        );
        Tameable wolf = (Tameable) Proxy.newProxyInstance(
                ProtectionGuardTest.class.getClassLoader(),
                new Class<?>[]{Tameable.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isTamed" -> true;
                    case "getOwner" -> player;
                    default -> null;
                }
        );

        assertSame(player, ProtectionGuard.resolvePlayerAttacker(player));
        assertSame(player, ProtectionGuard.resolvePlayerAttacker(projectile));
        assertSame(player, ProtectionGuard.resolvePlayerAttacker(tnt));
        assertSame(player, ProtectionGuard.resolvePlayerAttacker(cloud));
        assertSame(player, ProtectionGuard.resolvePlayerAttacker(wolf));
        assertNull(ProtectionGuard.resolvePlayerAttacker(null));
    }
}
