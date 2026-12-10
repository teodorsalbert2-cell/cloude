package pl.easybot.gui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.class_124;
import net.minecraft.class_1713;
import net.minecraft.class_1799;
import net.minecraft.class_1836;
import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_332;
import net.minecraft.class_342;
import net.minecraft.class_364;
import net.minecraft.class_437;
import net.minecraft.class_5481;
import net.minecraft.class_7919;
import net.minecraft.class_7923;
import net.minecraft.class_1792.class_9635;
import pl.easybot.AfkHook;
import pl.easybot.EasyBotClient;
import pl.easybot.Layout;
import pl.easybot.NameGen;
import pl.easybot.bot.Bot;
import pl.tbotyproxy.ChatQueue;
import pl.tbotyproxy.ProxyTab;

public class BotScreen extends class_437 {
   private static final int HEADER = 30;
   private static final int LINE_H = 10;
   private static final int SLOT = 18;
   private static final int GRID = 162;
   private static final int TILE_HEAD = 16;
   private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
   private static final List<String> history = new ArrayList<>();
   private static String draft = "";
   private static int scroll;
   private static int tab;
   private static boolean toAll = true;
   /** Enter = ostatnio użyty przycisk ("Do wszystkich" / "Do wybranego"). */
   private static boolean lastAll = true;
   /** "Do wybranego": czeka na kliknięcie kafelka bota. */
   private static boolean pickTarget;
   private static String pickText;
   private class_342 delayField;
   private static final int PANEL_W = 40;
   private static final int UNDO_W = 40;
   /** Nicki sprzed kolejnych losowań ("Cofnij" = o 1 wstecz), max 30 kroków. */
   private static final java.util.ArrayDeque<String[]> rollHistory = new java.util.ArrayDeque<>();

   private static void rememberNicks() {
      String[] snap = new String[EasyBotClient.count];
      for (int i = 0; i < snap.length; i++) {
         snap[i] = EasyBotClient.nicks[i];
      }
      rollHistory.push(snap);
      while (rollHistory.size() > 30) {
         rollHistory.removeLast();
      }
   }

   private static void undoRoll() {
      String[] snap = rollHistory.poll();
      if (snap == null) {
         return;
      }
      for (int i = 0; i < Math.min(snap.length, EasyBotClient.count); i++) {
         if (!EasyBotClient.busy(i)) { // bot na serwerze zostaje ze swoim nickiem
            EasyBotClient.nicks[i] = snap[i];
         }
      }
      EasyBotClient.save();
   }
   private static final int ALL_W = 80, PICK_W = 78, DELAY_W = 74;

   private static int bottomInputW(int aw) {
      return count() > 1 ? aw - (DELAY_W + ALL_W + PICK_W + 18) - 6 : aw - 80;
   }
   private static int mainScroll;
   private final class_437 parent;
   private class_342 address;
   private class_342 countField;
   private final List<class_342> nickFields = new ArrayList<>();
   private class_342 input;
   private PillButton holdButton;
   private PillButton closeButton;
   private int historyPos;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int ax;
   private int ay;
   private int aw;
   private int ah;
   private int addrW;
   private int countX;
   private int tabsY;
   private int pickerX = -1;
   private final List<BotScreen.Tile> tiles = new ArrayList<>();
   private BotScreen.Tile main;
   private long mainSig = -1L;
   private int mainWidth = -1;
   private List<BotScreen.WLine> mainLines = List.of();
   private final Map<Integer, BotScreen.Cache> caches = new HashMap<>();
   private List<BotScreen.WLine> wrapped = List.of();
   private final Map<BotScreen.WLine, int[]> offsets = new IdentityHashMap<>();
   private int cx;
   private int cy;
   private int cw;
   private int ch;
   private int sx;
   private int sy;
   private int sw;
   private int sh;
   private float ks = 1.0F;
   private int drawStart;
   private int drawEnd;
   private int drawY0;
   private int[] selA;
   private int[] selB;
   private boolean selecting;
   private long lastConsoleClick;
   private long copiedAt;
   private boolean rebuild;
   private final List<BotScreen.Hot> hots = new ArrayList<>();
   private int hoveredSlot = -1;
   private class_1799 hoveredStack = class_1799.field_8037;
   private long lastSlotClick;
   private int lastSlot = -1;
   private int leftX;
   private int rightX;
   private int midX;
   private int midW;

   public BotScreen(class_437 parent) {
      super(class_2561.method_43470("TBoty"));
      this.parent = parent;
   }

   public boolean method_25421() {
      return false;
   }

   private static Bot bot() {
      return EasyBotClient.bot();
   }

   private static boolean online() {
      return bot() != null && bot().state() == Bot.State.PLAY;
   }

   private static int count() {
      return EasyBotClient.count;
   }

   protected void method_25426() {
      this.pw = Math.min(30000, this.field_22789 - 16);
      this.ph = Math.min(30000, this.field_22790 - 16);
      this.px = (this.field_22789 - this.pw) / 2;
      this.py = (this.field_22790 - this.ph) / 2;
      int rowY = this.py + 30 + 8;
      int clearX = this.px + this.pw - 8 - 50;
      int stopX = clearX - 6 - 48;
      int sendX = stopX - 6 - 66;
      this.countX = sendX - 6 - 54;
      this.addrW = this.countX - 6 - (this.px + 8);
      Layout.compute(this.px, this.pw);
      clearX = Layout.x2;
      stopX = Layout.x3;
      sendX = Layout.x4;
      this.countX = Layout.countX;
      this.addrW = Math.max(14, Layout.addrW - UNDO_W - 6); // miejsce na "Cofnij" obok "Losuj"
      this.address = new class_342(this.field_22793, this.px + 14, rowY + 6, this.addrW - 12, 10, class_2561.method_43470("Adres"));
      this.address.method_1858(false);
      this.address.method_1880(128);
      this.address.method_1868(-1512205);
      this.address.method_1852(EasyBotClient.address);
      this.address.method_1863(v -> EasyBotClient.address = v.strip());
      this.address.method_47404(class_2561.method_43470("Adres serwera, np. localhost:25565").method_54663(-10919566));
      this.method_37063(this.address);
      PillButton undo = new PillButton(Layout.losX - UNDO_W - 6, rowY + 2, UNDO_W, 16, "Cofnij", -7709450, false,
         () -> !rollHistory.isEmpty() && EasyBotClient.hasIdle(), () -> {
            undoRoll();
            this.rebuild = true;
         });
      undo.method_47400(class_7919.method_47407(class_2561.method_43470("Cofa ostatnie losowanie nazw o 1 krok (boty na serwerze zostają bez zmian)")));
      this.method_37063(undo);
      this.method_37063(new PillButton(Layout.losX, rowY + 2, Layout.losW, 16, Layout.losLabel, -7709450, NameGen::canRoll, () -> {
         rememberNicks();
         NameGen.rollAll();
         this.rebuild = true;
      }));
      this.countField = new class_342(this.field_22793, this.countX + 34, rowY + 6, 22, 10, class_2561.method_43470("Ilość botów"));
      this.countField.method_1858(false);
      this.countField.method_1880(3);
      this.countField.method_1868(-1512205);
      this.countField.method_1890(s -> s.matches("\\d*"));
      this.countField.method_1852(String.valueOf(count()));
      this.countField.method_1863(v -> {
         if (!v.isEmpty()) {
            int n = Math.clamp((long)Integer.parseInt(v), 1, 500);
            if (n != count()) {
               EasyBotClient.setCount(n);
               this.rebuild = true;
            }
         }
      });
      this.countField.method_47400(class_7919.method_47407(class_2561.method_43470("Ile botów ma wejść (1-500)")));
      this.method_37063(this.countField);
      this.method_37063(new PillButton(sendX, rowY + 2, Layout.wSend, 16, count() > 1 ? "Wyślij" : "Wyślij", -13643391, EasyBotClient::canLaunch, this::launch));
      this.method_37063(new PillButton(stopX, rowY + 2, Layout.wDisc, 16, "Rozłącz", -1090725, EasyBotClient::anyBusy, EasyBotClient::disconnectAll));
      this.method_37063(new PillButton(clearX, rowY + 2, Layout.wClear, 16, "Wyczyść", -7629657, false, () -> tab == 0, () -> {
         for (int i = 0; i < count(); i++) {
            if (EasyBotClient.bots[i] != null) {
               EasyBotClient.bots[i].clear();
            }
         }

         scroll = 0;
         this.selA = this.selB = null;
      }));
      this.tabsY = rowY + 20 + 6;
      this.ax = this.px + 8;
      this.ay = this.tabsY + 16;
      this.aw = this.pw - 16;
      this.ah = this.py + this.ph - 8 - this.ay;
      PillButton panel = new PillButton(this.ax + this.aw - PANEL_W, this.tabsY, PANEL_W, 12, "Panel", -7709450, false, () -> true, pl.easybot.PanelOpen::open);
      panel.method_47400(class_7919.method_47407(class_2561.method_43470("Otwiera panel botów w osobnym oknie (Edge / Chrome).\nW grze też klawisz K.")));
      this.method_37063(panel);
      this.pickerX = -1;
      if (count() > 1) {
         this.pickerX = this.tabX(2) + FontHook.width(this.field_22793, this.tabLabel(2)) + 24;
         this.method_37063(new PillButton(this.pickerX, this.tabsY, 14, 12, "<", -7629657, false, () -> true, () -> this.pick(-1)));
         this.method_37063(new PillButton(this.pickerX + 18 + 96, this.tabsY, 14, 12, ">", -7629657, false, () -> true, () -> this.pick(1)));
      }

      this.nickFields.clear();
      this.tiles.clear();
      if (tab == 0) {
         this.initConsole();
      } else {
         this.initGui();
      }

      this.method_48265(
         (class_364)(tab == 0 && online()
            ? this.input
            : (tab == 0 && !this.nickFields.isEmpty() ? (class_364)this.nickFields.get(EasyBotClient.selected) : this.address))
      );
      this.historyPos = history.size();
      AfkHook.addButton(this, rowY);
   }

   private void initConsole() {
      this.holdButton = null;
      this.closeButton = null;
      int inputY = this.py + this.ph - 8 - 20;
      int inputW = bottomInputW(this.aw);
      this.input = new class_342(this.field_22793, this.px + 14, inputY + 6, inputW - 12, 10, class_2561.method_43470("Czat"));
      this.input.method_1858(false);
      this.input.method_1880(256);
      this.input.method_1868(-1512205);
      this.input.method_1852(draft);
      this.input.method_1863(v -> draft = v);
      this.input.method_47404(class_2561.method_43470(count() > 1 ? "Komenda lub wiadomość" : "Napisz jako bot albo wpisz /komendę i Enter").method_54663(-10919566));
      this.method_37063(this.input);
      if (count() > 1) {
         int x = this.ax + inputW + 6;
         int dl = FontHook.width(this.field_22793, "Przerwa:") + 8;
         this.delayField = new class_342(this.field_22793, x + dl, inputY + 6, DELAY_W - dl - 12, 10, class_2561.method_43470("Przerwa"));
         this.delayField.method_1858(false);
         this.delayField.method_1880(3);
         this.delayField.method_1868(-1512205);
         this.delayField.method_1852(String.valueOf(ChatQueue.delaySeconds()));
         this.delayField.method_1890(v -> v.matches("\\d{0,3}"));
         this.delayField.method_1863(v -> {
            if (!v.isEmpty()) {
               ChatQueue.setDelaySeconds(Integer.parseInt(v));
            }
         });
         this.delayField.method_47400(class_7919.method_47407(class_2561.method_43470("Przerwa w sekundach między botami przy \"Do wszystkich\" (0-600)")));
         this.method_37063(this.delayField);
         x += DELAY_W + 6;
         PillButton all = new PillButton(x, inputY, ALL_W, 20, "Do wszystkich", -865972, true, () -> anyOnline() && !this.input.method_1882().isBlank(), this::sendAll);
         all.method_47400(class_7919.method_47407(class_2561.method_43470(
            "Wysyłają wszystkie boty online po kolei, zaczynając od zaznaczonego (zielonego) bota, co tyle sekund, ile w polu Przerwa. !stop anuluje.")));
         this.method_37063(all);
         x += ALL_W + 6;
         PillButton pick = new PillButton(x, inputY, PICK_W, 20, pickTarget ? "Kliknij bota" : "Do wybranego", -878004, pickTarget,
            () -> pickTarget || anyOnline() && !this.input.method_1882().isBlank(), this::sendPick);
         pick.method_47400(class_7919.method_47407(class_2561.method_43470("Kliknij, a potem kliknij kafelek bota, który ma wysłać tę wiadomość / komendę. Esc anuluje.")));
         this.method_37063(pick);
      } else {
         this.delayField = null;
         this.method_37063(new PillButton(this.px + this.pw - 8 - 74, inputY, 74, 20, "Wyślij", -13643391, () -> anyOnline() && !this.input.method_1882().isBlank(), this::sendAll));
      }

      int area = this.ah - 26;
      this.main = null;
      if (count() > 1) {
         int mh = Math.clamp((long)((int)(area * 0.38)), 60, 130);
         area -= mh + 4;
         this.main = new BotScreen.Tile(this.ax, this.ay + area + 4, this.aw, mh, mh >= 90 ? 1.0F : 0.5F);
         PillButton all = new PillButton(
            this.ax + this.aw - 4 - 124, this.main.y() + 2, 124, 12, "Wyrzuć eq wszystkim", -1090725, false, BotScreen::anyOnline, this::throwAllBots
         );
         all.method_47400(class_7919.method_47407(class_2561.method_43470("Każdy bot na serwerze wyrzuca cały ekwipunek, zbroję i drugą rękę")));
         this.method_37063(all);
      }

      this.layoutTiles(this.ax, this.ay, this.aw, area);

      for (int i = 0; i < count(); i++) {
         BotScreen.Tile t = this.tiles.get(i);
         int fw = Math.max(8, t.w() - 22);
         class_342 f = new class_342(this.field_22793, t.x() + 5, t.y() + 4, fw, 10, class_2561.method_43470("Nick " + (i + 1)));
         f.method_1858(false);
         f.method_1880(16);
         f.method_1868(-1512205);
         f.method_1860(-1512205);
         f.method_1890(s -> s.matches("[A-Za-z0-9_]*"));
         f.method_1852(EasyBotClient.nicks[i] == null ? "" : EasyBotClient.nicks[i]);
         int index = i;
         f.method_1863(v -> EasyBotClient.nicks[index] = v);
         f.method_47404(class_2561.method_43470(count() > 1 ? "Nick " + (i + 1) : "Nick bota").method_54663(-10919566));
         this.nickFields.add(f);
         this.method_37063(f);
      }

      TileLayout.afterInit(this);
   }

   private void throwAllBots() {
      for (int i = 0; i < count(); i++) {
         Bot b = EasyBotClient.bots[i];
         if (b != null && b.state() == Bot.State.PLAY) {
            b.throwAll();
         }
      }
   }

   private void mainWindow(class_332 c, int mx, int my) {
      BotScreen.Tile t = this.main;
      Draw.box(c, t.x(), t.y(), t.w(), t.h(), -16250354, t.in(mx, my) ? -12892839 : -14275269);
      c.method_25294(t.x() + 1, t.y() + 16 - 1, t.x() + t.w() - 1, t.y() + 16, -14275269);
      FontHook.draw(
         c,
         this.field_22793,
         Draw.trim(this.field_22793, "GŁÓWNE OKNO · wszystkie boty (" + EasyBotClient.online() + "/" + count() + " online)", t.w() - 140),
         t.x() + 5,
         t.y() + 4,
         -10919566,
         false
      );
      float s = t.scale();
      int innerW = (int)((t.w() - 2) / s) - 14;
      long sig = count();

      for (int i = 0; i < count(); i++) {
         Bot b = EasyBotClient.bots[i];
         sig = sig * 31L + (b == null ? 0 : System.identityHashCode(b) + b.version());
      }

      if (sig != this.mainSig || innerW != this.mainWidth) {
         int before = this.mainLines.size();
         this.mainSig = sig;
         this.mainWidth = innerW;
         this.mainLines = this.merged(innerW);
         if (mainScroll > 0) {
            mainScroll = Math.max(0, mainScroll + this.mainLines.size() - before);
         }
      }

      int bx = t.x() + 1;
      int by = t.textY();
      int bw = t.w() - 2;
      int bh = t.textH() - 1;
      int lh = (int)(bh / s);
      int visible = Math.max(1, (lh - 6) / 10);
      mainScroll = Math.clamp((long)mainScroll, 0, Math.max(0, this.mainLines.size() - visible));
      if (this.mainLines.isEmpty()) {
         this.center(c, "Tu widać, co dzieje się ze wszystkimi botami naraz.", "Pole niżej wysyła wiadomość albo /komendę od wszystkich botów.", bx, by, bw, bh);
      } else {
         int end = this.mainLines.size() - mainScroll;
         int start = Math.max(0, end - visible);
         int y = by + 3 + (visible - (end - start)) * 10;
         c.method_44379(bx, by, bx + bw, by + bh);
         c.method_51448().method_22903();
         c.method_51448().method_46416(bx, by, 0.0F);
         c.method_51448().method_22905(s, s, 1.0F);
         c.method_51448().method_46416(-bx, -by, 0.0F);

         for (int k = start; k < end; k++) {
            c.method_51430(this.field_22793, this.mainLines.get(k).text(), bx + 4, y, -1512205, false);
            y += 10;
         }

         int lw = (int)(bw / s);
         if (this.mainLines.size() > visible) {
            int trackH = lh - 4;
            int thumbH = Math.max(12, trackH * visible / this.mainLines.size());
            int max = Math.max(1, this.mainLines.size() - visible);
            int thumbY = by + 2 + (trackH - thumbH) * (max - mainScroll) / max;
            c.method_25294(bx + lw - 4, thumbY, bx + lw - 2, thumbY + thumbH, mainScroll > 0 ? -7629657 : -12892839);
         }

         c.method_51448().method_22909();
         c.method_44380();
      }
   }

   private List<BotScreen.WLine> merged(int innerW) {
      List<BotScreen.Entry> all = new ArrayList<>();

      for (int i = 0; i < count(); i++) {
         Bot b = EasyBotClient.bots[i];
         if (b != null) {
            for (Bot.Line line : b.lines()) {
               all.add(new BotScreen.Entry(line.time(), i, line.text()));
            }
         }
      }

      all.sort((p, q) -> Long.compare(p.time(), q.time()));
      List<BotScreen.Entry> tail = all.subList(Math.max(0, all.size() - 400), all.size());
      List<BotScreen.WLine> out = new ArrayList<>();

      for (BotScreen.Entry e : tail) {
         class_2561 full = class_2561.method_43470(TIME.format(Instant.ofEpochMilli(e.time())) + " ")
            .method_54663(-10919566)
            .method_10852(class_2561.method_43470(EasyBotClient.bots[e.bot()].name + " » ").method_54663(-13643391))
            .method_10852(class_2561.method_43473().method_54663(-1512205).method_10852(e.text()));
         boolean first = true;

         for (class_5481 t : (List<class_5481>) (List<?>) FontHook.wrap(this.field_22793, full, Math.max(20, innerW))) {
            out.add(new BotScreen.WLine(t, new int[0], first));
            first = false;
         }
      }

      return out;
   }

   private void layoutTiles(int var1, int var2, int var3, int var4) {
      TileLayout.layout(this, var1, var2, var3, var4);
   }

   private void initGui() {
      if (tab == 2) {
         this.input = null;
      } else {
         this.input = null;
         this.leftX = this.ax + 4;
         this.rightX = this.ax + this.aw - 4 - 162;
         this.midX = this.leftX + 162 + 10;
         this.midW = this.rightX - 10 - this.midX;
         boolean middle = this.midW >= 84;
         this.closeButton = (PillButton)this.method_37063(
            new PillButton(
               this.leftX + 162 - 64,
               this.ay + 1,
               64,
               14,
               "Zamknij GUI",
               -1090725,
               false,
               () -> online() && bot().inventory().window() != null,
               () -> bot().closeWindow()
            )
         );
         int bh = 18;
         List<int[]> spots = new ArrayList<>();
         if (middle) {
            int bw = Math.min(110, this.midW);
            int bx = this.midX + (this.midW - bw) / 2;
            int by = this.ay + 66;

            for (int i = 0; i < 5; i++) {
               spots.add(new int[]{bx, by + i * (bh + 4), bw});
            }
         } else {
            int bw = 38;
            int by = this.ay + 120;

            for (int i = 0; i < 4; i++) {
               spots.add(new int[]{this.rightX + i * (bw + 3), by, bw});
            }

            spots.add(new int[]{this.rightX, by + bh + 4, 162});
         }

         PillButton lpm = new PillButton(spots.get(0)[0], spots.get(0)[1], spots.get(0)[2], bh, "LPM", -13643391, false, this::canAct, () -> bot().swing());
         lpm.method_47400(class_7919.method_47407(class_2561.method_43470("Bot macha ręką / klika lewym przyciskiem trzymając przedmiot")));
         PillButton ppm = new PillButton(spots.get(1)[0], spots.get(1)[1], spots.get(1)[2], bh, "PPM", -13643391, false, this::canAct, () -> bot().useItem());
         ppm.method_47400(class_7919.method_47407(class_2561.method_43470("Bot klika prawym przyciskiem trzymanym przedmiotem (np. otwiera menu z itemu)")));
         this.holdButton = new PillButton(
            spots.get(2)[0],
            spots.get(2)[1],
            spots.get(2)[2],
            bh,
            middle ? "Trzymaj PPM" : "Trzymaj",
            -865972,
            false,
            this::canAct,
            () -> bot().holdUse(!bot().inventory().using())
         );
         this.holdButton
            .method_47400(class_7919.method_47407(class_2561.method_43470("Przytrzymuje prawy przycisk (jedzenie, łuk, tarcza) aż klikniesz ponownie")));
         PillButton drop = new PillButton(
            spots.get(3)[0], spots.get(3)[1], spots.get(3)[2], bh, middle ? "Wyrzuć (Q)" : "Q", -1090725, false, this::canAct, () -> bot().drop(method_25441())
         );
         drop.method_47400(class_7919.method_47407(class_2561.method_43470("Wyrzuca 1 sztukę trzymanego przedmiotu, z Ctrl cały stack")));
         this.method_37063(lpm);
         this.method_37063(ppm);
         this.method_37063(this.holdButton);
         this.method_37063(drop);
         PillButton dropAll = new PillButton(
            spots.get(4)[0], spots.get(4)[1], spots.get(4)[2], bh, "Wyrzuć całe eq", -1090725, this::canAct, () -> bot().throwAll()
         );
         dropAll.method_47400(class_7919.method_47407(class_2561.method_43470("Wyrzuca po kolei wszystkie przedmioty z ekwipunku, zbroję i drugą rękę")));
         this.method_37063(dropAll);
      }
   }

   public void method_25393() {
      if (this.rebuild) {
         this.rebuild = false;
         boolean countFocused = this.method_25399() == this.countField;
         int cursor = this.countField.method_1881();
         this.method_41843();
         if (countFocused) {
            this.method_25395(this.countField);
            this.countField.method_1883(Math.min(cursor, this.countField.method_1882().length()), false);
         }
      }
   }

   private boolean canAct() {
      return online() && bot().inventory().registries() != null;
   }

   private static boolean anyOnline() {
      for (int i = 0; i < count(); i++) {
         Bot b = EasyBotClient.bots[i];
         if (b != null && b.state() == Bot.State.PLAY) {
            return true;
         }
      }

      return false;
   }

   private void switchTab(int t) {
      if (tab != t) {
         tab = t;
         this.selA = this.selB = null;
         this.selecting = false;
         this.method_41843();
      }
   }

   private void select(int i) {
      if (i != EasyBotClient.selected) {
         EasyBotClient.selected = i;
         scroll = 0;
         this.selA = this.selB = null;
         this.selecting = false;
      }
   }

   private void pick(int dir) {
      this.select(Math.floorMod(EasyBotClient.selected + dir, count()));
   }

   private void launch() {
      if (EasyBotClient.canLaunch()) {
         EasyBotClient.launch();
         scroll = 0;
         this.selA = this.selB = null;
         if (this.input != null) {
            this.method_25395(this.input);
         }
      }
   }

   /** Enter w polu czatu: jak ostatnio użyty przycisk. */
   private void sendChat() {
      if (count() > 1 && !lastAll) {
         this.sendPick();
      } else {
         this.sendAll();
      }
   }

   private void remember(String text) {
      if (history.isEmpty() || !history.getLast().equals(text)) {
         history.add(text);
      }

      this.historyPos = history.size();
      this.input.method_1852("");
      scroll = 0;
   }

   /** Do wszystkich: każdy bot online po kolei od zaznaczonego (zielonego), co ustaloną przerwę. */
   private void sendAll() {
      String text = this.input.method_1882();
      if (text.isBlank()) {
         return;
      }
      pickTarget = false;
      lastAll = true;
      boolean sent = false;
      if (count() > 1) {
         int n = count();
         for (int k = 0; k < n; k++) {
            int i = (EasyBotClient.selected + k) % n;
            Bot b = EasyBotClient.bots[i];
            if (b != null && b.state() == Bot.State.PLAY) {
               ChatQueue.queue(b, text);
               sent = true;
            }
         }
      } else if (online()) {
         bot().chat(text);
         sent = true;
      }
      if (sent) {
         this.remember(text);
      }
      this.rebuild = true;
   }

   /** Do wybranego: po kliknięciu czekamy na kliknięcie kafelka bota. */
   private void sendPick() {
      String text = this.input.method_1882();
      if (!pickTarget && text.isBlank()) {
         return;
      }
      lastAll = false;
      pickTarget = !pickTarget;
      pickText = text;
      this.rebuild = true;
   }

   private void sendTo(int i) {
      String text = pickText != null ? pickText : this.input.method_1882();
      pickTarget = false;
      pickText = null;
      this.rebuild = true;
      if (text == null || text.isBlank()) {
         return;
      }
      Bot b = EasyBotClient.bots[i];
      if (b == null || b.state() != Bot.State.PLAY) {
         return;
      }
      b.chat(text);
      if (this.input.method_1882().equals(text)) {
         this.remember(text);
      }
   }

   public boolean method_25404(int key, int scancode, int modifiers) {
      if (key == 256 && pickTarget) {
         pickTarget = false;
         pickText = null;
         this.rebuild = true;
         return true;
      }
      if (tab == 2 && ProxyTab.key(key, modifiers)) {
         return true;
      } else {
         if (method_25438(key) && this.hasSelection()) {
            boolean fieldSelection = this.method_25399() instanceof class_342 f && !f.method_1866().isEmpty();
            if (!fieldSelection) {
               this.copySelection();
               return true;
            }
         }

         if (tab == 1 && online() && this.guiKey(key, scancode)) {
            return true;
         } else {
            boolean enter = key == 257 || key == 335;
            if (enter && this.input != null && this.method_25399() == this.input) {
               this.sendChat();
               return true;
            } else if (enter && this.method_25399() instanceof class_342) {
               this.launch();
               return true;
            } else if (this.input != null && this.method_25399() == this.input && (key == 265 || key == 264) && !history.isEmpty()) {
               this.historyPos = Math.clamp((long)(this.historyPos + (key == 265 ? -1 : 1)), 0, history.size());
               this.input.method_1852(this.historyPos < history.size() ? history.get(this.historyPos) : "");
               return true;
            } else {
               return super.method_25404(key, scancode, modifiers);
            }
         }
      }
   }

   private boolean guiKey(int key, int scancode) {
      boolean typing = this.method_25399() instanceof class_342;
      int digit = key >= 49 && key <= 57 ? key - 49 : -1;
      if (this.hoveredSlot >= 0) {
         if (digit >= 0) {
            bot().click(this.hoveredSlot, digit, class_1713.field_7791);
            return true;
         }

         if (this.field_22787.field_1690.field_1831.method_1417(key, scancode)) {
            bot().click(this.hoveredSlot, 40, class_1713.field_7791);
            return true;
         }

         if (this.field_22787.field_1690.field_1869.method_1417(key, scancode) && !typing) {
            bot().click(this.hoveredSlot, method_25441() ? 1 : 0, class_1713.field_7795);
            return true;
         }
      } else if (digit >= 0 && !typing) {
         bot().select(digit);
         return true;
      }

      return false;
   }

   private int tileAt(double mx, double my) {
      for (int i = 0; i < this.tiles.size(); i++) {
         if (this.tiles.get(i).in(mx, my)) {
            return i;
         }
      }

      return -1;
   }

   private double localX(double mx) {
      return this.sx + (mx - this.sx) / this.ks;
   }

   private double localY(double my) {
      return this.sy + (my - this.sy) / this.ks;
   }

   public boolean method_25402(double mx, double my, int button) {
      for (int i = 0; i < 3; i++) {
         if (this.inTab(i, mx, my)) {
            this.switchTab(i);
            return true;
         }
      }

      if (tab == 2 && ProxyTab.click(this, mx, my, button)) {
         return true;
      } else {
         if (tab == 0 && pickTarget && button == 0) {
            int pt = TileLayout.tileAt(this, mx, my);
            if (pt >= 0) {
               this.select(pt);
               this.sendTo(pt);
               return true;
            }
         }
         if (tab == 0) {
            int t = TileLayout.tileAt(this, mx, my);
            if (t >= 0) {
               boolean was = t == EasyBotClient.selected;
               this.select(t);
               BotScreen.Tile tile = this.tiles.get(t);
               if (my >= tile.textY()) {
                  this.method_25395(null);
                  if (button == 1 && this.hasSelection()) {
                     this.copySelection();
                     return true;
                  }

                  if (button == 0 && was && !this.wrapped.isEmpty()) {
                     this.setBounds(tile);
                     int[] hit = this.hit(this.localX(mx), this.localY(my));
                     long now = System.currentTimeMillis();
                     if (now - this.lastConsoleClick < 250L && this.selA != null && hit[0] == this.selA[0]) {
                        this.selectWord(hit);
                        this.selecting = false;
                     } else {
                        this.selA = hit;
                        this.selB = hit;
                        this.selecting = true;
                     }

                     this.lastConsoleClick = now;
                  }

                  return true;
               }
            }
         }

         if (tab == 1 && online()) {
            for (BotScreen.Hot h : this.hots) {
               if (h.in(mx, my)) {
                  if (h.kind() == 1) {
                     bot().select(h.slot());
                     return true;
                  }

                  this.slotClick(h.slot(), button);
                  return true;
               }
            }
         }

         if (super.method_25402(mx, my, button)) {
            return true;
         } else if (tab == 1
            && online()
            && mx >= this.ax
            && mx < this.ax + this.aw
            && my >= this.ay
            && my < this.ay + this.ah
            && !bot().inventory().cursor().method_7960()
            && button <= 1) {
            bot().click(-999, button, class_1713.field_7790);
            return true;
         } else {
            return false;
         }
      }
   }

   private void slotClick(int slot, int button) {
      long now = System.currentTimeMillis();
      boolean dbl = button == 0 && slot == this.lastSlot && now - this.lastSlotClick < 250L;
      this.lastSlot = slot;
      this.lastSlotClick = now;
      if (button == 2) {
         bot().click(slot, 2, class_1713.field_7796);
      } else if (method_25442()) {
         bot().click(slot, button, class_1713.field_7794);
      } else if (dbl && !bot().inventory().cursor().method_7960()) {
         bot().click(slot, 0, class_1713.field_7793);
      } else if (button <= 1) {
         bot().click(slot, button, class_1713.field_7790);
      }
   }

   public boolean method_25403(double mx, double my, int button, double dx, double dy) {
      if (this.selecting && tab == 0) {
         if (my < this.sy) {
            scroll = Math.clamp((long)(scroll + 1), 0, this.maxScroll());
         } else if (my > this.sy + this.sh) {
            scroll = Math.clamp((long)(scroll - 1), 0, this.maxScroll());
         }

         this.selB = this.hit(this.localX(mx), this.localY(my));
         return true;
      } else {
         return super.method_25403(mx, my, button, dx, dy);
      }
   }

   public boolean method_25406(double mx, double my, int button) {
      if (this.selecting) {
         this.selecting = false;
         if (this.selA != null && this.selB != null && this.selA[0] == this.selB[0] && this.selA[1] == this.selB[1]) {
            this.selA = this.selB = null;
         }

         return true;
      } else {
         return super.method_25406(mx, my, button);
      }
   }

   public boolean method_25401(double mx, double my, double horizontal, double vertical) {
      if (tab == 2) {
         return ProxyTab.scroll(vertical);
      } else if (TileLayout.wheel(this, mx, my, vertical)) {
         return true;
      } else if (tab == 0 && this.main != null && this.main.in(mx, my)) {
         mainScroll = Math.max(0, mainScroll + (int)Math.signum(vertical) * 3);
         return true;
      } else {
         if (tab == 0) {
            int t = TileLayout.tileAt(this, mx, my);
            if (t >= 0 && my >= this.tiles.get(t).textY()) {
               this.select(t);
               scroll = Math.clamp((long)(scroll + (int)Math.signum(vertical) * 3), 0, this.maxScroll());
               return true;
            }
         }

         if (tab == 1 && online() && mx >= this.rightX && mx < this.rightX + 162 && my >= this.ay && my < this.ay + this.ah && vertical != 0.0) {
            int sel = bot().inventory().selected();
            bot().select(Math.floorMod(sel - (int)Math.signum(vertical), 9));
            return true;
         } else {
            return super.method_25401(mx, my, horizontal, vertical);
         }
      }
   }

   private int tabX(int i) {
      if (i == 2) {
         return this.tabX(1) + FontHook.width(this.field_22793, this.tabLabel(1)) + 16;
      } else {
         return i == 0 ? this.ax : this.ax + FontHook.width(this.field_22793, "Konsola") + 16;
      }
   }

   private String tabLabel(int i) {
      if (i == 2) {
         return "Proxy";
      } else {
         return i == 0 ? "Konsola" : "GUI bota";
      }
   }

   private boolean inTab(int i, double mx, double my) {
      int x = this.tabX(i);
      return mx >= x - 2 && mx < x + FontHook.width(this.field_22793, this.tabLabel(i)) + 12 && my >= this.tabsY && my < this.tabsY + 14;
   }

   private int visibleLines() {
      return Math.max(1, (this.ch - (this.ks < 1.0F ? 6 : 8)) / 10);
   }

   private int maxScroll() {
      return Math.max(0, this.wrapped.size() - this.visibleLines());
   }

   public void method_25419() {
      EasyBotClient.save();
      this.field_22787.method_1507(this.parent);
   }

   public void method_25394(class_332 c, int mx, int my, float delta) {
      for (int i = 0; i < this.nickFields.size(); i++) {
         this.nickFields.get(i).method_1888(!EasyBotClient.busy(i));
      }

      if (this.closeButton != null) {
         this.closeButton.field_22764 = online() && bot().inventory().window() != null;
      }

      if (this.holdButton != null && bot() != null) {
         boolean using = bot().inventory().using();
         boolean wide = this.midW >= 84;
         this.holdButton.method_25355(class_2561.method_43470(using ? (wide ? "Puść PPM" : "Puść") : (wide ? "Trzymaj PPM" : "Trzymaj")));
      }

      super.method_25394(c, mx, my, delta);
      if (tab == 1 && bot() != null) {
         Bot.Inventory inv = bot().inventory();
         if (!inv.cursor().method_7960()) {
            c.method_51448().method_22903();
            c.method_51448().method_46416(0.0F, 0.0F, 300.0F);
            c.method_51427(inv.cursor(), mx - 8, my - 8);
            c.method_51431(this.field_22793, inv.cursor(), mx - 8, my - 8);
            c.method_51448().method_22909();
         } else if (!this.hoveredStack.method_7960()) {
            try {
               List<class_2561> lines = this.hoveredStack
                  .method_7950(
                     class_9635.method_59530(inv.registries()), null, this.field_22787.field_1690.field_1827 ? class_1836.field_41071 : class_1836.field_41070
                  );
               FontHook.tooltipList(c, this.field_22793, lines, this.hoveredStack.method_32347(), mx, my);
            } catch (Exception var7) {
               FontHook.tooltip(c, this.field_22793, this.hoveredStack.method_7964(), mx, my);
            }
         }
      }
   }

   public void method_25420(class_332 c, int mx, int my, float delta) {
      super.method_25420(c, mx, my, delta);
      Draw.shadow(c, this.px, this.py, this.pw, this.ph);
      Draw.box(c, this.px, this.py, this.pw, this.ph, -233827559, -14275269);
      c.method_25296(this.px + 1, this.py + 1, this.px + this.pw - 1, this.py + 30, -14933455, -15591904);
      c.method_25294(this.px + 1, this.py + 30, this.px + this.pw - 1, this.py + 30 + 1, -14275269);
      class_2561 title = class_2561.method_43470("TBoty").method_27692(class_124.field_1067);
      FontHook.drawT(c, this.field_22793, title, this.px + 10, this.py + 11, -1512205, false);
      int titleEnd = this.px + 10 + FontHook.widthV(this.field_22793, title) + 6;
      int statusX = this.status(c);
      String server = EasyBotClient.address.isBlank() ? "brak adresu" : EasyBotClient.address;
      FontHook.draw(c, this.field_22793, Draw.trim(this.field_22793, "· " + server, statusX - 16 - titleEnd), titleEnd, this.py + 11, -7629657, false);
      int rowY = this.py + 30 + 8;
      Draw.box(c, this.px + 8, rowY, this.addrW, 20, -16250354, this.address.method_25370() ? -14910899 : -14275269);
      Draw.box(c, this.countX, rowY, 60, 20, -16250354, this.countField.method_25370() ? -14910899 : -14275269);
      FontHook.draw(c, this.field_22793, "Boty:", this.countX + 6, rowY + 6, -7629657, false);
      this.tabs(c, mx, my);
      if (tab == 0) {
         for (int i = 0; i < this.tiles.size(); i++) {
            TileLayout.drawTile(this, c, i, mx, my);
         }

         if (this.main != null) {
            this.mainWindow(c, mx, my);
         }

         int inputY = this.py + this.ph - 8 - 20;
         int inputW = bottomInputW(this.aw);
         Draw.box(c, this.px + 8, inputY, inputW, 20, -16250354, this.input.method_25370() ? -14910899 : -14275269);
         if (count() > 1 && this.delayField != null) {
            int x = this.ax + inputW + 6;
            Draw.box(c, x, inputY, DELAY_W, 20, -16250354, this.delayField.method_25370() ? -14910899 : -14275269);
            FontHook.draw(c, this.field_22793, "Przerwa:", x + 5, inputY + 6, -10919566, false);
            FontHook.draw(c, this.field_22793, "s", x + DELAY_W - 9, inputY + 6, -10919566, false);
         }
      } else {
         this.gui(c, mx, my);
      }
   }

   private void tabs(class_332 c, int mx, int my) {
      Bot bot = bot();
      boolean windowOpen = bot != null && bot.inventory().window() != null;

      for (int i = 0; i < 3; i++) {
         int x = this.tabX(i);
         boolean on = tab == i;
         boolean hover = this.inTab(i, mx, my);
         FontHook.draw(c, this.field_22793, this.tabLabel(i), x, this.tabsY + 3, on ? -1512205 : (hover ? Draw.lighten(-7629657) : -7629657), false);
         int w = FontHook.width(this.field_22793, this.tabLabel(i));
         if (i == 1 && windowOpen) {
            Draw.rect(c, x + w + 4, this.tabsY + 4, 5, 6, -10696449);
         }

         if (on) {
            c.method_25294(x, this.tabsY + 13, x + w, this.tabsY + 15, -13643391);
         }
      }

      c.method_25294(this.ax, this.tabsY + 15, this.ax + this.aw, this.tabsY + 16, -14275269);
      int leftEnd = this.tabX(2) + FontHook.width(this.field_22793, this.tabLabel(2)) + 12;
      if (this.pickerX >= 0) {
         int i = EasyBotClient.selected;
         String n = EasyBotClient.nicks[i] != null && !EasyBotClient.nicks[i].isEmpty() ? EasyBotClient.nicks[i] : "Bot " + (i + 1);
         n = Draw.trim(this.field_22793, i + 1 + ". " + n, 90);
         FontHook.draw(c, this.field_22793, n, this.pickerX + 18 + (92 - FontHook.width(this.field_22793, n)) / 2, this.tabsY + 2, -1512205, false);
         leftEnd = this.pickerX + 18 + 96 + 14 + 10;
      }

      String right = null;
      int color = -10919566;
      String problem = EasyBotClient.problem();
      boolean typed = EasyBotClient.nicks[0] != null && !EasyBotClient.nicks[0].isEmpty() || count() > 1;
      int waiting = ChatQueue.waiting();
      if (pickTarget && tab == 0) {
         right = "Kliknij kafelek bota · Esc - anuluj";
         color = -878004;
      } else if (waiting > 0 && tab == 0) {
         right = "W kolejce: " + waiting + " (co " + ChatQueue.delaySeconds() + " s) · !stop anuluje";
         color = -865972;
      } else if (problem != null && typed && EasyBotClient.hasIdle()) {
         right = problem;
         color = -878004;
      } else if (System.currentTimeMillis() - this.copiedAt < 1500L) {
         right = "Skopiowano do schowka";
         color = -13643391;
      } else if (tab == 0 && this.hasSelection()) {
         right = "Ctrl+C lub PPM - kopiuj";
      } else if (tab == 1 && online()) {
         right = "Shift - szybkie przenoszenie · 1-9 - zamiana · Q - wyrzuć";
      } else if (tab == 0 && count() > 1) {
         right = "Kliknij konsolę, żeby wybrać bota";
      }

      if (right != null) {
         int rightEnd = this.ax + this.aw - PANEL_W - 8;
         right = Draw.trim(this.field_22793, right, rightEnd - leftEnd);
         FontHook.draw(c, this.field_22793, right, rightEnd - FontHook.width(this.field_22793, right), this.tabsY + 3, color, false);
      }
   }

   private int status(class_332 c) {
      Bot bot = bot();
      Bot.State state = bot == null ? Bot.State.OFFLINE : bot.state();
      String label = bot == null ? (EasyBotClient.queued(EasyBotClient.selected) ? "W kolejce" : "Brak bota") : state.label;
      if (bot != null && state == Bot.State.PLAY) {
         long s = bot.onlineMillis() / 1000L;
         label = label + String.format(" · %d:%02d", s / 60L, s % 60L);
         String pos = bot.position();
         if (pos != null) {
            label = label + " · " + pos;
         }
      }

      if (count() > 1) {
         label = "Online " + EasyBotClient.online() + "/" + count() + " · " + (EasyBotClient.selected + 1) + ": " + label;
      }

      int w = FontHook.width(this.field_22793, label);
      int x = this.px + this.pw - 10 - w;
      FontHook.draw(c, this.field_22793, label, x, this.py + 11, state == Bot.State.OFFLINE ? -7629657 : -1512205, false);
      Draw.rect(c, x - 10, this.py + 11, 6, 7, bot == null ? -13288632 : state.color);
      return x - 10;
   }

   private void center(class_332 c, String a, String b, int x, int y, int w, int h) {
      FontHook.draw(c, this.field_22793, a, x + (w - FontHook.width(this.field_22793, a)) / 2, y + h / 2 - 10, -7629657, false);
      FontHook.draw(c, this.field_22793, b, x + (w - FontHook.width(this.field_22793, b)) / 2, y + h / 2 + 2, -10919566, false);
   }

   private void setBounds(BotScreen.Tile t) {
      this.ks = t.scale();
      this.sx = t.x() + 1;
      this.sy = t.textY();
      this.sw = t.w() - 2;
      this.sh = t.textH() - 1;
      this.cx = this.sx;
      this.cy = this.sy;
      this.cw = (int)(this.sw / this.ks);
      this.ch = (int)(this.sh / this.ks);
   }

   private void tile(class_332 c, int i, int mx, int my) {
      BotScreen.Tile t = this.tiles.get(i);
      boolean sel = i == EasyBotClient.selected;
      boolean hover = t.in(mx, my);
      Bot bot = EasyBotClient.bots[i];
      class_342 field = this.nickFields.get(i);
      Draw.box(c, t.x(), t.y(), t.w(), t.h(), -16250354, sel && count() > 1 ? -14910899 : (field.method_25370() ? -14910899 : (hover ? -12892839 : -14275269)));
      c.method_25294(t.x() + 1, t.y() + 16 - 1, t.x() + t.w() - 1, t.y() + 16, -14275269);
      int dot = EasyBotClient.queued(i) ? -865972 : (bot == null ? -13288632 : bot.state().color);
      Draw.rect(c, t.x() + t.w() - 12, t.y() + 5, 6, 7, dot);
      BotScreen.Cache cache = this.caches.computeIfAbsent(i, k -> new BotScreen.Cache());
      int innerW = (int)((t.w() - 2) / t.scale()) - (t.scale() < 1.0F ? 8 : 14);
      if (bot != cache.bot || bot != null && bot.version() != cache.version || innerW != cache.width) {
         int before = cache.lines.size();
         if (sel && (bot != cache.bot || innerW != cache.width)) {
            this.selA = this.selB = null;
         }

         cache.bot = bot;
         cache.version = bot == null ? -1 : bot.version();
         cache.width = innerW;
         cache.lines = bot == null ? List.of() : this.wrap(bot, innerW);
         if (sel) {
            this.offsets.clear();
            if (cache.lines.size() < before) {
               this.selA = this.selB = null;
            }

            if (scroll > 0 && !this.selecting) {
               scroll = Math.max(0, scroll + cache.lines.size() - before);
            }
         }
      }

      if (sel) {
         this.wrapped = cache.lines;
         this.setBounds(t);
         scroll = Math.clamp((long)scroll, 0, this.maxScroll());
      }

      int bx = t.x() + 1;
      int by = t.textY();
      int bw = t.w() - 2;
      int bh = t.textH() - 1;
      if (bot == null) {
         if (count() == 1) {
            this.center(
               c,
               "Wpisz nick i kliknij „Wyślij bota”.",
               "Bot wejdzie na "
                  + (EasyBotClient.address.isBlank() ? "podany serwer" : EasyBotClient.address)
                  + ", a tutaj zobaczysz wszystko, co się z nim dzieje.",
               bx,
               by,
               bw,
               bh
            );
         } else {
            String s = EasyBotClient.queued(i) ? "W kolejce..." : "Nie wysłany";
            c.method_51448().method_22903();
            c.method_51448().method_46416(bx + 4, by + 4, 0.0F);
            c.method_51448().method_22905(t.scale(), t.scale(), 1.0F);
            FontHook.draw(c, this.field_22793, s, 0, 0, -10919566, false);
            c.method_51448().method_22909();
         }
      } else {
         float s = t.scale();
         int lw = (int)(bw / s);
         int lh = (int)(bh / s);
         int pad = s < 1.0F ? 3 : 4;
         int visible = Math.max(1, (lh - pad * 2) / 10);
         List<BotScreen.WLine> lines = cache.lines;
         int off = sel ? Math.min(scroll, Math.max(0, lines.size() - visible)) : 0;
         int end = lines.size() - off;
         int start = Math.max(0, end - visible);
         c.method_44379(bx, by, bx + bw, by + bh);
         c.method_51448().method_22903();
         c.method_51448().method_46416(bx, by, 0.0F);
         c.method_51448().method_22905(s, s, 1.0F);
         c.method_51448().method_46416(-bx, -by, 0.0F);
         int y = by + pad + (visible - (end - start)) * 10;
         if (sel) {
            this.drawStart = start;
            this.drawEnd = end;
            this.drawY0 = y;
         }

         int[] a = null;
         int[] b = null;
         if (sel && this.hasSelection()) {
            boolean swap = this.selA[0] > this.selB[0] || this.selA[0] == this.selB[0] && this.selA[1] > this.selB[1];
            a = swap ? this.selB : this.selA;
            b = swap ? this.selA : this.selB;
         }

         for (int k = start; k < end; k++) {
            BotScreen.WLine line = lines.get(k);
            if (a != null && k >= a[0] && k <= b[0]) {
               int[] o = this.offsets(line);
               int from = k == a[0] ? a[1] : 0;
               int to = k == b[0] ? b[1] : line.cps().length;
               int x0 = bx + 4 + o[Math.min(from, o.length - 1)];
               int x1 = bx + 4 + o[Math.min(to, o.length - 1)] + (k < b[0] ? 3 : 0);
               if (x1 > x0) {
                  c.method_25294(x0, y - 1, x1, y + 10 - 1, -1439868002);
               }
            }

            c.method_51430(this.field_22793, line.text(), bx + 4, y, -1512205, false);
            y += 10;
         }

         if (lines.size() > visible) {
            int trackH = lh - 4;
            int thumbH = Math.max(12, trackH * visible / lines.size());
            int max = Math.max(1, lines.size() - visible);
            int thumbY = by + 2 + (trackH - thumbH) * (max - off) / max;
            c.method_25294(bx + lw - 4, thumbY, bx + lw - 2, thumbY + thumbH, off > 0 ? -7629657 : -12892839);
         }

         c.method_51448().method_22909();
         c.method_44380();
      }
   }

   private List<BotScreen.WLine> wrap(Bot bot, int innerW) {
      List<BotScreen.WLine> out = new ArrayList<>();

      for (Bot.Line line : bot.lines()) {
         class_2561 full = class_2561.method_43470(TIME.format(Instant.ofEpochMilli(line.time())) + " ")
            .method_54663(-10919566)
            .method_10852(class_2561.method_43473().method_54663(-1512205).method_10852(line.text()));
         boolean first = true;

         for (class_5481 t : (List<class_5481>) (List<?>) FontHook.wrap(this.field_22793, full, Math.max(20, innerW))) {
            List<Integer> cps = new ArrayList<>();
            t.accept((index, style, cp) -> {
               cps.add(cp);
               return true;
            });
            out.add(new BotScreen.WLine(t, cps.stream().mapToInt(Integer::intValue).toArray(), first));
            first = false;
         }
      }

      return out;
   }

   private int[] offsets(BotScreen.WLine line) {
      return this.offsets.computeIfAbsent(line, l -> {
         int[] off = new int[l.cps().length + 1];
         int[] i = new int[]{0};
         l.text().accept((index, style, cp) -> {
            off[i[0] + 1] = off[i[0]] + this.field_22793.method_30880(class_5481.method_30741(cp, style));
            i[0]++;
            return true;
         });
         return off;
      });
   }

   private int[] hit(double mx, double my) {
      if (this.wrapped.isEmpty()) {
         return new int[]{0, 0};
      } else {
         int line = this.drawStart + (int)Math.floor((my - this.drawY0) / 10.0);
         if (my < this.cy) {
            line = this.drawStart;
         }

         if (line < this.drawStart) {
            line = this.drawStart;
         }

         if (line >= this.drawEnd) {
            line = Math.max(this.drawStart, this.drawEnd - 1);
            if (my > this.cy + this.ch || my >= this.drawY0 + (this.drawEnd - this.drawStart) * 10) {
               return new int[]{line, this.wrapped.get(line).cps().length};
            }
         }

         int[] off = this.offsets(this.wrapped.get(line));
         double x = mx - (this.cx + 4);
         int col = off.length - 1;

         for (int i = 0; i < off.length - 1; i++) {
            if (x < (off[i] + off[i + 1]) / 2.0) {
               col = i;
               break;
            }
         }

         return new int[]{line, col};
      }
   }

   private void selectWord(int[] hit) {
      int[] cps = this.wrapped.get(hit[0]).cps();
      int s = Math.min(hit[1], cps.length);
      int e = s;

      while (s > 0 && !Character.isWhitespace(cps[s - 1])) {
         s--;
      }

      while (e < cps.length && !Character.isWhitespace(cps[e])) {
         e++;
      }

      this.selA = new int[]{hit[0], s};
      this.selB = new int[]{hit[0], e};
   }

   private boolean hasSelection() {
      return tab == 0
         && this.selA != null
         && this.selB != null
         && (this.selA[0] != this.selB[0] || this.selA[1] != this.selB[1])
         && this.selA[0] < this.wrapped.size()
         && this.selB[0] < this.wrapped.size();
   }

   private void copySelection() {
      boolean swap = this.selA[0] > this.selB[0] || this.selA[0] == this.selB[0] && this.selA[1] > this.selB[1];
      int[] a = swap ? this.selB : this.selA;
      int[] b = swap ? this.selA : this.selB;
      StringBuilder sb = new StringBuilder();

      for (int i = a[0]; i <= b[0]; i++) {
         int[] cps = this.wrapped.get(i).cps();
         int from = Math.min(i == a[0] ? a[1] : 0, cps.length);
         int to = Math.min(i == b[0] ? b[1] : cps.length, cps.length);
         if (to > from) {
            sb.append(new String(cps, from, to - from));
         }

         if (i < b[0]) {
            sb.append(this.wrapped.get(i + 1).start() ? "\n" : " ");
         }
      }

      this.field_22787.field_1774.method_1455(sb.toString());
      this.copiedAt = System.currentTimeMillis();
   }

   private void gui(class_332 c, int mx, int my) {
      if (tab == 2) {
         ProxyTab.render(this, c, this.field_22793, this.ax, this.ay, this.aw, this.ah, mx, my);
      } else {
         this.hots.clear();
         this.hoveredSlot = -1;
         this.hoveredStack = class_1799.field_8037;
         Draw.box(c, this.ax, this.ay, this.aw, this.ah, -16250354, -14275269);
         Bot bot = bot();
         if (!online()) {
            this.center(c, "Bot nie jest na serwerze.", "Wyślij bota, a tutaj zobaczysz jego ekwipunek i otwarte GUI.", this.ax, this.ay, this.aw, this.ah);
         } else {
            Bot.Inventory inv = bot.inventory();
            if (inv.registries() == null) {
               this.center(
                  c, "Podgląd ekwipunku niedostępny.", "Nie udało się wczytać rejestrów serwera - szczegóły w konsoli.", this.ax, this.ay, this.aw, this.ah
               );
            } else {
               c.method_44379(this.ax + 1, this.ay + 1, this.ax + this.aw - 1, this.ay + this.ah - 1);
               Bot.Window w = inv.window();
               FontHook.draw(c, this.field_22793, w != null ? "OTWARTE GUI" : "BRAK OTWARTEGO GUI", this.leftX + 1, this.ay + 4, -10919566, false);
               class_1799[] shown = w != null && w.slots() != null ? w.slots() : inv.player();
               int playerBase = w != null && w.slots() != null ? w.slots().length - 36 : 9;
               if (w != null) {
                  class_2960 typeId = class_7923.field_41187.method_10221(w.type());
                  class_2561 wt = class_2561.method_43473().method_10852(w.title());
                  if (wt.getString().isBlank()) {
                     FontHook.draw(c, this.field_22793, "(bez tytułu)", this.leftX + 1, this.ay + 17, -7629657, false);
                  } else {
                     c.method_51430(
                        this.field_22793, (class_5481)FontHook.wrap(this.field_22793, wt, 162).getFirst(), this.leftX + 1, this.ay + 17, -1512205, false
                     );
                  }

                  if (typeId != null) {
                     FontHook.draw(c, this.field_22793, typeId.method_12832(), this.leftX + 1, this.ay + 28, -10919566, false);
                  }

                  if (w.slots() == null) {
                     FontHook.draw(c, this.field_22793, "Wczytywanie zawartości...", this.leftX + 1, this.ay + 44, -7629657, false);
                  } else {
                     int n = Math.max(0, w.slots().length - 36);
                     int cols = n % 9 == 0 ? 9 : Math.min(n, 9);

                     for (int i = 0; i < n; i++) {
                        this.slot(c, mx, my, this.leftX + i % cols * 18, this.ay + 40 + i / cols * 18, i, w.slots()[i], false);
                     }
                  }
               } else {
                  FontHook.draw(c, this.field_22793, "Bot nie ma otwartego okna.", this.leftX + 1, this.ay + 17, -7629657, false);
                  FontHook.draw(c, this.field_22793, "Zbroja i druga ręka", this.leftX + 1, this.ay + 34, -10919566, false);

                  for (int i = 0; i < 4; i++) {
                     this.slot(c, mx, my, this.leftX + i * 18, this.ay + 45, 5 + i, inv.player()[5 + i], false);
                  }

                  this.slot(c, mx, my, this.leftX + 72 + 8, this.ay + 45, 45, inv.player()[45], false);
                  FontHook.draw(c, this.field_22793, "Craftowanie 2x2", this.leftX + 1, this.ay + 70, -10919566, false);

                  for (int i = 0; i < 4; i++) {
                     this.slot(c, mx, my, this.leftX + i % 2 * 18, this.ay + 81 + i / 2 * 18, 1 + i, inv.player()[1 + i], false);
                  }

                  FontHook.draw(c, this.field_22793, "→", this.leftX + 36 + 6, this.ay + 81 + 13, -7629657, false);
                  this.slot(c, mx, my, this.leftX + 36 + 20, this.ay + 81 + 9, 0, inv.player()[0], false);
               }

               FontHook.draw(c, this.field_22793, "EKWIPUNEK BOTA", this.rightX + 1, this.ay + 4, -10919566, false);

               for (int i = 0; i < 27; i++) {
                  this.slot(c, mx, my, this.rightX + i % 9 * 18, this.ay + 16 + i / 9 * 18, playerBase + i, shown[playerBase + i], false);
               }

               int hotY = this.ay + 16 + 54 + 4;

               for (int i = 0; i < 9; i++) {
                  this.slot(c, mx, my, this.rightX + i * 18, hotY, playerBase + 27 + i, shown[playerBase + 27 + i], i == inv.selected());
               }

               int selY = hotY + 18 + 2;

               for (int i = 0; i < 9; i++) {
                  int x = this.rightX + i * 18 + 1;
                  boolean on = i == inv.selected();
                  boolean hover = mx >= x && mx < x + 18 - 2 && my >= selY && my < selY + 10;
                  Draw.box(c, x, selY, 16, 10, on ? -13643391 : (hover ? -15196630 : -15986924), on ? -13643391 : -14275269);
                  String d = String.valueOf(i + 1);
                  FontHook.draw(c, this.field_22793, d, x + (16 - FontHook.width(this.field_22793, d)) / 2, selY + 1, on ? -16379124 : -7629657, false);
                  this.hots.add(new BotScreen.Hot(x, selY, 16, 10, i, 1));
               }

               class_1799 held = inv.player()[36 + inv.selected()];
               if (this.midW >= 84) {
                  FontHook.draw(
                     c, this.field_22793, "W RĘCE", this.midX + (this.midW - FontHook.width(this.field_22793, "W RĘCE")) / 2, this.ay + 4, -10919566, false
                  );
                  int bx = this.midX + (this.midW - 36) / 2;
                  Draw.box(c, bx, this.ay + 16, 36, 36, -15986924, inv.using() ? -865972 : -14275269);
                  if (!held.method_7960()) {
                     c.method_51448().method_22903();
                     c.method_51448().method_46416(bx + 2, this.ay + 18, 0.0F);
                     c.method_51448().method_22905(2.0F, 2.0F, 1.0F);
                     c.method_51427(held, 0, 0);
                     c.method_51431(this.field_22793, held, 0, 0);
                     c.method_51448().method_22909();
                  }

                  String name = held.method_7960() ? "pusta ręka" : held.method_7964().getString();
                  name = Draw.trim(this.field_22793, name, this.midW);
                  FontHook.draw(
                     c,
                     this.field_22793,
                     name,
                     this.midX + (this.midW - FontHook.width(this.field_22793, name)) / 2,
                     this.ay + 55,
                     held.method_7960() ? -10919566 : -1512205,
                     false
                  );
               } else {
                  String name = "W ręce: " + (held.method_7960() ? "nic" : held.method_7964().getString());
                  FontHook.draw(c, this.field_22793, Draw.trim(this.field_22793, name, 162), this.rightX + 1, selY + 13, -7629657, false);
               }

               if (!inv.cursor().method_7960()) {
                  String s = "Na kursorze: " + inv.cursor().method_7964().getString() + " (kliknij obok, by wyrzucić)";
                  FontHook.draw(c, this.field_22793, Draw.trim(this.field_22793, s, this.aw - 12), this.ax + 5, this.ay + this.ah - 12, -865972, false);
               }

               c.method_44380();
            }
         }
      }
   }

   private void slot(class_332 c, int mx, int my, int x, int y, int index, class_1799 stack, boolean selected) {
      boolean hover = mx >= x && mx < x + 18 && my >= y && my < y + 18;
      Draw.box(c, x, y, 18, 18, hover ? -15196630 : -15986924, selected ? -13643391 : -14275269);
      if (!stack.method_7960()) {
         c.method_51427(stack, x + 1, y + 1);
         c.method_51431(this.field_22793, stack, x + 1, y + 1);
      }

      if (hover) {
         this.hoveredSlot = index;
         this.hoveredStack = stack;
      }

      this.hots.add(new BotScreen.Hot(x, y, 18, 18, index, 0));
   }

   public static void tboty$add(BotScreen var0, int var1, int var2, int var3, int var4, float var5) {
      var0.tiles.add(new BotScreen.Tile(var1, var2, var3, var4, var5));
   }

   public static void tboty$tile(BotScreen var0, class_332 var1, int var2, int var3, int var4) {
      var0.tile(var1, var2, var3, var4);
   }

   public static int tboty$tileAt(BotScreen var0, double var1, double var3) {
      return var0.tileAt(var1, var3);
   }

   public static List tboty$tiles(BotScreen var0) {
      return var0.tiles;
   }

   public static List tboty$nicks(BotScreen var0) {
      return var0.nickFields;
   }

   public static Object tboty$main(BotScreen var0) {
      return var0.main;
   }

   public static int tboty$tab() {
      return tab;
   }

   public static void tboty$rebuild(BotScreen var0) {
      var0.rebuild = true;
      var0.method_25393();
   }

   public static void tboty$addChild(BotScreen var0, class_364 var1) {
      var0.method_37063((net.minecraft.class_339) var1);
   }

   public static int tboty$tileY(BotScreen var0, int var1) {
      return var0.tiles.get(var1).y();
   }

   public static int tboty$tileH(BotScreen var0, int var1) {
      return var0.tiles.get(var1).h();
   }

   private static final class Cache {
      Bot bot;
      int version = -1;
      int width = -1;
      List<BotScreen.WLine> lines = List.of();
   }

   private record Entry(long time, int bot, class_2561 text) {
   }

   private record Hot(int x, int y, int w, int h, int slot, int kind) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private record Tile(int x, int y, int w, int h, float scale) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }

      int textY() {
         return this.y + 16;
      }

      int textH() {
         return this.h - 16;
      }
   }

   private record WLine(class_5481 text, int[] cps, boolean start) {
   }
}
