package pl.powodz;

import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.entity.Player;

import java.util.Random;

/** Deszcz dolewa po 1/8 bloku wody w losowych miejscach, słońce powoli ją odparowuje. */
public final class Deszcz {
    private final PowodzPlugin plugin;
    private final Random rnd = new Random();

    public Deszcz(PowodzPlugin plugin) {
        this.plugin = plugin;
    }

    public void tick(World w) {
        Ustawienia u = plugin.ust();
        if (!u.fizyka || !u.pogodaW(w)) return;

        boolean pada = w.hasStorm();
        int ile;
        if (pada && w.isThundering()) ile = u.deszcz * 3;
        else if (pada) ile = u.deszcz;
        else ile = u.parowanie;
        if (ile <= 0) return;

        int r = u.promien;
        for (Player gracz : w.getPlayers()) {
            int sx = gracz.getLocation().getBlockX();
            int sz = gracz.getLocation().getBlockZ();
            for (int i = 0; i < ile; i++) {
                int x = sx + rnd.nextInt(2 * r + 1) - r;
                int z = sz + rnd.nextInt(2 * r + 1) - r;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                Block pod = w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                if (!podNiebem(w, pod)) continue;
                if (pada) kropla(w, pod); else odparuj(pod);
            }
        }
    }

    /** Czy nad blokiem nie ma liści ani dachu (deszcz tu dolatuje, słońce tu świeci). */
    private static boolean podNiebem(World w, Block pod) {
        return pod.getY() >= w.getHighestBlockYAt(pod.getX(), pod.getZ(), HeightMap.MOTION_BLOCKING);
    }

    /** Czy w tym miejscu pada deszcz (nie śnieg i nie pustynia). */
    private static boolean padaTu(Block b) {
        double t = b.getTemperature();
        return t >= 0.15 && t <= 1.0;
    }

    private void kropla(World w, Block pod) {
        Block gora = Woda.blok(w, pod.getX(), pod.getY() + 1, pod.getZ());
        if (gora == null || !padaTu(gora)) return;
        int ilePod = Woda.ilosc(pod);
        if (pod.getType() == Material.WATER && ilePod < 8) {
            plugin.woda().ustaw(pod, ilePod + 1);
            return;
        }
        if (!Woda.pomiesci(gora) || gora.getType() == Material.WATER) return;
        // nowa warstwa 1/8 na pełnej wodzie albo na stałym podłożu
        if (pod.getType() == Material.WATER || pod.getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL)) {
            plugin.woda().ustaw(gora, 1);
        }
    }

    private void odparuj(Block pod) {
        // odparowują tylko niepełne warstwy (morza i jeziora zostają)
        int ile = Woda.ilosc(pod);
        if (ile > 0 && ile < 8) plugin.woda().ustaw(pod, ile - 1);
    }
}
