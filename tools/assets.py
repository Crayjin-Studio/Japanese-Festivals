import math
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
 ('double_core', 'white', 'f5b96a', '八重芯菊', 'Double Core Chrysanthemum'),
 ('triple_core', 'red', 'ff6743', '三重芯菊', 'Triple Core Chrysanthemum'),
 ('quad_core', 'yellow', 'ffdd80', '四重芯菊', 'Quadruple Core Chrysanthemum'),
 ('kaleidoscope', 'purple', 'a16cff', '万華鏡', 'Kaleidoscope'),
 ('wanderers', 'magenta', 'ff55ad', '飛遊星', 'Flying Stars'),
 ('thunder', 'orange', 'ffdbbc', '花雷', 'Thunder Flowers'),
 ('silver_falls', 'light_gray', 'cdeaff', '銀滝', 'Silver Cascade'),
 ('sunflower', 'light_blue', 'ffac24', 'ひまわり', 'Sunflower'),
 ('butterfly', 'lime', '78ffad', '蝶々', 'Butterfly'),
 ('cat', 'pink', 'ff9982', '猫', 'Cat'),
 ('smile', 'blue', 'fff355', 'スマイル', 'Smile'),
 ('giant_sparkler', 'brown', 'ff8141', '線香花火風大玉', 'Giant Sparkler'),
 ('dragon', 'green', '73ff92', '昇り竜', 'Ascending Dragon'),
 ('rising_flowers', 'cyan', '62fff3', '昇り小花付き菊', 'Rising Florets'),
 ('golden_weep', 'black', 'ffce8a', '黄金しだれ', 'Golden Weeping Crown'),
]
def recipe(name,pattern,items):
 put(d/'recipe'/f'{name}.json',dict(type='minecraft:crafting_shaped',pattern=pattern,key={k:dict(item='minecraft:'+v) for k,v in items.items()},result=dict(id=ident(name))))
# Items, English and Japanese labels, and vanilla crafting ingredients.
supplies=[
 ('gauge','玉尺','Shell Gauge','clock','iron_nugget'),
 ('niagara','ナイアガラの滝','Niagara Curtain','chain','yellow_dye'),
 ('letters','文字仕掛け・祭','Festival Kanji','paper','yellow_dye'),
 ('picture','絵仕掛け・金魚','Goldfish Picture','paper','red_dye'),
 ('wheel','回転花火','Pinwheel','iron_nugget','red_dye'),
 ('fountain','噴水花火','Fountain','copper_ingot','yellow_dye'),
 ('arch','火の粉のアーチ','Spark Arch','chain','orange_dye'),
 ('jet','噴出花火','Ground Volcano','clay_ball','lime_dye'),
 ('mouse','ねずみ花火','Ground Spinner','string','blue_dye'),
 ('senko','線香花火','Senko Hanabi','stick','orange_dye'),
 ('susuki','手持ちススキ花火','Silver Grass Sparkler','stick','white_dye'),
 ('rainbow','変色花火','Color Fountain Wand','stick','magenta_dye'),
 ('tiger_tail','虎の尾','Tiger Tail Comets','bamboo','yellow_dye'),
 ('star_bouquet','ザラ星の花束','Star Bouquet','bamboo','pink_dye'),
 ('crackle_flowers','パチパチ小花','Crackling Florets','bamboo','red_dye')]
# English lines stay next to the stage directions they belong to.
import re
scenes={}
for call,name,line in re.findall(r'^        (open\(scene,"(\w+)",|say\(scene,).*?"((?:[^"\\]|\\.)*)"(?:,\d+)?\);$',Path('src/main/java/net/japanesefestivals/PonderScenes.java').read_text(),re.M):
 if name:scenes[name]=[line];last=name
 else:scenes[last].append(line)
# Japanese text of the Ponder scenes: title first, then the lines in the order of PonderScenes.java.
ponder=dict(
 mortar=['花火玉を打ち上げる','完成した花火玉を持って打ち上げ筒を右クリックすると、装填できます',
  '空いた手での右クリックか、レッドストーン信号で発射します。真上は空けておきます',
  '大きい玉ほど高く昇り、広く開きます。大きさは製作の最後に玉尺で決めます'],
 starmine=['スターマイン台で連発する','花火玉を12発まで装填できます。種類も号数も混ぜられます',
  '空いた手でスニーク＋右クリックすると、6つの演出と打つ間隔を決められます',
  'レッドストーン信号か空いた手の右クリックで、装填した全弾を打ち上げます'],
 ground_rack=['地上花火を並べる','1台に噴水花火などの地上花火を16本入れられます。持っている束がまとめて入ります',
  '空いた手でスニーク＋右クリックすると、一斉点火・走り点火・中央から広がる・扇・交差・順に開く扇を切り替えられます',
  '点火すると、台の左右の地面へ自動で広がります。噴水花火16本で幅およそ90ブロックです',
  '扇では筒を台にまとめ、外へ向けて傾けます'],
 ground_fans=['虎の尾・ザラ星・パチパチ小花で扇を打つ','虎の尾、ザラ星の花束、パチパチ小花は、1本で扇を何度も打ち上げます',
  '扇を順に開くパターンは3つ。左から、右から、左右の往復です',
  '左右は台を置いた人から見た向きです。最後は列の全部の扇が同時に開きます',
  '1台に違う種類を混ぜると、列の中に均等に散らばります'],
 fan_stand=['向きと角度を決めて扇を打つ','扇打ち台には、虎の尾・ザラ星の花束・パチパチ小花を16本入れられます。入れた順に打ち上げます',
  '空いた手でスニーク＋右クリックすると、設定画面が開きます',
  '筒の数、扇の広がり、打つ順番、筒ごとの間隔を決められます',
  '向きと2つの傾きで、扇全体の角度を変えます。高さと飛ぶ速さは別々に決められます',
  '空いた手の右クリックか、レッドストーン信号で点火します。隣り合う台は、それぞれの設定のまま同時に点火します'],
 ground_finale=['下に火の壁、上に大玉のフィナーレ','隣り合わせた噴出花火台は、8台まで1つの長い列として動きます',
  'スターマイン台を隣に置くと、1つの信号で両方に点火します',
  '低い火の壁が15秒燃え続け、その上で花火玉が開きます'],
 star_making=['星をつくる','星掛け盆をオフハンドに持ち、材料をメインハンドで順に入れます',
  '同じ色の染料2個で絵柄が決まります。スニークしながら入れると、その色のもう1つの絵柄になります',
  '火薬を入れたら、空いた手で盆を2回揺すります','星すくいで3回取ると、1玉に必要な小分け3つがそろいます'],
 casing=['玉皮をつくる','玉皮の型をオフハンドに持ち、紙を1枚入れます','空いた手で押して、玉皮を取り出します'],
 packing=['星を詰める','玉詰め台に玉皮を置きます','同じ種類の星を3回入れます。星は内側に沿って並び、中央に割火薬が入ります','空いた手で、星入り玉皮を取ります'],
 wrapping=['玉貼りをして仕上げる','玉貼り具をオフハンドに持ち、星入り玉皮をはめて、空いた手で合わせます',
  '紙を置き、貼り刷毛で2回貼ります。この紙の層で、開き方の丸さが決まります',
  '空いた手なら5号玉、玉尺を持って取れば、合わせた号数の玉になります'])
for lang,titles in [('ja_jp',['打ち上げ筒','筒の真上に空間が必要です','花火玉が打ち上がる','花火が開く','火の粉がはぜる']),('en_us',['Festival Mortar','Clear the space above the mortar','Shell launches','Firework blooms','Sparks crackle'])]:
 strings={f'item.{ns}.{n}':('花火玉・'+ja if lang=='ja_jp' else en+' Shell') for n,_,_,ja,en in shells}
 strings[f'block.{ns}.firework_bench']='花火作業台' if lang=='ja_jp' else 'Firework Bench'
 for name,_,_,ja,en in shells:
  strings[f'bench.{ns}.{name}']=ja if lang=='ja_jp' else {'changing':'Color Shift','shiragiku':'White Mum'}.get(name,en)
 for category,name,ja,en in [
  ('item','star_tray','星掛け盆','Star Tray'),
  ('item','casing_mold','玉皮の型','Casing Mold'),
  ('item','wrapping_wheel','玉貼り具','Wrapping Ring'),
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
  ('offhand','右クリックでオフハンドに装備。材料はメインハンドに','Right-click to equip offhand. Use materials in your main hand.'),
  ('dye','同じ染料を2個入れる。スニークで別柄','Add 2 matching dyes. Sneak for alternate designs.'),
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
  ('mount','星入り玉皮か貼り前の花火玉をはめる','Place a filled casing or unwrapped shell'),
  ('close','空いた手で玉皮を合わせる','Join the halves with an empty hand'),
  ('paper','紙を1枚置く　空いた手で取り出す','Add 1 paper or collect with an empty hand'),
  ('left','貼り刷毛で前半を貼る','Brush the first half'),
  ('right','貼り刷毛で残りを貼る','Brush the second half'),
  ('take','空いた手で5号、玉尺を持って指定の号数で受け取る','Collect with an empty hand (No. 5) or a gauge'),
  ('busy','別の人が作業中です','In use by another player')]:
  strings[f'bench.{ns}.{key}']=ja if lang=='ja_jp' else en
 jp=lang=='ja_jp'
 strings[f'itemGroup.{ns}']='Japanese Festivals'
 strings[f'block.{ns}.ground_rack']='噴出花火台' if jp else 'Ground Firework Rack'
 strings[f'block.{ns}.fan_stand']='扇打ち台' if jp else 'Fan Launch Stand'
 for key,ja,en in [('status','装填 %s / %s　スニーク＋右クリックで設定','Loaded %s / %s. Sneak and right-click for settings'),
  ('wrong','虎の尾・ザラ星の花束・パチパチ小花を入れてください','Takes tiger tails, star bouquets and crackling florets'),
  ('loaded','装填 %s / %s','Loaded %s / %s'),('face','自分の向き','My direction'),('unload','取り出す','Unload'),('fire','点火','Fire'),
  ('behind','後ろから見た扇','Fan from behind'),('side','横から','Side'),('above','上から','Above'),
  ('left','左へ %s°','%s° left'),('right','右へ %s°','%s° right'),('tubes','%s 本','%s'),('blocks','約%sブロック','about %s blocks'),('seconds','%s秒','%s s')]:
  strings[f'stand.{ns}.{key}']=ja if jp else en
 for key,ja,en in [('pattern','演出: %s','Pattern: %s'),('pattern.tip','打ち上げ方です。Shift＋クリックで前に戻ります','How the shells go up. Shift-click goes back'),
  ('gap','打つ間隔: %s','Between shells: %s'),('gap.4','開花の間隔: %s','Between breaks: %s'),('gap.5','組の間隔: %s','Between groups: %s'),
  ('gap.tip','次の玉を打つまでの時間です。短いほど速い連射になります。間隔は演出ごとに覚えます','Time until the next shell. Shorter is faster. Each pattern keeps its own'),
  ('gap.4.tip','次の玉が開くまでの時間です。0秒で全部が同時に開きます','Time until the next shell opens. At 0 s they all open together'),
  ('gap.5.tip','最大4発の組が開いてから、次の組が開くまでの時間です','Time from one group of up to 4 breaks to the next'),
  ('together','同時','all at once'),('seconds','%s秒','%s s'),('usual','標準に戻す','Default'),
  ('length','発射から最後の開花まで %s秒','%s s from the first launch to the last break'),('sample','見本','Sample')]:
  strings[f'salvo.{ns}.{key}']=ja if jp else en
 # Same order as FanStand.Dial: name and explanation.
 for i,(ja,en,tip,note) in enumerate([
  ('向き','Direction','扇の正面を向ける方角です','Compass direction that the front of the fan looks in'),
  ('前への傾き','Tilt forward','正面へ倒す角度です。0°で真上に上がります','Leans the fan towards its front. 0° is straight up'),
  ('左右の傾き','Tilt sideways','扇全体を左右へ倒す角度です。左右は正面を向いて見た方向です','Leans the whole fan to one side, as seen when looking towards its front'),
  ('広がり','Spread','左端と右端の筒が開く角度です。0°で全部が同じ方向へ飛びます','Angle between the outer tubes. At 0° all of them fire the same way'),
  ('筒の数','Tubes','1回に打つ筒の本数です','Tubes fired in each round'),
  ('高さ','Height','真上に打ったときに届くおよその高さです','Rough height when fired straight up'),
  ('飛ぶ速さ','Flight speed','同じ高さまで届く速さです。速くすると鋭く、遅くするとゆったり伸びます','How fast it gets to that height: sharp when fast, stately when slow'),
  ('筒の間隔','Between tubes','隣の筒に移るまでの時間です。0秒で一斉に出ます','Time until the next tube. At 0 s they all fire at once'),
  ('打つ間隔','Between rounds','次の回を打つまでの時間です。1本の花火で4回打ちます','Time until the next round. Each firework gives 4 rounds'),
  ('順番','Order','筒を打つ順番です。Shift＋クリックで前に戻ります','Order of the tubes. Shift-click goes back')]):
  strings[f'dial.{ns}.{i}']=ja if jp else en
  strings[f'dial.{ns}.{i}.tip']=tip if jp else note
 strings[f'block.{ns}.starmine']='スターマイン台' if jp else 'Starmine Battery'
 for name,ja,en,_,_ in supplies:strings[f'item.{ns}.{name}']=ja if jp else en
 for prefix,ja,en in [
  ('size',['5号','3号','7号','尺玉','二尺玉','三尺玉','四尺玉'],['No. 5','No. 3','No. 7','1 Shaku','2 Shaku','3 Shaku','4 Shaku']),
  ('salvo',['連続発射','ワイド展開','扇状発射','左右交互','一斉開花','フィナーレ'],['Sequence','Wide','Fan','Alternating','Synchronized','Finale']),
  ('ground',['一斉点火','走り点火','中央から広がる','扇','交差','左から順に開く扇','右から順に開く扇','左右に往復する扇'],['Wall','Chase','From the Center','Fan','Crossed','Fans from the Left','Fans from the Right','Fans Back and Forth']),
  ('turn',['一斉','左から','右から','左右に往復','中央から外へ','外から中央へ','ばらばら'],['All at once','From the left','From the right','Back and forth','Center outwards','Outside inwards','Random']),
  ('compass',['北','北東','東','南東','南','南西','西','北西'],['N','NE','E','SE','S','SW','W','NW']),
  ('stage',['牡丹','松葉','柳','散り菊'],['Peony','Pine Needles','Willow','Scattered Chrysanthemum'])]:
  for i,label in enumerate(ja if jp else en):strings[f'{prefix}.{ns}.{i}']=label
 strings[f'block.{ns}.mortar']=titles[0]
 strings[f'message.{ns}.blocked']=titles[1]
 for key,t in zip(['launch','burst','crackle'],titles[2:]):strings[f'subtitles.{ns}.{key}']=t
 strings[f'subtitles.{ns}.glass']='窓ガラスが震える' if jp else 'Glass rattles'
 strings[f'subtitles.{ns}.shoji']='障子が震える' if jp else 'Shoji rattles'
 for key,ja,en in [('whistle','昇り笛が鳴る','Shell whistles upward'),('pop','小花が開く','Small shell pops'),
  ('volley','千輪が一斉に開く','Small shells burst together'),('sizzle','火の粉が降り注ぐ','Sparks sizzle'),('swarm','蜂が舞う','Bees whirl')]:
  strings[f'subtitles.{ns}.{key}']=ja if jp else en
 for key,ja,en in [
  ('stars','星掛け','Rolling Stars'),('casing','玉皮づくり','Pressing Casings'),('packing','玉込め','Packing Stars'),('wrapping','玉貼り','Wrapping Shells'),
  ('stars.step','オフハンドに星掛け盆。染料2個、火薬の順に入れ、空いた手で2回揺すり、星すくいで3回取る。','Tray in the off hand. Add 2 dyes, then gunpowder. Rock it twice with an empty hand and scoop 3 times.'),
  ('stars.step_sneak','オフハンドに星掛け盆。染料2個はスニークしながら、次に火薬。空いた手で2回揺すり、星すくいで3回取る。','Tray in the off hand. Sneak to add 2 dyes, then add gunpowder. Rock it twice and scoop 3 times.'),
  ('casing.step','オフハンドに玉皮の型。紙を1枚置き、空いた手で押して取り出す。','Mold in the off hand. Add 1 paper, press with an empty hand, then take it out.'),
  ('packing.step','置いた玉詰め台に玉皮をのせ、同じ星の小分けを3つ入れる。空いた手で取る。','Put a casing on the placed stand and add 3 portions of the same stars. Take it with an empty hand.'),
  ('wrapping.step','オフハンドに玉貼り具。玉をはめて空いた手で合わせ、紙を置き、貼り刷毛で2回貼る。空いた手で取る。','Ring in the off hand. Mount the casing, close it, add paper and brush twice. Take it with an empty hand.'),
  ('wrapping.step_gauge','オフハンドに玉貼り具。玉をはめて空いた手で合わせ、紙を置き、貼り刷毛で2回貼る。号数を合わせた玉尺で取る。','Ring in the off hand. Mount the casing, close it, add paper and brush twice. Take it with the gauge shown.')]:
  strings[f'works.{ns}.{key}']=ja if jp else en
 if jp:
  strings[f'{ns}.ponder.tag.fireworks']='日本の花火'
  strings[f'{ns}.ponder.tag.fireworks.description']='花火玉の手作りと打ち上げ'
  for scene,texts in ponder.items():
   if len(texts)!=len(scenes[scene]):raise SystemExit(f'Ponder scene {scene}: translate {scenes[scene]}')
 else:strings.update({f'{ns}.ponder.tag.fireworks':'Japanese Fireworks',f'{ns}.ponder.tag.fireworks.description':'Making shells by hand and firing a show'})
 for scene,texts in (ponder if jp else scenes).items():
  for i,line in enumerate(texts):strings[f'{ns}.ponder.{scene}.'+(f'text_{i}' if i else 'header')]=line
 put(a/'lang'/f'{lang}.json',strings)
for name,dye,c,_,_ in shells:

 put(a/'models/item'/f'{name}.json',dict(parent='minecraft:item/generated',textures=dict(layer0=ident('item/'+name))))
 art=['..........22....','.........24.....','.......222......','.....112211.....','...1134444311...','..134445544431..','..144555554431..','.13445565544331.','.12222262222221.','.16666656666661.','.12222262222221.','..133445544331..','..123344443321..','...1123333211...','.....111111.....','................']
 if name not in [s[0] for s in shells[:10]]: art[6]='.14455565544331.';art[10]='.12222262222221.'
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
 parent='handheld' if name in ('paste_brush','star_scoop','senko','susuki','rainbow') else 'generated'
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
# Keep legacy block models and loot for recovery in existing worlds.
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
 if name=='packing_stand':put(a/'models/item'/f'{name}.json',dict(parent=ident('block/'+name)))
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
# Hand tools have their own inventory silhouettes, independent of the legacy block bases.
sprite('star_tray',['','','','.....KKKKKKK','....KPPPPPPPK','...KYGGGGGGGTK',
 '..KYHLWWWWWLHTK','.KYHLWWWWWWWLHTK','KTTGGGGGGGGGGTTK',
 'KDDYHHHHHHHHYDDK','.KDGYLLLLLLYGDK','..KKDDDDDDDDKK'])
sprite('casing_mold',['','','....KKKKKKKK','..KKPPGGGGGGKK','.KYGLLDDDDLLGTK',
 '.KGWDKKKKKKDWGK','.KHLKDWWWWDKLHK','.KOLWLLLLLLWLOK',
 '.KWHOGGGGGGOHWK','.KDWWWLLLLWWWDK','..KDDWWWWWWDDK','...KKDDDDDDKK','.....KKKKKK'])
sprite('wrapping_wheel',['','','....KKKKKKKK','..KKYYYYGGGGKK','.KYGLLDDDDLLGGK',
 '.KHLKK....KKLHK','.KGK........KGK','.KHK........KHK','.KHLKK....KKLHK',
 '.KWLGGKKKKGGLWK','..KWLHYPPYHLWK','...KDWRRRRWDK','....KKDDDDKK'])
recipe('mortar',['I I','I I','SSS'],dict(I='iron_ingot',S='smooth_stone'))
put(d/'loot_table/blocks/mortar.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('mortar'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
put(a/'models/item/mortar.json',dict(parent=ident('block/mortar')))
put(a/'blockstates/mortar.json',dict(variants={f'load={i}':dict(model=ident('block/mortar'+('_loaded' if i else ''))) for i in range(32*6+len(shells)+1)}))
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
for idx,(name,_,_,core,dye) in enumerate(supplies):
 if idx==0:recipe(name,[' I ','ICI',' I '],dict(C=core,I=dye))
 else:recipe(name,['DC','PG'],dict(D=dye,C=core,P='paper',G='gunpowder'))
 rows=[list('.'*16) for _ in range(16)]
 def pixel(x,y,c):
  if x in range(16) and y in range(16):rows[y][x]=c
 if name in ('senko','susuki','rainbow'):
  for i in range(12):
   x,y=i+2,14-i
   pixel(x+1,y,'D');pixel(x,y,'T' if i<6 else 'P')
   if i>=5 and name!='senko':
    for k in [-1,0,1]:
     pixel(x+k,y+k,('CBROYG'[i%6] if name=='rainbow' else 'PTY'[i%3]) if k!=-1 else 'K')
  for x,y in [(10,1),(14,1),(15,4),(9,3)]:pixel(x,y,'Y')
  pixel(13,3,'O');pixel(12,3,'R')
 elif name in ('letters','picture','niagara'):
  for x in range(1,15):
   for y in range(3,13):
    c='K' if x in [1,14] or y in [3,12] else 'G' if y in [4,11] else 'N'
    if name=='niagara' and 4<y<12:c='PGY'[x%3] if x%2 and y<10+x%4 else 'N'
    pixel(x,y,c)
  if name=='letters':
   for y,line in enumerate(['.##.###','##...#.','..###..','.#####.','..#.#..','.#.#.#.']):
    for x,v in enumerate(line):
     if v=='#':pixel(4+x,5+y,'P')
  if name=='picture':
   for y,line in enumerate(['..##.....','.####...#','##.###.##','########.','.####..##','..##....#']):
    for x,v in enumerate(line):
     if v=='#':pixel(3+x,5+y,'O' if y<3 else 'R')
 elif name in ('wheel','mouse','gauge'):
  import math
  for y in range(16):
   for x in range(16):
    r=math.hypot(x-7.5,y-7.5)
    if r<6.8:
     section=(math.atan2(x-7.5,y-7.5)*3+r*.5)%math.pi
     c='K' if r>5.9 else 'Y' if r<1.6 else ('RP' if name=='wheel' else 'BC')[int(section>1.45)]
     if name=='gauge' and r<5.9:c='G' if r>4.1 else 'P' if r>3.35 else '.'
     pixel(x,y,c)
  for n in range(6):pixel(10+n,5-n,'T')
 elif name in ('tiger_tail','star_bouquet','crackle_flowers'):
  # Five tubes on a frame, each with what it shoots.
  for i,(dx,h) in enumerate([(-6,6),(-3.4,9),(0,10),(3.4,9),(6,6)]):
   for n in range(h):
    x,y=round(7.5+dx*n/h),12-n
    tip=n==h-1
    pixel(x,y,('CK'[n%2] if n<3 else 'P' if tip else 'OGY'[min(2,(n-3)//2)]) if name=='tiger_tail' else 'K' if n<3 else ('RPO'[i%3] if name=='star_bouquet' else 'Y') if tip or n==h-3 else '.' )
   if name=='star_bouquet':pixel(round(7.5+dx),13-h-1,'OPR'[i%3])
   if name=='crackle_flowers':
    for u,v in [(-1,-1),(1,-1),(-1,1),(1,1)]:pixel(round(7.5+dx)+u,13-h+v,'RP'[i%2])
  for x in range(3,13):pixel(x,13,'W');pixel(x,14,'K')
 else:
  for x in range(2,14):
   for y in range(2,15):
    if y>12 or (y>8 and abs(x-7.5)<(y-7)*.79):
     pixel(x,y,'K' if y==14 else 'G' if y==11 else 'C' if name=='fountain' else 'R' if name=='jet' else 'W')
    elif (x+y+idx)%4==0 and abs(x-7.5)<10-y:pixel(x,y,'OYP'[y%3])
  if name=='arch':
   for x in range(1,15):pixel(x,round((x-7.5)**2*.18)+1,'Y')
 sprite(name,[''.join(row) for row in rows])
recipe('starmine',['III','RCR','SSS'],dict(I='iron_ingot',R='redstone',C='copper_ingot',S='smooth_stone'))
put(d/'loot_table/blocks/starmine.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('starmine'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
put(a/'models/item/starmine.json',dict(parent=ident('block/starmine')))
put(a/'blockstates/starmine.json',dict(variants={'':dict(model=ident('block/starmine'))}))
parts=[]
box([0,0,0],[16,9,16],'base')
box([0,4,0],[16,6,16],'band')
for x in range(4):
 for z in range(3):
  i,k=x*4+.25,z*5+1
  box([i,9,k],[i+3.5,13,k+3.5],'tube')
  box([i,13,k],[i+3.5,14,k+3.5],'band')
  box([i+.4,14,k+.4],[i+3.1,14.1,k+3.1],'tube')
put(a/'models/block/starmine.json',dict(parent='minecraft:block/block',textures={k:'minecraft:block/'+v for k,v in dict(particle='spruce_planks',tube='black_concrete',base='spruce_planks',band='copper_block').items()},elements=parts))
# Rack for ground pieces: a low timber frame with paper tubes leaning out from the middle.
recipe('ground_rack',['BRB','PPP'],dict(B='iron_bars',R='redstone',P='spruce_planks'))
put(d/'loot_table/blocks/ground_rack.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('ground_rack'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
put(a/'models/item/ground_rack.json',dict(parent=ident('block/ground_rack_4')))
put(a/'blockstates/ground_rack.json',dict(variants={f'facing={f},load={n}':dict(model=ident(f'block/ground_rack_{n}'),**({'y':y} if y else {}))
 for f,y in [('north',0),('east',90),('south',180),('west',270)] for n in range(5)}))
for n in range(5):
 parts=[]
 box([0,0,0],[16,2,16],'base')
 for z in (1,12):
  box([0,2,z],[16,7,z+3],'base')
  box([0,3.5,z-.15],[16,5,z+3.15],'band')
 for x in (0,14):box([x,2,4],[x+2,6,12],'base')
 for i,(x,angle) in enumerate([(8,0),(5,22.5),(11,-22.5),(2.6,45),(13.4,-45)][:n+1 if n else 0]):
  for y,h,r,t in [(1.5,7,1.35,'tube'),(8.5,1.2,1.38,'gold'),(9.7,1.1,1.3,'mouth')]:
   for z in (6.4,9.6):
    box([x-r,y,z-r],[x+r,y+h,z+r],t)
    parts[-1]['rotation']=dict(origin=[x,2,8],axis='z',angle=angle)
 put(a/f'models/block/ground_rack_{n}.json',dict(parent='minecraft:block/block',textures={k:'minecraft:block/'+v for k,v in dict(particle='spruce_planks',base='spruce_planks',band='iron_block',tube='red_concrete',gold='yellow_terracotta',mouth='brown_terracotta').items()},elements=parts))
# Stand for aimed fans. The tubes and their bar follow the settings and are drawn by BenchScene; the item shows a fixed fan.
recipe('fan_stand',['BBB','IRI','PPP'],dict(B='bamboo',I='iron_ingot',R='redstone',P='spruce_planks'))
put(d/'loot_table/blocks/fan_stand.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=ident('fan_stand'))],conditions=[dict(condition='minecraft:survives_explosion')])]))
put(a/'blockstates/fan_stand.json',dict(variants={'':dict(model=ident('block/fan_stand'))}))
for name in ('block','item'):
 parts=[]
 for x in (0,13):box([x,0,0],[x+3,3,16],'base')
 for z in (1,12):box([.5,3,z],[15.5,5,z+3],'base')
 for x in (0,13):
  for z in (1.5,12.5):box([x+.5,5,z],[x+2.5,5.3,z+2],'band')
 box([5,3,5],[11,5.4,11],'band')
 if name=='item':
  box([.6,5.4,4.8],[15.4,6.6,11.2],'base')
  for x in (.4,14.6):box([x,6.6,6.3],[x+1,10.4,9.7],'base')
  for x,angle in [(8,0),(5.4,22.5),(10.6,-22.5),(3,45),(13,-45)]:
   for y,h,r,t in [(5.8,6,1.3,'tube'),(11.8,1,1.35,'gold'),(12.8,.9,1.3,'mouth')]:
    box([x-r,y,8-r],[x+r,y+h,8+r],t)
    parts[-1]['rotation']=dict(origin=[x,6,8],axis='z',angle=angle)
 put(a/f'models/{name}/fan_stand.json',dict(parent='minecraft:block/block',textures={k:'minecraft:block/'+v for k,v in dict(particle='spruce_planks',base='spruce_planks',band='iron_block',tube='red_concrete',gold='yellow_terracotta',mouth='brown_terracotta').items()},elements=parts))
axes=json.loads((base/'data/minecraft/tags/block/mineable/axe.json').read_text())
axes['values']+=[ident(n) for n in ('starmine','ground_rack','fan_stand') if ident(n) not in axes['values']]
put(base/'data/minecraft/tags/block/mineable/axe.json',axes)
# Bare base plates for the Ponder scenes, as structure files.
import gzip,struct
def tag(kind,name,body):return bytes([kind])+struct.pack('>H',len(name))+name.encode()+body
def ints(v):return b'\3'+struct.pack('>i',len(v))+b''.join(struct.pack('>i',n) for n in v)
def text(v):return struct.pack('>H',len(v))+v.encode()
def plate(n):
 # Scenes may only place blocks inside the structure, so the space above the plate is part of it.
 cells=[(x,0,z,(x+z)%2) for x in range(n) for z in range(n)]+[(x,y,z,2) for y in range(1,4) for x in range(n) for z in range(n)]
 blocks=b''.join(tag(9,'pos',ints([x,y,z]))+tag(3,'state',struct.pack('>i',s))+b'\0' for x,y,z,s in cells)
 palette=b''.join(tag(8,'Name',text('minecraft:'+b))+b'\0' for b in ('polished_andesite','smooth_stone','air'))
 root=tag(9,'size',ints([n,4,n]))+tag(9,'palette',b'\12'+struct.pack('>i',3)+palette)+tag(9,'blocks',b'\12'+struct.pack('>i',len(cells))+blocks)+tag(9,'entities',b'\12'+struct.pack('>i',0))+tag(3,'DataVersion',struct.pack('>i',3955))
 path=a/'ponder'/f'plate_{n}.nbt';path.parent.mkdir(exist_ok=True)
 path.write_bytes(gzip.compress(tag(10,'',root+b'\0'),mtime=0))
plate(5);plate(9)
import sys
import fair
fair.generate()
if '--items-only' in sys.argv:
 sys.exit(0)
from acoustics import generate
generate(a,ns)
# A point of light through a lens: a tight core with a wide, faint skirt instead of a soft disc.
glow=Image.new('RGBA',(64,64))
for y in range(64):
 for x in range(64):
  r=min(1,((x-31.5)**2+(y-31.5)**2)**.5/31.5)
  v=.8*math.exp(-(r/.3)**2)*(1-r**4)+.2*(1-r)**2.2/(1+6*r)
  glow.putpixel((x,y),(round(255*v),)*3+(255,))
glow.save(a/'textures/glow.png')

import smoke
smoke.generate(a)
import workshop
workshop.generate(a)
