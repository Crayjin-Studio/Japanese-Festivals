"""Clothes and heads of the guests of a festival, all in one picture so that a whole crowd is drawn in one go. Cells of 64 pixels, 8 in a row."""
import math
import numpy as np
from PIL import Image, ImageDraw

CELL, ACROSS, DOWN = 64, 8, 4
SKIN, DARK = '#bd8b72', '#9c6f5a'
rng = np.random.default_rng(77)


def rgb(c): return tuple(bytes.fromhex(c.lstrip('#')))
def tone(c, k): return tuple(int(max(0, min(255, v * k))) for v in rgb(c))


def box(u, v, w, h, d):
    """Faces of a cube of the game's models on its picture: name -> rectangle"""
    return dict(right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h), top=(u + d, v, w, d), bottom=(u + d + w, v, w, d))


TORSO, SKIRT, LEG, ARM, SLEEVE, BOW = box(0, 0, 8, 12, 6), box(0, 18, 8, 9, 6), box(28, 0, 4, 8, 4), box(28, 16, 4, 12, 4), box(44, 16, 4, 8, 4), box(0, 34, 6, 5, 2)
HEAD, HAT, NOSE, BUN, MASK, BRIM = box(0, 0, 8, 10, 8), box(32, 0, 8, 10, 8), box(24, 0, 2, 4, 2), box(0, 32, 4, 4, 3), box(16, 32, 6, 7, 1), box(0, 42, 14, 1, 14)


def fill(d, face, c):
    x, y, w, h = face
    d.rectangle([x, y, x + w - 1, y + h - 1], c)


def outfit(name):
    im = Image.new('RGBA', (CELL, CELL))
    d = ImageDraw.Draw(im)
    kind, cloth, ink, obi, pattern = name
    skin, short = SKIN, kind in ('jinbei', 'happi')
    for part in (TORSO, SKIRT, SLEEVE):
        for f in part.values(): fill(d, f, cloth)
    for f in ARM.values(): fill(d, f, skin)
    x, y, w, h = ARM['front']
    d.rectangle([28, y, 43, y + (5 if short else 8)], cloth)
    fill(d, ARM['top'], cloth)
    # Feet in clogs, or bare below short trousers
    for f in LEG.values(): fill(d, f, skin)
    x, y, w, h = LEG['front']
    d.rectangle([28, y + 7, 43, y + 7], '#5b3b26'); d.rectangle([x, y + 6, x + 3, y + 6], '#b3241f' if kind == 'bow' else '#2a2024')
    fill(d, LEG['bottom'], '#5b3b26')

    def decorate(face, density=1.):
        x, y, w, h = face
        px = im.load()
        for i in range(w):
            for j in range(h):
                a, b = x + i, y + j
                if pattern == 'stripe' and i % 3 == 0: px[a, b] = (*rgb(ink), 255)
                if pattern == 'check' and (i // 2 + j // 2) % 2: px[a, b] = (*rgb(ink), 255)
                if pattern == 'waves' and (j % 4 == 0 and i % 4 != 0 or j % 4 == 1 and i % 4 == 0): px[a, b] = (*rgb(ink), 255)
                if pattern == 'dots' and (i + j * 2) % 5 == 0: px[a, b] = (*rgb(ink), 255)
        if pattern in ('flowers', 'fish'):
            for _ in range(max(1, int(w * h / 22 * density))):
                i, j = x + int(rng.integers(0, max(1, w - 2))), y + int(rng.integers(0, max(1, h - 2)))
                c = (ink, '#ffffff', '#ffd25e')[int(rng.integers(0, 3))] if pattern == 'flowers' else ink
                if pattern == 'flowers':
                    for a, b in ((1, 0), (0, 1), (2, 1), (1, 2)):
                        if i + a < x + w and j + b < y + h: px[i + a, j + b] = (*rgb(c), 255)
                    if i + 1 < x + w and j + 1 < y + h: px[i + 1, j + 1] = (*rgb('#f2c14b'), 255)
                elif j + 1 < y + h and i + 2 < x + w: px[i, j] = px[i + 1, j] = (*rgb(c), 255); px[i + 2, j + 1] = (*rgb(c), 255)
    for part in (TORSO, SKIRT, SLEEVE):
        for f in ('right', 'front', 'left', 'back'): decorate(part[f])
    x, y, w, h = TORSO['front']
    if kind == 'villager':
        d.rectangle([x + 3, y, x + 4, y + h - 1], tone(cloth, .72)); d.rectangle([0, y + 9, 27, y + 10], obi)
        fx, fy, fw, fh = SKIRT['front']; d.rectangle([fx + 3, fy, fx + 4, fy + fh - 1], tone(cloth, .72)); d.rectangle([0, fy + fh - 1, 27, fy + fh - 1], ink)
    else:
        # The left side lies over the right one: a collar like the letter y
        for k in range(7): d.point([(x + 1 + k // 2, y + k), (x + 6 - k // 2, y + k)], '#f3ead8' if kind != 'happi' else '#1d1b22'); d.line([(x + 2 + k // 2, y + k), (x + 5 - k // 2, y + k)], skin if k < 4 else tone(cloth, .8))
        if kind == 'happi':
            for a in (x + 1, x + 6): d.line([a, y, a, y + h - 1], '#1d1b22'); d.point([(a, y + 2), (a, y + 4), (a, y + 6)], '#f3ead8')
            d.rectangle([x + 2, y, x + 5, y + h - 1], '#f3ead8')
            bx, by, bw, bh = TORSO['back']
            d.ellipse([bx + 1, by + 2, bx + 6, by + 7], ink); d.line([bx + 2, by + 4, bx + 5, by + 4], cloth); d.line([bx + 4, by + 3, bx + 4, by + 6], cloth)
        d.rectangle([0, y + 8, 27, y + (10 if kind != 'bow' else 11)], obi)
        if kind == 'bow': d.rectangle([0, y + 9, 27, y + 9], tone(obi, 1.25))
        sx, sy, sw, sh = SKIRT['front']
        if short:
            d.rectangle([0, sy + (4 if kind == 'happi' else 0), 27, sy + sh - 1], '#eee9df' if kind == 'happi' else cloth)
            if kind == 'happi': d.rectangle([0, sy + 3, 27, sy + 3], ink)
            d.line([sx + 4, sy + 4, sx + 4, sy + sh - 1], '#8d887e' if kind == 'happi' else tone(cloth, .6)); d.rectangle([0, sy + sh - 2, 27, sy + sh - 1], skin)
        else: d.line([sx + 4, sy, sx + 5, sy + sh - 1], tone(cloth, .65))
    for f in BOW.values(): fill(d, f, obi)
    bx, by, bw, bh = BOW['front']
    for f in ('front', 'back'):
        bx, by, bw, bh = BOW[f]
        d.rectangle([bx + 2, by, bx + 3, by + bh - 1], tone(obi, .7)); d.point([(bx, by), (bx + bw - 1, by)], tone(obi, .8))
    return im


def head(kind):
    im = Image.new('RGBA', (CELL, CELL))
    d = ImageDraw.Draw(im)
    look, hair, extra = kind
    for f in HEAD.values(): fill(d, f, SKIN)
    for f in NOSE.values(): fill(d, f, '#a9765d')
    x, y, w, h = HEAD['front']
    d.rectangle([x + 1, y + 4, x + 6, y + 4], hair if hair else '#4a2f20')
    for a in (x + 1, x + 6): d.point((a, y + 5), '#ffffff')
    for a in (x + 2, x + 5): d.point((a, y + 5), '#2f7d3b')
    if look == 'smile': d.line([x + 2, y + 9, x + 5, y + 9], '#8a4a3a')
    if look == 'blush': d.point([(x + 1, y + 7), (x + 6, y + 7)], '#d98773'); d.line([x + 3, y + 9, x + 4, y + 9], '#a8443c')
    if hair:
        # Hair lies on the head itself, and once more on the layer around it
        for part in (HEAD, HAT):
            fill(d, part['top'], hair)
            for f, low in (('right', 6), ('left', 6), ('back', 8 if extra != 'long' else 10), ('front', 2)):
                a, b, c, e = part[f]
                d.rectangle([a, b, a + c - 1, b + low - 1], hair)
                if f in ('right', 'left'): d.rectangle([a + (c - 2 if f == 'right' else 0), b, a + (c - 1 if f == 'right' else 1), b + low - 3], hair)
        a, b, c, e = HAT['front']
        d.rectangle([a + 2, b + 2, a + 3, b + 2], hair); d.point((a + 7, b + 3), hair); d.point((a, b + 3), hair)
        for _ in range(26):
            p = (int(rng.integers(32, 63)), int(rng.integers(0, 13)))
            if im.getpixel(p)[3]: im.putpixel(p, (*tone(hair, 1.35), 255))
    if extra in ('band', 'blueband'):
        c = '#f5f0e4' if extra == 'band' else '#3b76b8'
        for part in (HAT,):
            a, b = part['right'][0], part['right'][1]
            for i in range(32): d.line([a + i, b + 2, a + i, b + 3], c if i // 2 % 2 else tone(c, .8))
    if extra == 'straw':
        for f in ('right', 'left', 'front', 'back', 'top'):
            a, b, c, e = HAT[f]
            d.rectangle([a, b, a + c - 1, b + (2 if f != 'top' else e - 1)], '#d9b866')
            if f != 'top': d.rectangle([a, b + 2, a + c - 1, b + 2], '#a33a2c')
        for f in BRIM.values(): fill(d, f, '#d9b866')
        a, b, c, e = BRIM['top']
        for i in range(0, e, 2): d.line([a, b + i, a + c - 1, b + i], '#c6a352')
        a, b, c, e = BRIM['bottom']
        for i in range(0, e, 2): d.line([a, b + i, a + c - 1, b + i], '#b08f47')
    for f in BUN.values(): fill(d, f, hair or '#3b2a20')
    a, b, c, e = BUN['front']
    d.point([(a, b), (a + 3, b + 1)], '#e84a5f'); a, b, c, e = BUN['back']; d.point([(a + 1, b), (a + 2, b + 1)], '#ffd25e')
    if extra in ('fox', 'oni'):
        white = '#f7f2e6' if extra == 'fox' else '#c22d25'
        for f in MASK.values(): fill(d, f, white)
        a, b, c, e = MASK['front']
        d.point([(a + 1, b + 3), (a + 4, b + 3)], '#1e1a1a'); d.point([(a, b), (a + 5, b)], RED if extra == 'fox' else '#f0dc9c')
        d.point([(a + 2, b + 5), (a + 3, b + 5)], '#1e1a1a' if extra == 'fox' else '#ffffff'); d.point([(a, b + 5), (a + 5, b + 5)], RED if extra == 'fox' else '#7c1512')
    return im


RED = '#c4342b'
# kind, cloth, pattern colour, sash, pattern. The order is known to GuestScene: the first eight are worn with a bow at the back.
OUTFITS = [('bow', '#2a3a68', '#e77fa0', '#c9364a', 'flowers'), ('bow', '#f4e9ea', '#e26a8d', '#7d4a9c', 'flowers'), ('bow', '#e88aa6', '#ffffff', '#3d4f93', 'flowers'), ('bow', '#f3efe2', '#d8412f', '#d8412f', 'fish'),
           ('bow', '#7a4a93', '#f0c9ea', '#e6b23e', 'flowers'), ('bow', '#4aa0a8', '#eaf6f2', '#f0e9d2', 'waves'), ('bow', '#1f2c4f', '#f5d36b', '#e8e0cc', 'dots'), ('bow', '#c4423c', '#fbe3c8', '#2c3b66', 'check'),
           ('yukata', '#243657', '#4d6a98', '#d8cfb9', 'stripe'), ('yukata', '#4b4d52', '#686b72', '#1f2026', 'stripe'), ('yukata', '#e7e1d2', '#33517f', '#1f2c4f', 'waves'),
           ('jinbei', '#2b4166', '#3a5480', '#22334f', 'stripe'), ('jinbei', '#5a6157', '#6f776b', '#474d45', 'stripe'), ('happi', '#2452a0', '#ffffff', '#1d1b22', ''), ('happi', '#b92c27', '#ffffff', '#1d1b22', ''),
           ('villager', '#6b4a35', '#4a3122', '#3a2a20', ''), ('villager', '#55653f', '#3c482c', '#3a2a20', ''), ('villager', '#8a6a3c', '#604824', '#4a3320', '')]
# face, hair, what is worn on the head. The first six go with a bow.
HEADS = [('blush', '#2a2024', 'bun'), ('blush', '#4a2f22', 'bun'), ('smile', '#2a2024', 'long'), ('blush', '#5e3a24', 'foxbun'), ('smile', '#6e6a66', 'bun'), ('blush', '#1f1b22', 'bun'),
         ('plain', '', ''), ('smile', '', 'band'), ('plain', '#2a2024', ''), ('smile', '#3b2a20', 'blueband'), ('plain', '#8b8782', ''), ('smile', '', 'straw'), ('plain', '#2a2024', 'fox'), ('smile', '#3b2a20', 'oni')]


def generate(save):
    im = Image.new('RGBA', (CELL * ACROSS, CELL * DOWN))
    for i, o in enumerate(OUTFITS): im.paste(outfit(o), (i % ACROSS * CELL, i // ACROSS * CELL))
    # The heads begin after the clothes.
    for i, h in enumerate(HEADS):
        n = len(OUTFITS) + i
        look = (h[0], h[1], 'fox' if h[2] == 'foxbun' else h[2])
        im.paste(head(look), (n % ACROSS * CELL, n // ACROSS * CELL))
    x = np.asarray(im).astype(float)
    x[..., :3] += rng.normal(size=x.shape[:2])[..., None] * 3.5
    save('guests', Image.fromarray(np.clip(x, 0, 255).astype('uint8'), 'RGBA'), 'entity')
