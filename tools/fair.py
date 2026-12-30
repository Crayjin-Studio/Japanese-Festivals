"""Stalls, kitchens, games and decoration of a festival: models, textures, recipes, loot and texts."""
import json, math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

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


def ident(s): return f'{NS}:{s}'
def rgb(c): return tuple(bytes.fromhex(c.lstrip('#')))


# ---- textures ----

def save(name, im, folder='block/fair'):
    path = A / 'textures' / folder / f'{name}.png'
    path.parent.mkdir(parents=True, exist_ok=True)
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
             shooting=('射的', '#2f7a4c', WHITE), masks=('お面', '#a8324e', WHITE), headquarters=('大会本部', '#f0ead9', INK), plain=('', RED, WHITE))
FLAG = dict(festival=('夏祭り', RED, WHITE), fireworks=('花火大会', NAVY, '#ffd876'), stalls=('屋台', '#e0a52c', '#7c1f1a'))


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
    for name, (text, back, ink) in NOREN.items():
        im = Image.new('RGBA', (160, 32), back)
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, 159, 2], INK)
        d.rectangle([0, 28, 159, 29], ink)
        if text:
            span = min(27 * len(text) + 4, 146)
            words(d, text, (80 - span / 2, 4, 80 + span / 2, 28), ink)
            for x in (3, 145):
                if span < 124: d.ellipse([x, 10, x + 11, 21], outline=ink, width=2)
        else:
            for x in range(16, 160, 32): d.ellipse([x - 8, 7, x + 8, 23], outline=ink, width=3)
        im = shaded(grain(im, 4), 15, .05)
        d = ImageDraw.Draw(im)
        for x in range(31, 159, 32): d.line([x, 16, x, 31], (0, 0, 0, 0))
        # One square picture for each panel: the game can lose sprites whose width is not a power of two.
        for p in range(5): save(f'noren_{name}_{p}', im.crop((32 * p, 0, 32 * p + 32, 32)))
    for name, (text, back, ink) in FLAG.items():
        im = Image.new('RGBA', (32, 64), back)
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, 31, 3], ink); d.rectangle([0, 60, 31, 63], ink)
        words(d, text, (3, 5, 29, 59), ink, 1, True)
        save('nobori_' + name, shaded(grain(im, 4), 1.5, .05))
    im = Image.new('RGB', (32, 32), WHITE)
    ImageDraw.Draw(im).rectangle([0, 0, 15, 31], RED)
    ImageDraw.Draw(im).rectangle([0, 0, 31, 1], INK)
    save('red_white', shaded(grain(im, 4), 4, .08))
    im = Image.new('RGB', (32, 32), '#f4f6f6')
    d = ImageDraw.Draw(im)
    for y, c in ((23, '#7db7dd'), (27, '#3d86c2'), (30, '#2663a0')):
        d.polygon([(x, y + 1.6 * math.sin(x * .55 + y)) for x in range(33)] + [(32, 33), (0, 33)], c)
    words(d, '氷', (4, 0, 28, 24), RED, 2)
    save('ice_flag', grain(im, 3))
    for name, back, ink, text in (('red', '#d8432f', '#33161a', '祭'), ('white', '#f6e9c8', '#a52a22', '祭'), ('yellow', '#f2bd4a', '#7c1f1a', '縁')):
        im = Image.new('RGB', (32, 32), back)
        x = np.asarray(im).astype(float)
        # Paper glows from a lamp in the middle, between bamboo hoops.
        v, u = np.mgrid[-1:1:32j, -1:1:32j]
        x *= (1.16 - .3 * (u * u * .7 + v * v))[..., None]
        x[::4] *= .86
        im = Image.fromarray(np.clip(x, 0, 255).astype('uint8'))
        words(ImageDraw.Draw(im), text, (6, 5, 26, 27), ink)
        save('lantern_' + name, im)
    im = Image.new('RGB', (32, 32), '#2f69b8')
    d = ImageDraw.Draw(im)
    for i in range(0, 32, 2): d.line([i, 0, i, 31], '#2b61ab')
    for p in ((1, 1), (29, 1), (1, 29), (29, 29)): d.ellipse([*p, p[0] + 2, p[1] + 2], '#c9ced6')
    save('blue_sheet', grain(im, 5))
    im = Image.new('RGB', (32, 32), '#b9a765')
    d = ImageDraw.Draw(im)
    for y in range(0, 32, 2): d.line([0, y, 31, y], '#a99556')
    for x in (0, 1, 30, 31): d.line([x, 0, x, 31], '#4b5a3a')
    save('straw_mat', grain(im, 6, 2))
    plain('steel', '#aeb4b8', 3, sx=3); plain('dark_steel', '#3c3e42', 4, sx=2); plain('black', '#22211f', 3); plain('rubber', '#35373a', 3)
    plain('red_enamel', '#b9302a', 3); plain('blue_enamel', '#2d5f9e', 3); plain('white_enamel', '#e8e9e6', 3); plain('grey_gas', '#8b9294', 3)
    plain('red_felt', '#b3241f', 7); plain('pale_wood', '#c9a774', 5, sx=4); plain('dark_wood', '#5d3f2a', 5, sx=4); plain('bamboo_pole', '#a4a653', 6, sx=1)
    plain('green_net', '#3f6f4d', 5); plain('yellow', '#e6b32c', 4); plain('orange', '#e2632a', 3); plain('paper', '#f2ecdc', 3)
    plain('snow', '#eef4f8', 6); plain('ice', '#b9dcec', 8); plain('oil', '#c48f2e', 5); plain('batter', '#ead8a4', 4); plain('sauce', '#5a2d18', 5)
    plain('vinyl', '#4aa3cf', 3); plain('meat', '#d98d7f', 8); plain('raw_squid', '#ece3df', 5)
    plain('fried', '#b4682a', 14); plain('tray', '#ddcfa8', 5, sx=2); plain('foam', '#f4f6f5', 2); plain('red_ginger', '#d8344a', 8)
    for n, c in (('strawberry', '#e23b4e'), ('melon', '#4fb551'), ('lemon', '#eec22e'), ('blue', '#2f86dc')): plain('syrup_' + n, c, 9)
    im = Image.new('RGBA', (32, 32), (92, 178, 214, 92))
    d = ImageDraw.Draw(im)
    for _ in range(9):
        x, y = rng.integers(0, 32, 2)
        d.arc([x - 5, y - 3, x + 6, y + 4], 200, 330, (222, 244, 250, 120))
    save('water', im)
    save('glass', Image.new('RGBA', (16, 16), (205, 232, 238, 58)))
    # Takoyaki plate: moulds, half cooked balls and finished ones with sauce and seaweed.
    for state in ('empty', 'wet', 'half', 'done'):
        im = Image.new('RGB', (32, 32), '#34302e' if state != 'wet' else '#e8d6a2')
        d = ImageDraw.Draw(im)
        for i in range(16):
            x, y = i % 4 * 8, i // 4 * 8
            if state == 'empty': d.ellipse([x + 1, y + 1, x + 6, y + 6], '#1d1a19', '#5e5752')
            elif state == 'wet':
                d.ellipse([x + 1, y + 1, x + 6, y + 6], outline='#cdb478')
                d.rectangle([x + 3, y + 3, x + 4, y + 4], '#b34a4c')
            else:
                d.ellipse([x + 1, y + 1, x + 6, y + 6], '#d9a24c' if state == 'half' else '#8b4a1f', '#8d5a26' if state == 'half' else '#4e2812')
                d.point([(x + 3, y + 2), (x + 2, y + 3)], '#f1cf85' if state == 'half' else '#c98440')
                if state == 'done': d.point([(x + 4, y + 4), (x + 5, y + 3)], '#6f8f3c')
        save('takoyaki_' + state, grain(im, 4))
    # One served ball: golden brown at the side, sauce, mayonnaise, green laver and bonito flakes on top.
    own = np.random.default_rng(39)
    for part in ('side', 'top'):
        im = Image.new('RGB', (16, 16), '#cf8f3f' if part == 'side' else '#7a3c18')
        d = ImageDraw.Draw(im)
        if part == 'side':
            d.rectangle([0, 11, 15, 15], '#b06c2a')
            for x, h in enumerate((4, 5, 7, 8, 6, 4, 3, 5, 8, 9, 7, 4, 3, 4, 6, 5)): d.line([x, 0, x, h - 1], '#86461c')
            for x, y in own.integers(0, 16, (10, 2)): d.point((int(x), 9 + int(y) % 7), '#e8b765')
        else:
            d.line([1, 4, 5, 2, 7, 6, 11, 3, 14, 6], '#f3e7c4'); d.line([1, 11, 5, 9, 8, 13, 12, 9, 15, 12], '#f3e7c4')
            for x, y in own.integers(1, 15, (13, 2)): d.point((int(x), int(y)), '#5f8b38')
            for x, y in own.integers(1, 13, (5, 2)): d.line([int(x), int(y), int(x) + 2, int(y) + 1], '#dcab84')
        x = np.asarray(im).astype(float) + own.normal(size=(16, 16, 1)) * 5
        save('takoyaki_ball_' + part, Image.fromarray(np.clip(x, 0, 255).astype('uint8')))
    im = Image.new('RGB', (32, 32), '#3a3430')
    d = ImageDraw.Draw(im)
    for _ in range(95):
        x, y, a = rng.uniform(2, 30), rng.uniform(2, 30), rng.uniform(0, 6.3)
        pts = [(x, y)]
        for _ in range(7): a += rng.normal() * .7; x += 2 * math.cos(a); y += 2 * math.sin(a); pts.append((x, y))
        d.line(pts, ('#b9793a', '#d29a55', '#94582a')[rng.integers(3)])
    for _ in range(26):
        x, y = rng.integers(2, 29, 2)
        d.rectangle([x, y, x + 1, y + 1], ('#7ea04c', '#d2691f', '#b24b32', '#5c7a35')[rng.integers(4)])
    save('noodles', im)
    for name, c, dark in (('raw', '#e9ddd6', '#b9a9a6'), ('grilled', '#b5602f', '#5a2614')):
        im = Image.new('RGBA', (32, 32))
        d = ImageDraw.Draw(im)
        for x in (8, 24):
            d.polygon([(x, 1), (x - 6, 9), (x - 4, 10), (x - 4, 20), (x + 4, 20), (x + 4, 10), (x + 6, 9)], c, dark)
            for i in range(-3, 4, 2): d.line([x + i, 20, x + i * 1.4, 28], c, 1)
            if name == 'grilled':
                for y in (11, 14, 17): d.line([x - 3, y, x + 3, y - 1], dark)
        save('squid_' + name, im)
    for name, a, b in (('raw', '#e9cfa8', '#d0a98a'), ('fried', '#c0732a', '#7e431a')):
        im = Image.new('RGBA', (32, 32))
        d = ImageDraw.Draw(im)
        for x, y in ((3, 3), (13, 2), (22, 5), (4, 13), (14, 12), (23, 15), (3, 22), (12, 22), (21, 24)):
            d.ellipse([x, y, x + 8, y + 7], a, b)
            d.point([(x + 2, y + 2), (x + 4, y + 4), (x + 5, y + 2)], '#f0bd6c' if name == 'fried' else '#f5e6cc')
        save('chicken_' + name, im)
    im = Image.new('RGB', (32, 32), '#2c2a29')
    d = ImageDraw.Draw(im)
    for i in range(0, 32, 4): d.line([0, i, 31, i], '#76706a'); d.line([i, 0, i, 31], '#55504c')
    save('grate', im)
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
    im.save(path)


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


def lantern(m, x, y, z, t, k=1., only_cap=False):
    """Paper body around the middle, y is the top."""
    r = 4 * k
    m.box([x - r, y - 10.5 * k, z - r], [x + r, y - 2.5 * k, z + r], t, FULL, shade=False, light=12)
    m.box([x - r * .75, y - 11.7 * k, z - r * .75], [x + r * .75, y - 1.3 * k, z + r * .75], t, {f: [2, 0, 14, 1.4] for f in FACES[:4]} | {'up': [2, 2, 14, 14], 'down': [2, 2, 14, 14]}, shade=False, light=12)
    m.box([x - r * .55, y - 1.5 * k, z - r * .55], [x + r * .55, y, z + r * .55], 'black')
    m.box([x - r * .55, y - 12.8 * k, z - r * .55], [x + r * .55, y - 11.5 * k, z + r * .55], 'black')


def lights():
    for c, ja, en in (('red', '赤提灯', 'Red'), ('white', '白提灯', 'White'), ('yellow', '黄提灯', 'Yellow')):
        m = Model('lantern_' + c)
        lantern(m, 8, 14.5, 8, 'lantern_' + c)
        m.box([7.75, 14.5, 7.75], [8.25, 16, 8.25], 'black')
        block(f'{c}_festival_lantern', ja, en + ' Festival Lantern', m)
    m = Model('lantern_red')
    m.box([0, 13.6, 7.8], [16, 14, 8.2], 'black')
    lantern(m, 4, 13.6, 8, 'lantern_red', .62); lantern(m, 12, 13.6, 8, 'lantern_white', .62)
    block('lantern_string', '提灯の連なり', 'String of Lanterns', m)
    m = Model('lantern_white').box([7.2, 0, 7.2], [8.8, 3, 8.8], 'pale_wood')
    lantern(m, 8, 16, 8, 'lantern_white', 1.02)
    block('lantern_pole', '高張提灯', 'Pole Lantern', m)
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
            for f, r in TURN:
                turn = {'y': r} if r else {}
                parts.append(dict(when=dict(facing=f, tier=str(tier)), apply=dict(model=ident(f'block/{name}_{tier}'), **turn)))
                parts.append(dict(when=dict(facing=f, tier=str(tier), post='true'), apply=dict(model=ident(f'block/canopy_post_{tier}'), **turn)))
        block(name, ja + 'の屋台幕', en + ' Stall Canopy', item=name + '_2')
        put(A / 'blockstates' / f'{name}.json', dict(multipart=parts))
    for w, (text, *_), en in zip(NOREN, NOREN.values(), ('Shaved Ice', 'Takoyaki', 'Yakisoba', 'Ikayaki', 'Karaage', 'Goldfish Scooping', 'Shooting Gallery', 'Masks', 'Headquarters', 'Plain')):
        name = w + '_noren'
        for p in range(5):
            t = f'noren_{w}_{p}'
            m = Model(t, 'cutout')
            m.box([0, 1.5, 14.7], [16, 13.6, 15.1], t, {'north': FULL, 'south': [16, 0, 0, 16], **{f: [0, 0, .5, 16] for f in ('east', 'west')}, 'up': [0, 0, 15, .5], 'down': [0, 14, 15, 14.5]})
            m.save(f'{name}_{p}')
        block(name, ('のれん・' + text) if text else 'のれん', f'{en} Noren', variants={f'part={p}': f'{name}_{p}' for p in range(5)}, item=name + '_2')
    m = Model('red_white').box([0, 0, 14.8], [16, 16, 15.3], 'red_white', FULL)
    block('red_white_curtain', '紅白幕', 'Red and White Curtain', m)
    m = Model('ice_flag').box([1, 1.5, 14.8], [15, 15.5, 15.2], 'ice_flag', FULL).box([0, 15.2, 14.5], [16, 16, 15.5], 'bamboo_pole')
    block('ice_flag', '氷旗', 'Ice Flag', m)
    for w, (text, *_), en in zip(FLAG, FLAG.values(), ('Summer Festival', 'Fireworks', 'Food Stalls')):
        name = w + '_nobori'
        for half, v in (('lower', 8), ('upper', 0)):
            m = Model('nobori_' + w).box([2, 0, 7.5], [3, 16, 8.5], 'white_enamel')
            top = 14.5 if half == 'upper' else 16
            m.box([3, 0 if half == 'upper' else 3, 7.8], [13.5, top, 8.2], 'nobori_' + w,
                  {'north': [0, v, 16, v + 8], 'south': [0, v, 16, v + 8], 'east': [0, v, 1, v + 8], 'west': [0, v, 1, v + 8]}, only=['north', 'south', 'east', 'west'])
            if half == 'upper': m.box([2, 14.5, 7.6], [14, 15.2, 8.4], 'white_enamel')
            else: m.box([.5, 0, 5.5], [4.5, 2, 10.5], 'blue_enamel')
            m.save(f'{name}_{half}')
        block(name, 'のぼり・' + text, en + ' Nobori Flag', variants={'half=lower': name + '_lower', 'half=upper': name + '_upper'}, item=name + '_upper')
    block('blue_sheet', 'ブルーシート', 'Blue Tarp', Model('blue_sheet').box([0, 0, 0], [16, .5, 16], 'blue_sheet'))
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
    for c, ja, en in (('red', '屋台の台・赤', 'Red Stall Counter'), ('blue', '屋台の台・青', 'Blue Stall Counter')):
        m = Model('pale_wood').box([0, 15, 0], [16, 16, 16], 'pale_wood')
        skirt(m, c, 15)
        block(f'{c}_stall_counter', ja, en, m)
    m = Model('pale_wood').box([0, 14.5, 0], [16, 16, 16], 'pale_wood').box([0, 4, 1], [16, 5, 15], 'pale_wood')
    legs(m, 'pale_wood', 0, .5, 16, 15.5, 14.5, 2)
    block('wooden_stall_counter', '屋台の台・木', 'Wooden Stall Counter', m)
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


def appliances():
    def stand(particle, c, layer=None):
        m = Model(particle, layer)
        skirt(m, c, 9)
        return m.box([0, 9, 0], [16, 10, 16], 'steel')

    # Hand-cranked ice shaver: wheel on the side, ice block under the clamp, bowl below, syrup bottles beside it.
    for look in ('empty', 'ice', 'shaved'):
        m = stand('blue_enamel', 'blue', 'cutout')
        m.box([4, 10, 7], [6, 22, 10], 'blue_enamel').box([4, 21, 4], [12, 23.5, 10], 'blue_enamel').box([4, 16, 3.5], [12, 17, 10], 'blue_enamel')
        m.box([7.3, 18.6 if look != 'empty' else 17.4, 6], [8.7, 21, 7.4], 'steel').box([3, 10, 3], [13, 10.8, 11], 'blue_enamel')
        m.box([2.8, 17.5, 4], [3.6, 24.5, 11], 'red_enamel').box([2, 23, 9.6], [2.8, 24, 10.6], 'black').box([3, 20.5, 7], [4, 21.5, 8], 'gold')
        if look != 'empty': m.box([5.5, 17, 4.2], [10.5, 19.6 if look == 'ice' else 18.2, 9.2], 'ice')
        m.box([5.7, 10.8, 4], [10.3, 12.4, 8.6], 'white_enamel')
        if look != 'empty': m.box([6, 12.4, 4.3], [10, 13.3 if look == 'ice' else 14.4, 8.3], 'snow')
        if look == 'shaved': m.box([7, 14.4, 5.3], [9, 15.6, 7.3], 'snow')
        for i, c in enumerate(('red_enamel', 'green_net', 'yellow', 'blue_enamel')): m.box([13.3, 10, 2 + 3 * i], [15.3, 14, 4 + 3 * i], c).box([13.8, 14, 2.5 + 3 * i], [14.8, 15.5, 3.5 + 3 * i], 'white_enamel')
        m.save('shaved_ice_machine_' + look)
    cooker('shaved_ice_machine', 'かき氷機', 'Shaved Ice Machine', ['empty', 'ice', 'ice', 'shaved', 'shaved'])
    for look in ('empty', 'wet', 'half', 'done'):
        m = stand('dark_steel', 'red').box([.8, 10, 1], [15.2, 12.6, 15], 'dark_steel').box([1.4, 12.6, 1.6], [14.6, 13.2, 14.4], {'*': 'dark_steel', 'up': 'takoyaki_' + look}, {'up': FULL})
        for x in (3, 7.2, 11.4): m.box([x, 10.8, .4], [x + 1.6, 12, 1], 'red_enamel')
        if look in ('half', 'done'):
            for i in range(16): x, z = 1.4 + 3.3 * (i % 4) + .75, 1.6 + 3.2 * (i // 4) + .7; m.box([x, 13.2, z], [x + 1.8, 14.1, z + 1.8], {'*': 'takoyaki_' + look}, [i % 4 * 4 + 1, i // 4 * 4 + 1, i % 4 * 4 + 3, i // 4 * 4 + 3])
        m.save('takoyaki_griddle_' + look)
    cooker('takoyaki_griddle', 'たこ焼き器', 'Takoyaki Griddle', ['empty', 'wet', 'wet', 'wet', 'half', 'half', 'half', 'done'])
    for look in ('empty', 'meat', 'noodles', 'mixed'):
        m = stand('dark_steel', 'red', 'cutout').box([.3, 10, .8], [15.7, 12.4, 15.2], 'dark_steel')
        for a, b in (([.3, 12.4, 14.4], [15.7, 14, 15.2]), ([.3, 12.4, .8], [1, 13.6, 14.4]), ([15, 12.4, .8], [15.7, 13.6, 14.4])): m.box(a, b, 'steel')
        if look == 'meat':
            for i, (x, z) in enumerate(((3, 4), (7, 3), (10.5, 6), (4.5, 8.5), (8, 10))): m.box([x, 12.4, z], [x + 2.8, 12.9, z + 2.2], 'meat' if i % 2 else 'orange')
        elif look != 'empty':
            m.box([2, 12.4, 2.4], [14, 13.6, 13], 'noodles', {f: [0, 0, 16, 2] for f in FACES[:4]} | {'up': FULL}).box([4, 13.6, 4.4], [12, 14.6, 11], 'noodles', {f: [0, 4, 12, 6] for f in FACES[:4]} | {'up': [3, 3, 13, 13]})
        if look == 'mixed': m.box([6, 14.6, 6], [10, 15.2, 9.6], 'red_enamel')
        m.box([11.5, 13.4, 3], [14.2, 13.8, 5.6], 'steel', rot=dict(origin=[12, 13, 4], axis='z', angle=22.5)).box([12.5, 13.6, 1.4], [13.3, 14.4, 3], 'pale_wood')
        m.save('yakisoba_griddle_' + look)
    cooker('yakisoba_griddle', '焼きそばの鉄板', 'Yakisoba Griddle', ['empty', 'meat', 'meat', 'noodles', 'noodles', 'noodles', 'mixed', 'mixed', 'mixed'])
    for look in ('empty', 'raw', 'grilled'):
        m = stand('dark_steel', 'blue', 'cutout').box([.6, 10, 1], [15.4, 13, 15], {'*': 'dark_steel', 'up': 'grate'}, {'up': FULL})
        if look != 'empty':
            m.box([1.2, 13.3, 2], [14.8, 13.3, 14], 'squid_' + look, FULL, ['up', 'down']).box([1.2, 13.7, 2], [14.8, 13.7, 14], 'squid_' + look, FULL, ['up', 'down'])
            for x in (4.6, 11.4): m.box([x - .25, 13.4, 0], [x + .25, 13.7, 13], 'pale_wood')
        m.save('squid_grill_' + look)
    cooker('squid_grill', 'いか焼き台', 'Squid Grill', ['empty', 'raw', 'raw', 'grilled', 'grilled', 'grilled', 'grilled'])
    for look in ('empty', 'raw', 'fried', 'up'):
        m = stand('steel', 'red', 'cutout')
        for a, b in (([1, 10, 1], [15, 14, 2]), ([1, 10, 14], [15, 14, 15]), ([1, 10, 2], [2, 14, 14]), ([14, 10, 2], [15, 14, 14])): m.box(a, b, 'steel')
        m.box([2, 10, 2], [14, 12.6, 14], 'oil')
        y = 14.4 if look == 'up' else 12.7
        if look != 'empty': m.box([2.4, y, 2.4], [13.6, y, 13.6], 'chicken_' + ('raw' if look == 'raw' else 'fried'), FULL, ['up', 'down']).box([2.8, y + .7, 2.8], [13.2, y + .7, 13.2], 'chicken_' + ('raw' if look == 'raw' else 'fried'), [16, 0, 0, 16], ['up', 'down'])
        if look == 'up':
            for a, b in (([2.2, 14, 2.2], [13.8, 14.3, 2.6]), ([2.2, 14, 13.4], [13.8, 14.3, 13.8]), ([2.2, 14, 2.6], [2.6, 14.3, 13.4]), ([13.4, 14, 2.6], [13.8, 14.3, 13.4])): m.box(a, b, 'dark_steel')
        m.box([7.4, 14, -.6], [8.6, 14.6, 2.4], 'black')
        m.save('karaage_fryer_' + look)
    cooker('karaage_fryer', '唐揚げのフライヤー', 'Karaage Fryer', ['empty', 'raw', 'raw', 'fried', 'fried', 'up'])


def cooker(name, ja, en, looks):
    block(name, ja, en, variants={f'step={i}': name + '_' + looks[min(i, len(looks) - 1)] for i in range(9)}, item=name + '_' + looks[-1])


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
    m = Model('glass', 'translucent').box([3, 0, 3], [13, .6, 13], 'glass').box([3.4, .6, 3.4], [12.6, 7.4, 12.6], 'water', only=['up'])
    for a, b in (([3, .6, 3], [13, 9, 3.3]), ([3, .6, 12.7], [13, 9, 13]), ([3, .6, 3.3], [3.3, 9, 12.7]), ([12.7, .6, 3.3], [13, 9, 12.7])): m.box(a, b, 'glass')
    for a, b in (([3.4, 9, 3.4], [12.6, 10.4, 4]), ([3.4, 9, 12], [12.6, 10.4, 12.6]), ([3.4, 9, 4], [4, 10.4, 12]), ([12, 9, 4], [12.6, 10.4, 12])): m.box(a, b, 'vinyl')
    m.box([3.4, .6, 3.4], [12.6, 1.2, 12.6], 'ice').box([10.2, 1.2, 9.6], [10.6, 6, 10], 'green_net').box([5, 1.2, 10.4], [5.4, 4.6, 10.8], 'green_net')
    m.save(name)
    names[f'block.{NS}.{name}'] = ('金魚鉢', 'Goldfish Bowl'); loot.append(name)
    put(A / 'models/item' / f'{name}.json', dict(parent=ident('block/' + name)))
    put(A / 'blockstates' / f'{name}.json', dict(variants={'': dict(model=ident('block/' + name))}))
    m = Model('red_felt').box([0, 0, 0], [16, 4, 5.3], 'red_felt').box([0, 0, 5.3], [16, 9, 10.6], 'red_felt').box([0, 0, 10.6], [16, 14, 16], 'red_felt')
    for y, z in ((3.5, 0), (8.5, 5.3), (13.5, 10.6)): m.box([0, y, z - .15], [16, y + .5, z], 'gold')
    block('prize_shelf', '射的の景品棚', 'Prize Shelf', m)


DISHES = {}


def dish(name, ja, en, build):
    for e in range(3):
        build(e).save(f'{name}_{e}')
    block(name, ja, en, variants={f'eaten={e}': f'{name}_{e}' for e in range(3)}, item=name + '_0')
    DISHES[name] = 1


def served():
    def tray(m, x0=2.5, z0=4.5, x1=13.5, z1=11.5, h=2.2):
        m.box([x0, 0, z0], [x1, .5, z1], 'tray')
        for a, b in (([x0, .5, z0], [x1, h, z0 + .4]), ([x0, .5, z1 - .4], [x1, h, z1]), ([x0, .5, z0 + .4], [x0 + .4, h, z1 - .4]), ([x1 - .4, .5, z0 + .4], [x1, h, z1 - .4])): m.box(a, b, 'tray')
        return m

    def tako(e):
        m = tray(Model('takoyaki_done'))
        for i in range(6 - 2 * e):
            x, z = 4.9 + 3.1 * (i // 2), 6.4 + 3.2 * (i % 2)
            ball = {'*': 'takoyaki_ball_side', 'up': 'takoyaki_ball_top'}
            m.box([x - 1.3, .8, z - 1.0], [x + 1.3, 2.8, z + 1.0], ball, FULL).box([x - 1.0, .5, z - 1.3], [x + 1.0, 2.8, z + 1.3], ball, FULL).box([x - 1, 2.8, z - 1], [x + 1, 3.2, z + 1], ball, dict(up=FULL, north=[0, 0, 16, 3], south=[0, 0, 16, 3], east=[0, 0, 16, 3], west=[0, 0, 16, 3]))
        return m.box([11.6, 1.2, 4], [11.9, 1.5, 9.5], 'pale_wood', rot=dict(origin=[11.7, 1.4, 6], axis='x', angle=22.5))
    dish('takoyaki', 'たこ焼き', 'Takoyaki', tako)

    def soba(e):
        m = tray(Model('noodles'))
        for i, (r, y0, y1) in enumerate(((0, .5, 2), (1.1, 2, 3.2), (2.4, 3.2, 4))[:3 - e]):
            m.box([3 + r, y0, 5 + r * .7], [13 - r, y1, 11 - r * .7], 'noodles', {f: [1, i * 4, 12, i * 4 + 2] for f in FACES[:4]} | {'up': [1 + i, 2, 14 - i, 11]})
        top = (4, 3.2, 2)[e]
        m.box([10.2 - e * .1, top, 7], [11.6, top + .5, 8.6], 'red_ginger')
        for z in (3.6, 4.1): m.box([3, 2.3, z], [13, 2.55, z + .25], 'pale_wood')
        return m
    dish('yakisoba', '焼きそば', 'Yakisoba', soba)

    def ika(e):
        m = tray(Model('squid_grilled', 'cutout'), 1.5, 4.5, 14.5, 11.5, 1.2)
        # The squid lies along the tray, its picture turned by a quarter.
        end = 13.6 - 3.4 * e
        for y in (1.1, 1.6): m.parts.append({'from': [2.2, y, 5], 'to': [end, y, 11], 'faces': {f: dict(texture='#squid_grilled', uv=[1, 14 - (end - 2.2) * 1.2, 7, 14.4] if f == 'up' else [1, 14.4, 7, 14 - (end - 2.2) * 1.2], rotation=90) for f in ('up', 'down')}})
        m.tex['squid_grilled'] = ident('block/fair/squid_grilled')
        return m.box([.4, 1.2, 7.85], [end - 1, 1.5, 8.15], 'pale_wood')
    dish('ikayaki', 'いか焼き', 'Grilled Squid', ika)

    def kara(e):
        m = Model('fried').box([5, 0, 5], [11, 1, 11], 'foam')
        for a, b in (([4.6, 1, 4.6], [11.4, 5, 5]), ([4.6, 1, 11], [11.4, 5, 11.4]), ([4.6, 1, 5], [5, 5, 11]), ([11, 1, 5], [11.4, 5, 11])): m.box(a, b, 'red_white', [0, 2, 16, 12])
        for x, y, z in ((5.2, 3, 5.3), (8.1, 3.2, 5.6), (5.5, 2.8, 8), (8.2, 3.1, 8.2), (6.6, 5.4, 6.7))[:5 - 2 * e]: m.box([x, y, z], [x + 2.7, y + 2.5, z + 2.6], 'fried').box([x + .4, y + 2.5, z + .5], [x + 2.2, y + 3, z + 2], 'fried')
        return m.box([9.9, 4, 9.9], [10.2, 8.4 , 10.2], 'pale_wood') if e < 2 else m
    dish('karaage', '唐揚げ', 'Karaage', kara)
    for f, ja, en in (('strawberry', 'いちご', 'Strawberry'), ('melon', 'メロン', 'Melon'), ('lemon', 'レモン', 'Lemon'), ('blue', 'ブルーハワイ', 'Blue Hawaii')):
        def ice(e):
            m = Model('syrup_' + f).box([6, 0, 6], [10, 1.5, 10], 'foam').box([5.5, 1.5, 5.5], [10.5, 3, 10.5], 'foam').box([5, 3, 5], [11, 4.4, 11], 'foam').box([4.95, 3.5, 4.95], [11.05, 3.9, 11.05], 'blue_enamel')
            for r, y0, y1, t in ((2.7, 4.4, 5.6, 'snow'), (2.2, 5.6, 7, 'syrup_' + f), (1.3, 7, 8.4, 'syrup_' + f), (.6, 8.4, 9.2, 'syrup_' + f))[:4 - e if e < 2 else 1]: m.box([8 - r, y0, 8 - r], [8 + r, y1, 8 + r], t)
            if e == 2: m.box([6.4, 5.6, 6.4], [9.6, 5.8, 9.6], 'syrup_' + f)
            return m.box([9.4, 4.4, 8.6], [9.8, 10.4, 9], 'red_enamel', rot=dict(origin=[9.6, 4.4, 8.8], axis='z', angle=-22.5))
        dish('shaved_ice_' + f, f'かき氷（{ja}）', f'Shaved Ice ({en})', ice)

    def soda(e):
        m = Model('vinyl', 'translucent').box([6.4, .4, 6.4], [9.6, (7, 4.6, 2.2)[e], 9.6], 'vinyl')
        m.box([6.1, 0, 6.1], [9.9, 7.4, 9.9], 'glass').box([6.9, 7.4, 6.9], [9.1, 10.2, 9.1], 'glass').box([6.6, 10.2, 6.6], [9.4, 11.6, 9.4], 'blue_enamel')
        return m.box([7.5, 7.6, 7.5], [8.5, 8.6, 8.5], 'ice')
    dish('ramune', 'ラムネ', 'Ramune', soda)


# ---- items ----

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
    for name, c, light, ja, en in (('strawberry', '#e23b4e', '#ff8d96', 'いちご', 'Strawberry'), ('melon', '#4fb551', '#a5e58c', 'メロン', 'Melon'), ('lemon', '#eec22e', '#fff08c', 'レモン', 'Lemon'), ('blue', '#2f86dc', '#93d3ff', 'ブルーハワイ', 'Blue Hawaii')):
        def ice(d):
            d.polygon([(2, 9), (13, 9), (10, 14), (5, 14)], '#f1f5f6'); d.line([(3, 10), (12, 10)], '#5a9fd0'); d.line([(5, 13), (10, 13)], '#cfdbe0')
            d.ellipse([3, 3, 12, 11], '#f4f9fc'); d.rectangle([2, 9, 13, 9], '#d5e4ec')
            d.polygon([(7, 1), (8, 1), (12, 6), (10, 7), (9, 6), (7, 8), (5, 6), (3, 7), (4, 4)], c); d.line([(6, 3), (5, 5)], light); d.point([(8, 3), (9, 5)], light)
            d.line([(12, 1), (10, 5)], RED)
        art('shaved_ice_' + name, ice); say('shaved_ice_' + name, f'かき氷（{ja}）', f'Shaved Ice ({en})')

    def tray(d): d.polygon([(1, 8), (14, 8), (12, 13), (3, 13)], '#e9ddbc'); d.line([(3, 12), (12, 12)], '#c9b88c')

    def tako(d):
        tray(d)
        for x, y in ((3, 6), (7, 6), (11, 6), (5, 3), (9, 3)):
            d.ellipse([x - 2, y - 1, x + 2, y + 3], '#a5602a'); d.line([x - 1, y, x + 1, y], '#5a2d18'); d.point((x, y), '#7da044'); d.point((x - 1, y + 1), '#e0a35c')
        d.line([(12, 0), (13, 4)], '#e8cf9a')
    art('takoyaki', tako); say('takoyaki', 'たこ焼き', 'Takoyaki')

    def soba(d):
        tray(d); d.ellipse([2, 3, 13, 10], '#a8662f')
        for i in range(5): d.arc([1 + i * 2, 3 + i % 2, 7 + i * 2, 9], 180, 350, '#d99b52')
        d.point([(5, 5), (10, 7)], '#7da044'); d.point([(8, 6), (4, 7)], '#d2691f'); d.rectangle([7, 3, 9, 4], '#d8344a')
    art('yakisoba', soba); say('yakisoba', '焼きそば', 'Yakisoba')

    def squid(body, dark, stick):
        def f(d):
            if stick: d.line([(1, 14), (5, 10)], '#d9bd84', 1)
            d.polygon([(14, 1), (9, 2), (12, 3), (6, 8), (8, 10), (13, 4), (14, 6)], body)
            for a, b in (((6, 8), (2, 9)), ((7, 9), (4, 12)), ((8, 10), (7, 14))): d.line([a, b], body)
            for p in (((9, 5), (11, 7)), ((8, 7), (9, 8))): d.line(p, dark)
            d.point((7, 9), '#231a1a')
        return f
    art('ikayaki', squid('#bd6731', '#6d2f17', True), True); say('ikayaki', 'いか焼き', 'Grilled Squid')
    art('squid', squid('#efe2dc', '#cdb1ad', False)); say('squid', 'いか', 'Raw Squid')

    def octo(d):
        d.ellipse([4, 1, 11, 8], '#c9544a'); d.point([(5, 3), (6, 2)], '#ee9b8c'); d.point([(6, 6), (9, 6)], '#1f1616')
        for pts in (((5, 8), (2, 10), (3, 13)), ((7, 8), (6, 11), (7, 14)), ((9, 8), (10, 11), (9, 14)), ((10, 8), (13, 10), (12, 13))): d.line(pts, '#b8443e', 2)
        d.point([(3, 12), (7, 12), (10, 12), (12, 11)], '#f0b7a8')
    art('octopus', octo); say('octopus', 'たこ', 'Raw Octopus')

    def chicken(d):
        d.polygon([(3, 7), (12, 7), (10, 14), (5, 14)], '#f3ead8')
        for x in (4, 8): d.line([(x + 1, 8), (x + 1, 13)], RED)
        for x, y in ((3, 4), (8, 3), (6, 1), (10, 5), (5, 5)): d.ellipse([x, y, x + 4, y + 4], '#b86a28'); d.point([(x + 1, y + 1), (x + 3, y + 2)], '#e8a953')
    art('karaage', chicken); say('karaage', '唐揚げ', 'Karaage')

    def frank(d):
        d.line([(1, 14), (5, 10)], '#d9bd84'); d.line([(5, 10), (12, 3)], '#a83a26', 4); d.line([(6, 8), (11, 3)], '#d86a4a')
        d.line([(7, 10), (9, 7), (10, 8), (12, 5)], '#efc337')
    art('frankfurter', frank, True); say('frankfurter', 'フランクフルト', 'Frankfurter')

    def apple(d): d.line([(2, 14), (7, 9)], '#e8dcc0'); d.ellipse([5, 2, 13, 10], '#c81f2a'); d.ellipse([7, 3, 9, 5], '#ff8d8a'); d.point((7, 4), '#ffffff'); d.line([(11, 8), (12, 6)], '#861019')
    art('candy_apple', apple, True); say('candy_apple', 'りんご飴', 'Candy Apple')

    def cotton(d):
        d.line([(3, 14), (7, 9)], '#e8dcc0')
        for b, c in (((4, 3, 11, 10), '#f7bdd2'), ((7, 1, 13, 7), '#fbd6e3'), ((3, 5, 7, 9), '#f0a3c0'), ((9, 5, 13, 9), '#f4b2ca')): d.ellipse(b, c)
        d.point([(9, 3), (6, 5), (10, 6)], '#ffffff')
    art('cotton_candy', cotton, True); say('cotton_candy', '綿あめ', 'Cotton Candy')

    def ramune(d):
        d.rectangle([6, 6, 10, 14], '#7cc8dc'); d.rectangle([7, 3, 9, 6], '#7cc8dc'); d.rectangle([6, 1, 10, 2], '#3a77c0'); d.line([(7, 7), (7, 13)], '#d6f2f7'); d.rectangle([6, 9, 10, 11], '#f3f3ee'); d.point([(8, 10)], RED); d.point((8, 5), '#e8fbff')
    art('ramune', ramune); say('ramune', 'ラムネ', 'Ramune')

    def noodle(d):
        d.ellipse([2, 4, 13, 13], '#e9c778')
        for i in range(5): d.arc([2 + i, 4 + i, 13 - i, 13 - i % 2], 20 + 60 * i, 260 + 60 * i, '#c79a48' if i % 2 else '#f6dfa0')
    art('noodles', noodle); say('noodles', '焼きそば用の麺', 'Yakisoba Noodles')

    def bowl(d): d.ellipse([2, 4, 13, 9], '#f0dfae'); d.polygon([(2, 7), (13, 7), (10, 13), (5, 13)], '#b9c2c6'); d.ellipse([3, 4, 12, 8], '#f0dfae'); d.point([(5, 5), (6, 5)], '#fff7dc'); d.line([(9, 5), (13, 1)], '#d9bd84', 1); d.line([(6, 12), (9, 12)], '#8e989d')
    art('batter', bowl); say('batter', '粉物の生地', 'Batter')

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
    craft('lantern_pole', ['L', 'S', 'S'], 1, L=ident('white_festival_lantern'), S='stick')
    craft('floodlight', ['GWG', 'WLW', ' I '], 1, G='glass', W='white_wool', L='glowstone', I='iron_ingot')
    for c in ('red', 'blue', 'yellow', 'green'): craft(f'{c}_canopy', ['CWC', 'SSS'], 6, C=c + '_wool', W='white_wool', S='stick')
    craft('white_canopy', ['WWW', 'SSS'], 6, W='white_wool', S='stick')
    for w, dye in dict(shaved_ice='light_blue_dye', takoyaki='red_dye', yakisoba='yellow_dye', ikayaki='blue_dye', karaage='orange_dye', goldfish='pink_dye', shooting='green_dye', masks='magenta_dye', headquarters='black_dye').items():
        mix(w + '_noren', 5, *[ident('plain_noren')] * 5, dye, 'paper')
    craft('plain_noren', ['SSS', 'RWR'], 5, S='stick', R='red_wool', W='white_wool')
    craft('red_white_curtain', ['RWR', 'RWR'], 8, R='red_wool', W='white_wool')
    craft('ice_flag', ['S', 'W', 'D'], 1, S='stick', W='white_wool', D='red_dye')
    for w, dye in (('festival', 'red'), ('fireworks', 'blue'), ('stalls', 'yellow')): craft(w + '_nobori', ['SW', 'SW', 'S '], 2, S='stick', W=dye + '_wool')
    craft('blue_sheet', ['CC'], 6, C='blue_carpet'); craft('straw_mat', ['WW'], 3, W='wheat')
    craft('stall_post', ['N', 'N', 'N'], 4, N='iron_nugget')
    for c in ('red', 'blue'): craft(f'{c}_stall_counter', ['SSS', 'CPC'], 3, S=slabs, C=c + '_carpet', P=planks)
    craft('wooden_stall_counter', ['SSS', 'T T', 'SSS'], 3, S=slabs, T='stick')
    craft('candy_apple_stand', ['AAA', 'SSS'], 1, A=ident('candy_apple'), S=slabs)
    craft('cotton_candy_rack', ['TTT', 'CCC', 'S S'], 1, T='stick', C=ident('cotton_candy'), S=slabs)
    craft('mask_rack', ['PPP', 'PDP', 'SSS'], 1, P='paper', D='red_dye', S=slabs)
    craft('pinwheel_rack', ['WWW', 'S S', 'S S'], 1, W=ident('pinwheel'), S='stick')
    craft('ramune_tub', ['RRR', 'NIN', 'NNN'], 1, R=ident('ramune'), I='ice', N='iron_nugget')
    craft('taiko', ['LPL', 'PNP', 'S S'], 1, L='leather', P=planks, N='note_block', S='stick')
    craft('yagura_post', ['RWR'], 6, R='red_dye', W='#minecraft:logs'); craft('yagura_railing', ['SSS', 'SRS'], 6, S='stick', R='red_dye')
    craft('festival_bench', ['CCC', 'SSS'], 3, C='red_carpet', S=slabs); craft('spectator_bench', ['SSS', 'N N'], 3, S=slabs, N='iron_nugget')
    craft('bamboo_lattice', ['BBB', 'SSS', 'BBB'], 6, B='bamboo', S='string'); craft('festival_board', ['SSS', 'PPP', 'T T'], 1, S=slabs, P='paper', T='stick')
    craft('trash_bins', ['N N', 'NNN'], 1, N='iron_ingot')
    craft('barricade', ['YBY', 'S S'], 4, Y='yellow_dye', B=planks, S='stick'); craft('traffic_cone', [' O ', 'OCO'], 4, O='orange_dye', C='clay_ball')
    craft('loudspeaker', ['INI', ' R ', ' I '], 1, I='iron_ingot', N='note_block', R='redstone'); craft('generator', ['III', 'RFR', 'III'], 1, I='iron_ingot', R='redstone', F='furnace')
    craft('gas_cylinder', [' N ', 'ICI', 'III'], 1, N='iron_nugget', I='iron_ingot', C='coal'); craft('cooler_box', ['WWW', 'BIB', 'BBB'], 1, W='white_dye', B='blue_dye', I='ice')
    craft('fire_buckets', ['WWW', 'SRS'], 1, W='water_bucket', S=slabs, R='red_dye'); craft('tube_rack', ['PPP', 'IGI', 'SSS'], 2, P='paper', I='iron_nugget', G='gunpowder', S=slabs)
    craft('shaved_ice_machine', ['III', 'IS ', 'BBB'], 1, I='iron_ingot', S='shears', B='blue_carpet')
    craft('takoyaki_griddle', ['CCC', 'IFI', 'RRR'], 1, C='copper_ingot', I='iron_ingot', F='campfire', R='red_carpet')
    craft('yakisoba_griddle', ['III', 'IFI', 'RRR'], 1, I='iron_ingot', F='campfire', R='red_carpet')
    craft('squid_grill', ['BBB', 'IFI', 'CCC'], 1, B='iron_bars', I='iron_ingot', F='campfire', C='blue_carpet')
    craft('karaage_fryer', ['I I', 'IUI', 'RFR'], 1, I='iron_ingot', U='cauldron', F='campfire', R='red_carpet')
    craft('goldfish_tank', ['B B', 'BWB'], 2, B='light_blue_dye', W='water_bucket'); craft('goldfish_bowl', ['G G', 'GWG', 'GGG'], 1, G='glass_pane', W='water_bucket')
    craft('prize_shelf', ['  C', ' CS', 'CSS'], 2, C='red_carpet', S=slabs)
    craft('poi', [' P', 'S '], 1, P='paper', S='stick'); craft('cork_rifle', ['  N', ' N ', 'WS '], 1, N='iron_nugget', W=planks, S='string'); craft('cork', ['LL'], 12, L='#minecraft:logs')
    craft('pinwheel', ['PDP', ' S '], 1, P='paper', D='red_dye', S='stick'); craft('festival_fan', ['P', 'B'], 1, P='paper', B='bamboo')
    for k, dye in (('fox', 'white'), ('hyottoko', 'brown'), ('oni', 'red')): craft(k + '_mask', ['PPP', 'PDP', ' S '], 1, P='paper', D=dye + '_dye', S='string')
    craft('remote_igniter', ['ERE', 'IBI', 'III'], 1, E='ender_pearl', R='redstone_torch', I='iron_ingot', B='stone_button')
    mix('batter', 3, 'wheat', 'wheat', 'egg'); mix('noodles', 3, 'wheat', 'wheat', 'wheat', 'egg')
    mix('candy_apple', 1, 'apple', 'sugar', 'sugar', 'stick'); mix('cotton_candy', 2, 'sugar', 'sugar', 'sugar', 'stick'); mix('frankfurter', 1, 'cooked_porkchop', 'stick')
    craft('ramune', ['S', 'P', 'G'], 1, S='sugar', P='potion', G='glass_bottle')


def data():
    survive = [dict(condition='minecraft:survives_explosion')]
    for n in loot:
        cond = list(survive)
        if n in DISHES: cond.append(dict(condition='minecraft:block_state_property', block=ident(n), properties=dict(eaten='0')))
        if n.endswith('_nobori'): cond.append(dict(condition='minecraft:block_state_property', block=ident(n), properties=dict(half='lower')))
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
        (ident('ramune'), 12), (ident('cotton_candy'), 10), ('cookie', 12), (ident('pinwheel'), 12), (ident('festival_fan'), 10), (ident('fox_mask'), 6), (ident('hyottoko_mask'), 5), (ident('oni_mask'), 5),
        (ident('senko'), 10), (ident('susuki'), 10), ('emerald', 6), ('gold_ingot', 5), ('name_tag', 2), ('music_disc_cat', 1), ('diamond', 1), ('red_wool', 5), (ident('goldfish_bowl'), 4)])]))
    shells = [ident(n) for n in ('shiragiku', 'peony', 'nishiki', 'senrin', 'palm', 'saturn', 'kaleidoscope', 'golden_weep', 'double_core', 'smile')]
    put(D / 'loot_table/chests/launch_stores.json', dict(type='minecraft:chest', pools=[pick([(s, 1, (1, 4)) for s in shells], dict(type='minecraft:uniform', min=4, max=7)),
        pick([('gunpowder', 4, (4, 12)), ('paper', 4, (6, 18)), (ident('tiger_tail'), 2, (1, 3)), (ident('star_bouquet'), 2, (1, 3)), (ident('fountain'), 3, (2, 5)), (ident('gauge'), 1), (ident('remote_igniter'), 1)], 4)]))
    put(D / 'loot_table/gameplay/squid.json', dict(type='minecraft:entity', pools=[pick([(ident('squid'), 1, (1, 2))])]))
    put(D / 'loot_table/gameplay/octopus.json', dict(type='minecraft:fishing', pools=[dict(pick([(ident('octopus'), 2), (ident('squid'), 1)]), conditions=[dict(condition='minecraft:random_chance', chance=.12)])]))
    for name, tables in (('squid', ['entities/squid']), ('octopus', ['gameplay/fishing'])):
        put(D / 'loot_modifiers' / f'{name}.json', dict(type='neoforge:add_table', conditions=[dict(condition='neoforge:loot_table_id', loot_table_id='minecraft:' + t) for t in tables], table=ident('gameplay/' + name)))
    put(BASE / 'data/neoforge/loot_modifiers/global_loot_modifiers.json', dict(replace=False, entries=[ident('squid'), ident('octopus')]))
    put(BASE / 'data/minecraft/tags/point_of_interest_type/acquirable_job_site.json', dict(values=[ident(j[0]) for j in JOBS]))
    put(D / 'tags/worldgen/structure/holds_festivals.json', dict(values=['#minecraft:village'] + [dict(id='japanese_hot_springs:' + t, required=False) for t in ('onsen_town', 'hillside_town', 'river_town')]))
    put(D / 'tags/worldgen/biome/has_structure/fireworks_venue.json', dict(values=['minecraft:' + b for b in ('plains', 'sunflower_plains', 'meadow', 'savanna', 'snowy_plains', 'forest', 'flower_forest', 'birch_forest', 'old_growth_birch_forest', 'cherry_grove', 'taiga', 'snowy_taiga', 'savanna_plateau')]))
    put(D / 'worldgen/structure/fireworks_venue.json', dict(type=ident('fireworks_venue'), biomes='#' + ident('has_structure/fireworks_venue'), step='top_layer_modification', terrain_adaptation='beard_thin', spawn_overrides=dict(monster=dict(bounding_box='piece', spawns=[]))))
    put(D / 'worldgen/structure_set/fireworks_venue.json', dict(structures=[dict(structure=ident('fireworks_venue'), weight=1)],
        placement=dict(type='minecraft:random_spread', salt=508271093, spacing=64, separation=32, exclusion_zone=dict(other_set='minecraft:villages', chunk_count=8))))
    metal = [n for n in loot if n in ('stall_post', 'floodlight', 'ramune_tub', 'spectator_bench', 'trash_bins', 'barricade', 'loudspeaker', 'generator', 'gas_cylinder', 'fire_buckets', 'shaved_ice_machine', 'takoyaki_griddle', 'yakisoba_griddle', 'squid_grill', 'karaage_fryer')]
    for tool, extra in (('axe', [n for n in loot if n not in metal and n not in DISHES]), ('pickaxe', metal)):
        path = BASE / f'data/minecraft/tags/block/mineable/{tool}.json'
        old = json.loads(path.read_text())['values'] if path.exists() else []
        put(path, dict(values=old + [ident(n) for n in extra if ident(n) not in old]))


TEXT = {
 f'itemGroup.{NS}.fair': ('Japanese Festivals：屋台と会場', 'Japanese Festivals: Stalls and Venue'),
 f'subtitles.{NS}.taiko': ('和太鼓が鳴る', 'Taiko booms'),
 f'filled_map.{NS}.fireworks_venue': ('花火大会の地図', 'Fireworks Festival Map'),
 f'commands.{NS}.hold': ('祭りの屋台を%s軒出しました', 'Set up a festival with %s stalls'),
 f'commands.{NS}.show': ('%s, %s の会場で花火を打ち上げました', 'Fired a show at the ground at %s, %s'),
 f'commands.{NS}.none': ('近くに花火大会の会場がありません', 'There is no launch ground nearby'),
 'cook': dict(set_down=('スニーク＋右クリックで置く', 'Sneak + right-click to set it down'), add=('%s を入れる', 'Add %s'), wait=('火が通るのを待っています', 'Cooking. Wait a moment'), take=('できあがり。右クリックで受け取る', 'Ready. Right-click to take it'), crank=('ハンドルを回して氷を削る（右クリック）', 'Turn the crank to shave the ice (right-click)'),
    quarter=('千枚通しで90度返す（右クリック）', 'Turn the balls a quarter (right-click)'), turn=('くるりと返して丸くする（右クリック）', 'Turn them over into balls (right-click)'), stir=('ヘラで炒める（右クリック）', 'Stir with the spatulas (right-click)'),
    flip=('裏返す（右クリック）', 'Flip it (right-click)'), sauce=('しょうゆだれを塗る（右クリック）', 'Brush on the soy sauce (right-click)'), lift=('油から上げて空気に触れさせる（右クリック）', 'Lift them out of the oil for a moment (right-click)')),
 'fish': dict(how=('ポイを手に持ち、水面を狙って右クリックを押し続けます。金魚の下で離すとすくえます', 'Hold a paper scoop and keep right-click pressed over the water. Let go under a fish'), torn=('ポイの紙が破れた！', 'The paper tore!'), missed=('逃げられた', 'It got away'), caught=('%sをすくった！', 'You scooped a %s!')),
 'shooting': dict(how=('コルク銃で景品を撃ち落とします。上の角を狙うと倒れやすくなります', 'Knock the prizes off with a cork rifle. Aim for the top'), won=('%sを落とした！', 'You won: %s'), wobble=('ぐらついた。もう一発！', 'It wobbles. Once more!'), empty=('コルク弾がありません', 'No corks left')),
 'igniter': dict(linked=('登録しました（%s台）', 'Linked (%s)'), unlinked=('登録を外しました（残り%s台）', 'Unlinked (%s left)'), full=('登録できるのは%s台までです', 'It holds up to %s launchers'), empty=('スニークしながら打ち上げ台を右クリックして登録してください', 'Sneak and right-click a launcher to link it'),
    elsewhere=('登録した台は別のディメンションにあります', 'The linked launchers are in another dimension'), fire=('%s台に点火の合図を送りました', 'Signal sent to %s launchers'), together=('打つ間隔: 同時', 'Interval: all at once'), gap=('打つ間隔: %s秒', 'Interval: %s s'), links=('登録: %s台', 'Linked: %s'),
    **{'tip.0': ('スニーク＋右クリック（打ち上げ台）で登録・解除', 'Sneak + right-click a launcher to link or unlink it'), 'tip.1': ('右クリックで点火。どれだけ離れていても届きます', 'Right-click to fire, from any distance'), 'tip.2': ('スニーク＋右クリック（空中）で打つ間隔を変更', 'Sneak + right-click the air to change the interval')}),
 'works': dict(shaved_ice=('かき氷づくり', 'Shaving Ice'), takoyaki=('たこ焼きづくり', 'Making Takoyaki'), yakisoba=('焼きそばづくり', 'Making Yakisoba'), ikayaki=('いか焼きづくり', 'Grilling Squid'), karaage=('唐揚げづくり', 'Frying Karaage')),
}
STEP = dict(shaved_ice=('氷を入れ、空いた手で3回ハンドルを回す。最後に入れた材料で味が決まる。', 'Add ice and turn the crank 3 times. The last ingredient decides the flavour.'),
 takoyaki=('生地、たこの順に入れる。焼けたら空いた手で返し、もう一度焼いて丸くする。', 'Add batter, then octopus. Turn the balls with an empty hand twice while they cook.'),
 yakisoba=('豚肉、にんじん、麺の順に入れる。空いた手で2回炒める。', 'Add pork, carrot and noodles. Stir twice with an empty hand.'),
 ikayaki=('いかをのせて焼く。裏返し、最後にたれを塗る。', 'Grill the squid, flip it and brush on the sauce.'),
 karaage=('鶏肉、生地の順に入れて揚げる。一度上げて二度揚げにする。', 'Add chicken and batter. Lift it once and fry it a second time.'))


def lang():
    for i, code in enumerate(('ja_jp', 'en_us')):
        path = A / 'lang' / f'{code}.json'
        s = json.loads(path.read_text())
        for k, v in names.items(): s[k] = v[i]
        for k, v in TEXT.items():
            if isinstance(v, tuple): s[k] = v[i]
            else:
                for sub, t in v.items(): s[f'{k}.{NS}.{sub}'] = t[i]
        for k, v in STEP.items(): s[f'works.{NS}.{k}.step'] = v[i]
        put(path, s)


def generate():
    textures()
    plain('water_blue', '#5aa9cc', 4)
    lights(); cloths(); stalls(); square(); staff(); appliances(); games(); served(); items(); villagers(); recipes(); data(); lang()
