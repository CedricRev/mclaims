package me.cedricrev.mclaims.importer.gp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimFlags;
import me.cedricrev.mclaims.model.PlayerClaimData;
import org.bukkit.configuration.file.YamlConfiguration;

public final class GpFlatfileParser {

    private static final DateTimeFormatter GP_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd.HH.mm.ss");
    private static final int DEFAULT_MAX_Y = 319;

    public record ParsedData(
            List<Claim> claims,
            List<PlayerClaimData> players,
            long nextClaimId,
            int subdivisions,
            int adminClaims,
            List<String> warnings
    ) {
    }

    private record Corner(String world, int x, int y, int z) {
    }

    public ParsedData parse(Path gpDataDir) {
        List<String> warnings = new ArrayList<>();
        List<Claim> claims = new ArrayList<>();
        List<PlayerClaimData> players = new ArrayList<>();

        Path claimDir = gpDataDir.resolve("ClaimData");
        Path playerDir = gpDataDir.resolve("PlayerData");

        long nextClaimId = readNextClaimId(claimDir.resolve("_nextClaimID"), warnings);
        long maxId = -1L;
        int subdivisions = 0;
        int adminClaims = 0;

        if (Files.isDirectory(claimDir)) {
            List<Path> files = listRegularFiles(claimDir, warnings);
            files.sort(Comparator.comparing(p -> p.getFileName().toString()));
            long now = System.currentTimeMillis();
            for (Path file : files) {
                String fileName = file.getFileName().toString();
                if (!fileName.endsWith(".yml")) {
                    continue;
                }
                String base = fileName.substring(0, fileName.length() - 4);
                long id;
                try {
                    id = Long.parseLong(base);
                } catch (NumberFormatException e) {
                    continue;
                }
                Claim parsed = parseClaimFile(file, id, now, warnings);
                if (parsed == null) {
                    continue;
                }
                claims.add(parsed);
                if (id > maxId) {
                    maxId = id;
                }
                if (parsed.isSubdivision()) {
                    subdivisions++;
                }
                if (parsed.isAdminClaim()) {
                    adminClaims++;
                }
            }
        } else {
            warnings.add("ClaimData directory not found at " + claimDir);
        }

        if (Files.isDirectory(playerDir)) {
            List<Path> files = listRegularFiles(playerDir, warnings);
            files.sort(Comparator.comparing(p -> p.getFileName().toString()));
            long now = System.currentTimeMillis();
            for (Path file : files) {
                PlayerClaimData data = parsePlayerFile(file, now, warnings);
                if (data != null) {
                    players.add(data);
                }
            }
        } else {
            warnings.add("PlayerData directory not found at " + playerDir);
        }

        long resolvedNext = Math.max(nextClaimId, maxId + 1L);
        return new ParsedData(
                List.copyOf(claims),
                List.copyOf(players),
                resolvedNext,
                subdivisions,
                adminClaims,
                List.copyOf(warnings)
        );
    }

    private Claim parseClaimFile(Path file, long id, long now, List<String> warnings) {
        YamlConfiguration yaml;
        try {
            yaml = YamlConfiguration.loadConfiguration(Files.newBufferedReader(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            warnings.add("Could not read claim " + id + ": " + e.getMessage());
            return null;
        }

        Corner lesser = parseCorner(yaml.getString("Lesser Boundary Corner"));
        Corner greater = parseCorner(yaml.getString("Greater Boundary Corner"));
        if (lesser == null || greater == null) {
            warnings.add("Skipping claim " + id + ": invalid boundary corners.");
            return null;
        }
        if (!lesser.world().equals(greater.world())) {
            warnings.add("Skipping claim " + id + ": mismatched corner worlds.");
            return null;
        }

        long rawParent = yaml.getLong("Parent Claim ID", -1L);
        Long parentId = rawParent < 0 ? null : rawParent;

        String rawOwner = yaml.getString("Owner", "");
        UUID ownerId = null;
        if (rawOwner != null && !rawOwner.isBlank()) {
            try {
                ownerId = UUID.fromString(rawOwner.trim());
            } catch (IllegalArgumentException e) {
                warnings.add("Claim " + id + " has non-UUID owner '" + rawOwner + "'; treating as admin claim.");
            }
        }

        boolean is3d = yaml.getBoolean("3D", yaml.getBoolean("is3d", false));
        int minY = Math.min(lesser.y(), greater.y());
        int maxY;
        if (is3d) {
            maxY = Math.max(lesser.y(), greater.y());
        } else {
            int rawMax = Math.max(lesser.y(), greater.y());
            maxY = rawMax <= minY || rawMax <= 0 ? DEFAULT_MAX_Y : rawMax;
        }

        ClaimBounds bounds = is3d
                ? ClaimBounds.of3d(lesser.world(), lesser.x(), minY, lesser.z(), greater.x(), maxY, greater.z())
                : ClaimBounds.of2d(lesser.world(), lesser.x(), lesser.z(), greater.x(), greater.z(), minY, maxY);

        Map<String, TrustLevel> trust = new LinkedHashMap<>();
        addTrustList(trust, yaml.getStringList("Accessors"), TrustLevel.ACCESS);
        addTrustList(trust, yaml.getStringList("Containers"), TrustLevel.CONTAINER);
        addTrustList(trust, yaml.getStringList("Builders"), TrustLevel.BUILD);
        addTrustList(trust, yaml.getStringList("Managers"), TrustLevel.MANAGE);

        boolean inheritNothing = yaml.getBoolean("inheritNothing",
                yaml.getBoolean("Inherit Nothing", false));
        String customName = yaml.getString("Name", null);

        return new Claim(
                id,
                parentId,
                bounds,
                ownerId,
                customName,
                null,
                inheritNothing,
                ClaimFlags.DEFAULT,
                trust,
                now,
                now
        );
    }

    private PlayerClaimData parsePlayerFile(Path file, long fallbackNow, List<String> warnings) {
        String name = file.getFileName().toString();
        boolean isYaml = name.endsWith(".yml");
        String rawUuid = isYaml ? name.substring(0, name.length() - 4) : name;
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException e) {
            return null;
        }

        if (isYaml) {
            try {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                        Files.newBufferedReader(file, StandardCharsets.UTF_8));
                int accrued = Math.max(0, yaml.getInt("AccruedClaimBlocks", yaml.getInt("accruedBlocks", 0)));
                int bonus = yaml.getInt("BonusClaimBlocks", yaml.getInt("bonusBlocks", 0));
                long lastSeen = parseDateOrMillis(yaml.getString("LastLogin", ""), fallbackNow);
                return new PlayerClaimData(uuid, accrued, bonus, true, lastSeen, Map.of());
            } catch (IOException e) {
                warnings.add("Could not read player YAML " + name + ": " + e.getMessage());
                return null;
            }
        }

        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty()) {
                return null;
            }
            long lastSeen = parseDateOrMillis(lines.get(0), fallbackNow);
            int accrued = lines.size() > 1 ? parseIntSafe(lines.get(1), 0) : 0;
            int bonus = lines.size() > 2 ? parseIntSafe(lines.get(2), 0) : 0;
            return new PlayerClaimData(uuid, Math.max(0, accrued), bonus, true, lastSeen, Map.of());
        } catch (IOException e) {
            warnings.add("Could not read player file " + name + ": " + e.getMessage());
            return null;
        }
    }

    private long readNextClaimId(Path file, List<String> warnings) {
        if (!Files.isRegularFile(file)) {
            return 0L;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) {
                return 0L;
            }
            return Long.parseLong(raw.split("\\R")[0].trim());
        } catch (IOException | NumberFormatException e) {
            warnings.add("Could not read _nextClaimID: " + e.getMessage());
            return 0L;
        }
    }

    private static List<Path> listRegularFiles(Path dir, List<String> warnings) {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile).forEach(out::add);
        } catch (IOException e) {
            warnings.add("Could not list " + dir + ": " + e.getMessage());
        }
        return out;
    }

    private static Corner parseCorner(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] parts = raw.trim().split(";");
        if (parts.length < 4) {
            return null;
        }
        try {
            String world = parts[0].trim();
            int x = Integer.parseInt(parts[1].trim());
            int y = Integer.parseInt(parts[2].trim());
            int z = Integer.parseInt(parts[3].trim());
            return world.isEmpty() ? null : new Corner(world, x, y, z);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void addTrustList(Map<String, TrustLevel> target, List<String> entries, TrustLevel level) {
        if (entries == null) {
            return;
        }
        for (String raw : entries) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String clean = raw.trim().toLowerCase(Locale.ROOT);
            if (clean.equals("[public]") || clean.equals("public")) {
                clean = Claim.PUBLIC_TARGET;
            }
            TrustLevel existing = target.getOrDefault(clean, TrustLevel.NONE);
            target.put(clean, existing.higher(level));
        }
    }

    private static long parseDateOrMillis(String raw, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String trimmed = raw.trim();
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException ignored) {
        }
        try {
            LocalDateTime dt = LocalDateTime.parse(trimmed, GP_DATE);
            return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    private static int parseIntSafe(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
