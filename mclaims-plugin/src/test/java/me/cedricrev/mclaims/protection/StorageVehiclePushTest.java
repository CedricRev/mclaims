package me.cedricrev.mclaims.protection;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.junit.jupiter.api.Test;

final class StorageVehiclePushTest {

    private static World fakeWorld() {
        return (World) Proxy.newProxyInstance(
                StorageVehiclePushTest.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "world";
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> null;
                }
        );
    }

    private static Player fakePlayer(UUID uuid) {
        return (Player) Proxy.newProxyInstance(
                StorageVehiclePushTest.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hasPermission" -> false;
                    case "getPassengers" -> List.of();
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> uuid.hashCode();
                    default -> null;
                }
        );
    }

    private static StorageMinecart fakeChestMinecart(Location location) {
        return (StorageMinecart) Proxy.newProxyInstance(
                StorageVehiclePushTest.class.getClassLoader(),
                new Class<?>[]{StorageMinecart.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getLocation" -> location;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> null;
                }
        );
    }

    @Test
    void strangerCannotPushChestMinecartOutOfClaim() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                StorageVehiclePushTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        Settings settings = Settings.load(yaml);
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        ProtectionGuard guard = new ProtectionGuard(claims, new BypassRegistry(), () -> settings, null, null);
        EntityProtectionListener listener = new EntityProtectionListener(guard);

        UUID ownerId = UUID.randomUUID();
        UUID friendId = UUID.randomUUID();
        Claim claim = claims.createTopLevelClaim(ownerId, ClaimBounds.of2d("world", 0, 0, 10, 10, 0, 319),
                false, true, ownerId).claim();
        claims.setTrust(claim.id(), friendId.toString(), TrustLevel.CONTAINER, ownerId);
        StorageMinecart cart = fakeChestMinecart(new Location(fakeWorld(), 5, 64, 5));

        VehicleEntityCollisionEvent byStranger = new VehicleEntityCollisionEvent(cart, fakePlayer(UUID.randomUUID()));
        listener.onStorageVehiclePush(byStranger);
        assertTrue(byStranger.isCancelled());

        VehicleEntityCollisionEvent byFriend = new VehicleEntityCollisionEvent(cart, fakePlayer(friendId));
        listener.onStorageVehiclePush(byFriend);
        assertFalse(byFriend.isCancelled());
    }
}
