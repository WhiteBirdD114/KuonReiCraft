"""Generate the jellyfish resources. Optional inputs: wet JPEG and packaged-head PNG."""
from PIL import Image,ImageDraw,ImageOps,ImageFilter,ImageFont
from pathlib import Path
import json,sys
res=Path('src/main/resources');assets=res/'assets/kuonrei';data=res/'data/kuonrei';items=assets/'textures/item'
def dump(path,obj):
 path.parent.mkdir(parents=True,exist_ok=True);path.write_text(json.dumps(obj,indent=2)+'\n')
if len(sys.argv)==3:
 # Average out the JPEG's scan lines before reducing the inventory icon.
 wet=ImageOps.exif_transpose(Image.open(sys.argv[1])).convert('RGB')
 wet=ImageOps.autocontrast(wet.resize((128,128),Image.Resampling.BOX),cutoff=1)
 wet=wet.resize((112,112),Image.Resampling.LANCZOS)
 icon=Image.new('RGBA',(128,128));icon.paste(wet,(8,8));icon.save(items/'wet_jellyfish.png')
 # The source is a transparent pouch photographed on white. The silhouette,
 # filling and printing need separate mattes; no global white-key threshold.
 import numpy as np
 bag=Image.open(sys.argv[2]).convert('RGB')
 if bag.size!=(371,371):raise ValueError('This matte is specific to the 371x371 package photo')
 def region(points,radius):
  m=Image.new('L',bag.size);ImageDraw.Draw(m).polygon(points,fill=255)
  return np.asarray(m.filter(ImageFilter.GaussianBlur(radius)),dtype=float)/255
 outline=[(72,6),(104,4),(145,9),(193,6),(237,5),(263,10),(324,12),(328,63),(330,76),(328,112),(326,148),(323,184),(326,222),(324,267),(321,304),(324,336),(321,357),(295,355),(258,357),(232,362),(203,359),(172,361),(146,365),(120,359),(96,355),(75,357),(49,362),(48,323),(45,270),(45,228),(44,198),(42,159),(40,122),(41,77),(45,55),(56,33)]
 outer=region(outline,.65)
 fill=region([(59,126),(99,108),(124,131),(153,137),(169,124),(194,111),(226,108),(271,109),(310,120),(300,175),(303,207),(305,253),(304,300),(309,331),(290,341),(67,338),(66,299),(63,251),(63,223),(78,185),(66,150)],3)
 ink=region([(66,18),(111,16),(156,21),(201,21),(236,19),(280,24),(325,24),(327,72),(272,72),(216,77),(180,75),(124,76),(89,78),(48,68),(47,53)],1.6)
 ink=np.maximum(ink,region([(51,331),(93,328),(141,337),(192,332),(249,336),(305,334),(321,339),(320,352),(276,351),(242,357),(201,354),(150,361),(96,350),(50,357)],1.2))
 rgb=np.array(bag,dtype=float);low=rgb.min(2);chroma=rgb.max(2)-low
 def ramp(v,lo,hi):
  t=np.clip((v-lo)/(hi-lo),0,1);return t*t*(3-2*t)
 # Matte clear film: suppress glare, protecting the red seals and printed ink.
 solid=np.maximum.reduce([fill,ink,ramp(chroma,9,44),ramp(255-low,47,123)])
 seam=outer*(1-region(outline,3.7))
 film=.115+.22*ramp(255-low,1,55)+.24*seam
 alpha=film+(1-film)*solid
 fg=255-(255-rgb)/alpha[:,:,None]
 fg=np.minimum(fg, [153,163,169]+solid[:,:,None]*[102,92,86])
 # Neutral specular streaks on the contents borrow the nearby warm tone.
 glare=fill*(1-ink)*ramp(low,164,230)*(1-ramp(chroma,12,56))
 base=np.array(bag.filter(ImageFilter.MedianFilter(9)),dtype=float)
 target=np.minimum(base,[217,193,156])
 fg-=glare[:,:,None]*np.maximum(fg-target,0)
 rgba=np.dstack([np.clip(fg,0,255),255*alpha*outer]).round().astype('uint8')
 bag=Image.fromarray(rgba);bag=bag.crop(bag.getbbox());bag.thumbnail((122,122),Image.Resampling.LANCZOS)
 icon=Image.new('RGBA',(128,128));icon.alpha_composite(bag,((128-bag.width)//2,(128-bag.height)//2))
 icon.putalpha(icon.getchannel('A').point(lambda x:0 if x<9 else x));icon.save(items/'dried_jellyfish_head.png')
# Ice-blue bell with a lilac rim and eight striped tentacles.
skin=Image.new('RGB',(128,32));d=ImageDraw.Draw(skin)
rows='c6f4ed b2eaf1 96daea 89cde5 9baddf b6a4e2 967fc5 947fc5 947fc5 947fc5 a895dd b5b2eb 9cd9e8'
for y,c in enumerate(rows.split()):
 start,end=[(0,2),(3,6),(7,8),(9,14),(15,16),(17,19),(20,22),(23,24),(25,25),(26,27),(28,28),(29,29),(30,31)][y]
 d.rectangle((0,start,127,end),'#'+c)
for x in (41,52):
 d.rectangle((x,9,x+2,12),'#334465');d.point((x,9),'#f7ffff')
for x in (39,54):d.line((x,13,x+2,13),'#f3adc9')
for x in (15,26,42,53,70,81,99,110):d.line((x,18,x+1,18),'#e6d3f9')
for x in (14,22,40,50,77,103):d.line((x,5,x+1,5),'#d7faf2')
skin.save(assets/'textures/entity/jellyfish.png')
for name in ['wet_jellyfish','dried_jellyfish_head']:
 dump(assets/f'models/item/{name}.json',dict(parent='minecraft:item/generated',textures=dict(layer0='kuonrei:item/'+name)))
dump(assets/'models/item/jellyfish_spawn_egg.json',dict(parent='minecraft:item/template_spawn_egg'))
dump(data/'neoforge/biome_modifier/jellyfish_spawns.json',dict(type='neoforge:add_spawns',biomes='#minecraft:is_ocean',spawners=dict(type='kuonrei:jellyfish',weight=3,minCount=1,maxCount=3)))
dump(data/'loot_table/entities/jellyfish.json',dict(type='minecraft:entity',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name='kuonrei:wet_jellyfish')])]))
for recipe,ticks in [('smelting',200),('smoking',100),('campfire_cooking',600)]:
 dump(data/f'recipe/dried_jellyfish_head_from_{recipe}.json',dict(type='minecraft:'+recipe,category='food',cookingtime=ticks,experience=.35,ingredient=dict(item='kuonrei:wet_jellyfish'),result=dict(id='kuonrei:dried_jellyfish_head')))
