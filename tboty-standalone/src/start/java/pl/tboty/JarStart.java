package pl.tboty;

import javax.swing.JOptionPane;
import java.awt.GraphicsEnvironment;

/**
 * Start z pliku .jar: skompilowane dla starej Javy (8), żeby przy za starej Javie pokazać czytelny komunikat
 * zamiast błędu "UnsupportedClassVersionError". Właściwy program wymaga Javy 21+.
 */
public final class JarStart {
    private JarStart() {
    }

    public static void main(String[] args) throws Exception {
        String v = System.getProperty("java.specification.version", "0");
        int major;
        try {
            major = Integer.parseInt(v.startsWith("1.") ? v.substring(2) : v.split("\\.")[0]);
        } catch (NumberFormatException e) {
            major = 0;
        }
        if (major < 21) {
            String msg = "TBoty wymaga Javy 21 lub nowszej (masz: " + v + ").\n\n"
                    + "Zainstaluj Javę 21 (np. Eclipse Temurin 21 z adoptium.net)\n"
                    + "albo użyj wersji Windows: TBoty.exe (ma Javę w środku).";
            System.err.println(msg);
            if (!GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, msg, "TBoty", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
        Class.forName("pl.tboty.Main").getMethod("main", String[].class).invoke(null, (Object) args);
    }
}
