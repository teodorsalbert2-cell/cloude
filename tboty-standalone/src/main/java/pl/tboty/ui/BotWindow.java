package pl.tboty.ui;

import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/** Okno TBoty (bez przeglądarki): zawartość jak okno bota z moda. */
public final class BotWindow {
    private static JFrame frame;
    private static View view;
    private static boolean tray;

    private BotWindow() {
    }

    /** true = zamknięcie okna tylko je chowa (boty działają, ikona w zasobniku). */
    public static void setTray(boolean available) {
        tray = available;
    }

    public static void show() {
        SwingUtilities.invokeLater(() -> {
            if (frame == null) {
                create();
            }
            frame.setVisible(true);
            frame.setExtendedState(frame.getExtendedState() & ~Frame.ICONIFIED);
            frame.toFront();
            frame.requestFocus();
        });
    }

    private static void create() {
        frame = new JFrame("TBoty");
        try {
            frame.setIconImage(javax.imageio.ImageIO.read(BotWindow.class.getResource("/data/icon.png")));
        } catch (Exception ignored) {
        }
        view = new View();
        frame.setContentPane(view);
        frame.setMinimumSize(new Dimension(760, 480));
        Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1280, scr.width), Math.min(820, scr.height));
        frame.setLocationRelativeTo(null);
        int[] b = view.loadUi();
        if (b != null && b.length == 4 && b[2] >= 760 && b[3] >= 480 && onScreen(b)) {
            frame.setBounds(b[0], b[1], b[2], b[3]);
        } else if (b != null && b.length == 1) {
            frame.setExtendedState(Frame.MAXIMIZED_BOTH);
        }
        boolean mod = pl.tboty.Main.MOD;
        frame.setDefaultCloseOperation(tray ? WindowConstants.HIDE_ON_CLOSE : mod ? WindowConstants.DO_NOTHING_ON_CLOSE : WindowConstants.EXIT_ON_CLOSE);
        // X w rogu okna: najpierw zapisz wszystko (ostatnio wpisane zmiany, stan okna)
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                view.flushAndSave();
                if (mod && !tray) {
                    frame.setExtendedState(Frame.ICONIFIED); // mod bez zasobnika: tylko minimalizuj (gra działa)
                }
            }
        });
    }

    /** Czy zapisane okno jest widoczne na którymś monitorze (np. po odłączeniu drugiego ekranu). */
    private static boolean onScreen(int[] b) {
        Rectangle r = new Rectangle(b[0], b[1], b[2], b[3]);
        for (var d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            Rectangle s = d.getDefaultConfiguration().getBounds();
            Rectangle i = s.intersection(r);
            if (!i.isEmpty() && i.width >= 200 && i.height >= 100) {
                return true;
            }
        }
        return false;
    }

    public static void hide() {
        SwingUtilities.invokeLater(() -> {
            if (frame != null) {
                if (tray) {
                    frame.setVisible(false);
                } else {
                    frame.setExtendedState(Frame.ICONIFIED);
                }
            }
        });
    }

    /** Zapis przy zamykaniu programu (np. z menu w zasobniku). */
    public static void saveNow() {
        if (view == null) {
            return;
        }
        try {
            if (SwingUtilities.isEventDispatchThread()) {
                view.flushAndSave();
            } else {
                SwingUtilities.invokeAndWait(view::flushAndSave);
            }
        } catch (Exception ignored) {
        }
    }

    // --- do testów (zrzuty ekranu)
    public static void testTab(int tab, int sel) {
        SwingUtilities.invokeLater(() -> {
            view.sel = sel;
            view.setTab(tab);
        });
    }
}
