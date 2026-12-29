package me.cedricrev.mclaims.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.api.event.ClaimCreateEvent;
import me.cedricrev.mclaims.api.event.ClaimCreatedEvent;
import me.cedricrev.mclaims.api.event.ClaimDeleteEvent;
import me.cedricrev.mclaims.api.event.ClaimDeletedEvent;
import me.cedricrev.mclaims.api.event.ClaimMergeEvent;
import me.cedricrev.mclaims.api.event.ClaimMergedEvent;
import me.cedricrev.mclaims.api.event.ClaimResizeEvent;
import me.cedricrev.mclaims.api.event.ClaimResizedEvent;
import me.cedricrev.mclaims.api.event.ClaimTransferEvent;
import me.cedricrev.mclaims.api.event.ClaimTransferredEvent;
import me.cedricrev.mclaims.api.event.ClaimTrustChangeEvent;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimFlags;
import me.cedricrev.mclaims.model.ClaimSpawn;
import me.cedricrev.mclaims.model.PlayerClaimData;
import me.cedricrev.mclaims.storage.ClaimStore;
import me.cedricrev.mclaims.storage.PlayerStore;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

public final class ClaimService {

    private final SpatialIndex index = new SpatialIndex();
    private final Map<UUID, PlayerClaimData> players = new ConcurrentHashMap<>();
    private final AtomicLong nextClaimId = new AtomicLong(0L);
    private final Supplier<Settings> settingsSupplier;
    private final ClaimStore claimStore;
    private final PlayerStore playerStore;
    private final Consumer<Event> eventDispatcher;

    public ClaimService(Supplier<Settings> settingsSupplier, ClaimStore claimStore, PlayerStore playerStore,
                        Consumer<Event> eventDispatcher) {
        this.settingsSupplier = Objects.requireNonNull(settingsSupplier, "settingsSupplier");
        this.claimStore = claimStore;
        this.playerStore = playerStore;
        this.eventDispatcher = eventDispatcher == null ? event -> { } : eventDispatcher;
    }

    public CompletableFuture<Void> loadAll() {
        if (this.claimStore == null || this.playerStore == null) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<List<Claim>> claimsFuture = this.claimStore.loadAll();
        CompletableFuture<Long> nextIdFuture = this.claimStore.loadNextClaimId();
        CompletableFuture<Map<UUID, PlayerClaimData>> playersFuture = this.playerStore.loadAll();

        return CompletableFuture.allOf(claimsFuture, nextIdFuture, playersFuture).thenRun(() -> {
            this.index.clear();
            this.players.clear();
            this.players.putAll(playersFuture.join());

            long maxId = -1L;
            List<Claim> loaded = claimsFuture.join();
            List<Claim> topLevel = new ArrayList<>();
            List<Claim> children = new ArrayList<>();
            for (Claim claim : loaded) {
                if (claim.id() > maxId) {
                    maxId = claim.id();
                }
                if (claim.isSubdivision()) {
                    children.add(claim);
                } else {
                    topLevel.add(claim);
                }
            }
            topLevel.forEach(this.index::add);
            children.forEach(this.index::add);
            for (Claim child : children) {
                UUID rootOwner = this.index.rootOf(child).ownerId();
                if (child.ownerId() == null && rootOwner != null) {
                    this.index.updateOwner(child, null, rootOwner);
                }
            }

            long storedNext = nextIdFuture.join();
            this.nextClaimId.set(Math.max(storedNext, maxId + 1L));
        });
    }

    public CompletableFuture<Void> importAll(List<Claim> importedClaims, List<PlayerClaimData> importedPlayers,
                                             long requestedNextId, boolean clearExisting) {
        if (clearExisting) {
            this.index.clear();
        }
        long maxId = clearExisting ? -1L : this.nextClaimId.get() - 1L;
        List<Claim> topLevel = new ArrayList<>();
        List<Claim> children = new ArrayList<>();
        for (Claim claim : importedClaims) {
            if (claim.id() > maxId) {
                maxId = claim.id();
            }
            if (claim.isSubdivision()) {
                children.add(claim);
            } else {
                topLevel.add(claim);
            }
        }
        topLevel.forEach(this.index::add);
        children.forEach(this.index::add);

        long finalNext = Math.max(requestedNextId, maxId + 1L);
        this.nextClaimId.set(finalNext);

        for (PlayerClaimData data : importedPlayers) {
            this.players.put(data.uuid(), data);
        }

        List<CompletableFuture<Void>> futures = new ArrayList<>();
        if (this.claimStore != null) {
            List<Claim> ordered = new ArrayList<>(topLevel.size() + children.size());
            ordered.addAll(topLevel);
            ordered.addAll(children);
            futures.add(this.claimStore.importAll(ordered, finalNext, clearExisting));
        }
        if (this.playerStore != null) {
            for (PlayerClaimData data : importedPlayers) {
                futures.add(this.playerStore.savePlayer(data));
            }
        }
        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    public SpatialIndex index() {
        return this.index;
    }

    public long peekNextClaimId() {
        return this.nextClaimId.get();
    }

    public Optional<Claim> claimAt(String world, int x, int y, int z) {
        return this.index.claimAt(world, x, y, z);
    }

    public Optional<Claim> topLevelClaimAt(String world, int x, int y, int z) {
        return this.index.topLevelClaimAt(world, x, y, z);
    }

    public Optional<Claim> claimById(long id) {
        return this.index.byId(id);
    }

    public List<Claim> claimsOf(UUID ownerId) {
        return this.index.topLevelOfOwner(ownerId);
    }

    public List<Claim> claimsInWorld(String world) {
        return this.index.topLevelInWorld(world);
    }

    public Collection<Claim> allClaims() {
        return this.index.allClaims();
    }

    public boolean hasClaim(UUID playerId) {
        return !this.index.topLevelOfOwner(playerId).isEmpty();
    }

    public PlayerClaimData playerData(UUID playerId) {
        return this.players.computeIfAbsent(playerId, id -> {
            Settings settings = this.settingsSupplier.get();
            return new PlayerClaimData(id, settings.blocks().initialBlocks(), 0, true,
                    System.currentTimeMillis(), Map.of());
        });
    }

    public int usedBlocks(UUID playerId) {
        long used = 0L;
        for (Claim claim : this.index.topLevelOfOwner(playerId)) {
            used += claim.bounds().area();
        }
        return (int) Math.min(Integer.MAX_VALUE, used);
    }

    public int accruedBlocks(UUID playerId) {
        return playerData(playerId).accruedBlocks();
    }

    public int bonusBlocks(UUID playerId) {
        return playerData(playerId).bonusBlocks();
    }

    public int totalBlocks(UUID playerId) {
        return playerData(playerId).totalBlocks();
    }

    public int remainingBlocks(UUID playerId) {
        return totalBlocks(playerId) - usedBlocks(playerId);
    }

    public void adjustBonusBlocks(UUID playerId, int delta) {
        PlayerClaimData data = playerData(playerId);
        data.adjustBonusBlocks(delta);
        persistPlayer(data);
    }

    public void setAccruedBlocks(UUID playerId, int amount) {
        PlayerClaimData data = playerData(playerId);
        data.setAccruedBlocks(amount);
        persistPlayer(data);
    }

    public void setVisualEnabled(UUID playerId, boolean enabled) {
        PlayerClaimData data = playerData(playerId);
        data.setVisualEnabled(enabled);
        persistPlayer(data);
    }

    public void markSeen(UUID playerId) {
        PlayerClaimData data = playerData(playerId);
        data.setLastSeen(System.currentTimeMillis());
        persistPlayer(data);
    }

    public ClaimResult createTopLevelClaim(UUID ownerId, ClaimBounds bounds, boolean adminClaim,
                                           boolean checkLimits, UUID actorId) {
        Settings settings = this.settingsSupplier.get();
        if (!adminClaim && !settings.isWorldEnabled(bounds.world())) {
            return ClaimResult.fail(ClaimResult.Status.WORLD_DISABLED);
        }
        Settings.ClaimRules rules = settings.claims();
        boolean isAdmin = adminClaim || ownerId == null;
        if (!isAdmin) {
            if (bounds.width() < rules.minWidth() || bounds.length() < rules.minWidth()
                    || bounds.area() < rules.minArea()) {
                return ClaimResult.fail(ClaimResult.Status.TOO_SMALL);
            }
            if (checkLimits && rules.maxClaimsPerPlayer() > 0
                    && this.index.topLevelOfOwner(ownerId).size() >= rules.maxClaimsPerPlayer()) {
                return ClaimResult.fail(ClaimResult.Status.MAX_CLAIMS_REACHED);
            }
        }

        if (!this.index.overlappingTopLevel(bounds, Set.of()).isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.OVERLAPS);
        }

        if (!isAdmin && rules.minimumClaimDistance() > 0) {
            ClaimResult distCheck = checkMinimumDistance(ownerId, bounds, Set.of(), rules.minimumClaimDistance());
            if (!distCheck.isSuccess()) {
                return distCheck;
            }
        }

        if (!isAdmin && checkLimits) {
            long needed = bounds.area();
            int available = remainingBlocks(ownerId);
            if (needed > available) {
                return ClaimResult.notEnoughBlocks(needed - available, available);
            }
        }

        UUID finalOwner = isAdmin ? null : ownerId;
        ClaimCreateEvent preEvent = new ClaimCreateEvent(finalOwner, null, bounds.toSnapshot());
        this.eventDispatcher.accept(preEvent);
        if (preEvent.isCancelled()) {
            return ClaimResult.fail(ClaimResult.Status.CANCELLED);
        }

        long id = this.nextClaimId.getAndIncrement();
        long now = System.currentTimeMillis();
        Claim claim = new Claim(id, null, bounds, finalOwner, null, null, false, ClaimFlags.DEFAULT,
                Map.of(), now, now);
        this.index.add(claim);
        if (finalOwner != null) {
            persistPlayer(playerData(finalOwner));
        }
        persistClaimAndMeta(claim);
        this.eventDispatcher.accept(new ClaimCreatedEvent(claim.toSnapshot(), actorId));
        return ClaimResult.ok(claim);
    }

    public ClaimResult createSubdivision(long parentId, ClaimBounds bounds, UUID actorId) {
        Settings settings = this.settingsSupplier.get();
        Settings.ClaimRules rules = settings.claims();
        Optional<Claim> parentOpt = this.index.byId(parentId);
        if (parentOpt.isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_FOUND);
        }
        Claim parent = parentOpt.get();
        if (bounds.is3d() && !rules.allow3dSubdivisions()) {
            return ClaimResult.fail(ClaimResult.Status.SUBDIVISIONS_DISABLED);
        }
        int parentDepth = this.index.depthOf(parent);
        if (parentDepth > 0 && !rules.allowNestedSubdivisions()) {
            return ClaimResult.fail(ClaimResult.Status.SUBDIVISIONS_DISABLED);
        }
        if (parentDepth + 1 > rules.maxNestingDepth()) {
            return ClaimResult.fail(ClaimResult.Status.MAX_NESTING);
        }
        if (!parent.bounds().containsBounds(bounds)) {
            return ClaimResult.fail(ClaimResult.Status.OUTSIDE_PARENT);
        }
        for (Claim sibling : this.index.childrenOf(parentId)) {
            if (sibling.bounds().overlaps(bounds)) {
                return ClaimResult.fail(ClaimResult.Status.OVERLAPS);
            }
        }

        ClaimCreateEvent preEvent = new ClaimCreateEvent(parent.ownerId(), parentId, bounds.toSnapshot());
        this.eventDispatcher.accept(preEvent);
        if (preEvent.isCancelled()) {
            return ClaimResult.fail(ClaimResult.Status.CANCELLED);
        }

        long id = this.nextClaimId.getAndIncrement();
        long now = System.currentTimeMillis();
        Claim sub = new Claim(id, parentId, bounds, parent.ownerId(), null, null, false, ClaimFlags.DEFAULT,
                Map.of(), now, now);
        this.index.add(sub);
        persistClaimAndMeta(sub);
        this.eventDispatcher.accept(new ClaimCreatedEvent(sub.toSnapshot(), actorId));
        return ClaimResult.ok(sub);
    }

    public ClaimResult resizeClaim(long claimId, ClaimBounds newBounds, UUID actorId, boolean adminBypass) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_FOUND);
        }
        Claim claim = claimOpt.get();
        Settings settings = this.settingsSupplier.get();
        Settings.ClaimRules rules = settings.claims();

        if (!claim.isSubdivision() && !claim.isAdminClaim() && !adminBypass) {
            if (newBounds.width() < rules.minWidth() || newBounds.length() < rules.minWidth()
                    || newBounds.area() < rules.minArea()) {
                return ClaimResult.fail(ClaimResult.Status.TOO_SMALL);
            }
        }

        for (Claim child : this.index.childrenOf(claim.id())) {
            if (!newBounds.containsBounds(child.bounds())) {
                return ClaimResult.fail(ClaimResult.Status.CHILDREN_OUTSIDE);
            }
        }

        if (claim.isSubdivision()) {
            Claim parent = this.index.byId(claim.parentId()).orElse(null);
            if (parent == null || !parent.bounds().containsBounds(newBounds)) {
                return ClaimResult.fail(ClaimResult.Status.OUTSIDE_PARENT);
            }
            for (Claim sibling : this.index.childrenOf(claim.parentId())) {
                if (sibling.id() != claim.id() && sibling.bounds().overlaps(newBounds)) {
                    return ClaimResult.fail(ClaimResult.Status.OVERLAPS);
                }
            }
        } else {
            Set<Long> selfSet = Set.of(claim.id());
            if (!this.index.overlappingTopLevel(newBounds, selfSet).isEmpty()) {
                return ClaimResult.fail(ClaimResult.Status.OVERLAPS);
            }
            if (!claim.isAdminClaim() && !adminBypass && rules.minimumClaimDistance() > 0) {
                ClaimResult distCheck = checkMinimumDistance(claim.ownerId(), newBounds, selfSet,
                        rules.minimumClaimDistance());
                if (!distCheck.isSuccess()) {
                    return distCheck;
                }
            }
            if (!claim.isAdminClaim() && !adminBypass) {
                long delta = newBounds.area() - claim.bounds().area();
                if (delta > 0) {
                    int available = remainingBlocks(claim.ownerId());
                    if (delta > available) {
                        return ClaimResult.notEnoughBlocks(delta - available, available);
                    }
                }
            }
        }

        ClaimBoundsSnapshot previousBounds = claim.bounds().toSnapshot();
        ClaimResizeEvent preEvent = new ClaimResizeEvent(claim.toSnapshot(), newBounds.toSnapshot(), actorId);
        this.eventDispatcher.accept(preEvent);
        if (preEvent.isCancelled()) {
            return ClaimResult.fail(ClaimResult.Status.CANCELLED);
        }

        this.index.updateBounds(claim, newBounds);
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        this.eventDispatcher.accept(new ClaimResizedEvent(claim.toSnapshot(), previousBounds, actorId));
        return ClaimResult.ok(claim);
    }

    public ClaimResult mergeClaims(long primaryId, long secondaryId, UUID actorId, boolean adminBypass) {
        Settings settings = this.settingsSupplier.get();
        if (!settings.claims().allowMerge()) {
            return ClaimResult.fail(ClaimResult.Status.MERGE_DISABLED);
        }
        if (primaryId == secondaryId) {
            return ClaimResult.fail(ClaimResult.Status.SAME_CLAIM);
        }
        Optional<Claim> firstOpt = this.index.byId(primaryId);
        Optional<Claim> secondOpt = this.index.byId(secondaryId);
        if (firstOpt.isEmpty() || secondOpt.isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_FOUND);
        }
        Claim primary = firstOpt.get();
        Claim secondary = secondOpt.get();
        if (primary.isSubdivision() || secondary.isSubdivision()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_TOP_LEVEL);
        }
        if (!primary.bounds().world().equals(secondary.bounds().world())) {
            return ClaimResult.fail(ClaimResult.Status.DIFFERENT_WORLDS);
        }
        if (!Objects.equals(primary.ownerId(), secondary.ownerId())) {
            return ClaimResult.fail(ClaimResult.Status.DIFFERENT_OWNERS);
        }

        ClaimBounds mergedBounds = primary.bounds().mergeWith(secondary.bounds());
        Set<Long> ignored = Set.of(primary.id(), secondary.id());
        if (!this.index.overlappingTopLevel(mergedBounds, ignored).isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.OVERLAPS);
        }
        if (!primary.isAdminClaim() && !adminBypass && settings.claims().minimumClaimDistance() > 0) {
            ClaimResult distCheck = checkMinimumDistance(primary.ownerId(), mergedBounds, ignored,
                    settings.claims().minimumClaimDistance());
            if (!distCheck.isSuccess()) {
                return distCheck;
            }
        }
        if (!primary.isAdminClaim() && !adminBypass) {
            long currentArea = primary.bounds().area() + secondary.bounds().area();
            long delta = mergedBounds.area() - currentArea;
            if (delta > 0) {
                int available = remainingBlocks(primary.ownerId());
                if (delta > available) {
                    return ClaimResult.notEnoughBlocks(delta - available, available);
                }
            }
        }

        ClaimSnapshot secondarySnap = secondary.toSnapshot();
        ClaimMergeEvent preEvent = new ClaimMergeEvent(primary.toSnapshot(), secondarySnap,
                mergedBounds.toSnapshot(), actorId);
        this.eventDispatcher.accept(preEvent);
        if (preEvent.isCancelled()) {
            return ClaimResult.fail(ClaimResult.Status.CANCELLED);
        }

        secondary.directTrust().forEach((target, level) -> {
            TrustLevel existing = primary.directTrustFor(target);
            primary.putTrust(target, existing.higher(level));
        });

        List<Claim> reparented = this.index.childrenOf(secondary.id());
        for (Claim child : reparented) {
            this.index.reparent(child, secondary.id(), primary.id());
            child.touch(System.currentTimeMillis());
            persistClaim(child);
        }

        this.index.remove(secondary);
        this.index.updateBounds(primary, mergedBounds);
        primary.touch(System.currentTimeMillis());

        persistClaim(primary);
        if (this.claimStore != null) {
            this.claimStore.deleteClaims(List.of(secondary.id()));
        }
        this.eventDispatcher.accept(new ClaimMergedEvent(primary.toSnapshot(), secondarySnap, actorId));
        return ClaimResult.ok(primary);
    }

    public ClaimResult deleteClaim(long claimId, UUID actorId, ClaimDeleteEvent.Reason reason) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_FOUND);
        }
        Claim claim = claimOpt.get();
        ClaimDeleteEvent preEvent = new ClaimDeleteEvent(claim.toSnapshot(), actorId, reason);
        this.eventDispatcher.accept(preEvent);
        if (preEvent.isCancelled()) {
            return ClaimResult.fail(ClaimResult.Status.CANCELLED);
        }

        List<Claim> descendants = this.index.descendantsOf(claim.id());
        List<ClaimSnapshot> childSnapshots = new ArrayList<>(descendants.size());
        List<Long> idsToDelete = new ArrayList<>(descendants.size() + 1);

        Collections.reverse(descendants);
        for (Claim child : descendants) {
            childSnapshots.add(child.toSnapshot());
            idsToDelete.add(child.id());
            this.index.remove(child);
        }
        ClaimSnapshot deletedSnapshot = claim.toSnapshot();
        idsToDelete.add(claim.id());
        this.index.remove(claim);

        if (reason == ClaimDeleteEvent.Reason.ABANDON && !claim.isSubdivision() && !claim.isAdminClaim()) {
            double ratio = this.settingsSupplier.get().blocks().abandonReturnRatio();
            if (ratio < 1.0) {
                int lost = (int) Math.round(claim.bounds().area() * (1.0 - ratio));
                if (lost > 0) {
                    PlayerClaimData data = playerData(claim.ownerId());
                    data.setAccruedBlocks(Math.max(0, data.accruedBlocks() - lost));
                    persistPlayer(data);
                }
            }
        }

        if (this.claimStore != null) {
            this.claimStore.deleteClaims(idsToDelete);
        }
        this.eventDispatcher.accept(new ClaimDeletedEvent(deletedSnapshot, childSnapshots, actorId, reason));
        return ClaimResult.ok(claim);
    }

    public ClaimResult transferClaim(long claimId, UUID newOwnerId, UUID actorId) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_FOUND);
        }
        Claim claim = claimOpt.get();
        if (claim.isSubdivision()) {
            return ClaimResult.fail(ClaimResult.Status.NOT_TOP_LEVEL);
        }
        UUID previousOwner = claim.ownerId();
        ClaimTransferEvent preEvent = new ClaimTransferEvent(claim.toSnapshot(), previousOwner, newOwnerId, actorId);
        this.eventDispatcher.accept(preEvent);
        if (preEvent.isCancelled()) {
            return ClaimResult.fail(ClaimResult.Status.CANCELLED);
        }

        long now = System.currentTimeMillis();
        this.index.updateOwner(claim, previousOwner, newOwnerId);
        claim.touch(now);
        persistClaim(claim);

        for (Claim child : this.index.descendantsOf(claim.id())) {
            this.index.updateOwner(child, child.ownerId(), newOwnerId);
            child.touch(now);
            persistClaim(child);
        }

        this.eventDispatcher.accept(new ClaimTransferredEvent(claim.toSnapshot(), previousOwner, newOwnerId, actorId));
        return ClaimResult.ok(claim);
    }

    public boolean setTrust(long claimId, String target, TrustLevel level, UUID actorId) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        String normalized = Claim.normalizeTarget(target);
        TrustLevel previous = claim.directTrustFor(normalized);
        TrustLevel next = level == null ? TrustLevel.NONE : level;
        ClaimTrustChangeEvent event = new ClaimTrustChangeEvent(claim.toSnapshot(), normalized, previous, next, actorId);
        this.eventDispatcher.accept(event);
        if (event.isCancelled()) {
            return false;
        }
        claim.putTrust(normalized, next);
        claim.touch(System.currentTimeMillis());
        if (this.claimStore != null) {
            this.claimStore.saveTrustEntry(claimId, normalized, next);
        }
        return true;
    }

    public boolean clearTrust(long claimId) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        claim.clearTrust();
        claim.touch(System.currentTimeMillis());
        if (this.claimStore != null) {
            this.claimStore.clearTrust(claimId);
        }
        return true;
    }

    public void setGlobalTrust(UUID ownerId, String target, TrustLevel level) {
        PlayerClaimData data = playerData(ownerId);
        data.putGlobalTrust(target, level);
        if (this.playerStore != null) {
            this.playerStore.saveGlobalTrust(ownerId, target, level);
        }
    }

    public void clearGlobalTrust(UUID ownerId) {
        PlayerClaimData data = playerData(ownerId);
        data.clearGlobalTrust();
        if (this.playerStore != null) {
            this.playerStore.clearGlobalTrust(ownerId);
        }
    }

    public boolean setName(long claimId, String name) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        int maxLen = this.settingsSupplier.get().claims().maxNameLength();
        String trimmed = name == null ? null : name.trim();
        if (trimmed != null && trimmed.length() > maxLen) {
            trimmed = trimmed.substring(0, maxLen);
        }
        claim.setName(trimmed);
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        return true;
    }

    public boolean setSpawn(long claimId, ClaimSpawn spawn) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        claim.setSpawn(spawn);
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        return true;
    }

    public boolean setFlag(long claimId, ClaimFlag flag, boolean value) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        claim.setFlags(claim.flags().with(flag, value));
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        return true;
    }

    public boolean setGreeting(long claimId, String greeting) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        int maxLen = this.settingsSupplier.get().flags().maxGreetingLength();
        String value = greeting == null ? "" : greeting.trim();
        if (value.length() > maxLen) {
            value = value.substring(0, maxLen);
        }
        claim.setFlags(claim.flags().withGreeting(value));
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        return true;
    }

    public boolean setFarewell(long claimId, String farewell) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        int maxLen = this.settingsSupplier.get().flags().maxGreetingLength();
        String value = farewell == null ? "" : farewell.trim();
        if (value.length() > maxLen) {
            value = value.substring(0, maxLen);
        }
        claim.setFlags(claim.flags().withFarewell(value));
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        return true;
    }

    public boolean setInheritNothing(long claimId, boolean inheritNothing) {
        Optional<Claim> claimOpt = this.index.byId(claimId);
        if (claimOpt.isEmpty()) {
            return false;
        }
        Claim claim = claimOpt.get();
        claim.setInheritNothing(inheritNothing);
        claim.touch(System.currentTimeMillis());
        persistClaim(claim);
        return true;
    }

    public boolean isOwner(UUID playerId, Claim claim) {
        if (playerId == null || claim == null) {
            return false;
        }
        Claim root = this.index.rootOf(claim);
        return playerId.equals(root.ownerId());
    }

    public boolean canOwn(Player player, Claim claim) {
        if (player == null || claim == null) {
            return false;
        }
        return player.hasPermission(BypassRegistry.ADMIN_PERMISSION) || isOwner(player.getUniqueId(), claim);
    }

    public boolean canChangeTrust(Player player, Claim claim, String targetKey, TrustLevel level) {
        if (player == null || claim == null) {
            return false;
        }
        if (canOwn(player, claim)) {
            return true;
        }
        if (!effectiveTrust(player.getUniqueId(), claim).includes(TrustLevel.MANAGE)) {
            return false;
        }
        if (level != null && level.includes(TrustLevel.MANAGE)) {
            return false;
        }
        return !claim.directTrustFor(Claim.normalizeTarget(targetKey)).includes(TrustLevel.MANAGE);
    }

    public TrustLevel effectiveTrust(UUID playerId, Claim claim) {
        if (playerId == null || claim == null) {
            return TrustLevel.NONE;
        }
        List<Claim> chain = this.index.ancestorsOf(claim);
        Claim root = chain.get(chain.size() - 1);
        if (playerId.equals(root.ownerId())) {
            return TrustLevel.MANAGE;
        }

        TrustLevel best = TrustLevel.NONE;
        boolean restricted = false;
        for (Claim node : chain) {
            best = best.higher(node.directTrustFor(playerId));
            if (node.inheritNothing()) {
                restricted = true;
                break;
            }
        }
        if (!restricted && root.ownerId() != null) {
            PlayerClaimData ownerData = this.players.get(root.ownerId());
            if (ownerData != null) {
                best = best.higher(ownerData.globalTrustFor(playerId));
            }
        }
        return best;
    }

    public Map<String, TrustLevel> inheritedTrustOf(Claim claim) {
        if (claim == null || !claim.isSubdivision() || claim.inheritNothing()) {
            return Map.of();
        }
        List<Claim> chain = this.index.ancestorsOf(claim);
        Map<String, TrustLevel> inherited = new LinkedHashMap<>();
        boolean restricted = false;
        for (int i = 1; i < chain.size(); i++) {
            Claim ancestor = chain.get(i);
            ancestor.directTrust().forEach((target, level) ->
                    inherited.merge(target, level, TrustLevel::higher));
            if (ancestor.inheritNothing()) {
                restricted = true;
                break;
            }
        }
        Claim root = chain.get(chain.size() - 1);
        if (!restricted && root.ownerId() != null) {
            PlayerClaimData ownerData = this.players.get(root.ownerId());
            if (ownerData != null) {
                ownerData.globalTrust().forEach((target, level) ->
                        inherited.merge(target, level, TrustLevel::higher));
            }
        }
        return Map.copyOf(inherited);
    }

    public boolean hasTrust(UUID playerId, String world, int x, int y, int z, TrustLevel required) {
        Optional<Claim> claimOpt = this.index.claimAt(world, x, y, z);
        if (claimOpt.isEmpty()) {
            return true;
        }
        return effectiveTrust(playerId, claimOpt.get()).includes(required);
    }

    public StandingState standingState(UUID playerId, String world, int x, int y, int z) {
        Optional<Claim> claimOpt = this.index.claimAt(world, x, y, z);
        if (claimOpt.isEmpty()) {
            return StandingState.WILDERNESS;
        }
        Claim claim = claimOpt.get();
        boolean sub = claim.isSubdivision();
        boolean admin = claim.isAdminClaim();
        boolean owner = isOwner(playerId, claim);
        TrustLevel trust = effectiveTrust(playerId, claim);
        int depth = this.index.depthOf(claim);

        StandingState.ClaimKind claimKind;
        if (admin) {
            claimKind = claim.bounds().is3d() ? StandingState.ClaimKind.ADMIN_3D : StandingState.ClaimKind.ADMIN_2D;
        } else if (sub) {
            claimKind = claim.bounds().is3d()
                    ? StandingState.ClaimKind.SUBDIVISION_3D
                    : StandingState.ClaimKind.SUBDIVISION_2D;
        } else {
            claimKind = StandingState.ClaimKind.CLAIM_2D;
        }

        StandingState.Kind kind;
        if (admin) {
            kind = sub ? StandingState.Kind.ADMIN_SUBDIVISION : StandingState.Kind.ADMIN_CLAIM;
        } else if (owner) {
            kind = sub ? StandingState.Kind.OWN_SUBDIVISION : StandingState.Kind.OWN_CLAIM;
        } else if (trust.includes(TrustLevel.ACCESS)) {
            kind = sub ? StandingState.Kind.TRUSTED_SUBDIVISION : StandingState.Kind.TRUSTED_CLAIM;
        } else {
            kind = sub ? StandingState.Kind.OTHER_SUBDIVISION : StandingState.Kind.OTHER_CLAIM;
        }

        return new StandingState(kind, claimKind, claim.toSnapshot(), trust, owner, depth);
    }

    private ClaimResult checkMinimumDistance(UUID ownerId, ClaimBounds bounds, Set<Long> ignoredIds, int minDistance) {
        List<Claim> nearby = this.index.nearbyTopLevel(bounds.world(), bounds.minX(), bounds.minZ(),
                bounds.maxX(), bounds.maxZ(), minDistance, ignoredIds);
        for (Claim other : nearby) {
            if (other.ownerId() != null && other.ownerId().equals(ownerId)) {
                continue;
            }
            int dist = bounds.horizontalDistanceTo(other.bounds());
            if (dist < minDistance) {
                if (other.flags().get(ClaimFlag.ALLOW_NEIGHBORS)) {
                    continue;
                }
                if (effectiveTrust(ownerId, other).includes(TrustLevel.NEIGHBOR)) {
                    continue;
                }
                return ClaimResult.tooClose(minDistance);
            }
        }
        return ClaimResult.ok(null);
    }

    private void persistClaim(Claim claim) {
        if (this.claimStore != null) {
            this.claimStore.saveClaim(claim);
        }
    }

    private void persistClaimAndMeta(Claim claim) {
        if (this.claimStore != null) {
            this.claimStore.saveClaimAndMeta(claim, this.nextClaimId.get());
        }
    }

    private void persistPlayer(PlayerClaimData data) {
        if (this.playerStore != null) {
            this.playerStore.savePlayer(data);
        }
    }
}
