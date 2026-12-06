package pl.tboty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import pl.tboty.bot.Bot;
import pl.tboty.bot.Worker;

/** Auto AFK: 5 s po wejściu /afk, ponawiane co 12 s (max 3x) aż bot kliknie gwiazdę Netheru. */
public final class AfkHook {
    private static volatile boolean on;
    private static final Map<Bot, long[]> STATE = new WeakHashMap<>();
    private static boolean started;

    private AfkHook() {
    }

    public static boolean on() {
        return on;
    }

    private static Path file() {
        return Paths.file("easybot_afk.txt");
    }

    public static synchronized void start() {
        if (!started) {
            started = true;
            try {
                on = Files.exists(file()) && Files.readString(file()).trim().equals("1");
            } catch (Throwable ignored) {
            }
            Worker.TIMER.scheduleWithFixedDelay(AfkHook::tick, 1L, 1L, TimeUnit.SECONDS);
        }
    }

    public static void toggle() {
        on = !on;
        synchronized (STATE) {
            STATE.clear();
        }
        try {
            Files.writeString(file(), on ? "1" : "0");
        } catch (Throwable ignored) {
        }
    }

    public static void starClicked(Bot bot) {
        synchronized (STATE) {
            long[] s = STATE.get(bot);
            if (s != null) {
                s[3] = 1L;
            }
        }
    }

    private static void tick() {
        try {
            if (!on) {
                return;
            }
            long now = System.currentTimeMillis();
            for (Bot b : Bots.bots) {
                if (b == null) {
                    continue;
                }
                boolean play = b.state() == Bot.State.PLAY;
                synchronized (STATE) {
                    long[] s = STATE.get(b);
                    if (!play) {
                        STATE.remove(b);
                        continue;
                    }
                    if (s == null) {
                        STATE.put(b, new long[]{now, 0L, 0L, 0L});
                        continue;
                    }
                    if (s[3] == 1L || s[1] >= 3L || now - s[0] < 5000L || s[1] > 0L && now - s[2] < 12000L) {
                        continue;
                    }
                    s[1]++;
                    s[2] = now;
                }
                b.chat("/afk");
            }
        } catch (Throwable ignored) {
        }
    }
}
