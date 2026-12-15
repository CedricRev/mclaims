package me.cedricrev.mclaims.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Logger;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimSpawn;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mseries.core.storage.Storage;
import me.cedricrev.mseries.core.storage.StorageSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SqlitePersistenceTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripPersistence() throws Exception {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                SqlitePersistenceTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        Settings settings = Settings.load(yaml);

        Storage storage = openTestStorage(this.tempDir, settings.storage());
        try {
            ClaimStore claimStore = new ClaimStore(storage);
            PlayerStore playerStore = new PlayerStore(storage);
            ClaimService writer = new ClaimService(() -> settings, claimStore, playerStore, null);
            writer.loadAll().join();

            UUID owner = UUID.randomUUID();
            UUID friend = UUID.randomUUID();
            writer.adjustBonusBlocks(owner, 2500);
            writer.setGlobalTrust(owner, friend.toString(), TrustLevel.ACCESS);
            writer.setVisualEnabled(owner, false);

            Claim root = writer.createTopLevelClaim(owner, ClaimBounds.of2d("world", 10, 20, 30, 40, -10, 319),
                    false, true, owner).claim();
            writer.setName(root.id(), "Main Base");
            writer.setSpawn(root.id(), new ClaimSpawn(20.5, 65.0, 30.5, 90.0f, 0.0f));
            writer.setFlag(root.id(), ClaimFlag.EXPLOSIONS, true);
            writer.setGreeting(root.id(), "Welcome home");
            writer.setTrust(root.id(), friend.toString(), TrustLevel.BUILD, owner);

            Claim sub = writer.createSubdivision(root.id(), ClaimBounds.of3d("world", 12, 50, 22, 20, 58, 30),
                    owner).claim();
            writer.setInheritNothing(sub.id(), true);
            writer.setTrust(sub.id(), Claim.PUBLIC_TARGET, TrustLevel.CONTAINER, owner);

            storage.query(conn -> 1).join();

            ClaimService reader = new ClaimService(() -> settings, claimStore, playerStore, null);
            reader.loadAll().join();

            Claim loadedRoot = reader.claimById(root.id()).orElseThrow();
            assertEquals("Main Base", loadedRoot.name());
            assertEquals(20.5, loadedRoot.spawn().x());
            assertTrue(loadedRoot.flags().get(ClaimFlag.EXPLOSIONS));
            assertEquals("Welcome home", loadedRoot.flags().greeting());
            assertEquals(TrustLevel.BUILD, reader.effectiveTrust(friend, loadedRoot));

            Claim loadedSub = reader.claimById(sub.id()).orElseThrow();
            assertEquals(root.id(), loadedSub.parentId());
            assertTrue(loadedSub.bounds().is3d());
            assertTrue(loadedSub.inheritNothing());
            assertEquals(TrustLevel.CONTAINER, loadedSub.directTrustFor(Claim.PUBLIC_TARGET));

            assertEquals(2500, reader.bonusBlocks(owner));
            assertEquals(false, reader.playerData(owner).visualEnabled());
            assertEquals(TrustLevel.ACCESS, reader.playerData(owner).globalTrustFor(friend));
            assertEquals(2L, reader.peekNextClaimId());
        } finally {
            storage.close();
        }
    }

    private static Storage openTestStorage(Path dir, StorageSettings settings) throws Exception {
        Class<?> migrationClass = Class.forName("me.cedricrev.mseries.core.storage.Migration");
        Constructor<?> ctor = migrationClass.getDeclaredConstructor(int.class, String.class, String.class);
        ctor.setAccessible(true);

        Method open = Storage.class.getDeclaredMethod("open", String.class, java.io.File.class, Logger.class,
                StorageSettings.class, List.class, Function.class);
        open.setAccessible(true);

        Function<String, List<?>> loader = dialect -> {
            String path = "/db/migration/" + dialect + "/V1__init.sql";
            try (InputStream in = SqlitePersistenceTest.class.getResourceAsStream(path)) {
                String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                return List.of(ctor.newInstance(1, "init", sql));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };
        return (Storage) open.invoke(null, "MClaimsTest", dir.toFile(), Logger.getLogger("MClaimsTest"),
                settings, List.of(Tables.ordered()), loader);
    }
}
