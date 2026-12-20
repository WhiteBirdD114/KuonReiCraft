from PIL import Image,ImageDraw,ImageFont
import json,numpy as np,math
parts,boxes=json.load(open('build/mesh.json'));tex=np.array(Image.open('src/main/resources/assets/kuonrei/textures/entity/rei_pig.png'))
def view(angle,W,H,scale):
 t=math.radians(angle);e=-.18
 R=np.array([[math.cos(t),0,math.sin(t)],[math.sin(t)*math.sin(e),math.cos(e),-math.cos(t)*math.sin(e)],[-math.sin(t)*math.cos(e),math.sin(e),math.cos(t)*math.cos(e)]])
 pixels=np.zeros((H,W,4),np.uint8);zbuf=np.full((H,W),1e4)
 for bone,x,y,z,w,h,d,u,v,m in boxes:
  origin=np.array(parts[bone])+[x,y,z]-[0,13,0];size=np.array([w,h,d]);
  for axis in range(3):
   if abs(R[2,axis])<1e-7:continue
   hi=R[2,axis]<0;P=origin.copy();P[axis]+=size[axis]*hi
   a,b,tx,ty=[(2,1,u+(w+d if hi else 0),v+d),(0,2,u+d,v),(0,1,u+d+(d+w if hi else 0),v+d)][axis]
   A=R@P;B=R[:,[a,b]];M=np.linalg.inv(B[:2]);center=np.array([W/2,H/2]);corners=[(A[:2]+B[:2]@[i,j])*scale+center for i in [0,size[a]] for j in [0,size[b]]];l,r=np.maximum(0,np.floor(np.min(corners,axis=0))).astype(int);L,T=np.minimum([W,H],np.ceil(np.max(corners,axis=0))).astype(int)
   if l>=L or r>=T:continue
   Y,X=np.mgrid[r:T,l:L].reshape(2,-1);I,J=M@((np.array([X+.5,Y+.5])-center[:,None])/scale-A[:2,None]);Z=A[2]+B[2]@[I,J];ok=(I>=0)&(J>=0)&(I<size[a])&(J<size[b])&(Z<zbuf[Y,X]);p,q=Y[ok],X[ok];zbuf[p,q]=Z[ok];pixels[p,q,:3]=np.minimum(255,tex[((ty+J[ok])*2).astype(int),((tx+I[ok])*2).astype(int)]*[.82,1.03,.97][axis]);pixels[p,q,3]=255
 return Image.fromarray(pixels)
im=Image.new('RGB',(1380,780),'#152b2a');dr=ImageDraw.Draw(im);font='/usr/share/fonts/wenquanyi/wqy-zenhei/wqy-zenhei.ttc'
def label(x,y,text,size,col='#eff9db'):dr.text((x,y),text,font=ImageFont.truetype(font,size),fill=col)
label(52,35,'澪猪   /   KuonReiCraft',43);label(55,100,'NEOFORGE   1.21.1     •     MODEL   03.2',18,'#9ed8ab');dr.rounded_rectangle((820,40,1340,740),26,'#203c39')
for angle,x,y,w,h,s in [(22,15,137,800,630,25),(0,850,64,460,320,14),(137,850,385,460,340,13)]:
 dr.ellipse((x+w*.23,y+h*.81,x+w*.8,y+h*.94),'#102623');img=view(angle,w,h,s);im.paste(img,(x,y),img)
im.save('build/preview.png')
