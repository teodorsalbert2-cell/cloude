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

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // dopisz do istniejącego config.yml nowe klucze z nowszej wersji pluginu
        getConfig().options().copyDefaults(true);
        addMissingBosses();
        saveConfig();
        messages.load(getConfig());

        locator = new StructureLocator(this);
        bossBars = new BossBarManager(this);
        bossBars.start();
        getServer().getPluginManager().registerEvents(bossBars, this);
        getServer().getPluginManager().registerEvents(new LootGuard(this), this);

        StrukturyCommand command = new StrukturyCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> command.register(event.registrar()));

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
}
