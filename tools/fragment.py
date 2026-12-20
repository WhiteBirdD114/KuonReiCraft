"""Make the Rei fragment from the local user-supplied image. No original is bundled."""
from PIL import Image,ImageDraw,ImageFilter,ImageOps
import numpy as np,sys,json
from pathlib import Path
assets=Path('src/main/resources/assets/kuonrei');items=assets/'textures/item'
im=ImageOps.exif_transpose(Image.open(sys.argv[1] if len(sys.argv)>1 else 'art/reference.jpg')).convert('RGB')
assert im.size==(845,702)
a=np.array(im,float); y,x=np.indices(a.shape[:2]);green=(a[:,:,1]-a[:,:,0]>19)&(a[:,:,1]-a[:,:,2]>24)
# Keep the pale mint fill and dark outlines, including the interior of the face.
mask=Image.fromarray(((a.min(2)<231)|green|((a[:,:,1]-a[:,:,2]>10)&(a[:,:,2]<242))).astype('uint8')*255)
mask=mask.filter(ImageFilter.MedianFilter(3)).filter(ImageFilter.MaxFilter(3))
ImageDraw.floodfill(mask,(400,270),127)
mask=mask.point(lambda p:255 if p==127 else 0)
# Enclosed white is highlights except for the negative space inside the pig tail.
ImageDraw.floodfill(mask,(0,0),128)
mask=np.array(mask);keep=(mask==255)|((mask==0)&~((x>680)&(y<180)))
alpha=Image.fromarray(keep.astype('uint8')*255).filter(ImageFilter.MinFilter(5))
# Edge colors follow dark / saturated interior pixels rather than JPEG white matte.
edge=np.asarray(alpha.filter(ImageFilter.MinFilter(5)))==0
rgb=np.array(im);rgb[edge]=np.asarray(im.filter(ImageFilter.MinFilter(5)))[edge]
cut=Image.fromarray(rgb);cut.putalpha(alpha.filter(ImageFilter.GaussianBlur(.65)));cut=cut.crop(cut.getbbox())
cut.thumbnail((122,122),Image.Resampling.LANCZOS);icon=Image.new('RGBA',(128,128));icon.alpha_composite(cut,((128-cut.width)//2,(128-cut.height)//2));icon.putalpha(icon.getchannel('A').point(lambda x:0 if x<12 else x));icon.save(items/'rei_pig_fragment.png')
meat=Image.new('RGBA',(16,16));d=ImageDraw.Draw(meat)
palette=dict(k='#452733',b='#814038',c='#ae5540',t='#de8e58',f='#ffcd8a',w='#ffecbe',g='#6da744',l='#b7dc67')
for j,line in enumerate(['................','..........kkk...','.......kkktftk..','.....kkttftcttk.','...kkttfcctbctk.','..ktftccbtccctk.','.kftccbtcctctbk.','.ktcbtcctbcttbk.','.ktctctbcctbbk..','.kbtcctttbbbk...','..kbtffwwfkk....','..kgbbbbbk......','.klggkkkk.......','..kkkgk.........','.....kk.........','................']):
 for i,h in enumerate(line):
  if h!='.':d.point((i,j),palette[h])
meat.save(items/'cooked_rei_pork.png')
for k in ['rei_pig_fragment','cooked_rei_pork']:
 (assets/f'models/item/{k}.json').write_text(json.dumps(dict(parent='minecraft:item/generated',textures=dict(layer0='kuonrei:item/'+k)),indent=2)+'\n')
proof=Image.new('RGB',(960,360),'#182831');d=ImageDraw.Draw(proof)
for i,bg in enumerate(['#1c2532','#d5e0e6','#33504e']):
 d.rounded_rectangle((i*312+15,26,i*312+321,332),16,fill=bg)
 layer=(icon if i<2 else meat).resize((288,288),Image.Resampling.LANCZOS if i<2 else Image.Resampling.NEAREST);proof.paste(layer,(i*312+24,35),layer)
proof.save('docs/fragment.png')
