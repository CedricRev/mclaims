package me.cedricrev.mclaims.service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;

public final class SpatialIndex {

    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private final Map<Long, Claim> byId = new HashMap<>();
    private final Map<String, Map<Long, Set<Claim>>> topLevelByChunk = new HashMap<>();
    private final Map<Long, Set<Claim>> childrenByParent = new HashMap<>();
    private final Map<UUID, Set<Claim>> topLevelByOwner = new HashMap<>();
    private final Map<String, Set<Claim>> topLevelByWorld = new HashMap<>();

    public void clear() {
        this.lock.writeLock().lock();
        try {
            this.byId.clear();
            this.topLevelByChunk.clear();
            this.childrenByParent.clear();
            this.topLevelByOwner.clear();
            this.topLevelByWorld.clear();
        } finally {
            this.lock.writeLock().unlock();
        }
    }

    public void add(Claim claim) {
        this.lock.writeLock().lock();
        try {
            addInternal(claim);
        } finally {
            this.lock.writeLock().unlock();
        }
    }

    public void updateBounds(Claim claim, ClaimBounds newBounds) {
        this.lock.writeLock().lock();
        try {
            if (!claim.isSubdivision()) {
                removeFromChunks(claim, claim.bounds());
            }
            claim.setBounds(newBounds);
            if (!claim.isSubdivision()) {
                addToChunks(claim, newBounds);
            }
        } finally {
            this.lock.writeLock().unlock();
        }
    }

    public void updateOwner(Claim claim, UUID previousOwner, UUID newOwner) {
        this.lock.writeLock().lock();
        try {
            if (!claim.isSubdivision()) {
                if (previousOwner != null) {
                    Set<Claim> owned = this.topLevelByOwner.get(previousOwner);
                    if (owned != null) {
                        owned.remove(claim);
                        if (owned.isEmpty()) {
                            this.topLevelByOwner.remove(previousOwner);
                        }
                    }
                }
                if (newOwner != null) {
                    this.topLevelByOwner.computeIfAbsent(newOwner, k -> new HashSet<>()).add(claim);
                }
            }
            claim.setOwnerId(newOwner);
        } finally {
            this.lock.writeLock().unlock();
        }
    }

    public void reparent(Claim child, Long previousParentId, Long newParentId) {
        this.lock.writeLock().lock();
        try {
            if (previousParentId != null) {
                Set<Claim> siblings = this.childrenByParent.get(previousParentId);
                if (siblings != null) {
                    siblings.remove(child);
                    if (siblings.isEmpty()) {
                        this.childrenByParent.remove(previousParentId);
                    }
                }
            }
            child.setParentId(newParentId);
            if (newParentId != null) {
                this.childrenByParent.computeIfAbsent(newParentId, k -> new HashSet<>()).add(child);
            }
        } finally {
            this.lock.writeLock().unlock();
        }
    }

    public void remove(Claim claim) {
        this.lock.writeLock().lock();
        try {
            this.byId.remove(claim.id());
            if (claim.isSubdivision()) {
                Set<Claim> siblings = this.childrenByParent.get(claim.parentId());
                if (siblings != null) {
                    siblings.remove(claim);
                    if (siblings.isEmpty()) {
                        this.childrenByParent.remove(claim.parentId());
                    }
                }
            } else {
                removeFromChunks(claim, claim.bounds());
                if (claim.ownerId() != null) {
                    Set<Claim> owned = this.topLevelByOwner.get(claim.ownerId());
                    if (owned != null) {
                        owned.remove(claim);
                        if (owned.isEmpty()) {
                            this.topLevelByOwner.remove(claim.ownerId());
                        }
                    }
                }
                Set<Claim> inWorld = this.topLevelByWorld.get(claim.bounds().world());
                if (inWorld != null) {
                    inWorld.remove(claim);
                    if (inWorld.isEmpty()) {
                        this.topLevelByWorld.remove(claim.bounds().world());
                    }
                }
            }
            this.childrenByParent.remove(claim.id());
        } finally {
            this.lock.writeLock().unlock();
        }
    }

    public Optional<Claim> byId(long id) {
        this.lock.readLock().lock();
        try {
            return Optional.ofNullable(this.byId.get(id));
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public Optional<Claim> claimAt(String world, int x, int y, int z) {
        this.lock.readLock().lock();
        try {
            Claim top = findTopLevelAt(world, x, y, z);
            if (top == null) {
                return Optional.empty();
            }
            return Optional.of(findDeepestMatch(top, x, y, z));
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public Optional<Claim> topLevelClaimAt(String world, int x, int y, int z) {
        this.lock.readLock().lock();
        try {
            return Optional.ofNullable(findTopLevelAt(world, x, y, z));
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public List<Claim> childrenOf(long parentId) {
        this.lock.readLock().lock();
        try {
            Set<Claim> children = this.childrenByParent.get(parentId);
            return children == null ? List.of() : List.copyOf(children);
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public List<Claim> descendantsOf(long claimId) {
        this.lock.readLock().lock();
        try {
            List<Claim> result = new ArrayList<>();
            Deque<Long> queue = new ArrayDeque<>();
            queue.add(claimId);
            while (!queue.isEmpty()) {
                long current = queue.poll();
                Set<Claim> children = this.childrenByParent.get(current);
                if (children == null) {
                    continue;
                }
                for (Claim child : children) {
                    result.add(child);
                    queue.add(child.id());
                }
            }
            return result;
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public List<Claim> ancestorsOf(Claim claim) {
        this.lock.readLock().lock();
        try {
            List<Claim> chain = new ArrayList<>();
            Claim current = claim;
            Set<Long> visited = new HashSet<>();
            while (current != null && visited.add(current.id())) {
                chain.add(current);
                Long parentId = current.parentId();
                current = parentId == null ? null : this.byId.get(parentId);
            }
            return chain;
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public Claim rootOf(Claim claim) {
        List<Claim> chain = ancestorsOf(claim);
        return chain.get(chain.size() - 1);
    }

    public int depthOf(Claim claim) {
        return Math.max(0, ancestorsOf(claim).size() - 1);
    }

    public List<Claim> topLevelOfOwner(UUID ownerId) {
        this.lock.readLock().lock();
        try {
            Set<Claim> owned = this.topLevelByOwner.get(ownerId);
            return owned == null ? List.of() : List.copyOf(owned);
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public List<Claim> topLevelInWorld(String world) {
        this.lock.readLock().lock();
        try {
            Set<Claim> claims = this.topLevelByWorld.get(world);
            return claims == null ? List.of() : List.copyOf(claims);
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public Collection<Claim> allClaims() {
        this.lock.readLock().lock();
        try {
            return List.copyOf(this.byId.values());
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public List<Claim> overlappingTopLevel(ClaimBounds bounds, Set<Long> ignoredIds) {
        this.lock.readLock().lock();
        try {
            Map<Long, Set<Claim>> chunks = this.topLevelByChunk.get(bounds.world());
            if (chunks == null || chunks.isEmpty()) {
                return List.of();
            }
            Set<Claim> checked = new HashSet<>();
            List<Claim> overlaps = new ArrayList<>();
            for (int cx = bounds.minChunkX(); cx <= bounds.maxChunkX(); cx++) {
                for (int cz = bounds.minChunkZ(); cz <= bounds.maxChunkZ(); cz++) {
                    Set<Claim> bucket = chunks.get(chunkKey(cx, cz));
                    if (bucket == null) {
                        continue;
                    }
                    for (Claim candidate : bucket) {
                        if (!checked.add(candidate)) {
                            continue;
                        }
                        if (ignoredIds != null && ignoredIds.contains(candidate.id())) {
                            continue;
                        }
                        if (candidate.bounds().overlaps(bounds)) {
                            overlaps.add(candidate);
                        }
                    }
                }
            }
            return overlaps;
        } finally {
            this.lock.readLock().unlock();
        }
    }

    public List<Claim> nearbyTopLevel(String world, int minX, int minZ, int maxX, int maxZ, int padding,
                                      Set<Long> ignoredIds) {
        this.lock.readLock().lock();
        try {
            Map<Long, Set<Claim>> chunks = this.topLevelByChunk.get(world);
            if (chunks == null || chunks.isEmpty()) {
                return List.of();
            }
            int minChunkX = (minX - padding) >> 4;
            int maxChunkX = (maxX + padding) >> 4;
            int minChunkZ = (minZ - padding) >> 4;
            int maxChunkZ = (maxZ + padding) >> 4;
            Set<Claim> found = new LinkedHashSet<>();
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    Set<Claim> bucket = chunks.get(chunkKey(cx, cz));
                    if (bucket == null) {
                        continue;
                    }
                    for (Claim claim : bucket) {
                        if (ignoredIds != null && ignoredIds.contains(claim.id())) {
                            continue;
                        }
                        found.add(claim);
                    }
                }
            }
            return List.copyOf(found);
        } finally {
            this.lock.readLock().unlock();
        }
    }

    private void addInternal(Claim claim) {
        this.byId.put(claim.id(), claim);
        if (claim.isSubdivision()) {
            this.childrenByParent.computeIfAbsent(claim.parentId(), k -> new HashSet<>()).add(claim);
        } else {
            addToChunks(claim, claim.bounds());
            if (claim.ownerId() != null) {
                this.topLevelByOwner.computeIfAbsent(claim.ownerId(), k -> new HashSet<>()).add(claim);
            }
            this.topLevelByWorld.computeIfAbsent(claim.bounds().world(), k -> new HashSet<>()).add(claim);
        }
    }

    private Claim findTopLevelAt(String world, int x, int y, int z) {
        Map<Long, Set<Claim>> chunks = this.topLevelByChunk.get(world);
        if (chunks == null) {
            return null;
        }
        Set<Claim> bucket = chunks.get(chunkKey(x >> 4, z >> 4));
        if (bucket == null) {
            return null;
        }
        for (Claim claim : bucket) {
            if (claim.bounds().contains(x, y, z)) {
                return claim;
            }
        }
        return null;
    }

    private Claim findDeepestMatch(Claim current, int x, int y, int z) {
        Set<Claim> children = this.childrenByParent.get(current.id());
        if (children == null || children.isEmpty()) {
            return current;
        }
        for (Claim child : children) {
            if (child.bounds().contains(x, y, z)) {
                return findDeepestMatch(child, x, y, z);
            }
        }
        return current;
    }

    private void addToChunks(Claim claim, ClaimBounds bounds) {
        Map<Long, Set<Claim>> chunks = this.topLevelByChunk.computeIfAbsent(bounds.world(), k -> new HashMap<>());
        for (int cx = bounds.minChunkX(); cx <= bounds.maxChunkX(); cx++) {
            for (int cz = bounds.minChunkZ(); cz <= bounds.maxChunkZ(); cz++) {
                chunks.computeIfAbsent(chunkKey(cx, cz), k -> new HashSet<>()).add(claim);
            }
        }
    }

    private void removeFromChunks(Claim claim, ClaimBounds bounds) {
        Map<Long, Set<Claim>> chunks = this.topLevelByChunk.get(bounds.world());
        if (chunks == null) {
            return;
        }
        for (int cx = bounds.minChunkX(); cx <= bounds.maxChunkX(); cx++) {
            for (int cz = bounds.minChunkZ(); cz <= bounds.maxChunkZ(); cz++) {
                long key = chunkKey(cx, cz);
                Set<Claim> bucket = chunks.get(key);
                if (bucket != null) {
                    bucket.remove(claim);
                    if (bucket.isEmpty()) {
                        chunks.remove(key);
                    }
                }
            }
        }
        if (chunks.isEmpty()) {
            this.topLevelByChunk.remove(bounds.world());
        }
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return (((long) chunkX) << 32) | (chunkZ & 0xFFFFFFFFL);
    }
}
