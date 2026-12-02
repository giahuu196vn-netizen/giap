#!/usr/bin/env python3
"""
Sinh toan bo Resource Pack (assets/sinsuit) + Data Pack (data/sinsuit) cho SinSuit.
Chay:  python3 tools/generate_assets.py        (can Pillow + numpy)

Texture sinh bang code = ban "gunmetal ancient warrior" dung duoc ngay.
Hay thay bang texture ve tay: giu NGUYEN ten file/duong dan thi plugin khong can sua gi.
"""
import json
import os
import random
import zlib
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RP = ROOT / "resourcepack" / "SinSuit_Resources"
DP = ROOT / "datapack" / "SinSuit_Data"
NS = "sinsuit"

# id: (color1, color2, sigil 6x6)
SINS = {
    "sloth":    ((0x6C, 0x7A, 0x93), (0xB0, 0x7C, 0xFF)),
    "greed":    ((0xD4, 0xA0, 0x17), (0xFF, 0xE2, 0x7A)),
    "wrath":    ((0xB3, 0x12, 0x1B), (0xFF, 0x6A, 0x1F)),
    "envy":     ((0x1F, 0x9E, 0x5A), (0x9C, 0xFF, 0xC4)),
    "gluttony": ((0xC2, 0x6A, 0x1B), (0xFF, 0xC2, 0x5A)),
    "lust":     ((0xC2, 0x18, 0x5B), (0xFF, 0x8A, 0xD0)),
    "pride":    ((0x7B, 0x3F, 0xE4), (0xF3, 0xE9, 0xFF)),
    "void":     ((0x3A, 0x2A, 0x5E), (0x9B, 0x6B, 0xFF)),
}

# bieu tuong 6x6 in tren nguc (1 = sang)
SIGILS = {
    "sloth":    ["000000", "011110", "100001", "010010", "001100", "000000"],   # mat khep
    "greed":    ["011110", "100001", "101101", "101101", "100001", "011110"],   # dong xu
    "wrath":    ["001000", "001100", "011110", "011110", "110111", "100001"],   # ngon lua
    "envy":     ["001100", "010010", "100001", "100001", "010010", "001100"],   # guong kim cuong
    "gluttony": ["111111", "101101", "100001", "101101", "010010", "001100"],   # mieng + rang
    "lust":     ["011011", "111111", "111111", "011110", "001100", "000000"],   # trai tim
    "pride":    ["101101", "101101", "111111", "111111", "111111", "000000"],   # vuong mien
    "void":     ["011110", "100101", "100101", "100101", "100101", "011110"],   # vong rong + vet cat
}

PARTS = ["helmet", "chestplate", "leggings", "boots"]

# ---------------------------------------------------------------- tien ich mau

def mix(a, b, t):
    return tuple(int(a[i] * (1 - t) + b[i] * t) for i in range(3))

def dark_metal(c1):
    base = (40, 42, 50)
    return mix(base, c1, 0.16)

def clamp(v):
    return max(0, min(255, int(v)))

# ---------------------------------------------------------------- texture giap 64x32

REGIONS = {  # vung UV dung chung cho 2 layer (x0,y0,x1,y1)
    "head": (0, 0, 32, 16),
    "legs": (0, 16, 16, 32),
    "body": (16, 16, 40, 32),
    "arms": (40, 16, 56, 32),
}

def make_layer(sin, layer):
    c1, c2 = SINS[sin]
    rng = np.random.default_rng(zlib.crc32(f"{sin}{layer}".encode()))
    base = np.array(dark_metal(c1), dtype=float)
    img = np.zeros((32, 64, 4), dtype=np.uint8)

    for (x0, y0, x1, y1) in REGIONS.values():
        h, w = y1 - y0, x1 - x0
        noise = rng.normal(0, 5.5, (h, w, 1))
        streak = (np.arange(h)[:, None, None] % 4 == 0) * 6            # ke ngang nhu ton ren
        px = np.clip(base + noise - streak, 0, 255)
        img[y0:y1, x0:x1, :3] = px.astype(np.uint8)
        img[y0:y1, x0:x1, 3] = 255

    im = Image.fromarray(img, "RGBA")
    d = ImageDraw.Draw(im)
    dark = (14, 12, 18, 255)
    c1a = c1 + (255,)
    c2a = c2 + (255,)
    rivet = (110, 112, 124, 255)

    def rect(x0, y0, x1, y1, col):  # bao gom ca hai dau
        d.rectangle([x0, y0, x1, y1], fill=col)

    def outline_face(x0, y0, x1, y1):  # vien toi + dinh tan 4 goc
        d.rectangle([x0, y0, x1 - 1, y1 - 1], outline=dark)
        for (rx, ry) in ((x0 + 1, y0 + 1), (x1 - 2, y0 + 1), (x0 + 1, y1 - 2), (x1 - 2, y1 - 2)):
            d.point((rx, ry), fill=rivet)

    # vien toan bo cac mat
    faces = [
        (8, 8, 16, 16), (0, 8, 8, 16), (16, 8, 24, 16), (24, 8, 32, 16), (8, 0, 16, 8),       # dau
        (20, 20, 28, 32), (16, 20, 20, 32), (28, 20, 32, 32), (32, 20, 40, 32),               # than
        (44, 20, 48, 32), (40, 20, 44, 32), (48, 20, 52, 32), (52, 20, 56, 32),               # tay
        (4, 20, 8, 32), (0, 20, 4, 32), (8, 20, 12, 32), (12, 20, 16, 32),                    # chan
    ]
    for f in faces:
        outline_face(*f)

    # ---- DAU: yem sang + gai trang tri
    rect(9, 11, 14, 12, c2a)                     # khe nhin phat sang
    rect(8, 10, 15, 10, dark)
    rect(8, 13, 15, 13, dark)
    rect(8, 9, 15, 9, c1a)                       # gan mi
    rect(11, 0, 12, 7, c1a)                      # song mu tren dinh
    for y in (1, 3, 5):
        d.point((10, y), fill=dark); d.point((13, y), fill=dark)
    rect(0, 12, 7, 12, c1a)                      # vanh ben (mat phai)
    rect(16, 12, 23, 12, c1a)                    # vanh ben (mat trai)
    rect(25, 10, 30, 10, c1a)                    # sau gay

    # ---- THAN: co ao + bieu tuong
    rect(20, 20, 27, 21, c1a)                    # vanh co
    sig = SIGILS[sin]
    d.rectangle([20, 22, 27, 29], fill=(24, 22, 30, 255))
    for r, row in enumerate(sig):
        for c, bit in enumerate(row):
            if bit == "1":
                d.point((21 + c, 23 + r), fill=c2a)
    d.rectangle([20, 22, 27, 29], outline=c1a)
    rect(20, 30, 27, 30, dark)
    rect(35, 20, 36, 31, c1a)                    # song lung
    rect(33, 24, 38, 24, dark); rect(33, 28, 38, 28, dark)
    rect(16, 24, 19, 24, dark); rect(28, 24, 31, 24, dark)

    # ---- TAY: giap vai + vong co tay
    for x0 in (44, 40, 48, 52):
        x1 = x0 + 3
        rect(x0, 20, x1, 22, c1a)                # giap vai
        rect(x0, 23, x1, 23, dark)
        rect(x0, 29, x1, 29, c2a)                # vong sang co tay
    # ---- CHAN / GIAY
    for x0 in (4, 0, 8, 12):
        x1 = x0 + 3
        rect(x0, 24, x1, 25, c1a)                # miếng giáp đầu gối
        rect(x0, 28, x1, 28, dark)
        rect(x0, 30, x1, 31, c1a)                # mui giay
    if layer == 2:
        rect(20, 20, 27, 21, c2a)                # that lung khi la quan
        rect(23, 20, 24, 21, c1a)                # khoa that lung
        rect(16, 20, 19, 20, c2a); rect(28, 20, 31, 20, c2a); rect(32, 20, 39, 20, c2a)
    return im

# ---------------------------------------------------------------- icon 16x16

def poly(d, pts, fill, outline):
    d.polygon(pts, fill=fill, outline=outline)

def icon_canvas():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))

def icon_armor(part, sin):
    c1, c2 = SINS[sin]
    base = dark_metal(c1) + (255,)
    hi = mix(dark_metal(c1), (200, 200, 210), 0.35) + (255,)
    dark = (14, 12, 18, 255)
    im = icon_canvas()
    d = ImageDraw.Draw(im)
    c1a, c2a = c1 + (255,), c2 + (255,)
    if part == "helmet":
        poly(d, [(3, 3), (12, 3), (13, 5), (13, 11), (11, 14), (10, 14), (10, 10), (5, 10), (5, 14), (4, 14), (2, 11), (2, 5)], base, dark)
        d.line([(3, 4), (12, 4)], fill=hi)
        d.line([(7, 1), (8, 1)], fill=c1a); d.line([(7, 2), (8, 2)], fill=c1a)
        d.line([(4, 7), (11, 7)], fill=c2a)
        d.line([(4, 6), (11, 6)], fill=dark)
    elif part == "chestplate":
        poly(d, [(1, 3), (5, 2), (6, 3), (9, 3), (10, 2), (14, 3), (15, 8), (12, 8), (12, 14), (3, 14), (3, 8), (0, 8)], base, dark)
        d.line([(1, 4), (4, 4)], fill=c1a); d.line([(11, 4), (14, 4)], fill=c1a)
        for r, row in enumerate(SIGILS[sin][1:5]):
            for c, bit in enumerate(row):
                if bit == "1" and 5 + c < 11:
                    d.point((5 + c - 0, 6 + r), fill=c2a)
        d.line([(4, 12), (11, 12)], fill=c1a)
    elif part == "leggings":
        poly(d, [(3, 2), (12, 2), (13, 14), (9, 14), (8, 7), (7, 7), (6, 14), (2, 14)], base, dark)
        d.line([(3, 3), (12, 3)], fill=c2a)
        d.point((7, 3), fill=c1a); d.point((8, 3), fill=c1a)
        d.line([(3, 9), (6, 9)], fill=c1a); d.line([(9, 9), (12, 9)], fill=c1a)
    elif part == "boots":
        poly(d, [(2, 4), (6, 4), (6, 10), (7, 11), (7, 13), (1, 13), (1, 11), (2, 10)], base, dark)
        poly(d, [(9, 4), (13, 4), (13, 10), (14, 11), (14, 13), (8, 13), (8, 11), (9, 10)], base, dark)
        d.line([(1, 12), (6, 12)], fill=c1a); d.line([(8, 12), (13, 12)], fill=c1a)
        d.line([(3, 5), (5, 5)], fill=c2a); d.line([(10, 5), (12, 5)], fill=c2a)
    return im

def icon_core(sin):
    c1, c2 = SINS[sin]
    dark = (14, 12, 18, 255)
    im = icon_canvas()
    d = ImageDraw.Draw(im)
    glow = c2 + (70,)
    for r in (7, 6):
        d.ellipse([8 - r, 8 - r, 8 + r - 1, 8 + r - 1], fill=glow)
    poly(d, [(8, 1), (13, 4), (13, 11), (8, 14), (3, 11), (3, 4)], c1 + (255,), dark)
    poly(d, [(8, 1), (13, 4), (8, 7), (3, 4)], mix(c1, (255, 255, 255), 0.35) + (255,), dark)
    poly(d, [(8, 7), (13, 4), (13, 11), (8, 14)], mix(c1, (0, 0, 0), 0.35) + (255,), dark)
    d.point((8, 5), fill=c2 + (255,)); d.point((8, 9), fill=c2 + (255,)); d.point((7, 7), fill=c2 + (255,))
    return im

def icon_sigil(sin):
    """Sigil khieu chien: dia tron toi, khac an Dai Toi sang."""
    c1, c2 = SINS[sin]
    dark = (14, 12, 18, 255)
    im = icon_canvas()
    d = ImageDraw.Draw(im)
    d.ellipse([1, 1, 14, 14], fill=(26, 22, 34, 255), outline=c1 + (255,))
    d.ellipse([3, 3, 12, 12], outline=dark)
    for r, row in enumerate(SIGILS[sin]):
        for c, bit in enumerate(row):
            if bit == "1":
                d.point((5 + c, 5 + r), fill=c2 + (255,))
    for (x, y) in ((8, 0), (8, 15), (0, 8), (15, 8)):
        d.point((x, y), fill=c2 + (255,))
    return im

def icon_belt():
    im = icon_canvas()
    d = ImageDraw.Draw(im)
    dark = (14, 12, 18, 255)
    leather = (52, 38, 30, 255)
    gold = (212, 160, 23, 255)
    d.rectangle([0, 6, 15, 9], fill=leather, outline=dark)
    for x in (2, 5, 10, 13):
        d.point((x, 7), fill=(90, 70, 50, 255))
    poly(d, [(5, 3), (10, 3), (12, 6), (12, 9), (10, 12), (5, 12), (3, 9), (3, 6)], gold, dark)
    d.rectangle([6, 5, 9, 10], fill=(24, 20, 30, 255), outline=dark)
    d.rectangle([7, 7, 8, 8], fill=(255, 226, 122, 255))
    return im

# ---------------------------------------------------------------- ghi file

def wjson(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

def save_png(im, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)

def item_def(item_id):
    """items/<id>.json (item definition, 1.21.4+) + models/item/<id>.json + texture"""
    wjson(RP / "assets" / NS / "items" / f"{item_id}.json",
          {"model": {"type": "minecraft:model", "model": f"{NS}:item/{item_id}"}})
    wjson(RP / "assets" / NS / "models" / "item" / f"{item_id}.json",
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{item_id}"}})

def build_resourcepack():
    # pack.mcmeta : major.minor = 88.0
    wjson(RP / "pack.mcmeta", {"pack": {
        "description": "SinSuit - 8 Dai Toi Henshin armor (Resource Pack 88.0)",
        "min_format": [88, 0],
        "max_format": [88, 0],
    }})
    icon = Image.new("RGBA", (64, 64), (16, 12, 24, 255))
    dd = ImageDraw.Draw(icon)
    for i, (sin, (c1, c2)) in enumerate(SINS.items()):
        x, y = (i % 4) * 16, (i // 4) * 32
        dd.rectangle([x + 2, y + 6, x + 13, y + 25], fill=c1, outline=c2)
    save_png(icon, RP / "pack.png")

    for sin in SINS:
        # equipment asset (armor model) : assets/sinsuit/equipment/<sin>.json
        wjson(RP / "assets" / NS / "equipment" / f"{sin}.json", {"layers": {
            "humanoid": [{"texture": f"{NS}:{sin}"}],
            "humanoid_leggings": [{"texture": f"{NS}:{sin}"}],
        }})
        tex = RP / "assets" / NS / "textures" / "entity" / "equipment"
        save_png(make_layer(sin, 1), tex / "humanoid" / f"{sin}.png")
        save_png(make_layer(sin, 2), tex / "humanoid_leggings" / f"{sin}.png")
        # icon giap + core
        for part in PARTS:
            iid = f"{sin}_{part}"
            item_def(iid)
            save_png(icon_armor(part, sin), RP / "assets" / NS / "textures" / "item" / f"{iid}.png")
        item_def(f"core_{sin}")
        item_def(f"sigil_{sin}")
        save_png(icon_sigil(sin), RP / "assets" / NS / "textures" / "item" / f"sigil_{sin}.png")
        save_png(icon_core(sin), RP / "assets" / NS / "textures" / "item" / f"core_{sin}.png")
    item_def("henshin_belt")
    save_png(icon_belt(), RP / "assets" / NS / "textures" / "item" / "henshin_belt.png")

# ---------------------------------------------------------------- data pack

CORE_INGREDIENT = {
    "sloth": "minecraft:white_bed", "greed": "minecraft:gold_block", "wrath": "minecraft:tnt",
    "envy": "minecraft:emerald_block", "gluttony": "minecraft:cake", "lust": "minecraft:pink_petals",
    "pride": "minecraft:beacon", "void": "minecraft:sculk_shrieker",
}
DISPLAY = {
    "sloth": "Lười Biếng", "greed": "Tham Lam", "wrath": "Phẫn Nộ", "envy": "Ghen Tị",
    "gluttony": "Tham Ăn", "lust": "Dục Vọng", "pride": "Kiêu Hãnh", "void": "Hư Vô",
}

def build_datapack():
    wjson(DP / "pack.mcmeta", {"pack": {
        "description": "SinSuit - recipes, advancement, test functions (Data Pack 107.1)",
        "min_format": [107, 1],
        "max_format": [107, 1],
    }})
    d = DP / "data" / NS

    # (Khong co recipe: Belt/Sigil chi cap bang lenh give; Core chi roi tu boss ~1%.)
    # ---- advancement (plugin cap bang API khi bien hinh lan dau)
    wjson(d / "advancement" / "henshin.json", {
        "display": {
            "icon": {"id": "minecraft:echo_shard", "components": {"minecraft:item_model": f"{NS}:core_sloth"}},
            "title": {"text": "Henshin!"},
            "description": {"text": "Biến hình lần đầu bằng Henshin Belt và một Core Đại Tội"},
            "background": "minecraft:gui/advancements/backgrounds/adventure",
            "frame": "challenge", "show_toast": True, "announce_to_chat": True, "hidden": False,
        },
        "criteria": {"henshin": {"trigger": "minecraft:impossible"}},
    })
    # ---- predicate: dang mac giap SinSuit (dung cho map/command block, plugin khong phu thuoc)
    wjson(d / "predicate" / "wearing_sin_suit.json", {
        "condition": "minecraft:entity_properties", "entity": "this",
        "predicate": {"equipment": {"chest": {"predicates": {
            "minecraft:custom_data": {"PublicBukkitValues": {f"{NS}:item": "armor"}}}}}},
    })
    # ---- function: give
    belt = ('give @s minecraft:leather[minecraft:item_model="sinsuit:henshin_belt",'
            'minecraft:custom_name={text:"Henshin Belt",color:"gold",bold:true,italic:false},'
            'minecraft:max_stack_size=1,'
            'minecraft:custom_data={PublicBukkitValues:{"sinsuit:item":"belt"}}]')
    fn = d / "function"
    fn.mkdir(parents=True, exist_ok=True)
    (fn / "give_belt.mcfunction").write_text("# Dua Henshin Belt (khop PDC voi plugin)\n" + belt + "\n", encoding="utf-8")
    lines = ["# Dua du 8 Core Dai Toi"]
    for sin in SINS:
        lines.append(f'give @s minecraft:echo_shard[minecraft:item_model="sinsuit:core_{sin}",'
                     f'minecraft:custom_name={{text:"Core {DISPLAY[sin]}",italic:false}},minecraft:max_stack_size=1,'
                     f'minecraft:custom_data={{PublicBukkitValues:{{"sinsuit:item":"core","sinsuit:sin":"{sin}"}}}}]')
    (fn / "give_cores.mcfunction").write_text("\n".join(lines) + "\n", encoding="utf-8")
    lines = ["# Dua du 8 Sigil khieu chien boss"]
    for sin in SINS:
        lines.append(f'give @s minecraft:totem_of_undying[minecraft:item_model="sinsuit:sigil_{sin}",'
                     f'minecraft:custom_name={{text:"Sigil Khiêu Chiến · {DISPLAY[sin]}",italic:false}},minecraft:max_stack_size=16,'
                     f'minecraft:custom_data={{PublicBukkitValues:{{"sinsuit:item":"sigil","sinsuit:sin":"{sin}"}}}}]')
    (fn / "give_sigils.mcfunction").write_text("\n".join(lines) + "\n", encoding="utf-8")
    (fn / "give_all.mcfunction").write_text("function sinsuit:give_belt\nfunction sinsuit:give_cores\nfunction sinsuit:give_sigils\n", encoding="utf-8")

    # ---- function: test warden (thuan data pack, khong can plugin)
    import math
    tf = fn / "test"
    tf.mkdir(parents=True, exist_ok=True)
    def ring(n, r, offset=0.0):
        out = []
        for i in range(n):
            a = 2 * math.pi * i / n + offset
            out.append(f'execute at @s run summon minecraft:warden ~{r * math.cos(a):.2f} ~ ~{r * math.sin(a):.2f} '
                       f'{{Tags:["sinsuit_test"],PersistenceRequired:0b}}')
        return out
    (tf / "wardens_10.mcfunction").write_text("# 10 Warden vong tron ban kinh 11\n" + "\n".join(ring(10, 11)) + "\n", encoding="utf-8")
    (tf / "wardens_20.mcfunction").write_text("# 20 Warden: 10 trong (r=11) + 10 ngoai (r=17)\n" +
                                              "\n".join(ring(10, 11) + ring(10, 17, math.pi / 10)) + "\n", encoding="utf-8")
    (tf / "clear_wardens.mcfunction").write_text('kill @e[type=minecraft:warden,tag=sinsuit_test]\n', encoding="utf-8")

if __name__ == "__main__":
    random.seed(7)
    build_resourcepack()
    build_datapack()
    print("OK ->", RP, DP)
