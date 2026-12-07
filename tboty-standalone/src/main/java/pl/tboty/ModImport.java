package pl.tboty;

import pl.tboty.panel.PanelServer;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Przenosi nicki z moda (config/easybot.txt i easybot_used_100k.txt z .minecraft) do TBoty.exe.
 * Uruchamiane z "Importuj nicki z moda.bat" (można też przeciągnąć na niego plik easybot.txt albo folder config).
 * Gdy TBoty działa, import robi działający program (przez lokalny sygnał), żeby nic nie nadpisał.
 */
public final class ModImport {
    static final String CMD = "TBOTY-IMPORT";

    private ModImport() {
    }

    public static void main(String[] args) {
        try {
            main0(args);
        } catch (Throwable t) {
            System.out.println("Błąd: " + t);
            t.printStackTrace(System.out);
        }
    }

    private static void main0(String[] args) {
        System.out.println("TBoty - import nicków z moda");
        System.out.println();
        Path cfg = find(args.length > 0 ? String.join(" ", args).replace("\"", "").strip() : null);
        if (cfg == null) {
            System.out.println("Nie znalazłem pliku easybot.txt z moda.");
            System.out.println("Przeciągnij plik easybot.txt (z folderu .minecraft\\config) na ten plik .bat.");
            return;
        }
        System.out.println("Plik moda: " + cfg);
        try (Socket s = new Socket(InetAddress.getLoopbackAddress(), PanelServer.PORT)) {
            s.setSoTimeout(15000);
            s.getOutputStream().write((CMD + "\t" + cfg + "\n").getBytes(StandardCharsets.UTF_8));
            s.getOutputStream().flush();
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println(line);
            }
            return;
        } catch (Exception notRunning) {
            // TBoty nie działa - import bezpośrednio do plików
        }
        Bots.load();
        for (String l : run(cfg)) {
            System.out.println(l);
        }
    }

    /** Właściwy import (w działającym programie albo bez niego). Zwraca opis dla użytkownika. */
    public static synchronized List<String> run(Path cfg) {
        List<String> out = new ArrayList<>();
        List<String> nicks = new ArrayList<>();
        int count = -1;
        try {
            for (String line : Files.readAllLines(cfg, StandardCharsets.UTF_8)) {
                line = line.strip();
                int eq = line.indexOf('=');
                if (line.startsWith("#") || eq < 0) {
                    continue;
                }
                String k = line.substring(0, eq).strip(), v = line.substring(eq + 1).strip();
                if (k.equals("count")) {
                    try {
                        count = Integer.parseInt(v);
                    } catch (NumberFormatException ignored) {
                    }
                } else if (k.equals("nick")) {
                    nicks.add(v);
                }
            }
        } catch (Exception e) {
            out.add("Nie da się odczytać " + cfg + ": " + e.getMessage());
            return out;
        }
        if (count > 0 && nicks.size() > count) {
            nicks = new ArrayList<>(nicks.subList(0, count));
        }
        nicks.removeIf(n -> !n.matches("[A-Za-z0-9_]{3,16}"));
        Set<String> uniq = new LinkedHashSet<>();
        for (String n : nicks) {
            if (uniq.stream().noneMatch(n::equalsIgnoreCase)) {
                uniq.add(n);
            }
        }
        nicks = new ArrayList<>(uniq);
        if (nicks.isEmpty()) {
            out.add("W configu moda nie ma nicków.");
            return out;
        }
        int skipped = Bots.importNicks(nicks);
        out.add("Przeniesiono nicków: " + nicks.size() + " (liczba botów: " + Bots.count + ")");
        if (skipped > 0) {
            out.add("Uwaga: " + skipped + " botów jest teraz na serwerze - ich nicki zmienią się dopiero po rozłączeniu.");
        }
        int used = NameGen.importUsed(cfg.resolveSibling("easybot_used_100k.txt"), nicks);
        out.add("Lista użytych nicków (Losuj nie da ich drugi raz): +" + used);
        out.add("Gotowe - nicki są w dane\\easybot.txt.");
        return out;
    }

    /** Najnowszy easybot.txt moda z typowych launcherów albo null. */
    public static Path findAuto() {
        return find(null);
    }

    /** easybot.txt moda: podana ścieżka, albo najnowszy z typowych launcherów. */
    private static Path find(String given) {
        if (given != null && !given.isEmpty()) {
            Path p = Path.of(given);
            if (Files.isDirectory(p)) {
                for (Path c : new Path[]{p.resolve("easybot.txt"), p.resolve("config/easybot.txt"), p.resolve(".minecraft/config/easybot.txt"), p.resolve("minecraft/config/easybot.txt")}) {
                    if (Files.isRegularFile(c)) {
                        return c;
                    }
                }
                return null;
            }
            return Files.isRegularFile(p) ? p : null;
        }
        List<Path> found = new ArrayList<>();
        if (Main.MOD) { // TBoty jako mod: config moda leży w tym samym Minecrafcie
            Path own = Path.of("config", "easybot.txt").toAbsolutePath();
            if (Files.isRegularFile(own)) {
                return own;
            }
        }
        String appdata = System.getenv("APPDATA"), home = System.getProperty("user.home");
        List<Path> roots = new ArrayList<>();
        if (appdata != null) {
            Path a = Path.of(appdata);
            roots.add(a.resolve(".minecraft"));
            for (String l : new String[]{"PrismLauncher/instances", "MultiMC/instances", "PolyMC/instances", "ModrinthApp/profiles",
                    "com.modrinth.theseus/profiles", ".minecraft/versions", ".tlauncher/legacy/Minecraft/game/versions", "ATLauncher/instances", "gdlauncher_next/instances"}) {
                instances(a.resolve(l), roots);
            }
        }
        if (home != null) {
            Path h = Path.of(home);
            roots.add(h.resolve(".minecraft"));
            instances(h.resolve("curseforge/minecraft/Instances"), roots);
        }
        for (Path r : roots) {
            for (Path c : new Path[]{r.resolve("config/easybot.txt"), r.resolve(".minecraft/config/easybot.txt"), r.resolve("minecraft/config/easybot.txt")}) {
                if (Files.isRegularFile(c) && !found.contains(c)) {
                    found.add(c);
                }
            }
        }
        if (found.isEmpty()) {
            return null;
        }
        found.sort(Comparator.comparingLong(ModImport::mtime).reversed());
        if (found.size() > 1) {
            System.out.println("Znalezione configi moda (biorę najnowszy):");
            for (Path f : found) {
                System.out.println("  " + f);
            }
        }
        return found.get(0);
    }

    private static void instances(Path dir, List<Path> roots) {
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isDirectory).forEach(roots::add);
        } catch (Exception ignored) {
        }
    }

    private static long mtime(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (Exception e) {
            return 0;
        }
    }
}
