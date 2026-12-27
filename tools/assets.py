from pathlib import Path
import json, subprocess
import numpy as np
from scipy.signal import butter,sosfilt
from PIL import Image
base=Path('src/main/resources')
ns='japanese_festivals'
a=base/'assets'/ns
d=base/'data'/ns
def put(path,obj):
 path.parent.mkdir(parents=True,exist_ok=True)
 path.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+'\n')
def ident(s):return ns+':'+s
names=['shiragiku','peony','willow','nishiki']
def recipe(name,pattern,items):
 put(d/'recipe'/f'{name}.json',dict(type='minecraft:crafting_shaped',pattern=pattern,key={k:dict(item='minecraft:'+v) for k,v in items.items()},result=dict(id=ident(name))))
for lang,titles in [('ja_jp',['白菊','芯入牡丹','枝垂柳','錦冠菊','打ち上げ筒','筒の真上に空間が必要です','花火玉が打ち上がる','花火が開く','火の粉がはぜる']),('en_us',['White Chrysanthemum','Double Peony','Weeping Willow','Brocade Crown','Festival Mortar','Clear the space above the mortar','Shell launches','Firework blooms','Sparks crackle'])]:
 strings={f'item.{ns}.{n}':('花火玉・'+t if lang=='ja_jp' else t+' Shell') for n,t in zip(names,titles)}
 strings[f'block.{ns}.mortar']=titles[4]
 strings[f'message.{ns}.blocked']=titles[5]
 for key,t in zip(['launch','burst','crackle'],titles[6:]):strings[f'subtitles.{ns}.{key}']=t
 put(a/'lang'/f'{lang}.json',strings)
for name,dye,c in zip(names,['white','red','yellow','purple'],['efffff','ef3950','ffbc42','ab60ef']):
 recipe(name,[' P ','DGD',' P '],dict(P='paper',G='gunpowder',D=dye+'_dye'))
 put(a/'models/item'/f'{name}.json',dict(parent='minecraft:item/generated',textures=dict(layer0=ident('item/'+name))))
 art=['..........22....','.........24.....','.......222......','.....112211.....','...1134444311...','..134445544431..','..144555554431..','.13445565544331.','.12222262222221.','.16666656666661.','.12222262222221.','..133445544331..','..123344443321..','...1123333211...','.....111111.....','................']
 im=Image.new('RGBA',(16,16))
 for y,row in enumerate(art):
  for x,v in enumerate(row):
   if v!='.':im.putpixel((x,y),tuple(bytes.fromhex(['','281b25','523334','975739','ca8651','f4c587',c][int(v)]))+(255,))
 path=a/'textures/item'/f'{name}.png';path.parent.mkdir(parents=True,exist_ok=True);im.save(path)
recipe('mortar',['I I','I I','SSS'],dict(I='iron_ingot',S='smooth_stone'))
put(d/'loot_table/blocks/mortar.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('mortar'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
put(base/'data/minecraft/tags/block/mineable/pickaxe.json',dict(values=[ident('mortar')]))
put(a/'models/item/mortar.json',dict(parent=ident('block/mortar')))
put(a/'blockstates/mortar.json',dict(variants={f'load={i}':dict(model=ident('block/mortar'+('_loaded' if i else ''))) for i in range(5)}))
for loaded in [False,True]:
 parts=[]
 def box(lo,hi,t):
  parts.append({'from':lo,'to':hi,'faces':{side:dict(texture='#'+t) for side in 'north south east west up down'.split()}})
 box([1,0,1],[15,3,15],'base')
 box([4,3,4],[12,12,12],'tube')
 for i in [4,11]:
  box([i,12,4],[i+1,16,12],'tube');box([5,12,i],[11,16,i+1],'tube')
 for y in [4,10]:box([3.8,y,3.8],[12.2,y+1,12.2],'band')
 if loaded:box([5,12,5],[11,15,11],'shell')
 put(a/'models/block'/('mortar_loaded.json' if loaded else 'mortar.json'),dict(parent='minecraft:block/block',textures={k:'minecraft:block/'+v for k,v in dict(particle='polished_blackstone',tube='polished_blackstone',base='spruce_planks',band='gold_block',shell='red_terracotta').items()},elements=parts))
# Layered pressure transient, air noise, sparse secondary reports and diffuse echoes.
rng=np.random.default_rng(121)
sr=44100
events={}
for key,duration in [('launch',3.3),('burst',6),('crackle',3.6)]:
 events[key]=dict(subtitle='subtitles.'+ns+'.'+key,sounds=[])
 for num in range(3):
  t=np.arange(int(sr*duration))/sr
  dry=np.zeros(len(t))
  def noise(lo,hi):
   x=sosfilt(butter(2,[lo,hi],fs=sr,btype='bandpass',output='sos'),rng.standard_normal(len(t)))
   return x/x.std()
  if key=='crackle':
   for i in range(330):
    at=int(sr*rng.beta(1.4,2.8)*2.7)
    dry[at:at+1800]+=rng.uniform(.1,1)**2*rng.normal(size=1800)*np.exp(-np.arange(1800)/rng.uniform(30,380))
   dry=sosfilt(butter(2,[440,8800],fs=sr,btype='bandpass',output='sos'),dry)
  else:
   b=key=='burst'
   dry+=(1-np.exp(-t*1800))*(np.exp(-t*95)*(1-t*95)*6+noise(45,135)*np.exp(-t*(5 if b else 12))*.95+noise(150,850)*np.exp(-t*14)*.58+noise(900,7500)*np.exp(-t*62)*.73)
   if not b:dry+=noise(380,3400)*.16*(1-np.exp(-t*7))*np.exp(-t*1.7)
   else:dry+=noise(35,190)*.27*np.exp(-t*1.55)*(1-np.exp(-t*5))
  mix=dry.copy()
  for i,delay in enumerate(sorted(rng.uniform(.052,1.95,85))):
   n=int(delay*sr)
   echo=sosfilt(butter(1,3400/(1+delay*5),fs=sr,output='sos'),dry[:len(t)-n])
   mix[n:]+=echo*rng.uniform(.05,.24)*np.exp(-delay*1.8)
  mix=np.tanh(mix*2/max(abs(mix)))*np.clip((duration-t)*5,0,1)
  name=key+str(num)
  path=a/'sounds'/f'{name}.ogg';path.parent.mkdir(exist_ok=True)
  subprocess.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(sr),'-ac','1','-i','-','-c:a','libvorbis','-q:a','6',str(path)],input=mix.astype('<f4').tobytes(),check=True)
  events[key]['sounds'].append(dict(name=ident(name),attenuation_distance=320))
put(a/'sounds.json',events)
glow=Image.new('RGBA',(16,16))
for y in range(16):
 for x in range(16):
  r=((x-7.5)**2+(y-7.5)**2)/64
  glow.putpixel((x,y),(int(255*max(0,1-r)**4),)*3+(255,))
glow.save(a/'textures/glow.png')
