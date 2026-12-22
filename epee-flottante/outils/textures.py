# Dessine les textures originales du mod. Usage : python outils/textures.py (depuis epee-flottante)
import colorsys
from PIL import Image
D = "ressources/assets/epeeflottante/textures/"
def arc(t, s=.45, v=1): return tuple(int(c * 255) for c in colorsys.hsv_to_rgb(t % 1, s, v)) + (255,)
im = Image.new("RGBA", (32, 32)); p = im.load()
# u = le long de la lame (diagonale), v = en travers
for x in range(32):
    for y in range(32):
        u, v = x + (31 - y), x - (31 - y)
        if 20 <= u <= 60:
            l = 3.5 if u < 50 else (61 - u) / 3
            if abs(v) <= l:
                t = (u - 20) / 46
                p[x, y] = (255, 255, 255, 255) if abs(v) < 1 else arc(t, .75, .72) if abs(v) > l - 1.2 else arc(t, .42 if v < 0 else .6, 1)
        if 16 <= u <= 19 and abs(v) <= 11: p[x, y] = (255, 226, 140, 255) if u >= 18 else (178, 122, 48, 255)
        if 4 <= u <= 15 and abs(v) <= 1: p[x, y] = (92, 62, 128, 255) if (u // 2) % 2 else (58, 38, 88, 255)
        if u <= 4 and abs(v) <= 3: p[x, y] = (255, 226, 140, 255)
im.save(D + "item/epee_flottante.png")
im = Image.new("RGBA", (16, 16)); p = im.load()
for x in range(16):
    for y in range(16):
        r = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** .5
        if r <= 6.2: p[x, y] = (52, 34, 84, 255) if r > 5.2 else arc(r / 12 + (x + y) / 40 + .5, .5, 1 - r / 14)
p[5, 4] = p[4, 5] = p[5, 5] = (255, 255, 255, 255)
im.save(D + "item/orbe_oubli.png")
im = Image.new("RGBA", (16, 16)); p = im.load()
c = (85, 85, 85, 255)
for i in range(5, 14): p[i, 15 - i] = c; p[i, 14 - i] = c
for x, y in ((3, 8), (4, 9), (5, 10), (6, 11), (7, 12), (4, 11), (3, 12), (2, 13)): p[x, y] = c
im.save(D + "slot/emplacement_epee.png")
im = Image.new("RGBA", (16, 16)); p = im.load()
for x in range(16):
    for y in range(16):
        r = abs(x - 7.5) / 5.2 + abs(y - 7.5) / 7.6
        if r <= 1: p[x, y] = (44, 38, 56, 255) if r > .82 else (86, 78, 104, 255) if x + y < 14 else (66, 58, 82, 255)
for x, y in ((7, 3), (8, 3), (7, 4), (6, 5), (9, 5), (5, 6), (10, 6), (7, 6), (8, 7), (7, 8), (8, 8), (7, 9), (6, 10), (9, 10), (7, 11), (8, 12)): p[x, y] = (206, 150, 255, 255)
im.save(D + "item/rune_eveil.png")
