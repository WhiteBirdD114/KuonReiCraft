# Standalone glTF preview using the same cuboids and atlas as the game.
import json,struct,numpy as np
from pathlib import Path
parts,boxes=json.load(open('build/mesh.json'));buf=bytearray();views=[];acc=[];meshes=[];nodes=[]
def view(b):
 while len(buf)%4:buf.append(0)
 views.append(dict(buffer=0,byteLength=len(b),byteOffset=len(buf)));buf.extend(b);return len(views)-1
def array(a):
 a=np.array(a,dtype='<f4');acc.append(dict(bufferView=view(a.tobytes()),componentType=5126,count=len(a),type='VEC'+str(a.shape[1]),min=a.min(0).tolist(),max=a.max(0).tolist()));return len(acc)-1
img=view(Path('src/main/resources/assets/kuonrei/textures/entity/rei_pig.png').read_bytes())
for name,origin in parts.items():
 pos=[];norm=[];uv=[]
 for bone,x,y,z,w,h,d,u,v,m in boxes:
  if bone!=name:continue
  size=np.array([w,h,d]);start=np.array([x,y,z],float)
  for axis in range(3):
   for hi in (0,1):
    a,b,tx,ty=[(2,1,u+(w+d if hi else 0),v+d),(0,2,u+d+(w if hi else 0),v),(0,1,u+d+(d+w if hi else 0),v+d)][axis];N=np.eye(3)[axis]*(2*hi-1);order=[(0,0),(1,0),(1,1),(0,0),(1,1),(0,1)]
    if np.cross(np.eye(3)[a],np.eye(3)[b])@N<0:order.reverse()
    for i,j in order:
     pt=start.copy();pt[axis]+=size[axis]*hi;pt[a]+=size[a]*i;pt[b]+=size[b]*j;pos.append(pt*[1,-1,-1]/16);norm.append(N*[1,-1,-1]);U=1-i if (axis==2 and hi) or (axis==0 and not hi) else i;uv.append([(tx+size[a]*U)/128,(ty+size[b]*j)/128])
 nodes.append(dict(name=name,mesh=len(meshes),translation=((np.array(origin)-[0,24,0])*[1,-1,-1]/16).tolist()));meshes.append(dict(name=name,primitives=[dict(attributes=dict(POSITION=array(pos),NORMAL=array(norm),TEXCOORD_0=array(uv)),material=0)]))
g=dict(asset=dict(version='2.0',generator='ReiPig'),scene=0,scenes=[dict(nodes=list(range(len(nodes))))],nodes=nodes,meshes=meshes,materials=[dict(pbrMetallicRoughness=dict(baseColorTexture=dict(index=0),metallicFactor=0,roughnessFactor=1))],images=[dict(bufferView=img,mimeType='image/png')],samplers=[dict(magFilter=9728,minFilter=9728)],textures=[dict(source=0,sampler=0)],buffers=[dict(byteLength=len(buf))],bufferViews=views,accessors=acc)
j=json.dumps(g).encode();j+=b' '*(-len(j)%4);out=struct.pack('<4sIII4s',b'glTF',2,28+len(j)+len(buf),len(j),b'JSON')+j+struct.pack('<I4s',len(buf),b'BIN\0')+buf;Path('build/KuonRei.glb').write_bytes(out)
