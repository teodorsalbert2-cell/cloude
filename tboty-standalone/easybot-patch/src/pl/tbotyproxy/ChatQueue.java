package pl.tbotyproxy;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import pl.easybot.EasyBotClient;
import pl.easybot.bot.Bot;

public final class ChatQueue {
   public static final long MIN_DELAY_MS = 10000L;
   public static final long MAX_DELAY_MS = 15000L;
   private static final ScheduledExecutorService EX = Executors.newSingleThreadScheduledExecutor(var0 -> {
      Thread var1 = new Thread(var0, "TBoty-ChatQueue");
      var1.setDaemon(true);
      return var1;
   });
   private static final List<ScheduledFuture<?>> pending = new ArrayList<>();
   private static long next;
   private static Field toAllF;
   private static Field rebuildF;
   private static Field mainF;
   private static Field tabF;
   private static Method tileAtM;
   private static Method countM;
   private static Method inM;

   /** Przerwa (s) między botami przy "Do wszystkich" - ustawiana w polu "Przerwa", zapisywana w config/tboty-chat.txt. */
   private static volatile int delaySec = -1;

   private ChatQueue() {
   }

   private static java.nio.file.Path delayFile() {
      return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("tboty-chat.txt");
   }

   public static int delaySeconds() {
      if (delaySec < 0) {
         delaySec = 10;
         try {
            java.nio.file.Path f = delayFile();
            if (java.nio.file.Files.exists(f)) {
               for (String l : java.nio.file.Files.readAllLines(f)) {
                  l = l.strip();
                  if (l.startsWith("delay=")) {
                     delaySec = Math.max(0, Math.min(600, Integer.parseInt(l.substring(6).strip())));
                  }
               }
            }
         } catch (Throwable ignored) {
         }
      }
      return delaySec;
   }

   public static void setDelaySeconds(int s) {
      delaySec = Math.max(0, Math.min(600, s));
      try {
         java.nio.file.Files.write(delayFile(), java.util.List.of("# TBoty - przerwa w sekundach między botami przy \"Do wszystkich\"", "delay=" + delaySec));
      } catch (Throwable ignored) {
      }
   }

   public static synchronized void queue(Bot var0, String var1) {
      if (var1 != null && var1.strip().equalsIgnoreCase("!stop")) {
         for (ScheduledFuture var8 : pending) {
            var8.cancel(false);
         }

         pending.clear();
         next = 0L;
      } else {
         pending.removeIf(Future::isDone);
         int var2 = Proxies.slotOf(var0);
         long var3 = System.currentTimeMillis();
         if (next < var3) {
            next = var3;
         }

         long var5 = next - var3;
         next = next + delaySeconds() * 1000L;
         pending.add(EX.schedule(() -> {
            try {
               Bot var3x = var2 >= 0 ? EasyBotClient.bots[var2] : var0;
               if (var3x != null) {
                  var3x.chat(var1);
               }
            } catch (Throwable var4) {
               Proxies.LOG.error("Kolejka czatu: {}", new Object[]{var4.toString()});
            }
         }, var5, TimeUnit.MILLISECONDS));
      }
   }

   public static synchronized int waiting() {
      pending.removeIf(Future::isDone);
      return pending.size();
   }

   /** Dawniej przełączał "Do wszystkich"/"Do wybranego" po kliknięciu kafelka - teraz są osobne przyciski. */
   public static void click(Object var0, double var1, double var3, int var5) {
   }
}
