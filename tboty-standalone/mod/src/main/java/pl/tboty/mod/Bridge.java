package pl.tboty.mod;

import pl.tboty.JarStart;

import java.lang.reflect.Method;

/** Połączenie z programem TBoty (osobny class loader) - tylko typy z JDK, przez refleksję. */
final class Bridge {
    private static Method ready, open, close, resize, wantClose, version, frame, mouse, wheel, key, typed, escape;
    private static boolean failed;

    private Bridge() {
    }

    /** Czy program TBoty jest gotowy. Nigdy nie rzuca wyjątku (gra nie może się wysypać). */
    static synchronized boolean ok() {
        try {
            if (ready != null) {
                return call(ready) == Boolean.TRUE;
            }
            if (failed) {
                return false;
            }
            ClassLoader cl = JarStart.loader;
            if (cl == null) {
                return false;
            }
            Class<?> e = Class.forName("pl.tboty.ui.Embed", true, cl);
            Method r = e.getMethod("ready");
            open = e.getMethod("open", int.class, int.class);
            close = e.getMethod("close");
            resize = e.getMethod("resize", int.class, int.class);
            wantClose = e.getMethod("wantClose");
            version = e.getMethod("version");
            frame = e.getMethod("frame", int[].class);
            mouse = e.getMethod("mouse", int.class, int.class, int.class, int.class, int.class);
            wheel = e.getMethod("wheel", int.class, int.class, double.class, int.class);
            key = e.getMethod("key", int.class, int.class, boolean.class);
            typed = e.getMethod("typed", char.class, int.class);
            escape = e.getMethod("escape");
            ready = r;
            return call(ready) == Boolean.TRUE;
        } catch (Throwable t) {
            failed = true;
            error = String.valueOf(t);
            TBotyMod.LOG("Brak połączenia z TBoty: " + t);
            return false;
        }
    }

    /** Opis błędu do pokazania na ekranie (null = brak błędu). */
    static volatile String error;

    private static Object call(Method m, Object... args) {
        if (m == null) {
            return null;
        }
        try {
            return m.invoke(null, args);
        } catch (Throwable t) {
            TBotyMod.LOG(m.getName() + ": " + t);
            if (error == null) {
                error = String.valueOf(t.getCause() != null ? t.getCause() : t);
            }
            return null;
        }
    }

    static void open(int w, int h) {
        call(open, w, h);
    }

    static void close() {
        call(close);
    }

    static void resize(int w, int h) {
        call(resize, w, h);
    }

    static boolean wantClose() {
        return call(wantClose) == Boolean.TRUE;
    }

    static int version() {
        Object v = call(version);
        return v instanceof Integer i ? i : 0;
    }

    static int[] frame(int[] wh) {
        Object v = call(frame, (Object) wh);
        return v instanceof int[] a ? a : null;
    }

    static void mouse(int kind, int x, int y, int button, int mods) {
        call(mouse, kind, x, y, button, mods);
    }

    static void wheel(int x, int y, double amount, int mods) {
        call(wheel, x, y, amount, mods);
    }

    static void key(int vk, int mods, boolean press) {
        call(key, vk, mods, press);
    }

    static void typed(char c, int mods) {
        call(typed, c, mods);
    }

    static boolean escape() {
        return call(escape) == Boolean.TRUE;
    }
}
