package pl.powodz;

import org.bukkit.Color;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Podczas burzy woda przy rzekach wypłukuje brzegi, porywa bloki i kawałki domów oraz niesie przedmioty.
 * Do tego błotnista woda: brązowe drobinki na powierzchni rzek.
 */
public final class Erozja {
    private static final BlockFace[] KIERUNKI = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.DOWN};
    private static final BlockFace[] POZIOME = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
    private static final Particle.DustOptions BLOTO = new Particle.DustOptions(Color.fromRGB(0x7A5A32), 1.6f);

    /** Bloki, które woda może wypłukać (brzegi i kawałki domów). Kamień, cegły i beton są odporne. */
    private static final Set<Material> WYMYWALNE = EnumSet.of(
            Material.DIRT, Material.GRASS_BLOCK, Material.COARSE_DIRT, Material.ROOTED_DIRT, Material.PODZOL,
            Material.MUD, Material.SAND, Material.RED_SAND, Material.GRAVEL, Material.CLAY, Material.FARMLAND,
            Material.DIRT_PATH, Material.MOSS_BLOCK, Material.GLASS, Material.GLASS_PANE, Material.TORCH,
            Material.WALL_TORCH, Material.LANTERN, Material.CRAFTING_TABLE, Material.BOOKSHELF, Material.HAY_BLOCK,
            Material.SUGAR_CANE, Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LADDER,
            Material.FLOWER_POT, Material.COBWEB);
    private static final List<Tag<Material>> WYMYWALNE_TAGI = List.of(
            Tag.PLANKS, Tag.LOGS, Tag.WOODEN_STAIRS, Tag.WOODEN_SLABS, Tag.WOODEN_FENCES, Tag.FENCE_GATES,
            Tag.WOODEN_DOORS, Tag.WOODEN_TRAPDOORS, Tag.WOODEN_PRESSURE_PLATES, Tag.WOODEN_BUTTONS, Tag.WOOL,
            Tag.WOOL_CARPETS, Tag.BEDS, Tag.BANNERS, Tag.ALL_SIGNS, Tag.FLOWERS, Tag.CROPS, Tag.SAPLINGS, Tag.LEAVES);

    private final PowodzPlugin plugin;
    private final Random rnd = new Random();
    /** Kierunek nurtu – losowany na początku każdej burzy. */
    private BlockFace nurt = BlockFace.EAST;
    private boolean bylaBurza = false;

    public Erozja(PowodzPlugin plugin) {
        this.plugin = plugin;
    }

    public BlockFace nurt() {
        return nurt;
    }

    public static boolean wymywalny(Material m) {
        if (WYMYWALNE.contains(m)) return true;
        for (Tag<Material> t : WYMYWALNE_TAGI) if (t.isTagged(m)) return true;
        return false;
    }

    private static boolean rzeka(World w, int x, int y, int z) {
        Biome b = w.getBiome(x, y, z);
        return b.getKey().getKey().toLowerCase(Locale.ROOT).contains("river");
    }

    public static boolean przyRzece(World w, int x, int y, int z) {
        if (rzeka(w, x, y, z)) return true;
        for (int odl : new int[]{8, 16}) {
            for (BlockFace d : POZIOME) {
                if (rzeka(w, x + d.getModX() * odl, y, z + d.getModZ() * odl)) return true;
            }
        }
        return false;
    }

    public void tick(World w) {
        Ustawienia u = plugin.ust();
        if (!u.pogodaW(w)) return;
        boolean burza = w.hasStorm() && w.isThundering();
        if (burza && !bylaBurza) nurt = POZIOME[rnd.nextInt(POZIOME.length)];
        bylaBurza = burza;
        if (!burza || u.erozja <= 0) return;

        int r = u.promien;
        for (Player gracz : w.getPlayers()) {
            int sx = gracz.getLocation().getBlockX();
            int sz = gracz.getLocation().getBlockZ();
            for (int i = 0; i < u.erozja; i++) {
                int x = sx + rnd.nextInt(2 * r + 1) - r;
                int z = sz + rnd.nextInt(2 * r + 1) - r;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                wyplucz(w, x, z);
            }
            niesPrzedmioty(w, gracz, Math.min(r, 48));
        }
    }

    private void wyplucz(World w, int x, int z) {
        Block powierzchnia = w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (powierzchnia.getType() != Material.WATER) return;
        if (!przyRzece(w, x, powierzchnia.getY(), z)) return;
        // losowa głębokość w słupie wody (0..3) i losowy sąsiad
        Block woda = Woda.blok(w, x, powierzchnia.getY() - rnd.nextInt(4), z);
        if (woda == null || woda.getType() != Material.WATER) woda = powierzchnia;
        BlockFace d = KIERUNKI[rnd.nextInt(KIERUNKI.length)];
        Block cel = Woda.blok(w, x + d.getModX(), woda.getY() + d.getModY(), z + d.getModZ());
        if (cel == null || !wymywalny(cel.getType()) || plugin.odplywy().jest(cel)) return;
        // dno kopie się wolniej niż brzegi i ściany
        float szansa = d == BlockFace.DOWN ? 0.05f : 0.3f;
        if (rnd.nextFloat() < szansa) cel.breakNaturally();
    }

    private void niesPrzedmioty(World w, Player gracz, int r) {
        for (Item item : w.getNearbyEntitiesByType(Item.class, gracz.getLocation(), r, 16, r)) {
            if (!item.isInWater()) continue;
            Location l = item.getLocation();
            if (!przyRzece(w, l.getBlockX(), l.getBlockY(), l.getBlockZ())) continue;
            Vector v = item.getVelocity();
            double max = 0.35;
            double vx = Math.max(-max, Math.min(max, v.getX() + nurt.getModX() * 0.02));
            double vz = Math.max(-max, Math.min(max, v.getZ() + nurt.getModZ() * 0.02));
            item.setVelocity(new Vector(vx, Math.max(v.getY(), 0.01), vz));
        }
    }

    /** Brązowe drobinki na rzekach (co kilka ticków). */
    public void bloto(World w) {
        Ustawienia u = plugin.ust();
        if (!u.pogodaW(w) || u.bloto == 2) return;
        if (u.bloto == 0 && !(w.hasStorm() && w.isThundering())) return;
        for (Player gracz : w.getPlayers()) {
            int sx = gracz.getLocation().getBlockX();
            int sz = gracz.getLocation().getBlockZ();
            for (int i = 0; i < 40; i++) {
                int x = sx + rnd.nextInt(49) - 24;
                int z = sz + rnd.nextInt(49) - 24;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                Block b = w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                if (b.getType() != Material.WATER || !rzeka(w, x, b.getY(), z)) continue;
                w.spawnParticle(Particle.DUST, x + rnd.nextDouble(), b.getY() + 0.92, z + rnd.nextDouble(),
                        3, 0.3, 0.02, 0.3, 0, BLOTO);
            }
        }
    }
}
