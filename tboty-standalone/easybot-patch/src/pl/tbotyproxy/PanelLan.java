package pl.tbotyproxy;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Panel z innego komputera w tej samej sieci (LAN / Wi-Fi): http://IP-tego-komputera:25599.
 * Tylko adresy prywatne (192.168.x.x, 10.x.x.x, 172.16-31.x.x, 100.64-127.x.x) i ten komputer - z internetu nie.
 * Wyłączenie: config/tboty-panel.txt -> lan=0 (i restart gry).
 */
public final class PanelLan {
   private static Boolean on;

   private PanelLan() {
   }

   private static Path file() {
      return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("tboty-panel.txt");
   }

   public static synchronized boolean enabled() {
      if (on == null) {
         on = true;
         try {
            Path f = file();
            if (Files.exists(f)) {
               for (String l : Files.readAllLines(f)) {
                  l = l.strip();
                  if (l.startsWith("lan=")) {
                     on = !l.substring(4).strip().equals("0");
                  }
               }
            } else {
               Files.write(f, List.of("# TBoty - panel botow (port 25599)",
                  "# lan=1 - panel dostepny tez z innych komputerow w tej samej sieci (http://IP:25599), lan=0 - tylko ten komputer",
                  "lan=1"));
            }
         } catch (Throwable ignored) {
         }
      }
      return on;
   }

   /** Adres prywatny (sieć lokalna) albo ten komputer. */
   static boolean privateAddr(InetAddress a) {
      if (a == null) {
         return false;
      }
      if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress()) {
         return true;
      }
      if (a instanceof Inet4Address) {
         byte[] b = a.getAddress();
         int x = b[0] & 255, y = b[1] & 255;
         return x == 100 && y >= 64 && y <= 127; // CGNAT / Tailscale
      }
      if (a.getAddress().length == 16) { // IPv6 ULA fc00::/7
         return (a.getAddress()[0] & 0xfe) == 0xfc;
      }
      return false;
   }

   /** Połączenie przyjmujemy tylko z sieci lokalnej. */
   public static boolean allowed(Socket s) {
      InetAddress a = s.getInetAddress();
      return a != null && (a.isLoopbackAddress() || enabled() && privateAddr(a));
   }

   /** Nagłówek Host: localhost albo adres IP z sieci lokalnej (bez nazw domen - ochrona przed podszywaniem). */
   public static boolean hostOk(String host) {
      if (host == null) {
         return false;
      }
      if (host.equals("localhost:25599") || host.equals("127.0.0.1:25599") || host.equals("[::1]:25599")) {
         return true;
      }
      if (!enabled() || !host.endsWith(":25599")) {
         return false;
      }
      String ip = host.substring(0, host.length() - 6);
      if (!ip.matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")) {
         return false;
      }
      try {
         return privateAddr(InetAddress.getByName(ip));
      } catch (Throwable t) {
         return false;
      }
   }

   /** Adresy, pod którymi inne komputery widzą panel. */
   public static List<String> urls() {
      List<String> out = new ArrayList<>();
      if (!enabled()) {
         return out;
      }
      try {
         for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!n.isUp() || n.isLoopback() || n.isVirtual()) {
               continue;
            }
            String name = (n.getDisplayName() + " " + n.getName()).toLowerCase();
            if (name.contains("vmware") || name.contains("virtualbox") || name.contains("hyper-v") || name.contains("vethernet") || name.contains("docker")) {
               continue;
            }
            for (InetAddress a : Collections.list(n.getInetAddresses())) {
               if (a instanceof Inet4Address && privateAddr(a) && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) {
                  out.add("http://" + a.getHostAddress() + ":25599");
               }
            }
         }
      } catch (Throwable ignored) {
      }
      return out;
   }

   public static String json() {
      StringBuilder sb = new StringBuilder("{\"lan\":").append(enabled()).append(",\"urls\":[");
      List<String> u = urls();
      for (int i = 0; i < u.size(); i++) {
         sb.append(i > 0 ? "," : "").append(PanelGui.js(u.get(i)));
      }
      return sb.append("]}").toString();
   }
}
