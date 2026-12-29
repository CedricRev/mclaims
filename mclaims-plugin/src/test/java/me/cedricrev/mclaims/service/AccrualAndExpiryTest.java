package me.cedricrev.mclaims.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

final class AccrualAndExpiryTest {

    private static Settings loadSettings(int accruedPerHour, int maxDefault, int afkMinutes, int afkPercent,
                                         int inactiveDays, int exemptTotal, int exemptBonus) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                AccrualAndExpiryTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("blocks.accrued-per-hour", accruedPerHour);
        yaml.set("blocks.max-accrued-default", maxDefault);
        yaml.set("blocks.afk-idle-minutes", afkMinutes);
        yaml.set("blocks.afk-accrual-percent", afkPercent);
        yaml.set("expiration.inactive-days", inactiveDays);
        yaml.set("expiration.chest-claim-days", 0);
        yaml.set("expiration.unused-claim-days", 0);
        yaml.set("expiration.exempt-total-blocks", exemptTotal);
        yaml.set("expiration.exempt-bonus-blocks", exemptBonus);
        return Settings.load(yaml);
    }

    private static Player fakePlayer(UUID uuid, Set<String> permissions) {
        return (Player) Proxy.newProxyInstance(
                AccrualAndExpiryTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hasPermission" -> args != null && args.length > 0 && permissions.contains(args[0]);
                    default -> null;
                }
        );
    }

    @Test
    void accrualAndTiers() {
        Settings settings = loadSettings(120, 505, 0, 0, 0, 10000, 5000);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        AccrualService accrual = new AccrualService(null, claims, () -> settings);

        UUID standardId = UUID.randomUUID();
        UUID vipId = UUID.randomUUID();
        Player standard = fakePlayer(standardId, Set.of());
        Player vip = fakePlayer(vipId, Set.of("mclaims.max-blocks.tier1"));

        long now = 1_000_000L;
        assertEquals(2, accrual.accrueOneMinute(standard, settings.blocks(), now));
        assertEquals(2, accrual.accrueOneMinute(standard, settings.blocks(), now + 60_000L));
        assertEquals(1, accrual.accrueOneMinute(standard, settings.blocks(), now + 120_000L));
        assertEquals(0, accrual.accrueOneMinute(standard, settings.blocks(), now + 180_000L));
        assertEquals(505, claims.accruedBlocks(standardId));

        claims.setAccruedBlocks(vipId, 119_999);
        assertEquals(1, accrual.accrueOneMinute(vip, settings.blocks(), now));
        assertEquals(120_000, claims.accruedBlocks(vipId));
    }

    @Test
    void afkAccrualThreshold() {
        Settings settings = loadSettings(120, 80000, 5, 0, 0, 10000, 5000);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        AccrualService accrual = new AccrualService(null, claims, () -> settings);

        UUID id = UUID.randomUUID();
        Player player = fakePlayer(id, Set.of());
        long start = 10_000_000L;
        accrual.recordActivity(id, start);

        assertFalse(accrual.isAfk(id, settings.blocks(), start + 2 * 60_000L));
        assertEquals(2, accrual.accrueOneMinute(player, settings.blocks(), start + 2 * 60_000L));

        assertTrue(accrual.isAfk(id, settings.blocks(), start + 6 * 60_000L));
        assertEquals(0, accrual.accrueOneMinute(player, settings.blocks(), start + 6 * 60_000L));
    }

    @Test
    void expiryAndExemptions() {
        Settings settings = loadSettings(100, 80000, 0, 0, 30, 10000, 5000);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        ExpiryService expiry = new ExpiryService(null, claims, () -> settings, null);

        UUID inactiveId = UUID.randomUUID();
        UUID exemptId = UUID.randomUUID();
        UUID activeId = UUID.randomUUID();

        Claim inactiveClaim = claims.createTopLevelClaim(inactiveId,
                ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319), false, true, inactiveId).claim();
        Claim exemptClaim = claims.createTopLevelClaim(exemptId,
                ClaimBounds.of2d("world", 30, 0, 40, 10, 0, 319), false, true, exemptId).claim();
        Claim activeClaim = claims.createTopLevelClaim(activeId,
                ClaimBounds.of2d("world", 60, 0, 70, 10, 0, 319), false, true, activeId).claim();
        Claim adminClaim = claims.createTopLevelClaim(null,
                ClaimBounds.of2d("world", 90, 0, 100, 10, 0, 319), true, false, activeId).claim();

        claims.adjustBonusBlocks(exemptId, 6000);

        long now = System.currentTimeMillis();
        long oldSeen = now - 35L * 86_400_000L;
        claims.playerData(inactiveId).setLastSeen(oldSeen);
        claims.playerData(exemptId).setLastSeen(oldSeen);
        claims.playerData(activeId).setLastSeen(now - 5L * 86_400_000L);

        int removed = expiry.sweep(now);
        assertEquals(1, removed);
        assertTrue(claims.claimById(inactiveClaim.id()).isEmpty());
        assertTrue(claims.claimById(exemptClaim.id()).isPresent());
        assertTrue(claims.claimById(activeClaim.id()).isPresent());
        assertTrue(claims.claimById(adminClaim.id()).isPresent());
    }

    @Test
    void smallClaimOfOwnerWithOtherClaimsIsNotTreatedAsChestClaim() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                AccrualAndExpiryTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("expiration.chest-claim-days", 30);
        yaml.set("claims.min-area", 1);
        yaml.set("expiration.inactive-days", 0);
        yaml.set("expiration.unused-claim-days", 0);
        Settings settings = Settings.load(yaml);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        ExpiryService expiry = new ExpiryService(null, claims, () -> settings, null);

        UUID baseOwner = UUID.randomUUID();
        UUID newcomer = UUID.randomUUID();
        Claim chestClaim = claims.createTopLevelClaim(baseOwner,
                ClaimBounds.of2d("world", 0, 0, 8, 8, 0, 319), false, false, baseOwner).claim();
        Claim baseClaim = claims.createTopLevelClaim(baseOwner,
                ClaimBounds.of2d("world", 100, 100, 140, 140, 0, 319), false, false, baseOwner).claim();
        Claim newcomerClaim = claims.createTopLevelClaim(newcomer,
                ClaimBounds.of2d("world", 300, 300, 308, 308, 0, 319), false, false, newcomer).claim();

        long now = System.currentTimeMillis();
        claims.playerData(baseOwner).setLastSeen(now - 40L * 86_400_000L);
        claims.playerData(newcomer).setLastSeen(now - 40L * 86_400_000L);

        assertEquals(1, expiry.sweep(now));
        assertTrue(claims.claimById(chestClaim.id()).isPresent());
        assertTrue(claims.claimById(baseClaim.id()).isPresent());
        assertTrue(claims.claimById(newcomerClaim.id()).isEmpty());
    }

    @Test
    void handMadeMinimumSizeClaimIsNotTreatedAsChestClaim() {
        Settings settings = Settings.load(YamlConfiguration.loadConfiguration(new InputStreamReader(
                AccrualAndExpiryTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        ExpiryService expiry = new ExpiryService(null, claims, () -> settings, null);
        UUID owner = UUID.randomUUID();
        Claim claim = claims.createTopLevelClaim(owner,
                ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319), false, false, owner).claim();

        long now = System.currentTimeMillis();
        claims.playerData(owner).setLastSeen(now - 40L * 86_400_000L);

        assertEquals(0, expiry.sweep(now));
        assertTrue(claims.claimById(claim.id()).isPresent());
    }
}
