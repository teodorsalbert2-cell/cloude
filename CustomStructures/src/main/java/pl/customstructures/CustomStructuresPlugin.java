package pl.customstructures;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class CustomStructuresPlugin extends JavaPlugin {

    public static final String ADMIN_PERMISSION = "customstructures.admin";

    private final Messages messages = new Messages();
    private StructureLocator locator;
    private BossBarManager bossBars;
    private Poczta poczta;
    private Anteny anteny;
    private Telefon telefon;
    private Bloki bloki;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // dopisz do istniejącego config.yml nowe klucze z nowszej wersji pluginu
        getConfig().options().copyDefaults(true);
        addMissingBosses();
        // 1.10.0: struktura antena_nadawcza nazywa się teraz „Anteny”
        if ("Antena Nadawcza".equals(getConfig().getString("nazwy-struktur.antena_nadawcza"))) {
            getConfig().set("nazwy-struktur.antena_nadawcza", "Anteny");
        }
        saveConfig();
        messages.load(getConfig());

        locator = new StructureLocator(this);
        bossBars = new BossBarManager(this);
        bossBars.start();
        getServer().getPluginManager().registerEvents(bossBars, this);
        getServer().getPluginManager().registerEvents(new LootGuard(this), this);

        // telefony, komputery i zasięg z anten
        poczta = new Poczta(this);
        poczta.wczytaj();
        anteny = new Anteny(this);
        telefon = new Telefon(this);
        bloki = new Bloki(this);
        getServer().getPluginManager().registerEvents(bloki, this);
        getServer().getPluginManager().registerEvents(anteny, this);
        getServer().getPluginManager().registerEvents(telefon, this);
        anteny.start();
        telefon.start();
        bloki.start();

        StrukturyCommand command = new StrukturyCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            command.register(event.registrar());
            telefon.zarejestrujKomendy(event.registrar());
        });

        int found = locator.customStructures().size();
        if (found == 0) {
            getLogger().warning("Nie znaleziono żadnych struktur z przestrzeni nazw '"
                    + locator.namespace() + "'. Sprawdź, czy datapack został wczytany (/datapack list).");
        } else {
            getLogger().info("Wczytano " + found + " struktur z datapacka: " + String.join(", ",
                    locator.customStructures().stream().map(st -> String.valueOf(StructureLocator.keyOf(st))).toList()));
        }
    }

    @Override
    public void onDisable() {
        if (bossBars != null) {
            bossBars.shutdown();
        }
        if (locator != null) {
            locator.cancelAll();
        }
        if (telefon != null) {
            telefon.stop();
        }
        if (poczta != null) {
            poczta.zapisz();
        }
    }

    /** Dopisuje do listy bossów w istniejącym config.yml bossów dodanych w nowszej wersji pluginu. */
    private void addMissingBosses() {
        if (getConfig().getDefaults() == null) return;
        List<Map<?, ?>> current = new ArrayList<>(getConfig().getMapList("bossowie"));
        Set<String> names = new HashSet<>();
        for (Map<?, ?> m : current) {
            if (m.get("nazwa") != null) names.add(m.get("nazwa").toString().toLowerCase(Locale.ROOT));
        }
        boolean changed = false;
        for (Map<?, ?> def : getConfig().getDefaults().getMapList("bossowie")) {
            Object name = def.get("nazwa");
            if (name != null && names.add(name.toString().toLowerCase(Locale.ROOT))) {
                current.add(def);
                changed = true;
            }
        }
        if (changed) {
            getConfig().set("bossowie", current);
            getLogger().info("Dodano nowych bossów do config.yml.");
        }
    }

    public void reloadAll() {
        reloadConfig();
        getConfig().options().copyDefaults(true);
        messages.load(getConfig());
        bossBars.reload();
    }

    public Messages messages() {
        return messages;
    }

    public StructureLocator locator() {
        return locator;
    }

    public Poczta poczta() {
        return poczta;
    }

    public Anteny anteny() {
        return anteny;
    }

    public Telefon telefon() {
        return telefon;
    }

    public Bloki bloki() {
        return bloki;
    }
}
