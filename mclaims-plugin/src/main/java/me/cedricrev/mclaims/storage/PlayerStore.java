package me.cedricrev.mclaims.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.PlayerClaimData;
import me.cedricrev.mseries.core.storage.Storage;

public final class PlayerStore {

    private final Storage storage;

    public PlayerStore(Storage storage) {
        this.storage = storage;
    }

    public CompletableFuture<Map<UUID, PlayerClaimData>> loadAll() {
        return this.storage.query(connection -> {
            Map<UUID, Map<String, TrustLevel>> globalTrust = loadAllGlobalTrust(connection);
            Map<UUID, PlayerClaimData> players = new HashMap<>();
            String sql = "SELECT uuid, accrued_blocks, bonus_blocks, visual_enabled, last_seen FROM "
                    + this.storage.table(Tables.PLAYER_DATA);
            try (PreparedStatement stmt = connection.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    int accrued = rs.getInt("accrued_blocks");
                    int bonus = rs.getInt("bonus_blocks");
                    boolean visual = rs.getInt("visual_enabled") != 0;
                    long lastSeen = rs.getLong("last_seen");
                    players.put(uuid, new PlayerClaimData(
                            uuid,
                            accrued,
                            bonus,
                            visual,
                            lastSeen,
                            globalTrust.getOrDefault(uuid, Map.of())
                    ));
                }
            }
            return players;
        });
    }

    public CompletableFuture<Void> savePlayer(PlayerClaimData data) {
        UUID uuid = data.uuid();
        int accrued = data.accruedBlocks();
        int bonus = data.bonusBlocks();
        boolean visual = data.visualEnabled();
        long lastSeen = data.lastSeen();
        return this.storage.transaction(connection -> {
            upsertPlayer(connection, uuid, accrued, bonus, visual, lastSeen);
            return null;
        });
    }

    public CompletableFuture<Void> saveGlobalTrust(UUID ownerId, String target, TrustLevel level) {
        String ownerStr = ownerId.toString();
        String normalized = Claim.normalizeTarget(target);
        return this.storage.transaction(connection -> {
            if (level == null || level == TrustLevel.NONE) {
                String del = "DELETE FROM " + this.storage.table(Tables.GLOBAL_TRUST)
                        + " WHERE owner_uuid = ? AND target = ?";
                try (PreparedStatement stmt = connection.prepareStatement(del)) {
                    stmt.setString(1, ownerStr);
                    stmt.setString(2, normalized);
                    stmt.executeUpdate();
                }
            } else {
                String update = "UPDATE " + this.storage.table(Tables.GLOBAL_TRUST)
                        + " SET level = ? WHERE owner_uuid = ? AND target = ?";
                try (PreparedStatement stmt = connection.prepareStatement(update)) {
                    stmt.setString(1, level.name());
                    stmt.setString(2, ownerStr);
                    stmt.setString(3, normalized);
                    if (stmt.executeUpdate() == 0) {
                        String insert = "INSERT INTO " + this.storage.table(Tables.GLOBAL_TRUST)
                                + " (owner_uuid, target, level) VALUES (?, ?, ?)";
                        try (PreparedStatement ins = connection.prepareStatement(insert)) {
                            ins.setString(1, ownerStr);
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

    public CompletableFuture<Void> clearGlobalTrust(UUID ownerId) {
        String ownerStr = ownerId.toString();
        return this.storage.transaction(connection -> {
            String del = "DELETE FROM " + this.storage.table(Tables.GLOBAL_TRUST) + " WHERE owner_uuid = ?";
            try (PreparedStatement stmt = connection.prepareStatement(del)) {
                stmt.setString(1, ownerStr);
                stmt.executeUpdate();
            }
            return null;
        });
    }

    private Map<UUID, Map<String, TrustLevel>> loadAllGlobalTrust(Connection connection) throws SQLException {
        Map<UUID, Map<String, TrustLevel>> result = new HashMap<>();
        String sql = "SELECT owner_uuid, target, level FROM " + this.storage.table(Tables.GLOBAL_TRUST);
        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                UUID owner = UUID.fromString(rs.getString("owner_uuid"));
                String target = rs.getString("target");
                TrustLevel level = TrustLevel.parse(rs.getString("level"));
                if (level != TrustLevel.NONE) {
                    result.computeIfAbsent(owner, k -> new HashMap<>()).put(target, level);
                }
            }
        }
        return result;
    }

    private void upsertPlayer(Connection connection, UUID uuid, int accrued, int bonus,
                              boolean visual, long lastSeen) throws SQLException {
        String update = "UPDATE " + this.storage.table(Tables.PLAYER_DATA)
                + " SET accrued_blocks = ?, bonus_blocks = ?, visual_enabled = ?, last_seen = ? WHERE uuid = ?";
        try (PreparedStatement stmt = connection.prepareStatement(update)) {
            stmt.setInt(1, accrued);
            stmt.setInt(2, bonus);
            stmt.setInt(3, visual ? 1 : 0);
            stmt.setLong(4, lastSeen);
            stmt.setString(5, uuid.toString());
            if (stmt.executeUpdate() > 0) {
                return;
            }
        }
        String insert = "INSERT INTO " + this.storage.table(Tables.PLAYER_DATA)
                + " (uuid, accrued_blocks, bonus_blocks, visual_enabled, last_seen) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(insert)) {
            stmt.setString(1, uuid.toString());
            stmt.setInt(2, accrued);
            stmt.setInt(3, bonus);
            stmt.setInt(4, visual ? 1 : 0);
            stmt.setLong(5, lastSeen);
            stmt.executeUpdate();
        }
    }
}
