"""Check the packed sound assets: format, headroom, subtitles, silence before the attack and spectral balance."""
import json
import subprocess
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np

SR = 48000
assets = Path('src/main/resources/assets/japanese_festivals')
events = json.loads((assets / 'sounds.json').read_text())
languages = [json.loads((assets / 'lang' / f'{lang}.json').read_text()) for lang in ('ja_jp', 'en_us')]
files = {name: [assets / 'sounds' / (s['name'].split(':')[1] + '.ogg') for s in event['sounds']]
         for name, event in events.items()}


def measure(path):
    info = json.loads(subprocess.check_output(
        ['ffprobe', '-v', 'error', '-show_entries', 'stream=channels,sample_rate', '-of', 'json', str(path)]))['streams'][0]
    channels, rate = info['channels'], int(info['sample_rate'])
    raw = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', str(path), '-f', 'f32le', '-'])
    x = np.frombuffer(raw, '<f4').reshape(-1, channels).T
    power = (abs(np.fft.rfft(x)) ** 2).sum(0)
    f = np.fft.rfftfreq(x.shape[1], 1 / SR)
    share = lambda a, b: power[(f >= a) & (f < b)].sum() / power.sum()
    peak = abs(x).max()
    # Time from the first audible sample to the first strong one.
    front = np.argmax(abs(x).max(0) > .35 * peak) / SR
    # Strongest single spectral line: a synthetic tone stands out, a recording does not.
    line = power[f > 60].max() / power[f > 60].sum()
    return dict(channels=channels, rate=rate, peak=peak, front=front, seconds=x.shape[1] / SR, line=line,
                bands=[share(0, 60), share(60, 250), share(250, 2000), share(2000, SR)])


with ThreadPoolExecutor(4) as pool:
    facts = dict(zip([p for fs in files.values() for p in fs], pool.map(measure, [p for fs in files.values() for p in fs])))
assert set(facts) == set((assets / 'sounds').glob('*.ogg')), 'unused or missing files'

for name, paths in files.items():
    if 'subtitle' in events[name]:
        assert all(events[name]['subtitle'] in lang for lang in languages), name
    assert len(set(paths)) >= 3, name
    group = [facts[p] for p in paths]
    print(f'{name:10}', len(paths), 'peak %.2f' % max(g['peak'] for g in group), 'front %4.0f ms' % (1000 * max(g['front'] for g in group)),
          '%.1f s' % np.mean([g['seconds'] for g in group]), 'line %.3f' % max(g['line'] for g in group),
          'bands', np.round(np.mean([g['bands'] for g in group], 0), 2))
    for g in group:
        assert g['rate'] == SR and g['channels'] == (2 if name == 'rumble' else 1), name
        assert .05 < g['peak'] <= 1.12, name
        assert g['line'] < .06, f'{name} sounds like a pure tone'
    if name in ('burst', 'big_burst', 'launch', 'pop'):
        assert all(g['front'] < .012 for g in group), f'{name} has a soft front'
    if name in ('burst', 'big_burst'):
        # A chest thump needs 60 to 250 Hz, and small speakers need the range above it.
        assert all(g['bands'][1] > .2 and g['bands'][2] + g['bands'][3] > .12 for g in group), f'{name} lacks body'
