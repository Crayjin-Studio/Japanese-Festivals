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
# Keep the order of Festivals.Shell (load 0 is empty).
shells=[
 ('shiragiku','white','efffff','白菊','White Chrysanthemum'),
 ('peony','red','ef3950','芯入牡丹','Double Peony'),
 ('willow','yellow','ffbc42','枝垂柳','Weeping Willow'),
 ('nishiki','purple','ab60ef','錦冠菊','Brocade Crown'),
 ('senrin','magenta','fe47d9','彩色千輪菊','Thousand Flowers'),
 ('palm','orange','ff7d21','金椰子','Golden Palm'),
 ('bees','light_gray','aebdcc','銀蜂','Silver Bees'),
 ('saturn','light_blue','4adaff','土星','Saturn'),
 ('changing','lime','90e84c','変芯変化菊','Color-Changing Chrysanthemum'),
 ('heart','pink','ff95b5','ハート','Heart'),
]
def recipe(name,pattern,items):
 put(d/'recipe'/f'{name}.json',dict(type='minecraft:crafting_shaped',pattern=pattern,key={k:dict(item='minecraft:'+v) for k,v in items.items()},result=dict(id=ident(name))))
for lang,titles in [('ja_jp',['打ち上げ筒','筒の真上に空間が必要です','花火玉が打ち上がる','花火が開く','火の粉がはぜる']),('en_us',['Festival Mortar','Clear the space above the mortar','Shell launches','Firework blooms','Sparks crackle'])]:
 strings={f'item.{ns}.{n}':('花火玉・'+ja if lang=='ja_jp' else en+' Shell') for n,_,_,ja,en in shells}
 strings[f'block.{ns}.mortar']=titles[0]
 strings[f'message.{ns}.blocked']=titles[1]
 for key,t in zip(['launch','burst','crackle'],titles[2:]):strings[f'subtitles.{ns}.{key}']=t
 put(a/'lang'/f'{lang}.json',strings)
for name,dye,c,_,_ in shells:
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
put(a/'blockstates/mortar.json',dict(variants={f'load={i}':dict(model=ident('block/mortar'+('_loaded' if i else ''))) for i in range(len(shells)+1)}))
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
import sys
if '--items-only' in sys.argv:
 sys.exit(0)
from acoustics import generate
generate(a,ns)
glow=Image.new('RGBA',(16,16))
for y in range(16):
 for x in range(16):
  r=((x-7.5)**2+(y-7.5)**2)/64
  glow.putpixel((x,y),(int(255*max(0,1-r)**4),)*3+(255,))
glow.save(a/'textures/glow.png')

import smoke
smoke.generate(a)
