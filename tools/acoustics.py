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

    def diffuse(x,seconds,cutoff):
        t=np.arange(round(SR*seconds))/SR
        ir=air(rng.normal(size=len(t)),cutoff)*(1-np.exp(-t*75))*np.exp(-6*t/seconds)
        return fftconvolve(x,ir/np.linalg.norm(ir))[:len(x)]

    def save(key,num,x,peak):
        name=key+str(num)
        event=events.setdefault(key,dict(sounds=[]))
        if key not in ('echo','facade'):
            event['subtitle']=f'subtitles.{ns}.'+('burst' if key=='distant' else key)
        event['sounds'].append(dict(name=f'{ns}:{name}',attenuation_distance=352))
        x=band(x,25,13000)
        x[:48]*=np.linspace(0,1,48)
        x[-4800:]*=np.linspace(1,0,4800)
        x=peak*x/max(abs(x))
        subprocess.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(SR),'-ac','1','-i','-',
                        '-c:a','libvorbis','-q:a','6',str(folder/(name+'.ogg'))],input=x.astype('<f4').tobytes(),check=True)

    for i in range(3):
        launch=np.zeros(2*SR)
        layer(launch,texture('lift',rng.uniform(.84,1.1),.86),1)
        layer(launch,texture('deep',1.12,.85),.24,.009)
        launch=np.tanh(launch*.88)
        save('launch',i,launch+.08*diffuse(launch,1.25,2000),.75)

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
        save('burst',i,boom,.84)
        save('distant',i,air(boom,890)+.075*diffuse(boom,2.3,900),.8)
        # Short, bright wall returns vs. scattered, rolled-off hillside returns.
        save('facade',i,air(boom,2600)*.7+.09*diffuse(boom,.68,2100),.76)
        save('echo',i,air(boom,680)*.19+.39*diffuse(boom,3.5,1100),.74)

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
    (root/'sounds.json').write_text(json.dumps(events,indent=2)+'\n')

if __name__=='__main__':
    generate(Path('src/main/resources/assets/japanese_festivals'),'japanese_festivals')
