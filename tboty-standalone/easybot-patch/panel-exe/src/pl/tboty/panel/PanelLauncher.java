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
        // gra jeszcze nie działa -> strona "czekam", która sama przejdzie do panelu, gdy Minecraft z TBoty wystartuje
        String target = reachable() ? URL : waitPage();
        String[] app = {"--app=" + target, "--window-size=1350,850"};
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

    static boolean reachable() {
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", 25599), 400);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Lokalna strona: sprawdza co 2 s, czy panel w grze działa, i wtedy przechodzi do niego. */
    static String waitPage() {
        try {
            java.nio.file.Path f = java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "tboty-panel-czekam.html");
            java.nio.file.Files.writeString(f, PAGE, java.nio.charset.StandardCharsets.UTF_8);
            return f.toUri().toString();
        } catch (Exception e) {
            return URL;
        }
    }

    private static final String PAGE = """
<!DOCTYPE html><html lang="pl"><head><meta charset="utf-8"><title>TBoty</title>
<style>body{margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#0f1115;color:#e6e8ec;font:15px/1.5 system-ui,Segoe UI,sans-serif}
.c{max-width:560px;padding:28px 32px;background:#171a21;border:1px solid #262a33;border-radius:12px}h1{font-size:20px;margin:0 0 10px}
.d{color:#8b92a0}ol{padding-left:20px}.dot{display:inline-block;width:9px;height:9px;border-radius:50%;background:#f0b43c;margin-right:8px;animation:p 1s infinite alternate}
@keyframes p{to{opacity:.3}}</style></head><body><div class="c">
<h1><span class="dot"></span>Czekam na Minecrafta z TBoty...</h1>
<div class="d">Panel działa w grze. Gdy tylko Minecraft z modem się włączy, to okno samo przejdzie do panelu.</div>
<ol class="d"><li>Włącz Minecrafta (Fabric 1.21.4) i poczekaj na menu główne.</li>
<li>W folderze <b>mods</b> ma być <b>easybot-1.2.6-proxy.jar</b> (tylko jeden easybot, bez tboty-proxy-1.0.0.jar).</li>
<li>Panel można też otworzyć w grze: przycisk „Panel” w menu botów albo klawisz K.</li></ol>
<div class="d" id="s">Sprawdzam...</div></div>
<script>let n=0;async function t(){n++;try{await fetch('http://localhost:25599/api/state',{mode:'no-cors',cache:'no-store'});location.href='http://localhost:25599/';return}catch(e){}
document.getElementById('s').textContent='Gra jeszcze nie odpowiada (próba '+n+')';setTimeout(t,2000)}t();</script></body></html>
""";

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
