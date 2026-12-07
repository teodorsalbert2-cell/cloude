package pl.tboty.panel;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * "TBoty Panel.exe": otwiera panel botów (mod TBoty w Minecrafcie, http://localhost:25599)
 * w osobnym oknie Edge albo Chrome - tak jak stary TBoty Panel.exe, ale na podpisanym starterze Javy.
 */
public final class PanelLauncher {
    static final String URL = "http://localhost:25599";

    private PanelLauncher() {
    }

    public static void main(String[] args) throws Exception {
        String[] app = {"--app=" + URL, "--window-size=1350,850"};
        for (String exe : browsers()) {
            if (new File(exe).isFile()) {
                List<String> cmd = new ArrayList<>(List.of(exe));
                cmd.addAll(List.of(app));
                new ProcessBuilder(cmd).start();
                return;
            }
        }
        // Edge jest w każdym Windows 10/11 - "start" znajdzie go także poza typowym folderem
        new ProcessBuilder("cmd", "/c", "start", "", "msedge", app[0], app[1]).start();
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
