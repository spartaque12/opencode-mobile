import sys,time,math,numpy as np,cairo
from PIL import Image
from wc import WC
S=float(sys.argv[1]); t0=time.time(); w=WC(S,37)
INK=(26,38,92);DEEP=(18,30,70);BLUE=(38,92,176);TEAL=(66,150,178);SEA=(120,178,172);VIO=(74,84,170);SKY=(130,184,206);WOOD=(188,98,44);RUST=(142,58,34);GOLD=(228,166,58);OCHRE=(204,142,70);SAGE=(150,184,140);MOSS=(92,138,108);PLUM=(150,96,140)
def spline(P,n=160):
    P=[np.array(p,float) for p in P]; P=[2*P[0]-P[1]]+P+[2*P[-1]-P[-2]]; o=[]
    m=len(P)-3
    for i in range(m):
        a,b,c,d=P[i:i+4]
        for t in np.linspace(0,1,n//m,endpoint=False):
            o.append(.5*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3))
    return np.array(o)
def g(c,v,a=1): c.set_source_rgba(v,v,v,a)
def arm(P,w0,w1=2,side=1,t0=1.5,t1=.5,knock=.0,c1=INK,c2=BLUE,rag=2.2,suck=True):
    q=spline(P,240); n=len(q); d=np.gradient(q,axis=0); d/=np.linalg.norm(d,axis=1)[:,None]; nn=np.stack([-d[:,1],d[:,0]],1)*side
    u=np.linspace(0,1,n); W=(w1+(w0-w1)*(1-u)**1.15)/2; tone=t1+(t0-t1)*(1-u)**1.3
    im,c=w.canvas()
    for i in range(n):  # body
        g(c,min(tone[i]/2,1)); c.arc(*q[i],W[i],0,7); c.fill()
    for i in range(n-1): # paler belly along the sucker side
        p=q[i]+nn[i]*W[i]*.42; g(c,min(tone[i]*.62/2,1)); c.arc(*p,W[i]*.52,0,7); c.fill()
    if suck:
        s=0;i=int(n*.1)
        while i<n-6:
            r=max(W[i]*.24,1.1); p=q[i]+nn[i]*W[i]*1.0
            g(c,min(tone[i]*1.15/2,1)); c.arc(*p,r*1.25,0,7); c.fill()
            step=0
            while i<n-6 and step<r*3.0: step+=np.linalg.norm(q[i+1]-q[i]); i+=1
    w.lay(im,c1,c2,rag=rag,edge=1.0,knock=knock,k=2,soft=.8)
    if suck: # inner row of cups, a darker ring
        im,c=w.canvas(); i=int(n*.1)
        while i<n*.8:
            r=W[i]*.17
            if r<1.2: break
            p=q[i]+nn[i]*W[i]*.55; g(c,.45); c.set_line_width(max(r*.45,.7)); c.arc(*p,r,0,7); c.stroke()
            step=0
            while i<n-6 and step<r*4.4: step+=np.linalg.norm(q[i+1]-q[i]); i+=1
        w.lay(im,DEEP,INK,rag=1,edge=.3,k=1.1,soft=.5,blooms=0)
# ---------- wet background
f=w.fbm(170,6,.55); x=w.xx/S; y=w.yy/S
def wash(cx,cy,rx,ry,c1,c2,t,b=.0,edge=.5):
    r=np.sqrt(((x-cx)/rx)**2+((y-cy)/ry)**2); v=1-r+.30*w.fbm(130,6,.6)
    A=np.clip((v-.12)/.05,0,1); w.lay(None,c1,c2,rag=0,edge=edge,soft=0,var=.55,k=1,blooms=.5,mask=(A,np.full_like(A,t)))
wash(1130,150,330,260,SAGE,SEA,.50)
wash(1080,300,420,330,SEA,GOLD,.24)
wash(1000,690,560,170,MOSS,TEAL,.46)
wash(1190,640,300,190,TEAL,MOSS,.50)
wash(800,110,130,100,GOLD,SAGE,.22)
wash(900,735,420,85,INK,MOSS,.45)
print('bg',time.time()-t0)
def line(L,c1=DEEP,c2=INK,v=.9,rag=.9,k=2.2,put=None,edge=.3):
    im,c=w.canvas()
    if put: put(c)
    c.set_line_cap(cairo.LINE_CAP_ROUND)
    for wd,P in L:
        g(c,v); q=spline(P,40) if len(P)>2 else np.array(P,float)
        c.set_line_width(wd); c.move_to(*q[0]); [c.line_to(*p) for p in q[1:]]; c.stroke()
    w.lay(im,c1,c2,rag=rag,edge=edge,k=k,soft=.35,blooms=0,var=.3)
def lift(draw,amount,put=None,rag=1.2):
    """takes paint back off the paper where draw() paints"""
    im,c=w.canvas()
    if put: put(c)
    g(c,1); draw(c); A,_=w.read(im); A=w.warp(A,w.fbm(24)*rag,w.fbm(24)*rag); w.D*=(1-amount*A)[...,None]
# ---------- arms behind
H=(1075,300)
arm([(1090,300),(1190,330),(1250,250),(1215,150),(1150,120),(1165,75),(1210,60)],52,3,-1,1.2,.5)
arm([(1110,320),(1200,400),(1262,470),(1245,560),(1180,600),(1120,592),(1088,566)],58,3,1,1.3,.5)
# ---------- the cello
def cel(c): c.translate(772,400); c.rotate(math.radians(-10))
def body(c):
    c.move_to(0,-112); c.curve_to(34,-114,62,-96,60,-66); c.curve_to(59,-44,40,-38,38,-14); c.curve_to(37,10,78,16,78,62)
    c.curve_to(78,112,38,126,0,126); c.curve_to(-38,126,-78,112,-78,62); c.curve_to(-78,16,-37,10,-38,-14); c.curve_to(-40,-38,-59,-44,-60,-66); c.curve_to(-62,-96,-34,-114,0,-112); c.fill()
lift(body,.85,cel,3)
im,c=w.canvas(); cel(c); g(c,.62); body(c); w.lay(im,WOOD,RUST,rag=1.8,edge=1.1,k=1.7,knock=.8,blooms=.8,var=.6)
im,c=w.canvas(); cel(c); g(c,.35); c.save(); c.scale(.72,.8); body(c); c.restore(); w.lay(im,GOLD,WOOD,rag=6,edge=.05,k=.9,soft=12,blooms=.4)
im,c=w.canvas(); cel(c); g(c,.9); c.move_to(-7,-20); c.line_to(7,-20); c.line_to(5,-252); c.line_to(-5,-252); c.close_path(); c.fill()   # neck
c.move_to(-11,66); c.line_to(11,66); c.line_to(6,112); c.line_to(-6,112); c.close_path(); c.fill()   # tailpiece
c.arc(0,-264,14,0,7); c.fill(); w.lay(im,DEEP,INK,rag=1.1,edge=.6,k=2.1,knock=.5,blooms=.2)
line([(5,[(-16,-246),(16,-240)]),(5,[(-16,-228),(16,-222)]),(4.5,[(0,126),(0,168)]),(3.4,[(-24,-6),(-31,8),(-25,24),(-31,42)]),(3.4,[(24,-6),(31,8),(25,24),(31,42)])],put=cel)
line([(7,[(-20,40),(0,35),(20,40)])],RUST,DEEP,put=cel,v=.8)
def strings(c):
    c.set_line_width(1.5)
    for q in (-4.5,-1.5,1.5,4.5): c.move_to(q*.7,-240); c.line_to(q*1.5,40); c.line_to(q,72); c.stroke()
lift(strings,.7,cel,.4)
# ---------- the trumpet
def tr(c): c.translate(985,612); c.rotate(math.radians(-7))
def bell(c):
    c.move_to(-150,-46); c.curve_to(-128,-16,-96,-9,-50,-8); c.line_to(120,-7); c.line_to(120,7); c.line_to(-50,8); c.curve_to(-96,9,-128,16,-150,46); c.curve_to(-160,20,-160,-20,-150,-46); c.fill()
def tube(c):
    c.set_line_width(12); c.move_to(70,0); c.curve_to(112,0,112,44,72,44); c.line_to(-22,44); c.curve_to(-62,44,-62,0,-24,0); c.stroke()
lift(lambda c:(bell(c),tube(c)),.85,tr,2)
im,c=w.canvas(); tr(c); g(c,.6); tube(c); w.lay(im,OCHRE,WOOD,rag=1.3,edge=1,k=1.7,knock=.6,blooms=.4)
im,c=w.canvas(); tr(c); g(c,.6); bell(c); w.lay(im,GOLD,OCHRE,rag=1.5,edge=1.2,k=1.8,knock=.7,blooms=.6)
im,c=w.canvas(); tr(c); g(c,.7)
for q in (-10,12,34): c.rectangle(q-7,-20,14,58); c.fill(); c.rectangle(q-2,-32,4,14); c.fill(); c.rectangle(q-6,-35,12,5); c.fill()
c.rectangle(120,-10,10,20); c.fill(); w.lay(im,OCHRE,RUST,rag=1,edge=.9,k=1.9,knock=.5,blooms=.3)
line([(2.6,[(-150,-44),(-157,-20),(-157,20),(-150,44)])],RUST,WOOD,put=tr,v=.6)
print('instruments',time.time()-t0)
# ---------- arms in front: the baton, the cello's neck, the bow, the trumpet
line([(4.6,[(905,112),(772,38)])],DEEP,INK,k=2.2,rag=.6); line([(10,[(905,112),(889,103)])],RUST,WOOD,k=2,rag=.8)
arm([(1040,300),(985,235),(985,160),(955,112),(912,92),(886,108),(900,130),(918,118)],48,3,-1,1.35,.7,knock=.5)
line([(4.4,[(925,398),(655,452)])],RUST,DEEP,k=2.2,rag=.6); lift(lambda c:(c.set_line_width(2.4),c.move_to(918,408),c.line_to(660,460),c.stroke()),.8,None,.4)
line([(9,[(925,398),(905,403)])],DEEP,INK,k=2,rag=.6)
arm([(1055,325),(1030,400),(990,428),(945,420),(915,398),(920,376),(940,384)],50,3,-1,1.45,.7,knock=.5)
arm([(1030,300),(975,312),(920,290),(860,240),(800,200),(752,196),(728,216),(744,236),(766,224)],44,3,1,1.4,.75,knock=.5)
arm([(1075,330),(1092,440),(1085,530),(1050,590),(1010,600),(990,574),(1004,556)],58,3,-1,1.4,.6,knock=.45)
arm([(1050,320),(1015,440),(1000,520),(935,560),(890,592),(872,640),(905,662),(928,642)],60,3,1,1.45,.6,knock=.5)
# ---------- notes
def note(x,y,z,c1,c2,two=False,turn=.12):
    im,c=w.canvas(); c.translate(x,y); c.rotate(turn); c.scale(z,z); g(c,.6)
    for q in ((0,26) if two else (0,)):
        c.save(); c.translate(q,0); c.rotate(-.4); c.scale(1,.72); c.arc(0,0,8,0,7); c.restore(); c.fill(); c.rectangle(q+5,-38,2.8,38); c.fill()
    if two: c.move_to(5,-38); c.line_to(33.8,-38); c.line_to(33.8,-30); c.line_to(5,-30); c.fill()
    else: c.move_to(6,-38); c.curve_to(10,-26,24,-24,18,-8); c.curve_to(18,-18,12,-22,6,-24); c.fill()
    w.lay(im,c1,c2,rag=1.2,edge=1,k=1.9,blooms=.4)
note(668,150,1.15,PLUM,RUST,True,-.1); note(842,196,.9,TEAL,BLUE); note(652,300,.95,BLUE,VIO,False,.2); note(720,602,.9,RUST,PLUM,False,-.15); note(838,560,.8,TEAL,MOSS,True,.1)
# ---------- head
im,c=w.canvas(); g(c,.55)
c.move_to(1010,250); c.curve_to(1006,290,985,308,968,318); c.curve_to(975,345,990,352,1004,372); c.curve_to(1020,398,1040,392,1056,404); c.curve_to(1075,412,1095,404,1108,384)
c.curve_to(1125,368,1150,366,1172,352); c.curve_to(1180,335,1165,318,1150,300); c.curve_to(1142,285,1140,270,1138,250); c.close_path(); c.fill()
A,T=w.read(im); A=np.clip((w.blur(A,9)-.3)/.4,0,1)
w.lay(None,INK,BLUE,rag=4,edge=.25,k=1.7,soft=3,knock=.6,blooms=.4,var=.6,mask=(A,np.full_like(A,.55)))
im,c=w.canvas()
g(c,.52); c.move_to(1012,300)
c.curve_to(985,250,1005,215,1022,190); c.curve_to(1010,95,1075,28,1150,40); c.curve_to(1232,55,1245,150,1190,205)
c.curve_to(1165,232,1150,250,1140,290); c.curve_to(1130,350,1040,360,1012,300); c.fill()
w.lay(im,INK,BLUE,rag=2.6,edge=1.1,k=1.25,knock=.8,blooms=.8,var=.7)
im,c=w.canvas() # shadow side and brow
g(c,.55); c.move_to(1010,295); c.curve_to(995,250,1015,215,1045,205); c.curve_to(1090,215,1120,235,1135,285); c.curve_to(1120,350,1040,350,1010,295); c.fill()
w.lay(im,DEEP,VIO,rag=9,edge=.05,k=1.1,soft=16,blooms=.2)
im,c=w.canvas()
for px,py,r in [(1130,80,9),(1165,100,6),(1105,110,5),(1185,140,8),(1140,140,5),(1090,150,7),(1155,175,5),(1075,100,4),(1120,170,3),(1195,100,4)]:
    g(c,.35); c.arc(px,py,r,0,7); c.fill()
w.lay(im,INK,VIO,rag=2,edge=.7,k=1.1,blooms=0)
# eye
im,c=w.canvas(); g(c,1); c.save(); c.translate(1052,238); c.rotate(-.15); c.scale(1,.62); c.arc(0,0,15,0,7); c.restore(); c.fill()
A,_=w.read(im); A=w.warp(A,w.fbm(12)*.7,w.fbm(12)*.7); w.D*=(1-.74*A)[...,None]
im,c=w.canvas(); g(c,1); c.save(); c.translate(1050,238); c.rotate(-.15); c.scale(1,.42); c.arc(0,0,9,0,7); c.restore(); c.fill()
c.set_line_width(3.2); c.move_to(1034,234); c.curve_to(1042,224,1062,222,1071,234); c.stroke()
w.lay(im,DEEP,DEEP,rag=.7,edge=.2,k=2.6,soft=.4,blooms=0,var=.1)
# ---------- spray
im,c=w.canvas(); r=np.random.default_rng(4)
for _ in range(170):
    a=r.random(); px=r.normal(1000,190); py=r.normal(420,230)
    if px<600: continue
    g(c,.15+.5*r.random()); c.arc(px,py,.6+3.2*r.random()**5+.5,0,7); c.fill()
w.lay(im,BLUE,INK,rag=.8,edge=.6,k=1.3,soft=.4,blooms=0)
Image.fromarray(w.out()).save(f'art_{S:g}.png'); print('done',time.time()-t0)
