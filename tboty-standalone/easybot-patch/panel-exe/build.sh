#!/usr/bin/env bash
# "TBoty Panel.exe" = podpisany launcher jpackage (Adoptium) + mały runtime (java.base) + PanelLauncher.
# Użycie: easybot-patch/panel-exe/build.sh /sciezka/do/windows-jdk-21   -> easybot-patch/panel-exe/dist/TBoty Panel
set -euo pipefail
W="$1"; cd "$(dirname "$0")"; ROOT=$(cd ../.. && pwd)
rm -rf classes input runtime dist && mkdir -p classes input
javac --release 21 -d classes src/pl/tboty/panel/PanelLauncher.java
(cd classes && jar cfe ../input/tboty-panel.jar pl.tboty.panel.PanelLauncher pl)
jlink --module-path "$W/jmods" --add-modules java.base --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output runtime
python3 "$ROOT/tools/win_app_image.py" --jdk "$W" --runtime runtime --input input --main-jar tboty-panel.jar \
  --main-class pl.tboty.panel.PanelLauncher --name "TBoty Panel" --icon "$ROOT/assets/icon.ico" --version 1.2.6 \
  --java-option=-Xmx32m --java-option=-XX:+UseSerialGC --dest dist
rm -f "dist/TBoty Panel/Importuj nicki z moda.bat" "dist/TBoty Panel/TBoty Panel.bat"
rm -rf classes input runtime
