"""Original layered reports. Timing follows envelope measurements, no recording embedded."""
import json
import subprocess
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

SR = 48000
def band(x, lo, hi):
    return sosfilt(butter(2,[lo,hi],btype='bandpass',fs=SR,output='sos'),x)

def generate(root, ns):
    rng=np.random.default_rng(292)
    folder=root/'sounds'
    folder.mkdir(exist_ok=True)
    events={}
    def save(key,num,x,peak):
        name=key+str(num)
        sub='burst' if key in ('echo','distant') else key
        event=events.setdefault(key,dict(subtitle=f'subtitles.{ns}.{sub}',sounds=[]))
        event['sounds'].append(dict(name=f'{ns}:{name}',attenuation_distance=320))
        x[:48]*=np.linspace(0,1,48)
        x[-4800:]*=np.linspace(1,0,4800)
        x=peak*x/max(abs(x))
        subprocess.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(SR),'-ac','1','-i','-',
                        '-c:a','libvorbis','-q:a','7',str(folder/(name+'.ogg'))],input=x.astype('<f4').tobytes(),check=True)
    def noise(t,lo,hi):
        x=band(rng.normal(size=len(t)),lo,hi)
        return x/x.std()
    def report(size):
        # Positive pressure front followed by rarefaction, then turbulent low end.
        t=np.arange(SR*3)/SR
        x=np.zeros_like(t)
        for delay,gain in [(0,1),(.013,.57),(.038,.36),(.072,.26),(.16,.32),(.272,.18)]:
            n=int(delay*SR*size*rng.uniform(.84,1.15))
            u=t[:SR]
            r=u/(rng.uniform(.002,.004)*size)
            pulse=3.8*(1-r)*np.exp(-r)
            pulse+=noise(u,33/size,105/size)*np.exp(-u/(.117*size))
            pulse+=noise(u,120,640)*np.exp(-u/.064)*.82
            pulse+=noise(u,800,9900)*np.exp(-u/.018)*.78
            x[n:n+SR]+=pulse*gain
        x+=noise(t,29,81)*.23*size*np.exp(-t/.56)*(1-np.exp(-t*21))
        x+=noise(t,84,460)*.095*np.exp(-t/.42)
        return band(np.tanh(x*.79),24,12500)
    for i in range(3):
        launch=report(.46)
        t=np.arange(len(launch))/SR
        launch+=noise(t,280,2600)*.074*np.exp(-t*1.65)*(1-np.exp(-t*18))
        save('launch',i,launch,.69)
        boom=report(rng.uniform(.91,1.17))
        save('burst',i,boom,.87)
        save('distant',i,band(boom,26,1150),.85)
        # Diffusion within one reflection. The game supplies path length and direction.
        t=np.arange(SR*2)/SR
        ir=noise(t,39,1600)*np.exp(-t/.34)*(1-np.exp(-t*41))
        echo=fftconvolve(boom,ir)
        echo/=max(abs(echo))
        echo[:len(boom)]+=.36*band(boom,40,1200)
        save('echo',i,echo,.74)
        sparks=np.zeros(SR*4)
        for j in range(33):
            start=rng.beta(1.5,3)*2.8
            for _ in range(rng.integers(6,29)):
                n=int((start+rng.exponential(.029))*SR)
                u=t[:4800]
                pop=noise(u,230,rng.uniform(2100,10500))*np.exp(-u/rng.uniform(.004,.022))
                sparks[n:n+len(u)]+=pop*rng.uniform(.04,1)**2
        save('crackle',i,np.tanh(sparks*.7),.47)
    (root/'sounds.json').write_text(json.dumps(events,indent=2)+'\n')
