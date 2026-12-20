from pathlib import Path
import subprocess,multiprocessing as mp
from math import sin,cos,pi
src=Path('tools/preview.py').read_text().split('im=Image.new')[0]
src=src.replace('angle,W,H,scale','angle,W,H,scale,time,mode').replace('e=-.18','e=-.065 if mode==3 else -.21').replace(' pixels=np',' camera=R.copy()\n pixels=np').replace('  origin=np.array(parts[bone])+[x,y,z]-[0,13,0];', '''  beat=sin(time*10.4) if mode==2 else 0
  swing=cos(time*9)*.64 if mode==1 else 0
  ax={'fl':swing+beat,'fr':-swing-beat,'bl':-swing,'br':swing,'head':.035*sin(time*2.4)}.get(bone,0)
  ay=(.8*beat if mode==2 else .34*sin(time*4.8)) if bone=='tail' else (.28*sin(time*2) if mode==0 and bone=='head' else 0)
  az=.28*beat if bone=='head' else 0
  R=camera@np.array([[cos(az),-sin(az),0],[sin(az),cos(az),0],[0,0,1]])@np.array([[cos(ay),0,sin(ay)],[0,1,0],[-sin(ay),0,cos(ay)]])@np.array([[1,0,0],[0,cos(ax),-sin(ax)],[0,sin(ax),cos(ax)]])
  offset=camera@(np.array(parts[bone])-[0,(11 if mode==3 else 13)+abs(beat)*2,0]);origin=np.array([x,y,z],float);''').replace('A=R@P','A=R@P+offset').replace('[.82,1.03,.97]','[.84,1.03,.98]')
exec(src)
font='/usr/share/fonts/wenquanyi/wqy-zenhei/wqy-zenhei.ttc';fonts={s:ImageFont.truetype(font,s) for s in (19,22,26,42)}
base=Image.new('RGB',(1280,720),'#122e2c');d=ImageDraw.Draw(base)
for y in range(720):
 c=y/720;d.line((0,y,1280,y),fill=(int(16+c*15),int(40+c*35),int(40+c*25)))
for y in range(455,720,44):d.line((0,y,1280,y),'#30554c')
for x in range(-1200,2400,130):d.line((x,455,640+(x-640)*2,720),'#30554c')
d.text((53,38),'澪猪   /   KuonReiCraft',font=fonts[42],fill='#f4ffe5');d.text((55,101),'NEOFORGE  1.21.1     •     v0.5.2',font=fonts[19],fill='#acd9b4');d.text((1225,60),'3D 模型预览  ·  非游戏实录',anchor='ra',font=fonts[22],fill='#c4e5d2')
def frame(k):
 t=k/24;mode=0 if t<6 else 1 if t<10 else 2 if t<14 else 3
 a=25+360*(t/6-sin(t*pi/3)/(2*pi)) if mode==0 else 63+17*sin((t-6)*1.4) if mode==1 else 24*cos((t-10)*1.3)
 if mode==3:a=8+8*cos((t-14)*pi/3)
 im=base.copy();dr=ImageDraw.Draw(im);dr.ellipse((426,548,854,618),fill='#142d28');pic=view(a,840,640,36 if mode==3 else 21.5 if mode!=2 else 22.5,t,mode);im.paste(pic,(220,36),pic)
 if mode==2:
  for n in range(4):
   f=(t*1.1+n*.25)%1;dr.text((640+(-1)**n*(260+55*f),340-210*f),'♪',font=fonts[42],fill=['#ffb6ce','#ebf99a'][n%2])
 dr.text((55,634),['01    360° 环绕 · 转头与摇尾','02    四腿交替 · 行走','03    小澪猪和僵尸跳舞，跳呀跳呀一二一～','04    银色 ∞ 发夹  ·  正脸特写'][mode],font=fonts[26],fill='#f0ffdd');dr.text((1225,637),f'{int(t):02d}  /  17 s',font=fonts[22],anchor='ra',fill='#c7ecce');dr.rectangle((55,688,1225,691),'#467067');dr.rectangle((55,688,55+1170*k/407,691),'#b5f783');return im.tobytes()
if __name__=='__main__':
 with mp.get_context('fork').Pool(6) as pool:
  proc=subprocess.Popen('ffmpeg -loglevel error -y -f rawvideo -pixel_format rgb24 -video_size 1280x720 -framerate 24 -i - -c:v libx264 -threads 3 -preset veryfast -crf 16 -pix_fmt yuv420p -movflags +faststart build/KuonRei.mp4'.split(),stdin=subprocess.PIPE)
  for i,b in enumerate(pool.imap(frame,range(408))):
   if i in [0,72,168,275,395]:Image.frombytes('RGB',(1280,720),b).resize((640,360)).save('build/f%d.jpg'%i)
   proc.stdin.write(b)
  proc.stdin.close();assert proc.wait()==0
