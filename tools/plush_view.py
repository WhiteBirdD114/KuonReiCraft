from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import math,json,struct,numpy as np
Path("build").mkdir(exist_ok=True)
A=Path('src/main/resources/assets/kuonrei');texfile=A/'textures/block/rei_plush.png';tex=np.array(Image.open(texfile));elements=json.loads((A/'models/block/rei_plush.json').read_text())['elements']
faces=[]
for el in elements:
 lo=np.array(el['from']);hi=np.array(el['to']);rot=el.get('rotation',{});origin=np.array(rot.get('origin',[0,0,0]));a=math.radians(rot.get('angle',0));c,s=math.cos(a),math.sin(a);R=np.array({'x':[[1,0,0],[0,c,-s],[0,s,c]],'y':[[c,0,s],[0,1,0],[-s,0,c]],'z':[[c,-s,0],[s,c,0],[0,0,1]]}[rot.get('axis','z')]);
 for key,ax,sg,i,j in [('south',2,1,0,1),('north',2,-1,0,1),('west',0,-1,2,1),('east',0,1,2,1),('up',1,1,0,2),('down',1,-1,0,2)]:
  u,v,r,b=np.array(el['faces'][key]['uv'])*16;pts=[];uv=[];n=R[:,ax]*sg
  for h,t in [(0,0),(0,1),(1,1),(1,0)]:
   p=lo.copy();p[ax]=hi[ax] if sg>0 else lo[ax];p[i]=hi[i] if h else lo[i];p[j]=hi[j] if t else lo[j];pts.append(R@(p-origin)+origin);uv.append((r if h else u,v if t else b))
  pts=np.array(pts);uv=np.array(uv)
  if np.cross(pts[1]-pts[0],pts[2]-pts[0])@n<0:pts=pts[::-1];uv=uv[::-1]
  faces.append((pts,n,uv))
print('bounds:',np.vstack([f[0] for f in faces]).min(0),np.vstack([f[0] for f in faces]).max(0))
def render(yaw,pitch,w,h,s):
 c,b=np.cos(yaw),np.sin(yaw);a,d=np.cos(pitch),np.sin(pitch);R=np.array([[c,0,b],[-b*d,-a,c*d],[-b*a,d,c*a]])
 pixels=np.zeros((h,w,4),np.uint8);zbuf=np.full((h,w),-1e6)
 for pts,n,uv in faces:
  normal=R@n
  if normal[2]<1e-6:continue
  p=(pts-[8,7.7,8])@R.T*s+[w/2,h/2,0];B=(p[[1,3]]-p[0]).T
  if abs(np.linalg.det(B[:2]))<1e-6:continue
  l,r=np.maximum(0,np.floor(p[:,:2].min(0))).astype(int);L,T=np.minimum([w,h],np.ceil(p[:,:2].max(0))).astype(int)
  if l>=L or r>=T:continue
  Y,X=np.mgrid[r:T,l:L].reshape(2,-1);ij=np.linalg.inv(B[:2])@(np.array([X+.5,Y+.5])-p[0,:2,None]);Z=p[0,2]+B[2]@ij;ok=(ij.min(0)>=0)&(ij.max(0)<=1)&(Z>zbuf[Y,X]);py,px=Y[ok],X[ok];zbuf[py,px]=Z[ok];i,j=(uv[0,:,None]+(uv[[1,3]]-uv[0]).T@ij[:,ok]).astype(int)
  shade=.78+.25*max(0,normal@[-.46,-.51,.73]);pixels[py,px,:3]=np.minimum(255,tex[j,i]*shade);pixels[py,px,3]=255
 return Image.fromarray(pixels)
# Export all exposed face UVs with nearest-neighbour sampling in the GLB.
buf=bytearray();views=[];acc=[]
def view(b):
 while len(buf)%4:buf.append(0)
 views.append(dict(buffer=0,byteLength=len(b),byteOffset=len(buf)));buf.extend(b);return len(views)-1
def array(a):
 a=np.array(a,dtype='<f4');acc.append(dict(bufferView=view(a.tobytes()),componentType=5126,count=len(a),type='VEC'+str(a.shape[1]),min=a.min(0).tolist(),max=a.max(0).tolist()));return len(acc)-1
pos=[];norm=[];uvs=[]
for pts,n,uv in faces:
 for i in [0,1,2,0,2,3]:pos.append((pts[i]-[8,0,8])/16);norm.append(n);uvs.append(uv[i]/256)
img=view(texfile.read_bytes());attr=dict(POSITION=array(pos),NORMAL=array(norm),TEXCOORD_0=array(uvs));g=dict(asset=dict(version='2.0'),scene=0,scenes=[dict(nodes=[0])],nodes=[dict(mesh=0,name='Rei Plush')],meshes=[dict(primitives=[dict(attributes=attr,material=0)])],materials=[dict(pbrMetallicRoughness=dict(baseColorTexture=dict(index=0),metallicFactor=0,roughnessFactor=1))],images=[dict(bufferView=img,mimeType='image/png')],samplers=[dict(magFilter=9728,minFilter=9728)],textures=[dict(source=0,sampler=0)],buffers=[dict(byteLength=len(buf))],bufferViews=views,accessors=acc)
j=json.dumps(g).encode();j+=b' '*(-len(j)%4);Path('build/ReiPlush.glb').write_bytes(struct.pack('<4sIII4s',b'glTF',2,28+len(j)+len(buf),len(j),b'JSON')+j+struct.pack('<I4s',len(buf),b'BIN\0')+buf)
im=Image.new('RGB',(1510,960),'#28403e');dr=ImageDraw.Draw(im);font='/usr/share/fonts/wenquanyi/wqy-zenhei/wqy-zenhei.ttc'
def text(x,y,t,n,col):dr.text((x,y),t,font=ImageFont.truetype(font,n),fill=col)
text(55,37,'久远澪   /   坐姿玩偶',44,'#fbf4e3');text(59,103,'KuonReiCraft     •     REI PLUSH      /      MODEL PREVIEW',19,'#afd4be');dr.rounded_rectangle((906,35,1468,925),30,fill='#354f4d')
for a,p,x,y,w,h,s in [(-.39,.18,20,135,864,800,43),(0,.025,916,49,532,425,24),(2.56,.22,916,481,532,425,22)]:
 layer=render(a,p,w*2,h*2,s*2).resize((w,h),Image.Resampling.LANCZOS);print(layer.getbbox());dr.ellipse((x+w*.21,y+h*.874,x+w*.81,y+h*.968),fill='#1d302f');im.paste(layer,(x,y),layer)
im.save('docs/rei-plush.png')
