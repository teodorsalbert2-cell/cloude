package pl.powodz;

import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Ustawienia z config.yml. */
public final class Ustawienia {
    public static final String[] BLOTO_NAZWY = {"burza", "zawsze", "nigdy"};

    public boolean fizyka;
    public int deszcz;
    public int parowanie;
    public int promien;
    public int erozja;
    /** 0 = przy burzy, 1 = zawsze, 2 = nigdy. */
    public int bloto;
    public int limitNaTick;
    private final Set<String> swiaty = new HashSet<>();

    public void wczytaj(FileConfiguration c) {
        fizyka = c.getBoolean("fizyka", true);
        deszcz = ogranicz(c.getInt("deszcz", 8), 0, 1000);
        parowanie = ogranicz(c.getInt("parowanie", 2), 0, 1000);
        promien = ogranicz(c.getInt("promien", 64), 1, 128);
        erozja = ogranicz(c.getInt("erozja", 10), 0, 1000);
        bloto = blotoZNazwy(c.getString("bloto", "burza"));
        limitNaTick = ogranicz(c.getInt("limit-na-tick", 4000), 100, 100000);
        swiaty.clear();
        List<String> lista = c.getStringList("swiaty");
        for (String s : lista) swiaty.add(s.toLowerCase(Locale.ROOT));
    }

    public void zapisz(FileConfiguration c) {
        c.set("fizyka", fizyka);
        c.set("deszcz", deszcz);
        c.set("parowanie", parowanie);
        c.set("promien", promien);
        c.set("erozja", erozja);
        c.set("bloto", BLOTO_NAZWY[bloto]);
    }

    /** Czy deszcz, parowanie i erozja działają w tym świecie. */
    public boolean pogodaW(World w) {
        if (w.getEnvironment() != World.Environment.NORMAL) return false;
        return swiaty.isEmpty() || swiaty.contains(w.getName().toLowerCase(Locale.ROOT));
    }

    public static int blotoZNazwy(String s) {
        if (s == null) return 0;
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "zawsze", "1" -> 1;
            case "nigdy", "2" -> 2;
            default -> 0;
        };
    }

    private static int ogranicz(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
