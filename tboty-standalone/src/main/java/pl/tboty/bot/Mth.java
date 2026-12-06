package pl.tboty.bot;

/** Funkcje matematyczne jak w Minecraft (Mth). */
public final class Mth {
    private static final float[] SIN = new float[65536];

    static {
        for (int i = 0; i < SIN.length; i++) {
            SIN[i] = (float) Math.sin(i * Math.PI * 2.0 / 65536.0);
        }
    }

    private Mth() {
    }

    public static float sin(double v) {
        return SIN[(int) ((long) (v * 10430.378350470453) & 65535L)];
    }

    public static float cos(double v) {
        return SIN[(int) ((long) (v * 10430.378350470453 + 16384.0) & 65535L)];
    }

    public static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    public static int ceil(double v) {
        int i = (int) v;
        return v > i ? i + 1 : i;
    }

    public static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, max);
    }

    public static double clamp(double v, double min, double max) {
        return v < min ? min : Math.min(v, max);
    }

    public static long clamp(long v, long min, long max) {
        return v < min ? min : Math.min(v, max);
    }

    public static float wrapDegrees(float v) {
        float f = v % 360.0F;
        if (f >= 180.0F) {
            f -= 360.0F;
        }
        if (f < -180.0F) {
            f += 360.0F;
        }
        return f;
    }

    public static double absMax(double a, double b) {
        return Math.max(Math.abs(a), Math.abs(b));
    }

    public static boolean equal(double a, double b) {
        return Math.abs(b - a) < 1.0E-5F;
    }
}
