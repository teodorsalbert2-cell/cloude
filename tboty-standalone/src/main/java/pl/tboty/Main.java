package pl.tboty;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.util.List;
import pl.tboty.bot.McData;
import pl.tboty.panel.PanelServer;
import pl.tboty.proxy.Proxies;

/** TBoty bez Minecrafta: boty + panel www (localhost:25599), otwierany w oknie Edge. */
public final class Main {
    private static final String URL = "http://localhost:25599/";

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        boolean noWindow = List.of(args).contains("--no-window") || Boolean.getBoolean("tboty.nowindow");
        System.out.println("TBoty - dane w: " + Paths.data());
        McData.load();
        Bots.start();
        Proxies.start();
        AfkHook.start();
        if (!PanelServer.start()) {
            // port zajęty - pewnie TBoty już działa: tylko otwórz panel
            System.out.println("Port 25599 zajęty - TBoty już działa? Otwieram panel.");
            if (!noWindow) {
                openWindow();
            }
            System.exit(0);
            return;
        }
        System.out.println("Panel: " + URL);
        if (!noWindow) {
            tray();
        }
        if (!noWindow) {
            Process p = openWindow();
            if (p != null && Boolean.parseBoolean(System.getProperty("tboty.exitWithWindow", "false"))) {
                p.waitFor();
                shutdown();
            }
        }
        Runtime.getRuntime().addShutdownHook(new Thread(Main::shutdown));
        Thread.currentThread().join();
    }

    private static void shutdown() {
        try {
            Bots.disconnectAll();
            Bots.save();
            Thread.sleep(300L);
            pl.tboty.bot.Bot.flushFile();
        } catch (Exception ignored) {
        }
    }

    /** Ikona w zasobniku: program działa w tle także po zamknięciu okna panelu. */
    private static void tray() {
        try {
            if (!java.awt.SystemTray.isSupported()) {
                return;
            }
            java.awt.Image img = javax.imageio.ImageIO.read(Main.class.getResource("/data/icon.png"));
            java.awt.PopupMenu menu = new java.awt.PopupMenu();
            java.awt.MenuItem open = new java.awt.MenuItem("Otworz panel");
            open.addActionListener(e -> openWindow());
            java.awt.MenuItem quit = new java.awt.MenuItem("Zakoncz (rozlacza boty)");
            quit.addActionListener(e -> System.exit(0));
            menu.add(open);
            menu.addSeparator();
            menu.add(quit);
            java.awt.TrayIcon icon = new java.awt.TrayIcon(img, "TBoty - panel: " + URL, menu);
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> openWindow());
            java.awt.SystemTray.getSystemTray().add(icon);
        } catch (Throwable t) {
            System.out.println("Brak ikony w zasobniku: " + t);
        }
    }

    /** Edge w trybie aplikacji (okno bez paska adresu), a jak go nie ma - domyślna przeglądarka. */
    private static Process openWindow() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            String profile = Paths.data().resolve("edge-profil").toString();
            for (String exe : new String[]{
                    System.getenv("ProgramFiles(x86)") + "\\Microsoft\\Edge\\Application\\msedge.exe",
                    System.getenv("ProgramFiles") + "\\Microsoft\\Edge\\Application\\msedge.exe",
                    System.getenv("LOCALAPPDATA") + "\\Microsoft\\Edge\\Application\\msedge.exe"}) {
                if (exe != null && !exe.startsWith("null") && new File(exe).exists()) {
                    try {
                        return new ProcessBuilder(exe, "--app=" + URL, "--user-data-dir=" + profile,
                                "--window-size=1280,860", "--no-first-run", "--no-default-browser-check").start();
                    } catch (Exception ignored) {
                    }
                }
            }
            try {
                return new ProcessBuilder("cmd", "/c", "start", "msedge", "--app=" + URL).start();
            } catch (Exception ignored) {
            }
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(new URI(URL));
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
