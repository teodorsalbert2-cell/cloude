package pl.tboty;

import javax.swing.JOptionPane;
import java.awt.GraphicsEnvironment;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.zip.CRC32;

/**
 * Start z pliku TBoty-x.jar (dwuklik / java -jar) i z moda Minecrafta (pl.tboty.mod.TBotyMod).
 * Skompilowane dla starej Javy (8), żeby przy za starej Javie pokazać czytelny komunikat.
 * Właściwy program (META-INF/tboty/engine.jar, wymaga Javy 21+) ładujemy w osobnym class loaderze,
 * więc jego biblioteki (netty, gson, slf4j...) nie mieszają się z bibliotekami Minecrafta.
 */
public final class JarStart {
    private JarStart() {
    }

    public static void main(String[] args) throws Throwable {
        if (javaVersion() < 21) {
            String msg = "TBoty wymaga Javy 21 lub nowszej (masz: " + System.getProperty("java.specification.version") + ").\n\n"
                    + "Zainstaluj Javę 21 (np. Eclipse Temurin 21 z adoptium.net)\n"
                    + "albo użyj wersji Windows: TBoty.exe (ma Javę w środku).";
            System.err.println(msg);
            if (!GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, msg, "TBoty", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
        File self = selfJar();
        if (self != null && System.getProperty("tboty.jarHome") == null) {
            System.setProperty("tboty.jarHome", self.getParentFile().getAbsolutePath());
        }
        start(args);
    }

    public static int javaVersionPublic() {
        return javaVersion();
    }

    static int javaVersion() {
        String v = System.getProperty("java.specification.version", "0");
        try {
            return Integer.parseInt(v.startsWith("1.") ? v.substring(2) : v.split("\\.")[0]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static File selfJar() {
        try {
            File f = new File(JarStart.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return f.isFile() ? f : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Class loader programu (mod sięga przez niego do pl.tboty.ui.Embed). */
    public static volatile ClassLoader loader;

    /** Uruchamia pl.tboty.Main z engine.jar w osobnym class loaderze (w bieżącym wątku). */
    public static void start(String[] args) throws Throwable {
        ClassLoader cl = engine();
        loader = cl;
        Thread.currentThread().setContextClassLoader(cl);
        try {
            Class.forName("pl.tboty.Main", true, cl).getMethod("main", String[].class).invoke(null, (Object) args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static ClassLoader engine() throws Exception {
        byte[] data;
        try (InputStream in = JarStart.class.getResourceAsStream("/META-INF/tboty/engine.jar")) {
            if (in == null) {
                throw new IllegalStateException("Brak META-INF/tboty/engine.jar w pliku TBoty - pobierz plik jeszcze raz.");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 22);
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            data = out.toByteArray();
        }
        CRC32 crc = new CRC32();
        crc.update(data);
        File dir = new File(System.getProperty("java.io.tmpdir"), "TBoty");
        dir.mkdirs();
        File f = new File(dir, "engine-" + Long.toHexString(crc.getValue()) + ".jar");
        if (!f.isFile() || f.length() != data.length) {
            File tmp = new File(dir, f.getName() + "." + System.nanoTime() + ".part");
            try (OutputStream o = new FileOutputStream(tmp)) {
                o.write(data);
            }
            if (!tmp.renameTo(f)) {
                f.delete();
                if (!tmp.renameTo(f)) {
                    f = tmp; // inny proces właśnie zapisał ten sam plik - użyj własnej kopii
                }
            }
        }
        // rodzic = loader platformy (tylko JDK), nie classpath aplikacji/Minecrafta
        ClassLoader parent = ClassLoader.getSystemClassLoader().getParent();
        return new URLClassLoader(new URL[]{f.toURI().toURL()}, parent);
    }
}
