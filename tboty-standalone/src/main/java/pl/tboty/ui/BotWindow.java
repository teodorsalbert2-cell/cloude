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
        frame.setDefaultCloseOperation(tray ? WindowConstants.HIDE_ON_CLOSE : WindowConstants.EXIT_ON_CLOSE);
    }

    // --- do testów (zrzuty ekranu)
    public static void testTab(int tab, int sel) {
        SwingUtilities.invokeLater(() -> {
            view.sel = sel;
            view.setTab(tab);
        });
    }
}
