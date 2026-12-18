#!/usr/bin/env python3
# NOTE: the demo art in sprites/ and icon.png was later edited by hand; running this script overwrites it.
"""Draws the demo sprites: width*32 x height*32 pixels, seen at rotation 0 (facing right)."""
import os
from PIL import Image, ImageDraw
OUT = os.path.join(os.path.dirname(__file__), "..", "sprites", "blocks")

def panel(w, h, accent, arrow=True):
    W, H = w * 32, h * 32
    im = Image.new("RGBA", (W, H), (55, 57, 66, 255))
    d = ImageDraw.Draw(im)
    d.rectangle([2, 2, W - 3, H - 3], fill=(110, 112, 128, 255))
    d.rectangle([5, 5, W - 6, H - 6], fill=(84, 86, 100, 255))
    for x in (8, W - 12):
        for y in (8, H - 12):
            d.rectangle([x, y, x + 3, y + 3], fill=(160, 162, 176, 255))
    d.rectangle([9, H // 2 - 3, 13, H // 2 + 2], fill=accent)
    if arrow:
        d.polygon([(W - 15, H // 2 - 8), (W - 7, H // 2), (W - 15, H // 2 + 8)], fill=accent)
    return im

def save(name, im):
    im.save(os.path.join(OUT, name + ".png"))

drill = panel(3, 4, (222, 178, 100, 255))
d = ImageDraw.Draw(drill)
d.ellipse([20, 36, 76, 92], fill=(45, 47, 56, 255), outline=(222, 178, 100, 255), width=3)
save("demo-drill", drill)

crafter = panel(2, 3, (130, 200, 235, 255))
d = ImageDraw.Draw(crafter)
for y in (14, 40, 66):
    d.rectangle([18, y, 44, y + 16], fill=(45, 47, 56, 255), outline=(130, 200, 235, 255), width=2)
save("demo-crafter", crafter)

base = panel(3, 2, (230, 120, 100, 255))
save("demo-turret-rectbase", base)

head = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
d = ImageDraw.Draw(head)
# turret heads point up
for x in (20, 36):
    d.rectangle([x, 4, x + 7, 34], fill=(150, 152, 168, 255), outline=(40, 40, 48, 255), width=2)
d.ellipse([14, 22, 50, 58], fill=(120, 122, 138, 255), outline=(40, 40, 48, 255), width=3)
d.ellipse([26, 34, 38, 46], fill=(230, 120, 100, 255))
save("demo-turret", head)

save("demo-wall", panel(1, 3, (222, 178, 100, 255), arrow=False))

def shaped(rows, accent):
    W, H = len(rows[0]) * 32, len(rows) * 32
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    def on(x, y):
        return 0 <= y < len(rows) and 0 <= x < len(rows[0]) and rows[y][x] == "X"
    for y in range(len(rows)):
        for x in range(len(rows[0])):
            if not on(x, y):
                continue
            l, t = x * 32, y * 32
            d.rectangle([l, t, l + 31, t + 31], fill=(84, 86, 100, 255))
            # border only along edges with no neighbouring tile
            if not on(x - 1, y): d.rectangle([l, t, l + 4, t + 31], fill=(110, 112, 128, 255))
            if not on(x + 1, y): d.rectangle([l + 27, t, l + 31, t + 31], fill=(110, 112, 128, 255))
            if not on(x, y - 1): d.rectangle([l, t, l + 31, t + 4], fill=(110, 112, 128, 255))
            if not on(x, y + 1): d.rectangle([l, t + 27, l + 31, t + 31], fill=(110, 112, 128, 255))
            d.rectangle([l + 13, t + 13, l + 18, t + 18], fill=accent)
    return im

save("demo-l-wall", shaped(["X.", "X.", "XX"], (222, 178, 100, 255)))
save("demo-plus-crafter", shaped([".X.", "XXX", ".X."], (130, 200, 235, 255)))

icon = panel(3, 4, (222, 178, 100, 255)).resize((96, 128), Image.NEAREST)
sq = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
sq.paste(icon, (16, 0))
sq.save(os.path.join(OUT, "..", "..", "icon.png"))
