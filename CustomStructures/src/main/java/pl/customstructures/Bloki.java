package pl.customstructures;

import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Postawione urządzenia: komputery, serwery i kable. Pozycje są zapisane w danych chunka,
 * więc zwykłe craftery, obserwatory i łańcuchy nie są urządzeniami.
 */
public final class Bloki implements Listener {

    public static final String KOMPUTER = "komputer";
    public static final String SERWER = "serwer";
    public static final String KABEL = "kabel";
    private static final String[] TYPY = {KOMPUTER, SERWER, KABEL};
    private static final BlockFace[] SASIEDZI = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH,
            BlockFace.EAST, BlockFace.WEST};

    /** Łańcuch w 1.21.9+ nazywa się iron_chain, wcześniej chain – szukamy po nazwie, żeby jeden jar działał wszędzie. */
    public static final Material LANCUCH = Material.matchMaterial("IRON_CHAIN") != null
            ? Material.matchMaterial("IRON_CHAIN") : Material.matchMaterial("CHAIN");

    private final CustomStructuresPlugin plugin;
    private final Map<String, NamespacedKey> klucze = new HashMap<>();
    /** typ -> świat -> pozycje. */
    private final Map<String, Map<UUID, Set<Long>>> pozycje = new HashMap<>();

    public Bloki(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
        // "komputery" – ten sam klucz co w 1.9–1.11, więc stare komputery dalej działają
        klucze.put(KOMPUTER, new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "komputery"));
        klucze.put(SERWER, new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "serwery"));
        klucze.put(KABEL, new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "kable"));
        for (String t : TYPY) pozycje.put(t, new HashMap<>());
    }

    public static Material material(String typ) {
        return switch (typ) {
            case KOMPUTER -> Telefon.KOMPUTER;
            case SERWER -> Telefon.SERWER;
            default -> LANCUCH;
        };
    }

    public void start() {
        for (World w : plugin.getServer().getWorlds()) for (Chunk c : w.getLoadedChunks()) wczytaj(c);
    }

    // ---------------------------------------------------------------- zapytania

    /** Typ urządzenia w tym bloku albo null. */
    public String typ(Block b) {
        if (b == null) return null;
        for (String t : TYPY) if (jest(b, t)) return t;
        return null;
    }

    public boolean jest(Block b, String typ) {
        if (b == null || b.getType() != material(typ)) return false;
        Set<Long> s = pozycje.get(typ).get(b.getWorld().getUID());
        return s != null && s.contains(klucz(b.getX(), b.getY(), b.getZ()));
    }

    /** Pozycje danego typu w świecie (tylko wczytane chunki) jako [x, y, z]. */
    public List<int[]> lista(World w, String typ) {
        List<int[]> out = new ArrayList<>();
        for (long k : pozycje.get(typ).getOrDefault(w.getUID(), Set.of())) out.add(new int[]{kx(k), ky(k), kz(k)});
        return out;
    }

    private static Block blok(World w, int x, int y, int z) {
        if (y < w.getMinHeight() || y >= w.getMaxHeight() || !w.isChunkLoaded(x >> 4, z >> 4)) return null;
        return w.getBlockAt(x, y, z);
    }

    /**
     * Przeszukuje sieć kabli zaczynając od bloku start (komputer albo serwer).
     * Zwraca liczbę urządzeń szukanego typu, do których prowadzą kable (albo które stoją tuż obok).
     */
    public int polaczone(Block start, String szukany, int maxKabli) {
        World w = start.getWorld();
        Set<Long> odwiedzone = new HashSet<>();
        Set<Long> znalezione = new HashSet<>();
        ArrayDeque<Block> kolejka = new ArrayDeque<>();
        kolejka.add(start);
        odwiedzone.add(klucz(start.getX(), start.getY(), start.getZ()));
        while (!kolejka.isEmpty()) {
            Block b = kolejka.poll();
            for (BlockFace f : SASIEDZI) {
                Block n = blok(w, b.getX() + f.getModX(), b.getY() + f.getModY(), b.getZ() + f.getModZ());
                if (n == null) continue;
                long k = klucz(n.getX(), n.getY(), n.getZ());
                if (jest(n, szukany)) {
                    znalezione.add(k);
                } else if (jest(n, KABEL) && odwiedzone.size() < maxKabli && odwiedzone.add(k)) {
                    kolejka.add(n);
                }
            }
        }
        return znalezione.size();
    }

    // ---------------------------------------------------------------- zdarzenia

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void naPostawienie(BlockPlaceEvent e) {
        String typ = plugin.telefon().typ(e.getItemInHand());
        if (typ == null || !pozycje.containsKey(typ)) return;
        Block b = e.getBlockPlaced();
        if (b.getType() != material(typ)) return;
        pozycje.get(typ).computeIfAbsent(b.getWorld().getUID(), u -> new HashSet<>()).add(klucz(b.getX(), b.getY(), b.getZ()));
        zapisz(b.getChunk(), typ);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naZniszczenie(BlockBreakEvent e) {
        Block b = e.getBlock();
        String typ = typ(b);
        if (typ == null) return;
        usun(b, typ);
        e.setDropItems(false);
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) {
            b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), plugin.telefon().przedmiot(typ, 1));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naWybuch(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> typ(b) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naWybuchBloku(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> typ(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void naTlok(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) if (typ(b) != null) { e.setCancelled(true); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void naTlok(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) if (typ(b) != null) { e.setCancelled(true); return; }
    }

    @EventHandler
    public void naWczytanieChunka(ChunkLoadEvent e) {
        wczytaj(e.getChunk());
    }

    @EventHandler
    public void naWyladowanieChunka(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();
        for (String t : TYPY) {
            Set<Long> s = pozycje.get(t).get(c.getWorld().getUID());
            if (s != null) s.removeIf(k -> (kx(k) >> 4) == c.getX() && (kz(k) >> 4) == c.getZ());
        }
    }

    // ---------------------------------------------------------------- zapis w chunku

    private void wczytaj(Chunk c) {
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        for (String t : TYPY) {
            long[] tab = pdc.get(klucze.get(t), PersistentDataType.LONG_ARRAY);
            if (tab == null || tab.length == 0) continue;
            Set<Long> s = pozycje.get(t).computeIfAbsent(c.getWorld().getUID(), u -> new HashSet<>());
            for (long k : tab) s.add(k);
        }
    }

    private void usun(Block b, String typ) {
        Set<Long> s = pozycje.get(typ).get(b.getWorld().getUID());
        if (s != null) s.remove(klucz(b.getX(), b.getY(), b.getZ()));
        zapisz(b.getChunk(), typ);
    }

    private void zapisz(Chunk c, String typ) {
        List<Long> w = new ArrayList<>();
        for (long k : pozycje.get(typ).getOrDefault(c.getWorld().getUID(), Set.of())) {
            if ((kx(k) >> 4) == c.getX() && (kz(k) >> 4) == c.getZ()) w.add(k);
        }
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        if (w.isEmpty()) pdc.remove(klucze.get(typ));
        else pdc.set(klucze.get(typ), PersistentDataType.LONG_ARRAY, w.stream().mapToLong(Long::longValue).toArray());
    }

    static long klucz(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    static int kx(long k) { return (int) (k >> 38); }
    static int ky(long k) { return (int) (k << 52 >> 52); }
    static int kz(long k) { return (int) (k << 26 >> 38); }
}
