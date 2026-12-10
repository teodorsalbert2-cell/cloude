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
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Telefon (przedmiot) i komputer (blok): wiadomości między graczami.
 * Telefon działa tylko w zasięgu Anten, komputer działa wszędzie (internet po kablu)
 * i może pisać także do graczy offline – wiadomość czeka w ich skrzynce.
 */
public final class Telefon implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<dark_gray>[<aqua>Telefon</aqua>]</dark_gray> ";
    private static final int MAX_DLUGOSC = 256;
    private static final long CZAS_NA_PISANIE_MS = 120_000;
    public static final Material TELEFON = Material.CLOCK;
    public static final Material KOMPUTER = Material.CRAFTER;
    public static final Material SERWER = Material.OBSERVER;

    private final CustomStructuresPlugin plugin;
    private final NamespacedKey kluczUrzadzenia;
    private final NamespacedKey recTelefon;
    private final NamespacedKey recKomputer;
    private final NamespacedKey recSerwer;
    private final NamespacedKey recKabel;
    private final Random rnd = new Random();
    /** Kto teraz pisze wiadomość (następna wiadomość na czacie trafia do adresata). */
    private final Map<UUID, Pisanie> piszacy = new ConcurrentHashMap<>();

    private record Pisanie(UUID cel, String nazwa, boolean zKomputera, long od) {
    }

    /** Okno telefonu / komputera. */
    private static final class Menu implements InventoryHolder {
        final boolean komputer;
        boolean online = true;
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
        this.kluczUrzadzenia = new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "urzadzenie");
        this.recTelefon = new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "telefon");
        this.recKomputer = new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "komputer");
        this.recSerwer = new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "serwer");
        this.recKabel = new NamespacedKey(CustomStructuresPlugin.NS_KLUCZY, "kabel");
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
                "Kliknij PPM, aby pisać do innych graczy.", "Działa w zasięgu Anten.");
    }

    public ItemStack komputer() {
        return przedmiot(KOMPUTER, "komputer", "Komputer", NamedTextColor.GREEN,
                "Postaw i kliknij PPM: wiadomości, także do graczy offline.", "Potrzebuje internetu: podłącz go Kablem do Serwera.");
    }

    public ItemStack serwer() {
        return przedmiot(SERWER, "serwer", "Serwer", NamedTextColor.GOLD,
                "Daje internet komputerom podłączonym Kablem.", "Działa też jak Wi-Fi: telefony w pobliżu mają zasięg.");
    }

    public ItemStack kabel(int ilosc) {
        ItemStack it = przedmiot(Bloki.LANCUCH, "kabel", "Kabel", NamedTextColor.DARK_GRAY,
                "Łączy komputer z serwerem.", "Stawiaj kable jeden przy drugim (także w górę i w dół).");
        it.setAmount(ilosc);
        return it;
    }

    /** Przedmiot urządzenia po typie (komputer, serwer, kabel, telefon). */
    public ItemStack przedmiot(String typ, int ilosc) {
        ItemStack it = switch (typ) {
            case "komputer" -> komputer();
            case "serwer" -> serwer();
            case "kabel" -> kabel(1);
            default -> telefon();
        };
        it.setAmount(ilosc);
        return it;
    }

    private ItemStack przedmiot(Material m, String typ, String nazwa, NamedTextColor kolor, String... opis) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(nazwa, kolor).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String o : opis) lore.add(Component.text(o, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.setMaxStackSize(typ.equals("telefon") ? 1 : typ.equals("kabel") ? 64 : 16);
        meta.getPersistentDataContainer().set(kluczUrzadzenia, PersistentDataType.STRING, typ);
        it.setItemMeta(meta);
        return it;
    }

    public String typ(ItemStack it) {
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
        stop();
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
        // serwer: obserwatory, blok redstone, komparator, żelazo
        ShapedRecipe sr = new ShapedRecipe(recSerwer, serwer());
        sr.shape("IOI", "ORO", "ICI");
        sr.setIngredient('I', Material.IRON_INGOT);
        sr.setIngredient('O', Material.OBSERVER);
        sr.setIngredient('R', Material.REDSTONE_BLOCK);
        sr.setIngredient('C', Material.COMPARATOR);
        Bukkit.addRecipe(sr);
        // kabel x6: miedź w izolacji z czarnego barwnika
        ShapedRecipe kb = new ShapedRecipe(recKabel, kabel(6));
        kb.shape(" D ", "CCC", " D ");
        kb.setIngredient('D', Material.BLACK_DYE);
        kb.setIngredient('C', Material.COPPER_INGOT);
        Bukkit.addRecipe(kb);

        for (Player p : Bukkit.getOnlinePlayers()) p.discoverRecipes(receptury());
    }

    private List<NamespacedKey> receptury() {
        return List.of(recTelefon, recKomputer, recSerwer, recKabel);
    }

    public void stop() {
        for (NamespacedKey k : receptury()) Bukkit.removeRecipe(k);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void naLoot(LootGenerateEvent e) {
        if (!wlaczony()) return;
        NamespacedKey key = e.getLootTable().getKey();
        if (!key.getNamespace().equals(plugin.locator().namespace())) return;
        if (key.getKey().endsWith("antena_nadawcza_skrzynka")) {
            // losowe skrzynki z elektroniką: częściej kable, rzadziej sprzęt
            if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-kabli-w-skrzynce", 0.6)) e.getLoot().add(kabel(4 + rnd.nextInt(13)));
            if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-telefonu-w-skrzynce", 0.15)) e.getLoot().add(telefon());
            if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-serwera-w-skrzynce", 0.05)) e.getLoot().add(serwer());
            if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-komputera-w-skrzynce", 0.05)) e.getLoot().add(komputer());
            return;
        }
        if (!key.getKey().endsWith("antena_nadawcza")) return;
        if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-telefonu-w-antenie", 0.4)) e.getLoot().add(telefon());
        if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-komputera-w-antenie", 0.1)) e.getLoot().add(komputer());
        if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-serwera-w-antenie", 0.1)) e.getLoot().add(serwer());
        if (rnd.nextDouble() < plugin.getConfig().getDouble("telefon.szansa-kabli-w-antenie", 0.5)) e.getLoot().add(kabel(8 + rnd.nextInt(17)));
    }

    // ================================================================ sieć: komputer, serwer, kabel, Wi-Fi

    public boolean toKomputer(Block b) {
        return plugin.bloki().jest(b, Bloki.KOMPUTER);
    }

    public boolean toKabel(ItemStack it) {
        return it != null && "kabel".equals(typ(it));
    }

    /** Czy komputer ma internet (jest połączony kablami z serwerem). */
    public boolean internet(Block komputer) {
        if (!plugin.getConfig().getBoolean("telefon.komputer-wymaga-serwera", true)) return true;
        return plugin.bloki().polaczone(komputer, Bloki.SERWER, maxKabli()) > 0;
    }

    private int maxKabli() {
        return Math.max(1, plugin.getConfig().getInt("telefon.max-dlugosc-kabla", 512));
    }

    /** Zasięg telefonu 0–4: z Anten albo z Wi-Fi najbliższego serwera. */
    public int kreski(Location l) {
        int k = plugin.anteny().kreski(l);
        int r = plugin.getConfig().getInt("telefon.wifi-serwera", 32);
        if (r <= 0 || k == 4 || l.getWorld() == null) return k;
        for (int[] s : plugin.bloki().lista(l.getWorld(), Bloki.SERWER)) {
            double dx = s[0] + 0.5 - l.getX(), dy = s[1] + 0.5 - l.getY(), dz = s[2] + 0.5 - l.getZ();
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d <= r) k = Math.max(k, Math.max(1, 4 - (int) (d * 4 / (r + 1))));
        }
        return k;
    }

    private void statusSerwera(Player p, Block b) {
        int komp = plugin.bloki().polaczone(b, Bloki.KOMPUTER, maxKabli());
        int wifi = plugin.getConfig().getInt("telefon.wifi-serwera", 32);
        info(p, "<gold>Serwer</gold> <green>online</green><gray>. Podłączone komputery:</gray> <white>" + komp + "</white>"
                + (wifi > 0 ? "<gray>, Wi-Fi do</gray> <white>" + wifi + "</white> <gray>kratek.</gray>" : "<gray>.</gray>"));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 0.6f, 1.8f);
    }

    // ================================================================ otwieranie menu

    @EventHandler(priority = EventPriority.HIGH)
    public void naKlikniecie(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Action a = e.getAction();
        // z kablem w ręce (albo kucając) można dostawiać bloki do komputera i serwera
        boolean stawia = p.isSneaking() || toKabel(e.getItem());
        if (a == Action.RIGHT_CLICK_BLOCK && !stawia && toKomputer(e.getClickedBlock())) {
            e.setCancelled(true);
            if (wlaczony()) otworz(p, e.getClickedBlock());
            return;
        }
        if (a == Action.RIGHT_CLICK_BLOCK && !stawia && plugin.bloki().jest(e.getClickedBlock(), Bloki.SERWER)) {
            e.setCancelled(true);
            if (wlaczony()) statusSerwera(p, e.getClickedBlock());
            return;
        }
        if ((a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) && toTelefon(e.getItem())) {
            e.setCancelled(true);
            if (wlaczony()) otworz(p, null);
        }
    }

    private void otworz(Player p, Block komputerBlok) {
        boolean komputer = komputerBlok != null;
        Menu m = new Menu(komputer);
        if (komputer) m.online = internet(komputerBlok);
        int kreski = komputer ? 4 : kreski(p.getLocation());
        Component tytul = komputer
                ? Component.text(m.online ? "Komputer" : "Komputer – brak internetu", m.online ? NamedTextColor.DARK_GREEN : NamedTextColor.DARK_RED)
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
        if (komputer && m.online) {
            m.inv.setItem(49, ikona(Material.LIME_STAINED_GLASS_PANE, "Internet: połączono z serwerem", NamedTextColor.GREEN,
                    "Możesz pisać także do graczy offline."));
        } else if (komputer) {
            m.inv.setItem(49, ikona(Material.RED_STAINED_GLASS_PANE, "Brak internetu", NamedTextColor.RED,
                    "Podłącz komputer Kablem do Serwera.", "Kable stawiaj jeden przy drugim."));
        } else {
            m.inv.setItem(49, ikona(kreski > 0 ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                    "Zasięg: " + Anteny.pasek(kreski), kreski > 0 ? NamedTextColor.GREEN : NamedTextColor.RED,
                    kreski > 0 ? "Im bliżej Anten albo Serwera (Wi-Fi), tym lepiej." : "Brak zasięgu – podejdź bliżej Anten albo Serwera."));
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
            if (!m.komputer && kreski(p.getLocation()) == 0) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
                info(p, "<red>Brak zasięgu.</red> <gray>Podejdź bliżej Anten albo Serwera, albo użyj komputera.</gray>");
                return;
            }
            if (m.komputer && !m.online) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
                info(p, "<red>Brak internetu.</red> <gray>Podłącz komputer Kablem do Serwera.</gray>");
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
        if (!zKomputera && kreski(p.getLocation()) == 0) {
            info(p, "<red>Brak zasięgu – wiadomość nie została wysłana.</red>");
            return;
        }
        if (tekst.length() > MAX_DLUGOSC) tekst = tekst.substring(0, MAX_DLUGOSC);
        Player odbiorca = Bukkit.getPlayer(cel);
        boolean doreczona = odbiorca != null && maTelefon(odbiorca) && kreski(odbiorca.getLocation()) > 0;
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
                        info(p, "<red>Potrzebujesz telefonu albo komputera z internetem obok siebie.</red>");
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
            Block b = srodek.getRelative(dx, dy, dz);
            if (toKomputer(b) && internet(b)) return true;
        }
        return false;
    }

    private int komendaSms(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getSender() instanceof Player p)) return 0;
        if (!wlaczony()) return 0;
        boolean komputer = obokKomputera(p);
        if (!komputer && !maTelefon(p)) {
            info(p, "<red>Potrzebujesz telefonu (albo komputera z internetem obok siebie).</red>");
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
