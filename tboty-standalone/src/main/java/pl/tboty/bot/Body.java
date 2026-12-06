package pl.tboty.bot;

import java.util.List;
import java.util.TreeSet;

/** Fizyka gracza - port pl.easybot.bot.Body. */
final class Body {
    double x;
    double y;
    double z;
    double vx;
    double vy;
    double vz;
    float yaw;
    float pitch;
    boolean onGround;
    boolean horizontalCollision;
    boolean flying;
    float flySpeed = 0.05F;
    float forward;
    float sideways;
    boolean jumping;
    boolean sprinting;
    int food = 20;
    double speed = 0.1;
    double jumpStrength = 0.42;
    double stepHeight = 0.6;
    double gravity = 0.08;
    private int jumpCooldown;
    private double waterHeight;
    private double lavaHeight;
    private boolean inWater;
    private boolean inLava;

    Box box() {
        return new Box(this.x - 0.3, this.y, this.z - 0.3, this.x + 0.3, this.y + 1.8, this.z + 0.3);
    }

    void push(double ox, double oz) {
        double d = this.x - ox;
        double e = this.z - oz;
        double f = Mth.absMax(d, e);
        if (!(f < 0.01F)) {
            f = Math.sqrt(f);
            d /= f;
            e /= f;
            double g = Math.min(1.0, 1.0 / f);
            this.vx += d * g * 0.05F;
            this.vz += e * g * 0.05F;
        }
    }

    boolean climbing(World world) {
        int bx = Mth.floor(this.x), by = Mth.floor(this.y), bz = Mth.floor(this.z);
        int s = world.get(bx, by, bz);
        if (McData.has(s, McData.CLIMBABLE)) {
            return true;
        } else if (McData.has(s, McData.OPEN_TRAPDOOR)) {
            int below = world.get(bx, by - 1, bz);
            return McData.has(below, McData.LADDER) && McData.stateFacing[below] == McData.stateFacing[s];
        }
        return false;
    }

    void tick(World world) {
        if (this.jumpCooldown > 0) {
            this.jumpCooldown--;
        }
        if (Math.abs(this.vx) < 0.003) {
            this.vx = 0.0;
        }
        if (Math.abs(this.vy) < 0.003) {
            this.vy = 0.0;
        }
        if (Math.abs(this.vz) < 0.003) {
            this.vz = 0.0;
        }

        this.fluids(world);
        if (this.jumping && !this.flying) {
            double g = this.inLava ? this.lavaHeight : this.waterHeight;
            boolean swim = this.inWater && g > 0.0;
            double h = 0.4;
            if (!swim || this.onGround && !(g > h)) {
                if (!this.inLava || this.onGround && !(g > h)) {
                    if ((this.onGround || swim && g <= h) && this.jumpCooldown == 0) {
                        this.jump(world);
                        this.jumpCooldown = 10;
                    }
                } else {
                    this.vy += 0.04F;
                }
            } else {
                this.vy += 0.04F;
            }
        } else {
            this.jumpCooldown = 0;
        }

        if (this.flying && this.jumping) {
            this.vy = this.vy + this.flySpeed * 3.0F;
        }

        double ix = this.sideways * 0.98F, iz = this.forward * 0.98F;
        double startVy = this.vy;
        if ((this.inWater || this.inLava) && !this.flying) {
            this.travelFluid(world, ix, iz);
        } else {
            this.travelAir(world, ix, iz);
        }
        if (this.flying) {
            this.vy = startVy * 0.6;
        }
    }

    private void jump(World world) {
        float f1 = jumpFactor(world.get(Mth.floor(this.x), Mth.floor(this.y), Mth.floor(this.z)));
        float f2 = jumpFactor(this.belowState(world));
        double v = this.jumpStrength * (f1 == 1.0F ? f2 : f1);
        if (!(v <= 1.0E-5)) {
            this.vy = Math.max(v, this.vy);
            if (this.sprinting) {
                float g = this.yaw * (float) (Math.PI / 180.0);
                this.vx = this.vx + -Mth.sin(g) * 0.2;
                this.vz = this.vz + Mth.cos(g) * 0.2;
            }
        }
    }

    private static float jumpFactor(int s) {
        return McData.valid(s) ? McData.jumpFactor[s] : 1.0F;
    }

    private static float speedFactor(int s) {
        return McData.valid(s) ? McData.speedFactor[s] : 1.0F;
    }

    private static float friction(int s) {
        return McData.valid(s) ? McData.friction[s] : 0.6F;
    }

    private int belowState(World world) {
        return world.get(Mth.floor(this.x), Mth.floor(this.y - 0.5000001), Mth.floor(this.z));
    }

    private void travelAir(World world, double ix, double iz) {
        float slip = this.onGround ? friction(this.belowState(world)) : 1.0F;
        float fr = slip * 0.91F;
        float moveSpeed = this.onGround
                ? (float) (this.sprinting ? this.speed * 1.3 : this.speed) * (0.21600002F / (slip * slip * slip))
                : (this.flying ? (this.sprinting ? this.flySpeed * 2.0F : this.flySpeed) : (this.sprinting ? 0.025999999F : 0.02F));
        this.accelerate(moveSpeed, ix, iz);
        boolean climb = this.climbing(world);
        if (climb) {
            this.vx = Mth.clamp(this.vx, -0.15F, 0.15F);
            this.vz = Mth.clamp(this.vz, -0.15F, 0.15F);
            this.vy = Math.max(this.vy, -0.15F);
        }

        this.move(world);
        if ((this.horizontalCollision || this.jumping) && this.climbing(world)) {
            this.vy = 0.2;
        }

        double d = this.vy;
        if (world.loaded(Mth.floor(this.x), Mth.floor(this.z))) {
            d -= this.gravity;
        } else {
            d = this.y > world.bottom ? -0.1 : 0.0;
        }
        this.vx *= fr;
        this.vy = d * 0.98F;
        this.vz *= fr;
    }

    private void travelFluid(World world, double ix, double iz) {
        boolean falling = this.vy <= 0.0;
        double startY = this.y;
        if (this.inWater) {
            this.accelerate(0.02F, ix, iz);
            this.move(world);
            if (this.horizontalCollision && this.climbing(world)) {
                this.vy = 0.2;
            }
            this.vx *= 0.8F;
            this.vy *= 0.8F;
            this.vz *= 0.8F;
            this.vy = this.fluidFall(this.vy, falling);
        } else {
            this.accelerate(0.02F, ix, iz);
            this.move(world);
            if (this.lavaHeight <= 0.4) {
                this.vx *= 0.5;
                this.vy *= 0.8F;
                this.vz *= 0.5;
                this.vy = this.fluidFall(this.vy, falling);
            } else {
                this.vx *= 0.5;
                this.vy *= 0.5;
                this.vz *= 0.5;
            }
            this.vy = this.vy - this.gravity / 4.0;
        }

        if (this.horizontalCollision) {
            Box moved = this.box().move(this.vx, this.vy + 0.6F - this.y + startY, this.vz);
            if (world.collisions(moved).isEmpty() && !fluidIn(world, moved)) {
                this.vy = 0.3F;
            }
        }
    }

    private double fluidFall(double v, boolean falling) {
        if (this.gravity == 0.0) {
            return v;
        }
        return falling && Math.abs(v - 0.005) >= 0.003 && Math.abs(v - this.gravity / 16.0) < 0.003 ? -0.003 : v - this.gravity / 16.0;
    }

    private void accelerate(float moveSpeed, double ix, double iz) {
        double len = ix * ix + iz * iz;
        if (!(len < 1.0E-7)) {
            double vx = ix, vz = iz;
            if (len > 1.0) {
                double l = Math.sqrt(len);
                vx /= l;
                vz /= l;
            }
            vx *= moveSpeed;
            vz *= moveSpeed;
            float sin = Mth.sin(this.yaw * (float) (Math.PI / 180.0));
            float cos = Mth.cos(this.yaw * (float) (Math.PI / 180.0));
            this.vx = this.vx + (vx * cos - vz * sin);
            this.vz = this.vz + (vz * cos + vx * sin);
        }
    }

    private void move(World world) {
        double mx = this.vx;
        double my = this.vy;
        double mz = this.vz;
        int inside = world.get(Mth.floor(this.x), Mth.floor(this.y), Mth.floor(this.z));
        if (McData.has(inside, McData.COBWEB)) {
            mx *= 0.25;
            my *= 0.05F;
            mz *= 0.25;
            this.vx = this.vy = this.vz = 0.0;
        } else if (McData.has(inside, McData.BERRY_BUSH)) {
            mx *= 0.8F;
            my *= 0.75;
            mz *= 0.8F;
            this.vx = this.vy = this.vz = 0.0;
        }

        double[] moved = this.collide(world, mx, my, mz);
        this.x = this.x + moved[0];
        this.y = this.y + moved[1];
        this.z = this.z + moved[2];
        boolean hx = !Mth.equal(mx, moved[0]);
        boolean hz = !Mth.equal(mz, moved[2]);
        this.horizontalCollision = hx || hz;
        boolean vertical = my != moved[1];
        this.onGround = vertical && my < 0.0;
        if (hx) {
            this.vx = 0.0;
        }
        if (hz) {
            this.vz = 0.0;
        }
        if (vertical) {
            this.vy = 0.0;
        }

        int at = world.get(Mth.floor(this.x), Mth.floor(this.y), Mth.floor(this.z));
        float m = speedFactor(at);
        if (!McData.has(at, McData.WATER_BLOCK) && !McData.has(at, McData.BUBBLE_COLUMN) && m == 1.0F) {
            m = speedFactor(this.belowState(world));
        }
        this.vx *= m;
        this.vz *= m;
    }

    private double[] collide(World world, double mx, double my, double mz) {
        Box box = this.box();
        List<Shape> shapes = world.collisions(box.expandTowards(mx, my, mz));
        double[] result = mx * mx + my * my + mz * mz == 0.0 ? new double[]{mx, my, mz} : adjust(mx, my, mz, box, shapes);
        boolean bx = mx != result[0];
        boolean by = my != result[1];
        boolean bz = mz != result[2];
        boolean landed = by && my < 0.0;
        if (this.stepHeight > 0.0 && (landed || this.onGround) && (bx || bz)) {
            Box base = landed ? box.move(0.0, result[1], 0.0) : box;
            Box reach = base.expandTowards(mx, this.stepHeight, mz);
            if (!landed) {
                reach = reach.expandTowards(0.0, -1.0E-5F, 0.0);
            }
            List<Shape> around = world.collisions(reach);
            float[] heights = stepHeights(base, around, (float) this.stepHeight, (float) result[1]);
            for (float g : heights) {
                double[] step = adjust(mx, g, mz, base, around);
                if (step[0] * step[0] + step[2] * step[2] > result[0] * result[0] + result[2] * result[2]) {
                    return new double[]{step[0], step[1] - (box.minY - base.minY), step[2]};
                }
            }
        }
        return result;
    }

    private static float[] stepHeights(Box box, List<Shape> shapes, float max, float current) {
        TreeSet<Float> set = new TreeSet<>();
        for (Shape shape : shapes) {
            for (double d : shape.yCoords) {
                float g = (float) (d - box.minY);
                if (!(g < 0.0F) && g != current) {
                    if (g > max) {
                        break;
                    }
                    set.add(g);
                }
            }
        }
        float[] a = new float[set.size()];
        int i = 0;
        for (float f : set) {
            a[i++] = f;
        }
        return a;
    }

    static double collideAll(int axis, Box box, List<Shape> shapes, double dist) {
        for (Shape s : shapes) {
            if (Math.abs(dist) < 1.0E-7) {
                return 0.0;
            }
            dist = s.collide(axis, box, dist);
        }
        return dist;
    }

    private static double[] adjust(double d, double e, double f, Box box, List<Shape> shapes) {
        if (shapes.isEmpty()) {
            return new double[]{d, e, f};
        }
        if (e != 0.0) {
            e = collideAll(1, box, shapes, e);
            if (e != 0.0) {
                box = box.move(0.0, e, 0.0);
            }
        }
        boolean zFirst = Math.abs(d) < Math.abs(f);
        if (zFirst && f != 0.0) {
            f = collideAll(2, box, shapes, f);
            if (f != 0.0) {
                box = box.move(0.0, 0.0, f);
            }
        }
        if (d != 0.0) {
            d = collideAll(0, box, shapes, d);
            if (!zFirst && d != 0.0) {
                box = box.move(d, 0.0, 0.0);
            }
        }
        if (!zFirst && f != 0.0) {
            f = collideAll(2, box, shapes, f);
        }
        return new double[]{d, e, f};
    }

    /** Wysokość płynu jak FluidState.getHeight(level, pos). */
    private static double fluidTop(World world, int x, int y, int z, int state) {
        int fluid = McData.fluid(state);
        int above = world.get(x, y + 1, z);
        return McData.fluid(above) == fluid ? 1.0 : McData.fluidHeight[state];
    }

    private void fluids(World world) {
        Box b = this.box().deflate(0.001);
        this.waterHeight = this.lavaHeight = 0.0;
        this.inWater = this.inLava = false;
        for (int bx = Mth.floor(b.minX); bx < Mth.ceil(b.maxX); bx++) {
            for (int by = Mth.floor(b.minY); by < Mth.ceil(b.maxY); by++) {
                for (int bz = Mth.floor(b.minZ); bz < Mth.ceil(b.maxZ); bz++) {
                    int s = world.get(bx, by, bz);
                    int fluid = McData.fluid(s);
                    if (fluid != 0) {
                        double top = by + fluidTop(world, bx, by, bz, s);
                        if (!(top < b.minY)) {
                            if (fluid == 1) {
                                this.inWater = true;
                                this.waterHeight = Math.max(this.waterHeight, top - b.minY);
                            } else {
                                this.inLava = true;
                                this.lavaHeight = Math.max(this.lavaHeight, top - b.minY);
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean fluidIn(World world, Box b) {
        for (int bx = Mth.floor(b.minX); bx < Mth.ceil(b.maxX); bx++) {
            for (int by = Mth.floor(b.minY); by < Mth.ceil(b.maxY); by++) {
                for (int bz = Mth.floor(b.minZ); bz < Mth.ceil(b.maxZ); bz++) {
                    if (McData.fluid(world.get(bx, by, bz)) != 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    boolean inWater() {
        return this.inWater;
    }
}
