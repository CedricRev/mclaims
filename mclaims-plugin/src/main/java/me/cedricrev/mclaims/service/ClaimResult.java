package me.cedricrev.mclaims.service;

import me.cedricrev.mclaims.model.Claim;

public record ClaimResult(
        Status status,
        Claim claim,
        long neededBlocks,
        long availableBlocks,
        int minDistance
) {

    public enum Status {
        SUCCESS,
        WORLD_DISABLED,
        TOO_SMALL,
        OVERLAPS,
        TOO_CLOSE,
        NOT_ENOUGH_BLOCKS,
        MAX_CLAIMS_REACHED,
        OUTSIDE_PARENT,
        CHILDREN_OUTSIDE,
        MAX_NESTING,
        SUBDIVISIONS_DISABLED,
        MERGE_DISABLED,
        DIFFERENT_WORLDS,
        DIFFERENT_OWNERS,
        NOT_TOP_LEVEL,
        SAME_CLAIM,
        NOT_FOUND,
        NO_PERMISSION,
        CANCELLED
    }

    public boolean isSuccess() {
        return this.status == Status.SUCCESS;
    }

    public static ClaimResult ok(Claim claim) {
        return new ClaimResult(Status.SUCCESS, claim, 0L, 0L, 0);
    }

    public static ClaimResult fail(Status status) {
        return new ClaimResult(status, null, 0L, 0L, 0);
    }

    public static ClaimResult notEnoughBlocks(long needed, long available) {
        return new ClaimResult(Status.NOT_ENOUGH_BLOCKS, null, needed, available, 0);
    }

    public static ClaimResult tooClose(int minDistance) {
        return new ClaimResult(Status.TOO_CLOSE, null, 0L, 0L, minDistance);
    }
}
