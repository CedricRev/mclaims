package me.cedricrev.mclaims.hook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.StandingTracker;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

final class PlaceholderAndCommandRulesTest {

    private static Settings loadSettings(boolean standingEnabled, boolean shortAliases,
                                         boolean legacyAliases, List<String> disabled) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                PlaceholderAndCommandRulesTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("integrations.placeholderapi.standing-placeholders", standingEnabled);
        yaml.set("commands.short-aliases.enabled", shortAliases);
        yaml.set("commands.legacy-gp-aliases.enabled", legacyAliases);
        yaml.set("commands.disabled-aliases", disabled);
        return Settings.load(yaml);
    }

    private static World fakeWorld(String name) {
        return (World) Proxy.newProxyInstance(
                PlaceholderAndCommandRulesTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> "getName".equals(method.getName()) ? name : null
        );
    }

    private static Player fakePlayer(UUID uuid, Location location) {
        return (Player) Proxy.newProxyInstance(
                PlaceholderAndCommandRulesTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "isOnline" -> true;
                    case "getPlayer" -> proxy;
                    case "getLocation" -> location;
                    case "hasPermission" -> false;
                    default -> null;
                }
        );
    }

    @Test
    void standingPlaceholders() {
        Settings settings = loadSettings(true, true, true, List.of());
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        StandingTracker standing = new StandingTracker(claims);
        UUID ownerId = UUID.randomUUID();
        UUID guestId = UUID.randomUUID();
        PlaceholderHook hook = new PlaceholderHook(null, claims, standing, () -> settings,
                id -> id.equals(ownerId) ? "Luna" : "Guest");

        claims.adjustBonusBlocks(ownerId, 2000);
        Claim root = claims.createTopLevelClaim(ownerId,
                ClaimBounds.of2d("world", 0, 0, 20, 20, 0, 319), false, true, ownerId).claim();
        claims.setName(root.id(), "Main Base");
        Claim sub = claims.createSubdivision(root.id(),
                ClaimBounds.of3d("world", 2, 60, 2, 10, 70, 10), ownerId).claim();
        claims.setTrust(sub.id(), guestId.toString(), TrustLevel.CONTAINER, ownerId);
        claims.setFlag(sub.id(), ClaimFlag.PVP, true);

        World world = fakeWorld("world");
        Player ownerInWild = fakePlayer(ownerId, new Location(world, 200, 64, 200));
        assertEquals("false", hook.resolveMClaims(ownerInWild, "in_claim"));
        assertEquals("wilderness", hook.resolveMClaims(ownerInWild, "standing_state"));
        assertEquals("1", hook.resolveMClaims(ownerInWild, "claims"));
        assertEquals("2500", hook.resolveMClaims(ownerInWild, "total_blocks"));

        Player guestInSub = fakePlayer(guestId, new Location(world, 5, 65, 5));
        assertEquals("true", hook.resolveMClaims(guestInSub, "in_claim"));
        assertEquals("trusted_subdivision", hook.resolveMClaims(guestInSub, "standing_state"));
        assertEquals("3d_subdivision", hook.resolveMClaims(guestInSub, "claim_kind"));
        assertEquals("true", hook.resolveMClaims(guestInSub, "is_subdivision"));
        assertEquals("true", hook.resolveMClaims(guestInSub, "is_3d"));
        assertEquals("1", hook.resolveMClaims(guestInSub, "subdivision_depth"));
        assertEquals("Luna", hook.resolveMClaims(guestInSub, "claim_owner"));
        assertEquals("9x9x11", hook.resolveMClaims(guestInSub, "claim_dimensions"));
        assertEquals("container", hook.resolveMClaims(guestInSub, "trust_level"));
        assertEquals("false", hook.resolveMClaims(guestInSub, "can_build"));
        assertEquals("true", hook.resolveMClaims(guestInSub, "can_container"));
        assertEquals("true", hook.resolveMClaims(guestInSub, "flag_pvp"));
    }

    @Test
    void standingPlaceholdersDisabled() {
        Settings settings = loadSettings(false, true, true, List.of());
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        StandingTracker standing = new StandingTracker(claims);
        PlaceholderHook hook = new PlaceholderHook(null, claims, standing, () -> settings, id -> "Player");

        UUID ownerId = UUID.randomUUID();
        claims.createTopLevelClaim(ownerId, ClaimBounds.of2d("world", 0, 0, 9, 9, 0, 319),
                false, true, ownerId);
        Player player = fakePlayer(ownerId, new Location(fakeWorld("world"), 5, 64, 5));

        assertEquals("1", hook.resolveMClaims(player, "claims"));
        assertEquals("400", hook.resolveMClaims(player, "remaining_blocks"));
        assertEquals("", hook.resolveMClaims(player, "in_claim"));
        assertEquals("", hook.resolveMClaims(player, "standing_state"));
    }

    @Test
    void gpCompatPlaceholders() {
        Settings settings = loadSettings(true, true, true, List.of());
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        StandingTracker standing = new StandingTracker(claims);
        UUID ownerId = UUID.randomUUID();
        PlaceholderHook hook = new PlaceholderHook(null, claims, standing, () -> settings, id -> "Cedric");

        claims.adjustBonusBlocks(ownerId, 300);
        claims.createTopLevelClaim(ownerId, ClaimBounds.of2d("world", 0, 0, 9, 9, 0, 319),
                false, true, ownerId);
        Player player = fakePlayer(ownerId, new Location(fakeWorld("world"), 5, 64, 5));

        assertEquals("1", hook.resolveGriefPrevention(player, "claims"));
        assertEquals("700", hook.resolveGriefPrevention(player, "remainingclaims"));
        assertEquals("500", hook.resolveGriefPrevention(player, "accruedclaims"));
        assertEquals("300", hook.resolveGriefPrevention(player, "bonusclaims"));
        assertEquals("800", hook.resolveGriefPrevention(player, "totalclaims"));
        assertEquals("100", hook.resolveGriefPrevention(player, "claimedblocks_total"));
        assertEquals("100", hook.resolveGriefPrevention(player, "claimedblocks_current"));
        assertEquals("Cedric", hook.resolveGriefPrevention(player, "currentclaim_ownername"));
    }

    @Test
    void commandAliasToggles() {
        Settings.CommandRules custom = loadSettings(true, true, false, List.of("claim")).commands();
        assertTrue(custom.isAliasEnabled("c", false));
        assertFalse(custom.isAliasEnabled("claim", false));
        assertFalse(custom.isAliasEnabled("trust", true));

        Settings.CommandRules legacyOn = loadSettings(true, false, true, List.of("trapped")).commands();
        assertFalse(legacyOn.isAliasEnabled("c", false));
        assertTrue(legacyOn.isAliasEnabled("trust", true));
        assertFalse(legacyOn.isAliasEnabled("trapped", true));
    }
}
