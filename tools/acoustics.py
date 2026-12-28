"""Render new mono fireworks from measured 10 ms band energies and seeded noise."""
import json
import subprocess
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve, resample_poly

SR = 48000
LEVELS = json.loads(Path(__file__).with_name('band_levels.json').read_text())

def band(x, lo, hi):
    return sosfilt(butter(2,[lo,hi],btype='bandpass',fs=SR,output='sos'),x)

def generate(root, ns):
    rng=np.random.default_rng(295)
    folder=root/'sounds'
    folder.mkdir(exist_ok=True)
    events={}

    def texture(name, stretch=1., pitch=1.):
        # New phase, fine timing and spectrum on every take. Keep the rise and
        # the irregular changes in spectral balance of the measured reports.
        levels=np.array(LEVELS[name])
        t=np.arange(round(SR*.01*levels.shape[1]*stretch))/SR
        signal=np.zeros_like(t)
        edges=LEVELS['edges']
        for lo,hi,db in zip(edges,edges[1:],levels):
            noise=band(rng.normal(size=len(t)+4800),lo*pitch,hi*pitch)[4800:]
            env=np.interp(t,stretch*(.005+.01*np.arange(len(db))),10.**(db/20))
            signal+=noise/noise.std()*env*rng.uniform(.88,1.12)
        signal[:48]*=np.linspace(0,1,48)
        signal[-2400:]*=np.linspace(1,0,2400)
        return signal

    def layer(dest,src,gain,start=0.):
        n=round(SR*start)
        part=dest[n:n+len(src)]
        part+=gain*src[:len(part)]

    def air(x,cutoff):
        return sosfilt(butter(2,cutoff,fs=SR,output='sos'),x)

    def outdoor(x, presence):
        # Restore the attack on the direct path, especially after large shells are
        # pitched down. Let the shelf decay so the tail stays soft.
        t=np.arange(len(x))/SR
        detail=sosfilt(butter(1,1250,btype='highpass',fs=SR,output='sos'),x)
        return x+detail*presence*(.22+.78*np.exp(-t/.23))

    def diffuse(x,seconds,cutoff):
        t=np.arange(round(SR*seconds))/SR
        ir=air(rng.normal(size=len(t)),cutoff)*(1-np.exp(-t*75))*np.exp(-6*t/seconds)
        return fftconvolve(x,ir/np.linalg.norm(ir))[:len(x)]

    def save(key,num,x,peak):
        name=key+str(num)
        event=events.setdefault(key,dict(sounds=[]))
        if key not in ('echo','facade','reverb'):
            event['subtitle']=f'subtitles.{ns}.'+('burst' if key=='distant' else key.split('_')[0])
        event['sounds'].append(dict(name=f'{ns}:{name}',attenuation_distance=432))
        x=band(x,25,13000)
        x[:48]*=np.linspace(0,1,48)
        x[-4800:]*=np.linspace(1,0,4800)
        x=peak*x/max(abs(x))
        subprocess.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(SR),'-ac','1','-i','-',
                        '-fflags','+bitexact','-c:a','libvorbis','-q:a','6',str(folder/(name+'.ogg'))],input=x.astype('<f4').tobytes(),check=True)

    for i in range(3):
        launch=np.zeros(2*SR)
        layer(launch,texture('lift',rng.uniform(.84,1.1),.86),1)
        layer(launch,texture('deep',1.12,.85),.24,.009)
        launch=np.tanh(launch*.88)
        lift=launch+.08*diffuse(launch,1.25,2000)
        direct=outdoor(lift,.7)
        save('launch',i,direct,.75)
        save('launch_mid',i,air(direct,6800),.73)
        save('launch_far',i,air(direct,3600),.73)
        save('launch_inside',i,air(lift,510),.73)
        save('launch_water',i,air(lift,185),.73)

        boom=np.zeros(4*SR)
        layer(boom,texture('front',rng.uniform(.92,1.14),.92),.84)
        layer(boom,texture('body',rng.uniform(1.03,1.31),.86),.92,rng.uniform(.022,.052))
        layer(boom,texture('decay',rng.uniform(1.05,1.22),.8),1.15,.29)
        # A brief wavefront followed by a broader, aperiodic chest thump.
        t=np.arange(len(boom))/SR
        pressure=band(rng.normal(size=len(t)),31,84)
        pressure=pressure*np.exp(-t/.19)*(1-np.exp(-t*165))
        pressure/=np.sqrt(np.mean(pressure[:4800]**2))
        boom+=.78*pressure+1.18*(1-320*t)*np.exp(-320*t)
        boom=np.tanh(boom*.76)
        # Keep the sub-bass transient distinct even when the crack is saturated.
        boom=.78*boom+.32*air(np.tanh(pressure*1.7),105)
        boom+=.048*diffuse(boom,2.1,1300)
        direct=outdoor(boom,1.35)
        save('burst',i,direct,.84)
        # Bake the spectra, not a second simultaneous voice of a different take.
        save('burst_mid',i,air(direct,7400),.83)
        save('burst_soft',i,air(direct,4900),.81)
        save('burst_inside',i,air(boom,490)+.13*air(diffuse(boom,.52,720),580),.78)
        save('burst_water',i,air(air(boom,215),190),.74)
        save('distant',i,air(direct,2900)+.075*diffuse(boom,2.3,900),.8)
        # Short, bright wall returns vs. scattered, rolled-off hillside returns.
        save('facade',i,air(boom,2600)*.7+.09*diffuse(boom,.68,2100),.76)
        save('echo',i,air(boom,680)*.19+.39*diffuse(boom,3.5,1100),.74)

    # Scattered returns, without another hard attack at each bounce.
    rng=np.random.default_rng(1182)
    for i in range(3):
        tail=texture('body',1.28,.78)
        save('reverb',i,air(diffuse(tail,1.84,640),540),.54)

    rng=np.random.default_rng(296)
    for i in range(3):
        sparks=np.zeros(4*SR)
        grains=[texture('snap',1,1.05) for _ in range(6)]
        for _ in range(26):
            start=rng.beta(1.45,3)*2.55
            for _ in range(rng.integers(5,14)):
                pop=resample_poly(grains[rng.integers(len(grains))],3,rng.integers(10,26))
                pop=pop[:3600]*np.exp(-np.arange(min(len(pop),3600))/1150)
                layer(sparks,pop,rng.uniform(.18,.9)**2,start+rng.exponential(.05))
        sparks=band(sparks,530,7800)
        save('crackle',i,sparks+.12*diffuse(sparks,1.6,3300),.46)
        save('crackle_mid',i,air(sparks,4600),.4)
        save('crackle_far',i,air(sparks,2350),.35)
        save('crackle_inside',i,air(sparks,550),.29)
        save('crackle_water',i,air(sparks,220),.2)

    # Short impacts in a loose frame, driven in uneven groups by the decaying wave.
    rng=np.random.default_rng(491)
    for i in range(3):
        glass=np.zeros(round(.72*SR))
        paper=np.zeros_like(glass)
        t=np.arange(round(.13*SR))/SR
        for onset in (.003,.096,.218,.36):
            for j in range(rng.integers(2,5)):
                delay=onset+.014*j+rng.uniform(0,.009)
                amp=np.exp(-delay*6)*rng.uniform(.44,1.)
                grain=rng.normal(size=len(t))
                frame=band(grain,140,570)*np.exp(-t*54)
                tap=band(grain,1600,5100)*np.exp(-t*280)
                pane=band(grain,775+i*80,920+i*80)*np.exp(-t*28)
                layer(glass,frame+tap*.38+pane*1.4,amp,delay)
                rustle=band(grain,380,2350)*np.exp(-t*27)*(1-np.exp(-t*270))
                layer(paper,frame+rustle*.62,amp,delay)
        save('glass',i,glass,.61)
        save('shoji',i,paper,.59)
    (root/'sounds.json').write_text(json.dumps(events,indent=2)+'\n')

if __name__=='__main__':
    generate(Path('src/main/resources/assets/japanese_festivals'),'japanese_festivals')
