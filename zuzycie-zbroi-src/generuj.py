#!/usr/bin/env python3
"""Generator paczki tekstur "Zużycie zbroi".

Użycie: python3 generuj.py <vanilla-1.21.1> <vanilla-nowa> <katalog_wyjściowy>
gdzie <vanilla-*> to rozpakowane pliki assets/ z client.jar (1.21.1 i 1.21.4+).
"""
import json, os, sys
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

def przekoloruj(item, name, color):
    """Kopia oryginalnej tekstury przedmiotu w całości w danym kolorze (zachowuje cieniowanie)."""
    src = Image.open(os.path.join(NEW, f"assets/minecraft/textures/item/{item}.png")).convert("RGBA")
    px = src.load()
    lums = [0.299 * r + 0.587 * g + 0.114 * b for r, g, b, a in (px[x, y] for y in range(src.height) for x in range(src.width)) if a]
    lo, hi = min(lums), max(lums)
    out = Image.new("RGBA", src.size)
    o = out.load()
    for y in range(src.height):
        for x in range(src.width):
            r, g, b, a = px[x, y]
            if not a:
                continue
            l = (0.299 * r + 0.587 * g + 0.114 * b - lo) / ((hi - lo) or 1)
            k = 0.35 + 0.85 * l  # ciemne krawędzie zostają ciemne, środek jasny
            o[x, y] = tuple(min(255, int(c * k)) for c in color) + (a,)
    path = os.path.join(OUT, f"assets/{NS}/textures/item/{item}_{name}.png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    out.save(path)

for item, maxd in ITEMS.items():
    # modele ostrzegawcze: cały przedmiot w kolorze
    for name, _, color in LEVELS:
        przekoloruj(item, name, color)
        wjson(f"assets/{NS}/models/item/{item}_{name}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"{NS}:item/{item}_{name}"},
        })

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
