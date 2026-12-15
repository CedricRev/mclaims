package me.cedricrev.mclaims.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.StandingTracker;
import me.cedricrev.mclaims.tool.ToolMatcher;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ApiBridge implements MClaimsAPI {

    private final ClaimService claims;
    private final StandingTracker standingTracker;
    private final ToolMatcher toolMatcher;

    public ApiBridge(ClaimService claims, StandingTracker standingTracker, ToolMatcher toolMatcher) {
        this.claims = claims;
        this.standingTracker = standingTracker;
        this.toolMatcher = toolMatcher;
    }

    @Override
    public Optional<ClaimSnapshot> claimAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }
        return this.claims.claimAt(location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ()).map(Claim::toSnapshot);
    }

    @Override
    public Optional<ClaimSnapshot> topLevelClaimAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }
        return this.claims.topLevelClaimAt(location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ()).map(Claim::toSnapshot);
    }

    @Override
    public Optional<ClaimSnapshot> claimById(long claimId) {
        return this.claims.claimById(claimId).map(Claim::toSnapshot);
    }

    @Override
    public Collection<ClaimSnapshot> claimsOf(UUID ownerId) {
        return this.claims.claimsOf(ownerId).stream().map(Claim::toSnapshot).toList();
    }

    @Override
    public Collection<ClaimSnapshot> claimsInWorld(World world) {
        if (world == null) {
            return List.of();
        }
        return this.claims.claimsInWorld(world.getName()).stream().map(Claim::toSnapshot).toList();
    }

    @Override
    public Collection<ClaimSnapshot> allClaims() {
        return this.claims.allClaims().stream().map(Claim::toSnapshot).toList();
    }

    @Override
    public boolean hasClaim(UUID playerId) {
        return this.claims.hasClaim(playerId);
    }

    @Override
    public TrustLevel trustLevel(UUID playerId, Location location) {
        if (playerId == null || location == null || location.getWorld() == null) {
            return TrustLevel.NONE;
        }
        return this.claims.claimAt(location.getWorld().getName(),
                        location.getBlockX(), location.getBlockY(), location.getBlockZ())
                .map(claim -> this.claims.effectiveTrust(playerId, claim))
                .orElse(TrustLevel.NONE);
    }

    @Override
    public boolean canBuild(Player player, Location location) {
        return player != null && canBuild(player.getUniqueId(), location);
    }

    @Override
    public boolean canBuild(UUID playerId, Location location) {
        return checkTrust(playerId, location, TrustLevel.BUILD);
    }

    @Override
    public boolean canContainer(Player player, Location location) {
        return player != null && canContainer(player.getUniqueId(), location);
    }

    @Override
    public boolean canContainer(UUID playerId, Location location) {
        return checkTrust(playerId, location, TrustLevel.CONTAINER);
    }

    @Override
    public boolean canAccess(Player player, Location location) {
        return player != null && canAccess(player.getUniqueId(), location);
    }

    @Override
    public boolean canAccess(UUID playerId, Location location) {
        return checkTrust(playerId, location, TrustLevel.ACCESS);
    }

    @Override
    public boolean canManage(Player player, Location location) {
        return player != null && canManage(player.getUniqueId(), location);
    }

    @Override
    public boolean canManage(UUID playerId, Location location) {
        return checkTrust(playerId, location, TrustLevel.MANAGE);
    }

    @Override
    public StandingState standingState(Player player) {
        return this.standingTracker.get(player);
    }

    @Override
    public StandingState standingState(UUID playerId, Location location) {
        return this.standingTracker.compute(playerId, location);
    }

    @Override
    public int remainingBlocks(UUID playerId) {
        return this.claims.remainingBlocks(playerId);
    }

    @Override
    public int accruedBlocks(UUID playerId) {
        return this.claims.accruedBlocks(playerId);
    }

    @Override
    public int bonusBlocks(UUID playerId) {
        return this.claims.bonusBlocks(playerId);
    }

    @Override
    public int usedBlocks(UUID playerId) {
        return this.claims.usedBlocks(playerId);
    }

    @Override
    public int totalBlocks(UUID playerId) {
        return this.claims.totalBlocks(playerId);
    }

    @Override
    public void adjustBonusBlocks(UUID playerId, int delta) {
        this.claims.adjustBonusBlocks(playerId, delta);
    }

    @Override
    public ItemStack createDefaultClaimTool() {
        return this.toolMatcher.createDefaultClaimTool();
    }

    @Override
    public ItemStack tagAsClaimTool(ItemStack item) {
        return this.toolMatcher.tagAsClaimTool(item);
    }

    @Override
    public ItemStack untagClaimTool(ItemStack item) {
        return this.toolMatcher.untagClaimTool(item);
    }

    @Override
    public boolean isClaimTool(ItemStack item) {
        return this.toolMatcher.isClaimTool(item);
    }

    @Override
    public ItemStack tagAsInspectTool(ItemStack item) {
        return this.toolMatcher.tagAsInspectTool(item);
    }

    @Override
    public ItemStack untagInspectTool(ItemStack item) {
        return this.toolMatcher.untagInspectTool(item);
    }

    @Override
    public boolean isInspectTool(ItemStack item) {
        return this.toolMatcher.isInspectTool(item);
    }

    private boolean checkTrust(UUID playerId, Location location, TrustLevel required) {
        if (playerId == null || location == null || location.getWorld() == null) {
            return false;
        }
        return this.claims.hasTrust(playerId, location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ(), required);
    }
}
