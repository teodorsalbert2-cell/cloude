package pl.tboty.proxy;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class ProxyEntry {
   public final ProxyEntry.Type type;
   public final String host;
   public final int port;
   public final String user;
   public final String pass;

   private ProxyEntry(ProxyEntry.Type var1, String var2, int var3, String var4, String var5) {
      this.type = var1;
      this.host = var2;
      this.port = var3;
      this.user = var4;
      this.pass = var5;
   }

   public static ProxyEntry parse(String var0, ProxyEntry.Type var1) {
      String var2 = var0.trim();
      if (!var2.contains("://")) {
         String[] var3 = var2.split(":", 4);
         if (var3.length >= 2 && var3[1].matches("\\d+") && !var3[0].contains("@")) {
            if (var3.length == 2) {
               return new ProxyEntry(var1, var3[0], Integer.parseInt(var3[1]), null, null);
            }

            if (var3.length == 4) {
               return new ProxyEntry(var1, var3[0], Integer.parseInt(var3[1]), var3[2], var3[3]);
            }

            throw new IllegalArgumentException("zły format: " + var0);
         }
      }

      if (!var2.contains("://")) {
         var2 = var1.name().toLowerCase(Locale.ROOT) + "://" + var2;
      }

      URI var9 = URI.create(var2);
      String var5 = var9.getScheme().toLowerCase(Locale.ROOT);

      ProxyEntry.Type var4 = switch (var5) {
         case "socks5", "socks", "socks5h" -> ProxyEntry.Type.SOCKS5;
         case "socks4", "socks4a" -> ProxyEntry.Type.SOCKS4;
         case "http", "https" -> ProxyEntry.Type.HTTP;
         default -> throw new IllegalArgumentException("nieznany typ: " + var9.getScheme());
      };
      if (var9.getHost() != null && var9.getPort() != -1) {
         var5 = null;
         String var11 = null;
         String var7 = var9.getRawUserInfo();
         if (var7 != null && !var7.isEmpty()) {
            int var8 = var7.indexOf(58);
            var5 = URLDecoder.decode(var8 >= 0 ? var7.substring(0, var8) : var7, StandardCharsets.UTF_8);
            var11 = var8 >= 0 ? URLDecoder.decode(var7.substring(var8 + 1), StandardCharsets.UTF_8) : "";
         }

         return new ProxyEntry(var4, var9.getHost(), var9.getPort(), var5, var11);
      } else {
         throw new IllegalArgumentException("brak hosta/portu: " + var0);
      }
   }

   @Override
   public String toString() {
      return this.type.name().toLowerCase(Locale.ROOT) + "://" + (this.user != null ? this.user + ":***@" : "") + this.host + ":" + this.port;
   }

   public static enum Type {
      SOCKS5,
      SOCKS4,
      HTTP;
   }
}
