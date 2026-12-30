"""Edit CC0 field recordings into the mod's sound events.

Walls, air and reverberation are not baked in; the spatial engine adds them in the game.
No oscillators and no generated noise: every sample comes from tools/recordings.
Allowed edits are trimming, layering, playback speed, equalisation and gain.
"""
import json
import subprocess
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache
from pathlib import Path

import numpy as np
from scipy.ndimage import maximum_filter1d, uniform_filter1d
from scipy.signal import butter, resample_poly, sosfilt, sosfiltfilt

SR = 48000
TAKES = Path(__file__).with_name('recordings')


@lru_cache(None)
def take(name):
    raw = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', str(TAKES / f'{name}.flac'),
                                   '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'])
    x = np.frombuffer(raw, '<f4').astype(float)
    return x / abs(x).max()


def sec(t):
    return round(SR * t)


def speed(x, rate):
    """Varispeed, as a tape machine would. Below 1 is lower and longer."""
    n = round(rate * 100)
    return resample_poly(x, 100, n) if n != 100 else x.copy()


def low(x, f, order=2):
    return sosfilt(butter(order, f, fs=SR, output='sos'), x)


def high(x, f, order=2):
    return sosfilt(butter(order, f, btype='high', fs=SR, output='sos'), x)


def fades(x, attack=.001, release=.05):
    x = x.copy()
    a, r = max(1, sec(attack)), min(len(x), max(1, sec(release)))
    x[:a] *= np.linspace(0, 1, a)
    x[-r:] *= np.cos(np.linspace(0, np.pi / 2, r)) ** 2
    return x


def cut(name, start=0., length=99., attack=.004, release=.06):
    return fades(take(name)[sec(start):sec(start + length)], attack, release)


def hit(name, start=0., length=99.):
    """Trim to the wavefront of a report, keeping one millisecond before it."""
    x = take(name)[sec(start):sec(start + length)]
    loud = abs(x) > .33 * abs(x[:sec(.5)]).max()
    return fades(x[max(0, int(np.argmax(loud)) - sec(.001)):], .0008, .12)


def decay(x, seconds):
    """Lower room tone after the event without touching the attack."""
    t = np.arange(len(x)) / SR
    return x * np.minimum(1, np.exp(-(t - seconds) / (seconds * .55)))


def mix(length, *layers):
    out = np.zeros(sec(length))
    for x, gain, start in layers:
        n = sec(start)
        part = out[n:n + len(x)]
        part += gain * x[:len(part)]
    return out


def level(x, peak=.97, drive=1.):
    """Look-ahead limiter. It holds down single peaks so the body of a boom can be loud."""
    x = x / abs(x).max() * drive
    window = sec(.004)
    need = maximum_filter1d(abs(x), 2 * window + 1)
    gain = uniform_filter1d(np.minimum(1, 1 / np.maximum(need, 1e-9)), window)
    # A slow release keeps the low end from being folded into distortion.
    held = -maximum_filter1d(-gain, sec(.03), origin=sec(.03) // 2 - 1) if drive > 1 else gain
    y = x * uniform_filter1d(held, window)
    return peak * y / abs(y).max()


def body(x, presence=.7, dull=1100, after=.9):
    """Lift the audible part of a boom, then let the air close over its tail."""
    x = x + presence * high(x, 170, 1) + .5 * presence * high(x, 1600, 1)
    t = np.arange(len(x)) / SR
    closed = 1 / (1 + np.exp(-(t - after - .5) / .22))
    return x * (1 - closed) + low(low(x, dull), dull) * closed


def generate(root, ns):
    folder = root / 'sounds'
    folder.mkdir(exist_ok=True)
    for old in folder.glob('*.ogg'):
        old.unlink()
    events, jobs = {}, []
    foley = {'roll', 'scoop', 'press', 'paper', 'mallet', 'tape', 'brush', 'join', 'ignite', 'pack', 'taiko_rim', 'cork'}
    quiet = foley | {'echo', 'facade', 'rumble'}

    def save(key, x, peak=.97, drive=1., release=.25, floor=30):
        event = events.setdefault(key, dict(sounds=[]))
        if key not in quiet:
            event['subtitle'] = f'subtitles.{ns}.' + key.removeprefix('big_')
        name = f"{key}{len(event['sounds'])}"
        entry = dict(name=f'{ns}:{name}')
        if key not in foley and key != 'rumble':
            entry['attenuation_distance'] = 80 if key == 'taiko' else 432
        event['sounds'].append(entry)
        channels = np.atleast_2d(x)
        channels = np.array([high(c, floor) for c in channels])
        channels = np.array([fades(level(c, peak, drive), .0008, release) for c in channels])
        jobs.append((folder / f'{name}.ogg', len(channels), channels.T.astype('<f4').tobytes()))

    # Lift charge: a short, dull cannon thump, gas leaving the tube and a trace of slapback.
    for shot, rate, gas in [('lift_shot', .74, 1.1), ('lift_mortar', .62, .95), ('lift_shot', .63, .85), ('boom_series', .8, 1.)]:
        x = mix(1.9, (decay(low(speed(hit('boom_river'), rate * 1.25), 900), .28), 1., 0),
                (decay(speed(hit(shot), rate), .24), .62, .0005),
                (decay(speed(hit('shells_a'), rate), .16), .3, .001),
                (low(speed(cut('whoosh', .1, .7, .03, .3), gas * .72), 3800), .17, .035),
                (decay(low(speed(hit('valley'), .9), 900), .5), .3, .055))
        save('launch', body(x, .5), .94, 1.9, .5)

    # Rising whistle attached to the shell (nobori-bue). Slowed to the pitch of a full-size flute.
    for name, rate, length in [('whistle_a', .52, 2.15), ('whistle_b', .56, 2.35), ('whistle_c', .5, 2.2), ('whistle_a', .57, 2.15)]:
        x = high(speed(cut(name, 0, length, .01, .25), rate), 850, 4)
        # Follow the recorded flutter, but even out its long fall in level.
        envelope = np.sqrt(uniform_filter1d(x * x, sec(.35))) + 1e-4
        x = x / (envelope / envelope.max()) ** .72
        tone = low(x, 6200)
        t = np.arange(len(tone)) / SR
        tone *= np.minimum(1, t / .16) ** 1.5 * (1 - .42 * t / t[-1])
        # The open sky answers softly a moment later.
        x = mix(t[-1] + .3, (tone, 1, 0), (low(tone, 2600), .15, .11), (low(tone, 2000), .09, .23))
        save('whistle', x, .8, 1.5, .5, 700)

    # Bursts. The crack, the chest thump and the rolling tail come from different real shells.
    recipes = [('boom_field', 'boom_river', 'boom_night', 1.), ('boom_night', 'boom_field', 'boom_river', .94),
               ('boom_close', 'boom_river', 'shells_b', 1.05), ('boom_burst', 'boom_river', 'boom_reverb', .9)]
    for crack, core, tail, rate in recipes:
        x = mix(4.4, (decay(high(hit(crack), 140), .34), .92, 0),
                (decay(speed(hit(core), .9 * rate), .95), 1.05, .0015),
                (low(decay(speed(hit('boom_river'), .72 * rate), .42), 210), .5, .003),
                (decay(speed(hit(tail), .82 * rate), 1.2), .42, .018),
                (low(hit('valley'), 1700), .2, .16))
        save('burst', body(x, .8), .97, 2.5, 1.4)
        # Shaku shells and up: a slower, much heavier front and several seconds of roll.
        x = mix(6.6, (decay(high(speed(hit(crack), .78), 100), .42), .86, 0),
                (decay(speed(hit(core), .6 * rate), 1.7), 1.15, .002),
                (low(decay(speed(hit('boom_river'), .5 * rate), .8), 150), .6, .004),
                (decay(speed(hit('shells_b'), .66 * rate), 1.4), .4, .012),
                (decay(speed(hit(tail), .55 * rate), 2.2), .5, .06),
                (low(speed(hit('valley'), .8), 1200), .32, .22))
        save('big_burst', body(x, .55, 800, 1.7), .98, 3., 2.6)

    # Wide roll after a large report. Each ear hears a different take, so it surrounds the listener.
    for left, right in [('valley', 'boom_deep'), ('boom_night', 'valley'), ('boom_deep', 'shells_b')]:
        ears = []
        for name, other in [(left, 'boom_river'), (right, 'boom_night')]:
            x = mix(6.5, (low(speed(hit(name), .62), 520), 1, 0), (low(speed(hit(other), .55), 300), .8, .08),
                    (low(speed(hit('valley'), .7), 420), .8, .35))
            t = np.arange(len(x)) / SR
            ears.append(level(x * np.minimum(1, t / .14) ** 1.3 * np.exp(-t / 2.4), .7, 2.2))
        save('rumble', np.array(ears), .7, 1., 2.8)

    # Festival drum: hand drums slowed to the size of a barrel, with the stick on top and the hollow body below.
    for skin, rate in [('drum_a', .3), ('drum_b', .25), ('drum_a', .27)]:
        x = mix(1.6, (decay(low(speed(hit(skin), rate), 900), .5), 1, 0),
                (decay(low(speed(hit('drum_c'), .46), 420), .55), .8, .002),
                (decay(speed(hit('tap_b'), .7), .05), .16, 0))
        save('taiko', x, .92, 1.4, .5, 45)
    for i in range(3):
        save('taiko_rim', mix(.4, (speed(hit(f'tap_{"acd"[i]}'), 1.05), 1, 0), (decay(speed(hit('drum_a'), .8), .08), .3, 0)), .7, 1.2, .1, 120)
    # A cork leaving the barrel of a toy rifle: the pop of a real stopper and a short push of air.
    for rate in (.82, .9, .76):
        save('cork', mix(.35, (decay(speed(cut('stopper', 0, .4, .0008, .2), rate), .07), 1, 0), (decay(low(speed(hit('drum_c'), 1.1), 600), .06), .4, .001)), .8, 1.3, .1, 90)

    # Returns from terrain and walls.
    for i, name in enumerate(['valley', 'boom_deep', 'boom_night']):
        x = hit(name)
        t = np.arange(len(x)) / SR
        rounded = low(x, 900) * np.minimum(1, t / .05)
        save('echo', mix(4, (rounded, 1, 0), (low(hit('valley'), 650), .7, .12)), .74, 1.8, 1.6)
        save('facade', mix(1.8, (low(decay(hit(['boom_reverb', 'boom_series', 'boom_field'][i]), .35), 2600), 1, 0),
                           (low(hit('valley'), 1500), .3, .06)), .76, 1.6, .7)

    # Small shells inside a thousand-flowers break, or strung along the climb.
    pops = ['pop_a', 'pop_b', 'pop_c', 'pop_d', 'pop_e']
    for i in range(4):
        x = mix(1.3, (hit(pops[i]), 1, 0), (decay(speed(hit('boom_field'), 1.5), .2), .5, 0))
        save('pop', x, .82, 1.7, .5)
    # Fixed order of arrival, from the time spread of the florets rather than a machine-like roll.
    order = np.random.default_rng(24)
    for _ in range(3):
        layers = []
        for i, start in enumerate(np.sort(order.beta(2.1, 2.6, 23)) * .62):
            pop = decay(speed(hit(pops[i % 5]), order.uniform(.78, 1.16)), .16)
            layers += [(pop, order.uniform(.4, 1), start), (low(hit('valley'), 1200)[:sec(1.2)], .03, start + .1)]
        save('volley', mix(2.2, *layers), .88, 1.8, .8)

    # Crackling comets, falling brocade and whirling bees.
    for i, name in enumerate(['crackle_a', 'crackle_b', 'crackle_c']):
        for start in (.2, 3.5):
            x = speed(cut(name, start, 2.9, .02, .4), .93)
            t = np.arange(len(x)) / SR
            x = high(x * np.minimum(1, t / .25) * np.exp(-np.maximum(0, t - 1.2) / .8), 260)
            x = mix(3.4, (x, 1, 0), (low(x, 2400), .16, .09), (low(x, 1500), .1, .21))
            save('crackle', x, .62, 1.5, .8)
        x = mix(4.4, (high(speed(cut(['fizz_a', 'fizz_b', 'fuse'][i], .1, 3.6, .5, 1.6), .86), 420), 1, 0),
                (high(speed(cut('fuse', i * 1.5, 3.4, .6, 1.8), 1.1), 900), .4, .1),
                (high(cut(name, 1.5, 3.2, .9, 1.4), 1200), .3, .5))
        save('sizzle', low(x, 9000), .42, 1.5, 1.7, 300)
        x = mix(3.4, (high(speed(take('whirl_a'), [.86, 1, .93][i]), 330), 1, .02),
                (high(speed(take('whirl_b'), [1.05, .88, .97][i]), 330), .95, .13),
                (high(speed(take('whirl_a'), [1.17, 1.1, .8][i]), 330), .7, .52),
                (high(cut('fizz_b', .2, 3, .2, 1.4), 500), .5, .05))
        save('swarm', x, .66, 1.8, .9, 280)

    # Window and paper-screen frames, struck unevenly by the passing wave.
    for i in range(3):
        beats = [0, .071, .118, .204, .263, .371, .49]
        frame = [(decay(speed(hit(f'tap_{"abcd"[(i + k) % 4]}'), .72), .05), .9 * .72 ** k, at) for k, at in enumerate(beats)]
        glass = [(high(cut('bottles', .4 + i * 1.6 + k * .17, .16, .002, .1), 700), .42 * .74 ** k, at + .004) for k, at in enumerate(beats)]
        paper = [(low(cut('paper_d', .3 + i * .8 + k * .19, .15, .004, .1), 2600), .7 * .76 ** k, at + .003) for k, at in enumerate(beats)]
        door = [(low(speed(hit('door', 2.2 if i % 2 else 8.1), .9), 1800)[:sec(.5)], .6, 0)]
        save('glass', mix(.9, *frame, *glass), .62, 1.3, .3, 90)
        save('shoji', mix(.9, *frame, *paper, *door), .6, 1.3, .3, 80)

    # Workshop foley.
    for i in range(3):
        save('roll', low(speed(cut(['stars_roll', 'stars_roll_b', 'stars_roll'][i], [0, .3, 3.2][i], 1.5, .08, .35), .8), 7000), .5, 1.3, .3, 130)
        shakes = take('stars_shake')
        spots = [n for n in range(sec(.1), len(shakes) - sec(.6), sec(.02)) if abs(shakes[n:n + sec(.02)]).max() > .3]
        first = spots[len(spots) * i // 3]
        save('scoop', low(speed(fades(shakes[max(0, first - sec(.03)):first + sec(.45)], .01, .2), .86), 7500), .5, 1.2, .1, 120)
        save('pack', mix(.6, (low(speed(cut('stars_shake', .7 + 1.5 * i, .5, .01, .3), .7), 3600), .8, 0),
                         (low(cut('paper_b', .2 + .3 * i, .5, .03, .2), 4200), .5, .03)), .4, 1.2, .1, 120)
        save('press', mix(.9, (low(speed(hit('knock'), .62), 1800), 1, .05), (cut('paper_b', .05 + .3 * i, .6, .03, .3), .55, 0)), .55, 1.2, .2, 70)
        save('paper', cut(['paper_a', 'paper_b', 'paper_a'][i], [.1, .3, 1.1][i], .7, .03, .25), .4, 1.3, .1, 110)
        save('join', mix(.7, (speed(hit('knock'), [.8, .74, .86][i]), 1, 0), (low(speed(hit('tap_b'), .6), 900), .7, .001)), .6, 1.2, .2, 70)
        save('tape', cut(['tape_a', 'tape_b', 'tape_a'][i], [.05, .4, .15][i], 1.3, .02, .1), .42, 1.3, .1, 150)
        save('brush', low(cut(['brush_a', 'brush_a', 'brush_b'][i], [.05, .7, .1][i], .56, .03, .15), 7000), .4, 1.3, .1, 160)
        save('ignite', cut(f'match_{"abc"[i]}', 0, .95, .01, .4), .5, 1.3, .3, 160)
    for i in range(4):
        save('mallet', mix(.45, (speed(hit(f'tap_{"abcd"[i]}'), .78), 1, 0), (low(cut('paper_b', .1 + .25 * i, .2, .01, .1), 2500), .12, 0)), .62, 1.1, .1, 80)

    def encode(job):
        path, channels, data = job
        subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', str(channels), '-i', '-',
                        '-fflags', '+bitexact', '-c:a', 'libvorbis', '-q:a', '6', str(path)], input=data, check=True)
    list(ThreadPoolExecutor(4).map(encode, jobs))
    (root / 'sounds.json').write_text(json.dumps(events, indent=2) + '\n')


if __name__ == '__main__':
    generate(Path('src/main/resources/assets/japanese_festivals'), 'japanese_festivals')
