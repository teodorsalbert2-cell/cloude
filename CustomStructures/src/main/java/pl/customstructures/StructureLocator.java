package pl.customstructures;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.generator.structure.Structure;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.StructureSearchResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Wyszukiwanie struktur z datapacka. Bukkitowe locate musi działać na głównym wątku,
 * więc obciążenie jest rozkładane: w każdym ticku sprawdzanych jest tylko kilka typów
 * struktur, a promień wyszukiwania jest ograniczony w configu.
 */
public final class StructureLocator {

    public record Found(NamespacedKey key, int x, int z, int distance) {
    }

    private final CustomStructuresPlugin plugin;
    private final Map<UUID, BukkitTask> running = new HashMap<>();

    public StructureLocator(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
    }

    public String namespace() {
        return plugin.getConfig().getString("szukanie.przestrzen-nazw", "cs").toLowerCase(Locale.ROOT);
    }

    /** Wszystkie struktury z rejestru, które pochodzą z naszego datapacka. */
    public List<Structure> customStructures() {
        String ns = namespace();
        List<Structure> list = new ArrayList<>();
        for (Structure structure : RegistryAccess.registryAccess().getRegistry(RegistryKey.STRUCTURE)) {
            NamespacedKey key = keyOf(structure);
            if (key != null && key.getNamespace().equals(ns)) {
                list.add(structure);
            }
        }
        list.sort(Comparator.comparing(s -> String.valueOf(keyOf(s))));
        return list;
    }

    /** Struktura po kluczu (wieza_maga, cs:wieza_maga) albo po polskiej nazwie bez spacji (wieża_maga / WiezaMaga). */
    public Structure find(String typed) {
        String t = simplify(typed.contains(":") ? typed.substring(typed.indexOf(':') + 1) : typed);
        for (Structure st : customStructures()) {
            NamespacedKey key = keyOf(st);
            if (simplify(key.getKey()).equals(t) || simplify(displayName(key)).equals(t)) {
                return st;
            }
        }
        return null;
    }

    private static String simplify(String s) {
        String n = java.text.Normalizer.normalize(s.replace('ł', 'l').replace('Ł', 'L'), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public static NamespacedKey keyOf(Structure structure) {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.STRUCTURE).getKey(structure);
    }

    public boolean isSearching(UUID searcher) {
        return running.containsKey(searcher);
    }

    /**
     * Szuka najbliższej struktury każdego typu wokół {@code origin}; wynik (posortowany po odległości,
     * przycięty do limitu z configu) trafia do {@code callback} na głównym wątku.
     */
    public boolean search(UUID searcher, Location origin, Consumer<List<Found>> callback) {
        if (running.containsKey(searcher)) {
            return false;
        }
        World world = origin.getWorld();
        int radius = Math.max(1, plugin.getConfig().getInt("szukanie.promien-chunkow", 100));
        int perTick = Math.max(1, plugin.getConfig().getInt("szukanie.typow-na-tick", 1));
        int limit = Math.max(1, plugin.getConfig().getInt("szukanie.limit-wynikow", 15));
        Location from = origin.clone();
        Deque<Structure> queue = new ArrayDeque<>(customStructures());
        List<Found> results = new ArrayList<>();

        BukkitRunnable runnable = new BukkitRunnable() {
            @Override
            public void run() {
                for (int i = 0; i < perTick && !queue.isEmpty(); i++) {
                    Structure structure = queue.poll();
                    try {
                        StructureSearchResult result = world.locateNearestStructure(from, structure, radius, false);
                        if (result != null) {
                            Location loc = result.getLocation();
                            double dx = loc.getX() - from.getX();
                            double dz = loc.getZ() - from.getZ();
                            int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
                            results.add(new Found(keyOf(structure), loc.getBlockX(), loc.getBlockZ(), dist));
                        }
                    } catch (Exception e) {
                        plugin.getLogger().warning("Błąd szukania struktury " + keyOf(structure) + ": " + e.getMessage());
                    }
                }
                if (queue.isEmpty()) {
                    cancel();
                    running.remove(searcher);
                    results.sort(Comparator.comparingInt(Found::distance));
                    callback.accept(results.size() > limit ? new ArrayList<>(results.subList(0, limit)) : results);
                }
            }
        };
        running.put(searcher, runnable.runTaskTimer(plugin, 1L, 1L));
        return true;
    }

    public void cancelAll() {
        running.values().forEach(BukkitTask::cancel);
        running.clear();
    }

    /** Polska nazwa struktury z configu albo czytelna wersja klucza. */
    public String displayName(NamespacedKey key) {
        String name = plugin.getConfig().getString("nazwy-struktur." + key.getKey());
        if (name != null && !name.isBlank()) {
            return name;
        }
        String[] parts = key.getKey().replace('/', ' ').replace('_', ' ').split(" ");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }
}
