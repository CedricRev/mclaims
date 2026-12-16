package me.cedricrev.mclaims.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimFlags;
import me.cedricrev.mclaims.model.ClaimSpawn;
import me.cedricrev.mseries.core.storage.Storage;

public final class ClaimStore {

    public static final String META_NEXT_CLAIM_ID = "next_claim_id";

    private final Storage storage;

    public ClaimStore(Storage storage) {
        this.storage = storage;
    }

    public CompletableFuture<List<Claim>> loadAll() {
        return this.storage.query(connection -> {
            Map<Long, Map<String, TrustLevel>> trustByClaim = loadTrust(connection);
            List<Claim> claims = new ArrayList<>();
            String sql = "SELECT id, parent_id, world, min_x, min_y, min_z, max_x, max_y, max_z, is_3d, "
                    + "owner_uuid, name, spawn_x, spawn_y, spawn_z, spawn_yaw, spawn_pitch, "
                    + "inherit_nothing, flags_json, created_at, updated_at FROM "
                    + this.storage.table(Tables.CLAIMS) + " ORDER BY id ASC";
            try (PreparedStatement stmt = connection.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong("id");
                    long rawParent = rs.getLong("parent_id");
                    Long parentId = rs.wasNull() ? null : rawParent;
                    String world = rs.getString("world");
                    ClaimBounds bounds = new ClaimBounds(
                            world,
                            rs.getInt("min_x"),
                            rs.getInt("min_y"),
                            rs.getInt("min_z"),
                            rs.getInt("max_x"),
                            rs.getInt("max_y"),
                            rs.getInt("max_z"),
                            rs.getInt("is_3d") != 0
                    );
                    String rawOwner = rs.getString("owner_uuid");
                    UUID ownerId = (rawOwner == null || rawOwner.isBlank()) ? null : UUID.fromString(rawOwner);
                    String name = rs.getString("name");
                    ClaimSpawn spawn = readSpawn(rs);
                    boolean inheritNothing = rs.getInt("inherit_nothing") != 0;
                    ClaimFlags flags = ClaimFlags.fromJson(rs.getString("flags_json"));
                    long createdAt = rs.getLong("created_at");
                    long updatedAt = rs.getLong("updated_at");
                    Map<String, TrustLevel> trust = trustByClaim.getOrDefault(id, Map.of());
                    claims.add(new Claim(id, parentId, bounds, ownerId, name, spawn, inheritNothing, flags,
                            trust, createdAt, updatedAt));
                }
            }
            return claims;
        });
    }

    public CompletableFuture<Long> loadNextClaimId() {
        return this.storage.query(connection -> {
            String sql = "SELECT meta_value FROM " + this.storage.table(Tables.META) + " WHERE meta_key = ?";
            try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, META_NEXT_CLAIM_ID);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        try {
                            return Long.parseLong(rs.getString(1));
                        } catch (NumberFormatException ignored) {
                            return 0L;
                        }
                    }
                }
            }
            return 0L;
        });
    }

    public CompletableFuture<Void> saveNextClaimId(long nextId) {
        return this.storage.transaction(connection -> {
            upsertMeta(connection, META_NEXT_CLAIM_ID, Long.toString(nextId));
            return null;
        });
    }

    public CompletableFuture<Void> saveClaim(Claim claim) {
        ClaimBounds bounds = claim.bounds();
        ClaimSpawn spawn = claim.spawn();
        Map<String, TrustLevel> trust = claim.directTrust();
        String flagsJson = claim.flags().toJson();
        return this.storage.transaction(connection -> {
            upsertClaim(connection, claim.id(), claim.parentId(), bounds, claim.ownerId(), claim.name(),
                    spawn, claim.inheritNothing(), flagsJson, claim.createdAt(), claim.updatedAt());
            replaceTrust(connection, claim.id(), trust);
            return null;
        });
    }

    public CompletableFuture<Void> saveClaimAndMeta(Claim claim, long nextClaimId) {
        ClaimBounds bounds = claim.bounds();
        ClaimSpawn spawn = claim.spawn();
        Map<String, TrustLevel> trust = claim.directTrust();
        String flagsJson = claim.flags().toJson();
        return this.storage.transaction(connection -> {
            upsertClaim(connection, claim.id(), claim.parentId(), bounds, claim.ownerId(), claim.name(),
                    spawn, claim.inheritNothing(), flagsJson, claim.createdAt(), claim.updatedAt());
            replaceTrust(connection, claim.id(), trust);
            upsertMeta(connection, META_NEXT_CLAIM_ID, Long.toString(nextClaimId));
            return null;
        });
    }

    public CompletableFuture<Void> importAll(List<Claim> claims, long nextClaimId, boolean clearExisting) {
        List<Claim> snapshot = List.copyOf(claims);
        return this.storage.transaction(connection -> {
            if (clearExisting) {
                try (PreparedStatement clearTrust = connection.prepareStatement(
                        "DELETE FROM " + this.storage.table(Tables.CLAIM_TRUST));
                     PreparedStatement clearClaims = connection.prepareStatement(
                             "DELETE FROM " + this.storage.table(Tables.CLAIMS))) {
                    clearTrust.executeUpdate();
                    clearClaims.executeUpdate();
                }
            }
            for (Claim claim : snapshot) {
                upsertClaim(connection, claim.id(), claim.parentId(), claim.bounds(), claim.ownerId(),
                        claim.name(), claim.spawn(), claim.inheritNothing(), claim.flags().toJson(),
                        claim.createdAt(), claim.updatedAt());
                replaceTrust(connection, claim.id(), claim.directTrust());
            }
            upsertMeta(connection, META_NEXT_CLAIM_ID, Long.toString(nextClaimId));
            return null;
        });
    }

    public CompletableFuture<Void> deleteClaims(List<Long> claimIds) {
        if (claimIds == null || claimIds.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        List<Long> ids = List.copyOf(claimIds);
        return this.storage.transaction(connection -> {
            String deleteTrust = "DELETE FROM " + this.storage.table(Tables.CLAIM_TRUST) + " WHERE claim_id = ?";
            String deleteClaim = "DELETE FROM " + this.storage.table(Tables.CLAIMS) + " WHERE id = ?";
            try (PreparedStatement trustStmt = connection.prepareStatement(deleteTrust);
                 PreparedStatement claimStmt = connection.prepareStatement(deleteClaim)) {
                for (long id : ids) {
                    trustStmt.setLong(1, id);
                    trustStmt.addBatch();
                    claimStmt.setLong(1, id);
                    claimStmt.addBatch();
                }
                trustStmt.executeBatch();
                claimStmt.executeBatch();
            }
            return null;
        });
    }

    public CompletableFuture<Void> saveTrustEntry(long claimId, String target, TrustLevel level) {
        String normalized = Claim.normalizeTarget(target);
        return this.storage.transaction(connection -> {
            if (level == null || level == TrustLevel.NONE) {
                String sql = "DELETE FROM " + this.storage.table(Tables.CLAIM_TRUST)
                        + " WHERE claim_id = ? AND target = ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setLong(1, claimId);
                    stmt.setString(2, normalized);
                    stmt.executeUpdate();
                }
            } else {
                String update = "UPDATE " + this.storage.table(Tables.CLAIM_TRUST)
                        + " SET level = ? WHERE claim_id = ? AND target = ?";
                try (PreparedStatement stmt = connection.prepareStatement(update)) {
                    stmt.setString(1, level.name());
                    stmt.setLong(2, claimId);
                    stmt.setString(3, normalized);
                    if (stmt.executeUpdate() == 0) {
                        String insert = "INSERT INTO " + this.storage.table(Tables.CLAIM_TRUST)
                                + " (claim_id, target, level) VALUES (?, ?, ?)";
                        try (PreparedStatement ins = connection.prepareStatement(insert)) {
                            ins.setLong(1, claimId);
                            ins.setString(2, normalized);
                            ins.setString(3, level.name());
                            ins.executeUpdate();
                        }
                    }
                }
            }
            return null;
        });
    }

    public CompletableFuture<Void> clearTrust(long claimId) {
        return this.storage.transaction(connection -> {
            String sql = "DELETE FROM " + this.storage.table(Tables.CLAIM_TRUST) + " WHERE claim_id = ?";
            try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setLong(1, claimId);
                stmt.executeUpdate();
            }
            return null;
        });
    }

    private Map<Long, Map<String, TrustLevel>> loadTrust(Connection connection) throws SQLException {
        Map<Long, Map<String, TrustLevel>> result = new HashMap<>();
        String sql = "SELECT claim_id, target, level FROM " + this.storage.table(Tables.CLAIM_TRUST);
        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                long claimId = rs.getLong("claim_id");
                String target = rs.getString("target");
                TrustLevel level = TrustLevel.parse(rs.getString("level"));
                if (level != TrustLevel.NONE) {
                    result.computeIfAbsent(claimId, k -> new HashMap<>()).put(target, level);
                }
            }
        }
        return result;
    }

    private void upsertClaim(Connection connection, long id, Long parentId, ClaimBounds bounds, UUID ownerId,
                             String name, ClaimSpawn spawn, boolean inheritNothing, String flagsJson,
                             long createdAt, long updatedAt) throws SQLException {
        String update = "UPDATE " + this.storage.table(Tables.CLAIMS)
                + " SET parent_id = ?, world = ?, min_x = ?, min_y = ?, min_z = ?, max_x = ?, max_y = ?, max_z = ?, "
                + "is_3d = ?, owner_uuid = ?, name = ?, spawn_x = ?, spawn_y = ?, spawn_z = ?, "
                + "spawn_yaw = ?, spawn_pitch = ?, inherit_nothing = ?, flags_json = ?, updated_at = ? "
                + "WHERE id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(update)) {
            setNullableLong(stmt, 1, parentId);
            stmt.setString(2, bounds.world());
            stmt.setInt(3, bounds.minX());
            stmt.setInt(4, bounds.minY());
            stmt.setInt(5, bounds.minZ());
            stmt.setInt(6, bounds.maxX());
            stmt.setInt(7, bounds.maxY());
            stmt.setInt(8, bounds.maxZ());
            stmt.setInt(9, bounds.is3d() ? 1 : 0);
            setNullableString(stmt, 10, ownerId == null ? null : ownerId.toString());
            setNullableString(stmt, 11, name);
            setSpawnParams(stmt, 12, spawn);
            stmt.setInt(17, inheritNothing ? 1 : 0);
            stmt.setString(18, flagsJson);
            stmt.setLong(19, updatedAt);
            stmt.setLong(20, id);
            if (stmt.executeUpdate() > 0) {
                return;
            }
        }

        String insert = "INSERT INTO " + this.storage.table(Tables.CLAIMS)
                + " (id, parent_id, world, min_x, min_y, min_z, max_x, max_y, max_z, is_3d, "
                + "owner_uuid, name, spawn_x, spawn_y, spawn_z, spawn_yaw, spawn_pitch, "
                + "inherit_nothing, flags_json, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(insert)) {
            stmt.setLong(1, id);
            setNullableLong(stmt, 2, parentId);
            stmt.setString(3, bounds.world());
            stmt.setInt(4, bounds.minX());
            stmt.setInt(5, bounds.minY());
            stmt.setInt(6, bounds.minZ());
            stmt.setInt(7, bounds.maxX());
            stmt.setInt(8, bounds.maxY());
            stmt.setInt(9, bounds.maxZ());
            stmt.setInt(10, bounds.is3d() ? 1 : 0);
            setNullableString(stmt, 11, ownerId == null ? null : ownerId.toString());
            setNullableString(stmt, 12, name);
            setSpawnParams(stmt, 13, spawn);
            stmt.setInt(18, inheritNothing ? 1 : 0);
            stmt.setString(19, flagsJson);
            stmt.setLong(20, createdAt);
            stmt.setLong(21, updatedAt);
            stmt.executeUpdate();
        }
    }

    private void replaceTrust(Connection connection, long claimId, Map<String, TrustLevel> trust) throws SQLException {
        String delete = "DELETE FROM " + this.storage.table(Tables.CLAIM_TRUST) + " WHERE claim_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(delete)) {
            stmt.setLong(1, claimId);
            stmt.executeUpdate();
        }
        if (trust.isEmpty()) {
            return;
        }
        String insert = "INSERT INTO " + this.storage.table(Tables.CLAIM_TRUST)
                + " (claim_id, target, level) VALUES (?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(insert)) {
            for (Map.Entry<String, TrustLevel> entry : trust.entrySet()) {
                if (entry.getValue() == TrustLevel.NONE) {
                    continue;
                }
                stmt.setLong(1, claimId);
                stmt.setString(2, Claim.normalizeTarget(entry.getKey()));
                stmt.setString(3, entry.getValue().name());
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    private void upsertMeta(Connection connection, String key, String value) throws SQLException {
        String update = "UPDATE " + this.storage.table(Tables.META) + " SET meta_value = ? WHERE meta_key = ?";
        try (PreparedStatement stmt = connection.prepareStatement(update)) {
            stmt.setString(1, value);
            stmt.setString(2, key);
            if (stmt.executeUpdate() > 0) {
                return;
            }
        }
        String insert = "INSERT INTO " + this.storage.table(Tables.META) + " (meta_key, meta_value) VALUES (?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(insert)) {
            stmt.setString(1, key);
            stmt.setString(2, value);
            stmt.executeUpdate();
        }
    }

    private static ClaimSpawn readSpawn(ResultSet rs) throws SQLException {
        double x = rs.getDouble("spawn_x");
        if (rs.wasNull()) {
            return null;
        }
        double y = rs.getDouble("spawn_y");
        double z = rs.getDouble("spawn_z");
        float yaw = rs.getFloat("spawn_yaw");
        float pitch = rs.getFloat("spawn_pitch");
        return new ClaimSpawn(x, y, z, yaw, pitch);
    }

    private static void setSpawnParams(PreparedStatement stmt, int startIdx, ClaimSpawn spawn) throws SQLException {
        if (spawn == null) {
            stmt.setNull(startIdx, Types.DOUBLE);
            stmt.setNull(startIdx + 1, Types.DOUBLE);
            stmt.setNull(startIdx + 2, Types.DOUBLE);
            stmt.setNull(startIdx + 3, Types.FLOAT);
            stmt.setNull(startIdx + 4, Types.FLOAT);
        } else {
            stmt.setDouble(startIdx, spawn.x());
            stmt.setDouble(startIdx + 1, spawn.y());
            stmt.setDouble(startIdx + 2, spawn.z());
            stmt.setFloat(startIdx + 3, spawn.yaw());
            stmt.setFloat(startIdx + 4, spawn.pitch());
        }
    }

    private static void setNullableLong(PreparedStatement stmt, int index, Long value) throws SQLException {
        if (value == null) {
            stmt.setNull(index, Types.BIGINT);
        } else {
            stmt.setLong(index, value);
        }
    }

    private static void setNullableString(PreparedStatement stmt, int index, String value) throws SQLException {
        if (value == null) {
            stmt.setNull(index, Types.VARCHAR);
        } else {
            stmt.setString(index, value);
        }
    }
}
