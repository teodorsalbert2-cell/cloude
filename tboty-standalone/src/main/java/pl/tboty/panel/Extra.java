package pl.tboty.panel;

import java.util.Map;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import pl.tboty.Bots;
import pl.tboty.NameGen;
import pl.tboty.Paths;
import pl.tboty.bot.Bot;
import pl.tboty.bot.Text;

/** Rzeczy z okna bota w grze, których nie było w panelu www: ustawienia, nicki, akcje i GUI bota. */
final class Extra {
    private Extra() {
    }

    static String action(String name, Map<String, String> p) {
        switch (name) {
            case "settings" -> {
                synchronized (Bots.class) {
                    if (p.containsKey("address")) {
                        Bots.address = p.get("address").strip();
                    }
                    if (p.containsKey("password")) {
                        Bots.password = p.get("password").strip();
                    }
                    if (p.containsKey("view")) {
                        Bots.viewDistance = PanelServer.clampInt(p.get("view"), Bots.viewDistance, 2, 32);
                    }
                    if (p.containsKey("nicks")) {
                        String[] lines = p.get("nicks").split("\\R");
                        for (int i = 0; i < Bots.count; i++) {
                            if (!Bots.busy(i) && i < lines.length) {
                                Bots.nicks[i] = lines[i].strip();
                            }
                        }
                    }
                    Bots.save();
                }
                String problem = Bots.problem();
                return problem == null ? "Zapisano ustawienia" : "Zapisano - uwaga: " + problem;
            }
            case "rollNicks" -> {
                if (!NameGen.canRoll()) {
                    return "Wszystkie boty działają - nie ma czego losować";
                }
                synchronized (Bots.class) {
                    NameGen.rollAll();
                }
                return "Wylosowano nicki";
            }
            default -> {
            }
        }
        Bot b = Bots.bots[PanelServer.slot(p)];
        if (b == null || b.state() != Bot.State.PLAY) {
            return "Bot nie jest online";
        }
        int n = PanelServer.clampInt(p.getOrDefault("n", "0"), 0, -999, 200);
        switch (name) {
            case "use" -> b.useItem();
            case "swing" -> b.swing();
            case "closeGui" -> b.closeWindow();
            case "drop" -> b.drop(false);
            case "throwAll" -> b.throwAll();
            case "select" -> b.select(Math.max(0, Math.min(8, n)));
            case "click" -> b.click(n, 0, true);
            default -> {
                return "Nieznana akcja";
            }
        }
        return "OK: " + b.name;
    }

    static String settings() {
        StringBuilder sb = new StringBuilder("{\"address\":").append(PanelServer.js(Bots.address))
                .append(",\"password\":").append(PanelServer.js(Bots.password))
                .append(",\"view\":").append(Bots.viewDistance)
                .append(",\"path\":").append(PanelServer.js(String.valueOf(Paths.file("easybot.txt"))))
                .append(",\"nicks\":[");
        for (int i = 0; i < Bots.count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(PanelServer.js(Bots.nicks[i]));
        }
        return sb.append("]}").toString();
    }

    static String inventory(Bot b) {
        if (b.state() != Bot.State.PLAY) {
            return "null";
        }
        Bot.Inventory inv = b.inventory();
        StringBuilder sb = new StringBuilder("{\"sel\":").append(inv.selected()).append(",\"hotbar\":[");
        for (int i = 0; i < 9; i++) {
            if (i > 0) {
                sb.append(',');
            }
            ItemStack s = inv.player()[36 + i];
            sb.append(PanelServer.js(s == null || s.getAmount() <= 0 ? "" : Bot.itemName(s, null)));
        }
        sb.append("],\"window\":");
        Bot.Window w = inv.window();
        if (w == null) {
            sb.append("null");
        } else {
            ItemStack[] slots = w.slots() == null ? new ItemStack[0] : w.slots();
            int end = slots.length >= 36 ? slots.length - 36 : slots.length;
            Component title = w.title();
            sb.append("{\"title\":").append(PanelServer.js(title == null ? "" : Text.plain(title))).append(",\"size\":").append(end).append(",\"slots\":[");
            boolean first = true;
            for (int i = 0; i < end; i++) {
                ItemStack s = slots[i];
                if (s == null || s.getAmount() <= 0) {
                    continue;
                }
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append("{\"i\":").append(i).append(",\"id\":").append(PanelServer.js(Bot.itemId(s)))
                        .append(",\"n\":").append(PanelServer.js(Text.strip(Bot.itemName(s, null)))).append(",\"c\":").append(s.getAmount()).append('}');
            }
            sb.append("]}");
        }
        return sb.append('}').toString();
    }
}
