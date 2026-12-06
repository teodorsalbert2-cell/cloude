package pl.tboty;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public final class NameGen {
   private static final SecureRandom RNG = new SecureRandom();
   private static List<String> pool;
   private static Set<String> used;

   private NameGen() {
   }

   private static Path usedFile() {
      return Paths.file("easybot_used_100k.txt");
   }

   private static List<String> pool() {
      if (pool != null) {
         return pool;
      } else {
         ArrayList<String> var0 = new ArrayList<>();

         try (InputStream var1 = NameGen.class.getResourceAsStream("/data/names.txt")) {
            if (var1 != null) {
               BufferedReader var2 = new BufferedReader(new InputStreamReader(var1, StandardCharsets.UTF_8));

               String var3;
               while ((var3 = var2.readLine()) != null) {
                  var3 = var3.strip();
                  if (var3.length() >= 3 && var3.length() <= 16 && var3.matches("[A-Za-z0-9_]+")) {
                     var0.add(var3);
                  }
               }
            }
         } catch (Exception var6) {
         }

         pool = var0;
         return pool;
      }
   }

   private static Set<String> used() {
      if (used != null) {
         return used;
      } else {
         used = new HashSet<>();

         try {
            Path var0 = usedFile();
            if (Files.exists(var0)) {
               for (String var2 : Files.readAllLines(var0, StandardCharsets.UTF_8)) {
                  var2 = var2.strip().toLowerCase(Locale.ROOT);
                  if (!var2.isEmpty()) {
                     used.add(var2);
                  }
               }
            }
         } catch (Exception var3) {
         }

         return used;
      }
   }

   private static void saveUsed() {
      try {
         Files.write(usedFile(), new ArrayList<>(used), StandardCharsets.UTF_8);
      } catch (Exception var1) {
      }
   }

   static String stem(String var0) {
      StringBuilder var1 = new StringBuilder();

      for (char var5 : var0.toLowerCase(Locale.ROOT).toCharArray()) {
         if (Character.isLetter(var5)) {
            var1.append(var5);
         }
      }

      return var1.toString();
   }

   static int lev(String var0, String var1) {
      int[] var2 = new int[var1.length() + 1];
      int[] var3 = new int[var1.length() + 1];
      int var4 = 0;

      while (var4 <= var1.length()) {
         var2[var4] = var4++;
      }

      for (int var6 = 1; var6 <= var0.length(); var6++) {
         var3[0] = var6;

         for (int var5 = 1; var5 <= var1.length(); var5++) {
            var3[var5] = Math.min(Math.min(var2[var5] + 1, var3[var5 - 1] + 1), var2[var5 - 1] + (var0.charAt(var6 - 1) == var1.charAt(var5 - 1) ? 0 : 1));
         }

         int[] var7 = var2;
         var2 = var3;
         var3 = var7;
      }

      return var2[var1.length()];
   }

   static boolean similar(String var0, String var1) {
      if (var0.equalsIgnoreCase(var1)) {
         return true;
      } else {
         String var2 = stem(var0);
         String var3 = stem(var1);
         if (var2.isEmpty() || var3.isEmpty()) {
            return false;
         } else if (var2.equals(var3)) {
            return true;
         } else {
            return var2.length() < 4 || var3.length() < 4 || !var2.contains(var3) && !var3.contains(var2) ? lev(var2, var3) < 3 : true;
         }
      }
   }

   private static boolean clashes(String var0, List<String> var1) {
      for (String var3 : var1) {
         if (similar(var0, var3)) {
            return true;
         }
      }

      return false;
   }

   /** Dokłada nicki użyte w modzie (plik moda + podane nicki) do listy użytych. Zwraca ile nowych. */
   public static synchronized int importUsed(Path modUsed, List<String> extra) {
      Set<String> u = used();
      int before = u.size();
      try {
         if (Files.exists(modUsed)) {
            for (String l : Files.readAllLines(modUsed, StandardCharsets.UTF_8)) {
               l = l.strip().toLowerCase(Locale.ROOT);
               if (!l.isEmpty()) {
                  u.add(l);
               }
            }
         }
      } catch (Exception ignored) {
      }
      for (String n : extra) {
         u.add(n.toLowerCase(Locale.ROOT));
      }
      saveUsed();
      return u.size() - before;
   }

   public static boolean canRoll() {
      return Bots.hasIdle();
   }

   public static void rollAll() {
      List<String> var0 = pool();
      if (!var0.isEmpty()) {
         Set<String> var1 = used();
         String[] var2 = Bots.nicks;
         int var3 = Bots.count;
         ArrayList<String> var4 = new ArrayList<>();

         for (int var5 = 0; var5 < var3; var5++) {
            if (Bots.busy(var5) && var2[var5] != null && !var2[var5].isEmpty()) {
               var4.add(var2[var5]);
            }
         }

         ArrayList<String> var11 = new ArrayList<>();

         for (String var7 : var0) {
            if (!var1.contains(var7.toLowerCase(Locale.ROOT))) {
               var11.add(var7);
            }
         }

         Collections.shuffle(var11, (Random)RNG);
         int var12 = 0;
         boolean var13 = false;

         for (int var8 = 0; var8 < var3; var8++) {
            if (!Bots.busy(var8)) {
               String var9 = null;

               while (var9 == null) {
                  if (var12 >= var11.size()) {
                     if (var13) {
                        break;
                     }

                     var13 = true;
                     var1.clear();
                     var11 = new ArrayList(var0);
                     Collections.shuffle(var11, (Random)RNG);
                     var12 = 0;
                  } else {
                     String var10 = (String)var11.get(var12++);
                     if (!clashes(var10, var4)) {
                        var9 = var10;
                     }
                  }
               }

               if (var9 == null) {
                  break;
               }

               var2[var8] = var9;
               var4.add(var9);
               var1.add(var9.toLowerCase(Locale.ROOT));
            }
         }

         saveUsed();
         Bots.save();
      }
   }
}
