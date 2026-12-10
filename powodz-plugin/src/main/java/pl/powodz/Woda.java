package pl.powodz;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.FluidLevelChangeEvent;
import org.bukkit.event.world.WorldUnloadEvent;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Skończona woda: każdy blok wody ma ilość 1..8 (8 = pełny blok / źródło, 1 = warstwa 1/8 bloku).
 * Woda nie tworzy się z niczego – tylko przemieszcza się w dół i wyrównuje na boki.
 *
 * Waniliowe płynięcie jest blokowane (BlockFromToEvent, FluidLevelChangeEvent), a zamiast niego
 * plugin przelicza wodę we własnej kolejce – co 5 ticków, jak w grze.
 */
public final class Woda implements Listener {
    private static final BlockFace[] BOKI = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
    private static final BlockFace[] OKOLICA = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
    /** Opóźnienie przeliczenia w tickach (woda w grze też płynie co 5 ticków). */
    private static final int OPOZNIENIE = 5;
    /** Jak daleko woda szuka spadku (np. kanału). */
    private static final int ZASIEG = 6;
    /** Rośliny wodne itp. – mają w sobie wodę, więc nie można do nich nic dolać. */
    private static final Set<Material> Z_WODA = EnumSet.of(Material.SEAGRASS, Material.TALL_SEAGRASS,
            Material.KELP, Material.KELP_PLANT, Material.BUBBLE_COLUMN, Material.LAVA);

    private final PowodzPlugin plugin;
    private final Random rnd = new Random();
    private final Map<UUID, Kolejka> kolejki = new HashMap<>();
    private long tick = 0;

    private static final class Kolejka {
        final ArrayDeque<long[]> q = new ArrayDeque<>();
        final Set<Long> czeka = new HashSet<>();
    }

    public Woda(PowodzPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- zdarzenia

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naPlyniecie(BlockFromToEvent e) {
        if (!plugin.ust().fizyka) return;
        Block b = e.getBlock();
        if (b.getType() != Material.WATER) return;
        e.setCancelled(true);
        zaplanuj(b.getWorld(), b.getX(), b.getY(), b.getZ());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naZmianePoziomu(FluidLevelChangeEvent e) {
        if (!plugin.ust().fizyka) return;
        Block b = e.getBlock();
        if (b.getType() != Material.WATER) return;
        // gra chce, żeby woda bez źródła zanikła – u nas warstwy zostają
        e.setCancelled(true);
        zaplanuj(b.getWorld(), b.getX(), b.getY(), b.getZ());
    }

    @EventHandler
    public void naWyladowanieSwiata(WorldUnloadEvent e) {
        kolejki.remove(e.getWorld().getUID());
    }

    // ---------------------------------------------------------------- kolejka

    public void zaplanuj(World w, int x, int y, int z) {
        Kolejka k = kolejki.computeIfAbsent(w.getUID(), u -> new Kolejka());
        long klucz = klucz(x, y, z);
        if (k.czeka.add(klucz)) k.q.add(new long[]{klucz, tick + OPOZNIENIE});
    }

    private void zaplanujOkolice(Block b) {
        World w = b.getWorld();
        zaplanuj(w, b.getX(), b.getY(), b.getZ());
        for (BlockFace f : OKOLICA) zaplanuj(w, b.getX() + f.getModX(), b.getY() + f.getModY(), b.getZ() + f.getModZ());
    }

    /** Wywoływane co tick. */
    public void tick() {
        tick++;
        if (!plugin.ust().fizyka) {
            kolejki.clear();
            return;
        }
        int limit = plugin.ust().limitNaTick;
        for (World w : plugin.getServer().getWorlds()) {
            Kolejka k = kolejki.get(w.getUID());
            if (k == null) continue;
            int zrobione = 0;
            while (!k.q.isEmpty() && k.q.peek()[1] <= tick && zrobione < limit) {
                long klucz = k.q.poll()[0];
                k.czeka.remove(klucz);
                obsluz(w, kluczX(klucz), kluczY(klucz), kluczZ(klucz));
                zrobione++;
            }
        }
    }

    public int wKolejce() {
        int n = 0;
        for (Kolejka k : kolejki.values()) n += k.q.size();
        return n;
    }

    // ---------------------------------------------------------------- fizyka

    private void obsluz(World w, int x, int y, int z) {
        Block b = blok(w, x, y, z);
        // wodę w blokach zalanych (np. schody, płoty) zostawiamy grze
        if (b == null || b.getType() != Material.WATER) return;
        int ile = ilosc(b);
        if (ile <= 0) return;

        // 1. spływanie w dół
        Block dol = blok(w, x, y - 1, z);
        if (dol != null) {
            if (plugin.odplywy().jest(dol)) {
                // odpływ połyka wodę stojącą na nim
                ustaw(b, 0);
                return;
            }
            if (pomiesci(dol)) {
                int ileDol = ilosc(dol);
                int ruch = Math.min(ile, 8 - ileDol);
                if (ruch > 0) {
                    ustaw(dol, ileDol + ruch);
                    ustaw(b, ile - ruch);
                    return;
                }
            }
        }

        // 2. wyrównywanie na boki (w losowej kolejności)
        BlockFace[] boki = BOKI.clone();
        for (int i = boki.length - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            BlockFace t = boki[i]; boki[i] = boki[j]; boki[j] = t;
        }
        int start = ile;
        for (BlockFace d : boki) {
            if (ile <= 0) break;
            Block obok = blok(w, x + d.getModX(), y, z + d.getModZ());
            if (obok == null || !pomiesci(obok)) continue;
            int ileObok = ilosc(obok);
            // przelewamy, gdy różnica >= 2, albo gdy obok jest krawędź (pusto pod spodem) –
            // wtedy nawet ostatnia warstwa spływa, np. do kanału
            boolean krawedz = ileObok == 0 && maMiejscePodSpodem(obok);
            if (ile - ileObok >= 2 || (krawedz && ile >= 1)) {
                ustaw(obok, ileObok + 1);
                ile--;
            }
        }

        // 3. nic się nie przelało – szukamy spadku (np. kanału) w zasięgu ZASIEG bloków
        if (ile == start) {
            BlockFace najlepszy = null;
            int najblizej = Integer.MAX_VALUE;
            for (BlockFace d : boki) {
                int k = odlegloscDoSpadku(b, d);
                if (k < najblizej) { najblizej = k; najlepszy = d; }
            }
            if (najlepszy != null) {
                Block obok = blok(w, x + najlepszy.getModX(), y, z + najlepszy.getModZ());
                if (obok != null) {
                    int ileObok = ilosc(obok);
                    if (ileObok < ile) {
                        ustaw(obok, ileObok + 1);
                        ile--;
                    }
                }
            }
        }
        if (ile != start) ustaw(b, ile);
    }

    /** Ile bloków w danym kierunku jest najbliższe miejsce, gdzie woda może spaść (MAX_VALUE = brak). */
    private int odlegloscDoSpadku(Block b, BlockFace d) {
        World w = b.getWorld();
        for (int k = 1; k <= ZASIEG; k++) {
            Block p = blok(w, b.getX() + d.getModX() * k, b.getY(), b.getZ() + d.getModZ() * k);
            if (p == null || !pomiesci(p)) return Integer.MAX_VALUE;
            if (maMiejscePodSpodem(p)) return k;
        }
        return Integer.MAX_VALUE;
    }

    private boolean maMiejscePodSpodem(Block b) {
        Block pod = blok(b.getWorld(), b.getX(), b.getY() - 1, b.getZ());
        if (pod == null) return false;
        if (plugin.odplywy().jest(pod)) return true;
        return pomiesci(pod) && ilosc(pod) < 8;
    }

    /** Blok, jeśli jego chunk jest wczytany i wysokość mieści się w świecie; inaczej null. */
    public static Block blok(World w, int x, int y, int z) {
        if (y < w.getMinHeight() || y >= w.getMaxHeight()) return null;
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return null;
        return w.getBlockAt(x, y, z);
    }

    /** Ilość wody w bloku (0..8). */
    public static int ilosc(Block b) {
        if (b.getType() != Material.WATER) return 0;
        if (!(b.getBlockData() instanceof Levelled l)) return 8;
        int poziom = l.getLevel();
        if (poziom == 0 || poziom >= 8) return 8; // źródło albo spadająca woda
        return 8 - poziom;
    }

    /** Czy woda może wejść do tego bloku (powietrze, trawa, kwiaty, inna woda). */
    public static boolean pomiesci(Block b) {
        Material m = b.getType();
        if (m == Material.WATER) return true;
        if (b.isEmpty()) return true;
        if (Z_WODA.contains(m)) return false;
        BlockData d = b.getBlockData();
        if (d instanceof Waterlogged wl && wl.isWaterlogged()) return false;
        return b.isReplaceable();
    }

    /** Ustawia blok wody o podanej ilości (0 = powietrze) i planuje przeliczenie okolicy. */
    public void ustaw(Block b, int ile) {
        BlockData nowy;
        if (ile <= 0) {
            if (b.getType() != Material.WATER) return;
            nowy = Material.AIR.createBlockData();
        } else {
            Levelled l = (Levelled) Material.WATER.createBlockData();
            l.setLevel(ile >= 8 ? 0 : 8 - ile);
            nowy = l;
        }
        if (b.getBlockData().equals(nowy)) return;
        b.setBlockData(nowy, true);
        zaplanujOkolice(b);
    }

    // ---------------------------------------------------------------- pozycja <-> long

    private static long klucz(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private static int kluczX(long k) { return (int) (k >> 38); }
    private static int kluczY(long k) { return (int) (k << 52 >> 52); }
    private static int kluczZ(long k) { return (int) (k << 26 >> 38); }
}
