package pl.tboty.bot;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import pl.tboty.AfkHook;

/** Auto-klik: zielony beton w slocie 38 i gwiazda Netheru (tylko przy AFK) - 1:1 jak pl.easybot.bot.Green. */
public final class Green {
    private static final Rule CONCRETE = new Rule("Zielony beton", 38, 0, false, "green_concrete", "lime_concrete");
    private static final Rule STAR = new Rule("Gwiazda Netheru", -1, 36, true, "nether_star");
    private static final Map<Bot, String> DUMPED = new WeakHashMap<>();

    private Green() {
    }

    public static void check(Bot bot) {
        Bot.Window w = window(bot);
        if (w == null) {
            return;
        }
        try {
            dump(bot, w);
        } catch (Throwable t) {
            return;
        }
        try {
            CONCRETE.check(bot, w);
        } catch (Throwable ignored) {
        }
        try {
            STAR.check(bot, w);
        } catch (Throwable ignored) {
        }
    }

    private static void dump(Bot bot, Bot.Window w) {
        ItemStack[] slots = w.slots();
        if (slots == null) {
            return;
        }
        int end = slots.length >= 36 ? slots.length - 36 : slots.length;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < end; i++) {
            String id = Bot.itemId(slots[i]);
            if (id != null) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(i + 1).append('=').append(id);
            }
        }
        String key = w.id() + "|" + sb;
        synchronized (DUMPED) {
            if (key.equals(DUMPED.get(bot))) {
                return;
            }
            DUMPED.put(bot, key);
        }
        if (sb.length() != 0) {
            bot.log("[GUI " + end + " slotow] " + sb);
        }
    }

    static Bot.Window window(Bot bot) {
        Bot.Inventory inv = bot.inventory();
        return inv == null ? null : inv.window();
    }

    private static final class Rule {
        final String name;
        final int slot;
        final int size;
        final boolean afkOnly;
        final String[] items;
        final Map<Bot, long[]> last = new WeakHashMap<>();

        Rule(String name, int slot, int size, boolean afkOnly, String... items) {
            this.name = name;
            this.slot = slot;
            this.size = size;
            this.afkOnly = afkOnly;
            this.items = items;
        }

        int find(Bot.Window w) {
            ItemStack[] slots = w.slots();
            if (slots == null) {
                return -1;
            }
            int end = slots.length >= 36 ? slots.length - 36 : slots.length;
            if (this.size != 0 && this.size != end) {
                return -1;
            }
            int from = this.slot < 0 ? 0 : this.slot;
            int to = this.slot < 0 ? end - 1 : this.slot;
            for (int i = from; i <= to && i < end; i++) {
                String id = Bot.itemId(slots[i]);
                if (id != null) {
                    for (String it : this.items) {
                        if (it.equals(id)) {
                            return i;
                        }
                    }
                }
            }
            return -1;
        }

        void check(Bot bot, Bot.Window w) {
            if (this.afkOnly && !AfkHook.on()) {
                return;
            }
            int s = this.find(w);
            if (s < 0) {
                return;
            }
            int id = w.id();
            long now = System.currentTimeMillis();
            synchronized (this.last) {
                long[] l = this.last.get(bot);
                if (l != null && l[0] == id && l[2] == s && now - l[1] < 1500L) {
                    return;
                }
                this.last.put(bot, new long[]{id, now, s});
            }
            Worker.TIMER.schedule(() -> this.fire(bot, id, s), 150 + ThreadLocalRandom.current().nextInt(250), TimeUnit.MILLISECONDS);
        }

        void fire(Bot bot, int id, int s) {
            try {
                Bot.Window w = window(bot);
                if (w == null || w.id() != id || this.find(w) != s) {
                    return;
                }
                bot.click(s, 0, true);
                if (this.afkOnly) {
                    AfkHook.starClicked(bot);
                }
                bot.log("[Bot] " + this.name + " - klikam slot " + (s + 1) + ".");
            } catch (Throwable ignored) {
            }
        }
    }
}
