package pl.customstructures;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Skrzynki wiadomości graczy (telefon i komputer) oraz znane anteny.
 * Zapis w plugins/CustomStructures/telefon.yml.
 */
public final class Poczta {

    /** Jedna wiadomość. */
    public static final class Wiadomosc {
        public final String od;
        public final String tresc;
        public final long czas;
        public boolean nowa;

        Wiadomosc(String od, String tresc, long czas, boolean nowa) {
            this.od = od;
            this.tresc = tresc;
            this.czas = czas;
            this.nowa = nowa;
        }
    }

    private static final int MAX_W_SKRZYNCE = 50;

    private final CustomStructuresPlugin plugin;
    private final File plik;
    private final Map<UUID, List<Wiadomosc>> skrzynki = new HashMap<>();
    /** Świat (UUID) -> lista środków anten [x, z]. */
    private final Map<UUID, List<int[]>> anteny = new HashMap<>();

    public Poczta(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
        this.plik = new File(plugin.getDataFolder(), "telefon.yml");
    }

    public void wczytaj() {
        skrzynki.clear();
        anteny.clear();
        if (!plik.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(plik);
        ConfigurationSection s = y.getConfigurationSection("skrzynki");
        if (s != null) {
            for (String id : s.getKeys(false)) {
                List<Wiadomosc> lista = new ArrayList<>();
                for (Map<?, ?> m : s.getMapList(id)) {
                    lista.add(new Wiadomosc(String.valueOf(m.get("od")), String.valueOf(m.get("tresc")),
                            m.get("czas") instanceof Number n ? n.longValue() : 0L,
                            Boolean.TRUE.equals(m.get("nowa"))));
                }
                try {
                    skrzynki.put(UUID.fromString(id), lista);
                } catch (IllegalArgumentException ignored) {
                    // uszkodzony wpis – pomijamy
                }
            }
        }
        ConfigurationSection a = y.getConfigurationSection("anteny");
        if (a != null) {
            for (String id : a.getKeys(false)) {
                List<int[]> lista = new ArrayList<>();
                for (String xz : a.getStringList(id)) {
                    String[] p = xz.split(",");
                    if (p.length != 2) continue;
                    try {
                        lista.add(new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())});
                    } catch (NumberFormatException ignored) {
                        // pomijamy
                    }
                }
                try {
                    anteny.put(UUID.fromString(id), lista);
                } catch (IllegalArgumentException ignored) {
                    // pomijamy
                }
            }
        }
    }

    public void zapisz() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, List<Wiadomosc>> e : skrzynki.entrySet()) {
            List<Map<String, Object>> lista = new ArrayList<>();
            for (Wiadomosc w : e.getValue()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("od", w.od);
                m.put("tresc", w.tresc);
                m.put("czas", w.czas);
                m.put("nowa", w.nowa);
                lista.add(m);
            }
            y.set("skrzynki." + e.getKey(), lista);
        }
        for (Map.Entry<UUID, List<int[]>> e : anteny.entrySet()) {
            List<String> lista = new ArrayList<>();
            for (int[] xz : e.getValue()) lista.add(xz[0] + "," + xz[1]);
            y.set("anteny." + e.getKey(), lista);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(plik);
        } catch (IOException ex) {
            plugin.getLogger().warning("Nie udało się zapisać telefon.yml: " + ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- wiadomości

    public void dodaj(UUID odbiorca, String od, String tresc, boolean nowa) {
        List<Wiadomosc> lista = skrzynki.computeIfAbsent(odbiorca, u -> new ArrayList<>());
        lista.add(new Wiadomosc(od, tresc, System.currentTimeMillis(), nowa));
        while (lista.size() > MAX_W_SKRZYNCE) lista.remove(0);
        zapisz();
    }

    public int nowe(UUID gracz) {
        int n = 0;
        for (Wiadomosc w : skrzynki.getOrDefault(gracz, List.of())) if (w.nowa) n++;
        return n;
    }

    /** Ostatnie wiadomości (najstarsza pierwsza); oznacza je jako przeczytane. */
    public List<Wiadomosc> odczytaj(UUID gracz, int ile) {
        List<Wiadomosc> lista = skrzynki.getOrDefault(gracz, List.of());
        List<Wiadomosc> wynik = new ArrayList<>(lista.subList(Math.max(0, lista.size() - ile), lista.size()));
        boolean zmiana = false;
        for (Wiadomosc w : lista) {
            if (w.nowa) { w.nowa = false; zmiana = true; }
        }
        if (zmiana) zapisz();
        return wynik;
    }

    // ---------------------------------------------------------------- anteny

    public boolean dodajAntene(UUID swiat, int x, int z) {
        List<int[]> lista = anteny.computeIfAbsent(swiat, u -> new ArrayList<>());
        for (int[] xz : lista) if (Math.abs(xz[0] - x) <= 16 && Math.abs(xz[1] - z) <= 16) return false;
        lista.add(new int[]{x, z});
        zapisz();
        return true;
    }

    /** Odległość (w poziomie) do najbliższej znanej anteny albo -1. */
    public double najblizszaAntena(UUID swiat, double x, double z) {
        double best = -1;
        for (int[] xz : anteny.getOrDefault(swiat, List.of())) {
            double dx = xz[0] + 0.5 - x, dz = xz[1] + 0.5 - z;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (best < 0 || d < best) best = d;
        }
        return best;
    }

    public int ileAnten() {
        int n = 0;
        for (List<int[]> l : anteny.values()) n += l.size();
        return n;
    }
}
