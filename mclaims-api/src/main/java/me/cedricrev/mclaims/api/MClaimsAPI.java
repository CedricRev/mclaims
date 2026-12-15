package me.cedricrev.mclaims.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public interface MClaimsAPI {

    Optional<ClaimSnapshot> claimAt(Location location);

    Optional<ClaimSnapshot> topLevelClaimAt(Location location);

    Optional<ClaimSnapshot> claimById(long claimId);

    Collection<ClaimSnapshot> claimsOf(UUID ownerId);

    Collection<ClaimSnapshot> claimsInWorld(World world);

    Collection<ClaimSnapshot> allClaims();

    boolean hasClaim(UUID playerId);

    TrustLevel trustLevel(UUID playerId, Location location);

    boolean canBuild(Player player, Location location);

    boolean canBuild(UUID playerId, Location location);

    boolean canContainer(Player player, Location location);

    boolean canContainer(UUID playerId, Location location);

    boolean canAccess(Player player, Location location);

    boolean canAccess(UUID playerId, Location location);

    boolean canManage(Player player, Location location);

    boolean canManage(UUID playerId, Location location);

    StandingState standingState(Player player);

    StandingState standingState(UUID playerId, Location location);

    int remainingBlocks(UUID playerId);

    int accruedBlocks(UUID playerId);

    int bonusBlocks(UUID playerId);

    int usedBlocks(UUID playerId);

    int totalBlocks(UUID playerId);

    void adjustBonusBlocks(UUID playerId, int delta);

    ItemStack createDefaultClaimTool();

    ItemStack tagAsClaimTool(ItemStack item);

    ItemStack untagClaimTool(ItemStack item);

    boolean isClaimTool(ItemStack item);

    ItemStack tagAsInspectTool(ItemStack item);

    ItemStack untagInspectTool(ItemStack item);

    boolean isInspectTool(ItemStack item);
}
