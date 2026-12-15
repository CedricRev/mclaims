package me.cedricrev.mclaims.api;

public record ClaimBoundsSnapshot(
        String world,
        int minX,
        int minY,
        int minZ,
        int maxX,
        int maxY,
        int maxZ,
        boolean is3d
) {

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

    public boolean contains(int x, int y, int z) {
        if (x < this.minX || x > this.maxX || z < this.minZ || z > this.maxZ) {
            return false;
        }
        if (this.is3d) {
            return y >= this.minY && y <= this.maxY;
        }
        return y >= this.minY;
    }

    public String dimensions() {
        return this.is3d
                ? width() + "x" + length() + "x" + height()
                : width() + "x" + length();
    }
}
