#!/usr/bin/env python3
"""Generator paczki tekstur "Zużycie zbroi".

Użycie: python3 generuj.py <vanilla-1.21.1> <vanilla-nowa> <katalog_wyjściowy>
gdzie <vanilla-*> to rozpakowane pliki assets/ z client.jar (1.21.1 i 1.21.4+).
"""
import colorsys, json, os, sys
from PIL import Image

OLD, NEW, OUT = sys.argv[1:4]
NS = "zuzycie"

# przedmiot -> maksymalna wytrzymałość
ITEMS = {
    "diamond_helmet": 363, "diamond_chestplate": 528, "diamond_leggings": 495, "diamond_boots": 429,
    "netherite_helmet": 407, "netherite_chestplate": 592, "netherite_leggings": 555, "netherite_boots": 481,
    "turtle_helmet": 275, "elytra": 432,
}
# pozostała wytrzymałość <= próg -> kolor
LEVELS = [  # (nazwa, próg, kolor RGB)
    ("zolty", 200, (255, 221, 0)),
    ("pomaranczowy", 150, (255, 128, 0)),
    ("czerwony", 100, (235, 20, 20)),
]

def wjson(path, data):
    path = os.path.join(OUT, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2)

def przekoloruj(src_path, out_rel, color):
    """Oryginalna tekstura z podmienionym odcieniem: błyski, cieniowanie i kontur zostają.
    Ciemne/szare tekstury (netheryt, elytra) są rozjaśniane, żeby kolor był tak wyraźny jak na diamentach."""
    src = Image.open(src_path).convert("RGBA")
    px = src.load()
    hue = colorsys.rgb_to_hsv(*[c / 255 for c in color])[0]
    pix = [(x, y) for y in range(src.height) for x in range(src.width) if px[x, y][3]]
    hsv = {p: colorsys.rgb_to_hsv(*[c / 255 for c in px[p][:3]]) for p in pix}
    szara = sum(h[1] for h in hsv.values()) / len(hsv) < 0.3
    vmax = max(h[2] for h in hsv.values())
    out = Image.new("RGBA", src.size)
    o = out.load()
    for p in pix:
        _, sat, val = hsv[p]
        if szara:  # rozciągnij jasność do poziomu diamentu i mocno nasyć
            val = min(1.0, 0.12 + 0.95 * val / vmax)
            sat = 0.8 - 0.35 * val ** 3  # najjaśniejsze piksele lekko bielsze = błysk
        elif sat > 0.15 or val < 0.85:  # białe błyski zostawiamy białe
            sat = max(sat, 0.55)
        o[p] = tuple(int(c * 255) for c in colorsys.hsv_to_rgb(hue, sat, val)) + (px[p][3],)
    path = os.path.join(OUT, out_rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    out.save(path)

# ---- zbroja założona na postać: tylko z OptiFine (CIT); w czystej grze te pliki są ignorowane ----
CIT = "assets/minecraft/optifine/cit/zuzycie"
NOSZONE = {  # przedmiot -> (typ CIT, {nazwa w CIT: tekstura vanilla 1.21.1})
    **{f"{m}_{c}": ("armor", {f"{m2}_layer_{l}": f"textures/models/armor/{m2}_layer_{l}"
                               for l in (1, 2)})
       for m, m2 in (("diamond", "diamond"), ("netherite", "netherite"))
       for c in ("helmet", "chestplate", "leggings", "boots")},
    "turtle_helmet": ("armor", {"turtle_layer_1": "textures/models/armor/turtle_layer_1"}),
    "elytra": ("elytra", {"": "textures/entity/elytra"}),
}
def cit(item):
    maxd = ITEMS[item]
    typ, tex = NOSZONE[item]
    granice = [l for _, l, _ in LEVELS] + [0]
    for i, (name, left, color) in enumerate(LEVELS):
        lines = [f"type={typ}", f"items=minecraft:{item}",
                 f"damage={maxd - left}-{maxd - granice[i + 1] - 1 if i + 1 < len(LEVELS) else maxd}"]
        for key, rel in tex.items():
            plik = f"{rel.rsplit('/', 1)[1]}_{name}"
            if not os.path.exists(os.path.join(OUT, CIT, plik + ".png")):
                przekoloruj(os.path.join(OLD, f"assets/minecraft/{rel}.png"), f"{CIT}/{plik}.png", color)
            lines.append(f"texture.{key}={plik}" if key else f"texture={plik}")
        path = os.path.join(OUT, CIT, f"{item}_{name}.properties")
        with open(path, "w") as f:
            f.write("\n".join(lines) + "\n")

for item, maxd in ITEMS.items():
    # modele ostrzegawcze: cały przedmiot w kolorze
    for name, _, color in LEVELS:
        przekoloruj(os.path.join(NEW, f"assets/minecraft/textures/item/{item}.png"),
                    f"assets/{NS}/textures/item/{item}_{name}.png", color)
        wjson(f"assets/{NS}/models/item/{item}_{name}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"{NS}:item/{item}_{name}"},
        })

    cit(item)

    # --- 1.21.1–1.21.3: overrides z predykatem "damage" (ułamek damage/max) ---
    with open(os.path.join(OLD, f"assets/minecraft/models/item/{item}.json")) as f:
        model = json.load(f)
    ov = model.get("overrides", [])
    for name, left, _ in LEVELS:  # rosnąco – ostatni pasujący wygrywa
        ov.append({"predicate": {"damage": round((maxd - left - 0.5) / maxd, 6)},
                   "model": f"{NS}:item/{item}_{name}"})
    model["overrides"] = ov
    wjson(f"assets/minecraft/models/item/{item}.json", model)

    # --- 1.21.4+: definicje przedmiotów z range_dispatch po damage ---
    with open(os.path.join(NEW, f"assets/minecraft/items/{item}.json")) as f:
        vanilla = json.load(f)
    wjson(f"assets/minecraft/items/{item}.json", {"model": {
        "type": "minecraft:range_dispatch",
        "property": "minecraft:damage",
        "normalize": False,
        "entries": [{"threshold": maxd - left,
                     "model": {"type": "minecraft:model", "model": f"{NS}:item/{item}_{name}"}}
                    for name, left, _ in LEVELS],
        "fallback": vanilla["model"],
    }})

wjson("pack.mcmeta", {"pack": {
    "description": "§eZużycie zbroi§r: §e≤200 §6≤150 §c≤100",
    "pack_format": 34,
    "supported_formats": {"min_inclusive": 34, "max_inclusive": 200},
    "min_format": 34,
    "max_format": 200,
}})

# ikona paczki
icon = Image.new("RGBA", (64, 64), (30, 30, 30, 255))
for i, (_, _, c) in enumerate(LEVELS):
    for y in range(8, 56):
        for x in range(4 + i * 20, 20 + i * 20):
            icon.putpixel((x, y), c + (255,))
icon.save(os.path.join(OUT, "pack.png"))
print("OK")
