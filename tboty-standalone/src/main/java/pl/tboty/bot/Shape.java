package pl.tboty.bot;

import java.util.Arrays;
import java.util.TreeSet;

/** Kształt kolizji bloku (zbiór prostopadłościanów), odpowiednik VoxelShape. */
public final class Shape {
    public static final Shape EMPTY = new Shape(new double[0][]);
    /** [minX,minY,minZ,maxX,maxY,maxZ] */
    public final double[][] boxes;
    public final double[] yCoords;
    public final Box bounds;

    public Shape(double[][] boxes) {
        this.boxes = boxes;
        TreeSet<Double> ys = new TreeSet<>();
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE;
        double x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (double[] b : boxes) {
            ys.add(b[1]);
            ys.add(b[4]);
            x0 = Math.min(x0, b[0]);
            y0 = Math.min(y0, b[1]);
            z0 = Math.min(z0, b[2]);
            x1 = Math.max(x1, b[3]);
            y1 = Math.max(y1, b[4]);
            z1 = Math.max(z1, b[5]);
        }
        this.yCoords = ys.stream().mapToDouble(Double::doubleValue).toArray();
        this.bounds = boxes.length == 0 ? null : new Box(x0, y0, z0, x1, y1, z1);
    }

    public boolean isEmpty() {
        return this.boxes.length == 0;
    }

    public double maxY() {
        return this.bounds == null ? Double.NEGATIVE_INFINITY : this.bounds.maxY;
    }

    public Shape move(double dx, double dy, double dz) {
        if (this.boxes.length == 0) {
            return this;
        }
        double[][] m = new double[this.boxes.length][];
        for (int i = 0; i < m.length; i++) {
            double[] b = this.boxes[i];
            m[i] = new double[]{b[0] + dx, b[1] + dy, b[2] + dz, b[3] + dx, b[4] + dy, b[5] + dz};
        }
        return new Shape(m);
    }

    /** Odpowiednik VoxelShape.collide(axis, box, dist); axis 0=X,1=Y,2=Z. */
    public double collide(int axis, Box box, double dist) {
        if (Math.abs(dist) < 1.0E-7) {
            return 0.0;
        }
        double[] bmin = {box.minX, box.minY, box.minZ};
        double[] bmax = {box.maxX, box.maxY, box.maxZ};
        int a1 = (axis + 1) % 3, a2 = (axis + 2) % 3;
        for (double[] s : this.boxes) {
            if (s[a1] < bmax[a1] - 1.0E-7 && s[a1 + 3] > bmin[a1] + 1.0E-7
                    && s[a2] < bmax[a2] - 1.0E-7 && s[a2 + 3] > bmin[a2] + 1.0E-7) {
                if (dist > 0.0) {
                    if (s[axis] >= bmax[axis] - 1.0E-7) {
                        dist = Math.min(dist, s[axis] - bmax[axis]);
                    }
                } else if (s[axis + 3] <= bmin[axis] + 1.0E-7) {
                    dist = Math.max(dist, s[axis + 3] - bmin[axis]);
                }
            }
        }
        return dist;
    }

    @Override
    public String toString() {
        return Arrays.deepToString(this.boxes);
    }
}
