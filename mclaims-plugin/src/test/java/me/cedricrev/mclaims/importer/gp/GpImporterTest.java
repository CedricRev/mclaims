package me.cedricrev.mclaims.importer.gp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Logger;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.importer.ClaimImporter;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.storage.ClaimStore;
import me.cedricrev.mclaims.storage.PlayerStore;
import me.cedricrev.mclaims.storage.Tables;
import me.cedricrev.mseries.core.storage.Storage;
import me.cedricrev.mseries.core.storage.StorageSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class GpImporterTest {

    @TempDir
    Path tempDir;

    private static Settings loadSettings() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                GpImporterTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return Settings.load(yaml);
    }

    private Path createGpFixture(UUID owner, UUID friend, UUID manager) throws Exception {
        Path gpDir = this.tempDir.resolve("GriefPreventionData");
        Path claimDir = gpDir.resolve("ClaimData");
        Path playerDir = gpDir.resolve("PlayerData");
        Files.createDirectories(claimDir);
        Files.createDirectories(playerDir);

        Files.writeString(claimDir.resolve("_nextClaimID"), "665\n", StandardCharsets.UTF_8);
        Files.writeString(claimDir.resolve("_schemaVersion"), "3\n", StandardCharsets.UTF_8);

        Files.writeString(claimDir.resolve("0.yml"),
                "Lesser Boundary Corner: world;-120;55;340\n"
                        + "Greater Boundary Corner: world;-100;0;360\n"
                        + "Owner: " + owner + "\n"
                        + "Builders:\n"
                        + "- " + friend + "\n"
                        + "Containers:\n"
                        + "- " + friend + "\n"
                        + "Accessors:\n"
                        + "- public\n"
                        + "Managers:\n"
                        + "- " + manager + "\n"
                        + "Parent Claim ID: -1\n"
                        + "inheritNothing: false\n",
                StandardCharsets.UTF_8);

        Files.writeString(claimDir.resolve("12.yml"),
                "Lesser Boundary Corner: world;-115;58;345\n"
                        + "Greater Boundary Corner: world;-105;0;355\n"
                        + "Owner: ''\n"
                        + "Builders: []\n"
                        + "Containers:\n"
                        + "- '[public]'\n"
                        + "Accessors: []\n"
                        + "Managers: []\n"
                        + "Parent Claim ID: 0\n"
                        + "inheritNothing: true\n",
                StandardCharsets.UTF_8);

        Files.writeString(claimDir.resolve("42.yml"),
                "Lesser Boundary Corner: world;10;60;10\n"
                        + "Greater Boundary Corner: world;30;319;30\n"
                        + "Owner: ''\n"
                        + "Builders: []\n"
                        + "Containers: []\n"
                        + "Accessors: []\n"
                        + "Managers: []\n"
                        + "Parent Claim ID: -1\n"
                        + "inheritNothing: false\n",
                StandardCharsets.UTF_8);

        Files.writeString(claimDir.resolve("99.yml"),
                "Lesser Boundary Corner: world;50;60;50\n"
                        + "Greater Boundary Corner: world;60;319;60\n"
                        + "Owner: ''\n"
                        + "Parent Claim ID: 999\n"
                        + "inheritNothing: false\n",
                StandardCharsets.UTF_8);

        Files.writeString(playerDir.resolve(owner.toString()),
                "2026.12.10.14.30.00\n"
                        + "4200\n"
                        + "1500\n",
                StandardCharsets.UTF_8);

        return gpDir;
    }

    @Test
    void parseAndDryRun() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        UUID manager = UUID.randomUUID();
        Path gpDir = createGpFixture(owner, friend, manager);

        Settings settings = loadSettings();
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        GpImporter importer = new GpImporter(claims, null);

        ClaimImporter.ImportReport report = importer.run(new ClaimImporter.ImportOptions(gpDir, true, false));
        assertFalse(report.aborted());
        assertTrue(report.dryRun());
        assertEquals(4, report.claimsParsed());
        assertEquals(2, report.subdivisionsParsed());
        assertEquals(1, report.playersParsed());
        assertEquals(0, report.claimsImported());
        assertEquals(665L, report.nextClaimId());
        assertEquals(1, report.warnings().size());
        assertTrue(claims.allClaims().isEmpty());
    }

    @Test
    void claimsInWorldsThatAreGoneAreNotImported() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        UUID manager = UUID.randomUUID();
        Path gpDir = createGpFixture(owner, friend, manager);
        Files.writeString(gpDir.resolve("ClaimData").resolve("7.yml"),
                "Lesser Boundary Corner: old_resource;0;60;0\n"
                        + "Greater Boundary Corner: old_resource;99;60;99\n"
                        + "Owner: " + owner + "\n"
                        + "Builders: []\n"
                        + "Containers: []\n"
                        + "Accessors: []\n"
                        + "Managers: []\n"
                        + "Parent Claim ID: -1\n"
                        + "inheritNothing: false\n",
                StandardCharsets.UTF_8);

        Settings settings = loadSettings();
        ClaimService claims = new ClaimService(() -> settings, null, null, null);
        GpImporter importer = new GpImporter(claims, null, world -> world.equals("world"));

        ClaimImporter.ImportReport report = importer.run(new ClaimImporter.ImportOptions(gpDir, false, false));
        assertFalse(report.aborted());
        assertEquals(3, report.claimsImported());
        assertTrue(claims.claimById(7L).isEmpty());
        assertEquals(claims.claimById(0L).orElseThrow().bounds().area(), claims.usedBlocks(owner));
    }

    @Test
    void liveImportAndReload() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        UUID manager = UUID.randomUUID();
        Path gpDir = createGpFixture(owner, friend, manager);

        Settings settings = loadSettings();
        Path dbDir = this.tempDir.resolve("db");
        Files.createDirectories(dbDir);
        Storage storage = openTestStorage(dbDir, settings.storage());
        try {
            ClaimStore claimStore = new ClaimStore(storage);
            PlayerStore playerStore = new PlayerStore(storage);
            ClaimService writer = new ClaimService(() -> settings, claimStore, playerStore, null);
            writer.loadAll().join();

            GpImporter importer = new GpImporter(writer, null);
            ClaimImporter.ImportReport report = importer.run(new ClaimImporter.ImportOptions(gpDir, false, false));
            assertFalse(report.aborted());
            assertEquals(3, report.claimsImported());
            assertEquals(1, report.playersImported());
            assertEquals(665L, report.nextClaimId());
            assertEquals(665L, writer.peekNextClaimId());

            ClaimImporter.ImportReport blocked = importer.run(new ClaimImporter.ImportOptions(gpDir, false, false));
            assertTrue(blocked.aborted());

            ClaimImporter.ImportReport forced = importer.run(new ClaimImporter.ImportOptions(gpDir, false, true));
            assertFalse(forced.aborted());
            assertEquals(3, forced.claimsImported());

            Claim createdAfter = writer.createTopLevelClaim(owner,
                    ClaimBounds.of2d("world", 200, 200, 215, 215, 0, 319), false, true, owner).claim();
            assertEquals(665L, createdAfter.id());
            storage.query(conn -> 1).join();

            ClaimService reader = new ClaimService(() -> settings, claimStore, playerStore, null);
            reader.loadAll().join();

            Claim c0 = reader.claimById(0L).orElseThrow();
            assertEquals(owner, c0.ownerId());
            assertNull(c0.parentId());
            assertEquals(TrustLevel.BUILD, c0.directTrustFor(friend));
            assertEquals(TrustLevel.MANAGE, c0.directTrustFor(manager));
            assertEquals(TrustLevel.ACCESS, c0.directTrustFor(Claim.PUBLIC_TARGET));

            Claim c12 = reader.claimById(12L).orElseThrow();
            assertEquals(0L, c12.parentId());
            assertEquals(owner, c12.ownerId());
            assertFalse(c12.isAdminClaim());
            assertTrue(c12.inheritNothing());
            assertEquals(TrustLevel.CONTAINER, c12.directTrustFor(Claim.PUBLIC_TARGET));
            assertEquals(TrustLevel.CONTAINER, reader.effectiveTrust(friend, c12));

            Claim c42 = reader.claimById(42L).orElseThrow();
            assertTrue(c42.isAdminClaim());

            assertEquals(4200, reader.accruedBlocks(owner));
            assertEquals(1500, reader.bonusBlocks(owner));
            assertEquals(666L, reader.peekNextClaimId());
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
            try (InputStream in = GpImporterTest.class.getResourceAsStream(path)) {
                String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                return List.of(ctor.newInstance(1, "init", sql));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };
        return (Storage) open.invoke(null, "MClaimsGpTest", dir.toFile(), Logger.getLogger("MClaimsGpTest"),
                settings, List.of(Tables.ordered()), loader);
    }
}
