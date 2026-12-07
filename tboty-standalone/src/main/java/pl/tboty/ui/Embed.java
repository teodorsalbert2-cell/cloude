package pl.tboty.ui;

import javax.swing.JComponent;
import javax.swing.RepaintManager;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.DefaultKeyboardFocusManager;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * Okno TBoty wewnątrz Minecrafta (mod): ten sam View co w programie, rysowany do obrazka,
 * który mod pokazuje jako ekran gry; mysz i klawiatura z gry trafiają tutaj.
 * Wszystkie metody publiczne są wołane przez mod (refleksją, inny class loader) - tylko typy z JDK.
 */
public final class Embed {
    static volatile boolean on;
    private static View view;
    private static volatile boolean active, ready, wantClose;
    private static Component owner;
    private static final Object LOCK = new Object();
    private static int[] front = new int[0];
    private static int fw, fh, reqW = 1280, reqH = 720;
    private static volatile int version;
    private static long lastClick;
    private static int clicks, lastX, lastY, lastBtn;

    private Embed() {
    }

    /** Wołane z Main zamiast otwierania osobnego okna. */
    public static void start() throws Exception {
        on = true;
        SwingUtilities.invokeAndWait(() -> {
            KeyboardFocusManager.setCurrentKeyboardFocusManager(new Kfm());
            RepaintManager.currentManager((JComponent) null).setDoubleBufferingEnabled(false);
            view = new View();
            view.setBounds(0, 0, reqW, reqH);
            view.loadUi();
            owner = view;
        });
        new javax.swing.Timer(40, e -> paint()).start();
        ready = true;
    }

    public static boolean ready() {
        return ready;
    }

    /** Ekran gry otwarty (rozmiar w pikselach okna gry). */
    public static void open(int w, int h) {
        wantClose = false;
        resize(w, h);
        active = true;
    }

    public static void close() {
        active = false;
        SwingUtilities.invokeLater(() -> {
            if (view != null) {
                view.flushAndSave();
            }
        });
    }

    public static void resize(int w, int h) {
        reqW = Math.max(320, Math.min(8192, w));
        reqH = Math.max(200, Math.min(8192, h));
    }

    /** "×" w menu botów: mod zamyka ekran. */
    static void requestClose() {
        wantClose = true;
    }

    public static boolean wantClose() {
        boolean w = wantClose;
        wantClose = false;
        return w;
    }

    public static int version() {
        return version;
    }

    /** Ostatnia klatka (ARGB): zwraca piksele, wh[0]=szerokość, wh[1]=wysokość. */
    public static int[] frame(int[] wh) {
        synchronized (LOCK) {
            wh[0] = fw;
            wh[1] = fh;
            return front;
        }
    }

    private static void paint() {
        if (!active || view == null) {
            return;
        }
        try {
            if (view.getWidth() != reqW || view.getHeight() != reqH) {
                view.setBounds(0, 0, reqW, reqH);
            }
            int w = reqW, h = reqH;
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            view.paint(g);
            g.dispose();
            int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
            for (int i = 0; i < px.length; i++) {
                px[i] |= 0xff000000; // nieprzezroczyste
            }
            synchronized (LOCK) {
                front = px;
                fw = w;
                fh = h;
            }
            version++;
        } catch (Throwable t) {
            System.out.println("[TBoty] rysowanie: " + t);
        }
    }

    // ------------------------------------------------------------------ fokus

    static void focus(Component c) {
        Component old = owner;
        if (old == c) {
            return;
        }
        owner = c;
        if (old != null) {
            for (FocusListener l : old.getFocusListeners()) {
                l.focusLost(new FocusEvent(old, FocusEvent.FOCUS_LOST, false, c));
            }
        }
        for (FocusListener l : c.getFocusListeners()) {
            l.focusGained(new FocusEvent(c, FocusEvent.FOCUS_GAINED, false, old));
        }
    }

    /** Fokus wirtualny dla okna w grze; prawdziwe okna (np. wybór pliku) działają normalnie. */
    private static final class Kfm extends DefaultKeyboardFocusManager {
        @Override
        public Component getFocusOwner() {
            Component real = super.getFocusOwner();
            return real != null ? real : on && active ? owner : null;
        }

        @Override
        public boolean dispatchEvent(AWTEvent e) {
            if ((e instanceof KeyEvent || e instanceof FocusEvent) && view != null && e.getSource() instanceof Component c
                    && (c == view || SwingUtilities.isDescendingFrom(c, view))) {
                return false; // nasze zdarzenia idą prosto do komponentu
            }
            return super.dispatchEvent(e);
        }
    }

    // ------------------------------------------------------------------ wejście

    /** kind: 0 wciśnięcie, 1 puszczenie, 2 ruch, 3 przeciąganie; button: 1 lewy, 2 środkowy, 3 prawy (AWT). */
    public static void mouse(int kind, int x, int y, int button, int mods) {
        SwingUtilities.invokeLater(() -> {
            if (view == null) {
                return;
            }
            try {
                Component target = SwingUtilities.getDeepestComponentAt(view, x, y);
                if (target == null) {
                    target = view;
                }
                long now = System.currentTimeMillis();
                int id;
                switch (kind) {
                    case 0 -> {
                        id = MouseEvent.MOUSE_PRESSED;
                        clicks = now - lastClick < 300 && Math.abs(x - lastX) < 5 && Math.abs(y - lastY) < 5 && button == lastBtn ? clicks + 1 : 1;
                        lastClick = now;
                        lastX = x;
                        lastY = y;
                        lastBtn = button;
                        focus(target instanceof JTextComponent ? target : view);
                    }
                    case 1 -> id = MouseEvent.MOUSE_RELEASED;
                    case 3 -> id = MouseEvent.MOUSE_DRAGGED;
                    default -> id = MouseEvent.MOUSE_MOVED;
                }
                int ex = awtMods(mods);
                if (kind == 0 || kind == 3) {
                    ex |= button == 3 ? InputEvent.BUTTON3_DOWN_MASK : button == 2 ? InputEvent.BUTTON2_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
                }
                // przeciąganie/puszczenie trafia tam, gdzie zaczęło się kliknięcie (zaznaczanie tekstu)
                if ((kind == 1 || kind == 3) && pressTarget != null) {
                    target = pressTarget;
                }
                if (kind == 0) {
                    pressTarget = target;
                }
                Point p = SwingUtilities.convertPoint(view, x, y, target);
                int cc = kind == 0 || kind == 1 ? clicks : 0;
                target.dispatchEvent(new MouseEvent(target, id, now, ex, p.x, p.y, cc, false, kind == 2 || kind == 3 ? MouseEvent.NOBUTTON : button));
                if (kind == 1) {
                    if (target == pressTarget) {
                        target.dispatchEvent(new MouseEvent(target, MouseEvent.MOUSE_CLICKED, now, ex, p.x, p.y, cc, false, button));
                    }
                    pressTarget = null;
                }
            } catch (Throwable t) {
                System.out.println("[TBoty] mysz: " + t);
            }
        });
    }

    private static Component pressTarget;

    public static void wheel(int x, int y, double amount, int mods) {
        SwingUtilities.invokeLater(() -> {
            if (view == null) {
                return;
            }
            int rot = amount > 0 ? 1 : amount < 0 ? -1 : 0;
            view.dispatchEvent(new MouseWheelEvent(view, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), awtMods(mods), x, y, x, y, 0, false,
                    MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, rot, rot));
        });
    }

    /** Klawisz (kod AWT VK_*). */
    public static void key(int vk, int mods, boolean press) {
        SwingUtilities.invokeLater(() -> {
            if (view == null) {
                return;
            }
            try {
                Component o = owner != null ? owner : view;
                KeyEvent e = new KeyEvent(o, press ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, System.currentTimeMillis(), awtMods(mods), vk, KeyEvent.CHAR_UNDEFINED);
                if (press && view.key(e)) {
                    return;
                }
                o.dispatchEvent(e);
            } catch (Throwable t) {
                System.out.println("[TBoty] klawisz: " + t);
            }
        });
    }

    public static void typed(char ch, int mods) {
        SwingUtilities.invokeLater(() -> {
            if (view == null) {
                return;
            }
            try {
                Component o = owner != null ? owner : view;
                KeyEvent e = new KeyEvent(o, KeyEvent.KEY_TYPED, System.currentTimeMillis(), awtMods(mods), KeyEvent.VK_UNDEFINED, ch);
                if (view.key(e)) {
                    return;
                }
                o.dispatchEvent(e);
            } catch (Throwable t) {
                System.out.println("[TBoty] znak: " + t);
            }
        });
    }

    /** Esc: true = menu botów użyło klawisza (np. anulowanie "Do wybranego"), false = mod zamyka ekran. */
    public static boolean escape() {
        boolean[] used = {false};
        try {
            SwingUtilities.invokeAndWait(() -> {
                if (view == null) {
                    return;
                }
                Component o = owner != null ? owner : view;
                used[0] = view.key(new KeyEvent(o, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
                if (!used[0] && o instanceof JTextComponent) {
                    focus(view); // Esc w polu tekstowym: tylko wyjdź z pola
                    used[0] = true;
                }
            });
        } catch (Exception ignored) {
        }
        return used[0];
    }

    /** Modyfikatory z GLFW (1 Shift, 2 Ctrl, 4 Alt) na AWT. */
    private static int awtMods(int glfw) {
        int m = 0;
        if ((glfw & 1) != 0) {
            m |= InputEvent.SHIFT_DOWN_MASK;
        }
        if ((glfw & 2) != 0) {
            m |= InputEvent.CTRL_DOWN_MASK;
        }
        if ((glfw & 4) != 0) {
            m |= InputEvent.ALT_DOWN_MASK;
        }
        return m;
    }
}
