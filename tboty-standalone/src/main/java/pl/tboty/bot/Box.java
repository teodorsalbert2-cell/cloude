package pl.tboty.bot;

/** Odpowiednik AABB. */
public final class Box {
    public final double minX, minY, minZ, maxX, maxY, maxZ;

    public Box(double x0, double y0, double z0, double x1, double y1, double z1) {
        this.minX = Math.min(x0, x1);
        this.minY = Math.min(y0, y1);
        this.minZ = Math.min(z0, z1);
        this.maxX = Math.max(x0, x1);
        this.maxY = Math.max(y0, y1);
        this.maxZ = Math.max(z0, z1);
    }

    public Box move(double x, double y, double z) {
        return new Box(this.minX + x, this.minY + y, this.minZ + z, this.maxX + x, this.maxY + y, this.maxZ + z);
    }

    public Box expandTowards(double x, double y, double z) {
        double x0 = this.minX, y0 = this.minY, z0 = this.minZ, x1 = this.maxX, y1 = this.maxY, z1 = this.maxZ;
        if (x < 0.0) x0 += x; else if (x > 0.0) x1 += x;
        if (y < 0.0) y0 += y; else if (y > 0.0) y1 += y;
        if (z < 0.0) z0 += z; else if (z > 0.0) z1 += z;
        return new Box(x0, y0, z0, x1, y1, z1);
    }

    public Box deflate(double d) {
        return new Box(this.minX + d, this.minY + d, this.minZ + d, this.maxX - d, this.maxY - d, this.maxZ - d);
    }

    public boolean intersects(Box o) {
        return this.minX < o.maxX && this.maxX > o.minX && this.minY < o.maxY && this.maxY > o.minY && this.minZ < o.maxZ && this.maxZ > o.minZ;
    }
}
