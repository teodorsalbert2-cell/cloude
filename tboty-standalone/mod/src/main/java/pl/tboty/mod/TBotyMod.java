package pl.tboty.mod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import pl.tboty.JarStart;

import java.io.File;

/**
 * TBoty jako mod (Fabric 1.21.4): "Tryb wieloosobowy" otwiera menu botów w oknie gry
 * (Shift + klik = zwykła lista serwerów), w grze klawisz X. Boty działają w tle.
 * Nic tu nie może wywalić gry: program w osobnym wątku i class loaderze, błędy tylko w logu.
 */
public final class TBotyMod implements ClientModInitializer {
    private static Screen allowed;
    private static boolean devDone;
    private static KeyBinding openKey;

    static void LOG(String s) {
        System.out.println("[TBoty] " + s);
    }

    @Override
    public void onInitializeClient() {
        try {
            System.setProperty("tboty.mod", "true");
            System.setProperty("tboty.embed", "true");
            if (System.getProperty("tboty.data") == null) {
                System.setProperty("tboty.data", new File("config", "TBoty").getAbsolutePath());
            }
            if (!System.getProperty("os.name", "").toLowerCase().contains("mac")) {
                System.setProperty("java.awt.headless", "false"); // schowek i okna wyboru pliku
            }
            Thread t = new Thread(() -> {
                try {
                    JarStart.start(new String[0]);
                } catch (Throwable e) {
                    Bridge.error = String.valueOf(e);
                    LOG("Nie udało się uruchomić TBoty (gra działa dalej): " + e);
                    e.printStackTrace(System.out);
                }
            }, "TBoty-start");
            t.setDaemon(true);
            t.start();

            openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tboty.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "category.tboty"));
            ClientTickEvents.END_CLIENT_TICK.register(TBotyMod::tick);
        } catch (Throwable e) {
            LOG("Błąd startu moda (gra działa dalej): " + e);
        }
    }

    private static void tick(MinecraftClient client) {
        try {
            while (openKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new TBotyScreen(null));
                }
            }
            Screen s = client.currentScreen;
            // tylko do testów (-Dtboty.devMultiplayer=true): sam otwiera "Tryb wieloosobowy"
            if (!devDone && Boolean.getBoolean("tboty.devMultiplayer") && s instanceof TitleScreen title) {
                devDone = true;
                client.setScreen(new MultiplayerScreen(title));
                return;
            }
            if (!(s instanceof MultiplayerScreen) || s == allowed) {
                return;
            }
            if (Screen.hasShiftDown()) { // Shift: zwykła lista serwerów
                allowed = s;
                return;
            }
            client.setScreen(new TBotyScreen(new TitleScreen()));
        } catch (Throwable e) {
            LOG("tick: " + e);
        }
    }
}
