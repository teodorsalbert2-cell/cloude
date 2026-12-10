package pl.tbotyproxy;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.fabricmc.api.ClientModInitializer;
import pl.easybot.EasyBotClient;
import pl.easybot.bot.Bot;

public final class PanelServer implements ClientModInitializer {
   public static final int PORT = 25599;
   private static ServerSocket server;
   private static final ExecutorService POOL = Executors.newFixedThreadPool(4, var0 -> {
      Thread var1 = new Thread(var0, "TBoty-Panel");
      var1.setDaemon(true);
      return var1;
   });
   private static Method timeM;
   private static Executor game;
   private static Field queuedF;
   private static Method textM;
   private static Method getStringM;
   private static boolean getStringTried;
   private static final String PAGE = "<!DOCTYPE html>\n<html lang=\"pl\"><head><meta charset=\"utf-8\"><title>TBoty</title>\n<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n<style>\n:root{--bg:#0f1115;--card:#171a21;--line:#262a33;--txt:#e6e8ec;--dim:#8b92a0;--ok:#3ccf7a;--warn:#f0b43c;--bad:#ef5a5a;--acc:#5aa2ff}\n*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--txt);font:14px/1.4 system-ui,Segoe UI,sans-serif}\nheader{display:flex;flex-wrap:wrap;gap:10px;align-items:center;padding:12px 18px;border-bottom:1px solid var(--line);position:sticky;top:0;background:var(--bg);z-index:3}\nh1{font-size:18px;margin:0 8px 0 0}.pill{background:var(--card);border:1px solid var(--line);border-radius:999px;padding:4px 12px;color:var(--dim)}\n.pill b{color:var(--txt)}.pill.ok b{color:var(--ok)}.pill.warn b{color:var(--warn)}.pill.bad b{color:var(--bad)}\nnav{display:flex;gap:4px;margin-left:auto}nav button{border-radius:8px}nav button.on{background:#1f2a3d;border-color:var(--acc)}\nmain{padding:14px 18px}.bar{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:10px;align-items:center}\nbutton,input,select,textarea{font:inherit;color:var(--txt);background:var(--card);border:1px solid var(--line);border-radius:8px;padding:7px 12px}\nbutton{cursor:pointer}button:hover{border-color:var(--acc)}button.go{background:#1d3a26;border-color:#2c6b40}button.stop{background:#3a1d1d;border-color:#6b2c2c}\nbutton.afk-on{background:#1d3a26;border-color:var(--ok)}\ninput[type=number]{width:72px}input.chat{flex:1;min-width:200px}.dim{color:var(--dim)}\ntable{width:100%;border-collapse:collapse;background:var(--card);border:1px solid var(--line);border-radius:10px;overflow:hidden}\nth,td{padding:7px 10px;border-bottom:1px solid var(--line);text-align:left;white-space:nowrap}th{color:var(--dim);font-weight:500;font-size:12px;text-transform:uppercase}\ntd.last{white-space:normal;color:var(--dim);max-width:420px;font-size:13px}tr:last-child td{border-bottom:0}\ntbody tr.click{cursor:pointer}tbody tr.click:hover{background:#1c2029}\n.st{display:inline-flex;align-items:center;gap:6px}.dot{width:8px;height:8px;border-radius:50%;background:var(--dim)}\n.ONLINE .dot{background:var(--ok)}.OFFLINE .dot{background:var(--bad)}.CONN .dot{background:var(--warn)}\n.sbad{color:var(--bad)}td button{padding:3px 9px;font-size:12px}#msg{color:var(--acc);min-height:20px;margin-bottom:6px}\n#err{display:none;background:#3a1d1d;border:1px solid #6b2c2c;padding:10px;border-radius:8px;margin-bottom:12px}\n#bc{display:none;background:#1f2a3d;border:1px solid #2c4a7a;padding:8px 12px;border-radius:8px;margin-bottom:10px;align-items:center;gap:10px}\n.card{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:14px;margin-bottom:12px}\n.card h3{margin:0 0 10px;font-size:14px}.grid{display:flex;flex-wrap:wrap;gap:14px;align-items:center}\ntextarea{width:100%;min-height:110px;font-family:Consolas,monospace;font-size:13px}\nlabel{display:inline-flex;gap:6px;align-items:center}\n#modal{display:none;position:fixed;inset:0;background:#000a;z-index:9;align-items:center;justify-content:center}\n#modal .win{width:min(1000px,94vw);height:min(720px,90vh);background:var(--card);border:1px solid var(--line);border-radius:12px;display:flex;flex-direction:column}\n#modal .top{display:flex;gap:12px;align-items:center;padding:12px 14px;border-bottom:1px solid var(--line)}\n#con{flex:1;overflow:auto;padding:10px 14px;font-family:Consolas,monospace;font-size:13px;background:#0b0d11;white-space:pre-wrap;word-break:break-word}\n#con .t{color:#5d6472;margin-right:8px}#modal .bot{display:flex;gap:8px;padding:10px 14px;border-top:1px solid var(--line)}\n.tab{display:none}.tab.on{display:block}\n</style></head><body>\n<header><h1>TBoty</h1>\n<span class=\"pill ok\">online <b id=\"on\">–</b></span><span class=\"pill warn\">łączy <b id=\"cn\">–</b></span>\n<span class=\"pill bad\">offline <b id=\"off\">–</b></span><span class=\"pill\">proxy <b id=\"px\">–</b></span>\n<span class=\"pill bad\">złe proxy <b id=\"bd\">–</b></span><span class=\"pill\">serwer <b id=\"addr\">–</b></span>\n<nav><button id=\"t-bots\" class=\"on\" onclick=\"tab('bots')\">Boty</button><button id=\"t-proxy\" onclick=\"tab('proxy')\">Proxy</button></nav></header>\n<main><div id=\"err\">Brak połączenia z grą – włącz Minecrafta z TBoty.</div>\n<div id=\"msg\"></div>\n\n<section id=\"bots\" class=\"tab on\">\n<div class=\"bar\"><button class=\"go\" onclick=\"act('launch')\">▶ Uruchom wszystkie</button>\n<button class=\"stop\" onclick=\"if(confirm('Rozłączyć wszystkie boty?'))act('stopAll')\">■ Rozłącz wszystkie</button>\n<button onclick=\"act('restartOffline')\">↻ Połącz rozłączone</button>\n<button id=\"afk\" onclick=\"act('afk')\">AFK: –</button>\n<span class=\"dim\" style=\"margin-left:6px\">Liczba botów</span><input type=\"number\" id=\"cnt\" min=\"1\">\n<button onclick=\"act('count',{n:cnt.value})\">Ustaw</button>\n<select id=\"flt\" onchange=\"draw()\"><option value=\"\">wszystkie</option><option value=\"ONLINE\">online</option><option value=\"OFFLINE\">offline</option><option value=\"CONN\">łączą się</option></select></div>\n<div class=\"bar\"><select id=\"to\"><option value=\"all\">wszystkie boty</option></select>\n<input class=\"chat\" id=\"txt\" placeholder=\"Wiadomość / komenda na czat, np. /spawn\" onkeydown=\"if(event.key==='Enter')sendChat()\">\n<span class=\"dim\">odstęp</span><input type=\"number\" id=\"gmin\" value=\"10\" min=\"0\"><span class=\"dim\">–</span><input type=\"number\" id=\"gmax\" value=\"15\" min=\"0\"><span class=\"dim\">s</span>\n<button onclick=\"sendChat()\">Wyślij</button></div>\n<div id=\"bc\"><span id=\"bcTxt\"></span><button class=\"stop\" onclick=\"act('cancelBroadcast')\">Zatrzymaj</button></div>\n<table><thead><tr><th>#</th><th>Nick</th><th>Stan</th><th>Online</th><th>Proxy</th><th>Status proxy</th><th>Ostatnia linia</th><th></th></tr></thead><tbody id=\"tb\"></tbody></table>\n<p class=\"dim\">Kliknij bota, żeby otworzyć jego konsolę.</p>\n</section>\n\n<section id=\"proxy\" class=\"tab\">\n<div class=\"card\"><h3>Ustawienia</h3><div class=\"grid\">\n<label>Botów na 1 proxy <input type=\"number\" id=\"pPer\" min=\"1\" max=\"50\"></label>\n<label>Typ <select id=\"pType\"><option>SOCKS5</option><option>SOCKS4</option><option>HTTP</option></select></label>\n<label><input type=\"checkbox\" id=\"pReq\"> Bez proxy bot nie wchodzi</label>\n<label><input type=\"checkbox\" id=\"pAuto\"> Zastępuj złe proxy</label>\n<label><input type=\"checkbox\" id=\"pReset\"> Łącz znowu po „Connection reset”</label>\n<button onclick=\"saveSettings()\">Zapisz</button></div>\n<p class=\"dim\" id=\"pPath\" style=\"margin:10px 0 0\"></p></div>\n<div class=\"card\"><h3>Dodaj proxy</h3>\n<textarea id=\"pText\" placeholder=\"ip:port:user:hasło – jedno na linię (np. lista z Webshare)\"></textarea>\n<div class=\"bar\" style=\"margin:8px 0 0\"><button class=\"go\" onclick=\"imp(false)\">Dodaj do listy</button>\n<button onclick=\"if(confirm('Zastąpić całą listę proxy?'))imp(true)\">Zastąp całą listę</button>\n<span style=\"flex:1\"></span>\n<button onclick=\"if(confirm('Wyczyścić listę złych proxy?'))act('clearBad').then(loadP)\">Wyczyść złe proxy</button>\n<button class=\"stop\" onclick=\"if(confirm('Usunąć WSZYSTKIE proxy?'))act('proxyClear').then(loadP)\">Usuń wszystkie proxy</button></div></div>\n<div class=\"bar\"><select id=\"pf\" onchange=\"drawP()\"><option value=\"\">wszystkie</option><option value=\"good\">dobre</option><option value=\"bad\">złe</option><option value=\"free\">wolne</option></select>\n<span class=\"dim\" id=\"pSum\"></span></div>\n<table><thead><tr><th>#</th><th>Proxy</th><th>Typ</th><th>Login</th><th>Stan</th><th>Używają</th><th></th></tr></thead><tbody id=\"ptb\"></tbody></table>\n</section></main>\n\n<div id=\"modal\" onclick=\"if(event.target===this)closeCon()\"><div class=\"win\">\n<div class=\"top\"><b id=\"cNick\"></b><span class=\"dim\" id=\"cInfo\"></span><span style=\"flex:1\"></span>\n<label class=\"dim\"><input type=\"checkbox\" id=\"cFollow\" checked> przewijaj</label>\n<button id=\"cBtn\"></button><button onclick=\"closeCon()\">✕</button></div>\n<div id=\"con\"></div>\n<div class=\"bot\"><input class=\"chat\" id=\"cTxt\" placeholder=\"Napisz jako ten bot, np. /spawn\" onkeydown=\"if(event.key==='Enter')conSend()\"><button onclick=\"conSend()\">Wyślij</button></div>\n</div></div>\n\n<script>\nlet S=null,P=null,cntTouched=false,perTouched=false,cur='bots',conSlot=-1,conLast='';\nconst $=id=>document.getElementById(id);\ncnt.addEventListener('input',()=>cntTouched=true);\nconst NAMES={PLAY:'online',CONNECTING:'łączy',LOGIN:'logowanie',CONFIG:'konfiguracja',OFFLINE:'offline',NONE:'nie uruchomiony'};\nfunction esc(s){return s==null?'':String(s).replace(/[&<>\"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;',\"'\":'&#39;'}[c]))}\nfunction dur(s){if(!s)return'';const h=Math.floor(s/3600),m=Math.floor(s%3600/60);return h?h+'h '+m+'m':m+'m '+(s%60)+'s'}\nfunction cls(st){return st==='PLAY'?'ONLINE':(st==='OFFLINE'||st==='NONE')?'OFFLINE':'CONN'}\nfunction tab(t){cur=t;for(const x of['bots','proxy']){$(x).classList.toggle('on',x===t);$('t-'+x).classList.toggle('on',x===t)}if(t==='proxy')loadP()}\nasync function load(){try{const r=await fetch('/api/state');S=await r.json();err.style.display='none';draw()}catch(e){err.style.display='block'}}\nfunction draw(){if(!S)return;on.textContent=S.online;cn.textContent=S.connecting;off.textContent=S.offline;\npx.textContent=S.proxies+' ('+S.perProxy+'/IP)';bd.textContent=S.bad;addr.textContent=S.address||'–';\nafk.textContent='AFK: '+(S.afk?'włączone':'wyłączone');afk.className=S.afk?'afk-on':'';\nif(!cntTouched)cnt.value=S.count;cnt.max=S.max;\nconst b=S.broadcast;if(b){bc.style.display='flex';bcTxt.textContent='Wysyłam „'+b.text+'”: '+b.sent+'/'+b.total+' – następny za '+b.next+' s'+(b.queue?' (w kolejce: '+b.queue+')':'')}else bc.style.display='none';\nconst f=flt.value,sel=to.value;let rows='',opts='<option value=\"all\">wszystkie boty</option>';\nfor(const x of S.bots){const c=cls(x.state);opts+='<option value=\"'+x.slot+'\"'+(sel==x.slot?' selected':'')+'>'+(x.slot+1)+'. '+esc(x.nick)+'</option>';\nif(f&&c!==f)continue;const stTxt=x.queued&&c!=='ONLINE'?'w kolejce':(NAMES[x.state]||x.state);\nrows+='<tr class=\"click\" onclick=\"openCon('+x.slot+')\"><td>'+(x.slot+1)+'</td><td>'+esc(x.nick)+'</td><td><span class=\"st '+c+'\"><span class=\"dot\"></span>'+esc(stTxt)+'</span></td><td>'+dur(x.online)+'</td><td>'+esc(x.proxy||'')+'</td><td class=\"'+(x.ok?'':'sbad')+'\">'+esc(x.status||'')+'</td><td class=\"last\">'+esc(x.last||'')+'</td><td>'+\n(c==='OFFLINE'?'<button onclick=\"event.stopPropagation();act(\\'start\\',{slot:'+x.slot+'})\">Połącz</button>':'<button onclick=\"event.stopPropagation();act(\\'stop\\',{slot:'+x.slot+'})\">Rozłącz</button>')+'</td></tr>'}\ntb.innerHTML=rows||'<tr><td colspan=\"8\" class=\"dim\">Brak botów</td></tr>';to.innerHTML=opts}\nasync function act(a,p={}){try{const r=await fetch('/api/'+a,{method:'POST',headers:{'X-TBoty':'1','Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(p)});\nconst j=await r.json();msg.textContent=j.msg;if(a==='count')cntTouched=false;setTimeout(load,300);return j}catch(e){msg.textContent='Błąd: '+e}}\nfunction sendChat(){const t=txt.value.trim();if(!t)return;\nif(to.value==='all'&&!confirm('Wysłać „'+t+'” do wszystkich botów online, co '+gmin.value+'–'+gmax.value+' s?'))return;\nact('chat',{slot:to.value,text:t,min:gmin.value,max:gmax.value});txt.value=''}\n// ===== proxy =====\nasync function loadP(){try{const r=await fetch('/api/proxies');P=await r.json();drawP()}catch(e){}}\nfunction drawP(){if(!P)return;if(!perTouched){pPer.value=P.perProxy;pType.value=P.type;pReq.checked=P.require;pAuto.checked=P.auto;pReset.checked=P.reset}\npPath.textContent='Plik: '+P.path+(P.badLines?' – złych linii w pliku: '+P.badLines:'');\nconst f=pf.value;let rows='',good=0,badN=0,free=0,i=0;\nfor(const p of P.list){i++;const isBad=p.bad!==null;if(isBad)badN++;else{good++;if(!p.used)free++}\nif(f==='good'&&isBad||f==='bad'&&!isBad||f==='free'&&(isBad||p.used))continue;\nrows+='<tr><td>'+i+'</td><td>'+esc(p.key)+'</td><td>'+esc(p.type)+'</td><td>'+esc(p.user||'')+'</td><td class=\"'+(isBad?'sbad':'')+'\">'+(isBad?'złe '+esc(p.bad):'<span style=\"color:var(--ok)\">dobre</span>')+'</td><td class=\"last\">'+esc(p.used||(isBad?'':'wolne'))+'</td><td>'+\n(isBad?'<button onclick=\"pAct(\\'proxyUnbad\\',\\''+esc(p.key)+'\\')\">Przywróć</button> ':'')+'<button onclick=\"if(confirm(\\'Usunąć '+esc(p.key)+'?\\'))pAct(\\'proxyRemove\\',\\''+esc(p.key)+'\\')\">Usuń</button></td></tr>'}\nfor(const p of P.badOnly){if(f==='good'||f==='free')continue;rows+='<tr><td>–</td><td>'+esc(p.key)+'</td><td></td><td></td><td class=\"sbad\">złe (nie ma na liście) '+esc(p.bad)+'</td><td></td><td><button onclick=\"pAct(\\'proxyUnbad\\',\\''+esc(p.key)+'\\')\">Usuń ze złych</button></td></tr>'}\nptb.innerHTML=rows||'<tr><td colspan=\"7\" class=\"dim\">Brak proxy – wklej listę wyżej</td></tr>';\npSum.textContent=P.list.length+' proxy: '+good+' dobrych ('+free+' wolnych), '+badN+' złych'}\nasync function pAct(a,key){await act(a,{key});loadP()}\nfor(const el of[pPer,pType,pReq,pAuto,pReset])el.addEventListener('input',()=>perTouched=true);\nasync function saveSettings(){await act('proxySettings',{perProxy:pPer.value,type:pType.value,require:pReq.checked?1:0,auto:pAuto.checked?1:0,reset:pReset.checked?1:0});perTouched=false;loadP()}\nasync function imp(replace){const t=pText.value.trim();if(!t)return;await act('proxyImport',{text:t,replace:replace?1:0});pText.value='';loadP()}\n// ===== konsola =====\nfunction openCon(s){conSlot=s;conLast=null;con.innerHTML='';modal.style.display='flex';loadCon();cTxt.focus()}\nfunction closeCon(){conSlot=-1;modal.style.display='none'}\ndocument.addEventListener('keydown',e=>{if(e.key==='Escape')closeCon()});\nasync function loadCon(){if(conSlot<0)return;try{const r=await fetch('/api/console?slot='+conSlot);const c=await r.json();\ncNick.textContent=(c.slot+1)+'. '+c.nick;cInfo.textContent=(NAMES[c.state]||c.state)+(c.online?' · '+dur(c.online):'')+(c.proxy?' · '+c.proxy:'')+(c.pos?' · '+c.pos:'');\nconst off=cls(c.state)==='OFFLINE';cBtn.textContent=off?'Połącz':'Rozłącz';cBtn.className=off?'go':'stop';cBtn.onclick=()=>act(off?'start':'stop',{slot:c.slot});\nconst html=c.lines.map(l=>'<div><span class=\"t\">'+(l.t?new Date(l.t).toLocaleTimeString():'')+'</span>'+esc(l.x)+'</div>').join('');\nif(html!==conLast){conLast=html;con.innerHTML=html||'<span class=\"dim\">Konsola jest pusta</span>';if(cFollow.checked)con.scrollTop=con.scrollHeight}}catch(e){}}\nfunction conSend(){const t=cTxt.value.trim();if(!t||conSlot<0)return;act('chat',{slot:conSlot,text:t});cTxt.value='';setTimeout(loadCon,500)}\nload();setInterval(load,2000);setInterval(()=>{if(cur==='proxy')loadP()},4000);setInterval(loadCon,1000);\n</script></body></html>\n";

   public void onInitializeClient() {
      try {
         // sieć lokalna (inne komputery) albo tylko ten komputer - zob. PanelLan
         server = PanelLan.enabled() ? new ServerSocket(25599, 50) : new ServerSocket(25599, 50, InetAddress.getLoopbackAddress());
         Thread var1 = new Thread(() -> {
            while (!server.isClosed()) {
               try {
                  Socket var0 = server.accept();
                  if (!PanelLan.allowed(var0)) { // spoza sieci lokalnej - odrzuć
                     try {
                        var0.close();
                     } catch (IOException ignored) {
                     }
                     continue;
                  }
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
         Proxies.LOG.info("Panel botów: http://localhost:{} {}", 25599, PanelLan.urls());
      } catch (Throwable var2) {
         Proxies.LOG.error("Nie mogę uruchomić panelu na porcie {}: {}", 25599, var2.toString());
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

                     HashMap var5 = new HashMap();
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
                        var18 = Integer.parseInt(String.valueOf(var5.getOrDefault("content-length", "0")));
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
         if (!PanelLan.hostOk(var2)) {
            var1.send(403, "text/plain", "forbidden");
            return;
         }

         String var3 = var0.path();
         String var4 = var0.method();
         if (var4.equals("GET") && (var3.equals("/") || var3.equals("/index.html"))) {
            var1.send(
               200,
               "text/html; charset=utf-8",
               PanelGui.inject("<!DOCTYPE html>\n<html lang=\"pl\"><head><meta charset=\"utf-8\"><title>TBoty</title>\n<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n<style>\n:root{--bg:#0f1115;--card:#171a21;--line:#262a33;--txt:#e6e8ec;--dim:#8b92a0;--ok:#3ccf7a;--warn:#f0b43c;--bad:#ef5a5a;--acc:#5aa2ff}\n*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--txt);font:14px/1.4 system-ui,Segoe UI,sans-serif}\nheader{display:flex;flex-wrap:wrap;gap:10px;align-items:center;padding:12px 18px;border-bottom:1px solid var(--line);position:sticky;top:0;background:var(--bg);z-index:3}\nh1{font-size:18px;margin:0 8px 0 0}.pill{background:var(--card);border:1px solid var(--line);border-radius:999px;padding:4px 12px;color:var(--dim)}\n.pill b{color:var(--txt)}.pill.ok b{color:var(--ok)}.pill.warn b{color:var(--warn)}.pill.bad b{color:var(--bad)}\nnav{display:flex;gap:4px;margin-left:auto}nav button{border-radius:8px}nav button.on{background:#1f2a3d;border-color:var(--acc)}\nmain{padding:14px 18px}.bar{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:10px;align-items:center}\nbutton,input,select,textarea{font:inherit;color:var(--txt);background:var(--card);border:1px solid var(--line);border-radius:8px;padding:7px 12px}\nbutton{cursor:pointer}button:hover{border-color:var(--acc)}button.go{background:#1d3a26;border-color:#2c6b40}button.stop{background:#3a1d1d;border-color:#6b2c2c}\nbutton.afk-on{background:#1d3a26;border-color:var(--ok)}\ninput[type=number]{width:72px}input.chat{flex:1;min-width:200px}.dim{color:var(--dim)}\ntable{width:100%;border-collapse:collapse;background:var(--card);border:1px solid var(--line);border-radius:10px;overflow:hidden}\nth,td{padding:7px 10px;border-bottom:1px solid var(--line);text-align:left;white-space:nowrap}th{color:var(--dim);font-weight:500;font-size:12px;text-transform:uppercase}\ntd.last{white-space:normal;color:var(--dim);max-width:420px;font-size:13px}tr:last-child td{border-bottom:0}\ntbody tr.click{cursor:pointer}tbody tr.click:hover{background:#1c2029}\n.st{display:inline-flex;align-items:center;gap:6px}.dot{width:8px;height:8px;border-radius:50%;background:var(--dim)}\n.ONLINE .dot{background:var(--ok)}.OFFLINE .dot{background:var(--bad)}.CONN .dot{background:var(--warn)}\n.sbad{color:var(--bad)}td button{padding:3px 9px;font-size:12px}#msg{color:var(--acc);min-height:20px;margin-bottom:6px}\n#err{display:none;background:#3a1d1d;border:1px solid #6b2c2c;padding:10px;border-radius:8px;margin-bottom:12px}\n#bc{display:none;background:#1f2a3d;border:1px solid #2c4a7a;padding:8px 12px;border-radius:8px;margin-bottom:10px;align-items:center;gap:10px}\n.card{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:14px;margin-bottom:12px}\n.card h3{margin:0 0 10px;font-size:14px}.grid{display:flex;flex-wrap:wrap;gap:14px;align-items:center}\ntextarea{width:100%;min-height:110px;font-family:Consolas,monospace;font-size:13px}\nlabel{display:inline-flex;gap:6px;align-items:center}\n#modal{display:none;position:fixed;inset:0;background:#000a;z-index:9;align-items:center;justify-content:center}\n#modal .win{width:min(1000px,94vw);height:min(720px,90vh);background:var(--card);border:1px solid var(--line);border-radius:12px;display:flex;flex-direction:column}\n#modal .top{display:flex;gap:12px;align-items:center;padding:12px 14px;border-bottom:1px solid var(--line)}\n#con{flex:1;overflow:auto;padding:10px 14px;font-family:Consolas,monospace;font-size:13px;background:#0b0d11;white-space:pre-wrap;word-break:break-word}\n#con .t{color:#5d6472;margin-right:8px}#modal .bot{display:flex;gap:8px;padding:10px 14px;border-top:1px solid var(--line)}\n.tab{display:none}.tab.on{display:block}\n</style></head><body>\n<header><h1>TBoty</h1>\n<span class=\"pill ok\">online <b id=\"on\">–</b></span><span class=\"pill warn\">łączy <b id=\"cn\">–</b></span>\n<span class=\"pill bad\">offline <b id=\"off\">–</b></span><span class=\"pill\">proxy <b id=\"px\">–</b></span>\n<span class=\"pill bad\">złe proxy <b id=\"bd\">–</b></span><span class=\"pill\">serwer <b id=\"addr\">–</b></span>\n<nav><button id=\"t-bots\" class=\"on\" onclick=\"tab('bots')\">Boty</button><button id=\"t-proxy\" onclick=\"tab('proxy')\">Proxy</button></nav></header>\n<main><div id=\"err\">Brak połączenia z grą – włącz Minecrafta z TBoty.</div>\n<div id=\"msg\"></div>\n\n<section id=\"bots\" class=\"tab on\">\n<div class=\"bar\"><button class=\"go\" onclick=\"act('launch')\">▶ Uruchom wszystkie</button>\n<button class=\"stop\" onclick=\"if(confirm('Rozłączyć wszystkie boty?'))act('stopAll')\">■ Rozłącz wszystkie</button>\n<button onclick=\"act('restartOffline')\">↻ Połącz rozłączone</button>\n<button id=\"afk\" onclick=\"act('afk')\">AFK: –</button>\n<span class=\"dim\" style=\"margin-left:6px\">Liczba botów</span><input type=\"number\" id=\"cnt\" min=\"1\">\n<button onclick=\"act('count',{n:cnt.value})\">Ustaw</button>\n<select id=\"flt\" onchange=\"draw()\"><option value=\"\">wszystkie</option><option value=\"ONLINE\">online</option><option value=\"OFFLINE\">offline</option><option value=\"CONN\">łączą się</option></select></div>\n<div class=\"bar\"><select id=\"to\"><option value=\"all\">wszystkie boty</option></select>\n<input class=\"chat\" id=\"txt\" placeholder=\"Wiadomość / komenda na czat, np. /spawn\" onkeydown=\"if(event.key==='Enter')sendChat()\">\n<span class=\"dim\">odstęp</span><input type=\"number\" id=\"gmin\" value=\"10\" min=\"0\"><span class=\"dim\">–</span><input type=\"number\" id=\"gmax\" value=\"15\" min=\"0\"><span class=\"dim\">s</span>\n<button onclick=\"sendChat()\">Wyślij</button></div>\n<div id=\"bc\"><span id=\"bcTxt\"></span><button class=\"stop\" onclick=\"act('cancelBroadcast')\">Zatrzymaj</button></div>\n<table><thead><tr><th>#</th><th>Nick</th><th>Stan</th><th>Online</th><th>Proxy</th><th>Status proxy</th><th>Ostatnia linia</th><th></th></tr></thead><tbody id=\"tb\"></tbody></table>\n<p class=\"dim\">Kliknij bota, żeby otworzyć jego konsolę.</p>\n</section>\n\n<section id=\"proxy\" class=\"tab\">\n<div class=\"card\"><h3>Ustawienia</h3><div class=\"grid\">\n<label>Botów na 1 proxy <input type=\"number\" id=\"pPer\" min=\"1\" max=\"50\"></label>\n<label>Typ <select id=\"pType\"><option>SOCKS5</option><option>SOCKS4</option><option>HTTP</option></select></label>\n<label><input type=\"checkbox\" id=\"pReq\"> Bez proxy bot nie wchodzi</label>\n<label><input type=\"checkbox\" id=\"pAuto\"> Zastępuj złe proxy</label>\n<label><input type=\"checkbox\" id=\"pReset\"> Łącz znowu po „Connection reset”</label>\n<button onclick=\"saveSettings()\">Zapisz</button></div>\n<p class=\"dim\" id=\"pPath\" style=\"margin:10px 0 0\"></p></div>\n<div class=\"card\"><h3>Dodaj proxy</h3>\n<textarea id=\"pText\" placeholder=\"ip:port:user:hasło – jedno na linię (np. lista z Webshare)\"></textarea>\n<div class=\"bar\" style=\"margin:8px 0 0\"><button class=\"go\" onclick=\"imp(false)\">Dodaj do listy</button>\n<button onclick=\"if(confirm('Zastąpić całą listę proxy?'))imp(true)\">Zastąp całą listę</button>\n<span style=\"flex:1\"></span>\n<button onclick=\"if(confirm('Wyczyścić listę złych proxy?'))act('clearBad').then(loadP)\">Wyczyść złe proxy</button>\n<button class=\"stop\" onclick=\"if(confirm('Usunąć WSZYSTKIE proxy?'))act('proxyClear').then(loadP)\">Usuń wszystkie proxy</button></div></div>\n<div class=\"bar\"><select id=\"pf\" onchange=\"drawP()\"><option value=\"\">wszystkie</option><option value=\"good\">dobre</option><option value=\"bad\">złe</option><option value=\"free\">wolne</option></select>\n<span class=\"dim\" id=\"pSum\"></span></div>\n<table><thead><tr><th>#</th><th>Proxy</th><th>Typ</th><th>Login</th><th>Stan</th><th>Używają</th><th></th></tr></thead><tbody id=\"ptb\"></tbody></table>\n</section></main>\n\n<div id=\"modal\" onclick=\"if(event.target===this)closeCon()\"><div class=\"win\">\n<div class=\"top\"><b id=\"cNick\"></b><span class=\"dim\" id=\"cInfo\"></span><span style=\"flex:1\"></span>\n<label class=\"dim\"><input type=\"checkbox\" id=\"cFollow\" checked> przewijaj</label>\n<button id=\"cBtn\"></button><button onclick=\"closeCon()\">✕</button></div>\n<div id=\"con\"></div>\n<div class=\"bot\"><input class=\"chat\" id=\"cTxt\" placeholder=\"Napisz jako ten bot, np. /spawn\" onkeydown=\"if(event.key==='Enter')conSend()\"><button onclick=\"conSend()\">Wyślij</button></div>\n</div></div>\n\n<script>\nlet S=null,P=null,cntTouched=false,perTouched=false,cur='bots',conSlot=-1,conLast='';\nconst $=id=>document.getElementById(id);\ncnt.addEventListener('input',()=>cntTouched=true);\nconst NAMES={PLAY:'online',CONNECTING:'łączy',LOGIN:'logowanie',CONFIG:'konfiguracja',OFFLINE:'offline',NONE:'nie uruchomiony'};\nfunction esc(s){return s==null?'':String(s).replace(/[&<>\"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;',\"'\":'&#39;'}[c]))}\nfunction dur(s){if(!s)return'';const h=Math.floor(s/3600),m=Math.floor(s%3600/60);return h?h+'h '+m+'m':m+'m '+(s%60)+'s'}\nfunction cls(st){return st==='PLAY'?'ONLINE':(st==='OFFLINE'||st==='NONE')?'OFFLINE':'CONN'}\nfunction tab(t){cur=t;for(const x of['bots','proxy']){$(x).classList.toggle('on',x===t);$('t-'+x).classList.toggle('on',x===t)}if(t==='proxy')loadP()}\nasync function load(){try{const r=await fetch('/api/state');S=await r.json();err.style.display='none';draw()}catch(e){err.style.display='block'}}\nfunction draw(){if(!S)return;on.textContent=S.online;cn.textContent=S.connecting;off.textContent=S.offline;\npx.textContent=S.proxies+' ('+S.perProxy+'/IP)';bd.textContent=S.bad;addr.textContent=S.address||'–';\nafk.textContent='AFK: '+(S.afk?'włączone':'wyłączone');afk.className=S.afk?'afk-on':'';\nif(!cntTouched)cnt.value=S.count;cnt.max=S.max;\nconst b=S.broadcast;if(b){bc.style.display='flex';bcTxt.textContent='Wysyłam „'+b.text+'”: '+b.sent+'/'+b.total+' – następny za '+b.next+' s'+(b.queue?' (w kolejce: '+b.queue+')':'')}else bc.style.display='none';\nconst f=flt.value,sel=to.value;let rows='',opts='<option value=\"all\">wszystkie boty</option>';\nfor(const x of S.bots){const c=cls(x.state);opts+='<option value=\"'+x.slot+'\"'+(sel==x.slot?' selected':'')+'>'+(x.slot+1)+'. '+esc(x.nick)+'</option>';\nif(f&&c!==f)continue;const stTxt=x.queued&&c!=='ONLINE'?'w kolejce':(NAMES[x.state]||x.state);\nrows+='<tr class=\"click\" onclick=\"openCon('+x.slot+')\"><td>'+(x.slot+1)+'</td><td>'+esc(x.nick)+'</td><td><span class=\"st '+c+'\"><span class=\"dot\"></span>'+esc(stTxt)+'</span></td><td>'+dur(x.online)+'</td><td>'+esc(x.proxy||'')+'</td><td class=\"'+(x.ok?'':'sbad')+'\">'+esc(x.status||'')+'</td><td class=\"last\">'+esc(x.last||'')+'</td><td>'+\n(c==='OFFLINE'?'<button onclick=\"event.stopPropagation();act(\\'start\\',{slot:'+x.slot+'})\">Połącz</button>':'<button onclick=\"event.stopPropagation();act(\\'stop\\',{slot:'+x.slot+'})\">Rozłącz</button>')+'</td></tr>'}\ntb.innerHTML=rows||'<tr><td colspan=\"8\" class=\"dim\">Brak botów</td></tr>';to.innerHTML=opts}\nasync function act(a,p={}){try{const r=await fetch('/api/'+a,{method:'POST',headers:{'X-TBoty':'1','Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(p)});\nconst j=await r.json();msg.textContent=j.msg;if(a==='count')cntTouched=false;setTimeout(load,300);return j}catch(e){msg.textContent='Błąd: '+e}}\nfunction sendChat(){const t=txt.value.trim();if(!t)return;\nif(to.value==='all'&&!confirm('Wysłać „'+t+'” do wszystkich botów online, co '+gmin.value+'–'+gmax.value+' s?'))return;\nact('chat',{slot:to.value,text:t,min:gmin.value,max:gmax.value});txt.value=''}\n// ===== proxy =====\nasync function loadP(){try{const r=await fetch('/api/proxies');P=await r.json();drawP()}catch(e){}}\nfunction drawP(){if(!P)return;if(!perTouched){pPer.value=P.perProxy;pType.value=P.type;pReq.checked=P.require;pAuto.checked=P.auto;pReset.checked=P.reset}\npPath.textContent='Plik: '+P.path+(P.badLines?' – złych linii w pliku: '+P.badLines:'');\nconst f=pf.value;let rows='',good=0,badN=0,free=0,i=0;\nfor(const p of P.list){i++;const isBad=p.bad!==null;if(isBad)badN++;else{good++;if(!p.used)free++}\nif(f==='good'&&isBad||f==='bad'&&!isBad||f==='free'&&(isBad||p.used))continue;\nrows+='<tr><td>'+i+'</td><td>'+esc(p.key)+'</td><td>'+esc(p.type)+'</td><td>'+esc(p.user||'')+'</td><td class=\"'+(isBad?'sbad':'')+'\">'+(isBad?'złe '+esc(p.bad):'<span style=\"color:var(--ok)\">dobre</span>')+'</td><td class=\"last\">'+esc(p.used||(isBad?'':'wolne'))+'</td><td>'+\n(isBad?'<button onclick=\"pAct(\\'proxyUnbad\\',\\''+esc(p.key)+'\\')\">Przywróć</button> ':'')+'<button onclick=\"if(confirm(\\'Usunąć '+esc(p.key)+'?\\'))pAct(\\'proxyRemove\\',\\''+esc(p.key)+'\\')\">Usuń</button></td></tr>'}\nfor(const p of P.badOnly){if(f==='good'||f==='free')continue;rows+='<tr><td>–</td><td>'+esc(p.key)+'</td><td></td><td></td><td class=\"sbad\">złe (nie ma na liście) '+esc(p.bad)+'</td><td></td><td><button onclick=\"pAct(\\'proxyUnbad\\',\\''+esc(p.key)+'\\')\">Usuń ze złych</button></td></tr>'}\nptb.innerHTML=rows||'<tr><td colspan=\"7\" class=\"dim\">Brak proxy – wklej listę wyżej</td></tr>';\npSum.textContent=P.list.length+' proxy: '+good+' dobrych ('+free+' wolnych), '+badN+' złych'}\nasync function pAct(a,key){await act(a,{key});loadP()}\nfor(const el of[pPer,pType,pReq,pAuto,pReset])el.addEventListener('input',()=>perTouched=true);\nasync function saveSettings(){await act('proxySettings',{perProxy:pPer.value,type:pType.value,require:pReq.checked?1:0,auto:pAuto.checked?1:0,reset:pReset.checked?1:0});perTouched=false;loadP()}\nasync function imp(replace){const t=pText.value.trim();if(!t)return;await act('proxyImport',{text:t,replace:replace?1:0});pText.value='';loadP()}\n// ===== konsola =====\nfunction openCon(s){conSlot=s;conLast=null;con.innerHTML='';modal.style.display='flex';loadCon();cTxt.focus()}\nfunction closeCon(){conSlot=-1;modal.style.display='none'}\ndocument.addEventListener('keydown',e=>{if(e.key==='Escape')closeCon()});\nasync function loadCon(){if(conSlot<0)return;try{const r=await fetch('/api/console?slot='+conSlot);const c=await r.json();\ncNick.textContent=(c.slot+1)+'. '+c.nick;cInfo.textContent=(NAMES[c.state]||c.state)+(c.online?' · '+dur(c.online):'')+(c.proxy?' · '+c.proxy:'')+(c.pos?' · '+c.pos:'');\nconst off=cls(c.state)==='OFFLINE';cBtn.textContent=off?'Połącz':'Rozłącz';cBtn.className=off?'go':'stop';cBtn.onclick=()=>act(off?'start':'stop',{slot:c.slot});\nconst html=c.lines.map(l=>'<div><span class=\"t\">'+(l.t?new Date(l.t).toLocaleTimeString():'')+'</span>'+esc(l.x)+'</div>').join('');\nif(html!==conLast){conLast=html;con.innerHTML=html||'<span class=\"dim\">Konsola jest pusta</span>';if(cFollow.checked)con.scrollTop=con.scrollHeight}}catch(e){}}\nfunction conSend(){const t=cTxt.value.trim();if(!t||conSlot<0)return;act('chat',{slot:conSlot,text:t});cTxt.value='';setTimeout(loadCon,500)}\nload();setInterval(load,2000);setInterval(()=>{if(cur==='proxy')loadP()},4000);setInterval(loadCon,1000);\n</script></body></html>\n")
            );
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/state")) {
            var1.send(200, "application/json; charset=utf-8", state());
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/proxies")) {
            var1.send(200, "application/json; charset=utf-8", proxyState());
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/lan")) {
            var1.send(200, "application/json; charset=utf-8", PanelLan.json());
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/gui")) {
            int gs = clampInt(var0.query().getOrDefault("slot", "0"), 0, 0, EasyBotClient.bots.length - 1);
            var1.send(200, "application/json; charset=utf-8", PanelGui.state(gs));
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/icons")) {
            var1.send(200, "application/json; charset=utf-8", PanelGui.icons(var0.query().getOrDefault("ids", "")));
            return;
         }

         if (var4.equals("GET") && var3.equals("/api/console")) {
            int var7 = clampInt(var0.query().getOrDefault("slot", "0"), 0, 0, EasyBotClient.bots.length - 1);
            var1.send(200, "application/json; charset=utf-8", console(var7));
            return;
         }

         if (var4.equals("POST") && var3.startsWith("/api/")) {
            if (!"1".equals(var0.header("X-TBoty"))) {
               var1.send(403, "text/plain", "forbidden");
               return;
            }

            String an = var3.substring(5);
            String var5 = an.startsWith("gui") ? PanelGui.action(an, form(var0.body())) : action(an, form(var0.body()));
            var1.send(200, "application/json; charset=utf-8", "{\"msg\":" + js(var5) + "}");
            return;
         }

         var1.send(404, "text/plain", "not found");
      } catch (Throwable var6) {
         Proxies.LOG.error("Panel: błąd", var6);
         var1.send(500, "application/json; charset=utf-8", "{\"msg\":" + js("błąd: " + var6) + "}");
      }
   }

   private static Map<String, String> form(byte[] var0) {
      HashMap var1 = new HashMap();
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

   private static String action(String var0, Map<String, String> var1) throws Exception {
      switch (var0) {
         case "launch":
            onGame(EasyBotClient::launch);
            return "Uruchamiam boty (" + EasyBotClient.count + ")";
         case "stopAll":
            PanelServer.Broadcast.cancel();
            onGame(EasyBotClient::disconnectAll);
            return "Rozłączam wszystkie boty";
         case "count":
            int var17 = Integer.parseInt(var1.getOrDefault("n", "0").trim());
            var17 = Math.max(1, Math.min(var17, 500));
            final int var17f = var17;
            onGame(() -> {
               EasyBotClient.setCount(var17f);
               EasyBotClient.save();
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
            if (var15 >= EasyBotClient.count) {
               return "Slot poza liczbą botów";
            } else {
               Bot var21 = EasyBotClient.bots[var15];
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

            for (int var7 = 0; var7 < EasyBotClient.count; var7++) {
               Bot var8 = EasyBotClient.bots[var7];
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
            Method var12 = Class.forName("pl.easybot.AfkHook").getDeclaredMethod("toggle");
            var12.setAccessible(true);
            onGame(() -> {
               try {
                  var12.invoke(null);
               } catch (Exception var2) {
                  Proxies.LOG.error("AFK", var2);
               }
            });
            return afkOn() ? "AFK: wyłączam" : "AFK: włączam";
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
         default:
            return "Nieznana akcja";
      }
   }

   static int clampInt(String var0, int var1, int var2, int var3) {
      try {
         return Math.max(var2, Math.min(var3, Integer.parseInt(var0.trim())));
      } catch (Exception var5) {
         return var1;
      }
   }

   private static int slot(Map<String, String> var0) {
      int var1 = Integer.parseInt(var0.getOrDefault("slot", "-1").trim());
      if (var1 >= 0 && var1 < EasyBotClient.bots.length) {
         return var1;
      } else {
         throw new IllegalArgumentException("zły slot");
      }
   }

   private static Bot bot(Map<String, String> var0) {
      return EasyBotClient.bots[slot(var0)];
   }

   private static boolean afkOn() {
      try {
         return (Boolean)Class.forName("pl.easybot.AfkHook").getMethod("on").invoke(null);
      } catch (Throwable var1) {
         return false;
      }
   }

   private static String state() {
      StringBuilder var0 = new StringBuilder(8192);
      int var1 = Math.min(EasyBotClient.count, EasyBotClient.bots.length);
      int var2 = 0;
      int var3 = 0;
      int var4 = 0;
      StringBuilder var5 = new StringBuilder();

      for (int var6 = 0; var6 < var1; var6++) {
         Bot var7 = EasyBotClient.bots[var6];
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
            .append(js(var7 != null ? var7.name : EasyBotClient.nicks[var6]))
            .append(",\"state\":")
            .append(js(var8))
            .append(",\"queued\":")
            .append(EasyBotClient.queued(var6))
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
         .append(js(EasyBotClient.address))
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
         .append(",\"bots\":[")
         .append((CharSequence)var5)
         .append("]}");
      return var0.toString();
   }

   private static String proxyState() {
      Proxies.reload();
      Map var0 = Proxies.badReasons();
      HashMap var1 = new HashMap();
      int var2 = Math.min(EasyBotClient.count, EasyBotClient.bots.length);

      for (int var3 = 0; var3 < var2; var3++) {
         Bot var4 = EasyBotClient.bots[var3];
         String var5 = var4 == null ? null : Proxies.proxyOf(var4);
         if (var5 != null && var4.active()) {
            StringBuilder var6 = (StringBuilder) var1.computeIfAbsent(var5, var0x -> new StringBuilder());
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
      HashSet var14 = new HashSet();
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

      for (Object var19o : var0.entrySet()) {
         Entry var19 = (Entry) var19o;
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
      Bot var1 = EasyBotClient.bots[var0];
      StringBuilder var2 = new StringBuilder("{\"slot\":")
         .append(var0)
         .append(",\"nick\":")
         .append(js(var1 != null ? var1.name : EasyBotClient.nicks[var0]))
         .append(",\"state\":")
         .append(js(var1 == null ? "NONE" : String.valueOf(var1.state())))
         .append(",\"pos\":")
         .append(js(var1 == null ? null : safePos(var1)))
         .append(",\"online\":")
         .append(var1 == null ? 0L : var1.onlineMillis() / 1000L)
         .append(",\"proxy\":")
         .append(js(var1 == null ? null : Proxies.proxyOf(var1)))
         .append(",\"lines\":[");
      if (var1 != null) {
         List var3 = var1.lines();
         int var4 = Math.max(0, var3.size() - 300);

         for (int var5 = var4; var5 < var3.size(); var5++) {
            if (var5 > var4) {
               var2.append(',');
            }

            Object var6 = var3.get(var5);
            var2.append("{\"t\":").append(lineTime(var6)).append(",\"x\":").append(js(lineText(var6))).append('}');
         }
      }

      return var2.append("]}").toString();
   }

   private static long lineTime(Object var0) {
      try {
         if (timeM == null) {
            timeM = var0.getClass().getMethod("time");
         }

         return (Long)timeM.invoke(var0);
      } catch (Exception var2) {
         return 0L;
      }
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
         return EasyBotClient.problem();
      } catch (Throwable var1) {
         return null;
      }
   }

   private static String lastLine(Bot var0) {
      List var1 = var0.lines();
      return var1.isEmpty() ? null : lineText(var1.get(var1.size() - 1));
   }

   private static void onGame(Runnable var0) throws Exception {
      if (game == null) {
         game = net.minecraft.class_310.method_1551(); // bezpośrednio (działa też poza zwykłym Minecraftem)
      }

      game.execute(var0);
   }

   private static boolean setQueued(int var0, long var1) {
      try {
         if (queuedF == null) {
            queuedF = EasyBotClient.class.getDeclaredField("queued");
            queuedF.setAccessible(true);
         }

         ((long[])queuedF.get(null))[var0] = var1;
         return true;
      } catch (Exception var4) {
         Proxies.LOG.error("Panel: nie mogę zakolejkować bota", var4);
         return false;
      }
   }

   private static String lineText(Object var0) {
      try {
         if (textM == null) {
            textM = var0.getClass().getMethod("text");
         }

         Object var1 = textM.invoke(var0);
         if (var1 == null) {
            return "";
         } else {
            if (!getStringTried) {
               getStringTried = true;

               for (String var5 : new String[]{"getString", "method_10851"}) {
                  try {
                     Method var6 = var1.getClass().getMethod(var5);
                     if (var6.getReturnType() == String.class) {
                        getStringM = var6;
                        break;
                     }
                  } catch (NoSuchMethodException var7) {
                  }
               }
            }

            return getStringM != null ? (String)getStringM.invoke(var1) : String.valueOf(var1);
         }
      } catch (Exception var8) {
         return String.valueOf(var0);
      }
   }

   private static String js(String var0) {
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
            int var0 = Math.min(EasyBotClient.count, EasyBotClient.bots.length);

            while (index < var0) {
               Bot var1 = EasyBotClient.bots[index++];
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
            Bot var3 = EasyBotClient.bots[var2];
            if (var3 != null && var3.state() == Bot.State.PLAY) {
               return true;
            }
         }

         return false;
      }

      private static int onlineCount() {
         int var0 = 0;
         int var1 = Math.min(EasyBotClient.count, EasyBotClient.bots.length);

         for (int var2 = 0; var2 < var1; var2++) {
            Bot var3 = EasyBotClient.bots[var2];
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
