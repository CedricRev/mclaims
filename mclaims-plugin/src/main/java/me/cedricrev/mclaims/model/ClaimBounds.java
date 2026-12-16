package me.cedricrev.mclaims.model;

import java.util.Objects;
import me.cedricrev.mclaims.api.ClaimBoundsSnapshot;

public record ClaimBounds(
        String world,
        int minX,
        int minY,
        int minZ,
        int maxX,
        int maxY,
        int maxZ,
        boolean is3d
) {

    public enum Face {
        NORTH,
        SOUTH,
        EAST,
        WEST,
        UP,
        DOWN
    }

    public ClaimBounds {
        Objects.requireNonNull(world, "world");
        if (minX > maxX) {
            int tmp = minX;
            minX = maxX;
            maxX = tmp;
        }
        if (minY > maxY) {
            int tmp = minY;
            minY = maxY;
            maxY = tmp;
        }
        if (minZ > maxZ) {
            int tmp = minZ;
            minZ = maxZ;
            maxZ = tmp;
        }
    }

    public static ClaimBounds of2d(String world, int x1, int z1, int x2, int z2, int minY, int maxY) {
        return new ClaimBounds(world, x1, minY, z1, x2, maxY, z2, false);
    }

    public static ClaimBounds of3d(String world, int x1, int y1, int z1, int x2, int y2, int z2) {
        return new ClaimBounds(world, x1, y1, z1, x2, y2, z2, true);
    }

    public static ClaimBounds around(String world, int centerX, int centerZ, int radius, int minY, int maxY) {
        int r = Math.max(0, radius);
        return of2d(world, centerX - r, centerZ - r, centerX + r, centerZ + r, minY, maxY);
    }

    public int width() {
        return this.maxX - this.minX + 1;
    }

    public int length() {
        return this.maxZ - this.minZ + 1;
    }

    public int height() {
        return this.maxY - this.minY + 1;
    }

    public long area() {
        return (long) width() * (long) length();
    }

    public long volume() {
        return area() * (long) height();
    }

    public int centerX() {
        return this.minX + (this.maxX - this.minX) / 2;
    }

    public int centerZ() {
        return this.minZ + (this.maxZ - this.minZ) / 2;
    }

    public boolean isCorner(int x, int z) {
        return (x == this.minX || x == this.maxX) && (z == this.minZ || z == this.maxZ);
    }

    public ClaimBounds resizeCorner(int oldX, int oldY, int oldZ, int newX, int newY, int newZ) {
        int otherX = oldX == this.minX ? this.maxX : this.minX;
        int otherZ = oldZ == this.minZ ? this.maxZ : this.minZ;
        if (this.is3d) {
            int otherY = Math.abs(oldY - this.minY) <= Math.abs(oldY - this.maxY) ? this.maxY : this.minY;
            return of3d(this.world, otherX, otherY, otherZ, newX, newY, newZ);
        }
        return of2d(this.world, otherX, otherZ, newX, newZ, Math.min(this.minY, newY), this.maxY);
    }

    public String dimensionsLabel() {
        return this.is3d ? width() + "x" + length() + "x" + height() : width() + "x" + length();
    }

    public int minChunkX() {
        return this.minX >> 4;
    }

    public int maxChunkX() {
        return this.maxX >> 4;
    }

    public int minChunkZ() {
        return this.minZ >> 4;
    }

    public int maxChunkZ() {
        return this.maxZ >> 4;
    }

    public boolean contains(int x, int y, int z) {
        if (!contains2d(x, z)) {
            return false;
        }
        if (this.is3d) {
            return y >= this.minY && y <= this.maxY;
        }
        return y >= this.minY;
    }

    public boolean contains2d(int x, int z) {
        return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
    }

    public boolean containsBounds(ClaimBounds child) {
        if (!this.world.equals(child.world)) {
            return false;
        }
        boolean horizontal = child.minX >= this.minX && child.maxX <= this.maxX
                && child.minZ >= this.minZ && child.maxZ <= this.maxZ;
        if (!horizontal) {
            return false;
        }
        if (this.is3d) {
            return child.minY >= this.minY && child.maxY <= this.maxY;
        }
        return true;
    }

    public boolean overlaps(ClaimBounds other) {
        if (!this.world.equals(other.world)) {
            return false;
        }
        boolean horizontal = this.minX <= other.maxX && this.maxX >= other.minX
                && this.minZ <= other.maxZ && this.maxZ >= other.minZ;
        if (!horizontal) {
            return false;
        }
        if (!this.is3d && !other.is3d) {
            return true;
        }
        if (this.is3d && other.is3d) {
            return this.minY <= other.maxY && this.maxY >= other.minY;
        }
        if (this.is3d) {
            return this.maxY >= other.minY;
        }
        return other.maxY >= this.minY;
    }

    public int horizontalDistanceTo(ClaimBounds other) {
        if (!this.world.equals(other.world)) {
            return Integer.MAX_VALUE;
        }
        int dx = 0;
        if (this.maxX < other.minX) {
            dx = other.minX - this.maxX - 1;
        } else if (other.maxX < this.minX) {
            dx = this.minX - other.maxX - 1;
        }
        int dz = 0;
        if (this.maxZ < other.minZ) {
            dz = other.minZ - this.maxZ - 1;
        } else if (other.maxZ < this.minZ) {
            dz = this.minZ - other.maxZ - 1;
        }
        return Math.max(dx, dz);
    }

    public ClaimBounds mergeWith(ClaimBounds other) {
        if (!this.world.equals(other.world)) {
            throw new IllegalArgumentException("Cannot merge claims in different worlds");
        }
        boolean merged3d = this.is3d && other.is3d;
        return new ClaimBounds(
                this.world,
                Math.min(this.minX, other.minX),
                Math.min(this.minY, other.minY),
                Math.min(this.minZ, other.minZ),
                Math.max(this.maxX, other.maxX),
                Math.max(this.maxY, other.maxY),
                Math.max(this.maxZ, other.maxZ),
                merged3d
        );
    }

    public ClaimBounds expandFace(Face face, int amount) {
        int nMinX = this.minX;
        int nMaxX = this.maxX;
        int nMinY = this.minY;
        int nMaxY = this.maxY;
        int nMinZ = this.minZ;
        int nMaxZ = this.maxZ;
        switch (face) {
            case NORTH -> nMinZ -= amount;
            case SOUTH -> nMaxZ += amount;
            case WEST -> nMinX -= amount;
            case EAST -> nMaxX += amount;
            case UP -> nMaxY += amount;
            case DOWN -> nMinY -= amount;
        }
        if (nMinX > nMaxX || nMinZ > nMaxZ || (this.is3d && nMinY > nMaxY)) {
            return null;
        }
        return new ClaimBounds(this.world, nMinX, nMinY, nMinZ, nMaxX, nMaxY, nMaxZ, this.is3d);
    }

    public ClaimBounds expandAllHorizontal(int amount) {
        int nMinX = this.minX - amount;
        int nMaxX = this.maxX + amount;
        int nMinZ = this.minZ - amount;
        int nMaxZ = this.maxZ + amount;
        if (nMinX > nMaxX || nMinZ > nMaxZ) {
            return null;
        }
        return new ClaimBounds(this.world, nMinX, this.minY, nMinZ, nMaxX, this.maxY, nMaxZ, this.is3d);
    }

    public ClaimBounds extendDownTo(int newMinY) {
        if (this.is3d || newMinY >= this.minY) {
            return this;
        }
        return new ClaimBounds(this.world, this.minX, newMinY, this.minZ, this.maxX, this.maxY, this.maxZ, false);
    }

    public ClaimBoundsSnapshot toSnapshot() {
        return new ClaimBoundsSnapshot(this.world, this.minX, this.minY, this.minZ,
                this.maxX, this.maxY, this.maxZ, this.is3d);
    }
}
