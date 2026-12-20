"""Optional Kaleidoscope Cookery stockpot; no Java dependency."""
import json
from pathlib import Path
from PIL import Image,ImageDraw
root=Path('src/main/resources')
recipes=root/'data/kuonrei/recipe'
loaded={'type':'neoforge:mod_loaded','modid':'kaleidoscope_cookery'}
def write(name,obj):
 p=recipes/(name+'.json');p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(obj,indent=2)+'\n')
def recipe(kind,items,conditions,**extra):
 return {'neoforge:conditions':conditions,'type':kind,'ingredients':[{'item':i} for i in items],
         'result':{'id':'kuonrei:pao_pig_soup','count':1},**extra}
veg=['minecraft:carrot','minecraft:potato']
write('pao_pig_soup',recipe('minecraft:crafting_shapeless',['minecraft:bowl','kuonrei:cooked_rei_pork',*veg],
 [{'type':'neoforge:not','value':loaded}]))
# Default water base and bowl carrier, matching the mod's native soups.
write('stockpot/pao_pig_soup',recipe('kaleidoscope_cookery:stockpot',['kuonrei:rei_pig_fragment',*veg],[loaded],
 time=300,finished_texture='kuonrei:stockpot/pao_pig_soup_finished',finished_bubble_color=0xF3B964))
# The stockpot directory is stitched by Kaleidoscope Cookery's block atlas source.
p=root/'assets/kuonrei/textures/stockpot/pao_pig_soup_finished.png';p.parent.mkdir(parents=True,exist_ok=True)
im=Image.new('RGB',(16,16),'#d98740');d=ImageDraw.Draw(im)
for i,line in enumerate(['..--......--....','.-..-.......-...','..tt...gg..ppr..','..tt..gg..pffr..','....-.....rrr..-','..gg....cc...-..','..g..o..cc..tt..','...-..o....-tt..','.ppr....gg....-.','.pffr...g..co...','..rr..-...cc..-.','....gg..tt...g..','..cc.g..tt..gg..','..cc....-.......','-....--.....o..-','...-.....--.....']):
 for j,k in enumerate(line):
  if k!='.':d.point((j,i),{'-':'#f1a849','t':'#ffda87','g':'#719944','p':'#f3aa82','f':'#ffdbad','r':'#ab553a','c':'#e75e25','o':'#ffdf97'}[k])
im.save(p)
