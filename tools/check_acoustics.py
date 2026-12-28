"""Check decoded mono assets, subtitle keys and high-frequency energy after Vorbis compression."""
import json
from pathlib import Path
import subprocess

import numpy as np

assets = Path('src/main/resources/assets/japanese_festivals')
events = json.loads((assets / 'sounds.json').read_text())
languages = [json.loads((assets / 'lang' / f'{lang}.json').read_text()) for lang in ('ja_jp', 'en_us')]


def high_band(path):
    raw = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', str(path), '-f', 'f32le', '-'])
    signal = np.frombuffer(raw, dtype='<f4')
    assert np.isfinite(signal).all() and .01 < abs(signal).max() < 1, path
    power = abs(np.fft.rfft(signal)) ** 2
    # 2 kHz is 1/12 of the Nyquist frequency at 48 kHz.
    return 10 * np.log10(power[len(power) // 12:].sum() / power.sum())


energy = {}
for name, event in events.items():
    if 'subtitle' in event:
        assert all(event['subtitle'] in lang for lang in languages), name
    files = [assets / 'sounds' / (s['name'].split(':')[1] + '.ogg') for s in event['sounds']]
    assert len(set(files)) == 3, name
    energy[name] = np.mean([high_band(path) for path in files])

for stages in ('burst burst_mid burst_soft distant burst_inside burst_water',
               'launch launch_mid launch_far launch_inside launch_water',
               'crackle crackle_mid crackle_far crackle_inside crackle_water'):
    levels = [energy[s] for s in stages.split()]
    print(stages, np.round(levels, 1), 'dB')
    assert all(a > b for a, b in zip(levels, levels[1:])), stages

# Outdoor reports must retain the crack even at the distance of a large shell.
# Compare relative band energy to the near take, independent of playback volume.
for near, far, max_loss in [('burst', 'burst_soft', 4), ('burst', 'distant', 8),
                            ('launch', 'launch_far', 6), ('crackle', 'crackle_far', 6)]:
    assert energy[near] - energy[far] < max_loss, f'{far} loses too much treble outdoors'
