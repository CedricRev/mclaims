package me.cedricrev.mclaims.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

final class TrustChangeGuardTest {

    private static Settings loadSettings() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                TrustChangeGuardTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return Settings.load(yaml);
    }

    private static Player fakePlayer(UUID uuid) {
        return (Player) Proxy.newProxyInstance(
                TrustChangeGuardTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hasPermission" -> false;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> uuid.hashCode();
                    default -> null;
                }
        );
    }

    @Test
    void subdivisionManagerCannotTrustInParent() {
        Settings settings = loadSettings();
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID owner = UUID.randomUUID();
        UUID stallManager = UUID.randomUUID();
        service.adjustBonusBlocks(owner, 5000);

        Claim root = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 0, 0, 40, 40, -64, 319),
                false, true, owner).claim();
        Claim stall = service.createSubdivision(root.id(), ClaimBounds.of2d("world", 5, 5, 10, 10, -64, 319),
                owner).claim();
        service.setTrust(stall.id(), stallManager.toString(), TrustLevel.MANAGE, owner);

        Player manager = fakePlayer(stallManager);
        assertTrue(service.canChangeTrust(manager, stall, UUID.randomUUID().toString(), TrustLevel.BUILD));
        assertFalse(service.canChangeTrust(manager, root, stallManager.toString(), TrustLevel.BUILD));
    }

    @Test
    void parentManagerCannotTrustInRestrictedSubdivision() {
        Settings settings = loadSettings();
        ClaimService service = new ClaimService(() -> settings, null, null, null);
        UUID owner = UUID.randomUUID();
        UUID parentManager = UUID.randomUUID();
        service.adjustBonusBlocks(owner, 5000);

        Claim root = service.createTopLevelClaim(owner, ClaimBounds.of2d("world", 0, 0, 40, 40, -64, 319),
                false, true, owner).claim();
        service.setTrust(root.id(), parentManager.toString(), TrustLevel.MANAGE, owner);
        Claim vault = service.createSubdivision(root.id(), ClaimBounds.of3d("world", 5, 40, 5, 10, 50, 10),
                owner).claim();
        service.setInheritNothing(vault.id(), true);

        Player manager = fakePlayer(parentManager);
        assertFalse(service.canChangeTrust(manager, vault, parentManager.toString(), TrustLevel.BUILD));
    }
}
