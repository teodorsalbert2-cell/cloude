#!/usr/bin/env bash
# Łata do oryginalnego moda easybot-1.2.1-proxy.jar: podmienia TYLKO BotScreen (dolne przyciski czatu + "Panel"),
# ChatQueue (ustawiana przerwa) i dodaje PanelOpen (panel w oknie Edge/Chrome zamiast TBoty Panel.exe). Użycie: easybot-patch/build.sh /sciezka/easybot-1.2.1-proxy.jar
# Wymaga Minecrafta 1.21.4 z mapowaniem intermediary i Fabric API w cache Gradle (gradle -p mod compileJava).
set -euo pipefail
ORIG="$1"; cd "$(dirname "$0")"
MCI=$(find ~/.gradle/caches/fabric-loom/minecraftMaven -name 'minecraft-merged-intermediary-*.jar' | grep -v sources | head -1)
CP="$MCI:$ORIG:$(find ~/.gradle/caches/modules-2/files-2.1 -name '*.jar' ! -name '*sources*' | grep -v 'yarn\|/net.fabricmc/intermediary/' | tr '\n' ':')"
rm -rf out jar && mkdir out jar
javac -nowarn -encoding UTF-8 --release 21 -cp "$CP" -d out src/pl/easybot/gui/BotScreen.java src/pl/tbotyproxy/ChatQueue.java src/pl/easybot/PanelOpen.java src/pl/tbotyproxy/PanelServer.java src/pl/tbotyproxy/PanelGui.java src/pl/tbotyproxy/PanelLan.java
(cd jar && unzip -q "$ORIG" && rm -f pl/easybot/gui/BotScreen*.class pl/tbotyproxy/ChatQueue.class pl/tbotyproxy/PanelServer*.class pl/tbotyproxy/PanelGui*.class pl/tbotyproxy/PanelLan*.class && cp -r ../out/pl . \
  && sed -i 's/"version": "1.2.1"/"version": "1.2.6"/' fabric.mod.json \
  && python3 -c "import json;p='fabric.mod.json';d=json.load(open(p));e=d['entrypoints']['client'];e.count('pl.easybot.PanelOpen') or e.append('pl.easybot.PanelOpen');open(p,'w').write(json.dumps(d,indent=2,ensure_ascii=False))" \
  && python3 -c "import json
for f,t in (('assets/easybot/lang/pl_pl.json','Otwórz panel botów (okno)'),('assets/easybot/lang/en_us.json','Open bot panel (window)')):
    d=json.load(open(f,encoding='utf-8'));d['key.easybot.panel']=t;open(f,'w',encoding='utf-8').write(json.dumps(d,indent=2,ensure_ascii=False))" \
  && zip -qr9X ../easybot-1.2.6-proxy.jar META-INF fabric.mod.json assets pl)
rm -rf out jar
ls -la easybot-1.2.6-proxy.jar
