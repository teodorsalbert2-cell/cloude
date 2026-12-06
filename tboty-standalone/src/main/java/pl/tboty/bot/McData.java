package pl.tboty.bot;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;

/**
 * Dane Minecrafta 1.21.4 wygenerowane z serwera (tools/gen/GenData.java):
 * kształty kolizji stanów bloków, tarcie, płyny, przedmioty i byty.
 * Ładowane raz i współdzielone przez wszystkie boty.
 */
public final class McData {
    public static final int AIR = 1, LARGE = 2, MOVING_PISTON = 4, BAD = 8, CLIMBABLE = 16, LADDER = 32,
            OPEN_TRAPDOOR = 64, COBWEB = 128, BERRY_BUSH = 256, WATER_BLOCK = 512, BUBBLE_COLUMN = 1024, SIGN = 2048;

    public static Shape[] shapes;
    public static String[] blockNames;
    public static short[] stateBlock;
    public static short[] stateShape;
    public static short[] stateFlags;
    public static byte[] stateFacing;
    public static byte[] stateFluid;
    public static float[] fluidHeight;
    public static float[] friction;
    public static float[] speedFactor;
    public static float[] jumpFactor;
    public static String[] items;
    public static String[] entityNames;
    public static float[] entityWidth;
    public static float[] entityHeight;
    public static boolean[] entityLiving;
    public static int playerType = -1;
    public static int armorStandType = -1;
    public static int redDye = -1;

    private McData() {
    }

    public static synchronized void load() {
        if (shapes != null) {
            return;
        }
        try (InputStream raw = McData.class.getResourceAsStream("/data/mc1214.bin");
             DataInputStream in = new DataInputStream(new BufferedInputStream(raw))) {
            if (in.readInt() != 0x54424431) {
                throw new IllegalStateException("zły plik danych");
            }
            Shape[] sh = new Shape[in.readInt()];
            for (int i = 0; i < sh.length; i++) {
                int n = in.readUnsignedByte();
                double[][] boxes = new double[n][6];
                for (int b = 0; b < n; b++) {
                    for (int k = 0; k < 6; k++) {
                        boxes[b][k] = in.readDouble();
                    }
                }
                sh[i] = new Shape(boxes);
            }
            String[] bn = new String[in.readInt()];
            for (int i = 0; i < bn.length; i++) {
                bn[i] = in.readUTF();
            }
            int n = in.readInt();
            stateBlock = new short[n];
            stateShape = new short[n];
            stateFlags = new short[n];
            stateFacing = new byte[n];
            stateFluid = new byte[n];
            fluidHeight = new float[n];
            friction = new float[n];
            speedFactor = new float[n];
            jumpFactor = new float[n];
            for (int i = 0; i < n; i++) {
                stateBlock[i] = in.readShort();
                stateShape[i] = in.readShort();
                stateFlags[i] = in.readShort();
                stateFacing[i] = in.readByte();
                stateFluid[i] = in.readByte();
                fluidHeight[i] = in.readFloat();
                friction[i] = in.readFloat();
                speedFactor[i] = in.readFloat();
                jumpFactor[i] = in.readFloat();
            }
            items = new String[in.readInt()];
            for (int i = 0; i < items.length; i++) {
                items[i] = in.readUTF();
                if (items[i].equals("red_dye")) {
                    redDye = i;
                }
            }
            int e = in.readInt();
            entityNames = new String[e];
            entityWidth = new float[e];
            entityHeight = new float[e];
            entityLiving = new boolean[e];
            for (int i = 0; i < e; i++) {
                entityNames[i] = in.readUTF();
                entityWidth[i] = in.readFloat();
                entityHeight[i] = in.readFloat();
                entityLiving[i] = in.readBoolean();
                if (entityNames[i].equals("player")) {
                    playerType = i;
                }
                if (entityNames[i].equals("armor_stand")) {
                    armorStandType = i;
                }
            }
            blockNames = bn;
            shapes = sh;
        } catch (Exception ex) {
            throw new IllegalStateException("Nie mogę wczytać danych Minecrafta: " + ex, ex);
        }
    }

    static boolean valid(int state) {
        return state >= 0 && state < stateFlags.length;
    }

    public static boolean has(int state, int flag) {
        return valid(state) && (stateFlags[state] & flag) != 0;
    }

    public static boolean isAir(int state) {
        return !valid(state) || (stateFlags[state] & AIR) != 0;
    }

    public static Shape shape(int state) {
        return valid(state) ? shapes[stateShape[state]] : Shape.EMPTY;
    }

    /** 0 = brak, 1 = woda, 2 = lawa */
    public static int fluid(int state) {
        return valid(state) ? stateFluid[state] : 0;
    }

    public static String block(int state) {
        return valid(state) ? blockNames[stateBlock[state]] : "air";
    }

    public static String item(int id) {
        return id >= 0 && id < items.length ? items[id] : "unknown";
    }
}
