from PIL import Image,ImageDraw
from pathlib import Path
import json,random
random.seed(7)
res=Path('src/main/resources'); assets=res/'assets/kuonrei'
def dump(p,d):
 p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(d,ensure_ascii=False,indent=2))
S=2
tex=Image.new('RGB',(128*S,128*S),'#eff7e5'); draw=ImageDraw.Draw(tex)
colors=dict(green='#51a132',lime='#62b43d',shade='#44872b',hoof='#365f2b',hair='#c9e2c2',mint='#bedab8',ice='#b7d5b2',skin='#f7efe3',black='#322934',silver='#a6b8aa')
parts={};boxes=[]; x=y=row=0
# Coordinates: model units, down is positive Y, front is -Z. Each part rotates at its pivot.
def part(name,a,b,c):
 global bone
 parts[name]=(a,b,c);bone=name
def box(a,b,c,w,h,d,material):
 global x,y,row
 width=2*(w+d)+2;height=h+d+2
 if x+width>128:x=0;y+=row;row=0
 assert y+height<=128
 u=x+1;v=y+1;x+=width;row=max(row,height)
 boxes.append([bone,a,b,c,w,h,d,u,v,material]); color=colors[material]
 draw.rectangle(((u-1)*S,(v-1)*S,(u+width-1)*S-1,(v+height-1)*S-1),fill=color)
 def rect(i,j,k,l,col):
  draw.rectangle(((u+d)*S+i,(v+d)*S+j,(u+d)*S+k,(v+d)*S+l),fill=col)
 if material in ('green','hair','ice','mint'):
  base=tuple(bytes.fromhex(color[1:]));
  for i in range(0,2*(w+d)*S,S):
   for j in range(0,(d+h)*S,S):
    t=random.choice([-5,-2,0,0,4])-(9 if j>=(d+h-1)*S else 0)
    rect(i-d*S,j-d*S,i-d*S+S-1,j-d*S+S-1,tuple(max(0,min(255,k+t)) for k in base))
 def sprite(left,top,lines):
  palette={'k':'#382e38','r':'#e47b8e','p':'#ffadba','a':'#a5d9e2','w':'#fffcf2','s':'#94a4bc','d':'#67748a','b':'#5b4654'}
  for j,line in enumerate(lines):
   for i,c0 in enumerate(line):
    if c0!='.':rect(left+i,top+j,left+i,top+j,palette[c0])
 if material=='skin':
  for left in (2,12):sprite(left,6,['.kkkk.','kaaaak','kwrrrk','krrrrk','krrrrk','krpppk','.kkkk.'])
 if bone=='head' and w==6 and h==3:
  if a>0:sprite(3,1,['.ss..ss.','s..sw..s','s..ds..s','.ds..sd.'])
  else:sprite(1,0,['.k....k.','k.k..k.k','k..bb..k','.kk..kk.','..k..k..'])
 if bone in ('fl','fr','bl','br'):
  rect(-d*S,(h-1)*S,(2*w+d)*S-1,h*S-1,colors['hoof'])
part('body',0,0,0)
box(-6,7,-5,12,11,16,'green')
for name,X,Z in [('fl',4,-3),('fr',-4,-3),('bl',4,8),('br',-4,8)]:
 part(name,X,17,Z);box(-2,0,-2,4,7,4,'green')
part('tail',0,9,11)
for args in [(-.5,-.5,0,1,1,2),(-.5,-2.5,1,1,2,1),(-2.5,-3.5,1,3,1,1),(-2.5,-2.5,1,1,2,1),(-1.5,-1.5,1,1,1,1)]:box(*args,'lime')
part('head',0,11,-6)
box(-5,-2,-6,10,8,6,'skin');box(-6,-5,-5,12,11,6,'ice');box(-5,-6,-5,10,1,6,'hair')
box(-6,-5,-6.5,12,3,2,'hair')
for side in [-1,1]:
 box(-7 if side<0 else 5,-3,-6.5,2,10,6,'hair')
 box(-6 if side<0 else 5,1,-7,1,7,2,'ice')
 box(-7 if side<0 else 1,-3,-7.1,6,3,1,'hair')
 box(-5 if side<0 else 3,0,-7,2,1,1,'hair')
box(-1,-3,-7.25,2,5,2,'hair')
path=assets/'textures/entity/rei_pig.png';path.parent.mkdir(parents=True,exist_ok=True);tex.save(path)
java='''package dev.kuonrei.client;
// Generated from tools/model.py. Edit the geometry there.
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
final class Geometry {
    static LayerDefinition layer(){
        MeshDefinition mesh=new MeshDefinition();
'''
for name,pos in parts.items():
 java+='        mesh.getRoot().addOrReplaceChild("'+name+'",CubeListBuilder.create()\n'
 for n,a,b,c,w,h,d,u,v,m in boxes:
  if n==name:java+=f'            .texOffs({u},{v}).addBox({a}f,{b}f,{c}f,{w}f,{h}f,{d}f)\n'
 java+='            ,PartPose.offset('+','.join(str(k)+'f' for k in pos)+'));\n'
Path('src/main/java/dev/kuonrei/client/Geometry.java').write_text(java+'        return LayerDefinition.create(mesh,128,128);\n    }\n}\n')
dump(Path('build/mesh.json'),[parts,boxes]);print(len(boxes),'cuboids')
for lang,strings in [('zh_cn',['澪猪','澪猪刷怪蛋','刨猪汤','小澪猪和僵尸跳舞，跳呀跳呀一二一～','别吃窝！坚果猪不好七！','我两岁了，我爱吃汉堡！','澪猪真是顶萌啊！']),('en_us',['Rei Pig','Rei Pig Spawn Egg','Pork Feast Soup','Dance with a zombie, one two one!','Please don’t eat me!','I’m two and I love burgers!','Rei Pig is adorable!'])]:
 names=['水母','水母刷怪蛋','湿水母','海蜇头'] if lang=='zh_cn' else ['Jellyfish','Jellyfish Spawn Egg','Wet Jellyfish','Dried Jellyfish Head']
 labels=dict(zip(['entity.kuonrei.rei_pig','item.kuonrei.rei_pig_spawn_egg','item.kuonrei.pao_pig_soup']+['message.kuonrei.pet.'+str(i) for i in range(4)],strings))
 labels.update(zip(['entity.kuonrei.jellyfish','item.kuonrei.jellyfish_spawn_egg','item.kuonrei.wet_jellyfish','item.kuonrei.dried_jellyfish_head'],names))
 labels['block.kuonrei.rei_plush']='久远澪坐姿玩偶' if lang=='zh_cn' else 'Kuon Rei Plush'
 labels['item.kuonrei.rei_pig_fragment']='澪猪碎片' if lang=='zh_cn' else 'Rei Pig Fragment'
 labels['item.kuonrei.cooked_rei_pork']='熟澪猪肉' if lang=='zh_cn' else 'Cooked Rei Pork'
 labels['item.kuonrei.awkward_ball']=labels['entity.kuonrei.awkward_ball']='流汗澪豆' if lang=='zh_cn' else 'Sweaty Rei Bean'
 dump(assets/f'lang/{lang}.json',labels)
for item,ingredients in [('rei_pig_spawn_egg',['egg','slime_ball','green_dye','carrot','porkchop'])]:
 dump(res/f'data/kuonrei/recipe/{item}.json',dict(type='minecraft:crafting_shapeless',ingredients=[dict(item=i if ':' in i else 'minecraft:'+i) for i in ingredients],result=dict(id='kuonrei:'+item,count=1)))
# Soup recipes are maintained separately by tools/stockpot.py.
dump(assets/'models/item/rei_pig_spawn_egg.json',dict(parent='minecraft:item/template_spawn_egg'))
dump(assets/'models/item/pao_pig_soup.json',dict(parent='minecraft:item/generated',textures=dict(layer0='kuonrei:item/pao_pig_soup')))
im=Image.new('RGBA',(16,16));dr=ImageDraw.Draw(im)
for i,line in enumerate(['.....w...w......','....w.....w.....','.....w...w......','....kkkkkkkk....','..kkttgtppttkk..','.ktgtppgttppttk.','kttpptrrtggttptk','kbbbttttttttbbbk','.kllbbbbbbbbbbk.','.kbllllllbbbbbk.','..kbllbbbbbbdk..','...kbbbbbbddk...','....kddddddk....','.....kkkkkk.....']):
 for j,c in enumerate(line):
  if c!='.':dr.point((j,i+1),dict(zip('wkgtprbld',['#c9e2c2','#37232b','#70b936','#efae48','#ed8170','#c9323d','#935332','#ce8e54','#633629']))[c])
(assets/'textures/item').mkdir(exist_ok=True);im.save(assets/'textures/item/pao_pig_soup.png')
dump(res/'pack.mcmeta',dict(pack=dict(pack_format=34,description='KuonReiCraft')))
