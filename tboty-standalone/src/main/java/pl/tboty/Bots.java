package pl.tboty;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import pl.tboty.bot.Bot;
import pl.tboty.bot.Text;
import pl.tboty.bot.Worker;

/**
 * Lista botów i ich uruchamianie - port pl.easybot.EasyBotClient.
 * Config: easybot.txt (address=, count=, nick=..., password=, view_distance=, language=).
 */
public final class Bots {
    public static final int MAX_BOTS = 500;
    public static final long STAGGER = Long.getLong("tboty.stagger", 40000L);
    /** Tylko do testów: -Dtboty.noPause=true wyłącza 120-180 s przerwy po każdym 3. bocie. */
    private static final boolean NO_PAUSE = Boolean.getBoolean("tboty.noPause");
    public static final Bot[] bots = new Bot[MAX_BOTS];
    public static final String[] nicks = new String[MAX_BOTS];
    static final long[] queued = new long[MAX_BOTS];
    public static volatile int count = 1;
    /** Maks. liczba botów (w trybie moda mniejsza - wg pamięci Minecrafta). */
    public static volatile int limit = MAX_BOTS;
    /** Przerwa (s) między botami przy wysyłaniu "Do wszystkich". */
    public static volatile int chatDelay = 10;
    public static volatile String address = "localhost";
    /** Hasło do /register i /login - tylko w configu (easybot.txt: password=...). */
    public static volatile String password = "";
    public static volatile int viewDistance = 3;

    private Bots() {
    }

    private static Path config() {
        return Paths.file("easybot.txt");
    }

    public static void start() {
        load();
        Worker.TIMER.scheduleAtFixedRate(Bots::tick, 50L, 50L, TimeUnit.MILLISECONDS);
    }

    /** Co 50 ms (jak END_CLIENT_TICK): wpuszcza boty, których czas nadszedł. */
    private static void tick() {
        try {
            long now = System.currentTimeMillis();
            synchronized (Bots.class) {
                for (int i = 0; i < MAX_BOTS; i++) {
                    if (queued[i] != 0L && now >= queued[i]) {
                        queued[i] = 0L;
                        if (i < count && (bots[i] == null || !bots[i].active())) {
                            bots[i] = new Bot(nicks[i], address, i);
                        }
                    }
                }
            }
            for (int i = 0; i < MAX_BOTS; i++) {
                Bot b = bots[i];
                if (b != null && b.active()) {
                    b.scheduleTick();
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public static synchronized boolean setQueued(int i, long at) {
        if (i >= 0 && i < MAX_BOTS) {
            queued[i] = at;
            return true;
        }
        return false;
    }

    public static boolean queued(int i) {
        return queued[i] > 0L;
    }

    public static boolean busy(int i) {
        return queued(i) || bots[i] != null && bots[i].active();
    }

    public static int online() {
        int n = 0;
        for (int i = 0; i < count; i++) {
            if (bots[i] != null && bots[i].state() == Bot.State.PLAY) {
                n++;
            }
        }
        return n;
    }

    public static boolean blocked() {
        return count > 1 && address.toLowerCase(Locale.ROOT).contains("mimi");
    }

    public static String problem() {
        if (address.isBlank()) {
            return "Wpisz adres serwera";
        } else if (blocked()) {
            return "Na ten serwer tylko 1 bot";
        } else if (password == null || password.isBlank()) {
            return "Wpisz hasło do /register i /login (pole Hasło)";
        }
        for (int i = 0; i < count; i++) {
            if (!busy(i)) {
                String n = nicks[i] == null ? "" : nicks[i];
                String who = count > 1 ? "Bot " + (i + 1) + ": " : "";
                if (n.length() < 3 || n.length() > 16) {
                    return who + "nick musi mieć 3-16 znaków";
                }
                for (int j = 0; j < count; j++) {
                    if (j != i && n.equalsIgnoreCase(nicks[j])) {
                        return who + "nick się powtarza";
                    }
                }
            }
        }
        return null;
    }

    public static boolean hasIdle() {
        for (int i = 0; i < count; i++) {
            if (!busy(i)) {
                return true;
            }
        }
        return false;
    }

    public static boolean canLaunch() {
        return problem() == null && hasIdle();
    }

    /** Każdy kolejny bot co 40 s, po każdym 3. botcie dodatkowo 120-180 s przerwy. */
    public static synchronized void launch() {
        if (canLaunch()) {
            long at = System.currentTimeMillis();
            for (int i = 0; i < count; i++) {
                if (!busy(i)) {
                    queued[i] = at;
                    at += STAGGER;
                    if (!NO_PAUSE) {
                        at = (1 - Math.min((i + 1) % 3, 1)) * (ThreadLocalRandom.current().nextInt(60001) + 120000) + at;
                    }
                }
            }
            save();
        }
    }

    public static synchronized void disconnectAll() {
        for (int i = 0; i < MAX_BOTS; i++) {
            queued[i] = 0L;
            if (bots[i] != null && bots[i].active()) {
                bots[i].disconnect();
            }
        }
    }

    /** Nicki z moda (ModImport): ustawia liczbę botów i nicki; boty na serwerze zostają. Zwraca ile pominięto. */
    public static synchronized int importNicks(List<String> list) {
        int n = (int) Math.max(1, Math.min(list.size(), limit)), skipped = 0;
        if (n > count) {
            setCount(n);
        }
        for (int i = 0; i < n; i++) {
            if (busy(i) && !list.get(i).equalsIgnoreCase(nicks[i])) {
                skipped++;
                continue;
            }
            nicks[i] = list.get(i);
        }
        if (n < count) {
            setCount(n);
        }
        save();
        return skipped;
    }

    public static synchronized void setCount(int n) {
        n = (int) Math.max(1, Math.min(n, limit));
        for (int i = n; i < MAX_BOTS; i++) {
            queued[i] = 0L;
            if (bots[i] != null && bots[i].active()) {
                bots[i].disconnect();
            }
        }
        count = n;
        fillNicks();
    }

    static void fillNicks() {
        String first = nicks[0] == null ? "" : nicks[0];
        String base = first.replaceAll("\\d+$", "");
        if (base.length() < 2) {
            base = "Bot";
        }
        for (int i = 1; i < count; i++) {
            if (nicks[i] == null || nicks[i].isEmpty()) {
                String num = String.valueOf(i + 1);
                nicks[i] = base.substring(0, Math.min(base.length(), 16 - num.length())) + num;
            }
        }
        if (nicks[0] == null) {
            nicks[0] = "";
        }
    }

    static void load() {
        try {
            if (Files.exists(config())) {
                List<String> lines = Files.readAllLines(config(), StandardCharsets.UTF_8);
                int nick = 0;
                for (String line : lines) {
                    line = line.strip();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq < 0) {
                        nicks[0] = line;
                        continue;
                    }
                    String key = line.substring(0, eq).strip();
                    String value = line.substring(eq + 1).strip();
                    switch (key) {
                        case "address" -> address = value;
                        case "count" -> count = (int) Math.max(1, Math.min(Integer.parseInt(value), MAX_BOTS));
                        case "nick" -> {
                            if (nick < MAX_BOTS) {
                                nicks[nick++] = value;
                            }
                        }
                        case "password" -> password = value;
                        case "view_distance" -> viewDistance = Math.max(2, Math.min(32, Integer.parseInt(value)));
                        case "chat_delay" -> chatDelay = Math.max(0, Math.min(600, Integer.parseInt(value)));
                        case "language" -> Text.language = value.toLowerCase(Locale.ROOT);
                        default -> {
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        fillNicks();
        if (!Files.exists(config())) {
            save();
        }
    }

    public static synchronized void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# TBoty - ustawienia (można edytować ręcznie, przy wyłączonym programie)");
        lines.add("# password      - hasło, którym boty robią /register i /login");
        lines.add("# view_distance - zasięg widzenia wysyłany do serwera (mniej = mniej RAM)");
        lines.add("# language      - język tłumaczeń komunikatów serwera (pl_pl / en_us)");
        lines.add("# chat_delay    - przerwa w sekundach między botami przy \"Do wszystkich\"");
        lines.add("address=" + address);
        lines.add("count=" + count);
        lines.add("password=" + (password == null ? "" : password));
        lines.add("view_distance=" + viewDistance);
        lines.add("language=" + Text.language);
        lines.add("chat_delay=" + chatDelay);
        for (int i = 0; i < count; i++) {
            lines.add("nick=" + (nicks[i] == null ? "" : nicks[i]));
        }
        try {
            Files.write(config(), lines, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
