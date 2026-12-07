package pl.easybot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.class_156;
import net.minecraft.class_304;
import net.minecraft.class_310;
import net.minecraft.class_3675.class_307;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Panel botów w osobnym oknie, otwierany przez sam mod (zamiast "TBoty Panel.exe", który Windows blokuje):
 * uruchamia Edge (albo Chrome) w trybie aplikacji na http://localhost:25599 - podpisane programy, bez blokad.
 * Przycisk "Panel" w menu botów albo klawisz K w grze (do zmiany w Sterowaniu).
 */
public final class PanelOpen implements ClientModInitializer {
   public static final String URL = "http://localhost:25599";
   private static class_304 key;

   public void onInitializeClient() {
      try {
         key = KeyBindingHelper.registerKeyBinding(new class_304("key.easybot.panel", class_307.field_1668, 75, "category.easybot"));
         ClientTickEvents.END_CLIENT_TICK.register(PanelOpen::tick);
      } catch (Throwable t) {
         System.out.println("[TBoty] Klawisz panelu: " + t);
      }
   }

   private static void tick(class_310 client) {
      try {
         while (key.method_1436()) {
            open();
         }
      } catch (Throwable ignored) {
      }
   }

   /** Otwiera panel w osobnym oknie (Edge/Chrome --app), a jak się nie da - w zwykłej przeglądarce. */
   public static void open() {
      Thread t = new Thread(() -> {
         try {
            if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
               for (String exe : browsers()) {
                  if (new File(exe).isFile()) {
                     new ProcessBuilder(exe, "--app=" + URL, "--window-size=1350,850").start();
                     return;
                  }
               }
               // Edge zawsze jest w Windows 10/11 - "start" znajdzie go także poza typowym folderem
               new ProcessBuilder("cmd", "/c", "start", "", "msedge", "--app=" + URL, "--window-size=1350,850").start();
               return;
            }
         } catch (Throwable e) {
            System.out.println("[TBoty] Panel w oknie: " + e);
         }
         try {
            class_156.method_668().method_670(URL);
         } catch (Throwable e) {
            System.out.println("[TBoty] Panel w przeglądarce: " + e);
         }
      }, "TBoty-panel");
      t.setDaemon(true);
      t.start();
   }

   private static List<String> browsers() {
      List<String> l = new ArrayList<>();
      for (String base : new String[]{System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles"), System.getenv("LOCALAPPDATA")}) {
         if (base != null) {
            l.add(base + "\\Microsoft\\Edge\\Application\\msedge.exe");
            l.add(base + "\\Google\\Chrome\\Application\\chrome.exe");
         }
      }
      return l;
   }
}
