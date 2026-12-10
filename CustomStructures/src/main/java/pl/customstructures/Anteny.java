package pl.customstructures;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.BoundingBox;

/**
 * Zasięg telefonów: anteny (struktura antena_nadawcza) są wykrywane, gdy wczytuje się chunk,
 * w którym stoją, i zapamiętywane w telefon.yml. Zasięg zależy od odległości do najbliższego masztu.
 */
public final class Anteny implements Listener {

    private final CustomStructuresPlugin plugin;
    private Structure antena;

    public Anteny(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        String ns = plugin.locator().namespace();
        antena = RegistryAccess.registryAccess().getRegistry(RegistryKey.STRUCTURE)
                .get(new NamespacedKey(ns, "antena_nadawcza"));
        if (antena == null) {
            plugin.getLogger().warning("Brak struktury " + ns + ":antena_nadawcza – telefony nie będą miały zasięgu"
                    + " (chyba że telefon.zasieg-anteny = 0).");
            return;
        }
        for (World w : plugin.getServer().getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) sprawdz(c);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void naWczytanieChunka(ChunkLoadEvent e) {
        sprawdz(e.getChunk());
    }

    private void sprawdz(Chunk c) {
        if (antena == null) return;
        for (GeneratedStructure gs : c.getWorld().getStructures(c.getX(), c.getZ(), antena)) {
            BoundingBox b = gs.getBoundingBox();
            int x = (int) Math.floor(b.getCenterX());
            int z = (int) Math.floor(b.getCenterZ());
            if (plugin.poczta().dodajAntene(c.getWorld().getUID(), x, z)) {
                plugin.getLogger().info("Wykryto antenę nadawczą (" + c.getWorld().getName() + ") – telefony mają tam zasięg.");
            }
        }
    }

    public int promien() {
        return Math.max(0, plugin.getConfig().getInt("telefon.zasieg-anteny", 600));
    }

    /** Zasięg 0–4 kreski w danym miejscu. Gdy zasieg-anteny = 0, zasięg jest wszędzie. */
    public int kreski(Location l) {
        int r = promien();
        if (r == 0) return 4;
        if (l.getWorld() == null) return 0;
        double d = plugin.poczta().najblizszaAntena(l.getWorld().getUID(), l.getX(), l.getZ());
        if (d < 0 || d > r) return 0;
        return Math.max(1, 4 - (int) (d * 4 / (r + 1)));
    }

    public static String pasek(int kreski) {
        return "▮".repeat(kreski) + "▯".repeat(4 - kreski);
    }
}
