package pl.tboty.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import pl.tboty.AfkHook;
import pl.tboty.Bots;
import pl.tboty.NameGen;
import pl.tboty.bot.Bot;
import pl.tboty.bot.Text;
import pl.tboty.proxy.ProxyEntry;
import pl.tboty.proxy.Proxies;

/**
 * Dane i akcje dla panelu, który wygląda i działa jak okno bota z moda (BotScreen):
 * kafelki z konsolami, główne okno, zakładka "GUI bota" i "Proxy".
 */
final class Screen {
    private Screen() {
    }

    // ------------------------------------------------------------------ stan

    static String state(Map<String, String> q) {
        int count = Math.min(Bots.count, Bots.MAX_BOTS);
        int sel = PanelServer.clampInt(q.getOrDefault("sel", "0"), 0, 0, Math.max(0, count - 1));
        int tab = PanelServer.clampInt(q.getOrDefault("tab", "0"), 0, 0, 2);
        StringBuilder sb = new StringBuilder(4096);
        sb.append("{\"addr\":").append(PanelServer.js(Bots.address))
                .append(",\"count\":").append(count)
                .append(",\"afk\":").append(AfkHook.on())
                .append(",\"online\":").append(Bots.online())
                .append(",\"canLaunch\":").append(Bots.canLaunch())
                .append(",\"canRoll\":").append(NameGen.canRoll())
                .append(",\"hasPw\":").append(Bots.password != null && !Bots.password.isBlank())
                .append(",\"waiting\":").append(ChatQueue.waiting());
        boolean anyBusy = false;
        StringBuilder states = new StringBuilder();
        StringBuilder nicks = new StringBuilder();
        for (int i = 0; i < count; i++) {
            Bot b = Bots.bots[i];
            anyBusy |= Bots.busy(i);
            states.append(Bots.queued(i) ? 'q' : b == null ? '-' : switch (b.state()) {
                case CONNECTING -> 'c';
                case LOGIN -> 'l';
                case CONFIG -> 'f';
                case PLAY -> 'p';
                case OFFLINE -> 'o';
            });
            if (i > 0) {
                nicks.append(',');
            }
            nicks.append(PanelServer.js(Bots.nicks[i] == null ? "" : Bots.nicks[i]));
        }
        sb.append(",\"anyBusy\":").append(anyBusy).append(",\"states\":\"").append(states).append("\",\"nicks\":[").append(nicks).append(']');
        String problem = Bots.problem();
        boolean typed = Bots.nicks[0] != null && !Bots.nicks[0].isEmpty() || count > 1;
        sb.append(",\"problem\":").append(problem != null && typed && Bots.hasIdle() ? PanelServer.js(problem) : "null");

        // status w nagłówku (jak BotScreen.status)
        Bot bot = Bots.bots[sel];
        Bot.State st = bot == null ? Bot.State.OFFLINE : bot.state();
        String label = bot == null ? (Bots.queued(sel) ? "W kolejce" : "Brak bota") : st.label;
        if (bot != null && st == Bot.State.PLAY) {
            long s = bot.onlineMillis() / 1000L;
            label += String.format(Locale.ROOT, " · %d:%02d", s / 60L, s % 60L);
            String pos = bot.position();
            if (pos != null) {
                label += " · " + pos;
            }
        }
        if (count > 1) {
            label = "Online " + Bots.online() + "/" + count + " · " + (sel + 1) + ": " + label;
        }
        sb.append(",\"status\":").append(PanelServer.js(label))
                .append(",\"window\":").append(bot != null && st == Bot.State.PLAY && bot.inventory().window() != null);

        // konsole kafelków (tylko widoczne i tylko gdy się zmieniły)
        sb.append(",\"tiles\":{");
        int from = PanelServer.clampInt(q.getOrDefault("from", "0"), 0, 0, Math.max(0, count - 1));
        int to = PanelServer.clampInt(q.getOrDefault("to", "-1"), -1, -1, count - 1);
        Map<Integer, Integer> known = new java.util.HashMap<>();
        for (String kv : q.getOrDefault("tv", "").split(",")) {
            int c = kv.indexOf(':');
            if (c > 0) {
                try {
                    known.put(Integer.parseInt(kv.substring(0, c)), Integer.parseInt(kv.substring(c + 1)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        boolean first = true;
        if (tab == 0) {
            for (int i = from; i <= to; i++) {
                Bot b = Bots.bots[i];
                int v = b == null ? -1 : b.version() * 31 + System.identityHashCode(b) % 1000;
                Integer k = known.get(i);
                if (k != null && k == v) {
                    continue;
                }
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append('"').append(i).append("\":{\"v\":").append(v).append(",\"l\":[");
                if (b != null) {
                    List<Bot.Line> lines = b.lines();
                    int start = i == sel ? 0 : Math.max(0, lines.size() - 80);
                    for (int j = start; j < lines.size(); j++) {
                        Bot.Line l = lines.get(j);
                        if (j > start) {
                            sb.append(',');
                        }
                        sb.append('[').append(l.time()).append(',').append(PanelServer.js(l.text())).append(']');
                    }
                }
                sb.append("]}");
            }
        }
        sb.append('}');

        // główne okno: wszystkie boty naraz
        if (tab == 0 && count > 1) {
            long sig = count;
            for (int i = 0; i < count; i++) {
                Bot b = Bots.bots[i];
                sig = sig * 31L + (b == null ? 0 : System.identityHashCode(b) + b.version());
            }
            String sigS = Long.toString(sig);
            sb.append(",\"msig\":\"").append(sigS).append('"');
            if (!sigS.equals(q.get("msig"))) {
                List<long[]> idx = new ArrayList<>();
                List<String> texts = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    Bot b = Bots.bots[i];
                    if (b != null) {
                        List<Bot.Line> lines = b.lines();
                        for (int j = Math.max(0, lines.size() - 400); j < lines.size(); j++) {
                            Bot.Line l = lines.get(j);
                            idx.add(new long[]{l.time(), texts.size()});
                            texts.add(l.text());
                            names.add(b.name);
                        }
                    }
                }
                idx.sort((p, r) -> Long.compare(p[0], r[0]));
                sb.append(",\"main\":[");
                for (int j = Math.max(0, idx.size() - 400); j < idx.size(); j++) {
                    long[] e = idx.get(j);
                    if (j > Math.max(0, idx.size() - 400)) {
                        sb.append(',');
                    }
                    sb.append('[').append(e[0]).append(',').append(PanelServer.js(names.get((int) e[1]))).append(',')
                            .append(PanelServer.js(texts.get((int) e[1]))).append(']');
                }
                sb.append(']');
            }
        }

        if (tab == 1) {
            sb.append(",\"inv\":").append(bot != null && st == Bot.State.PLAY ? inventory(bot) : "null");
        }
        if (tab == 2) {
            sb.append(",\"proxy\":").append(proxy(count));
        }
        return sb.append('}').toString();
    }

    private static void item(StringBuilder sb, ItemStack s) {
        if (Bot.empty(s)) {
            sb.append("null");
            return;
        }
        boolean glint = s.getDataComponentsPatch() != null
                && s.getDataComponentsPatch().get(org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes.ENCHANTMENTS) != null;
        sb.append('[').append(PanelServer.js(Bot.itemId(s))).append(',').append(PanelServer.js(Text.strip(Bot.itemName(s, null))))
                .append(',').append(s.getAmount()).append(',').append(glint ? 1 : 0)
                .append(',').append(Text.base().containsKey("item.minecraft." + Bot.itemId(s)) ? 0 : 1).append(']');
    }

    private static void items(StringBuilder sb, ItemStack[] arr) {
        sb.append('[');
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            item(sb, arr[i]);
        }
        sb.append(']');
    }

    private static String inventory(Bot b) {
        Bot.Inventory inv = b.inventory();
        StringBuilder sb = new StringBuilder(2048);
        sb.append("{\"sel\":").append(inv.selected()).append(",\"using\":").append(inv.using()).append(",\"cursor\":");
        item(sb, inv.cursor());
        sb.append(",\"player\":");
        items(sb, inv.player());
        sb.append(",\"window\":");
        Bot.Window w = inv.window();
        if (w == null) {
            sb.append("null");
        } else {
            Component title = w.title();
            sb.append("{\"title\":").append(PanelServer.js(title == null ? "" : Text.strip(Text.plain(title))))
                    .append(",\"type\":").append(PanelServer.js(w.type() == null ? "" : w.type().name().toLowerCase(Locale.ROOT)))
                    .append(",\"slots\":");
            if (w.slots() == null) {
                sb.append("null");
            } else {
                items(sb, w.slots());
            }
            sb.append('}');
        }
        return sb.append('}').toString();
    }

    private static String proxy(int count) {
        Proxies.reload();
        StringBuilder sb = new StringBuilder(4096);
        synchronized (Proxies.class) {
            sb.append("{\"n\":").append(Proxies.list.size())
                    .append(",\"per\":").append(Proxies.perProxy)
                    .append(",\"require\":").append(Proxies.requireProxy)
                    .append(",\"type\":").append(PanelServer.js(Proxies.type.name().toLowerCase(Locale.ROOT)))
                    .append(",\"bad\":").append(Proxies.badLines)
                    .append(",\"any\":").append(Proxies.anyConfigured())
                    .append(",\"rows\":[");
            for (int i = 0; i < count; i++) {
                Bot b = Bots.bots[i];
                String nick = b != null && b.name != null && !b.name.isEmpty() ? b.name
                        : Bots.nicks[i] != null && !Bots.nicks[i].isEmpty() ? Bots.nicks[i] : null;
                ProxyEntry p = Proxies.pick(i, nick);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append('[').append(PanelServer.js(nick)).append(',').append(p == null ? "null" : PanelServer.js(p.toString()))
                        .append(',').append(PanelServer.js(Proxies.status.get(i))).append(',').append(Boolean.TRUE.equals(Proxies.statusOk.get(i)))
                        .append(',').append(b != null).append(']');
            }
        }
        return sb.append("]}").toString();
    }

    // ------------------------------------------------------------------ akcje

    /** Zwraca null, jeśli to nie jest akcja okna bota. */
    static String action(String name, Map<String, String> p) {
        switch (name) {
            case "addr" -> {
                Bots.address = p.getOrDefault("v", "").strip();
                Bots.save();
                return "";
            }
            case "nick" -> {
                int i = PanelServer.slot(p);
                String v = p.getOrDefault("v", "");
                if (!v.matches("[A-Za-z0-9_]{0,16}")) {
                    return "Nick: tylko litery, cyfry i _ (max 16)";
                }
                synchronized (Bots.class) {
                    if (!Bots.busy(i)) {
                        Bots.nicks[i] = v;
                        Bots.save();
                    }
                }
                return "";
            }
            case "clearAll" -> {
                for (int i = 0; i < Bots.count; i++) {
                    if (Bots.bots[i] != null) {
                        Bots.bots[i].clear();
                    }
                }
                return "";
            }
            case "throwAllBots" -> {
                for (int i = 0; i < Bots.count; i++) {
                    Bot b = Bots.bots[i];
                    if (b != null && b.state() == Bot.State.PLAY) {
                        b.throwAll();
                    }
                }
                return "Wszystkie boty wyrzucają ekwipunek";
            }
            case "chatDelay" -> {
                Bots.chatDelay = PanelServer.clampInt(p.get("v"), Bots.chatDelay, 0, 600);
                Bots.save();
                return "";
            }
            case "say" -> {
                String text = p.getOrDefault("text", "");
                if (text.isBlank()) {
                    return "Pusta wiadomość";
                }
                if ("1".equals(p.get("all"))) {
                    boolean sent = false;
                    int n = Bots.count, from = Math.floorMod(PanelServer.clampInt(p.get("from"), 0, 0, Bots.MAX_BOTS), Math.max(1, n));
                    for (int k = 0; k < n; k++) {
                        int i = (from + k) % n; // od zaznaczonego (zielonego) bota, po kolei, potem od początku
                        Bot b = Bots.bots[i];
                        if (b != null && b.state() == Bot.State.PLAY) {
                            ChatQueue.queue(i, text);
                            sent = true;
                        }
                    }
                    return sent ? "ok" : "Żaden bot nie jest online";
                }
                Bot b = Bots.bots[PanelServer.slot(p)];
                if (b == null || b.state() != Bot.State.PLAY) {
                    return "Bot nie jest online";
                }
                b.chat(text);
                return "ok";
            }
            case "slotClick", "hold", "dropHeld" -> {
                Bot b = Bots.bots[PanelServer.slot(p)];
                if (b == null || b.state() != Bot.State.PLAY) {
                    return "Bot nie jest online";
                }
                switch (name) {
                    case "slotClick" -> b.click(PanelServer.clampInt(p.get("n"), 0, -999, 500),
                            PanelServer.clampInt(p.get("b"), 0, 0, 40), PanelServer.clampInt(p.get("m"), 0, 0, 6));
                    case "hold" -> b.holdUse(!b.inventory().using());
                    default -> b.drop("1".equals(p.get("all")));
                }
                return "";
            }
            case "proxyOpen" -> {
                Proxies.reload();
                java.nio.file.Path f = Proxies.path();
                if (!f.toFile().exists()) {
                    Proxies.save();
                }
                String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
                try {
                    if (os.contains("win")) {
                        new ProcessBuilder("notepad.exe", f.toString()).start();
                    } else if (os.contains("mac")) {
                        new ProcessBuilder("open", "-t", f.toString()).start();
                    } else {
                        new ProcessBuilder("xdg-open", f.toString()).start();
                    }
                    return "Otwarto plik – po zapisaniu kliknij Przeładuj";
                } catch (Exception e) {
                    return "!Nie mogę otworzyć: " + f;
                }
            }
            case "proxyPaste" -> {
                // jak w modzie: schowek systemowy (panel działa na tym samym komputerze)
                String clip = p.get("text");
                if (clip == null) {
                    try {
                        clip = (String) java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().getData(java.awt.datatransfer.DataFlavor.stringFlavor);
                    } catch (Throwable t) {
                        clip = null;
                    }
                }
                boolean replace = "1".equals(p.get("replace"));
                if (clip == null || clip.isBlank()) {
                    return "~Schowek jest pusty – skopiuj listę proxy (jedno w linii)";
                }
                int n = Proxies.importText(clip, replace);
                return n == 0 ? "!W schowku nie ma poprawnych proxy" : (replace ? "Wczytano " : "Dodano ") + n + " proxy";
            }
            case "proxyReload" -> {
                Proxies.reload();
                return "Przeładowano: " + Proxies.list.size() + " proxy";
            }
            case "perProxy" -> {
                Proxies.reload();
                synchronized (Proxies.class) {
                    Proxies.perProxy = Math.max(1, Math.min(500, Proxies.perProxy + PanelServer.clampInt(p.get("d"), 0, -1, 1)));
                    Proxies.save();
                }
                return "";
            }
            case "proxyRequire" -> {
                Proxies.reload();
                synchronized (Proxies.class) {
                    Proxies.requireProxy = !Proxies.requireProxy;
                    Proxies.save();
                }
                return "";
            }
            default -> {
                return null;
            }
        }
    }

    /** Kolejka czatu "do wszystkich" z moda (ChatQueue): każda wiadomość 10-15 s po poprzedniej, "!stop" czyści kolejkę. */
    static final class ChatQueue {
        private static final ScheduledExecutorService EX = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "TBoty-ChatQueue");
            t.setDaemon(true);
            return t;
        });
        private static final List<ScheduledFuture<?>> pending = new ArrayList<>();
        private static long next;

        static synchronized void queue(int slot, String text) {
            if (text.strip().equalsIgnoreCase("!stop")) {
                for (ScheduledFuture<?> f : pending) {
                    f.cancel(false);
                }
                pending.clear();
                next = 0L;
                return;
            }
            pending.removeIf(Future::isDone);
            long now = System.currentTimeMillis();
            if (next < now) {
                next = now;
            }
            long delay = next - now;
            next += Bots.chatDelay * 1000L;
            pending.add(EX.schedule(() -> {
                Bot b = Bots.bots[slot];
                if (b != null && b.state() == Bot.State.PLAY) {
                    b.chat(text);
                }
            }, delay, TimeUnit.MILLISECONDS));
        }

        static synchronized int waiting() {
            pending.removeIf(Future::isDone);
            return pending.size();
        }
    }
}
