#!/usr/bin/env python3
"""
Generator datapacka CustomStructures: 15 struktur (szablony NBT), worldgen, loot tables, tagi biomów.

Szablony zapisywane są w formacie Minecraft 1.21.4 (DataVersion 4189). Nowsze wersje (np. 1.21.11)
same aktualizują je przez DataFixer, więc ten sam datapack działa na 1.21.4 i nowszych.

Użycie:  python3 tools/generate_datapack.py [katalog_wyjściowy]
Domyślnie: src/main/resources/custom_structures
"""
import gzip
import io
import json
import math
import os
import random
import shutil
import struct
import sys

DATA_VERSION = 4189  # 1.21.4
NS = "cs"

# ----------------------------------------------------------------------------- NBT

TAG_END, TAG_BYTE, TAG_SHORT, TAG_INT, TAG_LONG, TAG_FLOAT, TAG_DOUBLE = 0, 1, 2, 3, 4, 5, 6
TAG_STRING, TAG_LIST, TAG_COMPOUND = 8, 9, 10


class Byte(int): pass
class Short(int): pass
class Long(int): pass
class Float(float): pass
class Double(float): pass


def _tag_type(v):
    if isinstance(v, bool): return TAG_BYTE
    if isinstance(v, Byte): return TAG_BYTE
    if isinstance(v, Short): return TAG_SHORT
    if isinstance(v, Long): return TAG_LONG
    if isinstance(v, int): return TAG_INT
    if isinstance(v, Float): return TAG_FLOAT
    if isinstance(v, (Double, float)): return TAG_DOUBLE
    if isinstance(v, str): return TAG_STRING
    if isinstance(v, list): return TAG_LIST
    if isinstance(v, dict): return TAG_COMPOUND
    raise TypeError(type(v))


def _write_str(out, s):
    b = s.encode("utf-8")
    out.write(struct.pack(">H", len(b)))
    out.write(b)


def _write_payload(out, t, v):
    if t == TAG_BYTE: out.write(struct.pack(">b", int(v)))
    elif t == TAG_SHORT: out.write(struct.pack(">h", v))
    elif t == TAG_INT: out.write(struct.pack(">i", v))
    elif t == TAG_LONG: out.write(struct.pack(">q", v))
    elif t == TAG_FLOAT: out.write(struct.pack(">f", v))
    elif t == TAG_DOUBLE: out.write(struct.pack(">d", v))
    elif t == TAG_STRING: _write_str(out, v)
    elif t == TAG_LIST:
        et = _tag_type(v[0]) if v else TAG_END
        out.write(struct.pack(">bi", et, len(v)))
        for e in v:
            _write_payload(out, et, e)
    elif t == TAG_COMPOUND:
        for k, e in v.items():
            et = _tag_type(e)
            out.write(struct.pack(">b", et))
            _write_str(out, k)
            _write_payload(out, et, e)
        out.write(b"\x00")


def write_nbt_gz(path, root):
    buf = io.BytesIO()
    buf.write(struct.pack(">b", TAG_COMPOUND))
    _write_str(buf, "")
    _write_payload(buf, TAG_COMPOUND, root)
    with open(path, "wb") as f:
        # mtime=0 -> powtarzalny wynik
        with gzip.GzipFile(fileobj=f, mode="wb", mtime=0) as gz:
            gz.write(buf.getvalue())


# ----------------------------------------------------------------------------- szablon

def parse_state(s):
    if "[" in s:
        name, props = s[:-1].split("[", 1)
        p = dict(kv.split("=") for kv in props.split(","))
    else:
        name, p = s, {}
    if ":" not in name:
        name = "minecraft:" + name
    return name, p


class Template:
    def __init__(self, sx, sy, sz, seed=0):
        self.size = (sx, sy, sz)
        self.blocks = {}
        self.entities = []
        self.rng = random.Random(seed)

    def inside(self, x, y, z):
        return 0 <= x < self.size[0] and 0 <= y < self.size[1] and 0 <= z < self.size[2]

    def set(self, x, y, z, state, nbt=None):
        if self.inside(x, y, z):
            self.blocks[(x, y, z)] = (state, nbt)

    def get(self, x, y, z):
        e = self.blocks.get((x, y, z))
        return e[0] if e else None

    def fill(self, x1, y1, z1, x2, y2, z2, state):
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    self.set(x, y, z, state)

    def walls(self, x1, y1, z1, x2, y2, z2, state):
        for y in range(y1, y2 + 1):
            for x in range(x1, x2 + 1):
                self.set(x, y, z1, state); self.set(x, y, z2, state)
            for z in range(z1, z2 + 1):
                self.set(x1, y, z, state); self.set(x2, y, z, state)

    def room(self, x1, y1, z1, x2, y2, z2, wall, floor=None, ceil=None):
        """Zamknięte pomieszczenie: wnętrze wypełnione powietrzem."""
        self.fill(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1, "air")
        self.walls(x1, y1, z1, x2, y2, z2, wall)
        self.fill(x1, y1, z1, x2, y1, z2, floor or wall)
        if ceil:
            self.fill(x1, y2, z1, x2, y2, z2, ceil)

    def disk(self, cx, cz, r, y, state):
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                if (x - cx) ** 2 + (z - cz) ** 2 <= r * r + r * 0.8:
                    self.set(x, y, z, state)

    def ring(self, cx, cz, r, y1, y2, state, thickness=1):
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                d = math.sqrt((x - cx) ** 2 + (z - cz) ** 2)
                if r - thickness < d <= r + 0.4:
                    for y in range(y1, y2 + 1):
                        self.set(x, y, z, state)

    def cyl_air(self, cx, cz, r, y1, y2):
        for y in range(y1, y2 + 1):
            self.disk(cx, cz, r, y, "air")

    def decay(self, chance, keep_below=1, protect=()):
        """Losowo usuwa bloki (ruiny)."""
        for pos, (state, nbt) in list(self.blocks.items()):
            if pos[1] < keep_below or state == "air" or nbt is not None or pos in protect:
                continue
            if self.rng.random() < chance:
                del self.blocks[pos]

    def chest(self, x, y, z, facing, loot, block="chest"):
        self.set(x, y, z, f"{block}[facing={facing}]", {"id": "minecraft:" + block, "LootTable": f"{NS}:chests/{loot}"})

    def barrel(self, x, y, z, facing, loot):
        self.set(x, y, z, f"barrel[facing={facing}]", {"id": "minecraft:barrel", "LootTable": f"{NS}:chests/{loot}"})

    def spawner(self, x, y, z, mob, delay=200):
        self.set(x, y, z, "spawner", {
            "id": "minecraft:mob_spawner",
            "SpawnData": {"entity": {"id": "minecraft:" + mob}},
            "SpawnPotentials": [{"weight": 1, "data": {"entity": {"id": "minecraft:" + mob}}}],
            "Delay": Short(delay), "MinSpawnDelay": Short(200), "MaxSpawnDelay": Short(600),
            "SpawnCount": Short(3), "MaxNearbyEntities": Short(6), "RequiredPlayerRange": Short(16),
            "SpawnRange": Short(4),
        })

    def entity(self, x, y, z, nbt):
        self.entities.append({
            "pos": [Double(x + 0.5), Double(y), Double(z + 0.5)],
            "blockPos": [x, y, z],
            "nbt": nbt,
        })

    def save(self, path):
        palette, index, blocks = [], {}, []
        for (x, y, z), (state, nbt) in sorted(self.blocks.items(), key=lambda kv: (kv[0][1], kv[0][2], kv[0][0])):
            if state not in index:
                index[state] = len(palette)
                name, props = parse_state(state)
                entry = {"Name": name}
                if props:
                    entry["Properties"] = props
                palette.append(entry)
            b = {"pos": [x, y, z], "state": index[state]}
            if nbt is not None:
                b["nbt"] = nbt
            blocks.append(b)
        root = {
            "DataVersion": DATA_VERSION,
            "size": list(self.size),
            "palette": palette,
            "blocks": blocks,
            "entities": self.entities,
        }
        write_nbt_gz(path, root)


# ----------------------------------------------------------------------------- bossowie

def boss(mob, name, color, health, damage, armor, loot, speed=None, extra=None):
    attrs = [
        {"id": "minecraft:max_health", "base": Double(health)},
        {"id": "minecraft:attack_damage", "base": Double(damage)},
        {"id": "minecraft:armor", "base": Double(armor)},
        {"id": "minecraft:knockback_resistance", "base": Double(0.8)},
        {"id": "minecraft:follow_range", "base": Double(40)},
    ]
    if speed:
        attrs.append({"id": "minecraft:movement_speed", "base": Double(speed)})
    nbt = {
        "id": "minecraft:" + mob,
        "CustomName": json.dumps({"text": name, "color": color, "bold": True}),
        "CustomNameVisible": Byte(1),
        "Health": Float(health),
        "PersistenceRequired": Byte(1),
        "CanPickUpLoot": Byte(0),
        "DeathLootTable": f"{NS}:entities/{loot}",
        "attributes": attrs,
        "HandDropChances": [Float(0), Float(0)],
        "ArmorDropChances": [Float(0), Float(0), Float(0), Float(0)],
    }
    if extra:
        nbt.update(extra)
    return nbt


def item(i, count=1):
    return {"id": "minecraft:" + i, "count": count}


# ----------------------------------------------------------------------------- struktury

def wieza_maga():
    t = Template(13, 26, 13, 1)
    c = 6
    t.fill(1, 0, 1, 11, 0, 11, "cobblestone")
    t.disk(c, c, 5, 0, "stone_bricks")
    t.cyl_air(c, c, 4, 1, 20)
    t.ring(c, c, 5, 1, 20, "stone_bricks")
    for y in range(1, 21, 3):
        t.ring(c, c, 5, y, y, "mossy_stone_bricks" if y % 2 else "cracked_stone_bricks")
    for y in (7, 14):
        t.disk(c, c, 4, y, "spruce_planks")
        t.set(c + 3, y, c, "air")
    for y in range(1, 21):
        t.set(c + 3, y, c, "ladder[facing=west]")
    t.set(c + 4, y, c, "stone_bricks")
    t.disk(c, c, 6, 21, "stone_brick_slab[type=bottom]")
    t.disk(c, c, 5, 21, "stone_bricks")
    t.set(c + 3, 21, c, "air")
    t.ring(c, c, 5, 22, 22, "stone_brick_wall")
    for r, y in ((4, 23), (3, 24), (1, 25)):
        t.disk(c, c, r, y, "purple_terracotta")
    for y in (3, 4, 10, 11, 17, 18):
        for dx, dz in ((0, -5), (-5, 0), (0, 5)):
            t.set(c + dx, y, c + dz, "glass_pane")
    t.set(c, 1, c - 5, "air"); t.set(c, 2, c - 5, "air")
    t.set(c, 1, c - 4, "air")
    for x in (c - 3, c - 2, c + 2):
        t.set(x, 8, c + 3, "bookshelf"); t.set(x, 9, c + 3, "bookshelf")
    t.set(c, 8, c, "enchanting_table")
    t.set(c - 2, 15, c - 2, "brewing_stand")
    t.set(c + 2, 15, c - 2, "lectern[facing=south]")
    t.chest(c - 2, 15, c + 2, "north", "wieza_maga")
    t.chest(c - 3, 1, c, "east", "wieza_maga")
    t.set(c, 22, c, "lantern")
    return t


def opuszczona_chata():
    t = Template(11, 9, 9, 2)
    t.fill(0, 0, 0, 10, 0, 8, "cobblestone")
    t.room(1, 0, 1, 9, 4, 7, "spruce_planks", floor="spruce_planks")
    for x, z in ((1, 1), (9, 1), (1, 7), (9, 7)):
        t.fill(x, 1, z, x, 4, z, "spruce_log")
    for y, inset in ((5, 0), (6, 1), (7, 2)):
        t.fill(1, y, 1 + inset, 9, y, 7 - inset, "dark_oak_planks")
    t.fill(1, 8, 4, 9, 8, 4, "dark_oak_slab[type=bottom]")
    t.set(5, 1, 1, "air"); t.set(5, 2, 1, "air")
    t.set(5, 1, 1, "spruce_door[facing=south,half=lower,hinge=left]")
    t.set(5, 2, 1, "spruce_door[facing=south,half=upper,hinge=left]")
    t.set(3, 2, 7, "glass_pane"); t.set(7, 2, 7, "glass_pane")
    t.set(2, 1, 6, "crafting_table"); t.set(3, 1, 6, "furnace[facing=north]")
    t.chest(8, 1, 6, "north", "opuszczona_chata")
    t.set(8, 1, 2, "red_bed[facing=north,part=foot]"); t.set(8, 1, 3, "red_bed[facing=north,part=head]")
    for p in ((2, 3, 2), (8, 3, 5), (5, 3, 4), (3, 3, 6)):
        t.set(*p, "cobweb")
    t.set(5, 3, 4, "lantern[hanging=true]")
    t.decay(0.04, keep_below=1, protect={(5, 1, 1), (5, 2, 1)})
    return t


def ruiny_swiatyni():
    t = Template(17, 10, 17, 3)
    t.fill(0, 0, 0, 16, 0, 16, "cut_sandstone")
    t.fill(2, 1, 2, 14, 1, 14, "smooth_sandstone")
    t.fill(3, 2, 3, 13, 9, 13, "air")
    for x in (3, 7, 9, 13):
        for z in (3, 13):
            t.fill(x, 2, z, x, 8, z, "chiseled_sandstone" if x in (7, 9) else "sandstone")
    for z in (7, 9):
        t.fill(3, 2, z, 3, 8, z, "sandstone"); t.fill(13, 2, z, 13, 8, z, "sandstone")
    t.walls(2, 9, 2, 14, 9, 14, "cut_sandstone")
    t.fill(6, 2, 6, 10, 2, 10, "orange_terracotta")
    t.set(8, 2, 8, "blue_terracotta")
    t.fill(7, 3, 7, 9, 3, 9, "sandstone_slab[type=bottom]")
    # skarbiec pod podłogą
    t.fill(6, -0, 6, 10, 0, 10, "sandstone")
    t.chest(8, 3, 8, "south", "ruiny_swiatyni")
    t.chest(4, 2, 12, "east", "ruiny_swiatyni")
    t.spawner(12, 2, 4, "husk")
    t.decay(0.35, keep_below=3, protect={(8, 3, 8), (4, 2, 12), (12, 2, 4)})
    return t


def obozowisko_bandytow():
    t = Template(19, 7, 19, 4)
    t.fill(0, 0, 0, 18, 0, 18, "coarse_dirt")
    for x in range(0, 19):
        for z in range(0, 19):
            if t.rng.random() < 0.3:
                t.set(x, 0, z, "dirt_path")
    t.walls(0, 1, 0, 18, 1, 18, "oak_fence")
    t.set(9, 1, 0, "air"); t.set(8, 1, 0, "air"); t.set(10, 1, 0, "air")

    def tent(x0, z0, color):
        t.fill(x0, 1, z0, x0 + 4, 4, z0 + 4, "air")
        for y, i in ((1, 0), (2, 0), (3, 1), (4, 2)):
            for z in range(z0, z0 + 5):
                t.set(x0 + i, y, z, f"{color}_wool"); t.set(x0 + 4 - i, y, z, f"{color}_wool")
        t.set(x0 + 2, 4, z0, f"{color}_wool"); t.set(x0 + 2, 4, z0 + 4, f"{color}_wool")
        t.set(x0 + 2, 1, z0, "air"); t.set(x0 + 2, 2, z0, "air")
    tent(2, 11, "brown"); tent(12, 11, "gray"); tent(12, 2, "black")
    t.set(9, 1, 9, "campfire[lit=true]")
    for dx, dz in ((-1, -1), (1, 1), (-1, 1), (1, -1)):
        t.set(9 + dx, 1, 9 + dz, "spruce_slab[type=bottom]")
    t.chest(4, 1, 14, "north", "obozowisko_bandytow")
    t.barrel(14, 1, 14, "up", "obozowisko_bandytow")
    t.chest(14, 1, 5, "north", "obozowisko_bandytow")
    t.fill(3, 1, 3, 4, 2, 4, "hay_block")
    t.set(6, 1, 3, "crafting_table"); t.set(7, 1, 3, "smithing_table")
    t.set(2, 2, 2, "lantern"); t.set(2, 1, 2, "oak_fence")
    t.entity(9, 1, 6, {"id": "minecraft:pillager", "PersistenceRequired": Byte(1)})
    t.entity(6, 1, 9, {"id": "minecraft:pillager", "PersistenceRequired": Byte(1)})
    return t


def stara_latarnia():
    t = Template(11, 28, 11, 5)
    c = 5
    t.disk(c, c, 5, 0, "stone_bricks")
    t.cyl_air(c, c, 2, 1, 21)
    for y in range(1, 22):
        t.ring(c, c, 3, y, y, "white_concrete" if (y // 3) % 2 == 0 else "red_concrete")
    for y in range(1, 22):
        t.set(c + 2, y, c, "ladder[facing=west]")
    t.set(c + 3, 1, c, "stone_bricks")
    t.set(c, 1, c - 3, "air"); t.set(c, 2, c - 3, "air")
    t.disk(c, c, 4, 22, "stone_brick_slab[type=top]")
    t.disk(c, c, 3, 22, "stone_bricks")
    t.set(c + 2, 22, c, "air")
    t.ring(c, c, 4, 23, 23, "iron_bars")
    t.fill(c - 1, 23, c - 1, c + 1, 25, c + 1, "glass")
    t.set(c, 24, c, "glowstone"); t.set(c, 23, c, "glowstone"); t.set(c, 25, c, "glowstone")
    t.disk(c, c, 2, 26, "red_concrete")
    t.set(c, 27, c, "lightning_rod")
    t.chest(c - 1, 1, c + 1, "north", "stara_latarnia")
    t.chest(c - 3, 23, c, "east", "stara_latarnia")
    t.set(c - 3, 23, c, "air")
    t.chest(c + 1, 23, c + 3, "north", "stara_latarnia")
    t.set(c + 1, 23, c + 3, "air")
    t.chest(c - 1, 23, c - 2, "south", "stara_latarnia")
    return t


def lesna_kapliczka():
    t = Template(9, 9, 9, 6)
    t.fill(0, 0, 0, 8, 0, 8, "mossy_cobblestone")
    t.fill(2, 1, 2, 6, 1, 6, "stone_bricks")
    for x, z in ((2, 2), (6, 2), (2, 6), (6, 6)):
        t.fill(x, 2, z, x, 5, z, "mossy_stone_brick_wall")
    t.fill(3, 2, 3, 5, 5, 5, "air")
    t.fill(1, 6, 1, 7, 6, 7, "mossy_stone_brick_slab[type=bottom]")
    t.fill(2, 6, 2, 6, 6, 6, "mossy_stone_bricks")
    t.fill(3, 7, 3, 5, 7, 5, "mossy_stone_brick_slab[type=bottom]")
    t.set(4, 7, 4, "mossy_stone_bricks"); t.set(4, 8, 4, "lantern")
    t.set(4, 2, 5, "chiseled_stone_bricks")
    t.set(4, 3, 5, "candle[candles=3,lit=true]")
    t.set(3, 2, 5, "flower_pot"); t.set(5, 2, 5, "potted_lily_of_the_valley")
    t.chest(4, 2, 4, "north", "lesna_kapliczka")
    for p in ((0, 1, 0), (8, 1, 8), (8, 1, 0), (0, 1, 8)):
        t.set(*p, "fern")
    return t


def kopalnia_krasnoludow():
    # 12 warstw pod ziemią + budynek wejścia
    t = Template(15, 20, 15, 7)
    g = 12
    t.fill(0, g, 0, 14, g, 14, "gravel")
    t.room(3, g, 3, 11, g + 5, 11, "spruce_planks", floor="cobblestone", ceil="spruce_slab[type=top]")
    for x, z in ((3, 3), (11, 3), (3, 11), (11, 11)):
        t.fill(x, g + 1, z, x, g + 5, z, "stripped_spruce_log")
    t.fill(7, g + 1, 3, 7, g + 3, 3, "air")
    t.set(7, g + 4, 3, "chiseled_stone_bricks")
    t.fill(2, g + 6, 2, 12, g + 6, 12, "spruce_slab[type=bottom]")
    # szyb
    t.fill(6, 1, 6, 8, g, 8, "air")
    t.walls(5, 0, 5, 9, g - 1, 9, "stone_bricks")
    for y in range(1, g + 1):
        t.set(6, y, 8, "ladder[facing=north]")
    t.set(6, g, 9, "spruce_planks")
    # chodniki na dole
    t.fill(1, 1, 6, 13, 3, 8, "air")
    t.fill(6, 1, 1, 8, 3, 13, "air")
    t.fill(1, 0, 6, 13, 0, 8, "cobblestone"); t.fill(6, 0, 1, 8, 0, 13, "cobblestone")
    for x in (2, 12):
        t.fill(x, 1, 6, x, 3, 6, "spruce_fence"); t.fill(x, 1, 8, x, 3, 8, "spruce_fence")
        t.fill(x, 4, 6, x, 4, 8, "spruce_planks")
    t.fill(1, 1, 7, 5, 1, 7, "rail[shape=east_west]")
    for p in ((1, 2, 6), (13, 2, 8), (7, 2, 1), (7, 2, 13)):
        t.set(*p, "wall_torch[facing=south]" if p[2] == 6 else "lantern")
    for p in ((1, 1, 6), (13, 1, 6), (6, 1, 13), (8, 1, 1)):
        t.set(*p, "iron_ore")
    t.set(13, 1, 7, "deepslate_gold_ore"); t.set(7, 3, 13, "deepslate_diamond_ore")
    t.chest(1, 1, 8, "east", "kopalnia_krasnoludow")
    t.chest(8, 1, 13, "north", "kopalnia_krasnoludow")
    t.barrel(4, g + 1, 10, "up", "kopalnia_krasnoludow")
    t.set(10, g + 1, 10, "anvil[facing=north]")
    t.set(10, g + 1, 4, "blast_furnace[facing=west]")
    return t


def chatka_wiedzmy():
    t = Template(11, 11, 11, 8)
    for x, z in ((2, 2), (8, 2), (2, 8), (8, 8)):
        t.fill(x, 0, z, x, 3, z, "dark_oak_log")
    t.fill(1, 4, 1, 9, 4, 9, "dark_oak_planks")
    t.room(2, 4, 2, 8, 8, 8, "dark_oak_planks", floor="dark_oak_planks")
    for x, z in ((2, 2), (8, 2), (2, 8), (8, 8)):
        t.fill(x, 5, z, x, 8, z, "mangrove_log")
    for y, i in ((9, 0), (10, 2)):
        t.fill(1 + i, y, 1 + i, 9 - i, y, 9 - i, "mud_brick_slab[type=bottom]")
    t.fill(2, 9, 2, 8, 9, 8, "mud_bricks")
    t.set(5, 5, 2, "dark_oak_door[facing=south,half=lower,hinge=left]")
    t.set(5, 6, 2, "dark_oak_door[facing=south,half=upper,hinge=left]")
    t.fill(5, 0, 0, 5, 3, 0, "ladder[facing=north]")
    t.set(5, 4, 0, "dark_oak_planks"); t.set(5, 4, 1, "dark_oak_planks")
    t.fill(5, 0, 1, 5, 3, 1, "dark_oak_planks")
    t.set(4, 4, 1, "dark_oak_fence"); t.set(6, 4, 1, "dark_oak_fence")
    t.set(5, 5, 1, "air"); t.set(5, 6, 1, "air")
    t.set(3, 5, 7, "cauldron"); t.set(4, 5, 7, "brewing_stand")
    t.set(7, 5, 7, "crafting_table")
    t.chest(7, 5, 4, "west", "chatka_wiedzmy")
    t.set(3, 7, 3, "cobweb"); t.set(7, 7, 6, "cobweb")
    t.set(5, 8, 5, "lantern[hanging=true]")
    t.set(2, 6, 5, "glass_pane"); t.set(8, 6, 5, "glass_pane")
    t.set(3, 6, 8, "potted_red_mushroom"); t.set(3, 5, 8, "dark_oak_planks")
    t.entity(5, 5, 5, {"id": "minecraft:witch", "PersistenceRequired": Byte(1)})
    return t


def piramida_schodkowa():
    t = Template(21, 14, 21, 9)
    blocks = ["mossy_cobblestone", "cobblestone", "mossy_stone_bricks"]
    for lvl in range(6):
        a, b = lvl * 2, 20 - lvl * 2
        y1, y2 = lvl * 2, lvl * 2 + 1
        for x in range(a, b + 1):
            for z in range(a, b + 1):
                for y in (y1, y2):
                    t.set(x, y, z, t.rng.choice(blocks))
    for lvl in range(6):
        for y in (lvl * 2 + 1, lvl * 2 + 2):
            t.set(10, y, lvl * 2 - 1 if lvl else 0, "mossy_stone_brick_stairs[facing=south]")
    # komora w środku
    t.fill(6, 1, 6, 14, 6, 14, "air")
    t.walls(5, 1, 5, 15, 7, 15, "chiseled_stone_bricks")
    t.fill(5, 7, 5, 15, 7, 15, "mossy_stone_bricks")
    t.fill(10, 1, 0, 10, 3, 5, "air")
    t.fill(10, 0, 0, 10, 0, 5, "mossy_stone_bricks")
    t.chest(10, 1, 13, "north", "piramida_schodkowa")
    t.chest(7, 1, 7, "east", "piramida_schodkowa")
    t.spawner(13, 1, 7, "cave_spider")
    for p in ((6, 3, 10), (14, 3, 10)):
        t.set(*p, "lantern")
    # świątynka na szczycie
    t.fill(9, 12, 9, 11, 13, 11, "air")
    for x, z in ((9, 9), (11, 9), (9, 11), (11, 11)):
        t.set(x, 12, z, "mossy_stone_brick_wall")
    t.set(10, 12, 10, "gold_block")
    t.fill(9, 13, 9, 11, 13, 11, "mossy_stone_brick_slab[type=bottom]")
    t.fill(0, 0, 0, 20, 0, 20, "mossy_cobblestone")
    for _ in range(60):
        x, z = t.rng.randrange(21), t.rng.randrange(21)
        for y in range(13, 0, -1):
            if t.get(x, y, z) and t.get(x, y, z) != "air" and not t.get(x, y + 1, z):
                t.set(x, y + 1, z, "moss_carpet")
                break
    return t


def lodowa_iglica():
    t = Template(13, 30, 13, 10)
    c = 6
    t.disk(c, c, 6, 0, "snow_block")
    for y in range(1, 28):
        r = max(0, int(5 - y / 5.5))
        t.disk(c, c, r, y, "packed_ice" if y % 4 else "blue_ice")
    t.cyl_air(c, c, 2, 1, 9)
    t.fill(c, 1, c - 5, c, 3, c - 3, "air")
    t.chest(c, 1, c + 1, "north", "lodowa_iglica")
    t.set(c - 1, 1, c, "blue_ice"); t.set(c + 1, 1, c - 1, "lantern")
    for i in range(12):
        a = i * math.pi / 6
        x, z = c + int(round(math.cos(a) * 6)), c + int(round(math.sin(a) * 6))
        for y in range(1, 3 + (i % 3) * 2):
            t.set(x, y, z, "packed_ice")
    t.entity(c, 1, c - 1, {"id": "minecraft:stray", "PersistenceRequired": Byte(1)})
    return t


def arena_czempiona():
    t = Template(31, 10, 31, 11)
    c = 15
    t.disk(c, c, 15, 0, "polished_andesite")
    t.disk(c, c, 11, 0, "sand")
    t.disk(c, c, 3, 0, "red_sandstone")
    for y in range(1, 9):
        t.disk(c, c, 12, y, "air")
    # trybuny
    for i, y in enumerate(range(1, 6)):
        t.ring(c, c, 12 + i, y, y, "stone_bricks", thickness=1)
    t.ring(c, c, 15, 1, 8, "stone_bricks", thickness=1)
    t.ring(c, c, 15, 9, 9, "stone_brick_wall")
    t.ring(c, c, 12, 1, 2, "polished_andesite")
    for a in range(0, 360, 30):
        x = c + int(round(math.cos(math.radians(a)) * 15)); z = c + int(round(math.sin(math.radians(a)) * 15))
        t.fill(x, 1, z, x, 9, z, "chiseled_stone_bricks")
        t.set(x, 9, z, "lantern")
        t.set(x, 8, z, "chiseled_stone_bricks")
    # wejścia
    for x1, z1, x2, z2 in ((c - 1, 0, c + 1, 3), (c - 1, 27, c + 1, 30)):
        t.fill(x1, 1, z1, x2, 3, z2, "air")
        t.fill(x1, 0, z1, x2, 0, z2, "polished_andesite")
    t.fill(c - 1, 1, 3, c + 1, 3, 3, "iron_bars")
    t.fill(c - 1, 1, 27, c + 1, 3, 27, "iron_bars")
    for z in (2, 28):
        t.set(c - 2, 4, z, "red_wool")
        t.set(c + 2, 4, z, "red_wool")
    t.chest(c, 1, c + 2, "north", "arena_czempiona", block="trapped_chest")
    t.chest(c, 1, c - 2, "south", "arena_czempiona")
    t.entity(c, 1, c, boss("vindicator", "Czempion Areny", "red", 250, 12, 14, "czempion_areny", speed=0.36,
                           extra={"HandItems": [item("netherite_axe"), {}],
                                  "ArmorItems": [item("iron_boots"), item("iron_leggings"), item("netherite_chestplate"), item("golden_helmet")]}))
    return t


def palac_krolowej_lodu():
    t = Template(25, 20, 25, 12)
    t.fill(0, 0, 0, 24, 0, 24, "packed_ice")
    t.fill(2, 1, 2, 22, 1, 22, "snow_block")
    t.room(4, 1, 4, 20, 10, 20, "packed_ice", floor="polished_diorite", ceil="blue_ice")
    t.fill(5, 2, 5, 19, 9, 19, "air")
    for x in (4, 20):
        for z in (4, 20):
            t.fill(x - 1, 1, z - 1, x + 1, 15, z + 1, "blue_ice")
            t.fill(x, 16, z, x, 18, z, "packed_ice")
            t.set(x, 19, z, "sea_lantern")
    t.fill(11, 11, 11, 13, 17, 13, "packed_ice")
    t.fill(12, 18, 12, 12, 19, 12, "blue_ice")
    t.fill(11, 2, 4, 13, 5, 4, "air")
    t.fill(11, 6, 4, 13, 6, 4, "blue_ice")
    for z in (8, 12, 16):
        for x in (7, 17):
            t.fill(x, 2, z, x, 9, z, "quartz_pillar")
            t.set(x, 9, z, "sea_lantern")
    # tron
    t.fill(10, 2, 17, 14, 2, 19, "light_blue_carpet")
    t.fill(11, 3, 19, 13, 5, 19, "packed_ice")
    t.set(12, 3, 18, "quartz_stairs[facing=north]")
    for x in range(6, 19, 3):
        t.set(x, 2, 6, "snow")
    t.chest(10, 2, 19, "north", "palac_krolowej_lodu")
    t.chest(14, 2, 19, "north", "palac_krolowej_lodu")
    t.set(5, 2, 5, "light_blue_stained_glass"); t.set(19, 2, 5, "light_blue_stained_glass")
    t.entity(12, 2, 15, boss("stray", "Krolowa Lodu", "aqua", 220, 9, 10, "krolowa_lodu", speed=0.3,
                             extra={"HandItems": [item("bow"), {}],
                                    "ArmorItems": [item("diamond_boots"), item("chainmail_leggings"), item("diamond_chestplate"), item("diamond_helmet")]}))
    t.entity(8, 2, 10, {"id": "minecraft:stray", "PersistenceRequired": Byte(1)})
    t.entity(16, 2, 10, {"id": "minecraft:stray", "PersistenceRequired": Byte(1)})
    return t


def cytadela_otchlani():
    t = Template(23, 18, 23, 13)
    # podpory wchodzące w lawę/teren
    for x, z in ((2, 2), (20, 2), (2, 20), (20, 20), (11, 2), (11, 20), (2, 11), (20, 11)):
        t.fill(x - 1, 0, z - 1, x + 1, 3, z + 1, "polished_blackstone_bricks")
    t.fill(0, 4, 0, 22, 4, 22, "polished_blackstone_bricks")
    t.room(2, 4, 2, 20, 13, 20, "blackstone", floor="polished_blackstone", ceil="polished_blackstone_bricks")
    for y in (6, 9, 12):
        t.walls(2, y, 2, 20, y, 20, "gilded_blackstone" if y == 9 else "cracked_polished_blackstone_bricks")
    t.fill(10, 5, 2, 12, 8, 2, "air")
    t.fill(10, 5, 0, 12, 5, 1, "air")
    t.fill(9, 14, 9, 13, 16, 13, "polished_blackstone_bricks")
    t.fill(10, 17, 10, 12, 17, 12, "polished_blackstone_brick_wall")
    t.set(11, 17, 11, "soul_lantern")
    for x in (5, 17):
        for z in (5, 11, 17):
            t.fill(x, 5, z, x, 12, z, "crying_obsidian" if z == 11 else "obsidian")
            t.set(x, 12, z, "shroomlight")
    t.fill(9, 5, 16, 13, 5, 19, "soul_soil")
    t.set(11, 6, 18, "soul_campfire[lit=true]")
    t.chest(9, 5, 19, "north", "cytadela_otchlani")
    t.chest(13, 5, 19, "north", "cytadela_otchlani")
    t.spawner(4, 5, 18, "blaze")
    t.spawner(18, 5, 18, "blaze")
    t.entity(11, 5, 12, boss("wither_skeleton", "Wladca Otchlani", "dark_purple", 300, 16, 16, "wladca_otchlani", speed=0.32,
                             extra={"HandItems": [item("netherite_sword"), {}],
                                    "ArmorItems": [item("netherite_boots"), item("netherite_leggings"), item("netherite_chestplate"), item("netherite_helmet")]}))
    return t


def stary_cmentarz():
    t = Template(17, 8, 17, 14)
    t.fill(0, 0, 0, 16, 0, 16, "podzol")
    for _ in range(50):
        t.set(t.rng.randrange(17), 0, t.rng.randrange(17), t.rng.choice(["coarse_dirt", "rooted_dirt", "gravel"]))
    t.walls(0, 1, 0, 16, 1, 16, "cobblestone_wall")
    t.fill(7, 1, 0, 9, 1, 0, "air")
    t.set(7, 1, 0, "iron_bars"); t.set(9, 1, 0, "iron_bars")
    for gx in (2, 5, 11, 14):
        for gz in (3, 7):
            t.set(gx, 1, gz, t.rng.choice(["mossy_cobblestone_wall", "stone_brick_wall", "andesite_wall"]))
            t.set(gx, 0, gz + 1, "coarse_dirt"); t.set(gx, 0, gz + 2, "coarse_dirt")
    # krypta
    t.room(5, 0, 10, 11, 5, 15, "mossy_stone_bricks", ceil="mossy_stone_bricks")
    t.fill(8, 1, 10, 8, 2, 10, "air")
    t.fill(6, 6, 11, 10, 6, 14, "mossy_stone_brick_slab[type=bottom]")
    t.set(8, 6, 12, "mossy_stone_brick_wall"); t.set(8, 7, 12, "soul_lantern")
    t.chest(6, 1, 14, "east", "stary_cmentarz")
    t.spawner(10, 1, 14, "zombie")
    t.set(8, 4, 12, "cobweb")
    for p in ((1, 1, 15), (15, 1, 1), (15, 1, 15)):
        t.set(*p, "dead_bush")
    t.set(3, 2, 1, "lantern"); t.set(3, 1, 1, "cobblestone_wall")
    return t


def straznica():
    t = Template(11, 20, 11, 15)
    t.fill(0, 0, 0, 10, 0, 10, "cobblestone")
    t.room(2, 0, 2, 8, 9, 8, "stone_bricks", floor="cobblestone")
    for x, z in ((2, 2), (8, 2), (2, 8), (8, 8)):
        t.fill(x, 1, z, x, 15, z, "oak_log")
    t.fill(5, 1, 2, 5, 2, 2, "air")
    t.fill(3, 5, 3, 7, 5, 7, "oak_planks")
    t.fill(1, 10, 1, 9, 10, 9, "oak_planks")
    t.fill(3, 1, 7, 3, 10, 7, "ladder[facing=east]")
    t.set(3, 5, 7, "ladder[facing=east]"); t.set(3, 10, 7, "air")
    t.walls(1, 11, 1, 9, 11, 9, "oak_fence")
    t.fill(1, 15, 1, 9, 15, 9, "spruce_slab[type=bottom]")
    t.fill(2, 16, 2, 8, 16, 8, "spruce_slab[type=bottom]")
    t.fill(4, 17, 4, 6, 17, 6, "spruce_planks")
    t.set(5, 18, 5, "oak_fence"); t.set(5, 19, 5, "red_wool")
    t.fill(3, 12, 3, 7, 14, 7, "air")
    t.set(5, 11, 5, "campfire[lit=false]")
    t.set(5, 14, 5, "lantern[hanging=true]")
    t.set(5, 3, 8, "glass_pane"); t.set(2, 7, 5, "glass_pane"); t.set(8, 7, 5, "glass_pane")
    t.chest(7, 1, 7, "west", "straznica")
    t.chest(7, 6, 3, "west", "straznica")
    t.set(7, 1, 3, "red_bed[facing=north,part=foot]"); t.set(7, 1, 4, "red_bed[facing=north,part=head]")
    t.set(4, 6, 3, "smithing_table")
    t.entity(5, 11, 3, {"id": "minecraft:armor_stand", "ShowArms": Byte(1),
                        "ArmorItems": [item("iron_boots"), item("iron_leggings"), item("iron_chestplate"), item("iron_helmet")]})
    return t


# ----------------------------------------------------------------------------- definicje

STRUCTURES = [
    # klucz, polska nazwa, budowa, biomy, wysokość startu, dopasowanie terenu, spacing, separation, salt, step
    ("wieza_maga", "Wieża Maga", wieza_maga, ["#minecraft:is_forest", "minecraft:plains", "minecraft:meadow"], -1, "beard_thin", 40, 14, 71625311),
    ("opuszczona_chata", "Opuszczona Chata", opuszczona_chata, ["#minecraft:is_taiga", "minecraft:forest", "minecraft:birch_forest", "minecraft:old_growth_birch_forest"], -1, "beard_thin", 30, 10, 71625312),
    ("ruiny_swiatyni", "Ruiny Świątyni", ruiny_swiatyni, ["minecraft:desert"], -1, "beard_thin", 34, 12, 71625313),
    ("obozowisko_bandytow", "Obóz Bandytów", obozowisko_bandytow, ["#minecraft:is_savanna", "minecraft:plains", "minecraft:sunflower_plains"], 0, "beard_box", 36, 12, 71625314),
    ("stara_latarnia", "Stara Latarnia", stara_latarnia, ["#minecraft:is_beach"], -1, "beard_thin", 30, 10, 71625315),
    ("lesna_kapliczka", "Leśna Kapliczka", lesna_kapliczka, ["#minecraft:is_forest", "minecraft:dark_forest"], -1, "beard_thin", 26, 8, 71625316),
    ("kopalnia_krasnoludow", "Kopalnia Krasnoludów", kopalnia_krasnoludow, ["#minecraft:is_mountain", "minecraft:windswept_hills", "minecraft:windswept_gravelly_hills", "minecraft:stony_peaks"], -13, "none", 36, 12, 71625317),
    ("chatka_wiedzmy", "Chatka Wiedźmy", chatka_wiedzmy, ["minecraft:swamp", "minecraft:mangrove_swamp"], 0, "none", 30, 10, 71625318),
    ("piramida_schodkowa", "Schodkowa Piramida", piramida_schodkowa, ["#minecraft:is_jungle"], -1, "beard_thin", 36, 12, 71625319),
    ("lodowa_iglica", "Lodowa Iglica", lodowa_iglica, ["minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:snowy_taiga", "minecraft:frozen_peaks", "minecraft:snowy_slopes", "minecraft:grove"], -1, "beard_thin", 32, 10, 71625320),
    ("arena_czempiona", "Arena Czempiona", arena_czempiona, ["minecraft:plains", "minecraft:sunflower_plains", "#minecraft:is_savanna", "minecraft:meadow"], -1, "beard_thin", 48, 16, 71625321),
    ("palac_krolowej_lodu", "Pałac Królowej Lodu", palac_krolowej_lodu, ["minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:snowy_taiga", "minecraft:frozen_river", "minecraft:grove"], -1, "beard_thin", 48, 16, 71625322),
    ("cytadela_otchlani", "Cytadela Otchłani", cytadela_otchlani, ["#minecraft:is_nether"], None, "beard_box", 32, 12, 71625323),
    ("stary_cmentarz", "Stary Cmentarz", stary_cmentarz, ["minecraft:plains", "minecraft:dark_forest", "minecraft:forest", "#minecraft:is_taiga"], -1, "beard_thin", 32, 10, 71625324),
    ("straznica", "Strażnica Graniczna", straznica, ["minecraft:meadow", "minecraft:plains", "#minecraft:is_taiga", "minecraft:windswept_hills", "minecraft:savanna_plateau"], -1, "beard_thin", 30, 10, 71625325),
]

STEP = {"kopalnia_krasnoludow": "underground_structures", "cytadela_otchlani": "surface_structures"}

# ----------------------------------------------------------------------------- loot

def entry(name, weight=1, count=(1, 1), enchant=False, extra=None):
    e = {"type": "minecraft:item", "name": "minecraft:" + name, "weight": weight}
    fns = []
    if count != (1, 1):
        fns.append({"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": count[0], "max": count[1]}})
    if enchant:
        fns.append({"function": "minecraft:enchant_with_levels", "levels": {"type": "minecraft:uniform", "min": 15, "max": 30}})
    if extra:
        fns.extend(extra)
    if fns:
        e["functions"] = fns
    return e


COMMON = [entry("bread", 10, (2, 5)), entry("iron_ingot", 8, (1, 4)), entry("gold_ingot", 5, (1, 3)),
          entry("arrow", 6, (4, 12)), entry("coal", 8, (3, 8)), entry("bone", 6, (2, 6)), entry("string", 5, (1, 4))]

LOOT = {
    "wieza_maga": [entry("book", 8, (1, 3)), entry("lapis_lazuli", 8, (3, 9)), entry("experience_bottle", 6, (2, 6)),
                   entry("book", 4, enchant=True), entry("amethyst_shard", 5, (2, 5)), entry("ender_pearl", 3, (1, 2)),
                   entry("potion", 3, extra=[{"function": "minecraft:set_potion", "id": "minecraft:regeneration"}])],
    "opuszczona_chata": [entry("apple", 6, (1, 3)), entry("iron_axe", 2), entry("torch", 6, (4, 12)), entry("leather", 5, (1, 4)), entry("pumpkin_pie", 4, (1, 2))],
    "ruiny_swiatyni": [entry("gold_ingot", 8, (2, 6)), entry("emerald", 5, (1, 4)), entry("diamond", 2, (1, 2)),
                       entry("golden_apple", 2), entry("rotten_flesh", 8, (2, 6)), entry("sand", 5, (4, 12))],
    "obozowisko_bandytow": [entry("crossbow", 3), entry("emerald", 6, (2, 5)), entry("iron_ingot", 8, (2, 6)), entry("wheat", 6, (3, 10)),
                            entry("saddle", 2), entry("iron_sword", 3)],
    "stara_latarnia": [entry("cod", 8, (2, 6)), entry("salmon", 6, (2, 5)), entry("prismarine_shard", 5, (2, 6)), entry("nautilus_shell", 2),
                       entry("fishing_rod", 3, enchant=True), entry("glow_ink_sac", 4, (1, 4)), entry("spyglass", 2)],
    "lesna_kapliczka": [entry("golden_carrot", 5, (2, 5)), entry("honey_bottle", 4, (1, 3)), entry("emerald", 3, (1, 2)),
                        entry("sweet_berries", 6, (4, 10)), entry("golden_apple", 1)],
    "kopalnia_krasnoludow": [entry("raw_iron", 8, (3, 9)), entry("raw_gold", 6, (2, 6)), entry("diamond", 3, (1, 3)), entry("iron_pickaxe", 3, enchant=True),
                             entry("rail", 5, (4, 12)), entry("tnt", 3, (1, 3)), entry("redstone", 6, (4, 12))],
    "chatka_wiedzmy": [entry("glowstone_dust", 6, (2, 6)), entry("redstone", 6, (2, 6)), entry("spider_eye", 6, (1, 4)), entry("nether_wart", 5, (2, 5)),
                       entry("potion", 4, extra=[{"function": "minecraft:set_potion", "id": "minecraft:fire_resistance"}]),
                       entry("potion", 4, extra=[{"function": "minecraft:set_potion", "id": "minecraft:healing"}]), entry("blaze_powder", 3, (1, 3))],
    "piramida_schodkowa": [entry("emerald", 6, (2, 6)), entry("diamond", 3, (1, 3)), entry("gold_ingot", 8, (3, 7)), entry("bamboo", 6, (4, 10)),
                           entry("cocoa_beans", 5, (2, 6)), entry("diamond_horse_armor", 1), entry("book", 2, enchant=True)],
    "lodowa_iglica": [entry("blue_ice", 6, (2, 6)), entry("snowball", 8, (4, 16)), entry("diamond", 2, (1, 2)), entry("diamond_boots", 1, enchant=True),
                      entry("powder_snow_bucket", 3), entry("rabbit_stew", 4)],
    "arena_czempiona": [entry("iron_sword", 5, enchant=True), entry("shield", 5), entry("golden_apple", 4, (1, 2)), entry("diamond", 4, (1, 3)),
                        entry("iron_chestplate", 3, enchant=True), entry("emerald", 6, (3, 8))],
    "palac_krolowej_lodu": [entry("diamond", 5, (2, 4)), entry("blue_ice", 6, (4, 10)), entry("golden_apple", 4, (1, 2)), entry("bow", 3, enchant=True),
                            entry("diamond_chestplate", 2, enchant=True), entry("packed_ice", 6, (8, 16))],
    "cytadela_otchlani": [entry("netherite_scrap", 3, (1, 2)), entry("gold_block", 3, (1, 2)), entry("blaze_rod", 6, (2, 6)), entry("magma_cream", 5, (2, 5)),
                          entry("diamond", 4, (2, 4)), entry("ancient_debris", 2), entry("obsidian", 5, (3, 8))],
    "stary_cmentarz": [entry("bone", 10, (3, 9)), entry("rotten_flesh", 10, (3, 9)), entry("iron_shovel", 3), entry("candle", 5, (1, 4)),
                       entry("golden_apple", 1), entry("name_tag", 2)],
    "straznica": [entry("arrow", 10, (8, 20)), entry("bow", 4, enchant=True), entry("iron_ingot", 6, (2, 6)), entry("bread", 8, (3, 6)),
                  entry("iron_helmet", 3), entry("shield", 3)],
}

BOSS_LOOT = {
    "wladca_otchlani": [entry("netherite_ingot", 1, (1, 2)), entry("nether_star", 1)],
    "czempion_areny": [entry("totem_of_undying", 1), entry("diamond", 1, (4, 8))],
    "krolowa_lodu": [entry("heart_of_the_sea", 1), entry("diamond", 1, (3, 6))],
}
BOSS_EXTRA = [entry("experience_bottle", 1, (8, 16))]


def chest_loot(key):
    return {"type": "minecraft:chest", "pools": [
        {"rolls": {"type": "minecraft:uniform", "min": 4, "max": 7}, "entries": COMMON},
        {"rolls": {"type": "minecraft:uniform", "min": 2, "max": 4}, "entries": LOOT[key]},
    ], "random_sequence": f"{NS}:chests/{key}"}


def boss_loot(key):
    pools = [{"rolls": 1, "entries": [e]} for e in BOSS_LOOT[key] + BOSS_EXTRA]
    pools.append({"rolls": 1, "conditions": [{"condition": "minecraft:random_chance", "chance": 0.5}],
                  "entries": [entry("enchanted_golden_apple")]})
    return {"type": "minecraft:entity", "pools": pools, "random_sequence": f"{NS}:entities/{key}"}


# ----------------------------------------------------------------------------- zapis

def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def main():
    root = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else
                           os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "custom_structures"))
    if os.path.isdir(root):
        shutil.rmtree(root)
    data = os.path.join(root, "data", NS)
    dump(os.path.join(root, "pack.mcmeta"), {"pack": {
        "description": "CustomStructures – 15 struktur, bossowie i loot",
        # 61 = 1.21.4; min/max_format wymagane od 1.21.9 (format 82+), np. 94 = 1.21.11
        "pack_format": 61,
        "supported_formats": [61, 94],
        "min_format": 61,
        "max_format": 94,
    }})
    for key, name, build, biomes, start_y, adapt, spacing, separation, salt in STRUCTURES:
        t = build()
        os.makedirs(os.path.join(data, "structure"), exist_ok=True)
        t.save(os.path.join(data, "structure", key + ".nbt"))
        dump(os.path.join(data, "tags", "worldgen", "biome", "has_structure", key + ".json"), {"values": biomes})
        dump(os.path.join(data, "worldgen", "template_pool", key, "start.json"), {
            "fallback": "minecraft:empty",
            "elements": [{"weight": 1, "element": {
                "element_type": "minecraft:single_pool_element",
                "location": f"{NS}:{key}",
                "projection": "rigid",
                "processors": "minecraft:empty",
            }}],
        })
        structure = {
            "type": "minecraft:jigsaw",
            "biomes": f"#{NS}:has_structure/{key}",
            "step": STEP.get(key, "surface_structures"),
            "spawn_overrides": {},
            "terrain_adaptation": adapt,
            "start_pool": f"{NS}:{key}/start",
            "size": 1,
            "max_distance_from_center": 80,
            "use_expansion_hack": False,
        }
        if start_y is None:  # Nether: stała wysokość tuż nad morzem lawy
            structure["start_height"] = {"absolute": 28}
        else:
            structure["start_height"] = {"absolute": start_y}
            structure["project_start_to_heightmap"] = "WORLD_SURFACE_WG"
        dump(os.path.join(data, "worldgen", "structure", key + ".json"), structure)
        dump(os.path.join(data, "worldgen", "structure_set", key + ".json"), {
            "structures": [{"structure": f"{NS}:{key}", "weight": 1}],
            "placement": {"type": "minecraft:random_spread", "spacing": spacing, "separation": separation, "salt": salt},
        })
        dump(os.path.join(data, "loot_table", "chests", key + ".json"), chest_loot(key))
        print(f"{key:22s} {name:22s} rozmiar={t.size} bloki={len(t.blocks)} byty={len(t.entities)}")
    for key in BOSS_LOOT:
        dump(os.path.join(data, "loot_table", "entities", key + ".json"), boss_loot(key))
    print("NAZWY:")
    for key, name, *_ in STRUCTURES:
        print(f'  {key}: "{name}"')


if __name__ == "__main__":
    main()
