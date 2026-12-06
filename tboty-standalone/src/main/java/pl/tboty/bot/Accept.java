package pl.tboty.bot;

import java.util.Locale;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;

/** Przycisk "akceptuj" w GUI regulaminu - 1:1 jak pl.easybot.bot.Accept. */
public final class Accept {
    private Accept() {
    }

    public static boolean test(ItemStack s) {
        if (Bot.empty(s)) {
            return false;
        }
        String name = Bot.itemName(s, null).replaceAll("(?i)[§&][0-9a-fk-orx]", "").trim().toLowerCase(Locale.ROOT);
        if (name.contains("akceptuj") && !name.contains("nie akceptuj") && !name.startsWith("nie ")) {
            return true;
        }
        return "green_concrete".equals(McData.item(s.getId())) && name.contains("regul");
    }
}
