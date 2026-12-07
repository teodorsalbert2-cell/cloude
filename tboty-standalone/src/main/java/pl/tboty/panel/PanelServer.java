package pl.tboty.panel;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import pl.tboty.AfkHook;
import pl.tboty.Bots;
import pl.tboty.NameGen;
import pl.tboty.bot.Bot;
import pl.tboty.bot.Text;
import pl.tboty.proxy.Proxies;
import pl.tboty.proxy.ProxyEntry;

public final class PanelServer {
   public static final int PORT = 25599;
   private static ServerSocket server;
   private static final ExecutorService POOL = Executors.newFixedThreadPool(4, var0 -> {
      Thread var1 = new Thread(var0, "TBoty-Panel");
      var1.setDaemon(true);
      return var1;
   });
   private static volatile String page;

   public static boolean start() {
      try {
         server = new ServerSocket(25599, 50, InetAddress.getLoopbackAddress());
         Thread var1 = new Thread(() -> {
            while (!server.isClosed()) {
               try {
                  Socket var0 = server.accept();
                  POOL.execute(() -> serve(var0));
               } catch (IOException var1x) {
                  if (!server.isClosed()) {
                     Proxies.LOG.warn("Panel: {}", var1x.getMessage());
                  }
               }
            }
         }, "TBoty-Panel-Accept");
         var1.setDaemon(true);
         var1.start();
         Proxies.LOG.info("Panel botów: http://localhost:{}", 25599);
         return true;
      } catch (Throwable var2) {
         Proxies.LOG.error("Nie mogę uruchomić panelu na porcie {}: {}", 25599, var2.toString());
         return false;
      }
   }

   private static void serve(Socket var0) {
      try {
         Socket var1 = var0;

         label98: {
            label92: {
               try {
                  var0.setSoTimeout(10000);
                  BufferedInputStream var2 = new BufferedInputStream(var0.getInputStream());
                  String var3 = readLine(var2);
                  if (var3 != null && !var3.isEmpty()) {
                     String[] var4 = var3.split(" ");
                     if (var4.length < 2) {
                        break label98;
                     }

                     HashMap<String, String> var5 = new HashMap<>();
                     int var7 = 0;

                     String var6;
                     while ((var6 = readLine(var2)) != null && !var6.isEmpty() && var7++ < 100) {
                        int var8 = var6.indexOf(58);
                        if (var8 > 0) {
                           var5.put(var6.substring(0, var8).trim().toLowerCase(Locale.ROOT), var6.substring(var8 + 1).trim());
                        }
                     }

                     int var18 = 0;

                     try {
                        var18 = Integer.parseInt(var5.getOrDefault("content-length", "0"));
                     } catch (NumberFormatException var15) {
                     }

                     var18 = Math.max(0, Math.min(var18, 65536));
                     byte[] var9 = var2.readNBytes(var18);
                     String var10 = var4[1];
                     String var11 = "";
                     int var12 = var10.indexOf(63);
                     if (var12 >= 0) {
                        var11 = var10.substring(var12 + 1);
                        var10 = var10.substring(0, var12);
                     }

                     OutputStream var13 = var0.getOutputStream();
                     handle(
                        new PanelServer.Req(var4[0], var10, var11, var5, var9),
                        (var1x, var2x, var3x) -> {
                           byte[] var4x = var3x.getBytes(StandardCharsets.UTF_8);
                           String var5x = "HTTP/1.1 "
                              + var1x
                              + " "
                              + (var1x == 200 ? "OK" : "Error")
                              + "\r\nContent-Type: "
                              + var2x
                              + "\r\nContent-Length: "
                              + var4x.length
                              + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
                           var13.write(var5x.getBytes(StandardCharsets.US_ASCII));
                           var13.write(var4x);
                           var13.flush();
                        }
                     );
                     break label92;
                  }
               } catch (Throwable var16) {
                  if (var0 != null) {
                     try {
                        var1.close();
                     } catch (Throwable var14) {
                        var16.addSuppressed(var14);
                     }
                  }

                  throw var16;
               }

               if (var0 != null) {
                  var0.close();
               }

               return;
            }

            if (var0 != null) {
               var0.close();
            }

            return;
         }

         if (var0 != null) {
            var0.close();
         }
      } catch (Throwable var17) {
      }
   }

   private static String readLine(InputStream var0) throws IOException {
      ByteArrayOutputStream var1 = new ByteArrayOutputStream();

      int var2;
      while ((var2 = var0.read()) != -1 && var2 != 10) {
         if (var2 != 13) {
            var1.write(var2);
         }

         if (var1.size() > 8192) {
            break;
         }
      }

      return var2 == -1 && var1.size() == 0 ? null : var1.toString(StandardCharsets.UTF_8);
   }

   private static void handle(PanelServer.Req var0, PanelServer.Res var1) throws IOException {
      try {
         String var2 = var0.header("Host");
         if (var2 == null || !var2.equals("localhost:25599") && !var2.equals("127.0.0.1:25599")) {
            var1.send(403, "text/plain", "forbidden");
            return;
         }

         String var3 = var0.path();
         String var4 = var0.method();
         if (var4.equals("GET") && (var3.equals("/") || var3.equals("/index.html"))) {
            var1.send(200, "text/html; charset=utf-8", page());
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/state")) {
            var1.send(200, "application/json; charset=utf-8", state());
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/screen")) {
            var1.send(200, "application/json; charset=utf-8", Screen.state(var0.query()));
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/proxies")) {
            var1.send(200, "application/json; charset=utf-8", proxyState());
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/console")) {
            int var7 = clampInt(var0.query().getOrDefault("slot", "0"), 0, 0, Bots.bots.length - 1);
            var1.send(200, "application/json; charset=utf-8", console(var7));
            return;
         }

         if (var4.equals("POST") && var3.startsWith("/api/")) {
            if (!"1".equals(var0.header("X-TBoty"))) {
               var1.send(403, "text/plain", "forbidden");
               return;
            }

            String var5 = action(var3.substring(5), form(var0.body()));
            var1.send(200, "application/json; charset=utf-8", "{\"msg\":" + js(var5) + "}");
            return;
         }

         var1.send(404, "text/plain", "not found");
      } catch (Throwable var6) {
         Proxies.LOG.error("Panel: błąd", var6);
         var1.send(500, "application/json; charset=utf-8", "{\"msg\":" + js("błąd: " + var6) + "}");
      }
   }

   private static String page() {
      if (page == null) {
         try (InputStream in = PanelServer.class.getResourceAsStream("/panel/index.html")) {
            page = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            try (InputStream f = PanelServer.class.getResourceAsStream("/panel/poppins.ttf")) {
               if (f != null) {
                  page = page.replace("%FONT%", java.util.Base64.getEncoder().encodeToString(f.readAllBytes()));
               }
            }
         } catch (Exception e) {
            page = "brak panelu: " + e;
         }
      }
      return page;
   }

   private static Map<String, String> form(byte[] var0) {
      HashMap<String, String> var1 = new HashMap<>();
      String var2 = new String(var0, StandardCharsets.UTF_8);

      for (String var6 : var2.split("&")) {
         if (!var6.isEmpty()) {
            int var7 = var6.indexOf(61);
            String var8 = URLDecoder.decode(var7 < 0 ? var6 : var6.substring(0, var7), StandardCharsets.UTF_8);
            String var9 = var7 < 0 ? "" : URLDecoder.decode(var6.substring(var7 + 1), StandardCharsets.UTF_8);
            var1.put(var8, var9);
         }
      }

      return var1;
   }

   public static int chatWaiting() {
      return Screen.ChatQueue.waiting();
   }

   /** Akcja z okna programu (te same co w panelu, bez HTTP). */
   public static String act(String name, Map<String, String> p) {
      try {
         return action(name, p);
      } catch (Throwable t) {
         Proxies.LOG.error("Akcja {}: {}", name, t.toString());
         return "!Błąd: " + t.getMessage();
      }
   }

   private static String action(String var0, Map<String, String> var1) throws Exception {
      switch (var0) {
         case "launch":
            onGame(Bots::launch);
            return "Uruchamiam boty (" + Bots.count + ")";
         case "stopAll":
            PanelServer.Broadcast.cancel();
            onGame(Bots::disconnectAll);
            return "Rozłączam wszystkie boty";
         case "count":
            int var17 = Math.max(1, Math.min(Integer.parseInt(var1.getOrDefault("n", "0").trim()), 500));
            onGame(() -> {
               Bots.setCount(var17);
               Bots.save();
            });
            return "Liczba botów: " + var17;
         case "stop":
            Bot var16 = bot(var1);
            if (var16 == null) {
               return "Brak bota w tym slocie";
            }

            onGame(var16::disconnect);
            return "Rozłączam " + var16.name;
         case "start":
            int var15 = slot(var1);
            if (var15 >= Bots.count) {
               return "Slot poza liczbą botów";
            } else {
               Bot var21 = Bots.bots[var15];
               if (var21 != null && var21.active()) {
                  return var21.name + " już działa";
               } else {
                  if (!setQueued(var15, System.currentTimeMillis())) {
                     return "Nie mogę uruchomić";
                  }

                  return "Uruchamiam slot " + (var15 + 1);
               }
            }
         case "restartOffline":
            int var14 = 0;
            long var20 = System.currentTimeMillis();

            for (int var7 = 0; var7 < Bots.count; var7++) {
               Bot var8 = Bots.bots[var7];
               if (var8 != null && !var8.active() && setQueued(var7, var20 + var14 * 3000L)) {
                  var14++;
               }
            }

            return var14 == 0 ? "Nie ma rozłączonych botów" : "Uruchamiam ponownie " + var14 + " bot(ów), co 3 s";
         case "chat":
            String var13 = var1.getOrDefault("text", "").trim();
            if (var13.isEmpty()) {
               return "Pusta wiadomość";
            } else if ("all".equals(var1.get("slot"))) {
               int var19 = clampInt((String)var1.get("min"), 10, 0, 600);
               int var6 = Math.max(var19, clampInt((String)var1.get("max"), 15, 0, 600));
               return PanelServer.Broadcast.add(var13, var19, var6);
            } else {
               Bot var5 = bot(var1);
               if (var5 != null && var5.state() == Bot.State.PLAY) {
                  onGame(() -> var5.chat(var13));
                  return "Wysłano jako " + var5.name;
               }

               return "Bot nie jest online";
            }
         case "cancelBroadcast":
            return PanelServer.Broadcast.cancel();
         case "afk":
            boolean wasOn = afkOn();
            AfkHook.toggle();
            return wasOn ? "AFK: wyłączam" : "AFK: włączam";
         case "proxyImport":
            int var11 = Proxies.importText(var1.getOrDefault("text", ""), "1".equals(var1.get("replace")));
            return ("1".equals(var1.get("replace")) ? "Zastąpiono listę: " : "Dodano: ") + var11 + " proxy";
         case "proxyRemove":
            return Proxies.remove(var1.getOrDefault("key", "")) ? "Usunięto proxy" : "Nie znaleziono proxy";
         case "proxyClear":
            Proxies.clear();
            return "Wyczyszczono listę proxy";
         case "proxyUnbad":
            Proxies.unbad(var1.getOrDefault("key", ""));
            return "Proxy znów będzie używane";
         case "clearBad":
            Proxies.clearBad();
            return "Wyczyszczono listę złych proxy";
         case "proxySettings":
            Proxies.reload();
            synchronized (Proxies.class) {
               if (var1.containsKey("perProxy")) {
                  Proxies.perProxy = clampInt((String)var1.get("perProxy"), Proxies.perProxy, 1, 50);
               }

               if (var1.containsKey("require")) {
                  Proxies.requireProxy = "1".equals(var1.get("require"));
               }

               if (var1.containsKey("type")) {
                  Proxies.type = ProxyEntry.Type.valueOf(((String)var1.get("type")).toUpperCase(Locale.ROOT));
               }

               if (var1.containsKey("auto")) {
                  Proxies.autoReplace = "1".equals(var1.get("auto"));
               }

               if (var1.containsKey("reset")) {
                  Proxies.reconnectOnReset = "1".equals(var1.get("reset"));
               }

               Proxies.save();
               return "Zapisano ustawienia proxy";
            }
         case "quit":
            new Thread(() -> {
               try {
                  Thread.sleep(500L);
               } catch (InterruptedException ignored) {
               }
               pl.tboty.Main.exit();
            }).start();
            return "Zamykam TBoty (boty zostaną rozłączone)";
         default:
            String screen = Screen.action(var0, var1);
            return screen != null ? screen : Extra.action(var0, var1);
      }
   }

   static int clampInt(String var0, int var1, int var2, int var3) {
      try {
         return Math.max(var2, Math.min(var3, Integer.parseInt(var0.trim())));
      } catch (Exception var5) {
         return var1;
      }
   }

   static int slot(Map<String, String> var0) {
      int var1 = Integer.parseInt(var0.getOrDefault("slot", "-1").trim());
      if (var1 >= 0 && var1 < Bots.bots.length) {
         return var1;
      } else {
         throw new IllegalArgumentException("zły slot");
      }
   }

   private static Bot bot(Map<String, String> var0) {
      return Bots.bots[slot(var0)];
   }

   private static boolean afkOn() {
      return AfkHook.on();
   }

   private static String state() {
      StringBuilder var0 = new StringBuilder(8192);
      int var1 = Math.min(Bots.count, Bots.bots.length);
      int var2 = 0;
      int var3 = 0;
      int var4 = 0;
      StringBuilder var5 = new StringBuilder();

      for (int var6 = 0; var6 < var1; var6++) {
         Bot var7 = Bots.bots[var6];
         String var8 = var7 == null ? "NONE" : String.valueOf(var7.state());
         if ("PLAY".equals(var8)) {
            var2++;
         } else if (!"NONE".equals(var8) && !"OFFLINE".equals(var8)) {
            var3++;
         } else {
            var4++;
         }

         if (var5.length() > 0) {
            var5.append(',');
         }

         var5.append("{\"slot\":")
            .append(var6)
            .append(",\"nick\":")
            .append(js(var7 != null ? var7.name : Bots.nicks[var6]))
            .append(",\"state\":")
            .append(js(var8))
            .append(",\"queued\":")
            .append(Bots.queued(var6))
            .append(",\"online\":")
            .append(var7 == null ? 0L : var7.onlineMillis() / 1000L)
            .append(",\"proxy\":")
            .append(js(var7 == null ? null : Proxies.proxyOf(var7)))
            .append(",\"status\":")
            .append(js(Proxies.status.get(var6)))
            .append(",\"ok\":")
            .append(Proxies.statusOk.getOrDefault(var6, true))
            .append(",\"last\":")
            .append(js(var7 == null ? null : lastLine(var7)))
            .append('}');
      }

      var0.append("{\"count\":")
         .append(var1)
         .append(",\"max\":")
         .append(500)
         .append(",\"address\":")
         .append(js(Bots.address))
         .append(",\"online\":")
         .append(var2)
         .append(",\"connecting\":")
         .append(var3)
         .append(",\"offline\":")
         .append(var4)
         .append(",\"problem\":")
         .append(js(safeProblem()))
         .append(",\"afk\":")
         .append(afkOn())
         .append(",\"broadcast\":")
         .append(PanelServer.Broadcast.json())
         .append(",\"proxies\":")
         .append(Proxies.list.size())
         .append(",\"perProxy\":")
         .append(Proxies.perProxy)
         .append(",\"bad\":")
         .append(Proxies.bad.size())
         .append(",\"settings\":")
         .append(Extra.settings())
         .append(",\"bots\":[")
         .append((CharSequence)var5)
         .append("]}");
      return var0.toString();
   }

   private static String proxyState() {
      Proxies.reload();
      Map<String, String> var0 = Proxies.badReasons();
      HashMap<String, StringBuilder> var1 = new HashMap<>();
      int var2 = Math.min(Bots.count, Bots.bots.length);

      for (int var3 = 0; var3 < var2; var3++) {
         Bot var4 = Bots.bots[var3];
         String var5 = var4 == null ? null : Proxies.proxyOf(var4);
         if (var5 != null && var4.active()) {
            StringBuilder var6 = var1.computeIfAbsent(var5, var0x -> new StringBuilder());
            if (var6.length() > 0) {
               var6.append(", ");
            }

            var6.append(var4.name);
         }
      }

      StringBuilder var13 = new StringBuilder("{\"perProxy\":")
         .append(Proxies.perProxy)
         .append(",\"require\":")
         .append(Proxies.requireProxy)
         .append(",\"type\":")
         .append(js(Proxies.type.name()))
         .append(",\"auto\":")
         .append(Proxies.autoReplace)
         .append(",\"reset\":")
         .append(Proxies.reconnectOnReset)
         .append(",\"badLines\":")
         .append(Proxies.badLines)
         .append(",\"path\":")
         .append(js(String.valueOf(Proxies.path())))
         .append(",\"list\":[");
      HashSet<String> var14 = new HashSet<>();
      boolean var15 = true;
      synchronized (Proxies.class) {
         for (ProxyEntry var8 : Proxies.list) {
            String var9 = Proxies.key(var8);
            var14.add(var9);
            if (!var15) {
               var13.append(',');
            }

            var15 = false;
            StringBuilder var10 = (StringBuilder)var1.get(var9);
            var13.append("{\"key\":")
               .append(js(var9))
               .append(",\"type\":")
               .append(js(var8.type.name()))
               .append(",\"user\":")
               .append(js(var8.user))
               .append(",\"bad\":")
               .append(var0.containsKey(var9) ? js((String)var0.get(var9)) : "null")
               .append(",\"used\":")
               .append(js(var10 == null ? "" : var10.toString()))
               .append('}');
         }
      }

      var13.append("],\"badOnly\":[");
      var15 = true;

      for (Entry<String, String> var19 : var0.entrySet()) {
         if (!var14.contains(var19.getKey())) {
            if (!var15) {
               var13.append(',');
            }

            var15 = false;
            var13.append("{\"key\":").append(js((String)var19.getKey())).append(",\"bad\":").append(js((String)var19.getValue())).append('}');
         }
      }

      return var13.append("]}").toString();
   }

   private static String console(int var0) {
      Bot var1 = Bots.bots[var0];
      StringBuilder var2 = new StringBuilder("{\"slot\":")
         .append(var0)
         .append(",\"nick\":")
         .append(js(var1 != null ? var1.name : Bots.nicks[var0]))
         .append(",\"state\":")
         .append(js(var1 == null ? "NONE" : String.valueOf(var1.state())))
         .append(",\"pos\":")
         .append(js(var1 == null ? null : safePos(var1)))
         .append(",\"online\":")
         .append(var1 == null ? 0L : var1.onlineMillis() / 1000L)
         .append(",\"proxy\":")
         .append(js(var1 == null ? null : Proxies.proxyOf(var1)))
         .append(",\"inv\":")
         .append(var1 == null ? "null" : Extra.inventory(var1))
         .append(",\"lines\":[");
      if (var1 != null) {
         List<Bot.Line> var3 = var1.lines();
         int var4 = Math.max(0, var3.size() - 300);

         for (int var5 = var4; var5 < var3.size(); var5++) {
            if (var5 > var4) {
               var2.append(',');
            }

            Bot.Line var6 = var3.get(var5);
            var2.append("{\"t\":").append(lineTime(var6)).append(",\"x\":").append(js(lineText(var6))).append('}');
         }
      }

      return var2.append("]}").toString();
   }

   private static long lineTime(Bot.Line var0) {
      return var0.time();
   }

   private static String safePos(Bot var0) {
      try {
         return var0.position();
      } catch (Throwable var2) {
         return null;
      }
   }

   private static String safeProblem() {
      try {
         return Bots.problem();
      } catch (Throwable var1) {
         return null;
      }
   }

   private static String lastLine(Bot var0) {
      List<Bot.Line> var1 = var0.lines();
      return var1.isEmpty() ? null : lineText(var1.get(var1.size() - 1));
   }

   private static void onGame(Runnable var0) {
      var0.run();
   }

   private static boolean setQueued(int var0, long var1) {
      return Bots.setQueued(var0, var1);
   }

   private static String lineText(Bot.Line var0) {
      return var0.text();
   }

   static String js(String var0) {
      if (var0 == null) {
         return "null";
      } else {
         StringBuilder var1 = new StringBuilder(var0.length() + 2).append('"');

         for (char var5 : var0.toCharArray()) {
            switch (var5) {
               case '\t':
                  var1.append("\\t");
                  break;
               case '\n':
                  var1.append("\\n");
                  break;
               case '\r':
                  var1.append("\\r");
                  break;
               case '"':
                  var1.append("\\\"");
                  break;
               case '\\':
                  var1.append("\\\\");
                  break;
               default:
                  if (var5 >= ' ' && var5 != '<' && var5 != '>' && var5 != '&') {
                     var1.append(var5);
                  } else {
                     var1.append(String.format(Locale.ROOT, "\\u%04x", Integer.valueOf(var5)));
                  }
            }
         }

         return var1.append('"').toString();
      }
   }

   static final class Broadcast {
      private static final ArrayDeque<PanelServer.Broadcast.Job> jobs = new ArrayDeque<>();
      private static final ScheduledExecutorService EX = Executors.newSingleThreadScheduledExecutor(var0 -> {
         Thread var1 = new Thread(var0, "TBoty-Broadcast");
         var1.setDaemon(true);
         return var1;
      });
      private static PanelServer.Broadcast.Job current;
      private static int index;
      private static int sent;
      private static int total;
      private static long nextAt;
      private static ScheduledFuture<?> task;

      static synchronized String add(String var0, int var1, int var2) {
         if (current == null && onlineCount() == 0) {
            return "Żaden bot nie jest online";
         } else {
            jobs.addLast(new PanelServer.Broadcast.Job(var0, var1, var2));
            if (current == null) {
               startNext(0L);
            }

            return current != null && current.text().equals(var0) && jobs.isEmpty()
               ? "Wysyłam do wszystkich co " + var1 + "-" + var2 + " s"
               : "Dodano do kolejki (" + jobs.size() + " czeka)";
         }
      }

      private static void startNext(long var0) {
         current = jobs.pollFirst();
         if (current != null) {
            index = 0;
            sent = 0;
            total = onlineCount();
            schedule(var0);
         }
      }

      private static void schedule(long var0) {
         nextAt = System.currentTimeMillis() + var0;
         task = EX.schedule(PanelServer.Broadcast::step, var0, TimeUnit.MILLISECONDS);
      }

      private static synchronized void step() {
         if (current != null) {
            int var0 = Math.min(Bots.count, Bots.bots.length);

            while (index < var0) {
               Bot var1 = Bots.bots[index++];
               if (var1 != null && var1.state() == Bot.State.PLAY) {
                  String var2 = current.text();

                  try {
                     PanelServer.onGame(() -> var1.chat(var2));
                     sent++;
                  } catch (Exception var4) {
                     Proxies.LOG.error("Panel: wysyłanie", var4);
                  }
                  break;
               }
            }

            long var5 = (current.min() + (long)(Math.random() * (current.max() - current.min() + 1))) * 1000L;
            if (index < var0 && anyOnlineFrom(index, var0)) {
               schedule(var5);
            } else {
               Proxies.LOG.info("Panel: '{}' wysłano do {} botów", current.text(), sent);
               current = null;
               startNext(jobs.isEmpty() ? 0L : var5);
            }
         }
      }

      private static boolean anyOnlineFrom(int var0, int var1) {
         for (int var2 = var0; var2 < var1; var2++) {
            Bot var3 = Bots.bots[var2];
            if (var3 != null && var3.state() == Bot.State.PLAY) {
               return true;
            }
         }

         return false;
      }

      private static int onlineCount() {
         int var0 = 0;
         int var1 = Math.min(Bots.count, Bots.bots.length);

         for (int var2 = 0; var2 < var1; var2++) {
            Bot var3 = Bots.bots[var2];
            if (var3 != null && var3.state() == Bot.State.PLAY) {
               var0++;
            }
         }

         return var0;
      }

      static synchronized String cancel() {
         int var0 = jobs.size() + (current != null ? 1 : 0);
         jobs.clear();
         current = null;
         if (task != null) {
            task.cancel(false);
         }

         return var0 == 0 ? "Nic nie jest wysyłane" : "Zatrzymano wysyłanie";
      }

      static synchronized String json() {
         if (current == null) {
            return "null";
         } else {
            long var0 = Math.max(0L, (nextAt - System.currentTimeMillis()) / 1000L);
            return "{\"text\":"
               + PanelServer.js(current.text())
               + ",\"sent\":"
               + sent
               + ",\"total\":"
               + total
               + ",\"next\":"
               + var0
               + ",\"queue\":"
               + jobs.size()
               + "}";
         }
      }

      private record Job(String text, int min, int max) {
      }
   }

   private record Req(String method, String path, String rawQuery, Map<String, String> headers, byte[] body) {
      String header(String var1) {
         return this.headers.get(var1.toLowerCase(Locale.ROOT));
      }

      Map<String, String> query() {
         return PanelServer.form(this.rawQuery.getBytes(StandardCharsets.UTF_8));
      }
   }

   private interface Res {
      void send(int var1, String var2, String var3) throws IOException;
   }
}
