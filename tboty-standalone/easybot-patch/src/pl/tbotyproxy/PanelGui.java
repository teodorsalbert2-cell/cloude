package pl.tbotyproxy;

import java.io.InputStream;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.class_1713;
import net.minecraft.class_1799;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_3298;
import net.minecraft.class_7923;
import pl.easybot.EasyBotClient;
import pl.easybot.bot.Bot;

/**
 * Zakładka "GUI bota" w panelu (localhost:25599): ekwipunek i otwarte okno serwera wybranego bota,
 * klikanie w sloty jak w grze (LPM, PPM, Shift, środkowy, 1-9, Q, F, dwuklik), ikony z tekstur gry.
 */
public final class PanelGui {
   private static final Map<String, String> ICONS = new ConcurrentHashMap<>();

   private PanelGui() {
   }

   // ------------------------------------------------------------------ wątek gry

   private static <T> T onGame(Supplier<T> s) throws Exception {
      CompletableFuture<T> f = new CompletableFuture<>();
      class_310.method_1551().execute(() -> {
         try {
            f.complete(s.get());
         } catch (Throwable t) {
            f.completeExceptionally(t);
         }
      });
      return f.get(3, TimeUnit.SECONDS);
   }

   private static Bot bot(int slot) {
      return slot >= 0 && slot < EasyBotClient.bots.length ? EasyBotClient.bots[slot] : null;
   }

   // ------------------------------------------------------------------ stan

   public static String state(int slot) throws Exception {
      return onGame(() -> {
         Bot b = bot(slot);
         StringBuilder sb = new StringBuilder(8192).append('{');
         boolean online = b != null && b.state() == Bot.State.PLAY;
         sb.append("\"online\":").append(online);
         if (!online) {
            return sb.append('}').toString();
         }
         Bot.Inventory inv = b.inventory();
         Bot.Window w = inv.window();
         sb.append(",\"sel\":").append(inv.selected()).append(",\"using\":").append(inv.using());
         sb.append(",\"cursor\":");
         item(sb, inv.cursor());
         sb.append(",\"player\":");
         items(sb, inv.player());
         if (w != null) {
            sb.append(",\"win\":{\"title\":").append(js(w.title() == null ? "" : w.title().getString()));
            class_2960 type = class_7923.field_41187.method_10221(w.type());
            sb.append(",\"type\":").append(js(type == null ? "" : type.method_12832()));
            sb.append(",\"slots\":");
            if (w.slots() == null) {
               sb.append("null");
            } else {
               items(sb, w.slots());
            }
            sb.append('}');
         }
         return sb.append('}').toString();
      });
   }

   private static void items(StringBuilder sb, class_1799[] a) {
      sb.append('[');
      for (int i = 0; i < a.length; i++) {
         if (i > 0) {
            sb.append(',');
         }
         item(sb, a[i]);
      }
      sb.append(']');
   }

   private static void item(StringBuilder sb, class_1799 s) {
      if (s == null || s.method_7960()) {
         sb.append("null");
         return;
      }
      String id = class_7923.field_41178.method_10221(s.method_7909()).toString();
      sb.append('[').append(js(id)).append(',').append(s.method_7947()).append(',').append(js(s.method_7964().getString()))
         .append(',').append(s.method_7958() ? 1 : 0).append(']');
   }

   // ------------------------------------------------------------------ ikony (tekstury z gry, także z paczki serwera)

   public static String icons(String ids) throws Exception {
      StringBuilder sb = new StringBuilder("{");
      boolean first = true;
      for (String id : ids.split(",")) {
         id = id.strip();
         if (id.isEmpty() || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || id.length() > 120) {
            continue;
         }
         String key = id;
         String url = ICONS.get(key);
         if (url == null) {
            url = onGame(() -> load(key));
            ICONS.put(key, url);
         }
         sb.append(first ? "" : ",").append(js(key)).append(':').append(js(url));
         first = false;
      }
      return sb.append('}').toString();
   }

   private static byte[] res(String ns, String file) {
      try {
         Optional<class_3298> r = class_310.method_1551().method_1478().method_14486(class_2960.method_60655(ns, file));
         if (r.isPresent()) {
            try (InputStream in = r.get().method_14482()) {
               return in.readAllBytes();
            }
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** Wycinek tekstury (np. twarz z tekstury moba) powiększony do 32x32, z odbiciem w pionie dla skrzyń. */
   private static String crop(String file, int[][] parts, int w, int h) {
      try {
         byte[] b = res("minecraft", file);
         if (b == null) {
            return null;
         }
         java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(b));
         int k = src.getWidth() / 64; // paczki HD
         java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w * k, h * k, java.awt.image.BufferedImage.TYPE_INT_ARGB);
         for (int[] q : parts) { // x, y, w, h, dx, dy, flip
            for (int y = 0; y < q[3] * k; y++) {
               for (int x = 0; x < q[2] * k; x++) {
                  int sy = q[6] == 1 ? q[1] * k + q[3] * k - 1 - y : q[1] * k + y;
                  out.setRGB(q[4] * k + x, q[5] * k + y, src.getRGB(q[0] * k + x, sy));
               }
            }
         }
         java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
         javax.imageio.ImageIO.write(out, "png", o);
         return "data:image/png;base64," + Base64.getEncoder().encodeToString(o.toByteArray());
      } catch (Throwable t) {
         return null;
      }
   }

   private static String special(String path) {
      int[][] face = {{8, 8, 8, 8, 0, 0, 0}};
      switch (path) {
         case "player_head": return crop("textures/entity/player/wide/steve.png", face, 8, 8);
         case "zombie_head": return crop("textures/entity/zombie/zombie.png", face, 8, 8);
         case "skeleton_skull": return crop("textures/entity/skeleton/skeleton.png", face, 8, 8);
         case "wither_skeleton_skull": return crop("textures/entity/skeleton/wither_skeleton.png", face, 8, 8);
         case "creeper_head": return crop("textures/entity/creeper/creeper.png", face, 8, 8);
         case "piglin_head": return crop("textures/entity/piglin/piglin.png", face, 8, 8);
         case "chest": case "trapped_chest": case "ender_chest": {
            String t = path.equals("chest") ? "normal" : path.equals("trapped_chest") ? "trapped" : "ender";
            return crop("textures/entity/chest/" + t + ".png", new int[][]{{42, 14, 14, 5, 0, 0, 1}, {42, 33, 14, 10, 0, 4, 1}, {4, 1, 2, 4, 6, 2, 1}}, 14, 14);
         }
         default:
      }
      if (path.endsWith("_bed") || path.endsWith("_banner") || path.endsWith("_carpet")) {
         String color = path.substring(0, path.lastIndexOf('_'));
         byte[] b = res("minecraft", "textures/block/" + color + "_wool.png");
         if (b != null) {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(b);
         }
      }
      return null;
   }

   private static String load(String id) {
      int c = id.indexOf(':');
      String ns = id.substring(0, c), path = id.substring(c + 1);
      if (ns.equals("minecraft")) {
         String sp = special(path);
         if (sp != null) {
            return sp;
         }
      }
      String[] tries = {"item/" + path, "block/" + path, "block/" + path + "_front", "block/" + path + "_side", "block/" + path + "_top",
         "block/" + path.replace("_block", ""), "item/" + path + "_00", "item/" + path + "_standby"};
      for (String t : tries) {
         try {
            Optional<class_3298> r = class_310.method_1551().method_1478().method_14486(class_2960.method_60655(ns, "textures/" + t + ".png"));
            if (r.isPresent()) {
               try (InputStream in = r.get().method_14482()) {
                  return "data:image/png;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
               }
            }
         } catch (Throwable ignored) {
         }
      }
      return "";
   }

   // ------------------------------------------------------------------ akcje

   public static String action(String name, Map<String, String> p) throws Exception {
      int slot = PanelServer.clampInt(p.getOrDefault("slot", "-1"), -1, -1, EasyBotClient.bots.length - 1);
      int n = PanelServer.clampInt(p.getOrDefault("n", "0"), 0, -999, 200);
      int btn = PanelServer.clampInt(p.getOrDefault("b", "0"), 0, 0, 40);
      int mode = PanelServer.clampInt(p.getOrDefault("m", "0"), 0, 0, 6);
      return onGame(() -> {
         Bot b = bot(slot);
         if (b == null || b.state() != Bot.State.PLAY) {
            return "Bot nie jest na serwerze";
         }
         switch (name) {
            case "guiClick" -> {
               class_1713 type = switch (mode) {
                  case 1 -> class_1713.field_7794;
                  case 2 -> class_1713.field_7791;
                  case 3 -> class_1713.field_7796;
                  case 4 -> class_1713.field_7795;
                  case 6 -> class_1713.field_7793;
                  default -> class_1713.field_7790;
               };
               b.click(n, btn, type);
            }
            case "guiClose" -> b.closeWindow();
            case "guiSelect" -> b.select(Math.max(0, Math.min(8, n)));
            case "guiUse" -> b.useItem();
            case "guiSwing" -> b.swing();
            case "guiHold" -> b.holdUse(!b.inventory().using());
            case "guiDrop" -> b.drop("1".equals(p.get("all")));
            case "guiThrowAll" -> b.throwAll();
            default -> {
               return "Nieznana akcja";
            }
         }
         return "";
      });
   }

   static String js(String s) {
      if (s == null) {
         return "null";
      }
      StringBuilder b = new StringBuilder(s.length() + 2).append('"');
      for (char c : s.toCharArray()) {
         switch (c) {
            case '"' -> b.append("\\\"");
            case '\\' -> b.append("\\\\");
            case '\n' -> b.append("\\n");
            case '\r' -> b.append("\\r");
            case '<' -> b.append("\\u003c");
            default -> {
               if (c < 32) {
                  b.append(String.format("\\u%04x", (int) c));
               } else {
                  b.append(c);
               }
            }
         }
      }
      return b.append('"').toString();
   }

   // ------------------------------------------------------------------ strona

   public static String inject(String html) {
      try {
         html = html.replace("<button id=\"t-proxy\" onclick=\"tab('proxy')\">Proxy</button>",
            "<button id=\"t-gui\" onclick=\"tab('gui')\">GUI bota</button><button id=\"t-proxy\" onclick=\"tab('proxy')\">Proxy</button>");
         html = html.replace("for(const x of['bots','proxy'])", "for(const x of['bots','gui','proxy'])");
         html = html.replace("if(t==='proxy')loadP()}", "if(t==='proxy')loadP();if(t==='gui')loadG()}");
         html = html.replace("<section id=\"proxy\" class=\"tab\">", SECTION + "<section id=\"proxy\" class=\"tab\">");
         html = html.replace("</script></body></html>", SCRIPT + LAN + "</script></body></html>");
      } catch (Throwable ignored) {
      }
      return html;
   }

   private static final String SECTION = """
<section id="gui" class="tab">
<style>
.gwrap{display:flex;gap:28px;flex-wrap:wrap;align-items:flex-start}.gcol{min-width:200px}
.ghd{color:var(--dim);font-size:12px;text-transform:uppercase;margin:6px 0}
.grid{display:grid;grid-template-columns:repeat(9,40px);gap:3px}.grid.c2{grid-template-columns:repeat(2,40px)}
.sl{width:40px;height:40px;background:var(--card);border:1px solid var(--line);border-radius:4px;position:relative;cursor:pointer;user-select:none}
.sl:hover{border-color:var(--acc);background:#1f2a3d}.sl.sel{border-color:var(--ok)}
.sl i{position:absolute;inset:4px;background-size:32px auto;background-repeat:no-repeat;image-rendering:pixelated}
.sl.gl i{filter:drop-shadow(0 0 3px #b98cff)}
.sl b{position:absolute;right:3px;bottom:1px;font-size:12px;text-shadow:1px 1px 0 #000}
.sl u{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;text-decoration:none;color:var(--dim);font-size:11px;overflow:hidden}
.hk{display:grid;grid-template-columns:repeat(9,40px);gap:3px;margin-top:3px}.hk button{padding:2px 0;font-size:12px}.hk button.on{border-color:var(--ok);color:var(--ok)}
#gTitle{font-weight:600;margin:2px 0}#gHint{margin-top:8px}
</style>
<div class="bar"><select id="gBot" onchange="gSlot=+this.value;loadG()"></select>
<button onclick="gAct('guiSwing')">LPM</button><button onclick="gAct('guiUse')">PPM</button>
<button id="gHoldB" onclick="gAct('guiHold')">Trzymaj PPM</button>
<button onclick="gAct('guiDrop',{all:0})">Wyrzuć (Q)</button><button onclick="gAct('guiDrop',{all:1})">Wyrzuć stack</button>
<button class="stop" onclick="if(confirm('Wyrzucić cały ekwipunek tego bota?'))gAct('guiThrowAll')">Wyrzuć całe eq</button>
<button id="gCloseB" onclick="gAct('guiClose')">Zamknij GUI</button>
<span id="gCur" class="dim"></span></div>
<div id="gOff" class="dim">Wybierz bota, który jest na serwerze.</div>
<div class="gwrap" id="gMain">
<div class="gcol"><div class="ghd" id="gLeftHd">Otwarte GUI</div><div id="gTitle"></div><div class="dim" id="gType"></div><div id="gLeft"></div></div>
<div class="gcol"><div class="ghd">Ekwipunek bota</div><div class="grid" id="gInv"></div><div style="height:6px"></div><div class="grid" id="gHot"></div><div class="hk" id="gKeys"></div></div>
</div>
<div class="dim" id="gHint">LPM - klik · PPM - połowa / jeden · Shift+klik - szybkie przenoszenie · środkowy - kopia (kreatyw) · dwuklik - zbierz wszystkie · najedź na slot i: 1-9 zamiana z paskiem, F druga ręka, Q wyrzuć (Ctrl+Q stack) · klik poza slotami wyrzuca trzymany przedmiot</div>
</section>
""";

   /** W nagłówku panelu: adres do wpisania na innym komputerze w tej samej sieci. */
   private static final String LAN = """
(async()=>{try{const j=await(await fetch('/api/lan')).json();if(!j.lan||!j.urls.length)return;const h=document.querySelector('header');const nav=h.querySelector('nav');
 const sp=document.createElement('span');sp.className='pill';sp.title='Wpisz ten adres w przeglądarce na innym komputerze w tej samej sieci (Wi-Fi / LAN)';
 sp.innerHTML='z innego komputera: <b>'+j.urls.map(esc).join('</b> / <b>')+'</b>';h.insertBefore(sp,nav)}catch(e){}})();
""";

   private static final String SCRIPT = """
// ===== GUI bota =====
let G=null,gSlot=-1,gHover=-1,gLast=-1,gLastT=0;const IC={};const icWant=new Set();
async function gAct(a,p={}){if(gSlot<0)return;const j=await act(a,Object.assign({slot:gSlot},p));setTimeout(loadG,150);return j}
function gBots(){if(!S)return;const sel=$('gBot');const opts=S.bots.map(x=>'<option value="'+x.slot+'">'+(x.slot+1)+'. '+esc(x.nick||'Bot '+(x.slot+1))+(cls(x.state)==='ONLINE'?'':' ('+esc(NAMES[x.state]||x.state)+')')+'</option>').join('');
 if(sel.dataset.h!==opts){sel.innerHTML=opts;sel.dataset.h=opts}
 if(gSlot<0||!S.bots.some(x=>x.slot===gSlot)){const on=S.bots.find(x=>cls(x.state)==='ONLINE');gSlot=on?on.slot:(S.bots[0]?S.bots[0].slot:-1)}sel.value=gSlot}
async function loadG(){if(cur!=='gui')return;gBots();if(gSlot<0)return;try{const r=await fetch('/api/gui?slot='+gSlot);G=await r.json();await gIcons();drawG()}catch(e){}}
async function gIcons(){const need=[];const add=it=>{if(it&&!(it[0] in IC))need.push(it[0])};if(!G||!G.online)return;
 (G.player||[]).forEach(add);if(G.win&&G.win.slots)G.win.slots.forEach(add);add(G.cursor);
 const u=[...new Set(need)];if(!u.length)return;try{const r=await fetch('/api/icons?ids='+encodeURIComponent(u.join(',')));Object.assign(IC,await r.json())}catch(e){}}
function sl(it,idx,sel){const ic=it?IC[it[0]]:'';const short=it?esc(it[0].split(':')[1].replace(/_/g,' ').slice(0,10)):'';
 return '<div class="sl'+(sel?' sel':'')+(it&&it[3]?' gl':'')+'" data-i="'+idx+'" title="'+(it?esc(it[2])+'\\n'+esc(it[0]):'')+'">'+(it?(ic?'<i style="background-image:url('+ic+')"></i>':'<u>'+short+'</u>')+(it[1]>1?'<b>'+it[1]+'</b>':''):'')+'</div>'}
function drawG(){const on=G&&G.online;$('gOff').style.display=on?'none':'block';$('gMain').style.display=on?'flex':'none';if(!on){$('gCur').textContent='';return}
 const w=G.win,shown=w&&w.slots?w.slots:G.player,base=w&&w.slots?w.slots.length-36:9;
 $('gCloseB').disabled=!w;$('gHoldB').classList.toggle('afk-on',!!G.using);
 $('gCur').textContent=G.cursor?'Trzymany (kursor): '+G.cursor[2]+(G.cursor[1]>1?' ×'+G.cursor[1]:''):'';
 if(w){$('gLeftHd').textContent='Otwarte GUI';$('gTitle').textContent=w.title||'(bez tytułu)';$('gType').textContent=w.type||'';
  if(!w.slots){$('gLeft').innerHTML='<span class="dim">Wczytywanie zawartości...</span>'}else{const n=Math.max(0,w.slots.length-36);const cols=n%9===0?9:Math.min(n,9);let h='<div class="grid" style="grid-template-columns:repeat('+cols+',40px)">';for(let i=0;i<n;i++)h+=sl(w.slots[i],i);$('gLeft').innerHTML=h+'</div>'}}
 else{$('gLeftHd').textContent='Brak otwartego GUI';$('gTitle').textContent='';$('gType').textContent='Bot nie ma otwartego okna.';
  let h='<div class="ghd">Zbroja i druga ręka</div><div class="grid" style="grid-template-columns:repeat(5,40px)">';for(let i=0;i<4;i++)h+=sl(G.player[5+i],5+i);h+=sl(G.player[45],45)+'</div>';
  h+='<div class="ghd">Craftowanie 2x2</div><div style="display:flex;gap:10px;align-items:center"><div class="grid c2">';for(let i=0;i<4;i++)h+=sl(G.player[1+i],1+i);h+='</div><span class="dim">→</span>'+sl(G.player[0],0)+'</div>';$('gLeft').innerHTML=h}
 let a='';for(let i=0;i<27;i++)a+=sl(shown[base+i],base+i);$('gInv').innerHTML=a;
 let b='';for(let i=0;i<9;i++)b+=sl(shown[base+27+i],base+27+i,i===G.sel);$('gHot').innerHTML=b;
 let k='';for(let i=0;i<9;i++)k+='<button class="'+(i===G.sel?'on':'')+'" onclick="gAct(\\'guiSelect\\',{n:'+i+'})">'+(i+1)+'</button>';$('gKeys').innerHTML=k}
function gClick(e){const s=e.target.closest('.sl');const inGui=e.target.closest('#gui');if(!inGui||cur!=='gui'||!G||!G.online)return;
 if(!s){if(G.cursor&&e.target.closest('.gwrap')&&e.button<=1&&e.type==='mousedown'){gAct('guiClick',{n:-999,b:e.button===2?1:0,m:0})}return}
 if(e.type!=='mousedown')return;e.preventDefault();const i=+s.dataset.i,now=Date.now();
 const dbl=e.button===0&&i===gLast&&now-gLastT<250;gLast=i;gLastT=now;
 if(e.button===1)gAct('guiClick',{n:i,b:2,m:3});else if(e.shiftKey)gAct('guiClick',{n:i,b:e.button===2?1:0,m:1});
 else if(dbl&&G.cursor)gAct('guiClick',{n:i,b:0,m:6});else gAct('guiClick',{n:i,b:e.button===2?1:0,m:0})}
document.addEventListener('mousedown',gClick);document.addEventListener('contextmenu',e=>{if(cur==='gui'&&e.target.closest('#gui .gwrap'))e.preventDefault()});
document.addEventListener('mouseover',e=>{const s=e.target.closest&&e.target.closest('#gui .sl');gHover=s?+s.dataset.i:-1});
document.addEventListener('keydown',e=>{if(cur!=='gui'||gHover<0||/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName))return;
 if(e.key>='1'&&e.key<='9'){gAct('guiClick',{n:gHover,b:+e.key-1,m:2});e.preventDefault()}
 else if(e.key==='q'||e.key==='Q'){gAct('guiClick',{n:gHover,b:e.ctrlKey?1:0,m:4});e.preventDefault()}
 else if(e.key==='f'||e.key==='F'){gAct('guiClick',{n:gHover,b:40,m:2});e.preventDefault()}});
setInterval(()=>{if(cur==='gui')loadG()},700);
""";
}
