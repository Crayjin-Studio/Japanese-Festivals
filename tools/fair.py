"""Stalls, games and decoration of a festival: models, textures, recipes, loot and texts. The food comes from Japanese Cuisine."""
import json, math, random
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import guests

BASE = Path('src/main/resources')
NS = 'japanese_festivals'
A, D = BASE / 'assets' / NS, BASE / 'data' / NS
FACES = 'north south east west up down'.split()
TURN = [('north', 0), ('east', 90), ('south', 180), ('west', 270)]
FONT = '/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf'
rng = np.random.default_rng(812)
RED, WHITE, INK, NAVY = '#c4342b', '#f3ead8', '#2a2024', '#26365c'
CLOTH = dict(red='#c4342b', blue='#2f62a8', yellow='#e0a52c', green='#3d8a55', white='#e9e4d8')


def put(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + '\n')


FOOD = 'japanese_cuisine'
def ident(s): return f'{NS}:{s}'
def food(s): return f'{FOOD}:{s}'
def rgb(c): return tuple(bytes.fromhex(c.lstrip('#')))


# ---- textures ----

SIDE = 16


def pixels(im, k=None):
    """Everything is drawn large and then set in pixels, 16 to a block like the textures of the game. The colours of the drawing stay, so edges and letters do not blur."""
    im = im.convert('RGBA')
    x = np.asarray(im).astype(float)
    h, w = x.shape[:2]
    k = k or w // SIDE
    alpha = x[..., 3:] / 255
    cell = lambda a: a.reshape(h // k, k, w // k, k, -1).mean((1, 3))
    cover = cell(alpha)
    tint = cell(x[..., :3] * alpha) / np.maximum(cover, 1e-6)
    solid = np.asarray(im.convert('RGB'))[x[..., 3] > 127]
    if len(solid) and k > 1:
        # A few flat colours
        few = np.array(Image.fromarray(solid.reshape(1, -1, 3).astype('uint8')).quantize(9).convert('RGB').getcolors(999), dtype=object)
        palette = np.array([c for _, c in few], float)
        tint = palette[((tint[:, :, None] - palette) ** 2).sum(-1).argmin(-1)]
    # Glass and water are the same all over. The rest is there or not.
    flat = cover if 0 < np.median(cover) < .9 and cover.min() > .1 else (cover > .5).astype(float)
    return Image.fromarray(np.concatenate([tint, flat * 255], -1).round().astype('uint8'), 'RGBA')


def save(name, im, folder='block/fair'):
    path = A / 'textures' / folder / f'{name}.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    # The goldfish bowl is painted dot by dot, and its clear glass must keep every step.
    if folder == 'block/fair' and name not in ('bowl_glass', 'bowl_water', 'pebbles', 'waterweed'):
        im = pixels(im)
        if not name.startswith(('lantern', 'glow', 'menu', 'water', 'glass', 'sign')): im = grain(im, 2.5)
    im.save(path)


def grain(im, amount=5, sx=0):
    """Uneven dye and wear, so that nothing looks like a flat fill."""
    x = np.asarray(im.convert('RGBA')).astype(float)
    n = rng.normal(size=x.shape[:2])
    for _ in range(sx):
        n = (n + np.roll(n, 1, 1) + np.roll(n, -1, 1)) / 1.9
    x[..., :3] += (n * amount)[..., None]
    return Image.fromarray(np.clip(x, 0, 255).astype('uint8'), 'RGBA')


def plain(name, color, amount=5, size=32, sx=0):
    save(name, grain(Image.new('RGB', (size, size), color), amount, sx))


def shaded(im, folds, depth):
    """Vertical folds of hanging cloth."""
    x = np.asarray(im.convert('RGBA')).astype(float)
    u = np.arange(x.shape[1]) / x.shape[1]
    x[..., :3] *= (1 + depth * np.sin(math.tau * folds * u + .7))[None, :, None]
    return Image.fromarray(np.clip(x, 0, 255).astype('uint8'), 'RGBA')


def words(d, text, box, color, weight=1, vertical=False):
    """Heavy lettering that fills the box, like dyed cloth."""
    x0, y0, x1, y1 = box
    n = len(text)
    w, h = ((x1 - x0), (y1 - y0) / n) if vertical else ((x1 - x0) / n, (y1 - y0))
    size = int(min(w, h))
    font = ImageFont.truetype(FONT, size)
    for i, c in enumerate(text):
        cx, cy = (x0 + w / 2, y0 + h * (i + .5)) if vertical else (x0 + w * (i + .5), y0 + h / 2)
        d.text((cx, cy), c, color, font=font, anchor='mm', stroke_width=weight, stroke_fill=color)


NOREN = dict(shaved_ice=('かき氷', '#2f6fb4', WHITE), takoyaki=('たこ焼き', RED, WHITE), yakisoba=('焼きそば', '#e0a52c', '#7c1f1a'),
             ikayaki=('いか焼き', NAVY, WHITE), karaage=('から揚げ', '#d8732a', WHITE), goldfish=('金魚すくい', '#f0ead9', RED),
             shooting=('射的', '#2f7a4c', WHITE), masks=('お面', '#a8324e', WHITE),
             candy_apple=('りんご飴', '#f0ead9', '#b3241f'), cotton_candy=('わたあめ', '#e98bb0', WHITE), frankfurter=('フランクフルト', '#e3b53a', '#8a1f1a'),
             dango=('だんご', '#4d7a4a', WHITE), ramune=('ラムネ', '#58b4d6', WHITE), headquarters=('大会本部', '#f0ead9', INK), plain=('', RED, WHITE))
# Painted boards over a gate, five blocks wide like the cloth
SIGN = dict(fireworks=('花火大会', '#1d2747', '#ffd876'), festival=('夏祭り', '#8f1f1c', '#fff1cf'), evening=('納涼祭', '#1f4a3d', '#fff1cf'))
FLAG = dict(festival=('夏祭り', RED, WHITE), fireworks=('花火大会', NAVY, '#ffd876'), stalls=('屋台', '#e0a52c', '#7c1f1a'))


def goldfish_bowl():
    """Pictures for the goldfish bowl. Glass: the frill from blue to clear in the upper rows, then the belly with its gleams, tinted below the water line."""
    im = Image.new('RGBA', (16, 16))
    for y, c in enumerate([(38, 92, 190, 235), (58, 124, 214, 205), (104, 170, 232, 160), (168, 212, 242, 112), (214, 236, 246, 84)]):
        for x in range(16): im.putpixel((x, y), c[:3] + (c[3] + (14 if x % 2 else 0),))
    for y in range(5, 16):
        for x in range(16): im.putpixel((x, y), (214, 238, 246, 24) if y < 7 else (112, 186, 224, 62 if y < 15 else 84))
    for x in range(16): im.putpixel((x, 5), (236, 248, 252, 92))
    for x, y, k in ((3, 7, 170), (4, 7, 120), (3, 8, 130), (3, 9, 80), (12, 11, 70)): im.putpixel((x, y), (255, 255, 255, k))
    save('bowl_glass', im)
    dice = random.Random(41)
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16): im.putpixel((x, y), (70, 160, 214, 74) if dice.random() > .12 else (112, 190, 230, 80))
    save('bowl_water', im)
    im = Image.new('RGBA', (16, 16), '#8b8f94')
    tones = ['#ded8c8', '#d0c9b6', '#c2baa6', '#aaa294', '#e6e1d4', '#b98f76', '#8d8478']
    for y in range(16):
        for x in range(16): im.putpixel((x, y), rgb(dice.choice(tones)) + (255,))
    save('pebbles', im)
    im = Image.new('RGBA', (16, 16))
    # Water weed: three stems with leaves in pairs, lighter at the tips.
    for x0, top, lean in ((8, 1, 0), (4, 6, -1), (11, 4, 1)):
        for y in range(top, 16):
            x = x0 + (lean if y < top + 4 else 0); tip = y < top + 3
            im.putpixel((x, y), rgb('#8fd06a' if tip else '#3f8f45') + (255,))
            if y % 2 == top % 2 and y < 15:
                for d in (-1, 1): im.putpixel((x + d, y), rgb('#7cc45c' if tip else '#4fa54e') + (255,))
                if not tip: im.putpixel((x + (2 if y % 4 < 2 else -2), y - 1), rgb('#63b556') + (255,))
    save('waterweed', im)


def bowl_mesh(name):
    """The bowl itself is turned like real glass, so it is a mesh: sixteen sides, a round belly, a narrow neck and a frill."""
    n, v, vt, parts = 16, [], [], {}
    def quad(t, pts, uvs, both=False):
        k = len(v)
        v.extend(pts); vt.extend(uvs); m = len(pts)
        parts.setdefault(t, []).append([k + i + 1 for i in range(m)])
        if both: parts[t].append([k + i + 1 for i in reversed(range(m))])
    def at(r, y, i): a = 2 * math.pi * i / n; return (8 + r * math.sin(a), y, 8 + r * math.cos(a))
    def skin(t, rows, both=False, across=2):
        """Rows from the bottom up: radius, height, texture row, and how far the frill swings."""
        for (r0, y0, t0, w0), (r1, y1, t1, w1) in zip(rows, rows[1:]):
            for i in range(n):
                s0, s1 = (1 if i % 2 else -1), (-1 if i % 2 else 1)
                u0 = i * across % 16; u1 = u0 + across
                quad(t, [at(r0 + w0 * s0, y0 - .5 * w0 * s0, i), at(r0 + w0 * s1, y0 - .5 * w0 * s1, i + 1), at(r1 + w1 * s1, y1 - .5 * w1 * s1, i + 1), at(r1 + w1 * s0, y1 - .5 * w1 * s0, i)],
                     [(u0, t0), (u1, t0), (u1, t1), (u0, t1)], both)
    def disc(t, r, y, up=True, both=False, rise=0):
        for i in range(n):
            pts = [(8, y + rise, 8), at(r, y, i), at(r, y, i + 1)]
            pts = pts if up else [pts[0], pts[2], pts[1]]
            pts.append(pts[2])
            quad(t, pts, [(x, z) for x, _, z in pts], both)
    bed = [(3, .35, 15, 0), (4.5, 1.05, 14, 0), (5.1, 1.75, 13, 0)]
    skin('pebbles', bed); disc('pebbles', 5.1, 1.75, rise=.45); disc('pebbles', 3, .35, False)
    for turn in (20, 110):
        a = math.radians(turn); dx, dz = 2.1 * math.cos(a), 2.1 * math.sin(a)
        quad('waterweed', [(8 - dx, 1.9, 8 - dz), (8 + dx, 1.9, 8 + dz), (8 + dx, 6.9, 8 + dz), (8 - dx, 6.9, 8 - dz)], [(0, 16), (16, 16), (16, 0), (0, 0)], True)
    disc('bowl_water', 4.95, 6.7, both=True)
    skin('bowl_glass', [(3.1, 0, 16, 0), (3.25, .3, 15.5, 0), (4.7, .95, 14, 0), (5.5, 1.9, 12.6, 0), (6, 3.3, 11, 0), (6, 4.6, 9.6, 0), (5.55, 6, 8, 0), (4.7, 7.1, 6.6, 0), (4.2, 7.7, 5.5, 0), (4.25, 8.1, 4.6, .06), (4.9, 8.8, 3, .25), (5.7, 9.4, 1.4, .5), (6.05, 9.6, 0, .6)], True)
    disc('bowl_glass', 3.1, 0, False)
    # Glass over glass over water would hide each other, so the water's colour is in the glass, and what is solid has a layer of its own.
    folder, kids = A / 'models/block', {}
    for kid, layer, own in (('inside', 'cutout', ('pebbles', 'waterweed')), ('glass', 'translucent', ('bowl_water', 'bowl_glass'))):
        file, out, used = f'{name}_{kid}', [], {}
        for t in own:
            out += [f'o {t}', f'usemtl {t}']
            for f in parts[t]: out.append('f ' + ' '.join('%d/%d' % ((used.setdefault(i, len(used) + 1),) * 2) for i in f))
        points = ['v %.5f %.5f %.5f' % tuple(c / 16 for c in v[i - 1]) for i in used] + ['vt %.5f %.5f' % (vt[i - 1][0] / 16, 1 - vt[i - 1][1] / 16) for i in used]
        (folder / f'{file}.obj').write_text('\n'.join([f'mtllib {file}.mtl'] + points + out) + '\n')
        (folder / f'{file}.mtl').write_text('\n'.join(f'newmtl {t}\nKd 1 1 1\nmap_Kd #{t}\n' for t in own))
        pictures = {t: ident('block/fair/' + t) for t in own}
        kids[kid] = dict(parent='minecraft:block/block', loader='neoforge:obj', model=ident(f'models/block/{file}.obj'), flip_v=True, shade_quads=False, ambientocclusion=False,
            render_type='minecraft:' + layer, textures=dict(particle='#' + own[-1], **pictures))
    put(folder / f'{name}.json', dict(parent='minecraft:block/block', loader='neoforge:composite', ambientocclusion=False, textures=dict(particle=ident('block/fair/bowl_glass')), children=kids, item_render_order=list(kids)))


def textures():
    for name, c in CLOTH.items():
        im = Image.new('RGB', (32, 32), WHITE)
        d = ImageDraw.Draw(im)
        if name != 'white':
            for x in (0, 16): d.rectangle([x, 0, x + 7, 31], c)
        else:
            for x in (0, 31): d.line([x, 0, x, 31], '#cfc9bb')
        save('canopy_' + name, grain(im, 4))
        im = Image.new('RGB', (32, 32), c)
        d = ImageDraw.Draw(im)
        for x in range(0, 32, 8): d.rectangle([x, 28, x + 3, 31], WHITE)
        save('cloth_' + name, shaded(grain(im, 4), 4, .06))
        im = Image.new('RGBA', (64, 64))
        d = ImageDraw.Draw(im)
        for x in range(0, 64, 16):
            d.rectangle([x, 0, x + 15, 15], c if x // 16 % 2 else WHITE); d.pieslice([x, 7, x + 15, 22], 0, 180, c if x // 16 % 2 else WHITE)
        if name == 'white': d.line([0, 14, 63, 14], '#cfc9bb')
        save('valance_' + name, grain(im, 4))
    for name, (text, back, ink) in NOREN.items():
        im = Image.new('RGBA', (320, 64), back)
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, 319, 3], INK); d.rectangle([0, 56, 319, 59], ink)
        if text:
            span = min(52 * len(text) + 8, 312)
            words(d, text, (160 - span / 2, 6, 160 + span / 2, 54), ink, 1)
            for x in (8, 288):
                if span < 250: d.rectangle([x + 4, 20, x + 19, 43], ink); d.rectangle([x, 24, x + 23, 39], ink); d.rectangle([x + 4, 24, x + 19, 39], back); d.rectangle([x + 8, 28, x + 15, 35], ink)
        else:
            for x in range(32, 320, 64): d.rectangle([x - 16, 16, x + 15, 47], ink); d.rectangle([x - 12, 20, x + 11, 43], back)
        im = shaded(pixels(im, 4), 15, .05)
        # One square picture for each panel: the game can lose sprites whose width is not a power of two.
        for p in range(5): save(f'noren_{name}_{p}', im.crop((16 * p, 0, 16 * p + 16, 16)))
    for name, (text, back, ink) in SIGN.items():
        im = Image.new('RGBA', (320, 64), back)
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, 319, 63], outline='#3a2618', width=4); d.rectangle([4, 4, 315, 59], outline=ink, width=4)
        words(d, text, (30, 8, 290, 56), ink, 1)
        im = grain(pixels(im, 4), 2)
        for p in range(5): save(f'sign_{name}_{p}', im.crop((16 * p, 0, 16 * p + 16, 16)))
    for name, (text, back, ink) in FLAG.items():
        im = Image.new('RGBA', (64, 128), back)
        d = ImageDraw.Draw(im)
        for y in (0, 120): d.rectangle([0, y, 63, y + 7], ink)
        words(d, text, (6, 10, 58, 118), ink, 1, True)
        im = shaded(pixels(im), 1.5, .05)
        for half, y in (('upper', 0), ('lower', 16)): save(f'nobori_{name}_{half}', im.crop((0, y, 16, y + 16)))
    for c, top in (('pink', '#e2578c'), ('blue', '#3f86cf'), ('yellow', '#efb52f')):
        # A ball of paper flowers with long strips of paper below it
        im = Image.new('RGBA', (32, 32), top)
        d = ImageDraw.Draw(im)
        for _ in range(70):
            x, y = rng.integers(0, 32, 2)
            d.ellipse([x - 2, y - 2, x + 2, y + 2], tuple(int(v) for v in np.clip(np.array(rgb(top)) * rng.uniform(.75, 1.35), 0, 255)))
            d.point((x, y), WHITE)
        save('streamer_ball_' + c, im)
        im = Image.new('RGBA', (32, 64))
        d = ImageDraw.Draw(im)
        for i in range(8):
            tone = (top, WHITE, top, '#ffd76b' if c != 'yellow' else '#e2578c')[i % 4]
            d.rectangle([i * 4, 0, i * 4 + 2, 50 + int(rng.integers(0, 13))], tone)
            for y in range(4 + i % 3 * 3, 50, 11): d.point((i * 4 + 1, y), '#ffffff' if tone != WHITE else top)
        for half, y in (('upper', 0), ('lower', 32)): save(f'streamer_{c}_{half}', im.crop((0, y, 32, y + 32)))
    im = Image.new('RGB', (32, 32), WHITE)
    ImageDraw.Draw(im).rectangle([0, 0, 15, 31], RED)
    ImageDraw.Draw(im).rectangle([0, 0, 31, 1], INK)
    save('red_white', shaded(grain(im, 4), 4, .08))
    im = Image.new('RGB', (32, 32), WHITE)
    ImageDraw.Draw(im).rectangle([0, 0, 15, 31], '#2b6f9e')
    ImageDraw.Draw(im).rectangle([0, 0, 31, 1], INK)
    save('blue_white', shaded(grain(im, 4), 4, .08))
    im = Image.new('RGB', (32, 32), '#f4f6f6')
    d = ImageDraw.Draw(im)
    for y, c in ((23, '#7db7dd'), (27, '#3d86c2'), (30, '#2663a0')):
        d.polygon([(x, y + 1.6 * math.sin(x * .55 + y)) for x in range(33)] + [(32, 33), (0, 33)], c)
    words(d, '氷', (4, 0, 28, 24), RED, 2)
    save('ice_flag', grain(im, 3))
    for name, back, ink, text in (('red', '#e0452e', '#2b1216', '祭'), ('white', '#f8ecce', '#b0261f', '祭'), ('yellow', '#f4bf4e', '#7c1f1a', '縁'), ('name', '#fbf0d6', '#2a2024', '奉納')):
        im = Image.new('RGB', (64, 64), back)
        words(ImageDraw.Draw(im), text, (11, 9, 53, 55) if len(text) < 2 else (18, 6, 46, 58), ink, 1, len(text) > 1)
        x = np.asarray(im).astype(float)
        # Paper glows from a lamp in the middle, between bamboo hoops.
        v, u = np.mgrid[-1:1:64j, -1:1:64j]
        x *= (1.15 - .34 * (u * u * .8 + v * v))[..., None]
        for y in range(0, 64, 5): x[y] *= .84
        x[:5] = x[-5:] = rgb('#231b1a')
        save('lantern_' + name, Image.fromarray(np.clip(x, 0, 255).astype('uint8')))
    im = Image.new('RGB', (32, 32), '#2f69b8')
    d = ImageDraw.Draw(im)
    for i in range(0, 32, 2): d.line([i, 0, i, 31], '#2b61ab')
    for p in ((1, 1), (29, 1), (1, 29), (29, 29)): d.ellipse([*p, p[0] + 2, p[1] + 2], '#c9ced6')
    save('blue_sheet', grain(im, 5))
    for name, back, line in (('pink_sheet', '#f2b6c6', '#d85f86'), ('green_sheet', '#dfe9c4', '#5f9a55')):
        im = Image.new('RGB', (32, 32), back)
        d = ImageDraw.Draw(im, 'RGBA')
        for i in (2, 18):
            d.rectangle([i, 0, i + 7, 31], (*rgb(line), 130)); d.rectangle([0, i, 31, i + 7], (*rgb(line), 130))
        save(name, grain(im, 4))
    im = Image.new('RGB', (32, 32), '#b9a765')
    d = ImageDraw.Draw(im)
    for y in range(0, 32, 2): d.line([0, y, 31, y], '#a99556')
    for x in (0, 1, 30, 31): d.line([x, 0, x, 31], '#4b5a3a')
    save('straw_mat', grain(im, 6, 2))
    plain('steel', '#aeb4b8', 3, sx=3); plain('dark_steel', '#3c3e42', 4, sx=2); plain('black', '#22211f', 3); plain('rubber', '#35373a', 3)
    plain('red_enamel', '#b9302a', 3); plain('blue_enamel', '#2d5f9e', 3); plain('white_enamel', '#e8e9e6', 3); plain('grey_gas', '#8b9294', 3)
    plain('red_felt', '#b3241f', 7); plain('pale_wood', '#c9a774', 5, sx=4); plain('dark_wood', '#5d3f2a', 5, sx=4); plain('bamboo_pole', '#a4a653', 6, sx=1)
    plain('table_top', '#e4e0d4', 4); plain('seat_vinyl', '#3a5f94', 4); plain('pole_wood', '#6b4a30', 7, sx=0); plain('bottle', '#5a2f16', 4)
    plain('glow', '#ffe3a0', 2)
    for name, c in (('crate_yellow', '#e8b62a'), ('crate_red', '#bd3a2c')):
        im = Image.new('RGB', (32, 32), c)
        d = ImageDraw.Draw(im)
        for x in (3, 13, 23): d.rectangle([x, 4, x + 6, 10], tuple(int(v * .55) for v in rgb(c)))
        d.line([0, 15, 31, 15], tuple(int(v * .7) for v in rgb(c)))
        save(name, grain(im, 4))
    plain('green_net', '#3f6f4d', 5); plain('yellow', '#e6b32c', 4); plain('orange', '#e2632a', 3); plain('paper', '#f2ecdc', 3)
    plain('ice', '#b9dcec', 8)
    plain('vinyl', '#4aa3cf', 3)
    im = Image.new('RGBA', (32, 32), (92, 178, 214, 92))
    d = ImageDraw.Draw(im)
    for _ in range(9):
        x, y = rng.integers(0, 32, 2)
        d.arc([x - 5, y - 3, x + 6, y + 4], 200, 330, (222, 244, 250, 120))
    save('water', im)
    goldfish_bowl()
    save('glass', Image.new('RGBA', (16, 16), (205, 232, 238, 58)))
    # Skin and body of the big drum.
    im = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(im)
    d.ellipse([0, 0, 31, 31], '#54321f'); d.ellipse([2, 2, 29, 29], '#eadfc4')
    for i in range(20):
        a = i * math.tau / 20
        d.point((15.5 + 14 * math.cos(a), 15.5 + 14 * math.sin(a)), '#c79b3b')
    for i in range(3):
        a = i * math.tau / 3
        d.chord([10 + 4 * math.cos(a), 10 + 4 * math.sin(a), 20 + 4 * math.cos(a), 20 + 4 * math.sin(a)], math.degrees(a) - 60, math.degrees(a) + 200, '#2b2220')
    save('drum_skin', grain(im, 3))
    im = Image.new('RGB', (32, 32), '#7a3a24')
    d = ImageDraw.Draw(im)
    for x in (0, 1, 30, 31): d.line([x, 0, x, 31], '#d5cbb0')
    for y in range(1, 32, 4): d.point([(2, y), (29, y)], '#c79b3b')
    save('drum_body', grain(im, 5, 2))
    # Notice board: the programme and a picture of a shell.
    im = Image.new('RGB', (32, 32), '#22304f')
    d = ImageDraw.Draw(im)
    words(d, '花火大会', (1, 1, 31, 10), '#ffd876', 0)
    for i in range(16):
        a = i * math.tau / 16
        d.line([11 + 3 * math.cos(a), 20 + 3 * math.sin(a), 11 + 8 * math.cos(a), 20 + 8 * math.sin(a)], ('#ff8f6a', '#8fd0ff')[i % 2])
    for y in range(13, 29, 3): d.line([21, y, 29, y], WHITE)
    save('board', im)
    im = Image.new('RGB', (32, 32), '#e6b32c')
    d = ImageDraw.Draw(im)
    for x in range(-32, 32, 16): d.polygon([(x, 31), (x + 8, 31), (x + 40, 0), (x + 32, 0)], '#26231f')
    save('hazard', grain(im, 4))
    im = Image.new('RGB', (32, 32), '#f6efdd')
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 31, 31], outline='#7b5332', width=2)
    words(d, 'お品書き', (4, 2, 28, 10), RED, 0)
    for y in range(12, 29, 4):
        d.line([5, y, 5 + int(rng.integers(8, 13)), y], INK); d.line([22, y, 26, y], RED)
    save('menu', im)
    # Straw casks of sake with a printed crest, as shrines are given them
    for name, ink in (('sake_red', RED), ('sake_blue', '#23508f')):
        im = Image.new('RGB', (64, 64), '#efe6d0')
        d = ImageDraw.Draw(im)
        for y in range(0, 64, 2): d.line([0, y, 63, y], '#e3d8bd')
        for x in range(0, 64, 8): d.line([x, 0, x + 6, 10], '#c9ae76', 2); d.line([x, 63, x + 6, 53], '#c9ae76', 2)
        d.rectangle([0, 10, 63, 12], '#a98c55'); d.rectangle([0, 51, 63, 53], '#a98c55')
        words(d, '祝' if ink == RED else '寿', (12, 12, 52, 52), ink, 2)
        save(name, grain(im, 5))
    masks()
    # A sheet of sweets in bags, bottles and prizes in front of a rack.
    im = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(im)
    for i in range(6):
        x, y = i % 3 * 11, i // 3 * 16
        d.rounded_rectangle([x, y + 2, x + 9, y + 14], 2, ('#f7b8cf', '#bfe0f5', '#f8e7a0')[(i * 2) % 3], '#fbfbfb')
        d.ellipse([x + 2, y + 5, x + 7, y + 10], ('#e0567f', '#3f8dc9', '#ffffff')[i % 3])
        d.line([x + 3, y + 1, x + 6, y + 1], RED)
    save('candy_bags', im)
    im = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(im)
    for i in range(9):
        x, y = 5 + i % 3 * 11, 5 + i // 3 * 11
        c = ('#d8433a', '#3a77c0', '#e6b32c', '#4a9a5e')[i % 4]
        for k in range(4):
            a = k * math.pi / 2 + i
            d.pieslice([x - 5, y - 5, x + 5, y + 5], math.degrees(a), math.degrees(a) + 48, c if k % 2 else WHITE)
        d.point((x, y), INK)
    save('pinwheels', im)
    # Seen from above on the left, from the side on the right. One row per breed.
    im = Image.new('RGBA', (64, 64))
    d = ImageDraw.Draw(im)
    for row, (c, light, extra) in enumerate((('#e8481f', '#ff9a4a', None), ('#f1e6d8', '#ffffff', '#e8481f'), ('#2b2a30', '#55535e', None))):
        y = row * 16 + 8
        for side in (0, 24):
            fat = 4 if row < 2 else 5
            d.ellipse([side + 1, y - fat + 1, side + 15, y + fat - 1], c)
            d.polygon([(side + 13, y), (side + 23, y - 6), (side + 20, y), (side + 23, y + 6)], c)
            d.ellipse([side + 4, y - 1, side + 11, y + 1], light)
            if side: d.polygon([(side + 6, y - fat + 1), (side + 11, y - fat - 3), (side + 13, y - 2)], c)
            else:
                for s in (-1, 1): d.polygon([(6, y + s * (fat - 1)), (10, y + s * (fat + 3)), (11, y + s * (fat - 1))], light)
            if extra:
                d.ellipse([side + 5, y - 3, side + 9, y], extra); d.ellipse([side + 11, y, side + 15, y + 2], extra)
            for s in ((-1, 1) if not side else (-1,)): d.rectangle([side + 3, y + s * (fat - 1) - (s > 0), side + 4, y + s * (fat - 1) + (s < 0)], '#101010' if row < 2 else '#d9c26a')
    path = A / 'textures/entity/goldfish.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    x = np.asarray(im).astype(float)
    cover = x[..., 3:].reshape(32, 2, 32, 2, 1).mean((1, 3)) / 255
    tint = (x[..., :3] * x[..., 3:] / 255).reshape(32, 2, 32, 2, 3).mean((1, 3)) / np.maximum(cover, 1e-6)
    Image.fromarray(np.concatenate([tint, (cover > .4) * 255.], -1).round().astype('uint8'), 'RGBA').save(path)


def mask(d, x, y, kind, s=1):
    """Festival masks on a 14 pixel square."""
    q = lambda *b: [x + v * s if i % 2 == 0 else y + v * s for i, v in enumerate(b)]
    if kind == 'fox':
        d.polygon(q(1, 0, 4, 4, 9, 4, 12, 0, 13, 8, 7, 13, 6, 13, 0, 8), '#f7f3ea', '#b9ada0')
        d.polygon(q(2, 2, 3, 4, 2, 5), RED); d.polygon(q(11, 2, 10, 4, 11, 5), RED)
        d.line(q(3, 7, 5, 8), INK); d.line(q(10, 7, 8, 8), INK); d.line(q(2, 6, 4, 6), RED); d.line(q(11, 6, 9, 6), RED)
        d.rectangle(q(6, 11, 7, 12), INK); d.line(q(1, 9, 4, 10), RED); d.line(q(12, 9, 9, 10), RED)
    elif kind == 'hyottoko':
        d.ellipse(q(1, 1, 12, 13), '#edc79c', '#9a6c4b')
        d.rectangle(q(1, 1, 12, 3), '#e8e4da'); d.point(q(3, 2, 6, 2, 9, 2), '#3a62a8')
        d.line(q(3, 5, 5, 4), INK); d.line(q(8, 5, 10, 6), INK); d.rectangle(q(4, 6, 5, 6), INK); d.rectangle(q(9, 7, 10, 7), INK)
        d.ellipse(q(4, 9, 7, 12), '#c94a3a', '#7e2a22'); d.point(q(2, 8, 11, 9), '#e08a78')
    else:
        d.ellipse(q(1, 2, 12, 13), '#c22d25', '#6e1512')
        d.polygon(q(2, 3, 1, 0, 4, 2), '#ecd9a0'); d.polygon(q(11, 3, 12, 0, 9, 2), '#ecd9a0')
        d.line(q(3, 5, 5, 6), INK); d.line(q(10, 5, 8, 6), INK); d.rectangle(q(4, 7, 5, 7), '#ffe27a'); d.rectangle(q(8, 7, 9, 7), '#ffe27a')
        d.line(q(4, 10, 9, 10), INK); d.point(q(4, 9, 9, 9), '#ffffff'); d.line(q(6, 8, 7, 8), '#8a1a16')


def masks():
    im = Image.new('RGBA', (32, 32), '#7b5a3c')
    d = ImageDraw.Draw(im)
    for i, k in enumerate(('fox', 'oni', 'hyottoko', 'fox')): mask(d, 1 + i % 2 * 16, 1 + i // 2 * 16, k)
    save('masks', im)


# ---- models ----
MC = lambda s: 'minecraft:block/' + s
TEX = dict(spruce=MC('spruce_planks'), oak=MC('stripped_oak_log'), dark=MC('dark_oak_planks'), iron=MC('iron_block'), gold=MC('gold_block'), log=MC('spruce_log'))


class Model:
    def __init__(self, particle, layer=None):
        self.particle, self.layer, self.parts, self.tex = particle, layer, [], {}

    def box(self, a, b, t, uv=None, only=None, rot=None, shade=True, light=None):
        """Texture for all sides, or one for each. uv applies to every side that gets one."""
        faces = {}
        for f in only or FACES:
            name = t.get(f, t.get('*')) if isinstance(t, dict) else t
            if name is None: continue
            self.tex[name] = TEX.get(name, ident('block/fair/' + name))
            faces[f] = dict(texture='#' + name)
            u = uv.get(f) if isinstance(uv, dict) else uv
            if u: faces[f]['uv'] = u
        part = {'from': list(a), 'to': list(b), 'faces': faces}
        if rot: part['rotation'] = rot
        if not shade: part['shade'] = False
        if light: part['neoforge_data'] = dict(block_light=light, sky_light=light)
        self.parts.append(part)
        return self

    def json(self):
        self.tex.setdefault(self.particle, TEX.get(self.particle, ident('block/fair/' + self.particle)))
        out = dict(parent='minecraft:block/block', textures=dict(self.tex, particle='#' + self.particle))
        if self.layer: out['render_type'] = 'minecraft:' + self.layer
        return dict(out, elements=self.parts)

    def save(self, name):
        put(A / 'models/block' / f'{name}.json', self.json())


FULL = [0, 0, 16, 16]
names, loot, item_parent = {}, [], {}


def turned(name, variants=None):
    """Blockstate with four facings. Variants maps extra properties to a model."""
    out = {}
    for props, model in (variants or {'': name}).items():
        for f, y in TURN:
            key = f'facing={f}' + (',' + props if props else '')
            out[key] = dict(model=ident('block/' + model), **({'y': y} if y else {}))
    put(A / 'blockstates' / f'{name}.json', dict(variants=out))


def block(name, ja, en, model=None, variants=None, item=None):
    names[f'block.{NS}.{name}'] = (ja, en)
    loot.append(name)
    if model: model.save(name)
    turned(name, variants)
    put(A / 'models/item' / f'{name}.json', dict(parent=ident('block/' + (item or name))))


def lantern(m, x, y, z, t, k=1., fine=True):
    """Paper body around the middle, y is the top. Crossed boxes make it round, and a finer one bulges in the middle."""
    r = 4.3 * k
    rings = ((-11.8, -10.4, .68), (-10.4, -8.8, .88), (-8.8, -4.4, 1), (-4.4, -2.8, .88), (-2.8, -1.4, .68)) if fine else ((-11.8, -1.4, .92),)
    for low, high, wide in rings:
        # The picture wraps the body, so every ring shows its own part of it.
        v0, v1 = (16 * (-1.4 - h) / 10.4 for h in (high, low))
        for a, b in ((1, .62), (.62, 1)):
            u = lambda share: [8 - 8 * wide * share, v0, 8 + 8 * wide * share, v1]
            m.box([x - r * wide * a, y + low * k, z - r * wide * b], [x + r * wide * a, y + high * k, z + r * wide * b], t,
                  {'north': u(a), 'south': u(a), 'east': u(b), 'west': u(b), 'up': [1, 3, 3, 5], 'down': [1, 3, 3, 5]}, shade=False, light=14)
    m.box([x - r * .5, y - 1.5 * k, z - r * .5], [x + r * .5, y, z + r * .5], 'black')
    m.box([x - r * .5, y - 12.8 * k, z - r * .5], [x + r * .5, y - 11.7 * k, z + r * .5], 'black')


def bulb(m, x, y, z):
    """Bare bulb in its socket, hanging from y"""
    m.box([x - .1, y - 1, z - .1], [x + .1, y, z + .1], 'black').box([x - .6, y - 2.2, z - .6], [x + .6, y - 1, z + .6], 'dark_steel')
    m.box([x - .95, y - 4.3, z - .95], [x + .95, y - 2.2, z + .95], 'glow', shade=False, light=15)


def lights():
    for c, ja, en in (('red', '赤提灯', 'Red'), ('white', '白提灯', 'White'), ('yellow', '黄提灯', 'Yellow')):
        m = Model('lantern_' + c)
        lantern(m, 8, 14.5, 8, 'lantern_' + c)
        m.box([7.75, 14.5, 7.75], [8.25, 16, 8.25], 'black')
        block(f'{c}_festival_lantern', ja, en + ' Festival Lantern', m)
    for name, ja, en, pair in (('lantern_string', '提灯の連なり', 'String of Lanterns', ('red', 'white')), ('red_lantern_string', '赤提灯の連なり', 'String of Red Lanterns', ('red', 'red')),
                               ('white_lantern_string', '白提灯の連なり', 'String of White Lanterns', ('white', 'white'))):
        m = Model('lantern_' + pair[0])
        m.box([0, 13.6, 7.8], [16, 14, 8.2], 'black')
        for x, c in zip((4, 12), pair): lantern(m, x, 13.6, 8, 'lantern_' + c, .62, False)
        block(name, ja, en, m)
    m = Model('black').box([0, 14.6, 7.85], [16, 14.9, 8.15], 'black')
    for x in (4, 12): bulb(m, x, 14.6, 8)
    block('bulb_string', '裸電球の列', 'String of Bulbs', m)
    m = Model('lantern_white').box([7.2, 0, 7.2], [8.8, 3, 8.8], 'dark_wood')
    lantern(m, 8, 16, 8, 'lantern_white', 1.02)
    block('lantern_pole', '高張提灯', 'Pole Lantern', m)
    # Two rows of donated lanterns in a frame. Side by side and on top of each other they make a wall of light.
    m = Model('lantern_name')
    for y in (7.4, 15.4):
        m.box([0, y, 7.2], [16, y + .6, 8.8], 'dark_wood')
        for x in (4, 12): lantern(m, x, y, 8, 'lantern_name', .58, False)
    for x in (0, 15.4): m.box([x, 0, 7.4], [x + .6, 16, 8.6], 'dark_wood')
    block('lantern_rack', '献灯の提灯棚', 'Rack of Donated Lanterns', m)
    m = Model('steel').box([7, 0, 7], [9, 5, 9], 'steel').box([3, 5, 3], [13, 13, 13], 'white_enamel', shade=False, light=15) \
        .box([4, 4, 4], [12, 5, 12], 'dark_steel').box([4.5, 13, 4.5], [11.5, 14.2, 11.5], 'white_enamel', shade=False, light=15)
    block('floodlight', '投光機', 'Balloon Floodlight', m)


def cloths():
    for c, ja, en in (('red', '赤白', 'Red'), ('blue', '青白', 'Blue'), ('yellow', '黄白', 'Yellow'), ('green', '緑白', 'Green'), ('white', '白', 'White')):
        name, t = f'{c}_canopy', 'canopy_' + c
        parts = []
        for tier, y in enumerate((3.31, 9.94, 13.05)):
            m = Model(t)
            rot = None if tier == 2 else dict(origin=[8, y, 8], axis='x', angle=22.5, rescale=True)
            m.box([0, y - .35, 0], [16, y + .35, 16], t, {f: [0, 0, 16, 1] for f in FACES[:4]}, rot=rot)
            for x in (0, 15.4): m.box([x, y - 1, 0], [x + .6, y - .35, 16], 'steel', rot=rot)
            m.save(f'{name}_{tier}')
            Model('steel').box([7, 0, 7], [9, y, 9], 'steel').save(f'canopy_post_{tier}')
            m = Model('black')
            bulb(m, 8, y + (.2 if tier < 2 else -.3), 8)
            m.save(f'canopy_bulb_{tier}')
            for side, x in (('left', 15.5), ('right', 0)):
                # Cloth hanging down from the edge, seen where the roof ends
                Model(t, 'cutout').box([x, y - 5.4, 0], [x + .5, y - .3, 16], 'valance_' + c, {'east': [0, 0, 16, 6], 'west': [0, 0, 16, 6], 'north': [0, 0, .5, 6], 'south': [0, 0, .5, 6], 'up': [0, 0, .5, 16]},
                    ['east', 'west', 'north', 'south', 'up'], rot=rot).save(f'{name}_{tier}_{side}')
            for f, r in TURN:
                turn = {'y': r} if r else {}
                parts.append(dict(when=dict(facing=f, tier=str(tier)), apply=dict(model=ident(f'block/{name}_{tier}'), **turn)))
                for side in ('left', 'right'): parts.append(dict(when={'facing': f, 'tier': str(tier), side: 'true'}, apply=dict(model=ident(f'block/{name}_{tier}_{side}'), **turn)))
                parts.append(dict(when=dict(facing=f, tier=str(tier), bulb='true'), apply=dict(model=ident(f'block/canopy_bulb_{tier}'), **turn)))
                parts.append(dict(when=dict(facing=f, tier=str(tier), post='true'), apply=dict(model=ident(f'block/canopy_post_{tier}'), **turn)))
        block(name, ja + 'の屋台幕', en + ' Stall Canopy', item=name + '_2')
        put(A / 'blockstates' / f'{name}.json', dict(multipart=parts))
    for w, (text, *_), en in zip(NOREN, NOREN.values(), ('Shaved Ice', 'Takoyaki', 'Yakisoba', 'Ikayaki', 'Karaage', 'Goldfish Scooping', 'Shooting Gallery', 'Masks', 'Candy Apple', 'Cotton Candy', 'Frankfurter', 'Dango', 'Ramune', 'Headquarters', 'Plain')):
        name = w + '_noren'
        for p in range(5):
            t = f'noren_{w}_{p}'
            m = Model(t, 'cutout')
            m.box([0, 1.5, 14.7], [16, 13.6, 15.1], t, {'north': FULL, 'south': [16, 0, 0, 16], **{f: [0, 0, .5, 16] for f in ('east', 'west')}, 'up': [0, 0, 15, .5], 'down': [0, 14, 15, 14.5]})
            m.save(f'{name}_{p}')
        block(name, ('のれん・' + text) if text else 'のれん', f'{en} Noren', variants={f'part={p}': f'{name}_{p}' for p in range(5)}, item=name + '_2')
    m = Model('red_white').box([0, 0, 14.8], [16, 16, 15.3], 'red_white', FULL)
    block('red_white_curtain', '紅白幕', 'Red and White Curtain', m)
    block('blue_white_curtain', '浅葱幕', 'Blue and White Curtain', Model('blue_white').box([0, 0, 14.8], [16, 16, 15.3], 'blue_white', FULL))
    for w, (text, *_), en in zip(SIGN, SIGN.values(), ('Fireworks', 'Summer Festival', 'Evening Festival')):
        name = w + '_sign'
        for p in range(5):
            t = f'sign_{w}_{p}'
            Model(t).box([0, 0, 6.5], [16, 16, 9.5], {'north': t, 'south': t, '*': 'dark_wood'}, {'north': FULL, 'south': FULL}).save(f'{name}_{p}')
        block(name, '大看板・' + text, en + ' Sign', variants={f'part={p}': f'{name}_{p}' for p in range(5)}, item=name + '_2')
    for c, ja, en in (('pink', '桃', 'Pink'), ('blue', '青', 'Blue'), ('yellow', '黄', 'Yellow')):
        name = c + '_streamer'
        m = Model('streamer_ball_' + c, 'cutout')
        m.box([7.8, 13, 7.8], [8.2, 16, 8.2], 'black')
        for a, b in (([3, 4, 4.5], [13, 11.5, 11.5]), ([4.5, 4, 3], [11.5, 11.5, 13]), ([4.5, 2.5, 4.5], [11.5, 13, 11.5])): m.box(a, b, 'streamer_ball_' + c)
        def strips(t, y0, v1):
            for z in (4.6, 11.4): m.box([4, y0, z], [12, y0 + v1, z], t, [0, 0, 16, v1], ['north', 'south'])
            for x in (4.6, 11.4): m.box([x, y0, 4], [x, y0 + v1, 12], t, [0, 0, 16, v1], ['east', 'west'])
        strips(f'streamer_{c}_upper', 0, 4)
        m.save(name + '_upper')
        m = Model(f'streamer_{c}_lower', 'cutout')
        strips(f'streamer_{c}_lower', 0, 16)
        m.save(name + '_lower')
        block(name, '吹き流し・' + ja, en + ' Paper Streamer', variants={'half=lower': name + '_lower', 'half=upper': name + '_upper'}, item=name + '_upper')
    m = Model('ice_flag').box([1, 1.5, 14.8], [15, 15.5, 15.2], 'ice_flag', FULL).box([0, 15.2, 14.5], [16, 16, 15.5], 'bamboo_pole')
    block('ice_flag', '氷旗', 'Ice Flag', m)
    for w, (text, *_), en in zip(FLAG, FLAG.values(), ('Summer Festival', 'Fireworks', 'Food Stalls')):
        name = w + '_nobori'
        for half in ('lower', 'upper'):
            t = f'nobori_{w}_{half}'
            m = Model(t).box([2, 0, 7.5], [3, 16, 8.5], 'white_enamel')
            # The flag ends above the ground, and below the top of its pole.
            low, top = (0, 14.5) if half == 'upper' else (3, 16)
            m.box([3, low, 7.8], [13.5, top, 8.2], t, {'north': [0, 0, 16, 16], 'south': [0, 0, 16, 16], 'east': [0, 0, 1, 16], 'west': [0, 0, 1, 16]}, only=['north', 'south', 'east', 'west'])
            if half == 'upper': m.box([2, 14.5, 7.6], [14, 15.2, 8.4], 'white_enamel')
            else: m.box([.5, 0, 5.5], [4.5, 2, 10.5], 'blue_enamel')
            m.save(f'{name}_{half}')
        block(name, 'のぼり・' + text, en + ' Nobori Flag', variants={'half=lower': name + '_lower', 'half=upper': name + '_upper'}, item=name + '_upper')
    block('blue_sheet', 'ブルーシート', 'Blue Tarp', Model('blue_sheet').box([0, 0, 0], [16, .5, 16], 'blue_sheet'))
    for c, ja, en in (('pink', '桃', 'Pink'), ('green', '緑', 'Green')): block(c + '_sheet', 'レジャーシート・' + ja, en + ' Picnic Sheet', Model(c + '_sheet').box([0, 0, 0], [16, .5, 16], c + '_sheet'))
    block('straw_mat', 'ござ', 'Straw Mat', Model('straw_mat').box([0, 0, 0], [16, 1, 16], 'straw_mat'))


def legs(m, t, x0, z0, x1, z1, y, w=1.5):
    for x in (x0, x1 - w):
        for z in (z0, z1 - w): m.box([x, 0, z], [x + w, y, z + w], t)


def skirt(m, c, y=14):
    m.box([0, 0, .4], [16, y, .9], 'cloth_' + c)
    m.box([0, 0, 15.1], [16, y, 15.6], 'cloth_' + c)
    for x in (.4, 15.1): m.box([x, 0, .9], [x + .5, y, 15.1], 'cloth_' + c)


def stalls():
    block('stall_post', '屋台の柱', 'Stall Post', Model('steel').box([7, 0, 7], [9, 16, 9], 'steel'))
    for c, ja, en in (('red', '屋台の台・赤', 'Red Stall Counter'), ('blue', '屋台の台・青', 'Blue Stall Counter'), ('yellow', '屋台の台・黄', 'Yellow Stall Counter'), ('green', '屋台の台・緑', 'Green Stall Counter')):
        m = Model('pale_wood').box([0, 15, 0], [16, 16, 16], 'pale_wood')
        skirt(m, c, 15)
        block(f'{c}_stall_counter', ja, en, m)
    m = Model('pale_wood').box([0, 14.5, 0], [16, 16, 16], 'pale_wood').box([0, 4, 1], [16, 5, 15], 'pale_wood')
    legs(m, 'pale_wood', 0, .5, 16, 15.5, 14.5, 2)
    block('wooden_stall_counter', '屋台の台・木', 'Wooden Stall Counter', m)
    m = Model('paper').box([0, 15, 1], [16, 16, 15], 'table_top')
    for x in (1, 14): m.box([x, 0, 2], [x + 1, 15, 3], 'steel').box([x, 0, 13], [x + 1, 15, 14], 'steel').box([x, 4, 3], [x + 1, 5, 13], 'steel')
    block('folding_table', '長机', 'Folding Table', m)
    m = Model('menu')
    for z, f in ((5.5, 'north'), (10, 'south')):
        m.box([2, 1, z], [14, 15.5, z + .5], {f: 'menu', '*': 'dark_wood'}, {f: FULL})
        for x in (2, 13.2): m.box([x, 0, z], [x + .8, 1, z + .5], 'dark_wood')
    m.box([1.6, 15.5, 5.2], [14.4, 16, 10.8], 'dark_wood')
    block('menu_board', 'お品書きの立て看板', 'Menu Board', m)
    m = Model('crate_yellow')
    for y, t in ((0, 'crate_yellow'), (8, 'crate_red')):
        for a, b in (([1, y, 2], [15, y + 7.6, 3]), ([1, y, 13], [15, y + 7.6, 14]), ([1, y, 3], [2, y + 7.6, 13]), ([14, y, 3], [15, y + 7.6, 13])):
            m.box(a, b, t, {f: [0, 0, 16, 8] for f in FACES[:4]})
        m.box([2, y, 3], [14, y + .8, 13], t)
    for i in range(12):
        x, z = 3.6 + i % 4 * 2.9, 4.8 + i // 4 * 3.2
        m.box([x - .8, 8.8, z - .8], [x + .8, 14, z + .8], 'bottle').box([x - .4, 14, z - .4], [x + .4, 15.8, z + .4], 'bottle').box([x - .5, 15.4, z - .5], [x + .5, 16, z + .5], 'gold')
    block('drink_crates', '飲み物のケース', 'Drink Crates', m)
    m = Model('pale_wood').box([1, 0, 3], [15, 3, 13], 'pale_wood')
    for i, (x, z) in enumerate((x, z) for z in (5, 8, 11) for x in (3.5, 6.5, 9.5, 12.5)):
        m.box([x - .25, 3, z - .25], [x + .25, 6, z + .25], 'paper').box([x - 1.2, 5.5, z - 1.2], [x + 1.2, 8, z + 1.2], 'red_enamel')
    block('candy_apple_stand', 'りんご飴の台', 'Candy Apple Stand', m)
    m = Model('pale_wood', 'cutout')
    for x in (1, 14): m.box([x, 0, 7], [x + 1, 16, 9], 'pale_wood')
    m.box([1, 15, 7], [15, 16, 9], 'pale_wood').box([1, 0, 5], [15, 1, 11], 'pale_wood')
    m.box([1.5, 1, 6.4], [14.5, 15, 6.4], 'candy_bags', FULL, ['north', 'south']).box([1.5, 1, 9.6], [14.5, 15, 9.6], 'candy_bags', FULL, ['north', 'south'])
    block('cotton_candy_rack', '綿あめの袋掛け', 'Cotton Candy Rack', m)
    m = Model('masks').box([0, 0, 12], [16, 16, 14], {'north': 'masks', '*': 'dark_wood'}, {'north': FULL})
    block('mask_rack', 'お面の棚', 'Mask Rack', m)
    m = Model('pale_wood', 'cutout')
    for y in (5, 10, 15): m.box([0, y, 8.2], [16, y + .7, 9], 'pale_wood')
    for x in (0, 15): m.box([x, 0, 8], [x + 1, 16, 9.2], 'pale_wood')
    m.box([0, 0, 7.6], [16, 16, 7.6], 'pinwheels', FULL, ['north', 'south'])
    block('pinwheel_rack', '風車の棚', 'Pinwheel Rack', m)
    m = Model('blue_enamel')
    for a, b in (([1, 0, 1], [15, 6, 2]), ([1, 0, 14], [15, 6, 15]), ([1, 0, 2], [2, 6, 14]), ([14, 0, 2], [15, 6, 14])): m.box(a, b, 'blue_enamel')
    m.box([2, 0, 2], [14, 4.5, 14], 'ice')
    for i in range(9):
        x, z = 4.2 + i % 3 * 3.8, 4.2 + i // 3 * 3.8
        m.box([x - .9, 3, z - .9], [x + .9, 8, z + .9], ('vinyl', 'glass_green')[0]).box([x - .5, 8, z - .5], [x + .5, 10, z + .5], 'vinyl').box([x - .7, 10, z - .7], [x + .7, 10.8, z + .7], ('red_enamel', 'white_enamel', 'blue_enamel')[i % 3])
    block('ramune_tub', 'ラムネの氷水桶', 'Ramune Tub', m)


def square():
    m = Model('drum_body', 'cutout')
    # Barrel lying on its stand, skins to the front and back.
    skin = {'north': 'drum_skin', 'south': 'drum_skin'}
    m.box([1.5, 3, 3], [14.5, 16, 13], {'east': 'drum_body', 'west': 'drum_body', 'up': 'drum_body', 'down': 'drum_body'}, {f: ([0, 0, 16, 16]) for f in ('east', 'west')}, ['east', 'west'])
    m.parts.clear()
    for a, b in (([4.5, 3, 3], [11.5, 16, 13]), ([1.5, 6, 3], [14.5, 13, 13]), ([2.8, 4.3, 3], [13.2, 14.7, 13])):
        m.box(a, b, 'drum_body', {'up': [0, 0, 16, 16], 'down': [0, 0, 16, 16], 'east': [0, 0, 16, 16], 'west': [0, 0, 16, 16]}, ['up', 'down', 'east', 'west'])
        for z, f in ((3, 'north'), (13, 'south')):
            u = [(a[0] - 1.5) / 13 * 16, (16 - b[1]) / 13 * 16, (b[0] - 1.5) / 13 * 16, (16 - a[1]) / 13 * 16]
            m.box([a[0], a[1], z], [b[0], b[1], z], 'drum_skin', u, [f])
    for x in (1, 12): m.box([x, 0, 3], [x + 3, 4.5, 13], 'dark_wood')
    m.box([1, 0, 5], [15, 2, 6.5], 'dark_wood').box([1, 0, 9.5], [15, 2, 11], 'dark_wood')
    for y in (4, 4): m.box([4, 2, 4], [12, 3, 12], 'dark_wood')
    block('taiko', '和太鼓', 'Taiko Drum', m)
    m = Model('red_white').box([5.5, 0, 5.5], [10.5, 16, 10.5], {'*': 'red_white', 'up': 'pale_wood', 'down': 'pale_wood'}, {f: [i * 4, 0, i * 4 + 8, 16] for i, f in enumerate(('north', 'east'))} | {'south': [0, 0, 8, 16], 'west': [4, 0, 12, 16]})
    block('yagura_post', '櫓の柱', 'Yagura Post', m)
    m = Model('red_enamel').box([0, 11.5, 0], [16, 13.5, 2], 'red_enamel').box([0, 5, .4], [16, 6.5, 1.6], 'red_enamel')
    for x in (0, 7, 14): m.box([x, 0, 0], [x + 2, 12, 2], 'red_enamel')
    m.box([7.2, 13.5, .2], [8.8, 14.5, 1.8], 'gold')
    block('yagura_railing', '櫓の手すり', 'Yagura Railing', m)
    m = Model('red_felt').box([0, 5.5, 2], [16, 6.6, 14], 'red_felt').box([0, 3.6, 1.8], [16, 5.8, 2.2], 'red_felt').box([0, 3.6, 13.8], [16, 5.8, 14.2], 'red_felt')
    legs(m, 'pale_wood', 1, 3, 15, 13, 5.5, 1.8)
    block('festival_bench', '縁台', 'Festival Bench', m)
    m = Model('blue_enamel').box([0, 7, 4], [16, 8, 12], 'blue_enamel')
    for x in (1, 13.5): m.box([x, 0, 5], [x + 1.2, 7, 6.2], 'steel').box([x, 0, 9.8], [x + 1.2, 7, 11], 'steel').box([x, 0, 4], [x + 1.2, .8, 12], 'steel')
    block('spectator_bench', '観覧席の長いす', 'Spectator Bench', m)
    m = Model('blue_enamel').box([2.5, 7.4, 3], [13.5, 8.2, 12], 'seat_vinyl').box([2.5, 11, 12.4], [13.5, 16, 13.2], 'seat_vinyl')
    for x in (2, 13): m.box([x, 0, 11.6], [x + 1, 16, 12.4], 'steel').box([x, 0, 3.4], [x + 1, 7.4, 4.2], 'steel').box([x, 0, 3.4], [x + 1, .8, 12.4], 'steel')
    block('folding_chair', 'パイプ椅子', 'Folding Chair', m)
    m = Model('dark_wood').box([6.2, 0, 6.2], [9.8, 16, 9.8], 'pole_wood', {f: [0, 0, 4, 16] for f in FACES[:4]})
    block('festival_pole', '祭りの柱', 'Festival Pole', m)
    m = Model('sake_red')
    for a, b in ((1, 3), (3, 1)):
        m.box([a, 0, b], [16 - a, 15, 16 - b], {'north': 'sake_red', 'south': 'sake_red', 'east': 'sake_blue', 'west': 'sake_blue', '*': 'paper'}, {f: [a, 0, 16 - a, 16] if f in ('north', 'south') else [b, 0, 16 - b, 16] for f in FACES[:4]})
    m.box([2, 15, 3.5], [14, 15.6, 12.5], 'pale_wood')
    block('sake_cask', '菰樽', 'Sake Cask', m)
    m = Model('bamboo_pole')
    for x in (0, 4, 8, 12): m.box([x + 1, 0, 7.3], [x + 2.5, 16, 8.7], 'bamboo_pole')
    for y in (3, 11): m.box([0, y, 6.4], [16, y + 1.3, 7.4], 'bamboo_pole')
    for x in (0, 4, 8, 12): m.box([x + .8, 3.2, 6.2], [x + 2.7, 4.1, 8.9], 'black')
    block('bamboo_lattice', '竹垣', 'Bamboo Lattice', m)
    m = Model('pale_wood').box([1, 4, 7.2], [15, 15, 8.6], {'north': 'board', '*': 'pale_wood'}, {'north': FULL}).box([0, 15, 6.4], [16, 16, 9.4], 'dark_wood')
    for x in (1.5, 13): m.box([x, 0, 7.4], [x + 1.5, 4, 8.4], 'pale_wood')
    block('festival_board', '催しの案内板', 'Festival Notice Board', m)
    m = Model('green_net')
    for x, c in ((1, 'blue_enamel'), (6, 'green_net'), (11, 'orange')): m.box([x, 0, 4], [x + 4.4, 12, 12], 'white_enamel').box([x, 12, 3.7], [x + 4.4, 13.6, 12.3], c).box([x + 1, 8.5, 3.9], [x + 3.4, 10, 4], 'black')
    block('trash_bins', '分別ごみ箱', 'Sorted Trash Bins', m)


def staff():
    m = Model('hazard').box([0, 11, 7], [16, 13.6, 8.6], 'hazard').box([0, 5.5, 7], [16, 7.5, 8.6], 'hazard')
    for x in (1, 13.6): m.box([x, 0, 5.2], [x + 1.4, 13, 6.6], 'orange').box([x, 0, 9.2], [x + 1.4, 13, 10.6], 'orange')
    block('barricade', '立入禁止柵', 'Barricade', m)
    m = Model('orange').box([4, 0, 4], [12, 1, 12], 'rubber')
    for y, r, t in ((1, 2.8, 'orange'), (4, 2.2, 'white_enamel'), (6.5, 1.7, 'orange'), (9, 1.1, 'white_enamel'), (10.5, .8, 'orange')): m.box([8 - r, y, 8 - r], [8 + r, y + 3 if y < 10 else 12, 8 + r], t)
    block('traffic_cone', 'カラーコーン', 'Traffic Cone', m)
    m = Model('steel').box([7, 0, 7], [9, 16, 9], 'steel')
    for z, a, b in ((4, 3, 13), (5.4, 4.5, 11.5)): m.box([a, 7 + (a - 3), z], [b, 15 - (a - 3), z + 1.4], 'grey_gas' if a == 3 else 'steel')
    m.box([6, 9.5, 6.8], [10, 12.5, 12], 'grey_gas')
    block('loudspeaker', '会場スピーカー', 'Loudspeaker', m)
    m = Model('yellow').box([1, 1.5, 4], [15, 10, 12], 'yellow').box([2, 3, 3.8], [8, 8.5, 4], 'dark_steel').box([9.5, 5, 3.8], [13.5, 8.5, 4], 'white_enamel').box([0, 0, 3], [16, 1.5, 4], 'dark_steel').box([0, 0, 12], [16, 1.5, 13], 'dark_steel')
    m.box([2, 10, 7.4], [14, 11.6, 8.6], 'dark_steel').box([12, 10, 9], [13.5, 12, 10.5], 'steel')
    block('generator', '発電機', 'Portable Generator', m)
    m = Model('grey_gas').box([4.5, 0, 4.5], [11.5, 11, 11.5], 'grey_gas').box([5.3, 11, 5.3], [10.7, 12.3, 10.7], 'grey_gas').box([7, 12.3, 7], [9, 14, 9], 'gold').box([6, 13.2, 7.5], [10, 14, 8.5], 'red_enamel').box([4.4, 5, 4.4], [11.6, 6.5, 11.6], 'red_enamel')
    block('gas_cylinder', 'プロパンガスのボンベ', 'Gas Cylinder', m)
    m = Model('blue_enamel').box([1, 0, 3.5], [15, 7.5, 12.5], 'blue_enamel').box([.7, 7.5, 3.2], [15.3, 9.5, 12.8], 'white_enamel').box([6, 5.8, 3.1], [10, 8.4, 3.5], 'steel')
    block('cooler_box', 'クーラーボックス', 'Cooler Box', m)
    m = Model('red_enamel').box([0, 0, 5], [1.5, 14, 11], 'dark_wood').box([14.5, 0, 5], [16, 14, 11], 'dark_wood').box([1.5, 5, 5], [14.5, 6, 11], 'dark_wood').box([1.5, 0, 5], [14.5, 1, 11], 'dark_wood')
    for y in (1, 6):
        for x in (2, 6, 10): m.box([x, y, 6], [x + 3.6, y + 4, 10], {'*': 'red_enamel', 'up': 'water_blue'})
    m.box([1.5, 11.5, 6], [14.5, 13.5, 6.6], 'red_enamel')
    block('fire_buckets', '消火用水バケツ', 'Fire Buckets', m)
    m = Model('dark_wood')
    for y in (2, 9): m.box([0, y, 3.4], [16, y + 1.5, 4.6], 'pale_wood').box([0, y, 11.4], [16, y + 1.5, 12.6], 'pale_wood')
    for i, x in enumerate((.6, 5.8, 11)): m.box([x, 0, 5.6], [x + 4.4, 13.5, 10.4], {'*': 'dark_steel', 'up': 'black'}).box([x - .1, 12, 5.5], [x + 4.5, 12.8, 10.5], 'red_enamel')
    block('tube_rack', '打ち上げ筒の列', 'Row of Launch Tubes', m)


def games():
    # Tank: floor and water everywhere, a wall only where no other tank follows.
    name = 'goldfish_tank'
    Model('vinyl', 'translucent').box([0, 0, 0], [16, 1.5, 16], 'vinyl').box([0, 1.5, 0], [16, 8, 16], 'water', only=['up']).save(name + '_water')
    Model('vinyl').box([0, 0, 0], [16, 10, 1.4], {'*': 'vinyl', 'up': 'white_enamel'}).save(name + '_wall')
    m = Model('vinyl', 'translucent').box([0, 0, 0], [16, 1.5, 16], 'vinyl').box([1, 1.5, 1], [15, 8, 15], 'water', only=['up'])
    for a, b in (([0, 0, 0], [16, 10, 1.4]), ([0, 0, 14.6], [16, 10, 16]), ([0, 0, 1.4], [1.4, 10, 14.6]), ([14.6, 0, 1.4], [16, 10, 14.6])): m.box(a, b, {'*': 'vinyl', 'up': 'white_enamel'})
    m.save(name)
    names[f'block.{NS}.{name}'] = ('金魚すくいの水槽', 'Goldfish Tank'); loot.append(name)
    put(A / 'models/item' / f'{name}.json', dict(parent=ident('block/' + name)))
    put(A / 'blockstates' / f'{name}.json', dict(multipart=[dict(apply=dict(model=ident(f'block/{name}_water')))] +
        [dict(when={f: 'false'}, apply=dict(model=ident(f'block/{name}_wall'), **({'y': y} if y else {}))) for f, y in TURN]))
    name = 'goldfish_bowl'
    bowl_mesh(name)
    names[f'block.{NS}.{name}'] = ('金魚鉢', 'Goldfish Bowl'); loot.append(name)
    put(A / 'models/item' / f'{name}.json', dict(parent=ident('block/' + name)))
    put(A / 'blockstates' / f'{name}.json', dict(variants={'': dict(model=ident('block/' + name))}))
    m = Model('red_felt').box([0, 0, 0], [16, 4, 5.3], 'red_felt').box([0, 0, 5.3], [16, 9, 10.6], 'red_felt').box([0, 0, 10.6], [16, 14, 16], 'red_felt')
    for y, z in ((3.5, 0), (8.5, 5.3), (13.5, 10.6)): m.box([0, y, z - .15], [16, y + .5, z], 'gold')
    block('prize_shelf', '射的の景品棚', 'Prize Shelf', m)


def art(name, paint, handheld=False, head=False):
    """Paints on 16 pixels and draws the dark outline that the other items have."""
    im = Image.new('RGBA', (16, 16))
    paint(ImageDraw.Draw(im))
    x = np.asarray(im).copy()
    solid = x[..., 3] > 0
    edge = np.zeros_like(solid)
    for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        s = np.zeros_like(solid)
        s[max(0, dy):16 + min(0, dy), max(0, dx):16 + min(0, dx)] = solid[max(0, -dy):16 - max(0, dy), max(0, -dx):16 - max(0, dx)]
        edge |= s
    edge &= ~solid
    x[edge] = (*rgb('#321f21'), 255)
    save(name, Image.fromarray(x), 'item')
    model = dict(parent='minecraft:item/' + ('handheld' if handheld else 'generated'), textures=dict(layer0=ident('item/' + name)))
    if head: model['display'] = dict(head=dict(rotation=[0, 180, 0], translation=[0, -7.5, -7.2], scale=[.95, .95, .95]))
    put(A / 'models/item' / f'{name}.json', model)


def items():
    say = lambda name, ja, en: names.__setitem__(f'item.{NS}.{name}', (ja, en))
    def poi(d):
        d.line([(1, 14), (5, 10)], '#d64a5e', 2); d.ellipse([4, 1, 14, 11], '#d64a5e'); d.ellipse([5, 2, 13, 10], '#fbf7ec'); d.point([(8, 4), (10, 7), (7, 7), (11, 5)], '#e6dfcc')
    art('poi', poi, True); say('poi', 'ポイ', 'Paper Scoop')
    for name, c, light, ja, en in (('red', '#e8481f', '#ffb06a', '金魚（小赤）', 'Goldfish'), ('calico', '#f3e9dc', '#e8481f', '金魚（更紗）', 'Calico Goldfish'), ('popeye', '#2d2c33', '#6d6a78', '金魚（黒出目金）', 'Black Telescope Goldfish')):
        def bag(d):
            d.line([(7, 0), (8, 3)], RED); d.polygon([(5, 2), (10, 2), (8, 4), (7, 4)], '#d9eef2'); d.ellipse([2, 4, 13, 14], '#a9dcea'); d.arc([3, 5, 12, 13], 150, 260, '#f4fdff')
            d.ellipse([4, 8, 9, 11], c); d.polygon([(8, 9), (12, 7), (11, 9), (12, 12)], c); d.point([(6, 9), (7, 10)], light); d.point((5, 9), '#111111' if name != 'popeye' else '#e8d27a')
        art('goldfish_' + name, bag); say('goldfish_' + name, ja, en)

    def rifle(d):
        d.line([(14, 1), (7, 8)], '#4b4d52', 2); d.line([(14, 1), (9, 6)], '#8d9196'); d.line([(8, 7), (5, 10)], '#8a5630', 2); d.polygon([(6, 9), (1, 12), (2, 15), (4, 14), (8, 10)], '#8a5630'); d.line([(3, 12), (6, 10)], '#c08a52'); d.line([(8, 10), (9, 12)], '#8d9196'); d.point([(15, 0)], '#d2aa72')
    art('cork_rifle', rifle, True); say('cork_rifle', 'コルク銃', 'Cork Rifle')

    def cork(d): d.polygon([(5, 4), (10, 4), (11, 11), (4, 11)], '#c99a62'); d.ellipse([5, 3, 10, 5], '#e6c08a'); d.point([(6, 7), (9, 9), (8, 6), (6, 10)], '#8f6236')
    art('cork', cork); say('cork', 'コルク弾', 'Cork')
    for k, ja, en in (('fox', '狐のお面', 'Fox Mask'), ('hyottoko', 'ひょっとこのお面', 'Hyottoko Mask'), ('oni', '鬼のお面', 'Oni Mask')):
        art(k + '_mask', lambda d: mask(d, 1, 1, k), head=True); say(k + '_mask', ja, en)

    def wheel(d):
        d.line([(1, 14), (8, 7)], '#d9bd84')
        for i, c in enumerate(('#d8433a', '#f4d34a', '#3a77c0', '#f6f1e6')):
            a = i * math.pi / 2 + .4
            d.polygon([(9, 6), (9 + 6 * math.cos(a), 6 + 6 * math.sin(a)), (9 + 5 * math.cos(a + .8), 6 + 5 * math.sin(a + .8))], c)
        d.point((9, 6), '#222222')
    art('pinwheel', wheel, True); say('pinwheel', '風車', 'Pinwheel')

    def fan(d): d.line([(2, 14), (6, 10)], '#d9bd84', 2); d.ellipse([4, 1, 14, 11], '#f4efe2'); d.pieslice([5, 2, 13, 10], 200, 340, '#3a77c0'); d.ellipse([7, 6, 11, 9], RED); d.point([(6, 9), (12, 9)], '#3a77c0')
    art('festival_fan', fan, True); say('festival_fan', 'うちわ', 'Festival Fan')

    def remote(d):
        d.rounded_rectangle([3, 4, 12, 14], 1, '#3c3f47'); d.line([(4, 5), (11, 5)], '#6b707b'); d.line([(11, 4), (13, 0)], '#b9bec4'); d.rectangle([5, 6, 10, 7], '#8fe0a0')
        d.ellipse([5, 9, 10, 13], '#c22d25'); d.point((7, 10), '#ff9a8c')
    art('remote_igniter', remote); say('remote_igniter', '遠隔点火器', 'Remote Igniter')


# ---- villagers ----

JOBS = [('pyrotechnician', '花火師', 'Pyrotechnician', '#22315c', '#c4342b', None), ('shaved_ice_seller', 'かき氷屋', 'Shaved Ice Seller', '#3f8ecb', '#f3f6f6', '#f3f6f6'),
        ('takoyaki_cook', 'たこ焼き屋', 'Takoyaki Cook', '#b92f28', '#f3ead8', '#2a2024'), ('yakisoba_cook', '焼きそば屋', 'Yakisoba Cook', '#d99a26', '#7c1f1a', '#f3ead8'),
        ('squid_griller', 'いか焼き屋', 'Squid Griller', '#2c4a7c', '#f3ead8', '#30343c'), ('karaage_cook', '唐揚げ屋', 'Karaage Cook', '#cf6a24', '#f3ead8', '#f3ead8'),
        ('goldfish_keeper', '金魚すくい屋', 'Goldfish Stall Keeper', '#d5534a', '#ffffff', None), ('shooting_keeper', '射的屋', 'Shooting Gallery Keeper', '#2f7a4c', '#f3ead8', None)]


def villagers():
    for name, ja, en, coat, trim, apron in JOBS:
        im = Image.new('RGBA', (64, 64))
        d = ImageDraw.Draw(im)
        # Short festival coat over the robe: sides, front with lapels, back with a crest.
        for x0, x1, y0, y1 in ((0, 28, 44, 57), (6, 14, 38, 44)): d.rectangle([x0, y0, x1 - 1, y1 - 1], coat)
        d.rectangle([0, 55, 27, 55], trim)
        for x in (6, 7, 12, 13): d.line([x, 44, x, 56], trim)
        d.rectangle([8, 44, 11, 56], '#f0e8d6'); d.rectangle([6, 50, 13, 51], '#2a2024')
        d.ellipse([21, 46, 26, 51], None, trim); d.point([(23, 48), (24, 49)], trim)
        if apron: d.rectangle([7, 52, 12, 61], apron); d.line([7, 52, 12, 52], '#8a8478')
        # Sleeves of loose and of crossed arms.
        d.rectangle([44, 22, 59, 37], coat); d.rectangle([44, 32, 59, 32], trim)
        d.rectangle([40, 38, 63, 45], coat)
        im = grain(im, 4)
        x = np.asarray(im).copy(); x[..., 3] = np.where(x[..., 3] > 0, 255, 0); im = Image.fromarray(x)
        d = ImageDraw.Draw(im)
        # Twisted headband, tied over the forehead.
        band = '#f6f2e8' if name != 'pyrotechnician' else '#c4342b'
        for x in range(32, 64): d.line([x, 10, x, 11], band if (x // 2) % 2 else '#d3cbb8' if band != '#c4342b' else '#f6f2e8')
        d.rectangle([43, 9, 45, 12], band)
        for who in ('villager', 'zombie_villager'):
            path = A / 'textures/entity' / who / 'profession' / f'{name}.png'
            path.parent.mkdir(parents=True, exist_ok=True)
            im.save(path)
            path.with_suffix('.png.mcmeta').write_text('{"villager":{"hat":"full"}}\n')
        names[f'entity.minecraft.villager.{NS}.{name}'] = (ja, en)


# ---- data ----

def craft(name, pattern, count=1, **keys):
    def key(v): return dict(tag=v[1:]) if v[0] == '#' else dict(item=v if ':' in v else 'minecraft:' + v)
    put(D / 'recipe' / f'{name}.json', dict(type='minecraft:crafting_shaped', pattern=pattern, key={k: key(v) for k, v in keys.items()}, result=dict(id=ident(name), count=count)))


def mix(name, count, *parts):
    put(D / 'recipe' / f'{name}.json', dict(type='minecraft:crafting_shapeless', ingredients=[dict(tag=v[1:]) if v[0] == '#' else dict(item=v if ':' in v else 'minecraft:' + v) for v in parts], result=dict(id=ident(name), count=count)))


def recipes():
    planks, slabs = '#minecraft:planks', '#minecraft:wooden_slabs'
    for c in ('red', 'white', 'yellow'): craft(f'{c}_festival_lantern', ['PBP', 'PTP', 'PDP'], 4, P='paper', B='bamboo', T='torch', D=c + '_dye')
    craft('lantern_string', ['SSS', 'LWL'], 4, S='string', L=ident('red_festival_lantern'), W=ident('white_festival_lantern'))
    for c in ('red', 'white'): craft(c + '_lantern_string', ['SSS', 'LLL'], 6, S='string', L=ident(c + '_festival_lantern'))
    craft('bulb_string', ['SSS', 'GTG'], 6, S='string', G='glass_pane', T='glowstone_dust')
    craft('lantern_rack', ['SSS', 'LLL', 'SSS'], 2, S='stick', L=ident('white_festival_lantern'))
    for w, dye in (('fireworks', 'blue'), ('festival', 'red'), ('evening', 'green')): craft(w + '_sign', ['PPP', 'GDG', 'PPP'], 5, P=planks, G='yellow_dye', D=dye + '_dye')
    for c in ('pink', 'blue', 'yellow'): craft(c + '_streamer', ['S', 'D', 'P'], 2, S='string', D=c + '_dye', P='paper')
    craft('lantern_pole', ['L', 'S', 'S'], 1, L=ident('white_festival_lantern'), S='stick')
    craft('floodlight', ['GWG', 'WLW', ' I '], 1, G='glass', W='white_wool', L='glowstone', I='iron_ingot')
    for c in ('red', 'blue', 'yellow', 'green'): craft(f'{c}_canopy', ['CWC', 'SSS'], 6, C=c + '_wool', W='white_wool', S='stick')
    craft('white_canopy', ['WWW', 'SSS'], 6, W='white_wool', S='stick')
    for w, dye in dict(shaved_ice='light_blue_dye', takoyaki='red_dye', yakisoba='yellow_dye', ikayaki='blue_dye', karaage='orange_dye', goldfish='pink_dye', shooting='green_dye', masks='magenta_dye', headquarters='black_dye', candy_apple='red_wool', cotton_candy='pink_wool',
                       frankfurter='brown_dye', dango='lime_dye', ramune='cyan_dye').items():
        mix(w + '_noren', 5, *[ident('plain_noren')] * 5, dye, 'paper')
    craft('plain_noren', ['SSS', 'RWR'], 5, S='stick', R='red_wool', W='white_wool')
    craft('red_white_curtain', ['RWR', 'RWR'], 8, R='red_wool', W='white_wool')
    craft('blue_white_curtain', ['BWB', 'BWB'], 8, B='light_blue_wool', W='white_wool')
    for c in ('pink', 'green'): craft(c + '_sheet', ['CC'], 6, C=c + '_carpet')
    craft('folding_table', ['SSS', 'N N', 'N N'], 2, S=slabs, N='iron_nugget'); craft('folding_chair', ['N  ', 'NBN', 'N N'], 2, N='iron_nugget', B='blue_dye')
    craft('menu_board', [' S ', 'PIP', 'S S'], 1, S='stick', P='paper', I='ink_sac'); craft('drink_crates', ['GGG', 'PYP', 'PPP'], 2, G='glass_bottle', P=planks, Y='yellow_dye')
    craft('festival_pole', ['L', 'L'], 6, L='#minecraft:logs'); craft('sake_cask', ['WSW', 'WBW', 'WSW'], 2, W='wheat', S='string', B='barrel')
    craft('ice_flag', ['S', 'W', 'D'], 1, S='stick', W='white_wool', D='red_dye')
    for w, dye in (('festival', 'red'), ('fireworks', 'blue'), ('stalls', 'yellow')): craft(w + '_nobori', ['SW', 'SW', 'S '], 2, S='stick', W=dye + '_wool')
    craft('blue_sheet', ['CC'], 6, C='blue_carpet'); craft('straw_mat', ['WW'], 3, W='wheat')
    craft('stall_post', ['N', 'N', 'N'], 4, N='iron_nugget')
    for c in ('red', 'blue', 'yellow', 'green'): craft(f'{c}_stall_counter', ['SSS', 'CPC'], 3, S=slabs, C=c + '_carpet', P=planks)
    craft('wooden_stall_counter', ['SSS', 'T T', 'SSS'], 3, S=slabs, T='stick')
    craft('candy_apple_stand', ['AAA', 'SSS'], 1, A=food('candy_apple'), S=slabs)
    craft('cotton_candy_rack', ['TTT', 'CCC', 'S S'], 1, T='stick', C=food('cotton_candy'), S=slabs)
    craft('mask_rack', ['PPP', 'PDP', 'SSS'], 1, P='paper', D='red_dye', S=slabs)
    craft('pinwheel_rack', ['WWW', 'S S', 'S S'], 1, W=ident('pinwheel'), S='stick')
    craft('ramune_tub', ['RRR', 'NIN', 'NNN'], 1, R=food('ramune'), I='ice', N='iron_nugget')
    craft('taiko', ['LPL', 'PNP', 'S S'], 1, L='leather', P=planks, N='note_block', S='stick')
    craft('yagura_post', ['RWR'], 6, R='red_dye', W='#minecraft:logs'); craft('yagura_railing', ['SSS', 'SRS'], 6, S='stick', R='red_dye')
    craft('festival_bench', ['CCC', 'SSS'], 3, C='red_carpet', S=slabs); craft('spectator_bench', ['SSS', 'N N'], 3, S=slabs, N='iron_nugget')
    craft('bamboo_lattice', ['BBB', 'SSS', 'BBB'], 6, B='bamboo', S='string'); craft('festival_board', ['SSS', 'PPP', 'T T'], 1, S=slabs, P='paper', T='stick')
    craft('trash_bins', ['N N', 'NNN'], 1, N='iron_ingot')
    craft('barricade', ['YBY', 'S S'], 4, Y='yellow_dye', B=planks, S='stick'); craft('traffic_cone', [' O ', 'OCO'], 4, O='orange_dye', C='clay_ball')
    craft('loudspeaker', ['INI', ' R ', ' I '], 1, I='iron_ingot', N='note_block', R='redstone'); craft('generator', ['III', 'RFR', 'III'], 1, I='iron_ingot', R='redstone', F='furnace')
    craft('gas_cylinder', [' N ', 'ICI', 'III'], 1, N='iron_nugget', I='iron_ingot', C='coal'); craft('cooler_box', ['WWW', 'BIB', 'BBB'], 1, W='white_dye', B='blue_dye', I='ice')
    craft('fire_buckets', ['WWW', 'SRS'], 1, W='water_bucket', S=slabs, R='red_dye'); craft('tube_rack', ['PPP', 'IGI', 'SSS'], 2, P='paper', I='iron_nugget', G='gunpowder', S=slabs)
    craft('goldfish_tank', ['B B', 'BWB'], 2, B='light_blue_dye', W='water_bucket'); craft('goldfish_bowl', ['G G', 'GWG', 'GGG'], 1, G='glass_pane', W='water_bucket')
    craft('prize_shelf', ['  C', ' CS', 'CSS'], 2, C='red_carpet', S=slabs)
    craft('poi', [' P', 'S '], 1, P='paper', S='stick'); craft('cork_rifle', ['  N', ' N ', 'WS '], 1, N='iron_nugget', W=planks, S='string'); craft('cork', ['LL'], 12, L='#minecraft:logs')
    craft('pinwheel', ['PDP', ' S '], 1, P='paper', D='red_dye', S='stick'); craft('festival_fan', ['P', 'B'], 1, P='paper', B='bamboo')
    for k, dye in (('fox', 'white'), ('hyottoko', 'brown'), ('oni', 'red')): craft(k + '_mask', ['PPP', 'PDP', ' S '], 1, P='paper', D=dye + '_dye', S='string')
    craft('remote_igniter', ['ERE', 'IBI', 'III'], 1, E='ender_pearl', R='redstone_torch', I='iron_ingot', B='stone_button')


def data():
    survive = [dict(condition='minecraft:survives_explosion')]
    for n in loot:
        cond = list(survive)
        if n.endswith(('_nobori', '_streamer')): cond.append(dict(condition='minecraft:block_state_property', block=ident(n), properties=dict(half='lower')))
        put(D / 'loot_table/blocks' / f'{n}.json', dict(type='minecraft:block', pools=[dict(rolls=1, entries=[dict(type='minecraft:item', name=ident(n))], conditions=cond)]))
    def pick(entries, rolls=1):
        out = []
        for e in entries:
            name, weight, count = (*e, 1)[:3]
            entry = dict(type='minecraft:item', name=name if ':' in name else 'minecraft:' + name, weight=weight)
            if count != 1: entry['functions'] = [dict(function='minecraft:set_count', count=dict(type='minecraft:uniform', min=count[0], max=count[1]))]
            out.append(entry)
        return dict(rolls=rolls, entries=out)
    put(D / 'loot_table/gameplay/shooting_prizes.json', dict(type='minecraft:chest', pools=[pick([
        (food('ramune'), 12), (food('cotton_candy'), 10), ('cookie', 12), (ident('pinwheel'), 12), (ident('festival_fan'), 10), (ident('fox_mask'), 6), (ident('hyottoko_mask'), 5), (ident('oni_mask'), 5),
        (ident('senko'), 10), (ident('susuki'), 10), ('emerald', 6), ('gold_ingot', 5), ('name_tag', 2), ('music_disc_cat', 1), ('diamond', 1), ('red_wool', 5), (ident('goldfish_bowl'), 4)])]))
    shells = [ident(n) for n in ('shiragiku', 'peony', 'nishiki', 'senrin', 'palm', 'saturn', 'kaleidoscope', 'golden_weep', 'double_core', 'smile')]
    put(D / 'loot_table/chests/launch_stores.json', dict(type='minecraft:chest', pools=[pick([(s, 1, (1, 4)) for s in shells], dict(type='minecraft:uniform', min=4, max=7)),
        pick([('gunpowder', 4, (4, 12)), ('paper', 4, (6, 18)), (ident('tiger_tail'), 2, (1, 3)), (ident('star_bouquet'), 2, (1, 3)), (ident('fountain'), 3, (2, 5)), (ident('gauge'), 1), (ident('remote_igniter'), 1)], 4)]))
    put(BASE / 'data/minecraft/tags/point_of_interest_type/acquirable_job_site.json', dict(values=[ident(j[0]) for j in JOBS]))
    put(D / 'tags/worldgen/structure/holds_festivals.json', dict(values=['#minecraft:village'] + [dict(id='japanese_hot_springs:' + t, required=False) for t in ('onsen_town', 'hillside_town', 'river_town')]))
    put(D / 'tags/worldgen/biome/has_structure/fireworks_venue.json', dict(values=['minecraft:' + b for b in ('plains', 'sunflower_plains', 'meadow', 'savanna', 'snowy_plains', 'forest', 'flower_forest', 'birch_forest', 'old_growth_birch_forest', 'cherry_grove', 'taiga', 'snowy_taiga', 'savanna_plateau')]))
    put(D / 'worldgen/structure/fireworks_venue.json', dict(type=ident('fireworks_venue'), biomes='#' + ident('has_structure/fireworks_venue'), step='top_layer_modification', terrain_adaptation='beard_thin', spawn_overrides=dict(monster=dict(bounding_box='piece', spawns=[]))))
    # The ground, its launch site and the village in front of it are searched for together, in the same cell. See Spots.
    put(D / 'worldgen/structure/launch_site.json', dict(type=ident('fireworks_venue'), biomes='#minecraft:is_overworld', launch_site=True, step='top_layer_modification', terrain_adaptation='beard_thin', spawn_overrides=dict(monster=dict(bounding_box='piece', spawns=[]))))
    put(D / 'worldgen/structure/venue_village.json', dict(type=ident('venue_village'), biomes='#minecraft:is_overworld', step='surface_structures', terrain_adaptation='beard_thin', spawn_overrides={}))
    for name, part in (('fireworks_venue', {}), ('launch_site', dict(launch_site=True)), ('venue_village', dict(village=True))):
        put(D / f'worldgen/structure_set/{name}.json', dict(structures=[dict(structure=ident(name), weight=1)], placement=dict(type=ident('level_land'), salt=508271093, spacing=512, separation=326,
            biomes='#' + ident('has_structure/fireworks_venue'), avoid='minecraft:villages', **part)))
    metal = [n for n in loot if n in ('stall_post', 'folding_table', 'folding_chair', 'floodlight', 'ramune_tub', 'spectator_bench', 'trash_bins', 'barricade', 'loudspeaker', 'generator', 'gas_cylinder', 'fire_buckets')]
    for tool, extra in (('axe', [n for n in loot if n not in metal]), ('pickaxe', metal)):
        path = BASE / f'data/minecraft/tags/block/mineable/{tool}.json'
        old = json.loads(path.read_text())['values'] if path.exists() else []
        put(path, dict(values=old + [ident(n) for n in extra if ident(n) not in old]))


TEXT = {
 f'itemGroup.{NS}.fair': ('Japanese Festivals：屋台と会場', 'Japanese Festivals: Stalls and Venue'),
 f'subtitles.{NS}.taiko': ('和太鼓が鳴る', 'Taiko booms'),
 f'filled_map.{NS}.fireworks_venue': ('花火大会の地図', 'Fireworks Festival Map'),
 f'entity.{NS}.goldfish': ('金魚', 'Goldfish'), f'entity.{NS}.guest': ('祭りの客', 'Festival Guest'),
 f'commands.{NS}.hold': ('祭りの屋台を%s軒出しました', 'Set up a festival with %s stalls'),
 f'commands.{NS}.show': ('%s, %s の会場で花火を打ち上げました', 'Fired a show at the ground at %s, %s'),
 f'commands.{NS}.none': ('近くに花火大会の会場がありません', 'There is no launch ground nearby'),
 'fish': dict(how=('ポイを手に持ち、水面を狙って右クリックを押し続けます。金魚の下で離すとすくえます', 'Hold a paper scoop and keep right-click pressed over the water. Let go under a fish'), torn=('ポイの紙が破れた！', 'The paper tore!'), missed=('逃げられた', 'It got away'), caught=('%sをすくった！', 'You scooped a %s!'),
            use1=('水に向かって右クリック：放流する', 'Right-click water: let it go'), use2=('金魚鉢に右クリック：中に入れる', 'Right-click a goldfish bowl: put it in'), use3=('放した金魚はポイか水入りバケツで捕まえられます', 'Catch it again with a paper scoop or a water bucket'),
            bowl1=('金魚を持って右クリックすると、3匹まで飼えます', 'Right-click with a goldfish. It has room for three'), bowl2=('素手で右クリックすると、袋に戻せます', 'Right-click with an empty hand to take one out'), full=('この鉢はもういっぱいです', 'This bowl is full')),
 'shooting': dict(how=('コルク銃で景品を撃ち落とします。上の角を狙うと倒れやすくなります', 'Knock the prizes off with a cork rifle. Aim for the top'), won=('%sを落とした！', 'You won: %s'), wobble=('ぐらついた。もう一発！', 'It wobbles. Once more!'), empty=('コルク弾がありません', 'No corks left')),
 'igniter': dict(linked=('登録しました（%s台）', 'Linked (%s)'), unlinked=('登録を外しました（残り%s台）', 'Unlinked (%s left)'), full=('登録できるのは%s台までです', 'It holds up to %s launchers'), empty=('スニークしながら打ち上げ台を右クリックして登録してください', 'Sneak and right-click a launcher to link it'),
    elsewhere=('登録した台は別のディメンションにあります', 'The linked launchers are in another dimension'), fire=('%s台に点火の合図を送りました', 'Signal sent to %s launchers'), together=('打つ間隔: 同時', 'Interval: all at once'), gap=('打つ間隔: %s秒', 'Interval: %s s'), links=('登録: %s台', 'Linked: %s'),
    **{'tip.0': ('スニーク＋右クリック（打ち上げ台）で登録・解除', 'Sneak + right-click a launcher to link or unlink it'), 'tip.1': ('右クリックで点火。どれだけ離れていても届きます', 'Right-click to fire, from any distance'), 'tip.2': ('スニーク＋右クリック（空中）で打つ間隔を変更', 'Sneak + right-click the air to change the interval')}),
}

def lang():
    for i, code in enumerate(('ja_jp', 'en_us')):
        path = A / 'lang' / f'{code}.json'
        s = json.loads(path.read_text())
        for k, v in names.items(): s[k] = v[i]
        for k, v in TEXT.items():
            if isinstance(v, tuple): s[k] = v[i]
            else:
                for sub, t in v.items(): s[f'{k}.{NS}.{sub}'] = t[i]
        put(path, s)


def generate():
    textures()
    plain('water_blue', '#5aa9cc', 4)
    guests.generate(save)
    lights(); cloths(); stalls(); square(); staff(); games(); items(); villagers(); recipes(); data(); lang()
