"""Single soft, uneven density map. The renderer layers rotated copies in 3D."""
from pathlib import Path
from PIL import Image
import numpy as np
from scipy.ndimage import gaussian_filter

def generate(root):
    rng = np.random.default_rng(451)
    y,x = np.mgrid[-7.5:8:1,-7.5:8:1]/7.5
    radius = np.hypot(x,y)
    density = np.zeros_like(radius)
    for scale,weight in [(1.6,.25),(.6,.15),(.15,.075)]:
        cloud = gaussian_filter(rng.normal(size=x.shape),scale)
        density += weight * cloud/cloud.std()
    field = np.maximum(0, 1-radius**2)**2 * np.clip(.67+density,.08,1)
    tex = root/'textures'
    Image.fromarray(np.rint(field*255).astype('uint8')).convert('RGBA').save(tex/'smoke.png')
    for sprite in ['smoke','glow']:
        (tex/(sprite+'.png.mcmeta')).write_text('{"texture":{"blur":true}}\n')

if __name__ == '__main__':
    generate(Path('src/main/resources/assets/japanese_festivals'))
