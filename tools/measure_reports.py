"""Extract only time-varying band levels from the reference. No waveform or phase."""
import json
from pathlib import Path
import sys
import numpy as np
from scipy.signal import butter, sosfilt
import subprocess

raw = subprocess.check_output(['ffmpeg','-loglevel','error','-i',sys.argv[1],'-ac','1','-ar','48000','-f','f32le','-'])
x = np.frombuffer(raw,'<f4')
edges = [25,49,83,135,220,360,590,950,1550,2500,4100,6700,11200]
out = dict(edges=edges)
for name,start,duration in [('lift',155.23,.68),('snap',159.79,.58),('front',.238,.57),
                            ('body',.854,1.12),('deep',76.017,.82),('decay',2.806,2.67)]:
    segment=x[round(48000*start):][:round(48000*duration)]
    levels=[]
    for low,high in zip(edges,edges[1:]):
        y=sosfilt(butter(2,[low,high],fs=48000,btype='bandpass',output='sos'),segment)
        rms=np.mean(y.reshape(-1,480)**2,axis=1)
        levels.append(np.maximum(-85,np.round(10*np.log10(1e-10+rms))).astype(int).tolist())
    out[name]=levels
Path(__file__).with_name('band_levels.json').write_text(json.dumps(out, separators=(',',':'))+'\n')
