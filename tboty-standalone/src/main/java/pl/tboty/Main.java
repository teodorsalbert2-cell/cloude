package pl.tboty;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.List;
import pl.tboty.bot.McData;
import pl.tboty.panel.PanelServer;
import pl.tboty.proxy.Proxies;
import pl.tboty.ui.BotWindow;

/** TBoty bez Minecrafta: boty + własne okno programu (jak okno bota w modzie), bez przeglądarki i serwera www. */
public final class Main {
    private static final String SHOW = "TBOTY-SHOW";

    /** true = działa jako mod w Minecrafcie: nigdy System.exit (to zamknęłoby grę), bez nasłuchu portu. */
    public static final boolean MOD = Boolean.getBoolean("tboty.mod");

    private Main() {
    }

    /** "Zakończ": osobny program - wyjście; mod - tylko rozłącz boty i schowaj okno (gra działa dalej). */
    public static void exit() {
        if (MOD) {
            try {
                Bots.disconnectAll();
                Bots.save();
            } catch (Throwable ignored) {
            }
            BotWindow.hide();
            return;
        }
        System.exit(0);
    }

    public static void main(String[] args) throws Exception {
        boolean noWindow = List.of(args).contains("--no-window") || Boolean.getBoolean("tboty.nowindow");
        System.out.println("TBoty - dane w: " + Paths.data());
        if (!singleInstance()) {
            if (MOD) {
                System.out.println("TBoty - już działa w innym Minecrafcie z tym samym folderem config/TBoty, nie startuję drugi raz.");
                return;
            }
            // TBoty już działa - pokaż jego okno i wyjdź
            try (Socket s = new Socket(InetAddress.getLoopbackAddress(), PanelServer.PORT)) {
                s.getOutputStream().write((SHOW + "\n").getBytes(StandardCharsets.US_ASCII));
            } catch (Exception ignored) {
            }
            System.exit(0);
            return;
        }
        McData.load();
        Bots.start();
        Proxies.start();
        AfkHook.start();
        Runtime.getRuntime().addShutdownHook(new Thread(Main::shutdown));
        if (MOD) {
            // limit botów wg pamięci Minecrafta (za dużo botów = brak pamięci = crash gry)
            long free = Runtime.getRuntime().maxMemory() - 1_400L * 1024 * 1024;
            Bots.limit = (int) Math.max(5, Math.min(Bots.MAX_BOTS, free / (5L * 1024 * 1024)));
            if (Bots.count > Bots.limit) {
                Bots.setCount(Bots.limit);
            }
            System.out.println("TBoty - tryb moda, maks. botów: " + Bots.limit + " (więcej RAM dla Minecrafta = więcej botów)");
        }
        if (Boolean.getBoolean("tboty.embed")) {
            // mod: menu botów rysowane w oknie Minecrafta (ekran "Tryb wieloosobowy"), bez osobnego okna
            pl.tboty.ui.Embed.start();
        } else if (!noWindow) {
            if (!MOD) {
                showListener();
            }
            BotWindow.setTray(tray());
            BotWindow.show();
        }
        Thread.currentThread().join();
    }

    /** Blokada pliku w folderze danych: drugie uruchomienie tylko pokazuje okno pierwszego. */
    private static boolean singleInstance() {
        try {
            FileChannel ch = FileChannel.open(Paths.data().resolve("tboty.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = ch.tryLock();
            if (lock == null) {
                ch.close();
                return false;
            }
            LOCK = lock;
            return true;
        } catch (Exception e) {
            return true;
        }
    }

    private static FileLock LOCK;

    /** Tylko lokalnie (127.0.0.1): sygnał "pokaż okno" od drugiego uruchomienia. To nie jest serwer www. */
    private static void showListener() {
        try {
            ServerSocket ss = new ServerSocket(PanelServer.PORT, 5, InetAddress.getLoopbackAddress());
            Thread t = new Thread(() -> {
                while (true) {
                    try (Socket s = ss.accept()) {
                        s.setSoTimeout(2000);
                        String line = new java.io.BufferedReader(new java.io.InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8)).readLine();
                        if (line == null) {
                            continue;
                        }
                        if (line.trim().equals(SHOW)) {
                            BotWindow.show();
                        } else if (line.startsWith(ModImport.CMD + "\t")) {
                            List<String> res = ModImport.run(java.nio.file.Path.of(line.substring(ModImport.CMD.length() + 1)));
                            s.getOutputStream().write((String.join("\n", res) + "\n").getBytes(StandardCharsets.UTF_8));
                            s.getOutputStream().flush();
                        }
                    } catch (Exception ignored) {
                    }
                }
            }, "TBoty-pokaz-okno");
            t.setDaemon(true);
            t.start();
        } catch (Exception ignored) {
        }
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

    /** Ikona w zasobniku: program działa w tle także po zamknięciu okna. */
    private static boolean tray() {
        try {
            if (!java.awt.SystemTray.isSupported()) {
                return false;
            }
            java.awt.Image img = javax.imageio.ImageIO.read(Main.class.getResource("/data/icon.png"));
            java.awt.PopupMenu menu = new java.awt.PopupMenu();
            java.awt.MenuItem open = new java.awt.MenuItem("Otworz okno");
            open.addActionListener(e -> BotWindow.show());
            java.awt.MenuItem quit = new java.awt.MenuItem(MOD ? "Rozlacz wszystkie boty" : "Zakoncz (rozlacza boty)");
            quit.addActionListener(e -> {
                BotWindow.saveNow();
                exit();
            });
            menu.add(open);
            menu.addSeparator();
            menu.add(quit);
            java.awt.TrayIcon icon = new java.awt.TrayIcon(img, "TBoty", menu);
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> BotWindow.show());
            java.awt.SystemTray.getSystemTray().add(icon);
            return true;
        } catch (Throwable t) {
            System.out.println("Brak ikony w zasobniku: " + t);
            return false;
        }
    }
}
