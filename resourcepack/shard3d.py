"""3D Power Shard: textures + block-style item model + an isometric preview."""
import json, math, os, sys
from PIL import Image

PACK, PREVIEW = sys.argv[1], sys.argv[2]
S = 16
import shutil
if os.path.exists(PACK):
    shutil.rmtree(PACK)
tex = os.path.join(PACK, "assets/pvpkits/textures/item")
mdl = os.path.join(PACK, "assets/pvpkits/models/item")
itm = os.path.join(PACK, "assets/minecraft/items")
for d in (tex, mdl, itm):
    os.makedirs(d)
json.dump({"pack": {"description": "PvPKits Power Shard", "min_format": [75, 0], "max_format": [75, 0]}},
          open(os.path.join(PACK, "pack.mcmeta"), "w"), indent=2)
# The nether star shows our model only when the plugin tags it; otherwise it stays a normal nether star.
json.dump({"model": {
    "type": "minecraft:select",
    "property": "minecraft:custom_model_data",
    "index": 0,
    "cases": [{"when": "pvpkits:power_shard", "model": {"type": "minecraft:model", "model": "pvpkits:item/power_shard"}}],
    "fallback": {"type": "minecraft:model", "model": "minecraft:item/nether_star"},
}}, open(os.path.join(itm, "nether_star.json"), "w"), indent=2)

def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))

# palette
EDGE = (40, 20, 95)          # dark outline of the glass
GLASS = (95, 70, 215)        # purple glass
GLASS_L = (130, 105, 240)    # glass highlight
GLASS_D = (70, 45, 175)      # glass shadow
CORE_RIM = (205, 45, 175)    # pink rim of the core
CORE = (225, 25, 110)        # magenta core
CORE_HOT = (255, 120, 170)   # glowing centre

SOUL = [
    "..##..",
    ".####.",
    "######",
    "#e##e#",
    "#e##e#",
    "######",
    "##mm##",
    "######",
]
TAILS = [["#.##.#", ".#..#."], [".#..#.", "#.##.#"]]
SOUL_W = 6

def body_frame(k, f=0):
    """One side of the cube: glass frame, dark magenta core, and a floating soul. k = glow 0..1, f = frame."""
    img = Image.new("RGBA", (S, S))
    for y in range(S):
        for x in range(S):
            if x in (0, 15) or y in (0, 15):
                c = EDGE
            elif x == 1 or y == 1:
                c = GLASS_L
            elif x == 14 or y == 14:
                c = GLASS_D
            else:
                c = GLASS
            dx, dy = (x - 7.5) / 5.6, (y - 7.5) / 5.6
            d = (dx ** 4 + dy ** 4) ** 0.25
            if d <= 1.0:
                if d > 0.82:
                    c = CORE_RIM
                else:
                    # dark core with a soft soul-blue glow in the middle
                    glow = max(0.0, 1 - d / 0.8) * (0.3 + 0.4 * k)
                    c = mix((115, 15, 85), (70, 150, 200), glow)
            img.putpixel((x, y), c + (255,))
    # the soul: bobs up and down, tail flickers
    bob = 1 if math.sin(f / 12 * 2 * math.pi) > 0 else 0
    rows = SOUL + TAILS[(f // 3) % 2]
    body = mix((120, 225, 245), (215, 255, 255), k)
    edge = mix((70, 175, 215), (130, 230, 250), k)
    for ry, row in enumerate(rows):
        for rx, ch in enumerate(row):
            x, y = 5 + rx, 2 + ry + bob
            if ch == "." or not (2 <= y <= 13):
                continue
            if ch == "e":
                col = (25, 25, 60)
            elif ch == "m":
                col = (40, 60, 110)
            else:
                outer = any(not (0 <= rx + ddx < SOUL_W and 0 <= ry + ddy < len(rows)) or rows[ry + ddy][rx + ddx] == "."
                            for ddx, ddy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                col = edge if outer else body
            img.putpixel((x, y), col + (255,))
    # glass glint in the top-left
    for (x, y) in [(3, 3), (4, 3), (3, 4)]:
        img.putpixel((x, y), (235, 225, 255, 255))
    return img

def top_texture():
    img = Image.new("RGBA", (S, S))
    for y in range(S):
        for x in range(S):
            if x in (0, 15) or y in (0, 15):
                c = EDGE
            elif x in (1, 14) or y in (1, 14):
                c = GLASS_L
            else:
                c = mix(GLASS, CORE_RIM, 0.25)
            img.putpixel((x, y), c + (255,))
    return img

def cap_texture():
    img = Image.new("RGBA", (S, S))
    for y in range(S):
        for x in range(S):
            if x in (0, 15) or y in (0, 15):
                c = (120, 80, 170)
            elif x in (1, 2) or y in (1, 2):
                c = (235, 205, 250)
            elif x in (13, 14) or y in (13, 14):
                c = (165, 125, 210)
            else:
                c = (205, 170, 235)
            img.putpixel((x, y), c + (255,))
    return img

FRAMES = 12
strip = Image.new("RGBA", (S, S * FRAMES))
for f in range(FRAMES):
    strip.paste(body_frame((math.sin(f / FRAMES * 2 * math.pi) + 1) / 2, f), (0, S * f))
strip.save(os.path.join(tex, "power_shard_body.png"))
json.dump({"animation": {"frametime": 2, "interpolate": True}}, open(os.path.join(tex, "power_shard_body.png.mcmeta"), "w"), indent=2)
top_texture().save(os.path.join(tex, "power_shard_top.png"))
cap_texture().save(os.path.join(tex, "power_shard_cap.png"))

side = lambda t, uv=(0, 0, 16, 16): {"uv": list(uv), "texture": t}
model = {
    "gui_light": "side",
    "textures": {
        "body": "pvpkits:item/power_shard_body",
        "top": "pvpkits:item/power_shard_top",
        "cap": "pvpkits:item/power_shard_cap",
        "particle": "pvpkits:item/power_shard_body",
    },
    "elements": [
        {   # glass cube
            "from": [3, 0, 3], "to": [13, 10, 13],
            "faces": {
                "north": side("#body"), "south": side("#body"), "east": side("#body"), "west": side("#body"),
                "up": side("#top"), "down": side("#top"),
            },
        },
        {   # cap
            "from": [5, 10, 5], "to": [11, 12.5, 11],
            "faces": {
                "north": side("#cap", (0, 0, 16, 5)), "south": side("#cap", (0, 0, 16, 5)),
                "east": side("#cap", (0, 0, 16, 5)), "west": side("#cap", (0, 0, 16, 5)),
                "up": side("#cap"), "down": side("#cap"),
            },
        },
    ],
    "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, 0.5, 0], "scale": [0.8, 0.8, 0.8]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.45, 0.45, 0.45]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 1, 0], "scale": [0.7, 0.7, 0.7]},
        "head": {"rotation": [0, 0, 0], "translation": [0, 13, 0], "scale": [1, 1, 1]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
        "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.45, 0.45, 0.45]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.45, 0.45, 0.45]},
    },
}
json.dump(model, open(os.path.join(mdl, "power_shard.json"), "w"), indent=2)

# ---------------------------------------------------------------- isometric preview
def iso_box(canvas, ox, oy, w, h, d, s, left, right, top, shade=(0.78, 0.92)):
    """Draws a box: w,d footprint, h height (pixels in model units), scale s, onto canvas at origin (ox, oy) = bottom front corner."""
    cx, cy = 0.866 * s, 0.5 * s
    def quad(img, pts):
        # pts: target corners top-left, bottom-left, bottom-right, top-right ; map source rect onto them
        xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
        minx, miny = int(min(xs)), int(min(ys))
        W, H = int(max(xs)) - minx + 2, int(max(ys)) - miny + 2
        local = [(p[0] - minx, p[1] - miny) for p in pts]
        src = img.resize((img.width * 8, img.height * 8), Image.NEAREST)
        # find inverse mapping with PIL's QUAD (maps target quad -> source rect, so we solve via perspective coeffs)
        import numpy as np
        A, B = [], []
        sw, sh = src.size
        srcpts = [(0, 0), (0, sh), (sw, sh), (sw, 0)]
        for (x, y), (u, v) in zip(local, srcpts):
            A.append([x, y, 1, 0, 0, 0, -u * x, -u * y]); B.append(u)
            A.append([0, 0, 0, x, y, 1, -v * x, -v * y]); B.append(v)
        coeffs = np.linalg.solve(np.array(A, float), np.array(B, float))
        out = src.transform((W, H), Image.PERSPECTIVE, tuple(coeffs), Image.NEAREST)
        mask = Image.new("L", (W, H), 0)
        from PIL import ImageDraw
        ImageDraw.Draw(mask).polygon(local, fill=255)
        canvas.paste(out, (minx, miny), mask)
    def shade_img(img, f):
        px = img.convert("RGBA"); data = [(int(r * f), int(g * f), int(b * f), a) for r, g, b, a in px.getdata()]
        px.putdata(data); return px
    # corners
    fx, fy = ox, oy                                   # front-bottom corner
    l = (fx - w * cx, fy - w * cy)                    # left-bottom
    r = (fx + d * cx, fy - d * cy)                    # right-bottom
    up = lambda p: (p[0], p[1] - h * s)
    quad(shade_img(left, shade[0]), [up(l), l, (fx, fy), up((fx, fy))])
    quad(shade_img(right, shade[1]), [up((fx, fy)), (fx, fy), r, up(r)])
    back = (l[0] + d * cx, l[1] - d * cy)
    quad(top, [up(back), up(l), up((fx, fy)), up(r)])

canvas = Image.new("RGBA", (420, 340), (40, 42, 54, 255))
body = body_frame(0.9, 3)
s = 14
iso_box(canvas, 210, 310, 10, 10, 10, s, body, body, top_texture())
cap = cap_texture()
capside = cap.crop((0, 0, 16, 5))
# cap sits centred on the cube's top: shift origin up by body height and in by 2 units each way
cx, cy = 0.866 * s, 0.5 * s
ox, oy = 210, 270 - 10 * s - 2 * cy * 2 + 0  # move back 2 units along both axes
ox = 210 + (-2 * cx) + (2 * cx)
oy = 310 - 10 * s - 2 * cy - 2 * cy
iso_box(canvas, ox, oy, 6, 2.5, 6, s, capside, capside, cap)
canvas.save(PREVIEW)
icon = canvas.crop((60, 20, 360, 320)).resize((128, 128), Image.LANCZOS)
icon.save(os.path.join(PACK, "pack.png"))
print("ok")
