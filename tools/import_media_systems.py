"""Copy the spatial acoustics engine of Media Systems (MIT) into this mod.

Usage: python3 tools/import_media_systems.py <checkout of github.com/haruyq/Media-Systems>

The DSP, probe, mixer and output sources are taken as they are. Only what ties them to the other mod
changes: the package name (so both mods can be installed together), config, event hooks and mixins.
"""
import re
import subprocess
import sys
from pathlib import Path

source = Path(sys.argv[1])
java = source / 'src/main/java/org/haruyq/mediasystems'
target = Path('src/main/java/net/japanesefestivals/acoustics')
package = 'net.japanesefestivals.acoustics'
commit = subprocess.check_output(['git', '-C', str(source), 'rev-parse', 'HEAD'], text=True).strip()

files = ['audio/AcousticDsp', 'audio/AcousticMaterialRegistry', 'audio/AcousticProbe', 'audio/AcousticZoneRegistry',
         'audio/AudioSourceNode', 'audio/MasterAudioOutput', 'audio/SpatialAudioClient', 'audio/SpatialAudioMixer',
         'api/audio/client/AcousticMaterials', 'api/audio/client/AcousticZones', 'api/audio/client/SpatialAudio',
         'platform/MsMath', 'platform/MsTags', 'playback/DopplerMath']


def cut(text, start, end, replacement=''):
    """Replace from start up to (not including) end. Fail loudly when the original has moved on."""
    a = text.index(start)
    return text[:a] + replacement + text[text.index(end, a):]


def swap(text, old, new):
    assert old in text, old
    return text.replace(old, new)


def convert(name):
    text = (java / f'{name}.java').read_text()
    if name.endswith('AcousticProbe'):
        text = swap(text, 'st.getBlock() instanceof AcousticPanelBlock', 'Soundproofing.panel(st)')
    # With Media Systems installed as well, both engines share what is known about blocks, zones and the room.
    if name.endswith('AcousticMaterialRegistry'):
        text = swap(text, '        return CACHE.computeIfAbsent(', '''        Material shared = MediaSystems.material(state);
        if (shared != null) return shared;
        return CACHE.computeIfAbsent(''')
    if name.endswith('SpatialAudioClient'):
        text = cut(text, '    public static void register() {', '    public static SpatialAudioMixer mixer()', '''    /** Called once per client tick, after new sounds have been added. */
    public static void tick() {
        onClientTick();
    }

    /** Called when the client enters, changes or leaves a level. */
    public static void levelChanged() {
        onLevelChanged();
    }

    public static void blockChanged(BlockPos pos) {
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < 64 * 64) {
            onBlocksChanged(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        }
    }

    public static boolean isActive() {
        return true;
    }

''')
        text = swap(text, '    private static volatile boolean registered;\n', '')
        text = swap(text, '        SpatialStreamFeeder.stopAll();\n', '')
        # Fireworks need every voice. Arrival times are scheduled by Reports beyond the engine's 350 ms limit.
        text = cut(text, '        // Sync live configuration values', '        // Refresh category volumes',
                   '        MIXER.configure(SpatialAudioMixer.MAX_INDIVIDUAL_VOICES_LIMIT, 128, false, 40.0f, 1.0f);\n\n')
        text = swap(text, 'AcousticZoneRegistry.applyOverrides(', 'MediaSystems.room(')
        text = swap(text, '''        } else if (moved) {
''', '''        } else {
''')
        text = swap(text, ', Workers.LIGHT)', ', net.minecraft.Util.backgroundExecutor())')
    text = re.sub(r'^package .*;', f'package {package};', text, count=1, flags=re.M)
    text = re.sub(r'^import org\.haruyq\.mediasystems\.(?:\w+\.)*?(?=[A-Z])([\w.]+);\n',
                  lambda m: f'import {package}.{m[1]};\n' if '.' in m[1] else '', text, flags=re.M)
    return ('// Copied from Media Systems, Copyright (c) 2026 haruyq.org, MIT License. See NOTICE.md.\n'
            '// Regenerate with tools/import_media_systems.py instead of editing.\n' + text)


target.mkdir(parents=True, exist_ok=True)
for name in files:
    (target / (name.split('/')[-1] + '.java')).write_text(convert(name))
license_text = (source / 'LICENSE').read_text()
Path('src/main/resources/META-INF').mkdir(parents=True, exist_ok=True)
notice = f'''# 同梱しているソフトウェア

## Media Systems（空間音響エンジン）

`src/main/java/net/japanesefestivals/acoustics` は [haruyq/Media-Systems](https://github.com/haruyq/Media-Systems) の
空間音響エンジンを取り込んだものです（コミット `{commit}`）。変更点は `tools/import_media_systems.py` にすべて書いてあります。

```
{license_text.strip()}
```
'''
Path('NOTICE.md').write_text(notice)
Path('src/main/resources/META-INF/NOTICE.md').write_text(notice)
