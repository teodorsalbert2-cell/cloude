"""Izometryczny podgląd wariantów anten z plików NBT.

Użycie: python3 tools/render_anteny.py src/main/resources/custom_structures/data/cs/structure/antena_nadawcza ../anteny-podglad.png
"""
import gzip, io, os, struct, sys
from PIL import Image, ImageDraw, ImageFont

def read_nbt(path):
    data = gzip.open(path).read()
    f = io.BytesIO(data)

    def rd(n): return f.read(n)
    def s16(): return struct.unpack('>h', rd(2))[0]
    def u16(): return struct.unpack('>H', rd(2))[0]
    def s32(): return struct.unpack('>i', rd(4))[0]
    def string(): return rd(u16()).decode('utf-8')

    def payload(t):
        if t == 1: return struct.unpack('>b', rd(1))[0]
        if t == 2: return s16()
        if t == 3: return s32()
        if t == 4: return struct.unpack('>q', rd(8))[0]
        if t == 5: return struct.unpack('>f', rd(4))[0]
        if t == 6: return struct.unpack('>d', rd(8))[0]
        if t == 7: n = s32(); return rd(n)
        if t == 8: return string()
        if t == 9:
            et = rd(1)[0]; n = s32(); return [payload(et) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                tt = rd(1)[0]
                if tt == 0: return d
                name = string(); d[name] = payload(tt)
        if t == 11: n = s32(); return [s32() for _ in range(n)]
        if t == 12: n = s32(); return [struct.unpack('>q', rd(8))[0] for _ in range(n)]
        raise ValueError(t)

    assert rd(1)[0] == 10
    string()
    return payload(10)

COLORS = [
    ("red_concrete", (176, 46, 38)), ("white_concrete", (233, 236, 236)), ("light_gray_concrete", (142, 142, 134)),
    ("gray_concrete", (84, 90, 94)), ("redstone_lamp", (255, 190, 90)), ("redstone_block", (200, 20, 10)),
    ("iron_block", (220, 220, 220)), ("iron_bars", (150, 152, 156)), ("iron_door", (200, 200, 200)),
    ("chain", (60, 64, 76)), ("ladder", (160, 120, 70)), ("lightning_rod", (200, 120, 80)), ("end_rod", (250, 245, 230)),
    ("smooth_quartz", (236, 230, 223)), ("light_blue_stained_glass", (110, 170, 220)), ("glass", (190, 220, 230)),
    ("smooth_stone", (160, 160, 160)), ("polished_andesite", (132, 135, 134)), ("andesite", (136, 136, 136)),
    ("gravel", (130, 124, 122)), ("bricks", (150, 90, 75)), ("white_terracotta", (210, 178, 161)),
    ("sea_lantern", (200, 225, 220)), ("note_block", (110, 70, 50)), ("chest", (160, 115, 50)), ("barrel", (125, 95, 55)),
    ("lantern", (90, 80, 70)), ("lectern", (170, 130, 80)), ("spruce", (110, 80, 50)), ("comparator", (165, 160, 160)),
    ("repeater", (165, 160, 160)), ("observer", (70, 72, 74)), ("dropper", (95, 98, 100)),
    ("iron_trapdoor", (200, 200, 200)), ("blast_furnace", (90, 90, 95)), ("quartz", (236, 230, 223)), ("daylight", (160, 140, 110)), ("lever", (120, 110, 100)), ("button", (130, 130, 130)),
]

THIN = ("iron_trapdoor", "iron_bars", "chain", "ladder", "glass_pane", "end_rod", "lightning_rod", "lever", "button", "repeater",
        "comparator", "lantern")


DYES = {"white": (209, 178, 161), "orange": (161, 83, 37), "red": (143, 61, 46), "blue": (74, 59, 91),
        "cyan": (86, 91, 91), "lime": (103, 117, 52), "light_gray": (135, 106, 97), "brown": (77, 51, 35),
        "green": (76, 83, 42), "gray": (57, 42, 35)}


def color(name):
    if name.endswith("_terracotta"):
        return DYES.get(name[:-len("_terracotta")], (152, 94, 67))
    for k, c in COLORS:
        if k in name:
            return c
    return (170, 170, 170)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def render(path, s=5, cut=None):
    nbt = read_nbt(path)
    W, H, D = nbt['size']
    pal = [p['Name'].split(':')[1] for p in nbt['palette']]
    blocks = []
    for b in nbt['blocks']:
        n = pal[b['state']]
        # petrified_oak_slab = znacznik losowej skrzynki (w grze skrzynka albo powietrze)
        if n in ('air', 'cave_air', 'structure_void', 'jigsaw', 'petrified_oak_slab'):
            continue
        x, y, z = b['pos']
        if cut and cut(x, y, z):
            continue
        blocks.append((x, y, z, n))
    blocks.sort(key=lambda b: (b[0] + b[2], b[1], b[0]))
    cw, ch = s * 0.866, s * 0.5
    img_w = int((W + D) * cw) + 8
    img_h = int((W + D) * ch + H * s) + 8
    img = Image.new('RGBA', (img_w, img_h), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    ox = D * cw + 4
    oy = H * s + 4

    def P(x, y, z):
        return (ox + (x - z) * cw, oy + (x + z) * ch - y * s)

    for x, y, z, n in blocks:
        c = color(n)
        if any(t in n for t in THIN):
            a, b0 = 0.3, 0.7
        else:
            a, b0 = 0.0, 1.0
        x0, x1, z0, z1 = x + a, x + b0, z + a, z + b0
        y0, y1 = y, y + 1
        top = [P(x0, y1, z0), P(x1, y1, z0), P(x1, y1, z1), P(x0, y1, z1)]
        right = [P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1), P(x1, y0, z1)]  # ściana +x
        left = [P(x0, y0, z1), P(x0, y1, z1), P(x1, y1, z1), P(x1, y0, z1)]   # ściana +z
        dr.polygon(right, fill=shade(c, 0.78))
        dr.polygon(left, fill=shade(c, 0.62))
        dr.polygon(top, fill=c)
    box = img.getbbox()
    if box:
        img = img.crop((max(0, box[0] - 4), max(0, box[1] - 4), min(img.width, box[2] + 4), min(img.height, box[3] + 4)))
    return img, (W, H, D)


ORDER = [("kratownica", "Kratownica"), ("kratownica_malowana", "Kratownica malowana"), ("odciagi", "Maszt z odciągami"),
         ("telewizyjna", "Wieża telewizyjna"), ("satelitarna", "Stacja satelitarna"), ("gsm", "Maszt GSM"),
         ("nadajnik_fm", "Nadajnik FM"), ("radiolinia", "Wieża radiolinii"), ("centrum_danych", "Centrum danych"),
         ("maszt_serwerownia", "Maszt z serwerownią"), ("kontenery", "Farma kontenerów"), ("biurowiec", "Biurowiec z masztami")]

# przekroje: bez dachu i bez ścian od strony widza, żeby było widać serwery
CUTS = [("centrum_danych", "Centrum danych – serwerownia", lambda x, y, z: (y >= 6 and 3 <= x <= 25 and 3 <= z <= 17)
         or (y >= 1 and 3 <= x <= 25 and z == 17) or (y >= 1 and x == 25 and 3 <= z <= 17) or x >= 26 or y >= 10),
        ("maszt_serwerownia", "Maszt z serwerownią – kontenery", lambda x, y, z: y >= 6 or (y >= 1 and z == 23)),
        ("biurowiec", "Biurowiec – serwerownia na 5. piętrze", lambda x, y, z: y >= 25 or (y >= 21 and (z == 17 or x == 17))),
        ("kontenery", "Farma kontenerów – szafy w kontenerach", lambda x, y, z: (x, y, z) and (z in (4, 9, 16, 21) and y >= 1 and y <= 11) or y >= 13)]


def fonts():
    try:
        b = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
        return (ImageFont.truetype(b, 22), ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 17),
                ImageFont.truetype(b, 34))
    except OSError:
        f = ImageFont.load_default()
        return f, f, f


def pasek(imgs, tytul, pad=30, top_h=80, lab_h=70, min_w=0):
    font, small, title = fonts()
    maxh = max(i[0].height for i, _ in imgs)
    tmp = ImageDraw.Draw(Image.new('RGB', (1, 1)))
    col = [max(i[0].width, 270, int(tmp.textlength(label, font=font)) + 20) for i, label in imgs]
    total_w = max(sum(col) + pad * (len(imgs) + 1), min_w)
    pad = (total_w - sum(col)) // (len(imgs) + 1)
    canvas = Image.new('RGB', (total_w, maxh + top_h + lab_h + pad), (135, 185, 235))
    d = ImageDraw.Draw(canvas)
    ground_y = top_h + maxh
    d.rectangle([0, ground_y - 10, total_w, canvas.height], fill=(105, 160, 75))
    d.text((pad, 20), tytul, font=title, fill=(20, 30, 50))
    x = pad
    for ((img, (W, H, D)), label), cw_ in zip(imgs, col):
        canvas.paste(img, (x + (cw_ - img.width) // 2, ground_y - img.height), img)
        for txt, fnt, fy, fill in ((label, font, 8, (255, 255, 255)), (f"wys. {H} kratek, {W}x{D}", small, 38, (235, 245, 225))):
            tw = d.textlength(txt, font=fnt)
            d.text((x + (cw_ - tw) / 2, ground_y + fy), txt, font=fnt, fill=fill)
        x += cw_ + pad
    return canvas


def main(folder, out):
    imgs = [(render(os.path.join(folder, f + ".nbt")), label) for f, label in ORDER]
    cut_imgs = [(render(os.path.join(folder, f + ".nbt"), s=9, cut=c), label) for f, label, c in CUTS]
    spec = [(imgs[:6], "Anteny – 12 wariantów (Internet)"), (imgs[6:], "Anteny c.d. – 4 nowe z serwerami i kablami"),
            (cut_imgs, "Serwery i kable w środku (przekroje)")]
    W = max(pasek(i, t).width for i, t in spec)
    paski = [pasek(i, t, min_w=W) for i, t in spec]
    out_img = Image.new('RGB', (W, sum(p.height for p in paski)))
    y = 0
    for p in paski:
        out_img.paste(p, (0, y))
        y += p.height
    out_img.save(out)
    print(out, out_img.size)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
