package pl.tboty.proxy;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pl.tboty.Bots;
import pl.tboty.Paths;
import pl.tboty.bot.Bot;

public final class Proxies {
   public static final Logger LOG = LoggerFactory.getLogger("TBotyProxy");
   private static final String HEADER = "# ===== TBoty Proxy =====\n# Ten plik można edytować ręcznie albo w TBoty w zakładce \"Proxy\".\n# per_proxy     - ile botów na jedno proxy (IP)\n# type          - typ dla linii bez \"socks5://\" / \"http://\": socks5, socks4, http\n# require_proxy - true = bot bez wolnego proxy NIE wejdzie (nie wyda twojego IP)\n# Nick = proxy  - konkretny nick na stałe do konkretnego proxy\n# Formaty proxy: ip:port | ip:port:user:pass | user:pass@ip:port | socks5://user:pass@ip:port | http://ip:port\n# Złe proxy (wykryte / niedziałające) są w tboty-proxy-bad.txt - usuń linię, żeby znów używać.\n";
   public static int perProxy = 2;
   public static boolean requireProxy = true;
   public static ProxyEntry.Type type = ProxyEntry.Type.SOCKS5;
   public static final List<String> raw = new ArrayList<>();
   public static final List<ProxyEntry> list = new ArrayList<>();
   public static final Map<String, String> byNickRaw = new LinkedHashMap<>();
   private static final Map<String, ProxyEntry> byNick = new LinkedHashMap<>();
   public static int badLines;
   private static long loadedMtime = -2L;
   public static final Map<Integer, String> status = new ConcurrentHashMap<>();
   public static final Map<Integer, Boolean> statusOk = new ConcurrentHashMap<>();
   public static boolean autoReplace = true;
   public static long reconnectDelayMs = 5000L;
   public static boolean reconnectOnReset = true;
   public static long resetDelayMs = 10000L;
   public static int resetsToBad = 3;
   private static final Map<String, Deque<Long>> resetsByProxy = new ConcurrentHashMap<>();
   public static long detectWindowMs = 30000L;
   public static final Set<String> bad = ConcurrentHashMap.newKeySet();
   private static final Map<Integer, String> swap = new ConcurrentHashMap<>();
   private static long badMtime = -2L;
   private static final Map<Bot, Proxies.Session> sessions = Collections.synchronizedMap(new WeakHashMap<>());
   private static final Set<Bot> checked = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
   private static final Set<Bot> failedOnProxy = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
   private static final Map<Integer, Deque<Long>> relaunches = new ConcurrentHashMap<>();
   private static final Deque<Entry<Long, String>> recentFail = new ArrayDeque<>();
   private static volatile long lastSuccess = 0L;
   private static final Map<String, Integer> strikes = new ConcurrentHashMap<>();
   private static final ScheduledExecutorService WATCH = Executors.newSingleThreadScheduledExecutor(var0 -> {
      Thread var1 = new Thread(var0, "TBotyProxy-Watch");
      var1.setDaemon(true);
      return var1;
   });

   public static Map<String, String> badReasons() {
      LinkedHashMap<String, String> var0 = new LinkedHashMap<>();

      try {
         Path var1 = badPath();
         if (Files.exists(var1)) {
            for (String var3 : Files.readAllLines(var1, StandardCharsets.UTF_8)) {
               String var4 = var3.trim();
               if (!var4.isEmpty() && !var4.startsWith("#")) {
                  String var5 = var4.split("\\s+")[0];
                  int var6 = var4.indexOf(35);
                  var0.put(var5, var6 < 0 ? "" : var4.substring(var6 + 1).trim());
               }
            }
         }
      } catch (IOException var7) {
      }

      for (String var9 : bad) {
         var0.putIfAbsent(var9, "");
      }

      return var0;
   }

   public static synchronized void unbad(String var0) {
      bad.remove(var0);

      try {
         Path var1 = badPath();
         if (Files.exists(var1)) {
            ArrayList<String> var2 = new ArrayList<>();

            for (String var4 : Files.readAllLines(var1, StandardCharsets.UTF_8)) {
               String var5 = var4.trim();
               if (var5.startsWith("#") || var5.isEmpty() || !var5.split("\\s+")[0].equals(var0)) {
                  var2.add(var4);
               }
            }

            Files.write(var1, var2, StandardCharsets.UTF_8);
            badMtime = Files.getLastModifiedTime(var1).toMillis();
         }
      } catch (IOException var6) {
         LOG.error("Nie mogę zapisać {}", badPath(), var6);
      }
   }

   public static synchronized void clearBad() {
      bad.clear();
      swap.clear();

      try {
         Files.deleteIfExists(badPath());
      } catch (IOException var1) {
      }

      badMtime = -1L;
   }

   public static synchronized boolean remove(String var0) {
      reload();

      for (int var1 = 0; var1 < raw.size(); var1++) {
         try {
            if (key(ProxyEntry.parse(raw.get(var1), type)).equals(var0)) {
               raw.remove(var1);
               save();
               return true;
            }
         } catch (Exception var3) {
         }
      }

      return false;
   }

   public static String proxyOf(Bot var0) {
      Proxies.Session var1 = sessions.get(var0);
      return var1 == null ? null : var1.key();
   }

   public static Path path() {
      return Paths.file("tboty-proxy.txt");
   }

   public static Path badPath() {
      return Paths.file("tboty-proxy-bad.txt");
   }

   public static String key(ProxyEntry var0) {
      return var0.host + ":" + var0.port;
   }

   public static boolean isBad(ProxyEntry var0) {
      return var0 != null && bad.contains(key(var0));
   }

   public static synchronized void reload() {
      reloadBad();

      try {
         Path var0 = path();
         if (Files.notExists(var0)) {
            if (loadedMtime == -2L) {
               save();
            }

            loadedMtime = -1L;
            return;
         }

         long var1 = Files.getLastModifiedTime(var0).toMillis();
         if (var1 == loadedMtime) {
            return;
         }

         loadedMtime = var1;
         int var3 = 2;
         boolean var4 = true;
         ProxyEntry.Type var5 = ProxyEntry.Type.SOCKS5;
         ArrayList<String> var6 = new ArrayList<>();
         LinkedHashMap<String, String> var7 = new LinkedHashMap<>();

         for (String var9 : Files.readAllLines(var0, StandardCharsets.UTF_8)) {
            var9 = var9.trim();
            if (!var9.isEmpty() && !var9.startsWith("#")) {
               try {
                  String var10 = var9.toLowerCase(Locale.ROOT);
                  if (var10.startsWith("per_proxy=")) {
                     var3 = Math.max(1, Integer.parseInt(var9.substring(10).trim()));
                  } else if (var10.startsWith("type=")) {
                     var5 = ProxyEntry.Type.valueOf(var9.substring(5).trim().toUpperCase(Locale.ROOT));
                  } else if (var10.startsWith("require_proxy=")) {
                     var4 = Boolean.parseBoolean(var9.substring(14).trim());
                  } else if (var9.contains("=")) {
                     int var11 = var9.indexOf(61);
                     var7.put(var9.substring(0, var11).trim(), var9.substring(var11 + 1).trim());
                  } else {
                     var6.add(var9);
                  }
               } catch (Exception var12) {
                  LOG.error("Zła linia w configu '{}': {}", var9, var12.getMessage());
               }
            }
         }

         perProxy = var3;
         requireProxy = var4;
         type = var5;
         raw.clear();
         raw.addAll(var6);
         byNickRaw.clear();
         byNickRaw.putAll(var7);
         rebuild();
         LOG.info("Wczytano {} proxy ({} złych linii, {} wykrytych), {} bot(y) na proxy", new Object[]{list.size(), badLines, bad.size(), perProxy});
      } catch (Exception var13) {
         LOG.error("Błąd configu {}: {}", path(), var13.getMessage());
      }
   }

   private static void reloadBad() {
      try {
         Path var0 = badPath();
         if (Files.notExists(var0)) {
            if (badMtime != -1L) {
               bad.clear();
               badMtime = -1L;
            }

            return;
         }

         long var1 = Files.getLastModifiedTime(var0).toMillis();
         if (var1 == badMtime) {
            return;
         }

         badMtime = var1;
         HashSet<String> var3 = new HashSet<>();

         for (String var5 : Files.readAllLines(var0, StandardCharsets.UTF_8)) {
            var5 = var5.trim();
            if (!var5.isEmpty() && !var5.startsWith("#")) {
               var3.add(var5.split("\\s+")[0]);
            }
         }

         bad.retainAll(var3);
         bad.addAll(var3);
         swap.values().removeIf(bad::contains);
      } catch (Exception var6) {
         LOG.error("Błąd {}: {}", badPath(), var6.getMessage());
      }
   }

   private static void rebuild() {
      list.clear();
      badLines = 0;

      for (String var1 : raw) {
         try {
            list.add(ProxyEntry.parse(var1, type));
         } catch (Exception var4) {
            badLines++;
            LOG.error("Złe proxy '{}': {}", var1, var4.getMessage());
         }
      }

      byNick.clear();

      for (Entry var7 : byNickRaw.entrySet()) {
         try {
            byNick.put(((String)var7.getKey()).toLowerCase(Locale.ROOT), ProxyEntry.parse((String)var7.getValue(), type));
         } catch (Exception var3) {
            LOG.error("Złe proxy dla {}: {}", var7.getKey(), var3.getMessage());
         }
      }

      HashSet<String> var6 = new HashSet<>();

      for (ProxyEntry var2 : list) {
         var6.add(key(var2));
      }

      swap.values().removeIf(var1x -> !var6.contains(var1x));
   }

   public static synchronized void save() {
      StringBuilder var0 = new StringBuilder(
            "# ===== TBoty Proxy =====\n# Ten plik można edytować ręcznie albo w TBoty w zakładce \"Proxy\".\n# per_proxy     - ile botów na jedno proxy (IP)\n# type          - typ dla linii bez \"socks5://\" / \"http://\": socks5, socks4, http\n# require_proxy - true = bot bez wolnego proxy NIE wejdzie (nie wyda twojego IP)\n# Nick = proxy  - konkretny nick na stałe do konkretnego proxy\n# Formaty proxy: ip:port | ip:port:user:pass | user:pass@ip:port | socks5://user:pass@ip:port | http://ip:port\n# Złe proxy (wykryte / niedziałające) są w tboty-proxy-bad.txt - usuń linię, żeby znów używać.\n"
         )
         .append('\n');
      var0.append("per_proxy=").append(perProxy).append('\n');
      var0.append("type=").append(type.name().toLowerCase(Locale.ROOT)).append('\n');
      var0.append("require_proxy=").append(requireProxy).append("\n\n");

      for (Entry var2 : byNickRaw.entrySet()) {
         var0.append((String)var2.getKey()).append(" = ").append((String)var2.getValue()).append('\n');
      }

      if (!byNickRaw.isEmpty()) {
         var0.append('\n');
      }

      for (String var6 : raw) {
         var0.append(var6).append('\n');
      }

      try {
         Path var5 = path();
         Files.writeString(var5, var0.toString(), StandardCharsets.UTF_8);
         loadedMtime = Files.getLastModifiedTime(var5).toMillis();
      } catch (IOException var3) {
         LOG.error("Nie mogę zapisać configu", var3);
      }

      rebuild();
   }

   public static synchronized int importText(String var0, boolean var1) {
      reload();
      ArrayList<String> var2 = new ArrayList<>();
      if (var0 != null) {
         for (String var6 : var0.split("\\R")) {
            var6 = var6.trim();
            if (!var6.isEmpty() && !var6.startsWith("#")) {
               try {
                  ProxyEntry.parse(var6, type);
                  var2.add(var6);
               } catch (Exception var8) {
               }
            }
         }
      }

      if (var1) {
         raw.clear();
      }

      raw.addAll(var2);
      save();
      return var2.size();
   }

   public static synchronized void clear() {
      reload();
      raw.clear();
      save();
   }

   public static int slotOf(Object var0) {
      Bot[] var1 = Bots.bots;

      for (int var2 = 0; var2 < var1.length; var2++) {
         if (var1[var2] == var0) {
            return var2;
         }
      }

      return -1;
   }

   public static synchronized ProxyEntry pick(int var0, String var1) {
      reload();
      ProxyEntry var2 = var1 == null ? null : byNick.get(var1.toLowerCase(Locale.ROOT));
      if (var2 != null && !isBad(var2)) {
         return var2;
      } else if (list.isEmpty()) {
         return null;
      } else {
         if (var0 < 0) {
            var0 = Math.floorMod(var1 == null ? 0 : var1.hashCode(), list.size() * perProxy);
         }

         int var3 = var0 / perProxy;
         ProxyEntry var4 = var3 < list.size() ? list.get(var3) : null;
         if (var2 == null) {
            if (var4 == null) {
               return null;
            }

            if (!isBad(var4)) {
               swap.remove(var0);
               return var4;
            }
         }

         String var5 = swap.get(var0);
         if (var5 != null && !bad.contains(var5)) {
            ProxyEntry var6 = byKey(var5);
            if (var6 != null) {
               return var6;
            }
         }

         ProxyEntry var7 = pickSpare(var0);
         if (var7 != null) {
            swap.put(var0, key(var7));
            LOG.info("Slot {}: złe proxy, zapasowe {}", var0, key(var7));
         } else {
            swap.remove(var0);
         }

         return var7;
      }
   }

   private static ProxyEntry byKey(String var0) {
      for (ProxyEntry var2 : list) {
         if (key(var2).equals(var0)) {
            return var2;
         }
      }

      return null;
   }

   private static ProxyEntry pickSpare(int var0) {
      HashMap<String, Integer> var1 = new HashMap<>();
      int var2 = Math.min(Bots.count, Bots.bots.length);

      for (int var3 = 0; var3 < var2; var3++) {
         if (var3 != var0) {
            String var4 = swap.get(var3);
            if (var4 == null) {
               int var5 = var3 / perProxy;
               if (var5 < list.size()) {
                  ProxyEntry var6 = list.get(var5);
                  if (!isBad(var6)) {
                     var4 = key(var6);
                  }
               }
            }

            if (var4 != null) {
               var1.merge(var4, 1, Integer::sum);
            }
         }
      }

      ArrayList<ProxyEntry> var8 = new ArrayList<>();
      ArrayList<ProxyEntry> var9 = new ArrayList<>();

      for (int var10 = list.size() - 1; var10 >= 0; var10--) {
         ProxyEntry var12 = list.get(var10);
         if (!isBad(var12)) {
            int var7 = var1.getOrDefault(key(var12), 0);
            if (var7 == 0) {
               var8.add(var12);
            } else if (var7 < perProxy) {
               var9.add(var12);
            }
         }
      }

      ArrayList<ProxyEntry> var11 = !var8.isEmpty() ? var8 : var9;
      if (var11.isEmpty()) {
         return null;
      } else {
         int var13 = Math.max(1, (var11.size() + 1) / 2);
         return (ProxyEntry)var11.get(ThreadLocalRandom.current().nextInt(var13));
      }
   }

   public static synchronized boolean anyConfigured() {
      return !list.isEmpty() || !byNick.isEmpty();
   }

   public static synchronized boolean anyGood() {
      for (ProxyEntry var1 : list) {
         if (!isBad(var1)) {
            return true;
         }
      }

      return false;
   }

   /** Przed łączeniem: wybiera proxy dla bota (null = bez proxy). Rzuca wyjątek, jeśli proxy jest wymagane, a nie ma wolnego. */
   public static ProxyEntry prepare(Bot var0) throws IOException {
      String var4 = var0.name;
      int var11 = slotOf(var0);
      ProxyEntry var6 = pick(var11, var4);
      if (var6 == null) {
         if (requireProxy && anyConfigured()) {
            setStatus(var11, anyGood() ? "brak wolnego proxy" : "wszystkie proxy złe", false);
            throw new IOException(
               anyGood()
                  ? "brak wolnego proxy (dodaj proxy albo zwiększ boty na IP w zakładce Proxy)"
                  : "wszystkie proxy są złe - dodaj nowe albo wyczyść tboty-proxy-bad.txt"
            );
         }
         setStatus(var11, "bez proxy", true);
      } else {
         LOG.info("{} -> {}", var4, var6);
         setStatus(var11, "łączę...", true);
      }
      return var6;
   }

   /** Połączenie (przez proxy albo bezpośrednio) się udało. */
   public static void connected(Bot var0, ProxyEntry var6) {
      int var11 = slotOf(var0);
      if (var6 == null) {
         sessions.put(var0, new Proxies.Session(null, System.currentTimeMillis(), var11));
      } else {
         setStatus(var11, "połączono", true);
         lastSuccess = System.currentTimeMillis();
         strikes.remove(key(var6));
         sessions.put(var0, new Proxies.Session(key(var6), System.currentTimeMillis(), var11));
      }
   }

   /** Łączenie przez proxy się nie udało - zwraca wyjątek do zalogowania ("proxy host:port: ..."). */
   public static IOException failure(Bot var0, ProxyEntry var6, IOException var10) {
      int var11 = slotOf(var0);
      setStatus(var11, var10.getMessage(), false);
      if (proxyFault(var6, var10)) {
         failedOnProxy.add(var0);
         sessions.put(var0, new Proxies.Session(key(var6), System.currentTimeMillis(), var11));
      }
      return new IOException("proxy " + var6.host + ":" + var6.port + ": " + var10.getMessage(), var10);
   }

   private static boolean proxyFault(ProxyEntry var0, IOException var1) {
      String var2 = key(var0);
      String var3 = String.valueOf(var1.getMessage()).toLowerCase(Locale.ROOT);
      long var4 = System.currentTimeMillis();
      synchronized (recentFail) {
         while (!recentFail.isEmpty() && var4 - recentFail.peekFirst().getKey() > 60000L) {
            recentFail.pollFirst();
         }

         recentFail.addLast(Map.entry(var4, var2));
         HashSet<String> var7 = new HashSet<>();

         for (Entry var9 : recentFail) {
            var7.add((String)var9.getValue());
         }

         if (var7.size() >= 3 && var4 - lastSuccess > 60000L) {
            LOG.warn("Dużo różnych proxy nie działa naraz - pewnie serwer/internet, nie oznaczam {}", var2);
            return false;
         }
      }

      boolean var12 = var1 instanceof ConnectException
         || var1 instanceof SocketTimeoutException
         || var3.contains("login")
         || var3.contains("hasł")
         || var3.contains("nie jest socks")
         || var3.contains("odpowied")
         || var3.contains("metody");
      int var13 = strikes.merge(var2, 1, Integer::sum);
      if (!var12 && var13 < 2) {
         return false;
      } else {
         markBad(var0.host, var0.port, "nie działa: " + var1.getMessage());
         return true;
      }
   }

   public static void markBad(String var0, int var1, String var2) {
      String var3 = var0 + ":" + var1;
      strikes.remove(var3);
      if (bad.add(var3)) {
         swap.values().removeIf(var3::equals);
         String var4 = var3 + "  # " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + "  " + var2.replace('\n', ' ') + "\n";
         LOG.warn("Złe proxy {}", var4.trim());

         try {
            Path var5 = badPath();
            if (Files.notExists(var5)) {
               Files.writeString(var5, "# Złe proxy - TBoty ich nie używa. Usuń linię, żeby znów używać.\n", StandardCharsets.UTF_8);
            }

            Files.writeString(var5, var4, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            badMtime = Files.getLastModifiedTime(var5).toMillis();
         } catch (IOException var6) {
            LOG.error("Nie mogę zapisać {}", badPath(), var6);
         }
      }
   }

   private static void watch() {
      try {
         Bot[] var0 = Bots.bots;
         int var1 = Math.min(Bots.count, var0.length);

         for (int var2 = 0; var2 < var1; var2++) {
            Bot var3 = var0[var2];
            if (var3 != null && !checked.contains(var3)) {
               Proxies.Session var4 = sessions.get(var3);
               if (var4 != null && var3.state() == Bot.State.OFFLINE) {
                  checked.add(var3);
                  String var5 = failedOnProxy.contains(var3) ? "proxy nie działa" : (var4.key() == null ? null : detect(var3, var4));
                  if (var5 == null) {
                     if (reconnectOnReset && wasReset(var3, var4)) {
                        onReset(var2, var3.name, var4);
                     }
                  } else {
                     if (!failedOnProxy.contains(var3)) {
                        int var6 = var4.key().lastIndexOf(58);
                        markBad(var4.key().substring(0, var6), Integer.parseInt(var4.key().substring(var6 + 1)), var5);
                     }

                     relaunch(var2, var3.name, var5);
                  }
               }
            }
         }
      } catch (Throwable var7) {
         LOG.error("Błąd obserwacji proxy", var7);
      }
   }

   private static String detect(Bot var0, Proxies.Session var1) {
      for (Bot.Line var3 : var0.lines()) {
         long var4 = lineTime(var3);
         if (var4 == 0L || var4 >= var1.connectAt()) {
            String var6 = lineText(var3).toLowerCase(Locale.ROOT);
            if (var6.contains("rozłączono bota")) {
               return null;
            }

            boolean var7 = var6.contains("wyrzucono z serwera");
            if (var7 && (var6.contains("vpn") || var6.contains("proxy"))) {
               return "kick: " + lineText(var3).replace("Wyrzucono z serwera:", "").trim();
            }

            if (var6.contains("serwer zamknął połączenie") && var4 != 0L && var4 - var1.connectAt() < detectWindowMs) {
               return "serwer zamknął połączenie po " + (var4 - var1.connectAt()) / 1000L + " s";
            }
         }
      }

      return null;
   }

   private static boolean wasReset(Bot var0, Proxies.Session var1) {
      boolean var2 = false;

      for (Bot.Line var4 : var0.lines()) {
         long var5 = lineTime(var4);
         if (var5 == 0L || var5 >= var1.connectAt()) {
            String var7 = lineText(var4).toLowerCase(Locale.ROOT);
            if (var7.contains("rozłączono bota") || var7.contains("wyrzucono z serwera")) {
               return false;
            }

            if (var7.contains("connection reset")
               || var7.contains("połączenie zresetowane")
               || var7.contains("broken pipe")
               || var7.contains("connection abort")) {
               var2 = true;
            }
         }
      }

      return var2;
   }

   private static void onReset(int var0, String var1, Proxies.Session var2) {
      String var3 = var2.key();
      if (var3 != null) {
         long var4 = System.currentTimeMillis();
         Deque<Long> var6 = resetsByProxy.computeIfAbsent(var3, var0x -> new ArrayDeque<>());
         int var7;
         synchronized (var6) {
            while (!var6.isEmpty() && var4 - var6.peekFirst() > 300000L) {
               var6.pollFirst();
            }

            var6.addLast(var4);
            var7 = var6.size();
         }

         if (var7 >= resetsToBad) {
            resetsByProxy.remove(var3);
            int var8 = var3.lastIndexOf(58);
            String var9 = var7 + "x connection reset w 5 min";
            markBad(var3.substring(0, var8), Integer.parseInt(var3.substring(var8 + 1)), var9);
            relaunch(var0, var1, var9);
            return;
         }
      }

      if (takeRelaunch(var0, var1)) {
         if (setQueued(var0, System.currentTimeMillis() + resetDelayMs)) {
            setStatus(var0, "connection reset - za " + resetDelayMs / 1000L + " s łączę znowu", false);
            LOG.info("Slot {} ({}): connection reset -> łączę znowu za {} s", new Object[]{var0, var1, resetDelayMs / 1000L});
         } else {
            setStatus(var0, "connection reset - wpuść bota ręcznie", false);
         }
      }
   }

   private static boolean takeRelaunch(int var0, String var1) {
      long var2 = System.currentTimeMillis();
      Deque<Long> var4 = relaunches.computeIfAbsent(var0, var0x -> new ArrayDeque<>());
      synchronized (var4) {
         while (!var4.isEmpty() && var2 - var4.peekFirst() > 600000L) {
            var4.pollFirst();
         }

         if (var4.size() >= 10) {
            setStatus(var0, "za dużo rozłączeń z rzędu - stop", false);
            LOG.warn("Slot {} ({}): 10 ponownych wejść w 10 min - nie wchodzę ponownie", var0, var1);
            return false;
         } else {
            var4.addLast(var2);
            return true;
         }
      }
   }

   private static void relaunch(int var0, String var1, String var2) {
      if (!autoReplace) {
         setStatus(var0, "złe proxy (" + var2 + ")", false);
      } else if (!anyGood()) {
         setStatus(var0, "wszystkie proxy złe - nie wchodzę", false);
      } else if (takeRelaunch(var0, var1)) {
         long var3 = System.currentTimeMillis();
         if (setQueued(var0, var3 + reconnectDelayMs)) {
            setStatus(var0, "złe proxy - za " + reconnectDelayMs / 1000L + " s inne", false);
            LOG.info("Slot {} ({}): {} -> wchodzę ponownie przez inne proxy", new Object[]{var0, var1, var2});
         } else {
            setStatus(var0, "złe proxy - wpuść bota ręcznie", false);
         }
      }
   }

   private static boolean setQueued(int var0, long var1) {
      return Bots.setQueued(var0, var1);
   }

   private static long lineTime(Bot.Line var0) {
      return var0.time();
   }

   private static String lineText(Bot.Line var0) {
      return var0.text();
   }

   private static void setStatus(int var0, String var1, boolean var2) {
      if (var0 >= 0) {
         status.put(var0, var1 == null ? "błąd" : var1);
         statusOk.put(var0, var2);
      }
   }

   public static void start() {
      reload();
      WATCH.scheduleWithFixedDelay(Proxies::watch, 2L, 2L, TimeUnit.SECONDS);
   }

   private record Session(String key, long connectAt, int slot) {
   }
}
