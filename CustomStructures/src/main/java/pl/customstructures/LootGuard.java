package pl.customstructures;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.EnumSet;
import java.util.Set;

/**
 * Zabezpieczenie: z łupów struktur z datapacka usuwane są mapy i kompasy,
 * żeby gracze nie mogli nimi namierzyć innych struktur.
 */
public final class LootGuard implements Listener {

    private static final Set<Material> BLOCKED = EnumSet.of(
            Material.FILLED_MAP, Material.MAP, Material.COMPASS, Material.RECOVERY_COMPASS);

    private final CustomStructuresPlugin plugin;

    public LootGuard(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLoot(LootGenerateEvent event) {
        if (!plugin.getConfig().getBoolean("ochrona.usuwaj-mapy-i-kompasy", true)) return;
        boolean everywhere = plugin.getConfig().getBoolean("ochrona.we-wszystkich-lootach", false);
        NamespacedKey key = event.getLootTable().getKey();
        if (!everywhere && !key.getNamespace().equals(plugin.locator().namespace())) return;
        event.getLoot().removeIf(item -> item != null && isBlocked(item));
    }

    private static boolean isBlocked(ItemStack item) {
        return BLOCKED.contains(item.getType());
    }
}
