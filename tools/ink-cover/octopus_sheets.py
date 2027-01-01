"""out/*.png of octopus.py -> one webp a part, cut to what is painted, and the numbers for OctopusDemo.kt."""
import sys
from PIL import Image
dst=sys.argv[1]; X0=560/1280
for part,n in (('body',1),('mic',8),('pen',8),('bat',8),('spark',8)):
    F=[Image.open(f'out/{part}.png' if n==1 else f'out/{part}{i}.png') for i in range(n)]
    W,H=F[0].size; B=[f.getchannel('A').point(lambda v:255 if v>6 else 0).getbbox() for f in F]
    b=(min(q[0] for q in B),min(q[1] for q in B),max(q[2] for q in B),max(q[3] for q in B)); w,h=b[2]-b[0],b[3]-b[1]
    cols=1 if n==1 else 4; s=Image.new('RGBA',(w*cols,h*((n+cols-1)//cols)))
    for i,f in enumerate(F): s.paste(f.crop(b),(i%cols*w,i//cols*h))
    s.save(f'{dst}/octopus_{part}.webp',quality=82,method=6,alpha_quality=80)
    u=H # the square on the right is the scene, 1 is its side
    print(f'{part}: Part(R.drawable.octopus_{part}, {(b[0]-X0*W)/u:.4f}f, {b[1]/u:.4f}f, {w/u:.4f}f, {h/u:.4f}f, {n}) sheet {s.size}')
