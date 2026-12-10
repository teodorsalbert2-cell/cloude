package pl.customstructures;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Boss bary z HP dla mobów o nazwach bossów oraz ogłoszenia po ich pokonaniu.
 * Żadne komunikaty nie zawierają koordynatów.
 */
public final class BossBarManager implements Listener {

    private record BossDef(String name, String normalized, BossBar.Color color, BossBar.Overlay overlay) {
    }

    private final class Tracked {
        final LivingEntity entity;
        final BossDef def;
        final BossBar bar;
        final Set<UUID> viewers = new HashSet<>();

        Tracked(LivingEntity entity, BossDef def) {
            this.entity = entity;
            this.def = def;
            this.bar = BossBar.bossBar(title(entity, def), progress(entity), def.color(), def.overlay());
        }

        void refresh() {
            Component name = title(entity, def);
            if (!name.equals(bar.name())) bar.name(name);
            float p = progress(entity);
            if (Math.abs(p - bar.progress()) > 0.0001f) bar.progress(p);
        }
    }

    private final CustomStructuresPlugin plugin;
    private final Map<UUID, Tracked> tracked = new HashMap<>();
    private final List<BossDef> bosses = new ArrayList<>();
    private BukkitTask task;
    private boolean barsEnabled;
    private boolean announceEnabled;
    private double radius;

    public BossBarManager(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        reload();
    }

    public void reload() {
        if (task != null) {
            task.cancel();
        }
        clearAll();
        bosses.clear();
        var cfg = plugin.getConfig();
        barsEnabled = cfg.getBoolean("boss-bary.wlaczone", true);
        announceEnabled = cfg.getBoolean("ogloszenia.wlaczone", true);
        radius = Math.max(1.0, cfg.getDouble("boss-bary.promien", 32.0));
        for (Map<?, ?> map : cfg.getMapList("bossowie")) {
            Object nameObj = map.get("nazwa");
            if (nameObj == null) continue;
            String name = nameObj.toString();
            BossBar.Color color = parseEnum(BossBar.Color.class, map.get("kolor"), BossBar.Color.RED);
            BossBar.Overlay overlay = parseEnum(BossBar.Overlay.class, map.get("styl"), BossBar.Overlay.PROGRESS);
            bosses.add(new BossDef(name, normalize(name), color, overlay));
        }
        long period = Math.max(1L, cfg.getLong("boss-bary.odswiezanie-tickow", 10L));
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, period, period);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        clearAll();
    }

    private void clearAll() {
        for (Tracked t : tracked.values()) {
            hideAll(t);
        }
        tracked.clear();
    }

    // ---------------------------------------------------------------- rozpoznawanie bossów

    private static <E extends Enum<E>> E parseEnum(Class<E> type, Object value, E def) {
        if (value == null) return def;
        try {
            return Enum.valueOf(type, value.toString().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    /** Porównanie bez wielkości liter, kolorów i polskich znaków („Władca” == „Wladca”). */
    private static String normalize(String s) {
        String n = Normalizer.normalize(s.replace('ł', 'l').replace('Ł', 'L'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return n.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private BossDef bossOf(Entity entity) {
        if (!(entity instanceof LivingEntity) || entity instanceof Player) return null;
        Component name = entity.customName();
        if (name == null) return null;
        String n = normalize(PlainTextComponentSerializer.plainText().serialize(name));
        for (BossDef def : bosses) {
            if (def.normalized().equals(n)) return def;
        }
        return null;
    }

    private static double maxHealth(LivingEntity entity) {
        AttributeInstance attr = entity.getAttribute(Attribute.MAX_HEALTH);
        return attr != null ? attr.getValue() : Math.max(1.0, entity.getHealth());
    }

    private static float progress(LivingEntity entity) {
        double max = maxHealth(entity);
        if (max <= 0) return 0f;
        return (float) Math.max(0.0, Math.min(1.0, entity.getHealth() / max));
    }

    private Component title(LivingEntity entity, BossDef def) {
        Component name = entity.customName() != null ? entity.customName() : Component.text(def.name());
        return plugin.messages().get("boss-bar",
                Placeholder.component("boss", name),
                Placeholder.unparsed("hp", String.valueOf((int) Math.ceil(entity.getHealth()))),
                Placeholder.unparsed("max", String.valueOf((int) Math.ceil(maxHealth(entity)))));
    }

    // ---------------------------------------------------------------- pętla boss barów

    private void tick() {
        if (!barsEnabled || bosses.isEmpty()) {
            if (!tracked.isEmpty()) clearAll();
            return;
        }
        double r2 = radius * radius;
        Map<UUID, Set<Player>> wanted = new HashMap<>();
        Map<UUID, LivingEntity> found = new HashMap<>();

        for (Player player : Bukkit.getOnlinePlayers()) {
            for (LivingEntity entity : player.getWorld().getNearbyLivingEntities(player.getLocation(), radius)) {
                if (entity.isDead() || !entity.isValid()) continue;
                if (entity.getLocation().distanceSquared(player.getLocation()) > r2) continue;
                if (bossOf(entity) == null) continue;
                found.put(entity.getUniqueId(), entity);
                wanted.computeIfAbsent(entity.getUniqueId(), k -> new HashSet<>()).add(player);
            }
        }

        // usuń paski bossów, których nikt już nie widzi / które zniknęły
        Iterator<Map.Entry<UUID, Tracked>> it = tracked.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Tracked> e = it.next();
            if (!wanted.containsKey(e.getKey()) || !e.getValue().entity.isValid()) {
                hideAll(e.getValue());
                it.remove();
            }
        }

        for (Map.Entry<UUID, Set<Player>> e : wanted.entrySet()) {
            LivingEntity entity = found.get(e.getKey());
            Tracked t = tracked.get(e.getKey());
            if (t == null) {
                t = new Tracked(entity, bossOf(entity));
                tracked.put(e.getKey(), t);
            } else {
                t.refresh();
            }
            Set<UUID> now = new HashSet<>();
            for (Player p : e.getValue()) {
                now.add(p.getUniqueId());
                if (t.viewers.add(p.getUniqueId())) {
                    p.showBossBar(t.bar);
                }
            }
            Iterator<UUID> vi = t.viewers.iterator();
            while (vi.hasNext()) {
                UUID v = vi.next();
                if (!now.contains(v)) {
                    Player p = Bukkit.getPlayer(v);
                    if (p != null) p.hideBossBar(t.bar);
                    vi.remove();
                }
            }
        }
    }

    private void hideAll(Tracked t) {
        for (UUID v : t.viewers) {
            Player p = Bukkit.getPlayer(v);
            if (p != null) p.hideBossBar(t.bar);
        }
        t.viewers.clear();
    }

    // ---------------------------------------------------------------- zdarzenia

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        refreshSoon(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        refreshSoon(event.getEntity().getUniqueId());
    }

    private void refreshSoon(UUID id) {
        if (!tracked.containsKey(id)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Tracked t = tracked.get(id);
            if (t != null && t.entity.isValid()) t.refresh();
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        for (Tracked t : tracked.values()) {
            if (t.viewers.remove(id)) event.getPlayer().hideBossBar(t.bar);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Tracked t = tracked.remove(entity.getUniqueId());
        if (t != null) {
            t.bar.progress(0f);
            hideAll(t);
        }
        BossDef def = t != null ? t.def : bossOf(entity);
        if (def == null || !announceEnabled) return;

        Component bossName = entity.customName() != null ? entity.customName() : Component.text(def.name());
        Player killer = findKiller(entity);
        Component message = killer != null
                ? plugin.messages().get("boss-pokonany",
                        Placeholder.component("gracz", killer.displayName()),
                        Placeholder.component("boss", bossName))
                : plugin.messages().get("boss-zginal",
                        Placeholder.component("boss", bossName));
        Bukkit.getServer().broadcast(message);
    }

    /** Gracz, który zabił bossa – także strzałą lub przez oswojone zwierzę. */
    private static Player findKiller(LivingEntity entity) {
        Player killer = entity.getKiller();
        if (killer != null) return killer;
        if (entity.getLastDamageCause() instanceof EntityDamageByEntityEvent byEntity) {
            Entity damager = byEntity.getDamager();
            if (damager instanceof Player p) return p;
            if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
            if (damager instanceof Tameable tame && tame.getOwner() instanceof Player p) return p;
        }
        return null;
    }
}
