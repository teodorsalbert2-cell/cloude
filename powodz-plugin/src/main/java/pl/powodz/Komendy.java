package pl.powodz;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Komenda /powodz. */
public final class Komendy implements TabExecutor {
    private static final List<String> POD = List.of("pomoc", "status", "burza", "deszcz", "slonce", "sila", "parowanie",
            "promien", "erozja", "bloto", "fizyka", "osusz", "odplyw", "przeladuj");

    private final PowodzPlugin plugin;

    public Komendy(PowodzPlugin plugin) {
        this.plugin = plugin;
    }

    private static void info(CommandSender s, String tekst) {
        s.sendMessage(Component.text("[Powódź] ", NamedTextColor.BLUE).append(Component.text(tekst, NamedTextColor.GRAY)));
    }

    private static void blad(CommandSender s, String tekst) {
        s.sendMessage(Component.text("[Powódź] ", NamedTextColor.BLUE).append(Component.text(tekst, NamedTextColor.RED)));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String pod = a.length == 0 ? "pomoc" : a[0].toLowerCase(Locale.ROOT);
        Ustawienia u = plugin.ust();
        switch (pod) {
            case "status" -> status(s);
            case "burza" -> pogoda(s, a, true, true);
            case "deszcz" -> pogoda(s, a, true, false);
            case "slonce", "słońce" -> pogoda(s, a, false, false);
            case "sila", "siła" -> liczba(s, a, 0, 1000, v -> u.deszcz = v, "Siła deszczu");
            case "parowanie" -> liczba(s, a, 0, 1000, v -> u.parowanie = v, "Parowanie");
            case "promien", "promień" -> liczba(s, a, 1, 128, v -> u.promien = v, "Promień");
            case "erozja" -> {
                if (a.length >= 2 && a[1].equalsIgnoreCase("wylacz")) {
                    u.erozja = 0;
                    plugin.zapiszUstawienia();
                    info(s, "Erozja wyłączona.");
                } else liczba(s, a, 0, 1000, v -> u.erozja = v, "Erozja");
            }
            case "bloto", "błoto" -> {
                if (a.length < 2) { blad(s, "Użycie: /powodz bloto burza|zawsze|nigdy"); return true; }
                u.bloto = Ustawienia.blotoZNazwy(a[1]);
                plugin.zapiszUstawienia();
                info(s, "Błotnista woda: " + Ustawienia.BLOTO_NAZWY[u.bloto]);
            }
            case "fizyka" -> {
                if (a.length < 2 || !(a[1].equalsIgnoreCase("wlacz") || a[1].equalsIgnoreCase("wylacz"))) {
                    blad(s, "Użycie: /powodz fizyka wlacz|wylacz");
                    return true;
                }
                u.fizyka = a[1].equalsIgnoreCase("wlacz");
                plugin.zapiszUstawienia();
                info(s, "Skończona fizyka wody: " + (u.fizyka ? "włączona" : "wyłączona"));
            }
            case "osusz" -> osusz(s, a);
            case "odplyw", "odpływ" -> odplyw(s, a);
            case "przeladuj" -> {
                plugin.przeladuj();
                info(s, "Wczytano config.yml.");
            }
            default -> pomoc(s);
        }
        return true;
    }

    private void pomoc(CommandSender s) {
        String[] linie = {
                "/powodz status – obecne ustawienia",
                "/powodz burza [sekundy] – wielka burza (woda rośnie 3x, błoto, erozja)",
                "/powodz deszcz [sekundy] – zwykły deszcz",
                "/powodz slonce [sekundy] – koniec opadów, woda paruje",
                "/powodz sila <krople> – siła deszczu (domyślnie 8)",
                "/powodz erozja <siła>|wylacz – porywanie bloków przy rzece (domyślnie 10)",
                "/powodz bloto burza|zawsze|nigdy – kiedy rzeka jest błotnista",
                "/powodz parowanie <ile> – parowanie przy słońcu (domyślnie 2)",
                "/powodz promien <bloki> – zasięg deszczu wokół gracza",
                "/powodz fizyka wlacz|wylacz – skończona fizyka wody",
                "/powodz osusz [promień] – usuń wodę powyżej poziomu morza wokół Ciebie",
                "/powodz odplyw [ilość] [gracz] – daj odpływy",
                "/powodz przeladuj – wczytaj ponownie config.yml"};
        s.sendMessage(Component.text("=== Powódź – komendy ===", NamedTextColor.BLUE, TextDecoration.BOLD));
        for (String l : linie) s.sendMessage(Component.text(l, NamedTextColor.AQUA));
    }

    private World swiat(CommandSender s) {
        if (s instanceof Entity e) return e.getWorld();
        return plugin.getServer().getWorlds().get(0);
    }

    private void status(CommandSender s) {
        Ustawienia u = plugin.ust();
        World w = swiat(s);
        String pogoda = w.hasStorm() && w.isThundering() ? "BURZA" : w.hasStorm() ? "deszcz" : "słońce";
        info(s, "pogoda: " + pogoda + ", fizyka: " + (u.fizyka ? "wł." : "wył.")
                + ", deszcz: " + u.deszcz + ", erozja: " + u.erozja + ", parowanie: " + u.parowanie
                + ", promień: " + u.promien + ", błoto: " + Ustawienia.BLOTO_NAZWY[u.bloto]
                + ", nurt: " + plugin.erozja().nurt().name().toLowerCase(Locale.ROOT)
                + ", w kolejce: " + plugin.woda().wKolejce() + ", odpływy: " + plugin.odplywy().ile());
    }

    private void pogoda(CommandSender s, String[] a, boolean deszcz, boolean burza) {
        int sekundy = 600;
        if (a.length >= 2) {
            Integer v = parsuj(a[1], 1, 100000);
            if (v == null) { blad(s, "Podaj liczbę sekund 1–100000."); return; }
            sekundy = v;
        }
        World w = swiat(s);
        int t = sekundy * 20;
        if (deszcz) {
            w.setStorm(true);
            w.setThundering(burza);
            w.setWeatherDuration(t);
            w.setThunderDuration(t);
        } else {
            w.setStorm(false);
            w.setThundering(false);
            w.setClearWeatherDuration(t);
        }
        info(s, burza ? "Nadciąga wielka burza na " + sekundy + " s!"
                : deszcz ? "Zaczyna padać na " + sekundy + " s." : "Wychodzi słońce.");
    }

    private void liczba(CommandSender s, String[] a, int min, int max, IntConsumer ustaw, String nazwa) {
        Integer v = a.length >= 2 ? parsuj(a[1], min, max) : null;
        if (v == null) { blad(s, nazwa + ": podaj liczbę " + min + "–" + max + "."); return; }
        ustaw.accept(v);
        plugin.zapiszUstawienia();
        info(s, nazwa + " = " + v);
    }

    private void osusz(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { blad(s, "Tę komendę może wpisać tylko gracz."); return; }
        int r = 32;
        if (a.length >= 2) {
            Integer v = parsuj(a[1], 1, 64);
            if (v == null) { blad(s, "Promień: 1–64."); return; }
            r = v;
        }
        World w = p.getWorld();
        Location l = p.getLocation();
        int morze = w.getSeaLevel(); // usuwamy wodę od tego Y w górę
        int usunieto = 0;
        for (int x = l.getBlockX() - r; x <= l.getBlockX() + r; x++) {
            for (int z = l.getBlockZ() - r; z <= l.getBlockZ() + r; z++) {
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                int gora = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                for (int y = gora; y >= morze; y--) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getType() == Material.WATER) {
                        b.setType(Material.AIR, false);
                        usunieto++;
                    }
                }
            }
        }
        info(s, "Osuszono " + usunieto + " bloków wody (promień " + r + ").");
    }

    private void odplyw(CommandSender s, String[] a) {
        int ilosc = 1;
        if (a.length >= 2) {
            Integer v = parsuj(a[1], 1, 64);
            if (v == null) { blad(s, "Ilość: 1–64."); return; }
            ilosc = v;
        }
        Player cel;
        if (a.length >= 3) {
            cel = plugin.getServer().getPlayerExact(a[2]);
            if (cel == null) { blad(s, "Nie ma takiego gracza: " + a[2]); return; }
        } else if (s instanceof Player p) {
            cel = p;
        } else {
            blad(s, "Podaj gracza: /powodz odplyw <ilość> <gracz>");
            return;
        }
        cel.getInventory().addItem(plugin.odplywy().przedmiot(ilosc))
                .values().forEach(reszta -> cel.getWorld().dropItemNaturally(cel.getLocation(), reszta));
        info(s, "Dano " + ilosc + " odpływ(ów) graczowi " + cel.getName() + ".");
    }

    private static Integer parsuj(String t, int min, int max) {
        try {
            int v = Integer.parseInt(t);
            return v < min || v > max ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> opcje = new ArrayList<>();
        if (a.length == 1) opcje.addAll(POD);
        else if (a.length == 2) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "bloto" -> opcje.addAll(List.of("burza", "zawsze", "nigdy"));
                case "fizyka" -> opcje.addAll(List.of("wlacz", "wylacz"));
                case "erozja" -> opcje.addAll(List.of("wylacz", "10"));
                case "burza", "deszcz", "slonce" -> opcje.addAll(List.of("60", "300", "600"));
                case "osusz" -> opcje.addAll(List.of("16", "32", "64"));
                case "odplyw" -> opcje.addAll(List.of("1", "16", "64"));
                default -> { }
            }
        } else if (a.length == 3 && a[0].equalsIgnoreCase("odplyw")) {
            for (Player p : plugin.getServer().getOnlinePlayers()) opcje.add(p.getName());
        }
        String start = a[a.length - 1].toLowerCase(Locale.ROOT);
        opcje.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(start));
        return opcje;
    }
}
