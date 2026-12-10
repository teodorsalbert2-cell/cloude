package pl.powodz;

import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Powódź – skończona fizyka wody, deszcz podnoszący wodę, odpływy, błotniste rzeki i erozja. */
public final class PowodzPlugin extends JavaPlugin {
    private final Ustawienia ust = new Ustawienia();
    private Woda woda;
    private Deszcz deszcz;
    private Erozja erozja;
    private Odplywy odplywy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ust.wczytaj(getConfig());

        woda = new Woda(this);
        deszcz = new Deszcz(this);
        erozja = new Erozja(this);
        odplywy = new Odplywy(this);

        getServer().getPluginManager().registerEvents(woda, this);
        getServer().getPluginManager().registerEvents(odplywy, this);
        odplywy.zarejestrujRecepture();
        odplywy.wczytajWszystkie();

        Komendy k = new Komendy(this);
        PluginCommand cmd = getCommand("powodz");
        if (cmd != null) {
            cmd.setExecutor(k);
            cmd.setTabCompleter(k);
        }

        getServer().getScheduler().runTaskTimer(this, new Runnable() {
            private long t = 0;

            @Override
            public void run() {
                t++;
                woda.tick();
                for (World w : getServer().getWorlds()) {
                    deszcz.tick(w);
                    erozja.tick(w);
                    if (t % 5 == 0) erozja.bloto(w);
                }
                if (t % 10 == 0) odplywy.tick();
            }
        }, 1L, 1L);

        getLogger().info("Powódź włączona (fizyka: " + (ust.fizyka ? "wł." : "wył.") + "). Komendy: /powodz");
    }

    @Override
    public void onDisable() {
        if (odplywy != null) odplywy.wyrejestrujRecepture();
    }

    public void przeladuj() {
        reloadConfig();
        ust.wczytaj(getConfig());
    }

    public void zapiszUstawienia() {
        ust.zapisz(getConfig());
        saveConfig();
    }

    public Ustawienia ust() { return ust; }
    public Woda woda() { return woda; }
    public Erozja erozja() { return erozja; }
    public Odplywy odplywy() { return odplywy; }
}
