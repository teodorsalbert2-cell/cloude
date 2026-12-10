package pl.powodz;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Odpływ: woskowana miedziana krata z nazwą „Odpływ”. Co pół sekundy zabiera wodę z bloków nad sobą
 * i obok siebie. Pozycje odpływów są zapisane w danych chunka, więc zwykłe miedziane kraty nie działają.
 */
public final class Odplywy implements Listener {
    public static final Material BLOK = Material.WAXED_COPPER_GRATE;
    private static final BlockFace[] SSIE = {BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private final PowodzPlugin plugin;
    private final NamespacedKey kluczPrzedmiotu;
    private final NamespacedKey kluczChunka;
    private final NamespacedKey kluczReceptury;
    /** Wczytane odpływy: świat -> pozycje (x, y, z spakowane w long). */
    private final Map<UUID, Set<Long>> odplywy = new HashMap<>();

    public Odplywy(PowodzPlugin plugin) {
        this.plugin = plugin;
        this.kluczPrzedmiotu = new NamespacedKey(plugin, "odplyw");
        this.kluczChunka = new NamespacedKey(plugin, "odplywy");
        this.kluczReceptury = new NamespacedKey(plugin, "odplyw");
    }

    public ItemStack przedmiot(int ilosc) {
        ItemStack it = new ItemStack(BLOK, ilosc);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text("Odpływ", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(Component.text("Połyka wodę, która na niego spłynie.", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        m.getPersistentDataContainer().set(kluczPrzedmiotu, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    private boolean toOdplyw(ItemStack it) {
        if (it == null || it.getType() != BLOK || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(kluczPrzedmiotu, PersistentDataType.BYTE);
    }

    public void zarejestrujRecepture() {
        plugin.getServer().removeRecipe(kluczReceptury);
        ShapedRecipe r = new ShapedRecipe(kluczReceptury, przedmiot(2));
        r.shape("I I", " H ", "I I");
        r.setIngredient('I', Material.IRON_BARS);
        r.setIngredient('H', Material.HOPPER);
        plugin.getServer().addRecipe(r);
    }

    public void wyrejestrujRecepture() {
        plugin.getServer().removeRecipe(kluczReceptury);
    }

    /** Wczytuje odpływy z chunków, które już są wczytane (np. po /reload). */
    public void wczytajWszystkie() {
        for (World w : plugin.getServer().getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) wczytaj(c);
        }
    }

    public boolean jest(Block b) {
        if (b.getType() != BLOK) return false;
        Set<Long> s = odplywy.get(b.getWorld().getUID());
        return s != null && s.contains(klucz(b.getX(), b.getY(), b.getZ()));
    }

    public int ile() {
        int n = 0;
        for (Set<Long> s : odplywy.values()) n += s.size();
        return n;
    }

    /** Co 10 ticków: zabiera wodę znad i z boków każdego odpływu. */
    public void tick() {
        if (!plugin.ust().fizyka) return;
        for (World w : plugin.getServer().getWorlds()) {
            Set<Long> s = odplywy.get(w.getUID());
            if (s == null || s.isEmpty()) continue;
            Iterator<Long> it = s.iterator();
            List<Block> zabrane = new ArrayList<>();
            while (it.hasNext()) {
                long k = it.next();
                Block b = Woda.blok(w, kluczX(k), kluczY(k), kluczZ(k));
                if (b == null) continue;
                if (b.getType() != BLOK) { // ktoś go podmienił komendą
                    it.remove();
                    zapiszChunk(b.getChunk());
                    continue;
                }
                for (BlockFace f : SSIE) {
                    Block p = Woda.blok(w, b.getX() + f.getModX(), b.getY() + f.getModY(), b.getZ() + f.getModZ());
                    if (p != null && Woda.ilosc(p) > 0) zabrane.add(p);
                }
            }
            for (Block p : zabrane) plugin.woda().ustaw(p, 0);
        }
    }

    // ---------------------------------------------------------------- zdarzenia

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void naPostawienie(BlockPlaceEvent e) {
        if (!toOdplyw(e.getItemInHand())) return;
        Block b = e.getBlockPlaced();
        odplywy.computeIfAbsent(b.getWorld().getUID(), u -> new HashSet<>()).add(klucz(b.getX(), b.getY(), b.getZ()));
        zapiszChunk(b.getChunk());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naZniszczenie(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!jest(b)) return;
        usun(b);
        e.setDropItems(false);
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) {
            Location l = b.getLocation().add(0.5, 0.5, 0.5);
            b.getWorld().dropItemNaturally(l, przedmiot(1));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naWybuch(EntityExplodeEvent e) {
        wybuch(e.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naWybuchBloku(BlockExplodeEvent e) {
        wybuch(e.blockList());
    }

    private void wybuch(List<Block> bloki) {
        // odpływy są odporne na wybuchy (żeby nie zamieniały się w zwykłe kraty)
        bloki.removeIf(this::jest);
    }

    @EventHandler(ignoreCancelled = true)
    public void naTloki(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) if (jest(b)) { e.setCancelled(true); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void naTloki(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) if (jest(b)) { e.setCancelled(true); return; }
    }

    @EventHandler
    public void naWczytanieChunka(ChunkLoadEvent e) {
        wczytaj(e.getChunk());
    }

    @EventHandler
    public void naWyladowanieChunka(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();
        Set<Long> s = odplywy.get(c.getWorld().getUID());
        if (s == null) return;
        s.removeIf(k -> (kluczX(k) >> 4) == c.getX() && (kluczZ(k) >> 4) == c.getZ());
    }

    // ---------------------------------------------------------------- zapis w chunku

    private void wczytaj(Chunk c) {
        long[] t = c.getPersistentDataContainer().get(kluczChunka, PersistentDataType.LONG_ARRAY);
        if (t == null || t.length == 0) return;
        Set<Long> s = odplywy.computeIfAbsent(c.getWorld().getUID(), u -> new HashSet<>());
        for (long k : t) s.add(k);
    }

    private void usun(Block b) {
        Set<Long> s = odplywy.get(b.getWorld().getUID());
        if (s != null) s.remove(klucz(b.getX(), b.getY(), b.getZ()));
        zapiszChunk(b.getChunk());
    }

    private void zapiszChunk(Chunk c) {
        Set<Long> s = odplywy.getOrDefault(c.getWorld().getUID(), Set.of());
        List<Long> wChunku = new ArrayList<>();
        for (long k : s) if ((kluczX(k) >> 4) == c.getX() && (kluczZ(k) >> 4) == c.getZ()) wChunku.add(k);
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        if (wChunku.isEmpty()) {
            pdc.remove(kluczChunka);
        } else {
            long[] t = new long[wChunku.size()];
            for (int i = 0; i < t.length; i++) t[i] = wChunku.get(i);
            pdc.set(kluczChunka, PersistentDataType.LONG_ARRAY, t);
        }
    }

    private static long klucz(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private static int kluczX(long k) { return (int) (k >> 38); }
    private static int kluczY(long k) { return (int) (k << 52 >> 52); }
    private static int kluczZ(long k) { return (int) (k << 26 >> 38); }
}
