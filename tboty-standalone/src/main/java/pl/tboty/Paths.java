package pl.tboty;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Folder z danymi programu (configi, logi, proxy).
 * Domyślnie "dane" obok TBoty.exe; jeśli tam nie da się pisać - %APPDATA%\TBoty.
 * Można wymusić: -Dtboty.data=ścieżka
 */
public final class Paths {
    private static Path data;

    private Paths() {
    }

    public static synchronized Path data() {
        if (data == null) {
            String forced = System.getProperty("tboty.data");
            Path p;
            if (forced != null && !forced.isBlank()) {
                p = Path.of(forced);
            } else {
                String home = System.getProperty("tboty.home");
                String exe = System.getProperty("jpackage.app-path");
                Path jar = fatJar();
                Path base = home != null ? Path.of(home).toAbsolutePath().getParent()
                        : exe != null ? Path.of(exe).toAbsolutePath().getParent()
                        : jar != null ? jar.getParent() : Path.of("").toAbsolutePath();
                p = base.resolve("dane");
                if (!writable(p)) {
                    String appdata = System.getenv("APPDATA");
                    p = (appdata != null ? Path.of(appdata) : Path.of(System.getProperty("user.home"))).resolve("TBoty");
                }
            }
            try {
                Files.createDirectories(p);
            } catch (Exception ignored) {
            }
            data = p;
        }
        return data;
    }

    /** Plik TBoty-<wersja>.jar, z którego działa program (dane obok niego, nie w folderze startowym). */
    private static Path fatJar() {
        try {
            Path p = Path.of(Paths.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toAbsolutePath();
            String n = p.getFileName().toString();
            return n.startsWith("TBoty-") && n.endsWith(".jar") && java.nio.file.Files.isRegularFile(p) ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean writable(Path p) {
        try {
            Files.createDirectories(p);
            Path test = p.resolve(".test");
            Files.writeString(test, "1");
            Files.delete(test);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static Path file(String name) {
        return data().resolve(name);
    }
}
