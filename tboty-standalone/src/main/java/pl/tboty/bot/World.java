package pl.tboty.bot;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.DataPalette;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.palette.PaletteType;

/**
 * Świat bota - tylko bloki potrzebne do fizyki (jak pl.easybot.bot.World).
 * Żeby oszczędzać RAM, z każdego chunka trzymane są tylko sekcje w pobliżu wysokości bota
 * (KEEP sekcji w górę i w dół); reszta jest pomijana.
 */
final class World {
    static final int KEEP = 4;
    private final Map<Long, DataPalette[]> chunks = new HashMap<>();
    private final Map<Long, Long> arrived = new HashMap<>();
    private final Map<Long, int[]> keptRange = new HashMap<>();
    final int bottom;
    final int height;

    World(int bottom, int height) {
        this.bottom = bottom;
        this.height = height;
    }

    static long key(int cx, int cz) {
        return (long) cx & 4294967295L | ((long) cz & 4294967295L) << 32;
    }

    static long posKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    /** botY = NaN, gdy pozycja nie jest jeszcze znana (wtedy trzymamy całą kolumnę). */
    void load(int cx, int cz, byte[] data, long tick, double botY) {
        int count = this.height >> 4;
        DataPalette[] sections = new DataPalette[count];
        int lo = 0;
        int hi = count - 1;
        if (!Double.isNaN(botY)) {
            int s = (Mth.floor(botY) - this.bottom) >> 4;
            lo = Math.max(0, s - KEEP);
            hi = Math.min(count - 1, s + KEEP);
        }
        ByteBuf buf = Unpooled.wrappedBuffer(data);
        for (int i = 0; i < count; i++) {
            buf.readShort();
            DataPalette blocks = MinecraftTypes.readDataPalette(buf, PaletteType.CHUNK);
            MinecraftTypes.readDataPalette(buf, PaletteType.BIOME);
            if (i >= lo && i <= hi) {
                sections[i] = blocks;
            }
        }
        long key = key(cx, cz);
        this.chunks.put(key, sections);
        this.keptRange.put(key, new int[]{lo, hi});
        this.arrived.put(key, tick);
        this.signTexts.remove(key);
    }

    void unload(int cx, int cz) {
        long key = key(cx, cz);
        this.chunks.remove(key);
        this.arrived.remove(key);
        this.keptRange.remove(key);
        this.signTexts.remove(key);
    }

    boolean loaded(int bx, int bz) {
        return this.chunks.containsKey(key(bx >> 4, bz >> 4));
    }

    long arrivedAt(int bx, int bz) {
        return this.arrived.getOrDefault(key(bx >> 4, bz >> 4), Long.MAX_VALUE);
    }

    boolean outsideBuildHeight(int y) {
        return y < this.bottom || y >= this.bottom + this.height;
    }

    void set(int x, int y, int z, int state) {
        DataPalette[] sections = this.chunks.get(key(x >> 4, z >> 4));
        int i = y - this.bottom >> 4;
        if (sections != null && i >= 0 && i < sections.length && sections[i] != null) {
            sections[i].set(x & 15, y & 15, z & 15, state);
        }
        if (!McData.has(state, McData.SIGN)) {
            Map<Long, String[][]> m = this.signTexts.get(key(x >> 4, z >> 4));
            if (m != null) {
                m.remove(posKey(x, y, z));
            }
        }
    }

    int get(int x, int y, int z) {
        DataPalette[] sections = this.chunks.get(key(x >> 4, z >> 4));
        int i = y - this.bottom >> 4;
        if (sections != null && i >= 0 && i < sections.length && sections[i] != null) {
            return sections[i].get(x & 15, y & 15, z & 15);
        }
        return 0;
    }

    // ---- tabliczki ----
    private final Map<Long, Map<Long, String[][]>> signTexts = new HashMap<>();

    private Map<Long, String[][]> signMap(long chunk) {
        return this.signTexts.computeIfAbsent(chunk, k -> new HashMap<>());
    }

    /** front/back: po 4 linie tekstu. */
    void sign(int x, int y, int z, String[] front, String[] back) {
        long ck = key(x >> 4, z >> 4);
        this.signMap(ck).put(posKey(x, y, z), new String[][]{front, back});
    }

    String[][] sign(int x, int y, int z) {
        Map<Long, String[][]> m = this.signTexts.get(key(x >> 4, z >> 4));
        return m == null ? null : m.get(posKey(x, y, z));
    }

    /** Odpowiednik World.collisions(AABB) z moda. */
    List<Shape> collisions(Box box) {
        List<Shape> list = new ArrayList<>();
        int x0 = Mth.floor(box.minX - 1.0E-7) - 1;
        int x1 = Mth.floor(box.maxX + 1.0E-7) + 1;
        int y0 = Mth.floor(box.minY - 1.0E-7) - 1;
        int y1 = Mth.floor(box.maxY + 1.0E-7) + 1;
        int z0 = Mth.floor(box.minZ - 1.0E-7) - 1;
        int z1 = Mth.floor(box.maxZ + 1.0E-7) + 1;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    int edges = (x != x0 && x != x1 ? 0 : 1) + (y != y0 && y != y1 ? 0 : 1) + (z != z0 && z != z1 ? 0 : 1);
                    if (edges != 3) {
                        int state = this.get(x, y, z);
                        if (!McData.isAir(state)
                                && (edges != 1 || McData.has(state, McData.LARGE))
                                && (edges != 2 || McData.has(state, McData.MOVING_PISTON))) {
                            Shape shape = McData.shape(state);
                            if (!shape.isEmpty()) {
                                Shape moved = shape.move(x, y, z);
                                if (moved.bounds.intersects(box)) {
                                    list.add(moved);
                                }
                            }
                        }
                    }
                }
            }
        }
        return list;
    }
}
