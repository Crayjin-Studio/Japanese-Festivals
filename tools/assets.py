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
 strings[f'block.{ns}.firework_bench']='花火作業台' if lang=='ja_jp' else 'Firework Bench'
 for name,_,_,ja,en in shells:
  strings[f'bench.{ns}.{name}']=ja if lang=='ja_jp' else {'changing':'Color Shift','shiragiku':'White Mum'}.get(name,en)
 for category,name,ja,en in [
  ('block','star_tray','星掛け盆','Star Tray'),
  ('block','casing_mold','玉皮の型','Casing Mold'),
  ('block','packing_stand','玉詰め台','Packing Stand'),
  ('block','wrapping_wheel','玉貼り回転台','Wrapping Wheel'),
  ('item','star_scoop','星すくい','Star Scoop'),
  ('item','paste_brush','貼り刷毛','Paper Brush'),
  ('item','paper_casing','玉皮','Paper Casing'),
  ('item','star_portion','星の小分け（%s）','Star Portion (%s)'),
  ('item','filled_casing','星入り玉皮（%s）','Filled Casing (%s)'),
  ('item','bare_shell','貼り前の花火玉（%s）','Unwrapped Shell (%s)')]:
  strings[f'{category}.{ns}.{name}']=ja if lang=='ja_jp' else en
 for key,ja,en in [
  ('dye','同じ色の染料を2個持って盆に入れる','Add 2 matching dyes to the tray'),
  ('powder','火薬を1個入れる','Add 1 gunpowder'),
  ('roll','空いた手で盆を揺する','Shake the tray with an empty hand'),
  ('again','もう一度盆を揺する','Shake the tray again'),
  ('scoop','星すくいで1回分を取り出す','Use a star scoop to collect one portion'),
  ('sheet','型に紙を1枚置く','Place 1 paper in the mold'),
  ('press','空いた手で型を押す','Press the mold with an empty hand'),
  ('take_case','空いた手で玉皮を取る','Pick up the casing with an empty hand'),
  ('case','玉詰め台に玉皮を置く','Place a casing on the stand'),
  ('stars','星の小分けを1つ入れる','Add a portion of stars'),
  ('mismatch','同じ種類の星を使ってください','Use the same design for all three portions'),
  ('take_filled','空いた手で星入り玉皮を取る','Pick up the filled casing with an empty hand'),
  ('mount','星入り玉皮か貼り前の花火玉を置く','Place a filled casing or unwrapped shell'),
  ('close','空いた手で玉皮を合わせる','Join the halves with an empty hand'),
  ('paper','紙を1枚置く　空いた手で取り出す','Add 1 paper or collect with an empty hand'),
  ('left','貼り刷毛で左側をなでる','Brush the left side'),
  ('right','貼り刷毛で右側をなでる','Brush the right side'),
  ('take','空いた手で完成品を取る','Collect the shell with an empty hand'),
  ('busy','別の人が作業中です','In use by another player')]:
  strings[f'bench.{ns}.{key}']=ja if lang=='ja_jp' else en
 strings[f'block.{ns}.mortar']=titles[0]
 strings[f'message.{ns}.blocked']=titles[1]
 for key,t in zip(['launch','burst','crackle'],titles[2:]):strings[f'subtitles.{ns}.{key}']=t
 put(a/'lang'/f'{lang}.json',strings)
for name,dye,c,_,_ in shells:

 put(a/'models/item'/f'{name}.json',dict(parent='minecraft:item/generated',textures=dict(layer0=ident('item/'+name))))
 art=['..........22....','.........24.....','.......222......','.....112211.....','...1134444311...','..134445544431..','..144555554431..','.13445565544331.','.12222262222221.','.16666656666661.','.12222262222221.','..133445544331..','..123344443321..','...1123333211...','.....111111.....','................']
 im=Image.new('RGBA',(16,16))
 for y,row in enumerate(art):
  for x,v in enumerate(row):
   if v!='.':im.putpixel((x,y),tuple(bytes.fromhex(['','281b25','523334','975739','ca8651','f4c587',c][int(v)]))+(255,))
 path=a/'textures/item'/f'{name}.png';path.parent.mkdir(parents=True,exist_ok=True);im.save(path)
recipe('firework_bench',['PPP','ICI'],dict(P='paper',I='copper_ingot',C='crafting_table'))
put(d/'loot_table/blocks/firework_bench.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('firework_bench'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
put(a/'models/item/firework_bench.json',dict(parent=ident('block/firework_bench')))
put(a/'blockstates/firework_bench.json',dict(variants={'':dict(model=ident('block/firework_bench'))}))
put(a/'models/block/firework_bench.json',dict(parent='minecraft:block/cube_bottom_top',textures=dict(
 top=ident('block/bench_top'),side=ident('block/bench_side'),bottom='minecraft:block/spruce_planks')))
# Indigo cloth, brass corners, lacquered drawer and a paper pattern on the worktop.
palette=dict(K='321f21',D='563127',W='824631',L='a7603d',H='ce8953',G='e5ac54',Y='ffda83',
             N='19203a',B='293453',C='364a66',P='fff1cc',T='d4b27b',R='c64032',O='fd8150')
def bench_art(name,rows):
 assert len(rows)==16 and all(len(row)==16 for row in rows)
 im=Image.new('RGB',(16,16))
 im.putdata([tuple(bytes.fromhex(palette[c])) for row in rows for c in row])
 path=a/'textures/block'/('bench_'+name+'.png')
 path.parent.mkdir(exist_ok=True,parents=True)
 im.save(path)
bench_art('top',[
 'YGHLLLLHHLLLLHGY','GGWWWWWWWWWWWWGG','LWNBBBBBBBBBBNWL','HWBCBBBBBBBCBBWL',
 'LWBBTTTTTTBBPBWH','LWBBTPPRRPPBYBWL','HWBWTPRPPRPBYBWL','LWBWTPRPPRPBLBWH',
 'LWBWTPPRRPPBWBWL','LWBBTPPPPPPBWBWL','HWBBTTTTTTTBWBWH','LWBBBBBBBBBCBBWL',
 'LWBCGGBCROBCPPWL','HWBNWWBNWWBNTTWH','GGWWWWWWWWWWWWGG','YGHLLLLHHLLLLHGY'])
bench_art('side',[
 'GHLHHLLLHHHLLLHG','WWWDDWWWDDWWDDWW','KKKKKKKKKKKKKKKK','GLWNNNNNNNNNNWLG',
 'WDNBBCBBBBBCBNDW','LWNBBBGBBGBBBNWL','LWNBBBGCCGBBBNWL','LWNBGGCYYCGGBNWL',
 'HWNBBBGCCGBBBNWH','LWNBBBGBBGBBBNWL','WDNBBBBBBBBBBNDW','GLWKKKKKKKKKKWLG',
 'WDKLLLHGGHLLLKDW','LWKWWWWDDWWWWKWL','WDKKKKKKKKKKKKDW','GGWDDDDDDDDDDWGG'])
# 16x16 inventory sprites, using the same lacquer, indigo and paper tones as the bench.
def sprite(name,rows):
 assert len(rows)<=16 and max(map(len,rows))<=16
 im=Image.new('RGBA',(16,16))
 for y,row in enumerate(rows):
  for x,c in enumerate(row):
   if c!='.':im.putpixel((x,y),tuple(bytes.fromhex(palette[c]))+(255,))
 im.save(a/'textures/item'/f'{name}.png')
 parent='handheld' if name in ('paste_brush','star_scoop') else 'generated'
 put(a/'models/item'/f'{name}.json',dict(parent='minecraft:item/'+parent,textures=dict(layer0=ident('item/'+name))))
sprite('star_scoop',[
 '..........KK','........KKYYK','......KKYHLLYK','.....KYHHWDDHGK','.....KGWWDDDWHK',
 '.....KGLDDDWGK','......KGLLHGK','.....KKYGGKK','....KGDKKK','...KGWK','..KHWDK',
 '.KHLWK','.KLWK','..KK'])
sprite('paste_brush',[
 '..........KK','.........KPPK','........KPPPPK','.......KPPPTPPK','......KTPTPPTK',
 '.....KOGTTTTK','......KROGKK','.....KLKRK','....KHWKK','...KHWDK',
 '..KHWDK','.KHLDK','.KWDK','..KK'])
sprite('star_portion',[
 '','.......KKK','......KYGWK','...KKKHGWWKKK','..KPOWKKKKPCBK','.KORRDKYGKCBNK',
 '..KKKKGGWKKKK','..KCBNKWKPOWK','..KBNNKYKORRK','.KKKKKGGWKKKKK',
 '..KCCBCYBCCBK','...KBBBYBBNK','....KNNGNNK','.....KKKKK'])
rim=['...KKKKKKKKK','..KYPPTTTTTGK','.KPTGGHHHHHGTK','.KTGHHLLLLHGTK','.KHPPPTTTTTGHK']
shell=['.KLGYYYYGGGHLK','..KHGYYGGGHLK','..KWLHHHHHLWK','...KDWWWWWDK','....KKDDDKK','......KKK']
sprite('paper_casing',['','','']+rim+shell)
sprite('filled_casing',['','......KKK','...KKKYGWKKK','..KPOWKGKCBNK','.KYORKCBNKGGYK',
 '.KTKKRGGOKKKGK',rim[4]]+shell)
sprite('bare_shell',['','......KKK','....KKGHHKK','...KYYYGHHWK','..KYPYYGGHLWK',
 '..KYYGHHHHLWK','.KYGGHHLLLLLWK','.KWWWWDDDDDDDK','.KHHHLLLLLWWDK']+shell[1:])
# Small freestanding tools. The in-world renderer adds moving parts above these bases.
stations=['star_tray','casing_mold','packing_stand','wrapping_wheel']
recipe('star_tray',['S S','WWW'],dict(S='stick',W='oak_slab'))
recipe('casing_mold',['B B','WCW'],dict(B='brick',W='oak_slab',C='clay_ball'))
recipe('packing_stand',['S S','WFW'],dict(S='stick',W='oak_slab',F='blue_wool'))
recipe('wrapping_wheel',['WWW',' C ','SSS'],dict(W='oak_slab',C='copper_ingot',S='stone_slab'))
recipe('star_scoop',[' W','S '],dict(W='wooden_shovel',S='stick'))
recipe('paste_brush',['F','C','S'],dict(F='white_wool',C='copper_ingot',S='stick'))
put(base/'data/minecraft/tags/block/mineable/axe.json',dict(values=[ident(v) for v in ['firework_bench']+stations]))
def model_part(lo,hi,t):
 return {'from':lo,'to':hi,'faces':{side:dict(texture='#'+t) for side in 'north south east west up down'.split()}}
for name in stations:
 put(a/'blockstates'/f'{name}.json',dict(variants={'':dict(model=ident('block/'+name))}))
 put(a/'models/item'/f'{name}.json',dict(parent=ident('block/'+name)))
 put(d/'loot_table/blocks'/f'{name}.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident(name))],conditions=[dict(condition='minecraft:survives_explosion')])]))
 parts=[]
 def part(x,y,z,w,h,l,texture):
  parts.append(model_part([x,y,z],[x+w,y+h,z+l],texture))
 if name=='star_tray':
  part(1,0,2,14,.55,12,'wood')
  for x in [1,14]:part(x,.55,5,1,1,6,'trim')
 elif name=='casing_mold':
  part(2,0,2,12,1,12,'dark')
  for z in [3,11]:part(5,1,z,6,3,2,'clay')
  for x in [3.5,11]:
   for z in [3.5,11]:part(x,1,z,1.5,2.7,1.5,'trim')
  for x in [3,11]:part(x,1,5,2,3,6,'clay')
  for x in [2,13]:part(x,1,6,1,1,4,'trim')
 elif name=='packing_stand':
  part(2,0,2,12,1,12,'dark')
  part(3,1,3,10,.65,10,'blue')
  for x in [3,11]:
   for z in [3,11]:
    part(x,1.65,z,2,2.25,2,'wood')
    part(x,3.9,z,2,.5,2,'trim')
 else:
  part(2,0,2,12,.75,12,'dark')
  part(6,.75,6,4,.5,4,'trim')
  for z,width in [(1,6),(2,10),(3,12),(12,12),(13,10),(14,6)]:
   part(8-width/2,1.25,z,width,.75,1,'wood')
  part(1,1.25,4,14,.75,8,'wood')
  for x in [1,14]:part(x,.75,6,1,.5,4,'trim')
 tex=dict(particle='spruce_planks',wood='stripped_oak_log',dark='dark_oak_planks',blue='blue_wool',clay='terracotta',trim='copper_block')
 put(a/'models/block'/f'{name}.json',dict(parent='minecraft:block/block',textures={k:'minecraft:block/'+v for k,v in tex.items()},elements=parts))
 if name=='star_tray':
  part(2,.55,3,12,.65,10,'dark')
  for x in [2,13]:part(x,1.2,3,1,1.1,10,'wood')
  for z in [3,12]:part(3,1.2,z,10,1.1,1,'wood')
  put(a/'models/item/star_tray.json',dict(parent=ident('block/star_tray'),elements=parts))
recipe('mortar',['I I','I I','SSS'],dict(I='iron_ingot',S='smooth_stone'))
put(d/'loot_table/blocks/mortar.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('mortar'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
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
