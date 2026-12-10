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
        connect_blocks(self)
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



# ----------------------------------------------------------------------------- łączenie krat, szyb, płotów i murków

NOT_FULL = ("_slab", "_stairs", "_fence", "_fence_gate", "_wall", "_pane", "_bars", "_door", "_trapdoor", "ladder", "torch",
            "lantern", "_carpet", "carpet", "_button", "lever", "chain", "_rod", "campfire", "_bed", "chest", "barrel_never",
            "anvil", "brewing_stand", "cauldron", "lectern", "enchanting_table", "flower_pot", "potted_", "_banner", "sign",
            "cobweb", "snow", "candle", "_cluster", "bell", "grindstone", "stonecutter", "head", "skull", "rail", "comparator",
            "repeater", "daylight_detector", "sea_pickle", "dead_bush", "fern", "poppy", "dandelion", "cornflower", "allium",
            "azure_bluet", "oxeye_daisy", "lily_of_the_valley", "mushroom", "sapling", "azalea", "cactus", "leaves",
            "moss_carpet", "hopper", "composter", "decorated_pot", "beehive_never", "scaffolding", "end_rod", "lightning_rod",
            "water", "lava", "air", "fire", "glass_pane", "iron_bars")
PANE_LIKE = ("_pane", "iron_bars")


def _name(state):
    return parse_state(state)[0].split(":")[1] if state else None


def _is_full(name):
    if name is None:
        return False
    if name in ("glass", "tinted_glass") or name.endswith("_stained_glass"):
        return True
    return not any(k in name for k in NOT_FULL)


def _kind(name):
    if name is None:
        return None
    if name.endswith("_pane") or name == "iron_bars":
        return "pane"
    if name.endswith("_fence"):
        return "nether_fence" if name == "nether_brick_fence" else "fence"
    if name.endswith("_wall"):
        return "wall"
    return None


DIRS = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}


def connect_blocks(t):
    """Ustawia north/south/east/west (i up dla murków) tak, jak zrobiłaby to gra przy stawianiu bloków."""
    for (x, y, z), (state, nbt) in list(t.blocks.items()):
        name, props = parse_state(state)
        short = name.split(":")[1]
        kind = _kind(short)
        if kind is None:
            continue
        sides = {}
        for d, (dx, dy, dz) in DIRS.items():
            other = t.get(x + dx, y + dy, z + dz)
            oname = _name(other)
            okind = _kind(oname)
            ok = _is_full(oname)
            if kind == "pane":
                ok = ok or okind in ("pane", "wall")
            elif kind in ("fence", "nether_fence"):
                ok = ok or okind == kind or (oname or "").endswith("_fence_gate")
            elif kind == "wall":
                ok = ok or okind in ("wall", "pane") or (oname or "").endswith("_fence_gate")
            sides[d] = ok
        new = {k: v for k, v in props.items() if k not in DIRS and k != "up"}
        if kind == "wall":
            above = _name(t.get(x, y + 1, z))
            for d, ok in sides.items():
                new[d] = ("tall" if _is_full(above) else "low") if ok else "none"
            straight = (sides["north"] and sides["south"] and not sides["east"] and not sides["west"]) or \
                       (sides["east"] and sides["west"] and not sides["north"] and not sides["south"])
            new["up"] = "false" if straight and above is None else "true"
        else:
            for d, ok in sides.items():
                new[d] = "true" if ok else "false"
        if "waterlogged" in props:
            new["waterlogged"] = props["waterlogged"]
        t.blocks[(x, y, z)] = (name + "[" + ",".join(f"{k}={v}" for k, v in sorted(new.items())) + "]", nbt)


# ----------------------------------------------------------------------------- bossowie

def boss(mob, name, color, health, damage, armor, loot, speed=None, extra=None, effects=(("resistance", 1), ("fire_resistance", 0))):
    attrs = [
        {"id": "minecraft:max_health", "base": Double(health)},
        {"id": "minecraft:armor", "base": Double(armor)},
        {"id": "minecraft:armor_toughness", "base": Double(armor / 2)},
        {"id": "minecraft:knockback_resistance", "base": Double(0.9)},
        {"id": "minecraft:follow_range", "base": Double(48)},
    ]
    if damage is not None:
        attrs.append({"id": "minecraft:attack_damage", "base": Double(damage)})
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
        "active_effects": [{"id": "minecraft:" + e, "amplifier": Byte(a), "duration": -1,
                            "show_particles": Byte(0), "ambient": Byte(1)} for e, a in effects],
    }
    if extra:
        nbt.update(extra)
    return nbt


def guard(mob, extra=None):
    nbt = {"id": "minecraft:" + mob, "PersistenceRequired": Byte(1)}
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
    t.entity(c, 1, c, boss("vindicator", "Czempion Areny", "red", 400, 16, 16, "czempion_areny", speed=0.36,
                           extra={"HandItems": [item("netherite_axe"), {}],
                                  "ArmorItems": [item("iron_boots"), item("iron_leggings"), item("netherite_chestplate"), item("golden_helmet")]}))
    for x in (c - 5, c + 5):
        t.entity(x, 1, c, guard("vindicator", {"HandItems": [item("iron_axe"), {}]}))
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
    t.entity(12, 2, 15, boss("stray", "Krolowa Lodu", "aqua", 380, 10, 14, "krolowa_lodu", speed=0.3,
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
    t.entity(11, 5, 12, boss("wither_skeleton", "Wladca Otchlani", "dark_purple", 500, 18, 18, "wladca_otchlani", speed=0.32,
                             extra={"HandItems": [item("netherite_sword"), {}],
                                    "ArmorItems": [item("netherite_boots"), item("netherite_leggings"), item("netherite_chestplate"), item("netherite_helmet")]}))
    for x in (7, 15):
        t.entity(x, 5, 9, guard("wither_skeleton"))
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


# ----------------------------------------------------------------------------- struktury 16-30

def stary_wiatrak():
    t = Template(15, 22, 15, 16)
    c = 7
    t.disk(c, c, 5, 0, "cobblestone")
    t.cyl_air(c, c, 3, 1, 12)
    t.ring(c, c, 4, 1, 12, "stone_bricks")
    t.ring(c, c, 4, 4, 4, "spruce_planks"); t.ring(c, c, 4, 8, 8, "spruce_planks")
    t.disk(c, c, 3, 6, "spruce_planks"); t.set(c + 2, 6, c, "air")
    for y in range(1, 12):
        t.set(c + 2, y, c, "ladder[facing=west]")
    t.set(c + 3, 1, c, "stone_bricks")
    for r, y in ((4, 13), (3, 14), (2, 15), (1, 16)):
        t.disk(c, c, r, y, "dark_oak_planks")
    t.set(c, 1, c - 4, "air"); t.set(c, 2, c - 4, "air")
    t.fill(c, 10, c - 5, c, 10, c - 5, "oak_log[axis=z]")
    for i in range(1, 7):  # skrzydła
        for blade, (dx, dy) in enumerate(((i, 0), (-i, 0), (0, i), (0, -i))):
            t.set(c + dx, 10 + dy, c - 6, "white_wool" if i > 1 else "oak_planks")
            t.set(c + dx + (1 if dy else 0), 10 + dy + (1 if dx else 0), c - 6, "oak_fence" if i > 1 else "oak_planks")
    t.fill(c - 2, 1, c + 1, c - 1, 2, c + 2, "hay_block")
    t.barrel(c + 1, 1, c + 2, "up", "stary_wiatrak")
    t.chest(c - 2, 7, c, "east", "stary_wiatrak")
    t.set(c, 7, c, "composter"); t.set(c + 1, 7, c - 2, "smoker[facing=north]")
    return t


def ruiny_zamku():
    t = Template(27, 14, 27, 17)
    t.fill(0, 0, 0, 26, 0, 26, "cobblestone")
    t.walls(2, 1, 2, 24, 7, 24, "stone_bricks")
    t.fill(3, 1, 3, 23, 10, 23, "air")
    for x, z in ((2, 2), (24, 2), (2, 24), (24, 24)):
        t.fill(x - 2, 1, z - 2, x + 2, 11, z + 2, "stone_bricks")
        t.fill(x - 1, 1, z - 1, x + 1, 10, z + 1, "air")
        t.walls(x - 2, 12, z - 2, x + 2, 12, z + 2, "stone_brick_wall")
        t.fill(x - 1, 6, z - 1, x + 1, 6, z + 1, "spruce_planks")
    t.walls(2, 8, 2, 24, 8, 24, "stone_brick_wall")
    t.fill(12, 1, 2, 14, 4, 2, "air")
    t.fill(12, 5, 2, 14, 5, 2, "iron_bars")
    # donżon
    t.room(9, 0, 13, 17, 9, 21, "cobblestone", floor="stone_bricks", ceil="spruce_planks")
    t.fill(13, 1, 13, 13, 2, 13, "air")
    t.set(13, 1, 20, "red_carpet"); t.set(13, 2, 21, "chiseled_stone_bricks")
    t.chest(11, 1, 20, "south", "ruiny_zamku")
    t.chest(15, 1, 20, "south", "ruiny_zamku")
    t.chest(2, 7, 2, "east", "ruiny_zamku")
    t.spawner(4, 1, 22, "skeleton")
    t.spawner(22, 1, 4, "zombie")
    for x in (5, 9, 17, 21):
        t.set(x, 1, 6, "cobblestone_wall"); t.set(x, 2, 6, "lantern")
    t.decay(0.22, keep_below=2, protect={(11, 1, 20), (15, 1, 20), (2, 7, 2), (4, 1, 22), (22, 1, 4)})
    return t


def dom_rybaka():
    t = Template(11, 10, 13, 18)
    for x, z in ((2, 2), (8, 2), (2, 8), (8, 8), (2, 11), (8, 11)):
        t.fill(x, 0, z, x, 2, z, "stripped_oak_log")
    t.fill(1, 3, 1, 9, 3, 12, "oak_planks")
    t.room(2, 3, 2, 8, 7, 8, "spruce_planks", floor="oak_planks")
    for y, i in ((8, 0), (9, 1)):
        t.fill(1 + i, y, 1, 9 - i, y, 9, "spruce_slab[type=bottom]")
    t.fill(3, 8, 2, 7, 8, 8, "spruce_planks")
    t.set(5, 4, 8, "spruce_door[facing=north,half=lower,hinge=left]")
    t.set(5, 5, 8, "spruce_door[facing=north,half=upper,hinge=left]")
    t.walls(1, 4, 9, 9, 4, 12, "oak_fence"); t.fill(2, 4, 10, 8, 4, 11, "air"); t.set(5, 4, 9, "air")
    t.set(3, 4, 3, "barrel[facing=up]"); t.barrel(4, 4, 3, "up", "dom_rybaka")
    t.chest(7, 4, 3, "south", "dom_rybaka")
    t.set(7, 4, 6, "white_bed[facing=south,part=foot]")
    t.set(7, 4, 7, "white_bed[facing=south,part=head]")
    t.set(3, 6, 2, "glass_pane"); t.set(7, 6, 2, "glass_pane")
    t.set(2, 5, 12, "lantern"); t.set(2, 4, 12, "oak_fence")
    t.set(8, 4, 12, "barrel[facing=up]")
    return t


def oaza():
    t = Template(15, 9, 15, 19)
    t.fill(0, 0, 0, 14, 0, 14, "sand")
    t.disk(7, 7, 4, 0, "water")
    t.disk(7, 7, 2, -0, "water")
    for x, z in ((2, 2), (12, 3), (3, 12)):
        t.fill(x, 1, z, x, 5, z, "jungle_log")
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)):
            t.set(x + dx, 6 if abs(dx + dz) < 2 else 5, z + dz, "jungle_leaves[persistent=true]")
        t.set(x, 6, z, "jungle_leaves[persistent=true]")
    t.fill(10, 1, 10, 13, 3, 13, "air")
    t.walls(10, 1, 10, 13, 2, 13, "white_wool"); t.fill(10, 3, 10, 13, 3, 13, "yellow_wool")
    t.fill(11, 1, 10, 11, 2, 10, "air")
    t.chest(12, 1, 12, "west", "oaza")
    for p in ((5, 1, 3), (9, 1, 2), (2, 1, 8)):
        t.set(*p, "cactus"); t.set(p[0], 0, p[2], "sand")
    t.set(6, 1, 12, "dead_bush")
    return t


def podziemny_grobowiec():
    t = Template(15, 14, 17, 20)
    g = 9
    t.fill(5, g, 0, 9, g, 4, "cut_sandstone")
    t.fill(6, g + 1, 0, 8, g + 1, 4, "air")
    for x in (5, 9):
        t.fill(x, g + 1, 1, x, g + 3, 1, "chiseled_sandstone")
    t.fill(5, g + 4, 0, 9, g + 4, 2, "smooth_sandstone_slab[type=bottom]")
    t.fill(6, g + 1, 1, 8, g + 3, 1, "air")
    # schody w dół
    for i in range(g):
        t.fill(6, g - i, 2 + i, 8, g - i + 3, 2 + i, "air")
        t.fill(6, g - i, 2 + i, 8, g - i, 2 + i, "sandstone_stairs[facing=south]")
    t.room(1, 0, 9, 13, 6, 16, "cut_sandstone", floor="smooth_sandstone", ceil="cut_sandstone")
    for x in (3, 11):
        for z in (11, 14):
            t.fill(x, 1, z, x, 5, z, "chiseled_sandstone")
    t.set(7, 1, 15, "orange_terracotta"); t.set(7, 2, 15, "chiseled_red_sandstone")
    t.chest(6, 1, 15, "north", "podziemny_grobowiec"); t.chest(8, 1, 15, "north", "podziemny_grobowiec")
    t.spawner(2, 1, 10, "husk"); t.spawner(12, 1, 10, "husk")
    t.set(7, 5, 12, "lantern[hanging=true]")
    t.entity(7, 1, 12, {"id": "minecraft:husk", "PersistenceRequired": Byte(1), "CustomName": json.dumps({"text": "Strażnik Grobowca"}),
                        "attributes": [{"id": "minecraft:max_health", "base": Double(60)}], "Health": Float(60)})
    return t


def grzybowa_chata():
    t = Template(13, 14, 13, 21)
    c = 6
    t.disk(c, c, 5, 0, "mycelium")
    t.cyl_air(c, c, 2, 1, 6)
    t.ring(c, c, 3, 1, 6, "mushroom_stem")
    t.set(c, 1, c - 3, "air"); t.set(c, 2, c - 3, "air")
    for y, r in ((7, 6), (8, 6), (9, 5), (10, 4), (11, 2)):
        t.disk(c, c, r, y, "red_mushroom_block")
    t.disk(c, c, 5, 7, "air"); t.ring(c, c, 6, 7, 7, "red_mushroom_block")
    t.disk(c, c, 2, 7, "mushroom_stem")
    for p in ((c - 3, 9, c + 1), (c + 2, 10, c - 2), (c + 4, 8, c + 2), (c - 1, 11, c)):
        t.set(*p, "white_concrete")
    t.chest(c + 1, 1, c + 1, "west", "grzybowa_chata")
    t.set(c - 1, 1, c + 1, "brown_mushroom"); t.set(c - 1, 1, c - 1, "crafting_table")
    t.set(c, 5, c, "shroomlight")
    t.entity(c - 4, 1, c, {"id": "minecraft:mooshroom", "PersistenceRequired": Byte(1)})
    return t


def obserwatorium():
    t = Template(15, 18, 15, 22)
    c = 7
    t.fill(0, 0, 0, 14, 0, 14, "polished_andesite")
    t.room(2, 0, 2, 12, 8, 12, "white_terracotta", floor="polished_andesite", ceil="smooth_stone")
    t.fill(6, 1, 2, 8, 3, 2, "air")
    for y in range(9, 16):
        r = int(round(math.sqrt(max(0, 25 - (y - 9) ** 2 * 0.55))))
        t.ring(c, c, r, y, y, "white_concrete")
        t.disk(c, c, r - 1, y, "air")
    t.fill(c, 13, c - 5, c, 15, c - 2, "air")
    t.fill(c - 1, 9, c - 1, c + 1, 9, c + 1, "copper_block")
    for i in range(5):
        t.set(c, 10 + i, c - i, "lightning_rod" if i == 4 else "copper_block")
    t.fill(4, 1, 11, 6, 1, 11, "bookshelf"); t.fill(8, 1, 11, 10, 1, 11, "bookshelf")
    t.set(c, 1, 11, "lectern[facing=north]")
    t.chest(3, 1, 3, "east", "obserwatorium"); t.chest(11, 1, 3, "west", "obserwatorium")
    t.fill(3, 1, 7, 3, 8, 7, "ladder[facing=east]")
    t.set(c, 1, c, "cartography_table")
    t.set(c, 7, c, "lantern[hanging=true]")
    return t


def opuszczona_kuznia():
    t = Template(13, 8, 11, 23)
    t.fill(0, 0, 0, 12, 0, 10, "cobblestone")
    t.fill(1, 1, 1, 11, 4, 9, "air")
    for x, z in ((1, 1), (11, 1), (1, 9), (11, 9), (6, 1), (6, 9)):
        t.fill(x, 1, z, x, 4, z, "stripped_spruce_log")
    t.walls(1, 1, 1, 11, 1, 9, "cobblestone_wall")
    t.fill(1, 5, 1, 11, 5, 9, "spruce_slab[type=bottom]")
    t.fill(2, 6, 2, 10, 6, 8, "spruce_slab[type=bottom]")
    t.room(8, 0, 5, 11, 4, 9, "bricks")
    t.fill(9, 1, 7, 10, 1, 7, "magma_block")
    t.fill(9, 2, 6, 10, 3, 8, "air"); t.set(9, 2, 7, "campfire[lit=true]")
    t.fill(9, 5, 7, 9, 7, 7, "bricks")
    t.set(4, 1, 4, "anvil[facing=east]"); t.set(4, 1, 6, "chipped_anvil[facing=east]")
    t.set(2, 1, 8, "grindstone[face=floor,facing=north]"); t.set(3, 1, 8, "smithing_table")
    t.set(2, 1, 3, "blast_furnace[facing=east]"); t.set(2, 2, 3, "blast_furnace[facing=east]")
    t.chest(5, 1, 8, "north", "opuszczona_kuznia"); t.barrel(3, 1, 2, "up", "opuszczona_kuznia")
    t.set(6, 4, 5, "lantern[hanging=true]")
    return t


def kamienny_krag():
    t = Template(17, 8, 17, 24)
    c = 8
    t.disk(c, c, 8, 0, "grass_block")
    t.disk(c, c, 3, 0, "gravel")
    for i in range(10):
        a = i * math.pi * 2 / 10
        x, z = c + int(round(math.cos(a) * 7)), c + int(round(math.sin(a) * 7))
        h = 3 + (i % 3)
        t.fill(x, 1, z, x, h, z, "mossy_cobblestone" if i % 2 else "stone")
        if i % 2 == 0 and i < 8:
            a2 = (i + 1) * math.pi * 2 / 10
            x2, z2 = c + int(round(math.cos(a2) * 7)), c + int(round(math.sin(a2) * 7))
            t.set((x + x2) // 2, h + 1, (z + z2) // 2, "stone_slab[type=bottom]")
    t.fill(c - 1, 1, c - 1, c + 1, 1, c + 1, "polished_andesite")
    t.set(c, 2, c, "chiseled_stone_bricks")
    t.set(c, 3, c, "soul_lantern")
    t.chest(c, 1, c - 2, "south", "kamienny_krag")
    for p in ((c + 4, 1, c + 4), (c - 4, 1, c + 3), (c - 3, 1, c - 4)):
        t.set(*p, "allium")
    return t


def ogrody_druidow():
    t = Template(21, 6, 21, 25)
    t.fill(0, 0, 0, 20, 0, 20, "grass_block")
    t.fill(0, 1, 0, 20, 3, 20, "air")
    rng = t.rng
    # labirynt z żywopłotu
    walls = set()
    for x in range(0, 21):
        for z in range(0, 21):
            if x % 2 == 0 or z % 2 == 0:
                walls.add((x, z))
    cells = [(x, z) for x in range(1, 20, 2) for z in range(1, 20, 2)]
    seen, stack = {(1, 1)}, [(1, 1)]
    while stack:
        x, z = stack[-1]
        nb = [(x + dx, z + dz) for dx, dz in ((2, 0), (-2, 0), (0, 2), (0, -2)) if (x + dx, z + dz) in cells and (x + dx, z + dz) not in seen]
        if not nb:
            stack.pop(); continue
        nx, nz = rng.choice(nb)
        walls.discard(((x + nx) // 2, (z + nz) // 2))
        seen.add((nx, nz)); stack.append((nx, nz))
    for x, z in walls:
        t.fill(x, 1, z, x, 3, z, "oak_leaves[persistent=true]")
    for x, z in ((1, 0), (19, 20)):
        t.fill(x, 1, z, x, 3, z, "air")
    t.fill(8, 1, 8, 12, 3, 12, "air")
    t.fill(8, 0, 8, 12, 0, 12, "moss_block")
    t.set(10, 1, 10, "flowering_azalea"); t.set(10, 0, 10, "moss_block")
    t.chest(9, 1, 9, "south", "ogrody_druidow"); t.chest(11, 1, 11, "north", "ogrody_druidow")
    for p in ((9, 1, 11), (11, 1, 9)):
        t.set(*p, "lantern")
    for _ in range(25):
        x, z = rng.randrange(1, 20), rng.randrange(1, 20)
        if (x, z) not in walls and t.get(x, 1, z) == "air":
            t.set(x, 1, z, rng.choice(["poppy", "cornflower", "oxeye_daisy", "azure_bluet"]))
    return t


def kuznia_piglinow():
    t = Template(19, 14, 19, 26)
    for x, z in ((2, 2), (16, 2), (2, 16), (16, 16)):
        t.fill(x - 1, 0, z - 1, x + 1, 3, z + 1, "blackstone")
    t.fill(0, 4, 0, 18, 4, 18, "polished_blackstone_bricks")
    t.room(1, 4, 1, 17, 11, 17, "blackstone", floor="polished_blackstone_bricks", ceil="basalt[axis=y]")
    t.walls(1, 8, 1, 17, 8, 17, "gilded_blackstone")
    t.fill(8, 5, 1, 10, 7, 1, "air")
    t.fill(7, 5, 7, 11, 5, 11, "magma_block")
    t.fill(8, 6, 8, 10, 6, 10, "air"); t.set(9, 6, 9, "anvil[facing=north]")
    for x in (4, 14):
        t.fill(x, 5, 14, x, 6, 15, "gold_block")
    t.set(9, 5, 15, "blast_furnace[facing=north]"); t.set(9, 6, 15, "blast_furnace[facing=north]")
    t.chest(4, 5, 4, "east", "kuznia_piglinow"); t.chest(14, 5, 4, "west", "kuznia_piglinow"); t.chest(9, 5, 16, "north", "kuznia_piglinow")
    t.fill(8, 12, 8, 10, 13, 10, "nether_bricks")
    t.set(9, 11, 9, "air"); t.set(9, 10, 9, "lantern[hanging=true]")
    for x in (5, 13):
        t.entity(x, 5, 10, {"id": "minecraft:piglin_brute", "PersistenceRequired": Byte(1)})
    return t


def oltarz_endu():
    t = Template(15, 16, 15, 27)
    c = 7
    t.disk(c, c, 7, 0, "end_stone_bricks")
    t.disk(c, c, 4, 1, "purpur_block")
    t.disk(c, c, 3, 2, "purpur_slab[type=bottom]")
    for i in range(6):
        a = i * math.pi / 3
        x, z = c + int(round(math.cos(a) * 6)), c + int(round(math.sin(a) * 6))
        t.fill(x, 1, z, x, 9, z, "purpur_pillar")
        t.set(x, 10, z, "end_rod[facing=up]")
    t.fill(c, 2, c, c, 3, c, "obsidian")
    t.set(c, 4, c, "end_rod[facing=up]")
    t.chest(c + 2, 2, c, "west", "oltarz_endu"); t.chest(c - 2, 2, c, "east", "oltarz_endu")
    t.entity(c, 3, c + 4, {"id": "minecraft:shulker", "PersistenceRequired": Byte(1)})
    t.entity(c, 3, c - 4, {"id": "minecraft:shulker", "PersistenceRequired": Byte(1)})
    return t


def oboz_mysliwych():
    t = Template(15, 7, 15, 28)
    t.fill(0, 0, 0, 14, 0, 14, "podzol")
    t.set(7, 1, 7, "campfire[lit=true]")
    for x, z, color in ((2, 2, "brown"), (10, 2, "green"), (2, 10, "brown")):
        t.fill(x, 1, z, x + 3, 3, z + 3, "air")
        for y, i in ((1, 0), (2, 0), (3, 1)):
            for zz in range(z, z + 4):
                t.set(x + i, y, zz, f"{color}_wool"); t.set(x + 3 - i, y, zz, f"{color}_wool")
        t.set(x + 1, 1, z, "air"); t.set(x + 1, 2, z, "air")
        t.set(x + 2, 1, z + 3, "spruce_trapdoor[facing=north,half=bottom]")
    t.chest(3, 1, 4, "east", "oboz_mysliwych"); t.chest(11, 1, 4, "west", "oboz_mysliwych")
    t.fill(10, 1, 10, 12, 1, 12, "spruce_log[axis=x]")
    t.set(11, 2, 11, "smoker[facing=north]")
    t.set(5, 1, 8, "spruce_fence"); t.set(5, 2, 8, "spruce_fence"); t.set(9, 1, 8, "spruce_fence"); t.set(9, 2, 8, "spruce_fence")
    t.fill(5, 3, 8, 9, 3, 8, "spruce_slab[type=bottom]")
    t.entity(7, 1, 10, {"id": "minecraft:wolf", "PersistenceRequired": Byte(1)})
    return t


def pasieka():
    t = Template(15, 7, 15, 29)
    t.fill(0, 0, 0, 14, 0, 14, "grass_block")
    t.walls(0, 1, 0, 14, 1, 14, "oak_fence"); t.set(7, 1, 0, "oak_fence_gate[facing=south]")
    for x in range(2, 13, 2):
        for z in (2, 12):
            t.set(x, 1, z, "beehive[facing=south,honey_level=5]", {"id": "minecraft:beehive", "bees": [
                {"entity_data": {"id": "minecraft:bee"}, "min_ticks_in_hive": 600, "ticks_in_hive": 0}]})
    for x in range(1, 14):
        for z in range(4, 11):
            if t.rng.random() < 0.55:
                t.set(x, 1, z, t.rng.choice(["dandelion", "poppy", "cornflower", "allium", "azure_bluet", "oxeye_daisy"]))
    t.fill(5, 1, 6, 9, 3, 8, "air")
    t.walls(5, 1, 6, 9, 3, 8, "oak_planks"); t.fill(5, 4, 6, 9, 4, 8, "oak_slab[type=bottom]")
    t.fill(7, 1, 6, 7, 2, 6, "air")
    t.chest(8, 1, 7, "west", "pasieka"); t.set(6, 1, 7, "honey_block")
    return t


def posterunek_pustkowia():
    t = Template(17, 10, 15, 30)
    t.fill(0, 0, 0, 16, 0, 14, "red_sand")
    t.room(2, 0, 2, 12, 5, 10, "stripped_dark_oak_log", floor="dark_oak_planks", ceil="dark_oak_planks")
    t.fill(3, 1, 3, 11, 4, 9, "air")
    t.fill(6, 1, 2, 7, 2, 2, "air")
    t.fill(1, 1, 0, 13, 1, 1, "dark_oak_planks"); t.fill(1, 2, 0, 13, 2, 0, "dark_oak_fence")
    t.set(6, 2, 0, "air"); t.set(7, 2, 0, "air")
    t.fill(2, 6, 2, 12, 6, 2, "dark_oak_fence")
    t.fill(4, 1, 9, 10, 1, 9, "spruce_planks")
    t.fill(4, 2, 9, 10, 2, 9, "barrel[facing=up]")
    t.set(3, 1, 3, "red_bed[facing=south,part=foot]"); t.set(3, 1, 4, "red_bed[facing=south,part=head]")
    t.chest(11, 1, 3, "west", "posterunek_pustkowia"); t.chest(11, 1, 5, "west", "posterunek_pustkowia")
    t.set(7, 4, 6, "lantern[hanging=true]")
    # wieża z wodą
    t.fill(14, 1, 9, 14, 6, 9, "dark_oak_fence"); t.fill(16, 1, 9, 16, 6, 9, "dark_oak_fence")
    t.fill(14, 1, 13, 14, 6, 13, "dark_oak_fence"); t.fill(16, 1, 13, 16, 6, 13, "dark_oak_fence")
    t.walls(14, 7, 9, 16, 9, 13, "spruce_planks"); t.fill(15, 8, 10, 15, 9, 12, "water")
    for p in ((0, 1, 13), (5, 1, 13), (13, 1, 6)):
        t.set(*p, "cactus")
    return t


NEW_STRUCTURES = [
    ("stary_wiatrak", "Stary Wiatrak", stary_wiatrak, ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow"], -1, "beard_thin", 26, 9, 71625326),
    ("ruiny_zamku", "Ruiny Zamku", ruiny_zamku, ["minecraft:plains", "minecraft:forest", "minecraft:meadow", "minecraft:windswept_hills", "#minecraft:is_taiga"], -1, "beard_thin", 34, 12, 71625327),
    ("dom_rybaka", "Dom Rybaka", dom_rybaka, ["#minecraft:is_river", "#minecraft:is_beach"], 0, "none", 26, 9, 71625328),
    ("oaza", "Oaza", oaza, ["minecraft:desert"], -1, "beard_thin", 24, 8, 71625329),
    ("podziemny_grobowiec", "Podziemny Grobowiec", podziemny_grobowiec, ["minecraft:desert", "#minecraft:is_badlands"], -10, "none", 30, 10, 71625330),
    ("grzybowa_chata", "Grzybowa Chata", grzybowa_chata, ["minecraft:dark_forest", "minecraft:mushroom_fields", "minecraft:swamp"], -1, "beard_thin", 26, 9, 71625331),
    ("obserwatorium", "Obserwatorium", obserwatorium, ["#minecraft:is_mountain", "minecraft:meadow", "minecraft:windswept_hills"], -1, "beard_thin", 32, 11, 71625332),
    ("opuszczona_kuznia", "Opuszczona Kuźnia", opuszczona_kuznia, ["minecraft:plains", "#minecraft:is_taiga", "minecraft:savanna", "minecraft:forest"], -1, "beard_thin", 26, 9, 71625333),
    ("kamienny_krag", "Kamienny Krąg", kamienny_krag, ["minecraft:plains", "minecraft:meadow", "minecraft:forest", "minecraft:birch_forest", "minecraft:flower_forest"], -1, "beard_thin", 24, 8, 71625334),
    ("ogrody_druidow", "Ogrody Druidów", ogrody_druidow, ["minecraft:flower_forest", "minecraft:forest", "minecraft:birch_forest", "minecraft:meadow", "minecraft:cherry_grove"], -1, "beard_box", 30, 10, 71625335),
    ("kuznia_piglinow", "Kuźnia Piglinów", kuznia_piglinow, ["#minecraft:is_nether"], None, "beard_box", 26, 9, 71625336),
    ("oltarz_endu", "Ołtarz Endu", oltarz_endu, ["minecraft:end_highlands", "minecraft:end_midlands"], -1, "none", 22, 7, 71625337),
    ("oboz_mysliwych", "Obóz Myśliwych", oboz_mysliwych, ["#minecraft:is_taiga", "minecraft:snowy_plains", "minecraft:grove", "minecraft:snowy_taiga"], -1, "beard_thin", 24, 8, 71625338),
    ("pasieka", "Pasieka", pasieka, ["minecraft:flower_forest", "minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:cherry_grove"], -1, "beard_thin", 24, 8, 71625339),
    ("posterunek_pustkowia", "Posterunek na Pustkowiu", posterunek_pustkowia, ["#minecraft:is_badlands"], -1, "beard_thin", 26, 9, 71625340),
]



# ----------------------------------------------------------------------------- struktury 31-50

def roof_gable(t, x1, x2, z1, z2, y, stairs, axis="x"):
    """Dwuspadowy dach wzdłuż osi x (szczyt na środku z)."""
    i = 0
    while z1 + i <= z2 - i:
        for x in range(x1, x2 + 1):
            if z1 + i == z2 - i:
                t.set(x, y + i, z1 + i, stairs.replace("_stairs", "_slab") + "[type=bottom]" if "_stairs" in stairs else stairs)
            else:
                t.set(x, y + i, z1 + i, f"{stairs}[facing=south]")
                t.set(x, y + i, z2 - i, f"{stairs}[facing=north]")
        i += 1


def mroczna_rezydencja():
    t = Template(25, 17, 21, 31)
    t.fill(0, 0, 0, 24, 0, 20, "cobblestone")
    t.room(1, 0, 3, 23, 6, 19, "dark_oak_planks", floor="dark_oak_planks", ceil="dark_oak_planks")
    t.room(4, 6, 5, 20, 11, 17, "dark_oak_planks", floor="dark_oak_planks")
    for x in (1, 7, 12, 17, 23):
        t.fill(x, 1, 3, x, 6, 3, "dark_oak_log"); t.fill(x, 1, 19, x, 6, 19, "dark_oak_log")
    for x in (4, 9, 15, 20):
        t.fill(x, 7, 5, x, 11, 5, "dark_oak_log"); t.fill(x, 7, 17, x, 11, 17, "dark_oak_log")
    roof_gable(t, 3, 21, 4, 18, 11, "deepslate_tile_stairs")
    t.fill(11, 1, 3, 13, 3, 3, "air"); t.fill(11, 0, 0, 13, 0, 2, "cobblestone_stairs[facing=north]")
    for x in (4, 9, 15, 20):
        t.set(x, 3, 3, "gray_stained_glass_pane"); t.set(x, 3, 19, "gray_stained_glass_pane")
    t.fill(8, 1, 6, 16, 1, 16, "red_carpet")
    for x in (3, 21):
        for z in (6, 11, 16):
            t.set(x, 1, z, "bookshelf"); t.set(x, 2, z, "bookshelf")
    t.fill(22, 1, 10, 22, 6, 10, "ladder[facing=west]")
    t.set(22, 6, 10, "air")
    t.set(12, 7, 15, "crying_obsidian"); t.set(12, 8, 15, "soul_lantern")
    t.chest(10, 7, 16, "north", "mroczna_rezydencja"); t.chest(14, 7, 16, "north", "mroczna_rezydencja")
    t.chest(2, 1, 18, "east", "mroczna_rezydencja"); t.chest(22, 1, 4, "west", "mroczna_rezydencja")
    t.set(5, 3, 8, "cobweb"); t.set(19, 3, 14, "cobweb"); t.set(12, 10, 10, "lantern[hanging=true]")
    t.entity(12, 7, 11, boss("evoker", "Mroczny Arcymag", "dark_purple", 350, None, 12, "mroczny_arcymag", speed=0.42))
    for x in (6, 18):
        t.entity(x, 1, 11, guard("vindicator", {"HandItems": [item("iron_axe"), {}]}))
    t.entity(12, 1, 8, guard("evoker"))
    return t


def fort_najezdzcow():
    t = Template(29, 14, 29, 32)
    t.fill(0, 0, 0, 28, 0, 28, "coarse_dirt")
    t.walls(1, 1, 1, 27, 5, 27, "spruce_log")
    t.walls(1, 6, 1, 27, 6, 27, "spruce_fence")
    t.fill(2, 1, 2, 26, 8, 26, "air")
    t.fill(13, 1, 1, 15, 4, 1, "air"); t.fill(13, 5, 1, 15, 5, 1, "dark_oak_planks")
    for x, z in ((1, 1), (27, 1), (1, 27), (27, 27)):
        t.fill(x - 1, 1, z - 1, x + 1, 9, z + 1, "dark_oak_planks")
        t.fill(x - 1, 10, z - 1, x + 1, 10, z + 1, "dark_oak_slab[type=bottom]")
        t.set(x, 11, z, "dark_oak_fence")
        t.set(x, 12, z, "gray_wool")
    t.fill(2, 4, 2, 26, 4, 3, "spruce_planks"); t.fill(2, 4, 25, 26, 4, 26, "spruce_planks")
    t.room(17, 0, 17, 25, 6, 25, "dark_oak_planks", floor="spruce_planks", ceil="dark_oak_slab[type=bottom]")
    t.fill(21, 1, 17, 21, 2, 17, "air")
    t.chest(18, 1, 24, "east", "fort_najezdzcow"); t.chest(24, 1, 24, "west", "fort_najezdzcow"); t.barrel(24, 1, 18, "up", "fort_najezdzcow")
    t.fill(4, 1, 20, 8, 2, 24, "hay_block")
    t.set(10, 1, 6, "campfire[lit=true]")
    t.set(6, 1, 6, "fletching_table"); t.set(7, 1, 6, "smithing_table")
    t.fill(3, 1, 10, 3, 2, 14, "target")
    t.entity(14, 1, 14, boss("ravager", "Bestia Wojny", "red", 450, 18, 14, "bestia_wojny", speed=0.33,
                            extra={"Passengers": [guard("pillager", {"HandItems": [item("crossbow"), {}]})]}))
    for x, z in ((8, 10), (20, 8), (10, 20)):
        t.entity(x, 1, z, guard("pillager", {"HandItems": [item("crossbow"), {}]}))
    t.entity(14, 1, 6, guard("vindicator", {"HandItems": [item("iron_axe"), {}]}))
    return t


def zatopiona_swiatynia():
    t = Template(23, 15, 23, 33)
    t.fill(0, 0, 0, 22, 0, 22, "dark_prismarine")
    t.room(2, 0, 2, 20, 11, 20, "prismarine_bricks", floor="dark_prismarine", ceil="prismarine_bricks")
    t.fill(3, 1, 3, 19, 10, 19, "water")
    for x in (2, 20):
        for z in (2, 20):
            t.fill(x - 1, 0, z - 1, x + 1, 13, z + 1, "prismarine")
            t.set(x, 14, z, "sea_lantern")
    t.fill(5, 12, 5, 17, 12, 17, "prismarine_brick_slab[type=bottom,waterlogged=true]")
    t.fill(8, 13, 8, 14, 13, 14, "dark_prismarine")
    t.fill(10, 1, 2, 12, 4, 2, "water")
    for x in (6, 16):
        for z in (6, 16):
            t.fill(x, 1, z, x, 10, z, "prismarine_bricks"); t.set(x, 5, z, "sea_lantern")
    t.fill(9, 1, 9, 13, 1, 13, "gold_block")
    t.chest(10, 2, 11, "south", "zatopiona_swiatynia"); t.chest(12, 2, 11, "south", "zatopiona_swiatynia")
    t.set(10, 2, 11, "chest[facing=south,waterlogged=true]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/zatopiona_swiatynia"})
    t.set(12, 2, 11, "chest[facing=south,waterlogged=true]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/zatopiona_swiatynia"})
    for p in ((4, 1, 18), (18, 1, 4)):
        t.set(*p, "sea_pickle[pickles=4,waterlogged=true]")
    t.entity(11, 4, 11, boss("elder_guardian", "Pradawny Straznik", "dark_green", 400, 12, 14, "pradawny_straznik",
                             effects=(("resistance", 1),)))
    for p in ((5, 3, 11), (17, 3, 11)):
        t.entity(*p, guard("guardian"))
    return t


def wieza_iluzjonisty():
    t = Template(13, 32, 13, 34)
    c = 6
    t.disk(c, c, 6, 0, "calcite")
    for y in range(1, 27):
        r = 4 if y < 20 else 3
        t.ring(c, c, r, y, y, "blue_terracotta" if (y // 4) % 2 else "light_blue_terracotta")
        t.disk(c, c, r - 1, y, "air")
    for y in (8, 16, 24):
        t.disk(c, c, 3 if y < 20 else 2, y, "smooth_quartz")
        t.set(c + 2, y, c, "air")
    for y in range(1, 26):
        if y < 24:
            t.set(c + 2 if y < 20 else c + 1, y, c, "ladder[facing=west]")
    t.set(c + 3, 1, c, "light_blue_terracotta")
    for y, r in ((27, 4), (28, 3), (29, 2), (30, 1)):
        t.disk(c, c, r, y, "purple_concrete")
    t.set(c, 31, c, "end_rod[facing=up]")
    t.set(c, 1, c - 4, "air"); t.set(c, 2, c - 4, "air")
    for y in (4, 12, 20):
        for dx, dz in ((4, 0), (-4, 0), (0, 4)):
            t.set(c + dx, y, c + dz, "light_blue_stained_glass")
    t.set(c, 17, c, "enchanting_table"); t.set(c - 2, 17, c, "bookshelf")
    t.chest(c - 2, 25, c, "east", "wieza_iluzjonisty"); t.chest(c, 9, c + 2, "north", "wieza_iluzjonisty")
    t.entity(c, 25, c - 1, boss("illusioner", "Iluzjonista", "blue", 320, None, 10, "iluzjonista", speed=0.4,
                                extra={"HandItems": [item("bow"), {}]}))
    t.entity(c, 1, c, guard("pillager", {"HandItems": [item("crossbow"), {}]}))
    return t


def bagienna_krypta():
    t = Template(19, 12, 19, 35)
    t.fill(0, 0, 0, 18, 0, 18, "mud")
    t.room(2, 0, 2, 16, 7, 16, "mud_bricks", floor="packed_mud", ceil="mud_bricks")
    for x in (2, 16):
        for z in (2, 16):
            t.fill(x, 0, z, x, 9, z, "mangrove_log")
    t.fill(8, 1, 2, 10, 3, 2, "air")
    t.fill(4, 8, 4, 14, 8, 14, "mud_brick_slab[type=bottom]")
    t.fill(7, 9, 7, 11, 9, 11, "moss_block")
    for x in range(4, 15, 3):
        t.set(x, 6, 9, "cobweb")
    t.set(9, 1, 14, "cauldron"); t.set(8, 1, 14, "brewing_stand"); t.set(10, 1, 14, "brewing_stand")
    t.chest(4, 1, 15, "north", "bagienna_krypta"); t.chest(14, 1, 15, "north", "bagienna_krypta")
    t.spawner(4, 1, 4, "cave_spider"); t.spawner(14, 1, 4, "cave_spider")
    t.set(9, 6, 9, "lantern[hanging=true]")
    t.entity(9, 1, 10, boss("witch", "Wiedzma Bagien", "dark_green", 300, None, 10, "wiedzma_bagien", speed=0.32))
    return t


def ognista_kaplica():
    t = Template(19, 18, 19, 36)
    for x, z in ((3, 3), (15, 3), (3, 15), (15, 15)):
        t.fill(x - 1, 0, z - 1, x + 1, 4, z + 1, "basalt[axis=y]")
    t.fill(0, 5, 0, 18, 5, 18, "polished_basalt[axis=y]")
    t.room(2, 5, 2, 16, 13, 16, "nether_bricks", floor="red_nether_bricks", ceil="nether_bricks")
    t.fill(8, 6, 2, 10, 9, 2, "air")
    for y in range(14, 17):
        t.disk(9, 9, 16 - y, y, "nether_bricks")
    t.set(9, 17, 9, "magma_block")
    for x in (5, 13):
        for z in (5, 13):
            t.fill(x, 6, z, x, 12, z, "chiseled_nether_bricks"); t.set(x, 13, z, "shroomlight")
    t.fill(7, 6, 7, 11, 6, 11, "magma_block")
    t.fill(8, 6, 8, 10, 6, 10, "gold_block")
    t.chest(4, 6, 15, "east", "ognista_kaplica"); t.chest(14, 6, 15, "west", "ognista_kaplica"); t.chest(9, 6, 15, "north", "ognista_kaplica")
    t.spawner(4, 6, 4, "blaze"); t.spawner(14, 6, 4, "blaze")
    t.entity(9, 7, 9, boss("blaze", "Ognisty Tyran", "gold", 350, 12, 12, "ognisty_tyran", effects=(("resistance", 1),)))
    t.entity(6, 6, 11, guard("magma_cube", {"Size": 3}))
    return t


def szalas_pustelnika():
    t = Template(9, 8, 9, 37)
    t.fill(0, 0, 0, 8, 0, 8, "podzol")
    t.room(1, 0, 1, 7, 4, 7, "spruce_log[axis=y]", floor="spruce_planks")
    t.fill(1, 5, 1, 7, 5, 7, "spruce_slab[type=bottom]"); t.fill(2, 6, 2, 6, 6, 6, "spruce_slab[type=bottom]")
    t.fill(3, 7, 3, 5, 7, 5, "spruce_slab[type=bottom]")
    t.set(4, 1, 1, "spruce_door[facing=south,half=lower,hinge=left]"); t.set(4, 2, 1, "spruce_door[facing=south,half=upper,hinge=left]")
    t.set(2, 1, 6, "furnace[facing=east]"); t.set(6, 1, 6, "chest[facing=west]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/szalas_pustelnika"})
    t.set(6, 1, 2, "white_bed[facing=north,part=foot]")
    t.set(6, 1, 3, "white_bed[facing=north,part=head]")
    t.set(4, 3, 4, "lantern[hanging=true]"); t.set(1, 2, 4, "glass_pane"); t.set(7, 2, 4, "glass_pane")
    t.set(0, 1, 4, "oak_log[axis=y]") ; t.set(8, 1, 7, "spruce_fence")
    return t


def opuszczona_stajnia():
    t = Template(17, 8, 11, 38)
    t.fill(0, 0, 0, 16, 0, 10, "dirt_path")
    t.fill(1, 1, 1, 15, 4, 9, "air")
    for x in range(1, 16, 2):
        t.fill(x, 1, 1, x, 4, 1, "oak_log"); t.fill(x, 1, 9, x, 4, 9, "oak_log")
    t.fill(1, 5, 1, 15, 5, 9, "oak_planks"); roof_gable(t, 0, 16, 0, 10, 5, "oak_stairs")
    for x in range(2, 15, 3):
        t.fill(x, 1, 6, x, 1, 8, "oak_fence")
    t.fill(2, 1, 2, 14, 1, 2, "hay_block")
    t.set(14, 1, 8, "chest[facing=west]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/opuszczona_stajnia"})
    t.set(3, 1, 4, "water_cauldron[level=3]")
    t.entity(5, 1, 7, guard("horse")); t.entity(11, 1, 7, guard("donkey"))
    return t


def porzucone_targowisko():
    t = Template(19, 6, 15, 39)
    t.fill(0, 0, 0, 18, 0, 14, "cobblestone")
    for _ in range(40):
        t.set(t.rng.randrange(19), 0, t.rng.randrange(15), t.rng.choice(["gravel", "mossy_cobblestone", "stone_bricks"]))
    colors = ["red", "yellow", "lime", "light_blue", "orange", "purple"]
    for i, (x, z) in enumerate(((1, 1), (7, 1), (13, 1), (1, 9), (7, 9), (13, 9))):
        t.fill(x, 1, z, x + 4, 3, z + 4, "air")
        for cx, cz in ((x, z), (x + 4, z), (x, z + 4), (x + 4, z + 4)):
            t.fill(cx, 1, cz, cx, 3, cz, "oak_fence")
        t.fill(x, 4, z, x + 4, 4, z + 4, f"{colors[i]}_wool")
        t.fill(x + 1, 1, z + 2, x + 3, 1, z + 2, "barrel[facing=up]")
        if i % 2 == 0:
            t.barrel(x + 2, 1, z + 3, "up", "porzucone_targowisko")
    t.set(9, 1, 7, "bell[attachment=floor,facing=north]")
    return t


def wieza_sygnalowa():
    t = Template(9, 19, 9, 40)
    t.fill(0, 0, 0, 8, 0, 8, "cobblestone")
    t.room(2, 0, 2, 6, 14, 6, "andesite", floor="cobblestone")
    t.fill(3, 1, 3, 3, 14, 3, "ladder[facing=east]")
    t.set(4, 1, 2, "air"); t.set(4, 2, 2, "air")
    t.fill(1, 15, 1, 7, 15, 7, "polished_andesite"); t.set(3, 15, 3, "air")
    t.walls(1, 16, 1, 7, 16, 7, "andesite_wall")
    t.fill(4, 16, 4, 4, 16, 4, "netherrack")
    t.set(4, 17, 4, "campfire[lit=true]")
    t.set(5, 1, 5, "chest[facing=north]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/wieza_sygnalowa"})
    t.chest(6, 16, 2, "west", "wieza_sygnalowa")
    return t


def kamieniolom():
    t = Template(17, 12, 17, 41)
    g = 8
    t.fill(0, g, 0, 16, g, 16, "gravel")
    for d in range(g):
        r1 = 2 + d // 2
        t.fill(r1, g - d, r1, 16 - r1, g - d + 3, 16 - r1, "air")
        t.fill(r1, g - d - 1, r1, 16 - r1, g - d - 1, 16 - r1, "stone")
    for p in ((5, 2, 5), (11, 3, 6), (6, 1, 10), (10, 2, 11), (8, 1, 8)):
        t.set(*p, t.rng.choice(["iron_ore", "coal_ore", "copper_ore", "gold_ore"]))
    t.set(8, 0, 8, "diamond_ore")
    t.fill(1, g + 1, 1, 3, g + 2, 3, "air")
    t.set(2, g + 1, 2, "chest[facing=south]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/kamieniolom"})
    t.barrel(8, 2, 8, "up", "kamieniolom")
    t.fill(14, g + 1, 13, 14, g + 3, 13, "oak_fence"); t.set(14, g + 4, 13, "lantern")
    return t


def wielkie_drzewo():
    t = Template(19, 30, 19, 42)
    c = 9
    t.disk(c, c, 3, 0, "rooted_dirt")
    for y in range(1, 20):
        t.disk(c, c, 2 if y < 12 else 1, y, "oak_wood")
    for y, r in ((20, 7), (21, 8), (22, 8), (23, 7), (24, 6), (25, 4), (26, 2)):
        t.disk(c, c, r, y, "oak_leaves[persistent=true]")
    t.disk(c, c, 6, 14, "spruce_planks")
    t.ring(c, c, 6, 15, 15, "spruce_fence")
    t.fill(c - 3, 15, c - 3, c + 3, 18, c + 3, "air")
    t.walls(c - 3, 15, c - 3, c + 3, 18, c + 3, "spruce_planks"); t.fill(c - 3, 19, c - 3, c + 3, 19, c + 3, "spruce_slab[type=bottom]")
    t.disk(c, c, 1, 15, "oak_wood"); t.disk(c, c, 1, 16, "oak_wood"); t.disk(c, c, 1, 17, "oak_wood"); t.disk(c, c, 1, 18, "oak_wood")
    t.set(c, 15, c - 3, "air"); t.set(c, 16, c - 3, "air")
    for y in range(1, 15):
        t.set(c + 3, y, c, "ladder[facing=east]")
    t.set(c + 3, 15, c, "air")
    t.chest(c - 2, 15, c + 2, "east", "wielkie_drzewo"); t.chest(c + 2, 15, c + 2, "west", "wielkie_drzewo")
    t.set(c - 2, 15, c - 2, "crafting_table"); t.set(c + 2, 18, c - 2, "lantern[hanging=true]")
    return t


def lodowa_krypta():
    t = Template(17, 16, 17, 43)
    g = 11
    t.fill(6, g, 6, 10, g + 4, 10, "packed_ice"); t.fill(7, g + 1, 7, 9, g + 4, 9, "air")
    t.fill(8, g + 1, 6, 8, g + 2, 6, "air"); t.set(8, g + 5, 8, "blue_ice")
    t.fill(7, 1, 7, 9, g, 9, "air")
    for y in range(1, g + 1):
        t.set(8, y, 9, "ladder[facing=north]")
    t.set(8, g, 10, "packed_ice")
    t.room(1, 0, 1, 15, 7, 15, "packed_ice", floor="blue_ice", ceil="packed_ice")
    t.fill(7, 7, 7, 9, 7, 9, "air")
    for x in (4, 12):
        for z in (4, 12):
            t.fill(x, 1, z, x, 6, z, "blue_ice"); t.set(x, 6, z, "sea_lantern")
    t.chest(3, 1, 8, "east", "lodowa_krypta"); t.chest(13, 1, 8, "west", "lodowa_krypta"); t.chest(8, 1, 13, "north", "lodowa_krypta")
    t.spawner(8, 1, 3, "stray")
    t.entity(8, 1, 6, guard("stray", {"CustomName": json.dumps({"text": "Lodowy Straznik"}), "Health": Float(60),
                                      "attributes": [{"id": "minecraft:max_health", "base": Double(60)}]}))
    return t


def zapomniana_biblioteka():
    t = Template(21, 14, 17, 44)
    t.fill(0, 0, 0, 20, 0, 16, "stone_bricks")
    t.room(1, 0, 1, 19, 9, 15, "stone_bricks", floor="dark_oak_planks", ceil="stone_bricks")
    roof_gable(t, 0, 20, 0, 16, 10, "stone_brick_stairs")
    t.fill(9, 1, 1, 11, 3, 1, "air")
    for x in range(3, 18, 3):
        for z in (4, 12):
            t.fill(x, 1, z, x + 1, 4, z, "bookshelf")
    t.fill(2, 5, 2, 18, 5, 14, "spruce_slab[type=top]")
    t.fill(5, 5, 5, 15, 5, 11, "air")
    t.fill(18, 1, 8, 18, 5, 8, "ladder[facing=west]")
    for x in (3, 17):
        t.fill(x, 6, 3, x, 8, 13, "bookshelf")
    t.set(10, 1, 13, "lectern[facing=north]"); t.set(10, 1, 8, "enchanting_table")
    t.chest(4, 6, 8, "east", "zapomniana_biblioteka"); t.chest(16, 1, 2, "north", "zapomniana_biblioteka")
    t.chest(2, 1, 14, "east", "zapomniana_biblioteka")
    for x in (5, 15):
        t.set(x, 8, 8, "lantern[hanging=true]")
    return t


def pracownia_alchemika():
    t = Template(11, 10, 11, 45)
    t.fill(0, 0, 0, 10, 0, 10, "mossy_cobblestone")
    t.room(1, 0, 1, 9, 5, 9, "bricks", floor="spruce_planks", ceil="spruce_planks")
    roof_gable(t, 0, 10, 0, 10, 6, "mud_brick_stairs")
    t.fill(5, 1, 1, 5, 2, 1, "air")
    t.fill(5, 6, 8, 5, 9, 8, "bricks")
    t.set(3, 1, 8, "brewing_stand"); t.set(4, 1, 8, "brewing_stand"); t.set(6, 1, 8, "water_cauldron[level=3]")
    t.set(8, 1, 8, "chest[facing=west]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/pracownia_alchemika"})
    t.barrel(8, 1, 6, "west", "pracownia_alchemika")
    t.fill(2, 1, 3, 2, 3, 5, "bookshelf")
    for p in ((7, 3, 2), (3, 3, 2)):
        t.set(*p, "potted_crimson_fungus")
    t.set(5, 4, 5, "lantern[hanging=true]")
    return t


def pomnik_bohatera():
    t = Template(11, 16, 11, 46)
    t.fill(0, 0, 0, 10, 0, 10, "polished_andesite")
    t.fill(2, 1, 2, 8, 1, 8, "stone_bricks"); t.fill(3, 2, 3, 7, 2, 7, "chiseled_stone_bricks")
    # postać z bloków
    t.fill(4, 3, 5, 4, 5, 5, "polished_diorite"); t.fill(6, 3, 5, 6, 5, 5, "polished_diorite")
    t.fill(4, 6, 5, 6, 9, 5, "smooth_quartz"); t.fill(3, 8, 5, 3, 9, 5, "smooth_quartz"); t.fill(7, 8, 5, 7, 9, 5, "smooth_quartz")
    t.fill(5, 10, 5, 5, 11, 5, "chiseled_quartz_block")
    t.fill(8, 7, 5, 8, 13, 5, "iron_bars"); t.set(8, 14, 5, "lightning_rod")
    t.set(5, 1, 1, "chest[facing=north]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/pomnik_bohatera"})
    for x, z in ((1, 1), (9, 1), (1, 9), (9, 9)):
        t.set(x, 1, z, "cobblestone_wall"); t.set(x, 2, z, "lantern")
    for p in ((2, 1, 1), (8, 1, 9)):
        t.set(*p, "poppy")
    return t


def wykopalisko():
    t = Template(15, 6, 15, 47)
    t.fill(0, 0, 0, 14, 0, 14, "sand")
    t.fill(3, -0, 3, 11, 0, 11, "sand")
    t.fill(3, 1, 3, 11, 4, 11, "air")
    t.walls(2, 1, 2, 12, 1, 12, "oak_fence"); t.set(7, 1, 2, "air")
    for x in range(4, 11, 2):
        for z in range(4, 11, 2):
            t.set(x, 0, z, "suspicious_sand", {"id": "minecraft:brushable_block", "LootTable": f"{NS}:archaeology/wykopalisko"})
    t.fill(0, 1, 0, 3, 3, 1, "air")
    t.fill(0, 1, 13, 3, 3, 14, "air")
    for x, z in ((0, 13), (3, 13)):
        t.fill(x, 1, z, x, 2, z, "oak_fence")
    t.fill(0, 3, 13, 3, 3, 14, "white_wool")
    t.set(1, 1, 14, "chest[facing=north]", {"id": "minecraft:chest", "LootTable": f"{NS}:chests/wykopalisko"})
    t.set(2, 1, 14, "barrel[facing=up]")
    t.set(13, 1, 1, "barrel[facing=up]")
    return t


def maly_port():
    t = Template(21, 8, 17, 48)
    t.fill(2, 0, 0, 18, 0, 4, "spruce_planks")
    for x in (2, 10, 18):
        t.fill(x, -0, 5, x, 0, 16, "spruce_planks")
        t.fill(x - 1, 0, 6, x + 1, 0, 16, "spruce_planks")
        for z in (8, 12, 16):
            t.set(x - 1, 1, z, "spruce_fence"); t.set(x + 1, 1, z, "spruce_fence")
    t.room(12, 0, 0, 18, 5, 4, "spruce_planks", floor="spruce_planks", ceil="spruce_slab[type=bottom]")
    t.set(15, 1, 4, "air"); t.set(15, 2, 4, "air")
    t.chest(13, 1, 1, "south", "maly_port"); t.barrel(17, 1, 1, "up", "maly_port")
    t.set(14, 1, 1, "barrel[facing=up]"); t.set(16, 1, 1, "barrel[facing=up]")
    for p in ((2, 1, 0), (8, 1, 0)):
        t.set(*p, "spruce_fence"); t.set(p[0], 2, p[2], "lantern")
    t.set(2, 1, 4, "barrel[facing=up]")
    return t


def spalona_straznica():
    t = Template(13, 22, 13, 49)
    for x, z in ((2, 2), (10, 2), (2, 10), (10, 10)):
        t.fill(x - 1, 0, z - 1, x + 1, 3, z + 1, "blackstone")
    t.fill(0, 4, 0, 12, 4, 12, "polished_blackstone")
    t.room(3, 4, 3, 9, 18, 9, "polished_blackstone_bricks", floor="polished_blackstone")
    t.fill(4, 5, 8, 4, 18, 8, "ladder[facing=east]")
    t.fill(6, 5, 3, 6, 6, 3, "air")
    t.fill(2, 19, 2, 10, 19, 10, "polished_blackstone_brick_slab[type=bottom]"); t.set(4, 19, 8, "air")
    t.walls(2, 20, 2, 10, 20, 10, "polished_blackstone_brick_wall")
    for y in (8, 12, 16):
        t.set(3, y, 6, "iron_bars"); t.set(9, y, 6, "iron_bars"); t.set(6, y, 9, "iron_bars")
    t.fill(5, 11, 5, 8, 11, 8, "soul_soil"); t.set(6, 12, 6, "soul_campfire[lit=true]")
    t.chest(8, 5, 4, "west", "spalona_straznica"); t.chest(8, 12, 8, "west", "spalona_straznica")
    t.chest(9, 20, 9, "west", "spalona_straznica")
    t.spawner(6, 5, 6, "wither_skeleton")
    for x in (4, 8):
        t.entity(x, 20, 5, guard("wither_skeleton"))
    return t


def ametystowa_grota():
    t = Template(17, 13, 17, 50)
    c, cy = 8, 6
    for x in range(17):
        for y in range(13):
            for z in range(17):
                d = math.sqrt((x - c) ** 2 + ((y - cy) * 1.3) ** 2 + (z - c) ** 2)
                if d <= 4.6:
                    t.set(x, y, z, "air")
                elif d <= 5.6:
                    t.set(x, y, z, "amethyst_block" if t.rng.random() > 0.15 else "budding_amethyst")
                elif d <= 6.6:
                    t.set(x, y, z, "calcite")
                elif d <= 7.5:
                    t.set(x, y, z, "smooth_basalt")
    for _ in range(40):
        x, y, z = t.rng.randrange(4, 13), t.rng.randrange(2, 11), t.rng.randrange(4, 13)
        if t.get(x, y, z) == "air" and t.get(x, y - 1, z) in ("amethyst_block", "budding_amethyst"):
            t.set(x, y, z, "amethyst_cluster[facing=up]")
    t.fill(6, 2, 6, 10, 2, 10, "calcite")
    t.chest(7, 3, 8, "east", "ametystowa_grota"); t.chest(9, 3, 8, "west", "ametystowa_grota")
    t.set(8, 3, 8, "lantern")
    t.fill(8, 3, 0, 8, 5, 4, "air")
    return t


NEW20 = [
    ("mroczna_rezydencja", "Mroczna Rezydencja", mroczna_rezydencja, ["minecraft:dark_forest"], -1, "beard_thin", 40, 14, 71625341),
    ("fort_najezdzcow", "Fort Najeźdźców", fort_najezdzcow, ["minecraft:plains", "#minecraft:is_savanna", "#minecraft:is_taiga", "minecraft:meadow"], -1, "beard_box", 44, 15, 71625342),
    ("zatopiona_swiatynia", "Zatopiona Świątynia", zatopiona_swiatynia, ["#minecraft:is_deep_ocean", "minecraft:ocean", "minecraft:lukewarm_ocean"], "ocean", "none", 40, 14, 71625343),
    ("wieza_iluzjonisty", "Wieża Iluzjonisty", wieza_iluzjonisty, ["#minecraft:is_mountain", "minecraft:meadow", "minecraft:windswept_hills", "minecraft:cherry_grove"], -1, "beard_thin", 44, 15, 71625344),
    ("bagienna_krypta", "Bagienna Krypta", bagienna_krypta, ["minecraft:swamp", "minecraft:mangrove_swamp"], -1, "beard_thin", 40, 14, 71625345),
    ("ognista_kaplica", "Ognista Kaplica", ognista_kaplica, ["minecraft:basalt_deltas", "minecraft:nether_wastes", "minecraft:crimson_forest"], None, "beard_box", 34, 12, 71625346),
    ("szalas_pustelnika", "Szałas Pustelnika", szalas_pustelnika, ["minecraft:snowy_taiga", "#minecraft:is_taiga", "minecraft:grove"], -1, "beard_thin", 22, 8, 71625347),
    ("opuszczona_stajnia", "Opuszczona Stajnia", opuszczona_stajnia, ["minecraft:plains", "#minecraft:is_savanna", "minecraft:meadow"], -1, "beard_thin", 24, 8, 71625348),
    ("porzucone_targowisko", "Porzucone Targowisko", porzucone_targowisko, ["minecraft:plains", "minecraft:desert", "#minecraft:is_savanna"], -1, "beard_box", 28, 9, 71625349),
    ("wieza_sygnalowa", "Wieża Sygnałowa", wieza_sygnalowa, ["minecraft:windswept_hills", "minecraft:stony_shore", "minecraft:meadow", "#minecraft:is_mountain"], -1, "beard_thin", 26, 9, 71625350),
    ("kamieniolom", "Kamieniołom", kamieniolom, ["minecraft:windswept_hills", "minecraft:windswept_gravelly_hills", "minecraft:stony_shore", "minecraft:plains"], -9, "none", 28, 9, 71625351),
    ("wielkie_drzewo", "Wielkie Drzewo", wielkie_drzewo, ["minecraft:forest", "minecraft:birch_forest", "minecraft:old_growth_birch_forest", "minecraft:flower_forest"], -1, "beard_thin", 30, 10, 71625352),
    ("lodowa_krypta", "Lodowa Krypta", lodowa_krypta, ["minecraft:frozen_peaks", "minecraft:snowy_slopes", "minecraft:ice_spikes", "minecraft:jagged_peaks", "minecraft:snowy_plains"], -12, "none", 30, 10, 71625353),
    ("zapomniana_biblioteka", "Zapomniana Biblioteka", zapomniana_biblioteka, ["minecraft:forest", "minecraft:dark_forest", "minecraft:birch_forest", "minecraft:plains"], -1, "beard_thin", 32, 11, 71625354),
    ("pracownia_alchemika", "Pracownia Alchemika", pracownia_alchemika, ["minecraft:swamp", "minecraft:forest", "minecraft:birch_forest", "minecraft:dark_forest"], -1, "beard_thin", 24, 8, 71625355),
    ("pomnik_bohatera", "Pomnik Bohatera", pomnik_bohatera, ["minecraft:plains", "minecraft:meadow", "minecraft:sunflower_plains"], -1, "beard_thin", 30, 10, 71625356),
    ("wykopalisko", "Wykopalisko", wykopalisko, ["minecraft:desert", "#minecraft:is_badlands"], -1, "beard_thin", 26, 9, 71625357),
    ("maly_port", "Mały Port", maly_port, ["#minecraft:is_beach"], 0, "none", 26, 9, 71625358),
    ("spalona_straznica", "Spalona Strażnica", spalona_straznica, ["minecraft:soul_sand_valley", "minecraft:warped_forest", "minecraft:nether_wastes"], None, "beard_box", 30, 10, 71625359),
    ("ametystowa_grota", "Ametystowa Grota", ametystowa_grota, ["#minecraft:is_overworld"], "underground", "none", 26, 9, 71625360),
]


# ----------------------------------------------------------------------------- struktura 51

def _antena_kratownica(paint=False):
    H = 170  # wysokość masztu (około 175 kratek z iglicą)
    t = Template(17, H + 8, 17, 51)
    t.fill(0, 0, 0, 16, 0, 16, "gravel")
    t.fill(1, 1, 1, 15, 3, 15, "air")
    t.walls(0, 1, 0, 16, 2, 16, "iron_bars")
    t.fill(4, 1, 0, 4, 2, 0, "air")
    # bunkier z aparaturą
    t.room(1, 0, 11, 7, 4, 15, "smooth_stone", floor="polished_andesite", ceil="smooth_stone_slab[type=bottom]")
    t.set(4, 1, 11, "iron_door[facing=south,half=lower,hinge=left]"); t.set(4, 2, 11, "iron_door[facing=south,half=upper,hinge=left]")
    t.set(5, 2, 10, "stone_button[face=wall,facing=north]")
    for x in range(2, 7):
        t.set(x, 1, 14, "note_block"); t.set(x, 2, 14, "redstone_lamp[lit=true]")
    t.set(2, 1, 12, "comparator[facing=east]"); t.set(3, 1, 12, "repeater[facing=east]")
    t.set(6, 1, 12, "daylight_detector")
    t.set(2, 3, 13, "lever[face=wall,facing=east]")
    t.chest(6, 1, 13, "west", "antena_nadawcza"); t.barrel(2, 1, 13, "east", "antena_nadawcza")
    t.set(4, 3, 13, "lantern[hanging=true]")
    t.set(2, 2, 11, "glass_pane"); t.set(6, 2, 11, "glass_pane")
    t.fill(8, 1, 13, 9, 1, 13, "chain[axis=x]")
    # maszt kratownicowy (środek x=11, z=6), zwęża się ku górze
    cx, cz = 11, 6

    def width(y):
        return 4 if y < 45 else 3 if y < 95 else 2 if y < 140 else 1

    for y in range(1, H + 1):
        w = width(y)
        lo_x, hi_x, lo_z, hi_z = cx - w, cx + w, cz - w, cz + w
        for x, z in ((lo_x, lo_z), (hi_x, lo_z), (lo_x, hi_z), (hi_x, hi_z)):
            if paint:
                t.set(x, y, z, "red_concrete" if (y // 12) % 2 == 0 else "white_concrete")
            else:
                t.set(x, y, z, "iron_block" if y % 8 == 0 else "iron_bars")
        if y % 4 == 0:  # poprzeczki
            for i in range(-w, w + 1):
                t.set(cx + i, y, lo_z, "iron_bars"); t.set(cx + i, y, hi_z, "iron_bars")
                t.set(lo_x, y, cz + i, "iron_bars"); t.set(hi_x, y, cz + i, "iron_bars")
        if y % 20 == 10:  # czerwone światła ostrzegawcze na narożnikach
            for x, z in ((lo_x, lo_z), (hi_x, lo_z), (lo_x, hi_z), (hi_x, hi_z)):
                t.set(x, y, z, "redstone_lamp[lit=true]")
    # platformy serwisowe
    for y in (44, 94, 139):
        w = width(y)
        t.fill(cx - w - 1, y, cz - w - 1, cx + w + 1, y, cz + w + 1, "smooth_stone_slab[type=top]")
        t.walls(cx - w - 1, y + 1, cz - w - 1, cx + w + 1, y + 1, cz + w + 1, "iron_bars")
    t.chest(cx + 2, 95, cz, "west", "antena_nadawcza")
    t.chest(cx + 2, 140, cz - 1, "west", "antena_nadawcza")
    # rdzeń z drabiną na całą wysokość
    for y in range(1, H + 1):
        t.set(cx, y, cz + 1, "iron_block")
        t.set(cx, y, cz, "ladder[facing=north]")
    t.fill(cx - 1, H + 1, cz - 1, cx + 1, H + 1, cz + 1, "iron_block")
    t.set(cx, H + 1, cz, "redstone_lamp[lit=true]")
    t.set(cx, H, cz, "redstone_block")
    t.fill(cx, H + 2, cz, cx, H + 6, cz, "lightning_rod")
    t.set(cx, H + 7, cz, "end_rod[facing=up]")
    return t


def _antena_bunkier(t, x0, z0, loot="antena_nadawcza"):
    """Mały betonowy bunkier z aparaturą (7x5), drzwi od północy."""
    t.room(x0, 0, z0, x0 + 6, 4, z0 + 4, "smooth_stone", floor="polished_andesite", ceil="smooth_stone_slab[type=bottom]")
    t.set(x0 + 3, 1, z0, "iron_door[facing=south,half=lower,hinge=left]"); t.set(x0 + 3, 2, z0, "iron_door[facing=south,half=upper,hinge=left]")
    for x in range(x0 + 1, x0 + 6):
        t.set(x, 1, z0 + 3, "note_block"); t.set(x, 2, z0 + 3, "redstone_lamp[lit=true]")
    t.set(x0 + 1, 1, z0 + 1, "comparator[facing=east]"); t.set(x0 + 2, 1, z0 + 1, "repeater[facing=east]")
    t.chest(x0 + 5, 1, z0 + 2, "west", loot); t.barrel(x0 + 1, 1, z0 + 2, "east", loot)
    t.set(x0 + 3, 3, z0 + 2, "lantern[hanging=true]")
    t.set(x0 + 1, 2, z0, "glass_pane"); t.set(x0 + 5, 2, z0, "glass_pane")


def _antena_odciagi():
    """Smukły maszt z odciągami (linami) zakotwiczonymi w betonowych blokach."""
    H, R = 150, 18
    size = 2 * R + 3
    t = Template(size, H + 8, size, 52)
    c = R + 1
    t.fill(c - 3, 0, c - 3, c + 3, 0, c + 3, "gray_concrete")
    for y in range(1, H + 1):
        for x, z in ((c - 1, c - 1), (c + 1, c - 1), (c - 1, c + 1), (c + 1, c + 1)):
            t.set(x, y, z, "red_concrete" if (y // 10) % 2 == 0 else "white_concrete")
        if y % 3 == 0:
            for i in (-1, 0, 1):
                t.set(c + i, y, c - 1, "iron_bars"); t.set(c + i, y, c + 1, "iron_bars")
                t.set(c - 1, y, c + i, "iron_bars"); t.set(c + 1, y, c + i, "iron_bars")
        t.set(c, y, c, "ladder[facing=north]")
        t.set(c, y, c + 1, "white_concrete")  # podpora drabiny
        if y % 25 == 0:
            for x, z in ((c - 1, c - 1), (c + 1, c - 1), (c - 1, c + 1), (c + 1, c + 1)):
                t.set(x, y, z, "redstone_lamp[lit=true]")
    # odciągi: 4 kierunki x 3 wysokości, schodkowo z łańcuchów
    for h in (50, 100, 145):
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            ax, az = c + dx * R, c + dz * R
            t.set(ax, 0, az, "gray_concrete"); t.set(ax, 1, az, "polished_andesite")
            steps = R - 1
            for y in range(2, h + 1):  # jeden blok liny na każdą wysokość -> lina bez przerw
                f = (h - y) / (h - 2)
                x = round(c + dx * (1 + f * steps)); z = round(c + dz * (1 + f * steps))
                if t.get(x, y, z) is None:
                    t.set(x, y, z, "chain[axis=y]")
    t.set(c, H + 1, c, "redstone_lamp[lit=true]"); t.set(c, H, c, "redstone_block")
    t.fill(c, H + 2, c, c, H + 6, c, "lightning_rod"); t.set(c, H + 7, c, "end_rod[facing=up]")
    _antena_bunkier(t, c + 4, c + 4)
    return t


def _antena_telewizyjna():
    """Betonowa wieża telewizyjna z oszklonym tarasem i iglicą."""
    H = 120
    t = Template(19, H + 52, 19, 53)
    c = 9
    t.disk(c, c, 8, 0, "polished_andesite")
    t.disk(c, c, 4, 1, "light_gray_concrete"); t.disk(c, c, 3, 1, "air")
    for y in range(1, H):
        r = 3 if y < 40 else 2
        t.ring(c, c, r, y, y, "light_gray_concrete")
        t.disk(c, c, r - 1, y, "air")
        t.set(c, y, c, "ladder[facing=north]"); t.set(c, y, c + 1, "light_gray_concrete")
    t.set(c, 1, c - 3, "air"); t.set(c, 2, c - 3, "air")
    t.set(c, 1, c - 4, "air"); t.set(c, 2, c - 4, "air")
    # taras widokowy
    t.disk(c, c, 8, H, "smooth_quartz")
    for y in range(H + 1, H + 5):
        t.ring(c, c, 8, y, y, "light_blue_stained_glass_pane" if y < H + 4 else "smooth_quartz")
        t.disk(c, c, 7, y, "air")
    t.disk(c, c, 8, H + 5, "smooth_quartz_slab[type=bottom]")
    t.disk(c, c, 6, H + 5, "smooth_quartz")
    t.set(c, H + 4, c, "sea_lantern")
    t.chest(c + 3, H + 1, c, "west", "antena_nadawcza"); t.chest(c - 3, H + 1, c, "east", "antena_nadawcza")
    for x, z in ((c + 5, c + 5), (c - 5, c + 5), (c + 5, c - 5)):
        t.set(x, H + 1, z, "spruce_slab[type=bottom]")
    t.set(c, H, c, "air")
    # iglica
    for y in range(H + 6, H + 46):
        t.set(c, y, c, "iron_block" if y % 5 == 0 else "iron_bars")
        if y % 10 == 0:
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                t.set(c + dx, y, c + dz, "redstone_lamp[lit=true]")
    t.fill(c, H + 46, c, c, H + 50, c, "lightning_rod"); t.set(c, H + 51, c, "end_rod[facing=up]")
    return t


def _antena_satelitarna():
    """Stacja z wielką czaszą satelitarną i krótkim masztem."""
    t = Template(25, 46, 25, 54)
    c = 12
    t.fill(0, 0, 0, 24, 0, 24, "gravel")
    t.walls(0, 1, 0, 24, 2, 24, "iron_bars"); t.fill(12, 1, 0, 12, 2, 0, "air")
    # podstawa i czasza
    t.fill(c - 1, 1, c - 1, c + 1, 8, c + 1, "light_gray_concrete")
    for x in range(c - 10, c + 11):
        for z in range(c - 10, c + 11):
            d2 = (x - c) ** 2 + (z - c) ** 2
            if d2 <= 100:
                y = 9 + round(d2 / 18)
                t.set(x, y, z, "white_concrete")
                if d2 > 81:
                    t.set(x, y + 1, z, "smooth_quartz_slab[type=bottom]")
    for y in range(10, 17):
        t.set(c, y, c, "iron_bars")
    t.set(c, 17, c, "redstone_lamp[lit=true]")
    for dx, dz in ((6, 0), (-6, 0), (0, 6)):
        for i in range(1, 6):
            t.set(c + dx - dx * i // 6, 11 + i, c + dz - dz * i // 6, "chain[axis=y]")
    # mały maszt obok
    for y in range(1, 40):
        t.set(20, y, 20, "red_concrete" if (y // 6) % 2 == 0 else "white_concrete")
        t.set(20, y, 19, "ladder[facing=north]")
    t.set(20, 40, 20, "redstone_lamp[lit=true]"); t.fill(20, 41, 20, 20, 44, 20, "lightning_rod"); t.set(20, 45, 20, "end_rod[facing=up]")
    _antena_bunkier(t, 2, 16)
    return t


def _czasza(t, x, y, z, facing, r=2, block="light_gray_concrete"):
    """Pionowa czasza radiolinii skierowana w stronę facing (east/west/north/south) z promiennikiem."""
    dx, dz = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}[facing]
    for a in range(-r, r + 1):
        for b in range(-r, r + 1):
            if a * a + b * b <= r * r + 0.5:
                if dx:
                    t.set(x, y + b, z + a, block)
                else:
                    t.set(x + a, y + b, z, block)
    t.set(x + dx, y, z + dz, f"end_rod[facing={facing}]")


def _panele(t, cx, cz, y, dist, height=4):
    """Panele sektorowe GSM w 4 kierunkach na wysięgnikach z krat."""
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for i in range(1, dist):
            t.set(cx + dx * i, y + 1, cz + dz * i, "iron_bars")
        for h in range(height):
            t.set(cx + dx * dist, y + h, cz + dz * dist, "white_concrete")


def _odciagi(t, c, R, heights, block="chain[axis=y]"):
    for h in heights:
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            ax, az = c + dx * R, c + dz * R
            t.set(ax, 0, az, "gray_concrete"); t.set(ax, 1, az, "polished_andesite")
            for y in range(2, h + 1):
                f = (h - y) / (h - 2)
                x = round(c + dx * (1 + f * (R - 1))); z = round(c + dz * (1 + f * (R - 1)))
                if t.get(x, y, z) is None:
                    t.set(x, y, z, block)


def _szafy_nadajnika(t, x1, z1, x2, z2, y=1):
    """Rząd szaf nadajnika: bloki żelaza z lampkami i przyciskami."""
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            t.set(x, y, z, "iron_block"); t.set(x, y + 1, z, "iron_block" if (x + z) % 2 else "redstone_lamp[lit=true]")


def _antena_gsm():
    """Maszt GSM z panelami sektorowymi, czaszami radiolinii i szafami nadajników."""
    H = 95
    t = Template(17, H + 8, 17, 55)
    c = 8
    t.fill(1, 0, 1, 15, 0, 15, "gravel")
    t.walls(1, 1, 1, 15, 2, 15, "iron_bars"); t.fill(8, 1, 1, 8, 2, 1, "air")
    t.fill(c - 2, 0, c - 2, c + 2, 0, c + 2, "gray_concrete")
    for y in range(1, H + 1):
        for x, z in ((c - 1, c - 1), (c + 1, c - 1), (c - 1, c + 1), (c + 1, c + 1)):
            t.set(x, y, z, "iron_block" if y % 10 == 0 else "iron_bars")
        if y % 3 == 0:
            for i in (-1, 0, 1):
                t.set(c + i, y, c - 1, "iron_bars"); t.set(c + i, y, c + 1, "iron_bars")
                t.set(c - 1, y, c + i, "iron_bars"); t.set(c + 1, y, c + i, "iron_bars")
        t.set(c, y, c, "ladder[facing=north]"); t.set(c, y, c + 1, "iron_block")
    # platforma i panele sektorowe
    t.fill(c - 3, H - 9, c - 3, c + 3, H - 9, c + 3, "smooth_stone_slab[type=top]"); t.set(c, H - 9, c, "air")
    t.walls(c - 3, H - 8, c - 3, c + 3, H - 8, c + 3, "iron_bars")
    for y0 in (H - 7, H - 2):
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for i in (2, 3):
                t.set(c + dx * i, y0 + 1, c + dz * i, "iron_bars")
            for h in range(4):
                t.set(c + dx * 4, y0 + h, c + dz * 4, "white_concrete")
    # czasze radiolinii
    _czasza(t, c + 3, 55, c, "east"); _czasza(t, c - 3, 70, c, "west"); _czasza(t, c, 62, c - 3, "north")
    t.set(c, H + 1, c, "redstone_lamp[lit=true]"); t.fill(c, H + 2, c, c, H + 5, c, "lightning_rod"); t.set(c, H + 6, c, "end_rod[facing=up]")
    for y in (30, 60, 90):
        t.set(c - 1, y, c - 1, "redstone_lamp[lit=true]"); t.set(c + 1, y, c + 1, "redstone_lamp[lit=true]")
    # szafy nadajników i kable
    _szafy_nadajnika(t, 3, 12, 6, 13)
    t.fill(7, 1, 12, c - 1, 1, 12, "chain[axis=x]")
    t.chest(3, 1, 10, "east", "antena_nadawcza"); t.barrel(12, 1, 12, "up", "antena_nadawcza")
    t.chest(c + 2, H - 8, c, "west", "antena_nadawcza")
    return t


def _antena_fm():
    """Nadajnik FM: wysoki maszt z odciągami, rzędy dipoli i budynek nadajnika."""
    H, R = 150, 16
    size = 2 * R + 3
    t = Template(size, H + 8, size, 56)
    c = R + 1
    t.fill(c - 2, 0, c - 2, c + 2, 0, c + 2, "gray_concrete")
    for y in range(1, H + 1):
        t.set(c, y, c, "red_concrete" if (y // 10) % 2 == 0 else "white_concrete")
        t.set(c, y, c - 1, "ladder[facing=north]")
        if y >= 105 and y % 4 == 1:  # dipole w czterech kierunkach
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (dx, dz) == (0, -1):
                    continue
                t.set(c + dx, y, c + dz, "iron_bars"); t.set(c + 2 * dx, y, c + 2 * dz, "iron_bars")
                t.set(c + 3 * dx, y, c + 3 * dz, "end_rod[facing=" + {(1, 0): "east", (-1, 0): "west", (0, 1): "south"}[(dx, dz)] + "]")
        if y % 30 == 0:
            for dx, dz in ((1, 0), (-1, 0), (0, 1)):
                t.set(c + dx, y, c + dz, "redstone_lamp[lit=true]")
    _odciagi(t, c, R, (45, 95, 140))
    t.set(c, H + 1, c, "redstone_lamp[lit=true]"); t.fill(c, H + 2, c, c, H + 6, c, "lightning_rod"); t.set(c, H + 7, c, "end_rod[facing=up]")
    # budynek nadajnika
    bx, bz = c + 3, c + 4
    t.room(bx, 0, bz, bx + 9, 5, bz + 6, "bricks", floor="polished_andesite", ceil="smooth_stone_slab[type=bottom]")
    t.set(bx, 1, bz + 3, "iron_door[facing=east,half=lower,hinge=left]"); t.set(bx, 2, bz + 3, "iron_door[facing=east,half=upper,hinge=left]")
    _szafy_nadajnika(t, bx + 2, bz + 5, bx + 8, bz + 5)
    t.set(bx + 5, 1, bz + 2, "lectern[facing=south]"); t.set(bx + 7, 1, bz + 1, "note_block")
    t.chest(bx + 8, 1, bz + 1, "west", "antena_nadawcza"); t.barrel(bx + 2, 1, bz + 1, "up", "antena_nadawcza")
    t.set(bx + 4, 4, bz + 3, "lantern[hanging=true]")
    for x in (bx + 3, bx + 6):
        t.set(x, 2, bz, "glass_pane"); t.set(x, 2, bz + 6, "glass_pane")
    t.set(bx + 8, 6, bz + 2, "lightning_rod")
    t.fill(c + 1, 1, c, c + 1, 1, bz - 1, "chain[axis=z]")  # kabel do masztu
    t.fill(c + 1, 1, bz - 1, bx - 1, 1, bz - 1, "chain[axis=x]")
    return t


def _antena_radiolinia():
    """Betonowa wieża radiolinii z czaszami na kilku wysokościach i panelami na szczycie."""
    H = 110
    t = Template(19, H + 12, 19, 57)
    c = 9
    t.fill(2, 0, 2, 16, 0, 16, "polished_andesite")
    t.room(c - 2, 0, c - 2, c + 2, H, c + 2, "light_gray_concrete", floor="light_gray_concrete")
    for y in range(1, H):
        t.set(c, y, c - 1, "ladder[facing=south]")
    t.set(c, 1, c + 2, "air"); t.set(c, 2, c + 2, "air")
    for y in range(10, H, 10):
        t.walls(c - 2, y, c - 2, c + 2, y, c + 2, "gray_concrete")
    # czasze
    for y, side in ((40, "east"), (55, "north"), (70, "west"), (85, "south"), (95, "east")):
        dx, dz = {"east": (1, 0), "west": (-1, 0), "south": (0, 1), "north": (0, -1)}[side]
        _czasza(t, c + dx * 4, y, c + dz * 4, side, r=2, block="white_concrete")
        t.set(c + dx * 3, y, c + dz * 3, "iron_block")
    # szczyt: taras z panelami
    t.fill(c - 4, H, c - 4, c + 4, H, c + 4, "smooth_stone"); t.set(c, H, c - 1, "air")
    t.walls(c - 4, H + 1, c - 4, c + 4, H + 1, c + 4, "iron_bars")
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for h in range(4):
            t.set(c + dx * 3, H + 2 + h, c + dz * 3, "white_concrete")
    t.fill(c, H + 1, c, c, H + 8, c, "iron_bars"); t.set(c, H + 9, c, "redstone_lamp[lit=true]"); t.set(c, H + 10, c, "lightning_rod")
    t.chest(c + 2, H + 1, c + 2, "west", "antena_nadawcza")
    # kontener nadajnika obok
    t.room(12, 0, 2, 17, 4, 6, "white_terracotta", floor="smooth_stone", ceil="smooth_stone_slab[type=bottom]")
    t.set(14, 1, 6, "iron_door[facing=north,half=lower,hinge=left]"); t.set(14, 2, 6, "iron_door[facing=north,half=upper,hinge=left]")
    _szafy_nadajnika(t, 13, 3, 16, 3)
    t.chest(13, 1, 5, "east", "antena_nadawcza")
    t.fill(11, 1, 4, c + 3, 1, 4, "chain[axis=x]")
    return t


# --- serwery i kable -------------------------------------------------------

def _szafy(t, x1, x2, z, y, facing, h=3):
    """Rząd szaf serwerowych wzdłuż osi x (front w stronę facing): obserwatory i dozowniki z diodami."""
    for x in range(x1, x2 + 1):
        for i in range(h):
            if i == 1 and x % 3 == 0:
                state = "redstone_lamp[lit=true]"
            elif i % 2 == 0:
                state = f"observer[facing={facing},powered=false]"
            else:
                state = f"dropper[facing={facing},triggered=false]"
            t.set(x, y + i, z, state)
        t.set(x, y + h, z, "iron_trapdoor[facing=north,half=bottom,open=false]")


def _kabel(t, punkty):
    """Kabel (łańcuchy) po łamanej z punktów (x, y, z); odcinki równoległe do osi."""
    for (x1, y1, z1), (x2, y2, z2) in zip(punkty, punkty[1:]):
        axis = "x" if x1 != x2 else "y" if y1 != y2 else "z"
        n = max(abs(x2 - x1), abs(y2 - y1), abs(z2 - z1))
        for i in range(n + 1):
            x = x1 + (x2 - x1) * i // max(n, 1)
            y = y1 + (y2 - y1) * i // max(n, 1)
            z = z1 + (z2 - z1) * i // max(n, 1)
            if t.get(x, y, z) in (None, "air"):
                t.set(x, y, z, f"chain[axis={axis}]")


def _serwerownia(t, x1, z1, x2, z2, y=0, wall="white_concrete", h=6, loot="antena_nadawcza"):
    """Serwerownia: rzędy szaf plecami do siebie, korytarze kablowe pod sufitem, drzwi w ścianie północnej."""
    t.room(x1, y, z1, x2, y + h, z2, wall, floor="gray_concrete", ceil="smooth_stone")
    z = z1 + 2
    while z + 1 <= z2 - 2:
        _szafy(t, x1 + 2, x2 - 2, z, y + 1, "north", h=min(3, h - 3))
        _szafy(t, x1 + 2, x2 - 2, z + 1, y + 1, "south", h=min(3, h - 3))
        z += 4
    # korytarze kablowe nad przejściami i oświetlenie
    for zz in range(z1 + 1, z2):
        if t.get(x1 + 2, y + 1, zz) in (None, "air"):
            _kabel(t, [(x1 + 1, y + h - 1, zz), (x2 - 1, y + h - 1, zz)])
    for x in range(x1 + 2, x2 - 1, 4):
        for zz in range(z1 + 1, z2, 4):
            t.set(x, y + h, zz, "sea_lantern")
    dx = (x1 + x2) // 2
    t.set(dx, y + 1, z1, "iron_door[facing=south,half=lower,hinge=left]")
    t.set(dx, y + 2, z1, "iron_door[facing=south,half=upper,hinge=left]")
    t.set(dx + 1, y + 2, z1 - 1, "stone_button[face=wall,facing=north]")
    t.chest(x1 + 1, y + 1, z2 - 1, "east", loot)
    t.barrel(x2 - 1, y + 1, z2 - 1, "west", loot)


def _maszt_krata(t, cx, cz, y1, y2, paint=False):
    """Kratownica 3x3 z drabiną w środku, światłami ostrzegawczymi i iglicą."""
    for y in range(y1, y2 + 1):
        for x, z in ((cx - 1, cz - 1), (cx + 1, cz - 1), (cx - 1, cz + 1), (cx + 1, cz + 1)):
            if paint:
                t.set(x, y, z, "red_concrete" if (y // 8) % 2 == 0 else "white_concrete")
            else:
                t.set(x, y, z, "iron_block" if y % 10 == 0 else "iron_bars")
        if y % 3 == 0:
            for i in (-1, 0, 1):
                t.set(cx + i, y, cz - 1, "iron_bars"); t.set(cx + i, y, cz + 1, "iron_bars")
                t.set(cx - 1, y, cz + i, "iron_bars"); t.set(cx + 1, y, cz + i, "iron_bars")
        t.set(cx, y, cz, "ladder[facing=north]"); t.set(cx, y, cz + 1, "iron_block")
        if (y - y1) % 25 == 12:
            t.set(cx - 1, y, cz - 1, "redstone_lamp[lit=true]"); t.set(cx + 1, y, cz + 1, "redstone_lamp[lit=true]")
    t.set(cx, y2 + 1, cz, "redstone_lamp[lit=true]")
    t.fill(cx, y2 + 2, cz, cx, y2 + 5, cz, "lightning_rod")
    t.set(cx, y2 + 6, cz, "end_rod[facing=up]")


def _antena_centrum_danych():
    """Centrum danych: hala serwerów, agregaty na dachu, czasze i maszt połączony kablem."""
    t = Template(33, 80, 27, 58)
    t.fill(0, 0, 0, 32, 0, 26, "gravel")
    t.walls(0, 1, 0, 32, 2, 26, "iron_bars"); t.fill(14, 1, 0, 15, 2, 0, "air")
    t.fill(13, 0, 0, 16, 0, 2, "gray_concrete")  # wjazd
    _serwerownia(t, 3, 3, 25, 17, wall="white_concrete", h=6)
    for x in range(3, 26, 4):  # pionowe pasy na elewacji
        t.fill(x, 1, 3, x, 5, 3, "light_gray_concrete"); t.fill(x, 1, 17, x, 5, 17, "light_gray_concrete")
    t.set(14, 1, 3, "iron_door[facing=south,half=lower,hinge=left]"); t.set(14, 2, 3, "iron_door[facing=south,half=upper,hinge=left]")
    # dach: attyka, agregaty chłodzące, czasze
    t.walls(3, 7, 3, 25, 7, 17, "light_gray_concrete")
    for x in range(5, 22, 4):
        t.fill(x, 7, 13, x + 2, 8, 15, "iron_block")
        t.fill(x, 9, 13, x + 2, 9, 15, "iron_trapdoor[facing=north,half=bottom,open=false]")
    for x, side in ((7, "north"), (12, "north"), (19, "north")):
        t.fill(x, 7, 6, x, 9, 6, "iron_bars")
        _czasza(t, x, 11, 5, side, r=2, block="white_concrete")
    _kabel(t, [(8, 8, 8), (24, 8, 8)])
    # maszt obok hali
    _maszt_krata(t, 29, 10, 1, 68, paint=True)
    for y0 in (60, 64):
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for h in range(3):
                t.set(29 + dx * 2, y0 + h, 10 + dz * 2, "white_concrete")
    _czasza(t, 31, 45, 10, "east"); _czasza(t, 29, 52, 8, "north")
    # kabel z serwerowni na maszt
    _kabel(t, [(24, 8, 8), (24, 8, 10), (27, 8, 10), (27, 66, 10)])
    # agregat prądotwórczy w kontenerze i kabel do hali
    t.room(27, 0, 18, 32, 4, 23, "green_terracotta", floor="smooth_stone", ceil="green_terracotta")
    t.set(27, 1, 20, "air"); t.set(27, 2, 20, "air")
    t.set(30, 1, 21, "blast_furnace[facing=west,lit=true]"); t.set(31, 1, 21, "iron_block"); t.set(31, 2, 21, "iron_block")
    t.chest(30, 1, 19, "west", "antena_nadawcza")
    _kabel(t, [(28, 1, 22), (26, 1, 22), (26, 1, 15)])
    return t


def _antena_maszt_serwerownia():
    """Wysoka kratownica z drabinką kablową i dwiema serwerowniami w kontenerach."""
    H = 140
    t = Template(25, H + 8, 25, 59)
    c = 12
    t.fill(0, 0, 0, 24, 0, 24, "gravel")
    t.walls(0, 1, 0, 24, 2, 24, "iron_bars"); t.fill(c, 1, 0, c, 2, 0, "air")
    t.fill(c - 2, 0, c - 2, c + 2, 0, c + 2, "gray_concrete")
    _maszt_krata(t, c, c, 1, H)
    for y in (45, 90):  # platformy serwisowe
        t.fill(c - 3, y, c - 3, c + 3, y, c + 3, "smooth_stone_slab[type=top]"); t.set(c, y, c, "air")
        t.walls(c - 3, y + 1, c - 3, c + 3, y + 1, c + 3, "iron_bars")
    t.chest(c + 2, 46, c, "west", "antena_nadawcza")
    # panele sektorowe na szczycie i czasze radiolinii
    for y0 in (H - 8, H - 3):
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for i in (2, 3):
                t.set(c + dx * i, y0 + 1, c + dz * i, "iron_bars")
            for h in range(4):
                t.set(c + dx * 4, y0 + h, c + dz * 4, "white_concrete")
    _czasza(t, c + 3, 60, c, "east"); _czasza(t, c - 3, 75, c + 1, "west"); _czasza(t, c, 105, c - 3, "north")
    # drabinka kablowa: kable z serwerowni po maszcie do anten
    _kabel(t, [(c - 2, 7, c), (c - 2, H - 4, c)])
    _kabel(t, [(c + 2, 7, c - 2), (c + 2, H - 9, c - 2)])
    for y in range(8, H - 4, 6):
        t.set(c - 2, y, c - 1, "iron_bars")  # uchwyty
    # dwie serwerownie w kontenerach i mostki kablowe nad ziemią
    _serwerownia(t, 1, 16, 10, 23, wall="light_gray_concrete", h=6)
    _serwerownia(t, 14, 16, 23, 23, wall="white_terracotta", h=6)
    _kabel(t, [(5, 7, 16), (5, 7, c), (c - 2, 7, c)])
    _kabel(t, [(18, 7, 16), (18, 7, c - 2), (c + 2, 7, c - 2)])
    for x in (5, 18):
        t.fill(x, 1, 13, x, 6, 13, "iron_bars")  # słupki pod mostkami
    return t


def _kontener(t, x1, y, z1, color):
    """Kontener 9x4 z szafami serwerowymi, otwarty z jednego końca."""
    t.room(x1, y, z1, x1 + 8, y + 4, z1 + 3, f"{color}_terracotta", floor=f"{color}_terracotta", ceil=f"{color}_terracotta")
    _szafy(t, x1 + 2, x1 + 7, z1 + 2, y + 1, "north", h=2)
    t.set(x1, y + 1, z1 + 1, "air"); t.set(x1, y + 2, z1 + 1, "air")
    t.set(x1, y + 1, z1 + 2, "air"); t.set(x1, y + 2, z1 + 2, "air")
    t.set(x1 + 4, y + 3, z1 + 1, "lantern[hanging=true]")


def _antena_kontenery():
    """Farma serwerów z kontenerów ułożonych w stosy wokół wysokiego masztu."""
    H = 100
    t = Template(23, H + 8, 23, 60)
    c = 11
    t.fill(0, 0, 0, 22, 0, 22, "gravel")
    kolory = ["blue", "orange", "red", "cyan", "lime", "white", "light_gray", "brown"]
    stosy = [((2, 0, 1), 0), ((12, 0, 1), 1), ((2, 0, 6), 2), ((12, 0, 6), 3), ((2, 0, 13), 4), ((12, 0, 13), 5),
             ((2, 0, 18), 6), ((12, 0, 18), 7),
             ((2, 4, 1), 3), ((12, 4, 6), 0), ((2, 4, 13), 1), ((12, 4, 18), 2),
             ((2, 8, 1), 5), ((12, 8, 6), 6)]
    for (x, y, z), k in stosy:
        _kontener(t, x, y, z, kolory[k])
    t.chest(3, 1, 2, "east", "antena_nadawcza"); t.chest(13, 5, 7, "east", "antena_nadawcza")
    t.barrel(3, 9, 2, "east", "antena_nadawcza")
    for y in range(1, 13):  # drabina na najwyższy stos
        t.set(1, y, 4, "ladder[facing=west]")
    # maszt rurowy w przejściu między kontenerami
    t.fill(c - 1, 0, c - 1, c + 1, 0, c + 1, "gray_concrete")
    for y in range(1, H + 1):
        t.set(c, y, c, "red_concrete" if (y // 10) % 2 == 0 else "white_concrete")
        t.set(c, y, c - 1, "ladder[facing=north]")
        if y >= 70 and y % 4 == 2:
            for dx, dz, f in ((1, 0, "east"), (-1, 0, "west"), (0, 1, "south")):
                t.set(c + dx, y, c + dz, "iron_bars"); t.set(c + 2 * dx, y, c + 2 * dz, f"end_rod[facing={f}]")
        if y % 25 == 0:
            t.set(c + 1, y, c, "redstone_lamp[lit=true]"); t.set(c - 1, y, c, "redstone_lamp[lit=true]")
    t.set(c, H + 1, c, "redstone_lamp[lit=true]"); t.fill(c, H + 2, c, c, H + 5, c, "lightning_rod")
    t.set(c, H + 6, c, "end_rod[facing=up]")
    _czasza(t, c + 2, 55, c, "east"); _czasza(t, c - 2, 62, c, "west")
    # kable z masztu do każdego stosu kontenerów
    # (x, z, wysokość dachu stosu)
    for x2, z2, dach in ((6, 3, 12), (16, 8, 12), (6, 15, 8), (16, 20, 8), (6, 8, 4), (16, 15, 4)):
        _kabel(t, [(c, 14, c + 1), (c, 14, z2), (x2, 14, z2), (x2, dach + 1, z2)])
    return t


def _antena_biurowiec():
    """Pięciopiętrowy biurowiec z serwerownią na ostatnim piętrze i dwoma masztami na dachu."""
    t = Template(21, 112, 21, 61)
    t.fill(0, 0, 0, 20, 0, 20, "polished_andesite")
    x1, z1, x2, z2 = 3, 3, 17, 17
    F = 5
    t.room(x1, 0, z1, x2, F * 5, z2, "light_gray_concrete", floor="smooth_stone")
    for f in range(F):
        y = f * 5
        t.fill(x1 + 1, y, z1 + 1, x2 - 1, y, z2 - 1, "smooth_stone")
        for w in range(x1 + 1, x2):  # okna
            if w % 3 != 0:
                for yy in (y + 2, y + 3):
                    t.set(w, yy, z1, "light_blue_stained_glass_pane"); t.set(w, yy, z2, "light_blue_stained_glass_pane")
                    t.set(x1, yy, w, "light_blue_stained_glass_pane"); t.set(x2, yy, w, "light_blue_stained_glass_pane")
        t.set(x1 + 1, y, z1 + 1, "air")  # otwór na drabinę
        t.set((x1 + x2) // 2, y + 4, (z1 + z2) // 2, "sea_lantern")
    for y in range(1, F * 5 + 1):
        t.set(x1 + 1, y, z1 + 1, "ladder[facing=south]")
    t.fill(x1, F * 5, z1, x2, F * 5, z2, "smooth_stone"); t.set(x1 + 1, F * 5, z1 + 1, "air")
    # parter: wejście, recepcja
    t.set(10, 1, z1, "iron_door[facing=south,half=lower,hinge=left]"); t.set(10, 2, z1, "iron_door[facing=south,half=upper,hinge=left]")
    t.set(9, 1, z1, "air"); t.set(9, 2, z1, "air")
    t.fill(7, 1, 8, 13, 1, 8, "quartz_slab[type=top]")
    t.chest(8, 1, 9, "south", "antena_nadawcza")
    # biura na piętrach 1–3
    for f in range(1, 4):
        y = f * 5
        for x in range(6, 16, 4):
            t.set(x, y + 1, 7, "spruce_slab[type=top]"); t.set(x, y + 1, 13, "spruce_slab[type=top]")
    # serwerownia na ostatnim piętrze
    y = (F - 1) * 5
    for z in (7, 11):
        _szafy(t, 6, 14, z, y + 1, "north", h=3)
        _szafy(t, 6, 14, z + 1, y + 1, "south", h=3)
    t.barrel(15, y + 1, 15, "west", "antena_nadawcza")
    # dach: attyka, klimatyzatory, maszty, czasze
    R = F * 5
    t.walls(x1, R + 1, z1, x2, R + 1, z2, "light_gray_concrete")
    t.fill(13, R + 1, 4, 16, R + 2, 6, "iron_block"); t.fill(13, R + 3, 4, 16, R + 3, 6, "iron_trapdoor[facing=north,half=bottom,open=false]")
    _maszt_krata(t, 7, 7, R + 1, R + 75)
    _maszt_krata(t, 13, 13, R + 1, R + 55, paint=True)
    for y0 in (R + 68, R + 48):
        cx = 7 if y0 == R + 68 else 13
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for h in range(3):
                t.set(cx + dx * 2, y0 + h, cx + dz * 2, "white_concrete")
    _czasza(t, 9, R + 35, 7, "east"); _czasza(t, 15, R + 30, 13, "east")
    # kable: z serwerowni przez dach do masztów i po elewacji do ziemi
    _kabel(t, [(16, R - 1, 10), (16, R + 2, 10), (9, R + 2, 10), (9, R + 2, 9)])
    _kabel(t, [(16, R + 2, 10), (16, R + 2, 13), (15, R + 2, 13)])
    _kabel(t, [(18, R + 1, 10), (18, 1, 10), (20, 1, 10)])
    return t


# --- losowe skrzynki: znaczniki zamieniane przez procesor w skrzynki (35%) albo w powietrze
ZNACZNIK = "petrified_oak_slab[type=bottom,waterlogged=false]"
SZANSA_SKRZYNKI = 0.35


def _losowe_skrzynki(t, n=14, seed=0):
    """Wstawia n znaczników w losowych miejscach na podłogach, dachach i platformach (min. 4 kratki od siebie)."""
    rng = random.Random(seed)
    kandydaci = []
    for (x, y, z), (state, nbt) in t.blocks.items():
        if nbt is not None or not _is_full(_name(state)):
            continue
        if t.get(x, y + 1, z) not in (None, "air") or t.get(x, y + 2, z) not in (None, "air"):
            continue
        # podłoga, nie pojedynczy słupek: co najmniej 3 pełne bloki obok na tym samym poziomie
        obok = sum(_is_full(_name(t.get(x + dx, y, z + dz))) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if obok < 3:
            continue
        # nie zastawiaj drzwi, drabin ani innych skrzyń
        sasiedzi = [_name(t.get(x + dx, y + 1, z + dz)) or "" for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        if any(k in n_ for n_ in sasiedzi for k in ("door", "ladder", "chest", "barrel")):
            continue
        kandydaci.append((x, y + 1, z))
    kandydaci.sort()
    rng.shuffle(kandydaci)
    wybrane = []
    for c in kandydaci:
        if all(abs(c[0] - w[0]) + abs(c[1] - w[1]) + abs(c[2] - w[2]) >= 4 for w in wybrane):
            wybrane.append(c)
            if len(wybrane) >= n:
                break
    for x, y, z in wybrane:
        t.set(x, y, z, ZNACZNIK)
    return len(wybrane)


def antena_nadawcza():
    warianty = _antena_warianty()
    for i, (nazwa, t) in enumerate(sorted(warianty.items())):
        _losowe_skrzynki(t, seed=71625361 + i)
    return warianty


def _antena_warianty():
    return {
        "centrum_danych": _antena_centrum_danych(),
        "maszt_serwerownia": _antena_maszt_serwerownia(),
        "kontenery": _antena_kontenery(),
        "biurowiec": _antena_biurowiec(),
        "kratownica": _antena_kratownica(),
        "kratownica_malowana": _antena_kratownica(paint=True),
        "odciagi": _antena_odciagi(),
        "telewizyjna": _antena_telewizyjna(),
        "satelitarna": _antena_satelitarna(),
        "gsm": _antena_gsm(),
        "nadajnik_fm": _antena_fm(),
        "radiolinia": _antena_radiolinia(),
    }


NEW_ANTENA = [("antena_nadawcza", "Anteny", antena_nadawcza,
               ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:savanna", "minecraft:desert",
                "minecraft:forest", "minecraft:birch_forest", "minecraft:taiga", "minecraft:snowy_plains", "minecraft:flower_forest"],
               -1, "beard_thin", 16, 6, 71625361)]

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

# mnożnik ilości łupów (0.48 – kolejne obniżki łupów względem 1.3.0)
DROP = 0.48


def scaled(rng):
    lo = max(1, round(rng[0] * DROP))
    hi = max(lo, round(rng[1] * DROP))
    return lo, hi


def scaled_rolls(lo, hi):
    lo, hi = scaled((lo, hi))
    return lo if lo == hi else uniform(lo, hi)


def entry(name, weight=1, count=(1, 1), enchant=None, extra=None, quality=0):
    """enchant: (min, max) poziomów zaklęcia albo None."""
    e = {"type": "minecraft:item", "name": "minecraft:" + name, "weight": weight}
    if quality:
        e["quality"] = quality
    fns = []
    count = scaled(count)
    if count != (1, 1):
        fns.append({"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": count[0], "max": count[1]}})
    if enchant:
        if enchant is True:
            enchant = (20, 30)
        fns.append({"function": "minecraft:enchant_with_levels", "levels": {"type": "minecraft:uniform", "min": enchant[0], "max": enchant[1]}})
    if extra:
        fns.extend(extra)
    if fns:
        e["functions"] = fns
    return e


def potion(pid, weight):
    return entry("potion", weight, extra=[{"function": "minecraft:set_potion", "id": "minecraft:" + pid}])


def splash(pid, weight):
    return entry("splash_potion", weight, extra=[{"function": "minecraft:set_potion", "id": "minecraft:" + pid}])


def ench_book(weight, lv=(25, 39)):
    return entry("book", weight, enchant=lv)


# --- podstawowe zapasy (każda skrzynia)
COMMON = [
    entry("bread", 10, (3, 8)), entry("cooked_beef", 8, (3, 7)), entry("golden_carrot", 5, (3, 8)),
    entry("iron_ingot", 10, (3, 8)), entry("gold_ingot", 7, (2, 6)), entry("coal", 8, (6, 16)),
    entry("arrow", 7, (8, 24)), entry("torch", 6, (8, 16)), entry("experience_bottle", 6, (3, 8)),
    entry("emerald", 6, (2, 6)), entry("lapis_lazuli", 5, (4, 12)), entry("redstone", 5, (4, 12)),
    entry("string", 4, (3, 8)), entry("leather", 4, (2, 6)), entry("bone", 3, (3, 8)),
]

# --- cenne przedmioty (dodatkowa pula; szansa zależy od poziomu struktury)
VALUABLE = [
    entry("diamond", 20, (2, 5)), entry("golden_apple", 14, (1, 3)), ench_book(14),
    entry("diamond_sword", 6, enchant=(25, 39)), entry("diamond_pickaxe", 6, enchant=(25, 39)),
    entry("diamond_chestplate", 5, enchant=(25, 39)), entry("diamond_helmet", 5, enchant=(25, 39)),
    entry("diamond_leggings", 5, enchant=(25, 39)), entry("diamond_boots", 5, enchant=(25, 39)),
    entry("diamond_axe", 5, enchant=(25, 39)), entry("bow", 6, enchant=(25, 39)), entry("crossbow", 5, enchant=(25, 39)),
    entry("emerald_block", 6, (1, 3)), entry("diamond_block", 3), entry("gold_block", 8, (1, 3)),
    entry("ender_pearl", 8, (2, 6)), entry("name_tag", 5), entry("saddle", 5),
    entry("diamond_horse_armor", 3), entry("netherite_scrap", 4, (1, 2)),
    entry("music_disc_pigstep", 1), entry("music_disc_otherside", 1),
    entry("silence_armor_trim_smithing_template", 1), entry("netherite_upgrade_smithing_template", 3),
]

# --- skromne cenne przedmioty dla małych struktur (bez diamentowego sprzętu, netherytu itp.)
VALUABLE_LOW = [
    entry("diamond", 6, (1, 2)), entry("golden_apple", 10, (1, 2)), ench_book(10, (5, 15)),
    entry("iron_sword", 8, enchant=(5, 15)), entry("iron_pickaxe", 8, enchant=(5, 15)), entry("iron_chestplate", 6, enchant=(5, 15)),
    entry("iron_helmet", 6, enchant=(5, 15)), entry("bow", 8, enchant=(5, 15)), entry("crossbow", 5, enchant=(5, 15)),
    entry("gold_ingot", 10, (2, 5)), entry("emerald", 10, (2, 5)), entry("ender_pearl", 5, (1, 2)),
    entry("name_tag", 4), entry("saddle", 5), entry("iron_horse_armor", 4), entry("experience_bottle", 8, (3, 8)),
]

# przedmioty zbyt mocne dla małych (1) i średnich (2) struktur – usuwane z ich tematycznych list
STRONG_TIER1 = ("totem_of_undying", "enchanted_golden_apple", "netherite", "elytra", "trident", "mace", "heavy_core",
                "beacon", "nether_star", "diamond_block", "diamond_sword", "diamond_pickaxe", "diamond_axe",
                "diamond_shovel", "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots",
                "diamond_horse_armor", "heart_of_the_sea", "ancient_debris", "conduit", "budding_amethyst",
                "smithing_template", "emerald_block", "gold_block", "iron_block", "raw_iron_block", "raw_gold_block",
                "shulker_shell", "sniffer_egg", "echo_shard", "music_disc_pigstep", "music_disc_otherside")
STRONG_TIER2 = ("totem_of_undying", "enchanted_golden_apple", "netherite_ingot", "netherite_sword", "netherite_pickaxe",
                "netherite_chestplate", "elytra", "mace", "heavy_core", "beacon", "nether_star", "diamond_block",
                "conduit", "budding_amethyst")
MAX_ENCHANT = {1: 15, 2: 30, 3: 39}


def tier_entries(entries, tier):
    """Dopasowuje listę łupów do poziomu struktury: usuwa zbyt mocne przedmioty i obcina poziom zaklęć."""
    banned = STRONG_TIER1 if tier == 1 else STRONG_TIER2 if tier == 2 else ()
    out = []
    for e in entries:
        name = e["name"].split(":")[1]
        if any(b in name for b in banned):
            continue
        e = json.loads(json.dumps(e))
        for f in e.get("functions", []):
            if f["function"] == "minecraft:enchant_with_levels":
                top = MAX_ENCHANT[tier]
                f["levels"]["max"] = min(f["levels"]["max"], top)
                f["levels"]["min"] = min(f["levels"]["min"], max(1, top - 10))
        out.append(e)
    return out


# --- legendarne (tylko struktury z bossami)
LEGENDARY = [
    entry("enchanted_golden_apple", 10, (1, 2)), entry("netherite_ingot", 8, (1, 2)), entry("totem_of_undying", 8),
    entry("elytra", 2), entry("trident", 3, enchant=(30, 39)), entry("mace", 2), entry("heavy_core", 2),
    entry("netherite_sword", 4, enchant=(30, 39)), entry("netherite_pickaxe", 4, enchant=(30, 39)),
    entry("netherite_chestplate", 3, enchant=(30, 39)), entry("beacon", 2), entry("nether_star", 3),
    entry("shulker_shell", 6, (2, 4)), entry("diamond_block", 6, (2, 4)), ench_book(10, (35, 39)),
]

LOOT = {
    "wieza_maga": [entry("book", 8, (2, 5)), ench_book(10), entry("lapis_lazuli", 8, (8, 20)), entry("experience_bottle", 8, (6, 16)),
                   entry("amethyst_shard", 5, (4, 10)), entry("ender_pearl", 5, (2, 4)), entry("bookshelf", 4, (2, 6)),
                   potion("strong_regeneration", 4), potion("long_night_vision", 4), potion("strong_healing", 4), entry("enchanting_table", 1)],
    "opuszczona_chata": [entry("apple", 6, (3, 6)), entry("iron_axe", 4, enchant=(10, 25)), entry("leather_chestplate", 3, enchant=(15, 25)),
                         entry("pumpkin_pie", 5, (2, 5)), entry("oak_sapling", 4, (2, 5)), entry("iron_pickaxe", 3, enchant=(15, 30)), entry("cake", 2)],
    "ruiny_swiatyni": [entry("gold_ingot", 10, (4, 10)), entry("gold_block", 4, (1, 3)), entry("emerald", 6, (4, 10)), entry("diamond", 6, (2, 4)),
                       entry("golden_apple", 4, (1, 2)), entry("golden_horse_armor", 3), entry("tnt", 4, (2, 5)), ench_book(4),
                       entry("dune_armor_trim_smithing_template", 2)],
    "obozowisko_bandytow": [entry("crossbow", 6, enchant=(20, 30)), entry("emerald", 8, (4, 12)), entry("iron_ingot", 8, (4, 10)), entry("saddle", 4),
                            entry("iron_sword", 5, enchant=(15, 30)), entry("iron_chestplate", 4, enchant=(15, 30)), entry("goat_horn", 2),
                            entry("ominous_bottle", 2), entry("sentry_armor_trim_smithing_template", 2)],
    "stara_latarnia": [entry("cooked_cod", 8, (4, 10)), entry("prismarine_crystals", 5, (3, 8)), entry("nautilus_shell", 4, (1, 3)),
                       entry("fishing_rod", 5, enchant=(25, 35)), entry("spyglass", 4), entry("heart_of_the_sea", 1), entry("trident", 1, enchant=(20, 30)),
                       potion("long_water_breathing", 5), entry("turtle_helmet", 2), entry("coast_armor_trim_smithing_template", 2)],
    "lesna_kapliczka": [entry("golden_carrot", 6, (4, 10)), entry("honey_bottle", 5, (2, 5)), entry("emerald", 5, (3, 8)),
                        entry("golden_apple", 4, (1, 2)), potion("long_regeneration", 4), ench_book(5), entry("totem_of_undying", 1)],
    "kopalnia_krasnoludow": [entry("raw_iron_block", 5, (1, 3)), entry("raw_gold_block", 4, (1, 2)), entry("diamond", 8, (2, 6)),
                             entry("iron_pickaxe", 5, enchant=(25, 35)), entry("diamond_pickaxe", 3, enchant=(25, 39)), entry("tnt", 5, (3, 8)),
                             entry("emerald", 5, (4, 10)), entry("anvil", 2), entry("rail", 5, (8, 24)), entry("powered_rail", 3, (4, 8))],
    "chatka_wiedzmy": [potion("strong_healing", 6), potion("long_fire_resistance", 6), potion("strong_strength", 5), potion("long_swiftness", 5),
                       splash("strong_harming", 3), entry("glowstone_dust", 5, (4, 12)), entry("nether_wart", 5, (4, 10)),
                       entry("blaze_powder", 4, (2, 6)), entry("ghast_tear", 3, (1, 2)), entry("golden_apple", 3)],
    "piramida_schodkowa": [entry("emerald", 8, (4, 12)), entry("diamond", 6, (2, 5)), entry("gold_block", 5, (1, 3)), ench_book(6),
                           entry("diamond_horse_armor", 3), entry("golden_apple", 4, (1, 2)), entry("enchanted_golden_apple", 1),
                           entry("wild_armor_trim_smithing_template", 2), entry("crossbow", 3, enchant=(25, 35))],
    "lodowa_iglica": [entry("diamond", 6, (2, 5)), entry("blue_ice", 5, (4, 12)), entry("diamond_boots", 3, enchant=(25, 39)),
                      entry("powder_snow_bucket", 3), entry("golden_apple", 4, (1, 2)), entry("bow", 4, enchant=(25, 35)),
                      entry("snout_armor_trim_smithing_template", 1), potion("long_fire_resistance", 3)],
    "arena_czempiona": [entry("diamond_sword", 8, enchant=(30, 39)), entry("diamond_chestplate", 6, enchant=(30, 39)), entry("shield", 5),
                        entry("golden_apple", 8, (2, 4)), entry("diamond", 8, (4, 8)), entry("totem_of_undying", 4), entry("netherite_ingot", 2),
                        potion("strong_strength", 5), entry("enchanted_golden_apple", 2)],
    "palac_krolowej_lodu": [entry("diamond", 8, (4, 8)), entry("diamond_block", 3, (1, 2)), entry("bow", 6, enchant=(30, 39)),
                            entry("diamond_chestplate", 5, enchant=(30, 39)), entry("golden_apple", 8, (2, 4)), entry("trident", 3, enchant=(30, 39)),
                            entry("heart_of_the_sea", 3), entry("enchanted_golden_apple", 2), entry("totem_of_undying", 3)],
    "cytadela_otchlani": [entry("netherite_scrap", 6, (2, 4)), entry("ancient_debris", 5, (1, 3)), entry("netherite_ingot", 4, (1, 2)),
                          entry("diamond", 8, (4, 8)), entry("blaze_rod", 6, (4, 10)), entry("gold_block", 5, (2, 4)),
                          entry("netherite_upgrade_smithing_template", 5), entry("rib_armor_trim_smithing_template", 2), entry("enchanted_golden_apple", 2),
                          potion("long_fire_resistance", 4)],
    "stary_cmentarz": [entry("bone_block", 5, (2, 6)), entry("golden_apple", 4, (1, 2)), entry("name_tag", 4), entry("iron_sword", 4, enchant=(20, 30)),
                       entry("candle", 5, (2, 6)), ench_book(4), entry("music_disc_13", 2), entry("totem_of_undying", 1),
                       entry("vex_armor_trim_smithing_template", 1)],
    "straznica": [entry("arrow", 10, (16, 32)), entry("spectral_arrow", 5, (8, 16)), entry("bow", 6, enchant=(25, 35)),
                  entry("crossbow", 5, enchant=(25, 35)), entry("iron_helmet", 4, enchant=(20, 30)), entry("shield", 4),
                  entry("diamond", 3, (1, 3)), entry("spyglass", 3)],
}

# poziom struktury: 1 = mała, 2 = średnia, 3 = bossowa
TIER = {
    "opuszczona_chata": 1, "lesna_kapliczka": 1, "stary_cmentarz": 1, "straznica": 1, "chatka_wiedzmy": 1,
    "wieza_maga": 2, "ruiny_swiatyni": 2, "obozowisko_bandytow": 2, "stara_latarnia": 2, "kopalnia_krasnoludow": 2,
    "piramida_schodkowa": 2, "lodowa_iglica": 2,
    "arena_czempiona": 3, "palac_krolowej_lodu": 3, "cytadela_otchlani": 3,
}


def uniform(a, b):
    return {"type": "minecraft:uniform", "min": a, "max": b}


def chest_loot(key):
    tier = TIER[key]
    pools = [
        {"rolls": scaled_rolls(5 + tier, 8 + tier * 2), "entries": COMMON},
        {"rolls": scaled_rolls(3 + tier, 5 + tier), "entries": tier_entries(LOOT[key], tier)},
        {"rolls": scaled_rolls(1, tier + 1), "entries": tier_entries(VALUABLE_LOW if tier == 1 else VALUABLE, tier)},
    ]
    if tier == 3:  # przedmioty legendarne tylko w strukturach z bossami
        pools.append({"rolls": 1, "conditions": [{"condition": "minecraft:random_chance", "chance": round(1.5 * DROP, 2)}],
                      "entries": LEGENDARY})
    return {"type": "minecraft:chest", "pools": pools, "random_sequence": f"{NS}:chests/{key}"}


BOSS_LOOT = {
    "wladca_otchlani": [entry("nether_star"), entry("netherite_ingot", 1, (2, 4)), entry("netherite_sword", 1, enchant=(35, 39))],
    "czempion_areny": [entry("totem_of_undying", 1, (1, 2)), entry("diamond_block", 1, (2, 4)), entry("netherite_axe", 1, enchant=(35, 39))],
    "krolowa_lodu": [entry("heart_of_the_sea"), entry("diamond_block", 1, (2, 4)), entry("bow", 1, enchant=(35, 39))],
}


def boss_loot(key):
    # pierwszy przedmiot zawsze, pozostałe z szansą DROP
    pools = [{"rolls": 1, "entries": [e]} if i == 0 else
             {"rolls": 1, "conditions": [{"condition": "minecraft:random_chance", "chance": DROP}], "entries": [e]}
             for i, e in enumerate(BOSS_LOOT[key])]
    pools.append({"rolls": 1, "entries": [entry("experience_bottle", 1, (16, 32))]})
    pools.append({"rolls": 1, "entries": [entry("enchanted_golden_apple", 1, (1, 3))]})
    pools.append({"rolls": scaled_rolls(2, 3), "entries": LEGENDARY})
    return {"type": "minecraft:entity", "pools": pools, "random_sequence": f"{NS}:entities/{key}"}



NEW_LOOT = {
    "stary_wiatrak": [entry("wheat", 8, (8, 20)), entry("bread", 8, (4, 10)), entry("hay_block", 5, (2, 6)), entry("pumpkin_pie", 5, (2, 5)),
                      entry("golden_carrot", 5, (3, 8)), entry("iron_hoe", 3, enchant=(15, 30)), entry("saddle", 3)],
    "ruiny_zamku": [entry("iron_sword", 6, enchant=(25, 35)), entry("diamond", 7, (2, 5)), entry("gold_block", 5, (1, 3)), entry("shield", 4),
                    entry("diamond_helmet", 3, enchant=(25, 39)), ench_book(6), entry("golden_apple", 5, (1, 3)), entry("emerald_block", 3)],
    "dom_rybaka": [entry("cooked_salmon", 8, (4, 10)), entry("cooked_cod", 8, (4, 10)), entry("fishing_rod", 6, enchant=(25, 35)),
                   entry("nautilus_shell", 3), entry("name_tag", 3), entry("lead", 4, (1, 3)), potion("long_water_breathing", 4)],
    "oaza": [entry("gold_ingot", 8, (3, 8)), entry("emerald", 6, (3, 8)), entry("cactus", 5, (4, 10)), entry("golden_apple", 4),
             entry("diamond", 3, (1, 3)), potion("long_fire_resistance", 3)],
    "podziemny_grobowiec": [entry("gold_block", 6, (1, 3)), entry("diamond", 7, (2, 5)), entry("emerald", 7, (4, 10)), entry("golden_apple", 5, (1, 2)),
                            entry("enchanted_golden_apple", 1), ench_book(6), entry("golden_horse_armor", 3), entry("dune_armor_trim_smithing_template", 2)],
    "grzybowa_chata": [entry("mushroom_stew", 8, (1, 1)), entry("red_mushroom", 6, (4, 10)), entry("brown_mushroom", 6, (4, 10)),
                       entry("suspicious_stew", 4), potion("strong_regeneration", 3), entry("golden_apple", 3)],
    "obserwatorium": [entry("spyglass", 6), entry("amethyst_shard", 6, (4, 10)), entry("copper_ingot", 6, (6, 16)), entry("clock", 4),
                      entry("ender_eye", 3, (1, 3)), ench_book(6), entry("experience_bottle", 6, (8, 16)), entry("lightning_rod", 3, (1, 2))],
    "opuszczona_kuznia": [entry("iron_block", 5, (1, 3)), entry("iron_sword", 5, enchant=(20, 35)), entry("iron_chestplate", 4, enchant=(20, 35)),
                          entry("diamond", 4, (1, 3)), entry("anvil", 2), entry("netherite_upgrade_smithing_template", 1), entry("coal_block", 5, (1, 4))],
    "kamienny_krag": [entry("amethyst_shard", 6, (3, 8)), entry("lapis_lazuli", 6, (6, 16)), ench_book(6), entry("ender_pearl", 5, (1, 3)),
                      entry("experience_bottle", 5, (6, 12)), potion("long_night_vision", 4), entry("totem_of_undying", 1)],
    "ogrody_druidow": [entry("golden_apple", 6, (1, 3)), entry("glow_berries", 6, (4, 10)), entry("emerald", 6, (4, 10)), ench_book(6),
                       potion("strong_regeneration", 4), entry("enchanted_golden_apple", 1), entry("totem_of_undying", 2), entry("cherry_sapling", 3, (1, 3))],
    "kuznia_piglinow": [entry("gold_block", 7, (2, 4)), entry("netherite_scrap", 5, (1, 3)), entry("golden_sword", 4, enchant=(25, 39)),
                        entry("crying_obsidian", 5, (2, 6)), entry("netherite_upgrade_smithing_template", 4), entry("snout_armor_trim_smithing_template", 2),
                        entry("diamond", 5, (2, 4))],
    "oltarz_endu": [entry("ender_pearl", 8, (4, 8)), entry("diamond", 6, (3, 6)), entry("shulker_shell", 5, (1, 3)), entry("elytra", 1),
                    entry("diamond_sword", 4, enchant=(30, 39)), entry("eye_armor_trim_smithing_template", 2), entry("chorus_fruit", 6, (4, 10))],
    "oboz_mysliwych": [entry("cooked_porkchop", 8, (4, 10)), entry("rabbit_hide", 6, (2, 6)), entry("leather", 6, (4, 10)), entry("bow", 6, enchant=(20, 35)),
                       entry("arrow", 8, (16, 32)), entry("crossbow", 4, enchant=(20, 35)), entry("lead", 4, (1, 3))],
    "pasieka": [entry("honey_bottle", 8, (3, 8)), entry("honeycomb", 8, (4, 10)), entry("golden_apple", 4), entry("bee_nest", 2),
                entry("shears", 3, enchant=(15, 25)), potion("strong_regeneration", 3), entry("glass_bottle", 5, (4, 8))],
    "posterunek_pustkowia": [entry("gold_ingot", 8, (4, 10)), entry("emerald", 7, (4, 10)), entry("crossbow", 5, enchant=(20, 35)),
                             entry("tnt", 4, (2, 6)), entry("diamond", 4, (1, 3)), entry("saddle", 3), entry("golden_apple", 3, (1, 2))],
}

NEW_TIER = {
    "stary_wiatrak": 1, "dom_rybaka": 1, "oaza": 1, "grzybowa_chata": 1, "kamienny_krag": 1, "oboz_mysliwych": 1, "pasieka": 1,
    "opuszczona_kuznia": 1, "posterunek_pustkowia": 2, "ruiny_zamku": 2, "podziemny_grobowiec": 2, "obserwatorium": 2,
    "ogrody_druidow": 2, "kuznia_piglinow": 2, "oltarz_endu": 2,
}
NEW_STEP = {"podziemny_grobowiec": "underground_structures"}
NETHER_KEYS = {"cytadela_otchlani", "kuznia_piglinow"}

STRUCTURES += NEW_STRUCTURES
LOOT.update(NEW_LOOT)
TIER.update(NEW_TIER)
STEP.update(NEW_STEP)

LOOT20 = {
    "mroczna_rezydencja": [entry("totem_of_undying", 6), entry("emerald_block", 5, (1, 3)), ench_book(8, (30, 39)), entry("diamond", 7, (3, 6)),
                           entry("diamond_chestplate", 4, enchant=(30, 39)), entry("enchanted_golden_apple", 2), entry("vex_armor_trim_smithing_template", 3)],
    "fort_najezdzcow": [entry("crossbow", 8, enchant=(30, 39)), entry("emerald_block", 5, (1, 3)), entry("iron_block", 5, (1, 3)), entry("saddle", 4),
                        entry("ominous_bottle", 4, (1, 2)), entry("diamond_axe", 4, enchant=(30, 39)), entry("totem_of_undying", 3)],
    "zatopiona_swiatynia": [entry("heart_of_the_sea", 4), entry("trident", 5, enchant=(30, 39)), entry("prismarine_crystals", 6, (4, 12)), entry("diamond", 7, (3, 6)),
                            entry("gold_block", 5, (2, 4)), entry("tide_armor_trim_smithing_template", 3), entry("conduit", 2), entry("sponge", 4, (2, 6))],
    "wieza_iluzjonisty": [ench_book(10, (30, 39)), entry("experience_bottle", 8, (16, 32)), entry("amethyst_shard", 5, (6, 16)), entry("bow", 6, enchant=(30, 39)),
                          entry("diamond", 6, (3, 6)), entry("ender_pearl", 6, (4, 8)), entry("spire_armor_trim_smithing_template", 2)],
    "bagienna_krypta": [potion("strong_healing", 6), potion("strong_strength", 6), potion("long_slow_falling", 4), splash("strong_poison", 4),
                        entry("diamond", 6, (2, 5)), entry("golden_apple", 6, (2, 4)), entry("totem_of_undying", 3), entry("slime_ball", 5, (4, 10))],
    "ognista_kaplica": [entry("blaze_rod", 8, (6, 16)), entry("netherite_scrap", 6, (2, 4)), entry("gold_block", 6, (2, 5)), entry("netherite_ingot", 3, (1, 2)),
                        potion("long_fire_resistance", 6), entry("netherite_upgrade_smithing_template", 4), entry("enchanted_golden_apple", 2)],
    "szalas_pustelnika": [entry("sweet_berries", 6, (4, 12)), entry("cooked_salmon", 6, (3, 8)), entry("leather_boots", 3, enchant=(15, 25)),
                          entry("lantern", 4, (1, 3)), entry("iron_axe", 4, enchant=(15, 30)), entry("book", 4, (1, 3))],
    "opuszczona_stajnia": [entry("saddle", 8), entry("iron_horse_armor", 5), entry("golden_horse_armor", 4), entry("diamond_horse_armor", 2),
                           entry("lead", 6, (2, 4)), entry("golden_carrot", 6, (4, 10)), entry("hay_block", 5, (2, 6))],
    "porzucone_targowisko": [entry("emerald", 10, (4, 12)), entry("emerald_block", 3), entry("glass", 5, (8, 16)), entry("bell", 2),
                             entry("cake", 3), entry("cocoa_beans", 4, (3, 8)), entry("diamond", 3, (1, 3)), entry("music_disc_cat", 2)],
    "wieza_sygnalowa": [entry("spyglass", 6), entry("arrow", 8, (16, 32)), entry("bow", 5, enchant=(20, 30)), entry("firework_rocket", 6, (4, 12)),
                        entry("coal_block", 4, (1, 3)), entry("goat_horn", 2)],
    "kamieniolom": [entry("raw_iron", 8, (6, 16)), entry("raw_copper", 6, (8, 20)), entry("diamond", 5, (2, 4)), entry("iron_pickaxe", 6, enchant=(20, 35)),
                    entry("tnt", 5, (3, 8)), entry("emerald", 4, (2, 6)), entry("diamond_shovel", 2, enchant=(25, 35))],
    "wielkie_drzewo": [entry("golden_apple", 7, (2, 4)), entry("apple", 6, (4, 10)), entry("bow", 5, enchant=(25, 35)), entry("emerald", 5, (3, 8)),
                       ench_book(5), entry("enchanted_golden_apple", 1), entry("oak_sapling", 4, (2, 6))],
    "lodowa_krypta": [entry("diamond", 8, (3, 6)), entry("blue_ice", 5, (6, 16)), entry("diamond_sword", 4, enchant=(30, 39)), entry("golden_apple", 5, (2, 3)),
                      entry("snout_armor_trim_smithing_template", 2), entry("totem_of_undying", 2), ench_book(5)],
    "zapomniana_biblioteka": [ench_book(14, (30, 39)), entry("book", 8, (4, 10)), entry("bookshelf", 5, (4, 10)), entry("experience_bottle", 8, (12, 24)),
                              entry("lapis_block", 4, (1, 3)), entry("enchanting_table", 2), entry("writable_book", 3)],
    "pracownia_alchemika": [potion("strong_healing", 6), potion("long_strength", 5), potion("long_invisibility", 4), potion("long_night_vision", 5),
                            entry("blaze_powder", 5, (3, 8)), entry("glowstone_dust", 6, (6, 16)), entry("golden_apple", 3)],
    "pomnik_bohatera": [entry("iron_sword", 5, enchant=(25, 35)), entry("shield", 5), entry("golden_apple", 5, (1, 3)), entry("emerald", 5, (3, 8)),
                        entry("diamond", 4, (1, 3)), entry("totem_of_undying", 1)],
    "wykopalisko": [entry("brush", 8), entry("gold_ingot", 6, (3, 8)), entry("emerald", 5, (2, 6)), entry("diamond", 3, (1, 3)),
                    entry("sniffer_egg", 1), entry("archer_pottery_sherd", 3), entry("prize_pottery_sherd", 3)],
    "maly_port": [entry("cooked_cod", 8, (6, 12)), entry("fishing_rod", 6, enchant=(25, 35)), entry("emerald", 6, (3, 8)), entry("nautilus_shell", 4, (1, 2)),
                  entry("oak_boat", 4), entry("heart_of_the_sea", 1), entry("lead", 4, (2, 4))],
    "spalona_straznica": [entry("netherite_scrap", 5, (1, 3)), entry("gold_block", 5, (1, 3)), entry("soul_lantern", 4, (2, 6)), entry("diamond", 5, (2, 4)),
                          entry("wither_skeleton_skull", 2), entry("rib_armor_trim_smithing_template", 2), potion("long_fire_resistance", 4)],
    "ametystowa_grota": [entry("amethyst_shard", 8, (8, 20)), entry("diamond", 6, (3, 6)), entry("emerald", 5, (4, 10)), entry("spyglass", 4),
                         entry("budding_amethyst", 1), entry("echo_shard", 2, (1, 2)), entry("diamond_pickaxe", 3, enchant=(30, 39))],
}
TIER20 = {
    "mroczna_rezydencja": 3, "fort_najezdzcow": 3, "zatopiona_swiatynia": 3, "wieza_iluzjonisty": 3, "bagienna_krypta": 3, "ognista_kaplica": 3,
    "szalas_pustelnika": 1, "opuszczona_stajnia": 1, "porzucone_targowisko": 1, "wieza_sygnalowa": 1, "kamieniolom": 1, "wielkie_drzewo": 2,
    "lodowa_krypta": 2, "zapomniana_biblioteka": 2, "pracownia_alchemika": 1, "pomnik_bohatera": 1, "wykopalisko": 1, "maly_port": 1,
    "spalona_straznica": 2, "ametystowa_grota": 2,
}
STEP20 = {"lodowa_krypta": "underground_structures", "kamieniolom": "underground_structures",
          "ametystowa_grota": "underground_structures", "zatopiona_swiatynia": "surface_structures"}
BOSS_LOOT20 = {
    "mroczny_arcymag": [entry("totem_of_undying", 1, (2, 3)), entry("emerald_block", 1, (4, 8)), ench_book(1, (39, 39))],
    "iluzjonista": [entry("bow", 1, enchant=(39, 39)), entry("diamond_block", 1, (2, 4)), entry("experience_bottle", 1, (32, 64))],
    "bestia_wojny": [entry("saddle"), entry("netherite_ingot", 1, (1, 3)), entry("crossbow", 1, enchant=(39, 39))],
    "pradawny_straznik": [entry("heart_of_the_sea", 1, (1, 2)), entry("conduit"), entry("trident", 1, enchant=(39, 39))],
    "wiedzma_bagien": [entry("totem_of_undying"), entry("enchanted_golden_apple", 1, (2, 3)), entry("diamond_block", 1, (2, 3))],
    "ognisty_tyran": [entry("netherite_ingot", 1, (2, 3)), entry("blaze_rod", 1, (16, 32)), entry("netherite_chestplate", 1, enchant=(39, 39))],
}
STRUCTURES += NEW20
LOOT.update(LOOT20)
TIER.update(TIER20)
STEP.update(STEP20)
BOSS_LOOT.update(BOSS_LOOT20)
NETHER_KEYS |= {"ognista_kaplica", "spalona_straznica"}
STRUCTURES += NEW_ANTENA
LOOT["antena_nadawcza"] = [entry("redstone_block", 6, (2, 5)), entry("copper_block", 5, (2, 6)), entry("iron_block", 5, (1, 3)),
                           entry("lightning_rod", 4, (1, 3)), entry("comparator", 4, (2, 4)), entry("observer", 4, (2, 4)),
                           entry("diamond", 4, (2, 4)), entry("spyglass", 3), entry("music_disc_5", 1), entry("echo_shard", 2)]
TIER["antena_nadawcza"] = 2

# struktury z losowymi skrzynkami (znacznik -> skrzynka z lootem albo powietrze)
PROCESSORS = {"antena_nadawcza": "antena_skrzynki"}


def processor_skrzynek(key):
    znacznik = "minecraft:" + ZNACZNIK.split("[")[0]
    return {"processors": [{"processor_type": "minecraft:rule", "rules": [
        {"input_predicate": {"predicate_type": "minecraft:random_block_match", "block": znacznik, "probability": SZANSA_SKRZYNKI},
         "location_predicate": {"predicate_type": "minecraft:always_true"},
         "output_state": {"Name": "minecraft:chest", "Properties": {"facing": "north", "type": "single", "waterlogged": "false"}},
         "block_entity_modifier": {"type": "minecraft:append_loot", "loot_table": f"{NS}:chests/{key}_skrzynka"}},
        {"input_predicate": {"predicate_type": "minecraft:block_match", "block": znacznik},
         "location_predicate": {"predicate_type": "minecraft:always_true"},
         "output_state": {"Name": "minecraft:air"}},
    ]}]}


def antena_skrzynka_loot():
    """Skrzynka z elektroniką i rzeczami do łączności (losowo w Antenach)."""
    elektronika = [
        entry("redstone", 12, (3, 10)), entry("repeater", 7, (1, 3)), entry("comparator", 6, (1, 2)),
        entry("observer", 6, (1, 2)), entry("redstone_lamp", 5, (1, 3)), entry("redstone_torch", 6, (2, 6)),
        entry("daylight_detector", 3), entry("lightning_rod", 5, (1, 3)), entry("copper_ingot", 10, (2, 8)),
        entry("iron_ingot", 7, (1, 4)), entry("glass_pane", 6, (4, 12)), entry("tripwire_hook", 4, (1, 3)),
        entry("gold_nugget", 5, (2, 8)), entry("black_dye", 4, (1, 4)), entry("clock", 3), entry("spyglass", 2),
        entry("note_block", 3), entry("target", 2), entry("hopper", 2), entry("piston", 3), entry("sticky_piston", 2),
        entry("amethyst_shard", 3, (1, 4)), entry("sculk_sensor", 1), entry("calibrated_sculk_sensor", 1),
    ]
    biuro = [
        entry("paper", 8, (2, 8)), entry("book", 4, (1, 2)), entry("writable_book", 3), entry("name_tag", 1),
        entry("cookie", 6, (2, 6)), entry("bread", 5, (1, 3)), entry("apple", 4, (1, 3)), entry("torch", 5, (2, 8)),
        entry("lantern", 3), entry("string", 4, (2, 6)), entry("music_disc_13", 1), entry("music_disc_cat", 1),
    ]
    return {"type": "minecraft:chest", "pools": [
        {"rolls": scaled_rolls(3, 6), "entries": elektronika},
        {"rolls": scaled_rolls(1, 3), "entries": biuro},
    ], "random_sequence": f"{NS}:chests/antena_nadawcza_skrzynka"}


SKRZYNKA_LOOT = {"antena_nadawcza": antena_skrzynka_loot}

# odstępy między strukturami (1.0 = pierwotne; 2.0 = 4x rzadziej niż pierwotnie)
DENSITY = 2.0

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
        "description": "CustomStructures – 51 struktur, 9 bossów i loot",
        # 61 = 1.21.4; min/max_format wymagane od 1.21.9 (format 82+), np. 94 = 1.21.11
        "pack_format": 61,
        "supported_formats": [61, 94],
        "min_format": 61,
        "max_format": 94,
    }})
    for key, name, build, biomes, start_y, adapt, spacing, separation, salt in STRUCTURES:
        built = build()
        variants = built if isinstance(built, dict) else {None: built}
        os.makedirs(os.path.join(data, "structure", key), exist_ok=True)
        elements = []
        for vname, t in variants.items():
            loc = key if vname is None else f"{key}/{vname}"
            t.save(os.path.join(data, "structure", loc + ".nbt"))
            elements.append({"weight": 1, "element": {
                "element_type": "minecraft:single_pool_element",
                "location": f"{NS}:{loc}",
                "projection": "rigid",
                "processors": f"{NS}:{PROCESSORS[key]}" if key in PROCESSORS else "minecraft:empty",
            }})
        if not os.listdir(os.path.join(data, "structure", key)):
            os.rmdir(os.path.join(data, "structure", key))
        dump(os.path.join(data, "tags", "worldgen", "biome", "has_structure", key + ".json"), {"values": biomes})
        dump(os.path.join(data, "worldgen", "template_pool", key, "start.json"), {
            "fallback": "minecraft:empty",
            "elements": elements,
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
        spacing = max(8, round(spacing * DENSITY))
        separation = min(spacing - 2, max(4, round(separation * DENSITY)))
        if start_y is None:  # Nether: stała wysokość tuż nad morzem lawy
            structure["start_height"] = {"absolute": 28}
        elif start_y == "ocean":  # dno oceanu
            structure["start_height"] = {"absolute": 0}
            structure["project_start_to_heightmap"] = "OCEAN_FLOOR_WG"
        elif start_y == "underground":  # głęboko pod ziemią
            structure["start_height"] = {"type": "minecraft:uniform", "min_inclusive": {"absolute": -40}, "max_inclusive": {"absolute": 20}}
        else:
            structure["start_height"] = {"absolute": start_y}
            structure["project_start_to_heightmap"] = "WORLD_SURFACE_WG"
        dump(os.path.join(data, "worldgen", "structure", key + ".json"), structure)
        dump(os.path.join(data, "worldgen", "structure_set", key + ".json"), {
            "structures": [{"structure": f"{NS}:{key}", "weight": 1}],
            "placement": {"type": "minecraft:random_spread", "spacing": spacing, "separation": separation, "salt": salt},
        })
        dump(os.path.join(data, "loot_table", "chests", key + ".json"), chest_loot(key))
        if key in PROCESSORS:
            dump(os.path.join(data, "worldgen", "processor_list", PROCESSORS[key] + ".json"), processor_skrzynek(key))
            dump(os.path.join(data, "loot_table", "chests", key + "_skrzynka.json"), SKRZYNKA_LOOT[key]())
        for vname, t in variants.items():
            print(f"{key + ('/' + vname if vname else ''):34s} {name:24s} rozmiar={t.size} bloki={len(t.blocks)} byty={len(t.entities)}")
    dump(os.path.join(data, "loot_table", "archaeology", "wykopalisko.json"), {"type": "minecraft:archaeology", "pools": [{"rolls": 1, "entries": [
        entry("diamond", 2), entry("emerald", 4, (1, 3)), entry("gold_ingot", 4, (1, 3)), entry("archer_pottery_sherd", 2),
        entry("prize_pottery_sherd", 2), entry("skull_pottery_sherd", 2), entry("sniffer_egg", 1), entry("wayfinder_armor_trim_smithing_template", 1)]}],
        "random_sequence": f"{NS}:archaeology/wykopalisko"})
    for key in BOSS_LOOT:
        dump(os.path.join(data, "loot_table", "entities", key + ".json"), boss_loot(key))
    print("NAZWY:")
    for key, name, *_ in STRUCTURES:
        print(f'  {key}: "{name}"')


if __name__ == "__main__":
    main()
