"""Seated Rei. Local +Z faces south. Dimensions in sixteenths of a block."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import json, math
A=Path('src/main/resources/assets/kuonrei');T=A/'textures/block';T.mkdir(parents=True,exist_ok=True)
def save(p,obj):
 p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(obj,indent=2,ensure_ascii=False)+'\n')
colors={'hair':'#e5f1da','shade':'#bdd5bc','light':'#f2f8e6','lock':'#d3e7ce','skin':'#fff0e5','hand':'#ffdfd5','cream':'#fffaec','hem':'#dfcfb6','cap':'#fffdf3','brown':'#665044','dark':'#403138','skirt':'#58433c','fold':'#776052','cocoa':'#866858','blue':'#99d9e9','sky':'#c8f1f6','blue2':'#68aecb','lemon':'#ffebac','yellow':'#efc36e','pink':'#ffccd4','sole':'#413136','pin':'#fff2f4','gold':'#c28b53','seed':'#9db694'}
atlas=Image.new('RGB',(256,256));d=ImageDraw.Draw(atlas);tiles={}
for i,(key,col) in enumerate(colors.items()):
 x=i%12*20;y=i//12*20;d.rectangle((x,y,x+19,y+19),col);tiles[key]=(x+2,y+2,x+18,y+18)
# Front face UV island, with intentionally chunky embroidered eyes and cheeks.
face=Image.new('RGB',(64,48),colors['skin']);f=ImageDraw.Draw(face)
for i in range(3):f.line((i,0,i,47),'#f7dcd3');f.line((63-i,0,63-i,47),'#f7dcd3')
for flip in [False,True]:
 eye=Image.new('RGBA',(18,18));e=ImageDraw.Draw(eye)
 e.rectangle((2,3,16,15),'#fffcf9');e.rectangle((4,2,15,14),'#483642');e.rectangle((5,4,14,14),'#80646a');e.rectangle((5,8,14,14),'#c78388');e.rectangle((5,11,14,14),'#efacb2');e.rectangle((6,14,13,15),'#ffced0');e.rectangle((8,4,11,11),'#543a49');e.rectangle((3,1,15,3),'#322636');e.rectangle((1,2,4,4),'#322636');e.rectangle((0,1,2,2),'#322636');e.rectangle((2,4,3,8),'#392c39');e.rectangle((6,4,8,6),'#ffffff');e.rectangle((11,12,13,13),'#d9f5ff');e.point((13,8),'white')
 if flip:eye=eye.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
 face.paste(eye,(39 if flip else 7,18),eye)
 x=49 if flip else 5;f.rectangle((x,34,x+9,36),'#ffcfca');f.rectangle((x+2,33,x+7,37),'#ffcfca')
 for i in (2,5,8):f.line((x+i,34,x+i-1,36),'#f49399')
# Two shallow rounded arcs, with a low central rise and softened ends.
for j,line in enumerate(['+...++...+','#+.+##+.+#','+###..###+']):
 for i,pixel in enumerate(line):
  if pixel!='.':f.point((27+i,36+j),'#864e52' if pixel=='#' else '#c9918a')
f.line((31,33,32,33),'#edb9ac');atlas.paste(face,(4,64));tiles['face']=(4,64,68,104)
tiles['jaw']=(10,104,62,108);tiles['chin']=(16,108,56,112)
def tile(key,x,y,w,h,c):
 tiles[key]=(x,y,x+w,y+h);d.rectangle((x,y,x+w-1,y+h-1),colors[c]);return x,y
x,y=tile('badge',76,64,48,28,'shade');d.rounded_rectangle((x+2,y+2,x+45,y+25),6,'#fffbea');font='/usr/share/fonts/wenquanyi/wqy-zenhei/wqy-zenhei.ttc';d.text((x+24,y+12),'蜜瓜',font=ImageFont.truetype(font,19),anchor='mm',fill='#64483a',stroke_width=0)
x,y=tile('lid',130,64,32,16,'lemon')
for i in range(2,31,4):d.line((x+i,y+13,x+i+1,y+13),'#c39250')
x,y=tile('snap',168,64,10,10,'gold');d.line((x+2,y+2,x+7,y+7),'#fff2af',2);d.line((x+7,y+2,x+2,y+7),'#fff2af',2)
x,y=tile('fringe',180,64,16,24,'hair');d.rectangle((x+1,y+8,x+6,y+9),'#fcffef');d.rectangle((x+7,y+6,x+14,y+7),'#fcffef');d.rectangle((x+11,y+16,x+14,y+20),'#bbd0b2');d.rectangle((x+12,y+17,x+13,y+19),'#f0f7d8')
x,y=tile('pleat',204,64,12,24,'brown');d.rectangle((x,y+19,x+11,y+20),'#e9d5ad');d.rectangle((x,y,x+1,y+18),'#574339')
x,y=tile('tie',222,64,10,26,'skirt');d.line((x+3,y,x+3,y+25),'#aa8768',2)
atlas.save(T/'rei_plush.png');elements=[];labels=[]
def cube(name,c,x,y,z,w,h,b,rot=0,axis='z',front=None,origin=None):
 def vec(v):return [round(q,4) for q in v]
 def uv(k):return [n/16 for n in tiles[k]]
 elem={'from':vec((x-w/2,y-h/2,z-b/2)),'to':vec((x+w/2,y+h/2,z+b/2)), 'faces':{side:{'texture':'#cloth','uv':uv(front if side=='south' and front else c)} for side in ['south','north','east','west','up','down']}}
 if rot:elem['rotation']={'axis':axis,'origin':vec(origin or (x,y,z)),'angle':rot}
 elements.append(elem);labels.append(name)
# Short torso, a seated skirt and two forward-splayed Mary Janes.
cube('blouse','cream',8,4.05,7.35,4.65,4.45,3.65)
cube('skirt','skirt',8,1.52,7.55,6,3.04,4.88)
cube('lap','brown',8,2.36,9.4,5.62,1.22,2.35,22.5,'x',front='pleat')
for s in (-1,1):
 cube('pleat','fold',8+2.8*s,1.62,7.57,1.12,2.98,4.84,22.5*s,front='pleat')
 cube('leg','skin',8+2*s,1.16,11.02,2.06,2.1,3.92,s*22.5,'y')
 for name,c,y,z,w,h,b in [('sole','sole',.29,13.18,2.34,.56,2.68),('shoe','brown',1.19,13.21,2.24,1.72,2.53),('instep','cream',2.03,12.91,1.75,.21,1.48),('strap','skirt',2.16,12.97,2.18,.26,.41),('toe','cocoa',1.94,14.14,1.85,.39,.66),('button','gold',1.95,12.95,.26,.37,.36)]:
  cx=8+s*2.87;cube(name,c,cx+(s*1.1 if name=='button' else 0),y,z,w,h,b,22.5*s,'y',origin=(cx,1.2,13.18))
 # Wide sleeves turn out past the skirt; hands just touch the ground.
 pivot=(8+2.23*s,5.45,7.6)
 for name,c,y,h,w in [('sleeve','cream',3.62,3.86,1.94),('cuff','hem',1.84,.47,2.12),('wrist','cream',1.55,.32,2.03),('palm','hand',.77,1.4,1.43)]:
  cube(name,c,pivot[0],y,7.6,w,h,2.25 if name!='palm' else 1.62,s*22.5,origin=pivot)
 cube('fingers','skin',8+s*4.19,.44,7.96,1.48,.87,1.65)
 cube('collar','brown',8+s*1.14,5.51,9.26,2.67,1.24,.34,s*22.5)
 cube('collar braid','hem',8+s*1.26,5.16,9.45,2.28,.13,.13,s*22.5)
cube('back collar','brown',8,5.37,5.46,4.94,1.6,.35)
cube('back trim','hem',8,4.87,5.25,4.81,.14,.1)
cube('bag strap','yellow',7.36,4.24,9.65,5.58,.45,.21,-45)
cube('strap back','yellow',7.9,4.03,5.24,5.22,.47,.16,-45)
cube('charm','blue2',6.08,4.52,9.91,.62,.82,.36,22.5)
cube('charm glint','sky',6.02,4.67,10.11,.25,.28,.1)
for s in (-1,1):
 cube('tie end','blue',8+s*.43,4.01,9.91,.46,1.46,.24,s*22.5)
 cube('bow','blue',8+s*.68,4.91,10.08,1.18,.94,.45,s*22.5)
 cube('bow fold','sky',8+s*.71,5.08,10.31,.78,.15,.05,s*22.5)
 cube('rabbit ear','shade',9.85+s*.29,5.47,9.83,.24,.59,.25,s*-22.5)
cube('rabbit badge','shade',9.85,4.96,9.52,1.36,.79,1.0,front='badge')
cube('knot','blue2',8,4.85,10.26,.65,.7,.51)
cube('satchel','yellow',10.36,3.17,10.38,2.74,2.08,1.56,-22.5)
cube('flap','lemon',10.54,3.58,11.19,2.73,1.17,.23,-22.5,front='lid')
cube('clasp','gold',10.31,3.09,11.38,.48,.48,.22,-22.5,front='snap')
# Oversized head, asymmetric parted hair, swept bangs.
cube('neck','skin',8,6.4,7.63,2,1.64,2)
# Narrow cheeks with two inset steps below the smile, preserving eye height.
cube('face','skin',8,9.975,7.64,6.88,5.13,6.12,front='face')
cube('jaw','skin',8,7.15,7.875,5.58,.52,5.55,front='jaw')
cube('chin','skin',8,6.635,8.21,4.26,.51,4.76,front='chin')
# Chamfer the lower cheeks, rounding into the chin without widening the head.
for s in (-1,1):
 cube('cheek bevel','skin',8+s*2.76,7.18,9.12,.73,1.08,3.02,-45*s)
 cube('chin bevel','skin',8+s*2.05,6.81,9.14,.88,.58,2.87,22.5*s)
cube('bob','lock',8,10.28,5.28,9.23,6.95,4.57)
cube('crown','hair',8,12.56,7.12,9.24,2.4,6.96)
cube('crown top','light',8,13.72,7.17,7.72,1.21,5.96)
for s in (-1,1):
 cube('bob side','hair',8+s*4.13,10.11,6.83,2.07,6.82,5.65)
 cube('swept temple','lock',8+s*4.5,12.46,7.11,1.48,2.9,6.62,s*22.5)
 cube('back tips','shade',8+s*3.89,7.18,5.38,1.83,2.86,4.58,s*22.5)
 cube('ear','hand',8+s*3.69,8.26,9.52,1.05,1.57,1.45)
 cube('side lock','hair',8+s*4.12,9.9,9.98,1.78,5.76,1.94)
 cube('flick','lock',8+s*4.36,7.06,10.16,1.19,2.22,1.47,s*22.5)
 cube('cheek lock','light',8+s*3.30,9.09,10.62,.79,4.45,1)
 cube('outer bang','hair',8+s*3.21,12.01,10.74,2.08,3.08,1.05,s*22.5,front='fringe')
 cube('bang','hair',8+s*1.38,12.12,10.96,2.2,3.1,1.03,s*22.5,front='fringe')
cube('part','light',7.98,11.77,11.26,1.28,3.65,.81,22.5)
cube('hairpin','pink',4.07,10.73,11.23,1.78,.32,.69,-22.5)
cube('hairpin glint','pin',4.07,10.74,11.59,1.51,.14,.06,-22.5)
for s in [-1,1]:
 cube('ribbon loop','brown',3.08+s*.51,9.16,10.89,.95,.57,.6,s*22.5)
 cube('ribbon tail','skirt',3.04+s*.44,8.33,10.97,.32,1.52,.4,s*22.5)
cube('ribbon knot','dark',3.04,9.1,11.17,.45,.52,.45)
# One shared pivot keeps the cap and its band parallel.
for name,col,y,w,h,b in [('brim','brown',13.41,5.26,.44,5.98),('beret','cream',14.07,6.08,1.16,6.58),('top','cap',14.78,4.76,.57,5.6),('button','hem',15.19,.66,.32,.68)]:
 cube(name,col,11.19,y,7.56,w,h,b,-22.5,origin=(11.19,13.41,7.56))
cube('hat ribbon','brown',13.33,12.61,9.22,1.02,.7,1.08,-22.5)
cube('ribbon','skirt',13.38,11.11,9.71,.79,3.01,.61,front='tie')
cube('ribbon','skirt',13.91,11.27,8.93,.77,2.88,.87,22.5,front='tie')
# Slim the torso and limbs, then reduce the head a little more around the neck.
# Scale the posed centres, not just local pivots, to keep angled pieces attached.
head_start=labels.index('face')
for index,el in enumerate(elements):
 head=index>=head_start
 scale=(.81,.93,.90) if head else (.815,1,.94)
 anchor=(8,6.38,7.6)
 def scaled(v):return [a+(x-a)*k for x,a,k in zip(v,anchor,scale)]
 center=[(a+b)*.5 for a,b in zip(el['from'],el['to'])]
 half=[(b-a)*k*.5 for a,b,k in zip(el['from'],el['to'],scale)]
 if 'rotation' in el:
  rot=el['rotation'];pivot=rot['origin'];angle=math.radians(rot['angle']);c=math.cos(angle);s=math.sin(angle)
  i,j={'x':(1,2),'y':(2,0),'z':(0,1)}[rot['axis']]
  a,b=center[i]-pivot[i],center[j]-pivot[j]
  center[i],center[j]=pivot[i]+a*c-b*s,pivot[j]+a*s+b*c
  rot['origin']=[round(x,5) for x in scaled(center)]
 for key,sign in [('from',-1),('to',1)]:el[key]=[round(a+sign*b,5) for a,b in zip(scaled(center),half)]
model={'ambientocclusion':False,'textures':{'cloth':'kuonrei:block/rei_plush','particle':'kuonrei:block/rei_plush'},'elements':elements}
save(A/'models/block/rei_plush.json',model)
save(A/'models/item/rei_plush.json',{'parent':'kuonrei:block/rei_plush','display':{'gui':{'rotation':[15,-24,0],'translation':[0,0,0],'scale':[.88,.88,.88]},'ground':{'scale':[.48]*3,'translation':[0,2,0]},'fixed':{'scale':[.8]*3},'thirdperson_righthand':{'rotation':[65,25,0],'translation':[0,2,0],'scale':[.43]*3},'firstperson_righthand':{'rotation':[0,-25,0],'translation':[0,2,0],'scale':[.46]*3}}})
print(len(elements),'boxes')
