#!/usr/bin/env python3
"""
Składa windowsowy app-image (taki sam układ jak `jpackage --type app-image`) na Linuksie,
bez uruchamiania żadnych plików Windows:

  dist/TBoty/TBoty.exe        <- launcher jpackage (z jdk.jpackage.jmod Windows JDK) + ikona
  dist/TBoty/app/TBoty.cfg    <- konfiguracja launchera (classpath, main class, opcje JVM)
  dist/TBoty/app/*.jar
  dist/TBoty/runtime/         <- runtime z jlink (moduły z Windows JDK)

Użycie:
  win_app_image.py --jdk WINDOWS_JDK --runtime RUNTIME_DIR --input JARS_DIR --main-jar X.jar
                   --main-class pl.tboty.Main --name TBoty --icon icon.ico --version 1.2.6
                   --java-option ... --dest dist
Wymaga: pefile (pip install pefile).
"""
import argparse
import os
import shutil
import struct
import zipfile

import pefile

RT_ICON, RT_GROUP_ICON, RT_VERSION, RT_MANIFEST = 3, 14, 16, 24


def align(v, a):
    return (v + a - 1) // a * a


def read_ico(path):
    data = open(path, 'rb').read()
    _, typ, count = struct.unpack_from('<HHH', data, 0)
    assert typ == 1, 'to nie jest plik .ico'
    images = []
    for i in range(count):
        w, h, colors, _, planes, bpp, size, off = struct.unpack_from('<BBBBHHII', data, 6 + 16 * i)
        images.append(((w, h, colors, planes, bpp), data[off:off + size]))
    return images


def build_rsrc(base_rva, resources):
    """resources: {type_id: {name_id: {lang: bytes}}} -> bajty sekcji zasobów."""
    # układ: wszystkie katalogi, potem wpisy danych (leaf), potem same dane
    types = sorted(resources)
    dirs = []  # (level, key) w kolejności zapisu

    def dir_size(n):
        return 16 + 8 * n

    # policz offsety katalogów
    off = dir_size(len(types))
    name_dir_off = {}
    for t in types:
        name_dir_off[t] = off
        off += dir_size(len(resources[t]))
    lang_dir_off = {}
    for t in types:
        for n in sorted(resources[t]):
            lang_dir_off[(t, n)] = off
            off += dir_size(len(resources[t][n]))
    leaf_off = {}
    for t in types:
        for n in sorted(resources[t]):
            for l in sorted(resources[t][n]):
                leaf_off[(t, n, l)] = off
                off += 16
    data_off = {}
    for t in types:
        for n in sorted(resources[t]):
            for l in sorted(resources[t][n]):
                off = align(off, 8)
                data_off[(t, n, l)] = off
                off += len(resources[t][n][l])
    out = bytearray(align(off, 8))

    def write_dir(at, entries):
        struct.pack_into('<IIHHHH', out, at, 0, 0, 4, 0, 0, len(entries))
        for i, (ident, target, is_dir) in enumerate(entries):
            struct.pack_into('<II', out, at + 16 + 8 * i, ident, target | (0x80000000 if is_dir else 0))

    write_dir(0, [(t, name_dir_off[t], True) for t in types])
    for t in types:
        write_dir(name_dir_off[t], [(n, lang_dir_off[(t, n)], True) for n in sorted(resources[t])])
        for n in sorted(resources[t]):
            write_dir(lang_dir_off[(t, n)], [(l, leaf_off[(t, n, l)], False) for l in sorted(resources[t][n])])
            for l in sorted(resources[t][n]):
                blob = resources[t][n][l]
                struct.pack_into('<IIII', out, leaf_off[(t, n, l)], base_rva + data_off[(t, n, l)], len(blob), 0, 0)
                out[data_off[(t, n, l)]:data_off[(t, n, l)] + len(blob)] = blob
    return bytes(out)


def patch_launcher(src, dst, ico):
    pe = pefile.PE(src)
    # istniejące zasoby (wersja, manifest) przenosimy do nowej sekcji
    resources = {}
    for t in pe.DIRECTORY_ENTRY_RESOURCE.entries:
        for e in t.directory.entries:
            for l in e.directory.entries:
                d = l.data.struct
                resources.setdefault(t.id, {}).setdefault(e.id, {})[l.id] = pe.get_data(d.OffsetToData, d.Size)
    images = read_ico(ico)
    group = bytearray(struct.pack('<HHH', 0, 1, len(images)))
    for i, ((w, h, colors, planes, bpp), blob) in enumerate(images, 1):
        resources.setdefault(RT_ICON, {})[i] = {1033: blob}
        group += struct.pack('<BBBBHHIH', w, h, colors, 0, planes, bpp, len(blob), i)
    resources[RT_GROUP_ICON] = {1: {1033: bytes(group)}}

    oh = pe.OPTIONAL_HEADER
    sec_rva = align(oh.SizeOfImage, oh.SectionAlignment)
    rsrc = build_rsrc(sec_rva, resources)

    data = bytearray(pe.__data__)
    # usuń podpis Authenticode (po zmianie zasobów i tak byłby nieważny)
    sec_dir = oh.DATA_DIRECTORY[4]
    if sec_dir.VirtualAddress:
        del data[sec_dir.VirtualAddress:]
    raw_ptr = align(len(data), oh.FileAlignment)
    data += b'\0' * (raw_ptr - len(data))
    raw_size = align(len(rsrc), oh.FileAlignment)
    data += rsrc + b'\0' * (raw_size - len(rsrc))

    # nagłówek nowej sekcji
    last = pe.sections[-1]
    hdr_off = last.get_file_offset() + 40
    first_raw = min(s.PointerToRawData for s in pe.sections if s.PointerToRawData)
    assert hdr_off + 40 <= first_raw, 'brak miejsca na nagłówek sekcji'
    struct.pack_into('<8sIIIIIIHHI', data, hdr_off, b'.tbrsrc', len(rsrc), sec_rva, raw_size, raw_ptr, 0, 0, 0, 0, 0x40000040)

    pe2 = pefile.PE(data=bytes(data), fast_load=True)
    pe2.FILE_HEADER.NumberOfSections += 1
    pe2.OPTIONAL_HEADER.SizeOfImage = align(sec_rva + len(rsrc), oh.SectionAlignment)
    pe2.OPTIONAL_HEADER.DATA_DIRECTORY[2].VirtualAddress = sec_rva
    pe2.OPTIONAL_HEADER.DATA_DIRECTORY[2].Size = len(rsrc)
    pe2.OPTIONAL_HEADER.DATA_DIRECTORY[4].VirtualAddress = 0
    pe2.OPTIONAL_HEADER.DATA_DIRECTORY[4].Size = 0
    pe2.OPTIONAL_HEADER.CheckSum = 0
    out = bytearray(pe2.write())
    pe3 = pefile.PE(data=bytes(out))
    pe3.OPTIONAL_HEADER.CheckSum = pe3.generate_checksum()
    pe3.write(dst)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--jdk', required=True)
    ap.add_argument('--runtime', required=True)
    ap.add_argument('--input', required=True)
    ap.add_argument('--main-jar', required=True)
    ap.add_argument('--main-class', required=True)
    ap.add_argument('--name', required=True)
    ap.add_argument('--icon', required=True)
    ap.add_argument('--version', required=True)
    ap.add_argument('--java-option', action='append', default=[])
    ap.add_argument('--console', action='store_true')
    ap.add_argument('--patch-icon', action='store_true',
                    help='wklej ikonę do .exe (usuwa podpis Eclipse Adoptium - Smart App Control w Windows 11 wtedy blokuje program)')
    ap.add_argument('--dest', required=True)
    a = ap.parse_args()

    root = os.path.join(a.dest, a.name)
    if os.path.exists(root):
        shutil.rmtree(root)
    os.makedirs(os.path.join(root, 'app'))

    jmod = zipfile.ZipFile(os.path.join(a.jdk, 'jmods', 'jdk.jpackage.jmod'))
    launcher = 'jpackageapplauncher.exe' if a.console else 'jpackageapplauncherw.exe'
    tmp = os.path.join(a.dest, '.launcher.exe')
    with open(tmp, 'wb') as f:
        f.write(jmod.read('classes/jdk/jpackage/internal/resources/' + launcher))
    if a.patch_icon:
        patch_launcher(tmp, os.path.join(root, a.name + '.exe'), a.icon)
        os.remove(tmp)
    else:
        # launcher zostaje bajt w bajt jak w JDK - z ważnym podpisem Authenticode (Smart App Control go przepuszcza)
        shutil.move(tmp, os.path.join(root, a.name + '.exe'))
    shutil.copy(a.icon, os.path.join(root, a.name + '.ico'))

    jars = sorted(f for f in os.listdir(a.input) if f.endswith('.jar'))
    for j in jars:
        shutil.copy(os.path.join(a.input, j), os.path.join(root, 'app', j))
    cfg = ['[Application]', 'app.mainclass=' + a.main_class, 'app.classpath=$APPDIR\\' + a.main_jar]
    cfg += ['app.classpath=$APPDIR\\' + j for j in jars if j != a.main_jar]
    cfg += ['', '[JavaOptions]', 'java-options=-Djpackage.app-version=' + a.version]
    cfg += ['java-options=' + o for o in a.java_option]
    with open(os.path.join(root, 'app', a.name + '.cfg'), 'w', newline='\r\n') as f:
        f.write('\n'.join(cfg) + '\n')

    shutil.copytree(a.runtime, os.path.join(root, 'runtime'))
    # zapasowe uruchamianie przez podpisany javaw.exe
    opts = ' '.join('"' + o.replace('$APPDIR', '%~dp0app') + '"' for o in a.java_option)
    bat = ['@echo off', 'rem Zapasowe uruchamianie TBoty (gdy Windows blokuje TBoty.exe)',
           'start "" "%~dp0runtime\\bin\\javaw.exe" ' + opts + ' -cp "%~dp0app\\*" ' + a.main_class]
    with open(os.path.join(root, a.name + '.bat'), 'w', newline='\r\n') as f:
        f.write('\n'.join(bat) + '\n')
    imp = ['@echo off', 'chcp 65001 >nul',
           'rem Przenosi nicki z moda (.minecraft\\config\\easybot.txt) do TBoty.',
           'rem To samo robi przycisk "Nicki z moda" w oknie TBoty (zakladka Konsola).',
           'if not exist "%~dp0runtime\\bin\\java.exe" (',
           '  echo Nie ma "%~dp0runtime\\bin\\java.exe".',
           '  echo Rozpakuj CALY folder TBoty z zipa i uruchom ten plik z rozpakowanego folderu.',
           '  echo Albo uzyj przycisku "Nicki z moda" w oknie TBoty.',
           '  pause', '  exit /b 1', ')',
           '"%~dp0runtime\\bin\\java.exe" -Dstdout.encoding=UTF-8 ' + opts + ' -cp "%~dp0app\\*" pl.tboty.ModImport %*',
           'if errorlevel 1 echo Blad uruchamiania Javy (kod %errorlevel%). Uzyj przycisku "Nicki z moda" w oknie TBoty.',
           'echo.', 'pause']
    with open(os.path.join(root, 'Importuj nicki z moda.bat'), 'w', newline='\r\n', encoding='utf-8') as f:
        f.write('\n'.join(imp) + '\n')
    print('OK:', root)


if __name__ == '__main__':
    main()
