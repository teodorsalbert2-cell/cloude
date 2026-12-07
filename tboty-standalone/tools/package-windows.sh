#!/usr/bin/env bash
# Składa dist/TBoty (Windows) na Linuksie: jlink z jmods Windows JDK 21 + launcher jpackage + ikona.
# Użycie: tools/package-windows.sh /sciezka/do/windows-jdk-21   (rozpakowany zip Temurin x64 Windows)
set -euo pipefail
WINJDK="$1"
cd "$(dirname "$0")/.."
rm -f build/libs/tboty-*.jar
gradle --no-daemon -q jar copyLibs
rm -rf build/input build/runtime && mkdir -p build/input
cp build/libs/tboty-*.jar build/input/
for f in build/libs/lib/*.jar; do
  case "$(basename "$f")" in
    *mqtt*|*redis*|*smtp*|*stomp*|*codec-xml*|*memcache*|*http2*|*rxtx*|*sctp*|*udt*|*ssl-ocsp*|*native-epoll*|*native-kqueue*|*native-macos*|*classes-macos*|netty-all*) ;;
    *) cp "$f" build/input/ ;;
  esac
done
jlink --module-path "$WINJDK/jmods" \
  --add-modules java.base,java.desktop,java.naming,jdk.naming.dns,java.net.http,java.sql,jdk.unsupported,jdk.crypto.ec,java.management,jdk.zipfs,jdk.localedata \
  --include-locales en,pl --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output build/runtime
python3 tools/win_app_image.py --jdk "$WINJDK" --runtime build/runtime --input build/input \
  --main-jar tboty-1.2.6.jar --main-class pl.tboty.Main --name TBoty --icon assets/icon.ico --version 1.2.6 \
  '--java-option=-Dtboty.home=$APPDIR' --java-option=-Xss512k --java-option=-XX:+UseSerialGC \
  --java-option=-Xmx1536m --java-option=-Dfile.encoding=UTF-8 --dest dist
cp CZYTAJ.txt dist/TBoty/
(cd dist && rm -f ../TBoty-1.2.6-windows.zip && zip -qr9 ../TBoty-1.2.6-windows.zip TBoty)
ls -la TBoty-1.2.6-windows.zip
# Wersja .jar = mod Fabric 1.21.4 (menu botów pod "Tryb wieloosobowy") + sam program (dwuklik, Java 21+)
gradle --no-daemon -q compileStartJava engineJar
(cd mod && gradle --no-daemon -q remapJar)
rm -f TBoty-*.jar && cp mod/build/libs/TBoty-*.jar .
ls -la TBoty-*.jar
# Zip z wersją .jar (jar + instrukcja + .bat do uruchomienia z konsolą)
rm -rf build/jarzip && mkdir -p build/jarzip/TBoty-jar
cp TBoty-*.jar CZYTAJ.txt build/jarzip/TBoty-jar/
printf '@echo off\r\nrem Uruchamia TBoty z pliku .jar (wymaga Javy 21+)\r\njava -Xss512k -XX:+UseSerialGC -Xmx1536m -jar "%%~dp0TBoty-1.2.6.jar"\r\nif errorlevel 1 pause\r\n' > build/jarzip/TBoty-jar/Uruchom.bat
rm -f TBoty-*-jar.zip && (cd build/jarzip && zip -qr9 ../../TBoty-1.2.6-jar.zip TBoty-jar)
ls -la TBoty-1.2.6-jar.zip
