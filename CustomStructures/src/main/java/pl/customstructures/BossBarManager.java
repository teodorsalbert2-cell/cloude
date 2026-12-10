package pl.customstructures;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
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

    private record BossDef(String name, String normalized, BossBar.Color color, BossBar.Overlay overlay,
                           EntityType minion, int minionCount) {
    }

    private final class Tracked {
        final LivingEntity entity;
        final BossDef def;
        final BossBar bar;
        final Set<UUID> viewers = new HashSet<>();
        int nextSummon = Bukkit.getCurrentTick() + 100;
        int nextWave = Bukkit.getCurrentTick() + 60;
        boolean enraged;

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
    private boolean abilities;
    private double rageBelow;
    private int summonEvery;
    private int waveEvery;
    private double waveRadius;
    private double waveDamage;
    private int maxMinions;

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
        abilities = cfg.getBoolean("umiejetnosci-bossow.wlaczone", true);
        rageBelow = cfg.getDouble("umiejetnosci-bossow.szal-ponizej-hp", 0.5);
        summonEvery = (int) (20 * Math.max(3.0, cfg.getDouble("umiejetnosci-bossow.przywolanie-co-sekund", 20)));
        waveEvery = (int) (20 * Math.max(3.0, cfg.getDouble("umiejetnosci-bossow.fala-co-sekund", 12)));
        waveRadius = cfg.getDouble("umiejetnosci-bossow.fala-promien", 6);
        waveDamage = cfg.getDouble("umiejetnosci-bossow.fala-obrazenia", 6);
        maxMinions = cfg.getInt("umiejetnosci-bossow.max-slug", 6);
        for (Map<?, ?> map : cfg.getMapList("bossowie")) {
            Object nameObj = map.get("nazwa");
            if (nameObj == null) continue;
            String name = nameObj.toString();
            BossBar.Color color = parseEnum(BossBar.Color.class, map.get("kolor"), BossBar.Color.RED);
            BossBar.Overlay overlay = parseEnum(BossBar.Overlay.class, map.get("styl"), BossBar.Overlay.PROGRESS);
            EntityType minion = parseEnum(EntityType.class, map.get("slugi"), null);
            int minionCount = map.get("ilosc-slug") instanceof Number n ? n.intValue() : 2;
            bosses.add(new BossDef(name, normalize(name), color, overlay, minion, minionCount));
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
            if (abilities) {
                useAbilities(t, e.getValue());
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

    // ---------------------------------------------------------------- umiejętności

    private void useAbilities(Tracked t, Set<Player> near) {
        LivingEntity boss = t.entity;
        int now = Bukkit.getCurrentTick();
        List<Player> targets = near.stream()
                .filter(p -> p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                .toList();
        if (targets.isEmpty()) return;

        // szał poniżej progu HP: siła i szybkość na stałe
        if (!t.enraged && boss.getHealth() <= maxHealth(boss) * rageBelow) {
            t.enraged = true;
            boss.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION, 1, false, false));
            boss.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
            boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 2f, 0.7f);
            Component msg = plugin.messages().get("boss-szal", Placeholder.component("boss", bossName(boss, t.def)));
            targets.forEach(p -> p.sendMessage(msg));
        }

        // fala uderzeniowa: odrzuca i rani graczy blisko bossa
        if (now >= t.nextWave) {
            t.nextWave = now + (t.enraged ? waveEvery * 2 / 3 : waveEvery);
            boolean hit = false;
            for (Player p : targets) {
                if (p.getWorld() != boss.getWorld()) continue;
                double d = p.getLocation().distance(boss.getLocation());
                if (d > waveRadius) continue;
                Vector push = p.getLocation().toVector().subtract(boss.getLocation().toVector()).setY(0);
                if (push.lengthSquared() < 0.01) push = new Vector(0, 0, 1);
                p.setVelocity(push.normalize().multiply(1.4).setY(0.55));
                p.damage(waveDamage * (t.enraged ? 1.5 : 1.0), boss);
                hit = true;
            }
            if (hit) {
                boss.getWorld().spawnParticle(Particle.EXPLOSION, boss.getLocation().add(0, 1, 0), 6, 1.5, 0.5, 1.5);
                boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.8f);
            }
        }

        // przywołanie sług
        if (t.def.minion() != null && now >= t.nextSummon) {
            t.nextSummon = now + summonEvery;
            long alive = boss.getNearbyEntities(20, 10, 20).stream()
                    .filter(e -> e.getType() == t.def.minion() && e.customName() == null).count();
            int toSpawn = (int) Math.min(t.def.minionCount() + (t.enraged ? 1 : 0), maxMinions - alive);
            for (int i = 0; i < toSpawn; i++) {
                Location loc = boss.getLocation().add((Math.random() - 0.5) * 6, 0.5, (Math.random() - 0.5) * 6);
                boss.getWorld().spawnEntity(loc, t.def.minion(), CreatureSpawnEvent.SpawnReason.CUSTOM, e -> {
                    if (e instanceof Mob mob) {
                        mob.setTarget(targets.get((int) (Math.random() * targets.size())));
                    }
                });
            }
            if (toSpawn > 0) {
                boss.getWorld().spawnParticle(Particle.LARGE_SMOKE, boss.getLocation().add(0, 1, 0), 30, 2, 1, 2, 0.02);
                boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 1f);
                Component msg = plugin.messages().get("boss-przywolanie", Placeholder.component("boss", bossName(boss, t.def)));
                targets.forEach(p -> p.sendMessage(msg));
            }
        }
    }

    private static Component bossName(LivingEntity boss, BossDef def) {
        return boss.customName() != null ? boss.customName() : Component.text(def.name());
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
