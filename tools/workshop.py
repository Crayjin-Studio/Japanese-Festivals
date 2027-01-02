"""Neutral surface details for the workshop scene. Vertex colours tint them, so one sheet serves every design."""
from pathlib import Path
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, gaussian_filter1d

N = 64
rng = np.random.default_rng(1733)


def noise(sx, sy, n=N):
    x = gaussian_filter(rng.normal(size=(n, n)), (sy, sx), mode='wrap')
    return x / x.std()


def fibres(count, length, dark):
    """Short curved fibres, as in hand-made or recycled paper."""
    image = np.zeros((N, N))
    for _ in range(count):
        x, y, a = rng.uniform(0, N), rng.uniform(0, N), rng.uniform(0, np.pi)
        bend = rng.normal() * .05
        for _ in range(int(length * rng.uniform(.5, 1.3))):
            image[int(y) % N, int(x) % N] += dark * rng.uniform(.5, 1)
            x, y, a = x + np.cos(a), y + np.sin(a), a + bend
    return gaussian_filter(image, .45, mode='wrap')


def wood(rings, contrast):
    y = np.arange(N)[:, None] + 2.2 * gaussian_filter1d(noise(14, 5), 3, axis=1)
    grain = .5 + .5 * np.sin(2 * np.pi * y * rings / N)
    return .93 - contrast * grain ** 5 + .022 * noise(9, .5) + .012 * noise(.5, .5)


def granules(size, depth):
    """Packed grains, lit from above."""
    height = gaussian_filter(rng.normal(size=(N, N)), size, mode='wrap')
    dy, dx = np.gradient(height / height.std())
    return .72 + depth * (-dy - .4 * dx) + .05 * noise(.4, .4)


tiles = [
    wood(7, .17), wood(5, .30),                                                      # cypress, dark handle
    .9 + .028 * noise(.6, 7) + .03 * noise(5, 5) - fibres(80, 12, .13),              # kraft paper
    .955 + .018 * noise(4, 4) - fibres(46, 26, .06) + fibres(30, 20, .035),          # washi
    .87 + .05 * noise(2.6, 2.6) + .03 * noise(.6, .6) - fibres(150, 6, .16),         # pressed straw board
    granules(1.1, .13),                                                              # powder
    granules(1.9, .17),                                                              # coated star
    .78 + .2 * np.sin(2 * np.pi * (np.add.outer(np.arange(N), np.arange(N))) * 6 / N) + .04 * noise(.6, .6),  # twisted cord
    .84 + .10 * noise(.55, 14),                                                      # brush hair
    np.ones((N, N)),
    np.zeros((N, N)), np.zeros((N, N)), np.zeros((N, N)), np.zeros((N, N)), np.zeros((N, N)), np.zeros((N, N)),
]


def coarse(tile):
    """Sixteen pixels to a tile, like the textures of the game. The detail that averaging takes away comes back as contrast."""
    small = tile.reshape(16, N // 16, 16, N // 16).mean((1, 3))
    middle = small.mean()
    return middle + (small - middle) * min(2.2, tile.std() / max(small.std(), 1e-6))


def generate(root):
    sheet = np.vstack([np.hstack([coarse(t) for t in tiles[i:i + 4]]) for i in range(0, 16, 4)])
    grey = np.rint(np.clip(sheet, 0, 1) * 255).astype('uint8')
    rgba = np.dstack([grey] * 3 + [np.full_like(grey, 255)])
    # Soft contact shadow, in the alpha of the last tile.
    y, x = np.mgrid[-.94:.94:16j, -.94:.94:16j]
    rgba[-16:, -16:, :3] = 0
    rgba[-16:, -16:, 3] = np.rint(140 * np.clip(1 - np.hypot(x, y), 0, 1) ** 1.6)
    path = root / 'textures/workshop.png'
    Image.fromarray(rgba, 'RGBA').save(path)


if __name__ == '__main__':
    generate(Path('src/main/resources/assets/japanese_festivals'))
