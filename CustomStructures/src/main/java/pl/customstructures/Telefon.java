package pl.customstructures;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Telefon (przedmiot) i komputer (blok): wiadomości między graczami.
 * Telefon działa tylko w zasięgu Anteny Nadawczej, komputer działa wszędzie (internet po kablu)
 * i może pisać także do graczy offline – wiadomość czeka w ich skrzynce.
 */
public final class Telefon implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<dark_gray>[<aqua>Telefon</aqua>]</dark_gray> ";
    private static final int MAX_DLUGOSC = 256;
    private static final long CZAS_NA_PISANIE_MS = 120_000;
    public static final Material TELEFON = Material.CLOCK;
    public static final Material KOMPUTER = Material.CRAFTER;

    private final CustomStructuresPlugin plugin;
    private final NamespacedKey kluczUrzadzenia;
    private final NamespacedKey kluczChunka;
    private final NamespacedKey recTelefon;
    private final NamespacedKey recKomputer;
    private final Random rnd = new Random();
    /** Komputery w wczytanych chunkach: świat -> pozycje. */
    private final Map<UUID, Set<Long>> komputery = new HashMap<>();
    /** Kto teraz pisze wiadomość (następna wiadomość na czacie trafia do adresata). */
    private final Map<UUID, Pisanie> piszacy = new ConcurrentHashMap<>();

    private record Pisanie(UUID cel, String nazwa, boolean zKomputera, long od) {
    }

    /** Okno telefonu / komputera. */
    private static final class Menu implements InventoryHolder {
        final boolean komputer;
        final List<OfflinePlayer> kontakty = new ArrayList<>();
        Inventory inv;

        Menu(boolean komputer) {
            this.komputer = komputer;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    public Telefon(CustomStructuresPlugin plugin) {
        this.plugin = plugin;
        this.kluczUrzadzenia = new NamespacedKey(plugin, "urzadzenie");
        this.kluczChunka = new NamespacedKey(plugin, "komputery");
        this.recTelefon = new NamespacedKey(plugin, "telefon");
        this.recKomputer = new NamespacedKey(plugin, "komputer");
    }

    private boolean wlaczony() {
        return plugin.getConfig().getBoolean("telefon.wlaczony", true);
    }

    private static void info(CommandSender s, String mini) {
        s.sendMessage(MM.deserialize(PREFIX + mini));
    }

    private static String bezTagow(String s) {
        return MM.escapeTags(s);
    }

    // ================================================================ przedmioty i receptury

    public ItemStack telefon() {
        return przedmiot(TELEFON, "telefon", "Telefon", NamedTextColor.AQUA,
                "Kliknij PPM, aby pisać do innych graczy.", "Działa w zasięgu Anteny Nadawczej.");
    }

    public ItemStack komputer() {
        return przedmiot(KOMPUTER, "komputer", "Komputer", NamedTextColor.GREEN,
                "Postaw i kliknij PPM: wiadomości, także do graczy offline.", "Internet po kablu – działa wszędzie.");
    }

    private ItemStack przedmiot(Material m, String typ, String nazwa, NamedTextColor kolor, String... opis) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(nazwa, kolor).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String o : opis) lore.add(Component.text(o, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.setMaxStackSize(typ.equals("telefon") ? 1 : 16);
        meta.getPersistentDataContainer().set(kluczUrzadzenia, PersistentDataType.STRING, typ);
        it.setItemMeta(meta);
        return it;
    }

    private String typ(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(kluczUrzadzenia, PersistentDataType.STRING);
    }

    public boolean toTelefon(ItemStack it) {
        return it != null && it.getType() == TELEFON && "telefon".equals(typ(it));
    }

    public boolean toKomputer(ItemStack it) {
        return it != null && it.getType() == KOMPUTER && "komputer".equals(typ(it));
    }

    public boolean maTelefon(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (toTelefon(it)) return true;
        return false;
    }

    public void start() {
        Bukkit.removeRecipe(recTelefon);
        Bukkit.removeRecipe(recKomputer);
        // telefon: piorunochron (antenka), szyba (ekran), redstone, żelazo
        ShapedRecipe t = new ShapedRecipe(recTelefon, telefon());
        t.shape(" A ", "IGI", "IRI");
        t.setIngredient('A', Material.LIGHTNING_ROD);
        t.setIngredient('G', Material.GLASS_PANE);
        t.setIngredient('I', Material.IRON_INGOT);
        t.setIngredient('R', Material.REDSTONE);
        Bukkit.addRecipe(t);
        // komputer: ekran z szyb, blok redstone, komparator, żelazo
        ShapedRecipe k = new ShapedRecipe(recKomputer, komputer());
        k.shape("GGG", "IRI", "ICI");
        k.setIngredient('G', Material.GLASS_PANE);
        k.setIngredient('I', Material.IRON_INGOT);
        k.setIngredient('R', Material.REDSTONE_BLOCK);
        k.setIngredient('C', Material.COMPARATOR);
        Bukkit.addRecipe(k);

        for (World w : Bukkit.getWorlds()) for (Chunk c : w.getLoadedChunks()) wczytajChunk(c);
        for (Player p : Bukkit.getOnlinePlayers()) p.discoverRecipes(List.of(recTelefon, recKomputer));
    }

    public void stop() {
        Bukkit.removeRecipe(recTelefon);
        Bukkit.removeRecipe(recKomputer);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void naLoot(LootGenerateEvent e) {
        if (!wlaczony()) return;
        NamespacedKey key = e.getLootTable().getKey();
        if (!key.getNamespace().equals(plugin.locator().namespace()) || !key.getKey().endsWith("antena_nadawcza")) return;
        if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-telefonu-w-antenie", 0.4)) e.getLoot().add(telefon());
        if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-komputera-w-antenie", 0.1)) e.getLoot().add(komputer());
    }

    // ================================================================ komputer jako blok

    public boolean toKomputer(Block b) {
        if (b == null || b.getType() != KOMPUTER) return false;
        Set<Long> s = komputery.get(b.getWorld().getUID());
        return s != null && s.contains(klucz(b.getX(), b.getY(), b.getZ()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void naPostawienie(BlockPlaceEvent e) {
        if (!toKomputer(e.getItemInHand())) return;
        Block b = e.getBlockPlaced();
        komputery.computeIfAbsent(b.getWorld().getUID(), u -> new HashSet<>()).add(klucz(b.getX(), b.getY(), b.getZ()));
        zapiszChunk(b.getChunk());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naZniszczenie(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!toKomputer(b)) return;
        Set<Long> s = komputery.get(b.getWorld().getUID());
        if (s != null) s.remove(klucz(b.getX(), b.getY(), b.getZ()));
        zapiszChunk(b.getChunk());
        e.setDropItems(false);
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) {
            b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), komputer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naWybuch(EntityExplodeEvent e) {
        e.blockList().removeIf(this::toKomputer);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void naWybuchBloku(BlockExplodeEvent e) {
        e.blockList().removeIf(this::toKomputer);
    }

    @EventHandler(ignoreCancelled = true)
    public void naTlok(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) if (toKomputer(b)) { e.setCancelled(true); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void naTlok(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) if (toKomputer(b)) { e.setCancelled(true); return; }
    }

    @EventHandler
    public void naWczytanieChunka(ChunkLoadEvent e) {
        wczytajChunk(e.getChunk());
    }

    @EventHandler
    public void naWyladowanieChunka(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();
        Set<Long> s = komputery.get(c.getWorld().getUID());
        if (s != null) s.removeIf(k -> (kluczX(k) >> 4) == c.getX() && (kluczZ(k) >> 4) == c.getZ());
    }

    private void wczytajChunk(Chunk c) {
        long[] t = c.getPersistentDataContainer().get(kluczChunka, PersistentDataType.LONG_ARRAY);
        if (t == null || t.length == 0) return;
        Set<Long> s = komputery.computeIfAbsent(c.getWorld().getUID(), u -> new HashSet<>());
        for (long k : t) s.add(k);
    }

    private void zapiszChunk(Chunk c) {
        List<Long> w = new ArrayList<>();
        for (long k : komputery.getOrDefault(c.getWorld().getUID(), Set.of())) {
            if ((kluczX(k) >> 4) == c.getX() && (kluczZ(k) >> 4) == c.getZ()) w.add(k);
        }
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        if (w.isEmpty()) pdc.remove(kluczChunka);
        else pdc.set(kluczChunka, PersistentDataType.LONG_ARRAY, w.stream().mapToLong(Long::longValue).toArray());
    }

    private static long klucz(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private static int kluczX(long k) { return (int) (k >> 38); }
    private static int kluczZ(long k) { return (int) (k << 26 >> 38); }

    // ================================================================ otwieranie menu

    @EventHandler(priority = EventPriority.HIGH)
    public void naKlikniecie(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Action a = e.getAction();
        if (a == Action.RIGHT_CLICK_BLOCK && toKomputer(e.getClickedBlock()) && !p.isSneaking()) {
            e.setCancelled(true);
            if (wlaczony()) otworz(p, true);
            return;
        }
        if ((a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) && toTelefon(e.getItem())) {
            e.setCancelled(true);
            if (wlaczony()) otworz(p, false);
        }
    }

    private void otworz(Player p, boolean komputer) {
        Menu m = new Menu(komputer);
        int kreski = komputer ? 4 : plugin.anteny().kreski(p.getLocation());
        Component tytul = komputer
                ? Component.text("Komputer", NamedTextColor.DARK_GREEN)
                : Component.text("Telefon  " + Anteny.pasek(kreski), NamedTextColor.DARK_AQUA);
        m.inv = Bukkit.createInventory(m, 54, tytul);

        // kontakty: gracze online, a na komputerze także ostatnio widziani gracze offline
        Set<UUID> dodani = new HashSet<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p) || m.kontakty.size() >= 45) continue;
            m.kontakty.add(o);
            dodani.add(o.getUniqueId());
        }
        if (komputer) {
            List<OfflinePlayer> offline = new ArrayList<>(Arrays.asList(Bukkit.getOfflinePlayers()));
            offline.sort(Comparator.comparingLong(OfflinePlayer::getLastSeen).reversed());
            for (OfflinePlayer o : offline) {
                if (m.kontakty.size() >= 45) break;
                if (o.getName() == null || o.getUniqueId().equals(p.getUniqueId()) || !dodani.add(o.getUniqueId())) continue;
                m.kontakty.add(o);
            }
        }
        for (int i = 0; i < m.kontakty.size(); i++) m.inv.setItem(i, glowa(m.kontakty.get(i), komputer));

        int nowe = plugin.poczta().nowe(p.getUniqueId());
        m.inv.setItem(45, ikona(Material.WRITABLE_BOOK, "Wiadomości" + (nowe > 0 ? " (" + nowe + " nowe)" : ""),
                NamedTextColor.YELLOW, "Kliknij, aby przeczytać skrzynkę."));
        if (komputer) {
            m.inv.setItem(49, ikona(Material.LIME_STAINED_GLASS_PANE, "Internet: połączono", NamedTextColor.GREEN,
                    "Możesz pisać także do graczy offline."));
        } else {
            m.inv.setItem(49, ikona(kreski > 0 ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                    "Zasięg: " + Anteny.pasek(kreski), kreski > 0 ? NamedTextColor.GREEN : NamedTextColor.RED,
                    kreski > 0 ? "Im bliżej Anteny Nadawczej, tym lepiej." : "Brak zasięgu – podejdź bliżej Anteny Nadawczej."));
        }
        m.inv.setItem(53, ikona(Material.BARRIER, "Zamknij", NamedTextColor.RED));
        if (m.kontakty.isEmpty()) {
            m.inv.setItem(22, ikona(Material.GRAY_STAINED_GLASS_PANE, "Brak kontaktów", NamedTextColor.GRAY,
                    komputer ? "Nikt inny jeszcze nie grał na serwerze." : "Nikogo innego nie ma teraz na serwerze."));
        }
        p.openInventory(m.inv);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.6f);
    }

    private ItemStack glowa(OfflinePlayer o, boolean komputer) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) it.getItemMeta();
        meta.setOwningPlayer(o);
        boolean online = o.isOnline();
        meta.displayName(Component.text(o.getName() == null ? "?" : o.getName(), online ? NamedTextColor.GREEN : NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(online ? "● online" : "○ offline", online ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text(komputer || online ? "Kliknij, aby napisać wiadomość." : "", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack ikona(Material m, String nazwa, NamedTextColor kolor, String... opis) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(nazwa, kolor).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String o : opis) lore.add(Component.text(o, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void naKlikWMenu(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        if (slot == 53) {
            p.closeInventory();
        } else if (slot == 45) {
            p.closeInventory();
            pokazSkrzynke(p);
        } else if (slot >= 0 && slot < m.kontakty.size()) {
            OfflinePlayer cel = m.kontakty.get(slot);
            if (!m.komputer && plugin.anteny().kreski(p.getLocation()) == 0) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
                info(p, "<red>Brak zasięgu.</red> <gray>Podejdź bliżej Anteny Nadawczej albo użyj komputera.</gray>");
                return;
            }
            p.closeInventory();
            piszacy.put(p.getUniqueId(), new Pisanie(cel.getUniqueId(), cel.getName(), m.komputer, System.currentTimeMillis()));
            info(p, "<gray>Napisz na czacie wiadomość do</gray> <yellow>" + bezTagow(String.valueOf(cel.getName()))
                    + "</yellow><gray>. Wpisz</gray> <white>anuluj</white><gray>, aby zrezygnować.</gray>");
        }
    }

    @EventHandler
    public void naPrzeciaganie(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    // ================================================================ pisanie przez czat

    @EventHandler(priority = EventPriority.LOWEST)
    public void naCzat(AsyncChatEvent e) {
        Pisanie pis = piszacy.remove(e.getPlayer().getUniqueId());
        if (pis == null) return;
        if (System.currentTimeMillis() - pis.od() > CZAS_NA_PISANIE_MS) return; // za późno – zwykła wiadomość na czat
        e.setCancelled(true);
        String tekst = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        UUID nadawca = e.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player p = Bukkit.getPlayer(nadawca);
            if (p == null) return;
            if (tekst.isEmpty() || tekst.equalsIgnoreCase("anuluj")) {
                info(p, "<gray>Anulowano wiadomość.</gray>");
                return;
            }
            wyslij(p, pis.cel(), pis.nazwa(), tekst, pis.zKomputera());
        });
    }

    @EventHandler
    public void naWyjscie(PlayerQuitEvent e) {
        piszacy.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void naWejscie(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        p.discoverRecipes(List.of(recTelefon, recKomputer));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !wlaczony()) return;
            int nowe = plugin.poczta().nowe(p.getUniqueId());
            if (nowe > 0) {
                info(p, "<yellow>Masz " + nowe + " nowe wiadomości.</yellow> <gray>Odczytasz je w telefonie, na komputerze albo komendą</gray> "
                        + "<white><click:run_command:'/wiadomosci'>/wiadomosci</click></white><gray>.</gray>");
            }
        }, 60L);
    }

    // ================================================================ wysyłanie i odbiór

    private void wyslij(Player p, UUID cel, String nazwa, String tekst, boolean zKomputera) {
        if (!zKomputera && plugin.anteny().kreski(p.getLocation()) == 0) {
            info(p, "<red>Brak zasięgu – wiadomość nie została wysłana.</red>");
            return;
        }
        if (tekst.length() > MAX_DLUGOSC) tekst = tekst.substring(0, MAX_DLUGOSC);
        Player odbiorca = Bukkit.getPlayer(cel);
        boolean doreczona = odbiorca != null && maTelefon(odbiorca) && plugin.anteny().kreski(odbiorca.getLocation()) > 0;
        plugin.poczta().dodaj(cel, p.getName(), tekst, !doreczona);

        String nazwaE = bezTagow(String.valueOf(nazwa));
        if (doreczona) {
            odbiorca.sendMessage(MM.deserialize(PREFIX + "<aqua>✉ " + bezTagow(p.getName()) + ":</aqua> <white>"
                    + bezTagow(tekst) + "</white> ").append(przyciskOdpisz(p.getName())));
            odbiorca.playSound(odbiorca.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.8f);
            info(p, "<green>✔ Wysłano do</green> <yellow>" + nazwaE + "</yellow><green>.</green>");
        } else {
            if (odbiorca != null) {
                info(odbiorca, "<yellow>✉ Nowa wiadomość od " + bezTagow(p.getName()) + "</yellow> <gray>– odczytasz ją w telefonie z zasięgiem,"
                        + " na komputerze albo komendą</gray> <white><click:run_command:'/wiadomosci'>/wiadomosci</click></white><gray>.</gray>");
            }
            info(p, "<green>✔ Wiadomość czeka w skrzynce gracza</green> <yellow>" + nazwaE + "</yellow> <gray>("
                    + (odbiorca == null ? "offline" : "nie ma telefonu z zasięgiem") + ").</gray>");
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.6f);
    }

    private static Component przyciskOdpisz(String nick) {
        return Component.text("[Odpisz]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.suggestCommand("/sms " + nick + " "))
                .hoverEvent(HoverEvent.showText(Component.text("Kliknij, aby odpisać " + nick, NamedTextColor.GRAY)));
    }

    private void pokazSkrzynke(Player p) {
        List<Poczta.Wiadomosc> lista = plugin.poczta().odczytaj(p.getUniqueId(), 10);
        if (lista.isEmpty()) {
            info(p, "<gray>Skrzynka jest pusta.</gray>");
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("dd.MM HH:mm");
        p.sendMessage(MM.deserialize("<aqua><bold>=== Wiadomości (ostatnie " + lista.size() + ") ===</bold></aqua>"));
        for (Poczta.Wiadomosc w : lista) {
            p.sendMessage(MM.deserialize("<dark_gray>" + f.format(new Date(w.czas)) + "</dark_gray> "
                    + (w.nowa ? "<yellow>●</yellow> " : "") + "<aqua>" + bezTagow(w.od) + ":</aqua> <white>"
                    + bezTagow(w.tresc) + "</white> ").append(przyciskOdpisz(w.od)));
        }
    }

    // ================================================================ komendy /sms i /wiadomosci

    public void zarejestrujKomendy(Commands commands) {
        commands.register(Commands.literal("sms")
                .then(Commands.argument("gracz", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            String start = b.getRemainingLowerCase();
                            for (Player o : Bukkit.getOnlinePlayers()) {
                                if (o.getName().toLowerCase().startsWith(start)) b.suggest(o.getName());
                            }
                            return b.buildFuture();
                        })
                        .then(Commands.argument("tresc", StringArgumentType.greedyString())
                                .executes(this::komendaSms)))
                .build(), "Wyślij SMS z telefonu albo z komputera obok Ciebie", List.of());
        commands.register(Commands.literal("wiadomosci")
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player p)) return 0;
                    if (!wlaczony()) return 0;
                    if (!maTelefon(p) && !obokKomputera(p)) {
                        info(p, "<red>Potrzebujesz telefonu albo komputera obok siebie.</red>");
                        return 0;
                    }
                    pokazSkrzynke(p);
                    return 1;
                })
                .build(), "Przeczytaj wiadomości z telefonu", List.of());
    }

    private boolean obokKomputera(Player p) {
        Block srodek = p.getLocation().getBlock();
        for (int dx = -4; dx <= 4; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -4; dz <= 4; dz++) {
            if (toKomputer(srodek.getRelative(dx, dy, dz))) return true;
        }
        return false;
    }

    private int komendaSms(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getSender() instanceof Player p)) return 0;
        if (!wlaczony()) return 0;
        boolean komputer = obokKomputera(p);
        if (!komputer && !maTelefon(p)) {
            info(p, "<red>Potrzebujesz telefonu (albo komputera obok siebie).</red>");
            return 0;
        }
        String nick = StringArgumentType.getString(ctx, "gracz");
        String tekst = StringArgumentType.getString(ctx, "tresc").trim();
        OfflinePlayer cel = Bukkit.getPlayerExact(nick);
        if (cel == null) cel = Bukkit.getOfflinePlayerIfCached(nick);
        if (cel == null || (!cel.isOnline() && !cel.hasPlayedBefore())) {
            info(p, "<red>Nie znam gracza</red> <yellow>" + bezTagow(nick) + "</yellow><red>.</red>");
            return 0;
        }
        if (cel.getUniqueId().equals(p.getUniqueId())) {
            info(p, "<red>Nie możesz pisać do siebie.</red>");
            return 0;
        }
        if (!komputer && !cel.isOnline()) {
            info(p, "<red>Ten gracz jest offline.</red> <gray>Do graczy offline można pisać tylko z komputera.</gray>");
            return 0;
        }
        if (tekst.isEmpty()) return 0;
        wyslij(p, cel.getUniqueId(), cel.getName(), tekst, komputer);
        return 1;
    }
}
