package pl.tboty.mod;

import net.fabricmc.api.ClientModInitializer;
import pl.tboty.JarStart;

import java.io.File;

/**
 * TBoty jako mod (Fabric): ten sam plik co TBoty-x.jar wrzucony do folderu mods.
 * Otwiera okno TBoty obok gry. Nic tu nie może wywalić Minecrafta: wszystko w osobnym wątku,
 * każdy błąd jest tylko zapisywany, program nigdy nie wywołuje System.exit.
 */
public final class TBotyMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        try {
            if (JarStart.javaVersionPublic() < 21) {
                System.out.println("[TBoty] Minecraft działa na Javie starszej niż 21 - TBoty się nie uruchomi.");
                return;
            }
            System.setProperty("tboty.mod", "true");
            if (System.getProperty("tboty.data") == null) {
                System.setProperty("tboty.data", new File("config", "TBoty").getAbsolutePath());
            }
            // Minecraft ustawia tryb bez okien AWT - TBoty potrzebuje swojego okna (Windows/Linux)
            if (!System.getProperty("os.name", "").toLowerCase().contains("mac")) {
                System.setProperty("java.awt.headless", "false");
            }
            Thread t = new Thread(() -> {
                try {
                    JarStart.start(new String[0]);
                } catch (Throwable e) {
                    System.out.println("[TBoty] Nie udało się uruchomić TBoty (gra działa dalej): " + e);
                    e.printStackTrace(System.out);
                }
            }, "TBoty-start");
            t.setDaemon(true);
            t.start();
        } catch (Throwable e) {
            System.out.println("[TBoty] Błąd startu moda (gra działa dalej): " + e);
        }
    }
}
