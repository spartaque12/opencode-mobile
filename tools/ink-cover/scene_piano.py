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
wash(1120,170,330,270,GOLD,SAGE,.34)
wash(1040,300,400,320,SEA,SKY,.30)
wash(980,700,600,150,MOSS,TEAL,.46)
wash(1200,560,260,260,TEAL,SEA,.42)
wash(760,250,150,130,SKY,SEA,.24)
wash(850,735,430,80,INK,MOSS,.45)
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
# ---------- the stool
line([(9,[(1090,585),(1062,672)]),(9,[(1190,585),(1220,672)]),(8,[(1140,590),(1142,680)])],WOOD,RUST,v=.8,k=2)
im,c=w.canvas(); g(c,.6); c.move_to(1062,560); c.curve_to(1090,542,1196,542,1222,560); c.curve_to(1228,582,1214,592,1140,594); c.curve_to(1072,592,1056,582,1062,560); c.fill()
w.lay(im,RUST,PLUM,rag=2,edge=1,k=1.9,knock=.7,blooms=.5)
# ---------- arms behind
arm([(1090,300),(1190,330),(1252,300),(1262,220),(1225,150),(1240,96),(1262,70)],52,3,-1,1.2,.5)
arm([(1120,330),(1200,400),(1255,480),(1240,570),(1196,640),(1222,672),(1246,650)],58,3,1,1.3,.5)
OFF=[-34]; canv=w.canvas
def shifted():
    im,c=canv(); c.translate(OFF[0],0); return im,c
w.canvas=shifted
# ---------- the piano: the lid, the body, the legs
def lid(c):
    c.move_to(676,398); c.curve_to(690,320,716,240,748,186); c.curve_to(800,196,900,232,962,262); c.line_to(972,398); c.close_path(); c.fill()
def body(c):
    c.move_to(662,392); c.curve_to(760,386,900,388,1000,392); c.line_to(1004,446); c.curve_to(960,470,760,476,690,464); c.curve_to(664,452,656,420,662,392); c.fill()
lift(lid,.8,None,3); lift(body,.9,None,3)
im,c=w.canvas(); g(c,.42); lid(c); w.lay(im,PLUM,RUST,rag=2.4,edge=1.1,k=1.5,knock=.7,blooms=.9,var=.7)
im,c=w.canvas(); g(c,.3); c.move_to(700,392); c.curve_to(712,330,734,262,760,214); c.curve_to(810,224,890,252,942,278); c.line_to(950,392); c.close_path(); c.fill(); w.lay(im,GOLD,WOOD,rag=4,edge=.4,k=1.1,soft=4,blooms=.6)
def strs(c):
    c.set_line_width(1.5)
    for i in range(11): c.move_to(716+i*21,392); c.line_to(760+i*17,238+i*6)
    c.stroke()
lift(strs,.55,None,.5)
line([(7,[(884,394),(846,238)])],WOOD,DEEP,v=.9)
im,c=w.canvas(); g(c,.7); body(c); w.lay(im,RUST,PLUM,rag=2,edge=1.2,k=2,knock=.7,blooms=.8,var=.6)
im,c=w.canvas(); g(c,.75)
for a,b in ((712,700),(968,980)):
    c.move_to(a-13,462); c.line_to(a+13,462); c.line_to(b+6,640); c.line_to(b-6,640); c.close_path(); c.fill(); c.arc(b,648,9,0,7); c.fill()
w.lay(im,RUST,DEEP,rag=1.6,edge=1,k=2,knock=.6,blooms=.4)
line([(5,[(842,470),(846,622)]),(5,[(858,470),(854,622)]),(9,[(832,626),(872,626)])],WOOD,DEEP)
# the keys, seen from the side of the player
def kb(c): c.move_to(946,404); c.line_to(1052,412); c.line_to(1050,434); c.line_to(946,430); c.close_path(); c.fill()
lift(kb,.95,None,1)
line([(3,[(946,404),(1052,412)]),(3.4,[(946,432),(1052,436)]),(3,[(1052,412),(1052,436)])]+[(1.8,[(958+i*12,406+i),(958+i*12,431+i*.4)]) for i in range(8)]+[(5.6,[(964+i*12,406+i),(964+i*12,419+i)]) for i in (0,1,3,4,5,7)],DEEP,INK,k=2.4,rag=.5)
# ---------- a laptop in place of the sheet music
def scr(c): c.move_to(846,262); c.line_to(978,244); c.line_to(992,346); c.line_to(860,364); c.close_path(); c.fill()
def glass(c): c.move_to(856,270); c.line_to(970,254); c.line_to(982,338); c.line_to(868,354); c.close_path(); c.fill()
lift(scr,.97,None,1.2)
im,c=w.canvas(); g(c,.75); scr(c); w.lay(im,DEEP,INK,rag=1.1,edge=.7,k=2,knock=.6,blooms=.3)
lift(glass,.86,None,.8)
im,c=w.canvas(); g(c,.75); c.move_to(860,366); c.line_to(994,348); c.line_to(1020,372); c.line_to(880,392); c.close_path(); c.fill(); w.lay(im,INK,VIO,rag=1.1,edge=.9,k=1.8,knock=.7,blooms=.4)
def row(i,a,b): 
    x0,y0=866+i*1.9,282+i*13.5; return [(x0+a,y0-a*.14),(x0+b,y0-b*.14)]
line([(5,row(0,2,34))],TEAL,BLUE,rag=.6); line([(5,row(0,42,78)),(5,row(2,14,40))],RUST,WOOD,rag=.6)
line([(5,row(1,14,66)),(5,row(3,14,84)),(5,row(4,2,26))],BLUE,VIO,rag=.6); line([(5,row(2,48,88)),(5,row(1,74,92))],MOSS,TEAL,rag=.6)
w.canvas=canv
print('piano',time.time()-t0)
# ---------- arms in front, on the keys and on the seat
arm([(1090,330),(1120,440),(1160,520),(1130,560),(1060,560),(1020,600),(1040,640),(1066,628)],60,3,-1,1.4,.6,knock=.45)
arm([(1060,320),(1060,420),(1030,480),(960,505),(900,540),(905,590),(866,610)],52,4,1,1.45,.6,knock=.5)
arm([(1040,290),(1000,220),(1010,140),(975,90),(925,84),(908,112),(930,128)],46,3,-1,1.35,.7,knock=.5)
arm([(1075,325),(1062,372),(1040,392),(1012,384),(990,392),(984,414),(996,424)],40,5,-1,1.4,.7,knock=.6)
arm([(1050,300),(1020,318),(1004,352),(972,372),(944,378),(932,398),(938,416),(950,416)],40,5,-1,1.35,.7,knock=.6)
# ---------- notes
def note(x,y,z,c1,c2,two=False,turn=.12):
    im,c=w.canvas(); c.translate(x,y); c.rotate(turn); c.scale(z,z); g(c,.6)
    for q in ((0,26) if two else (0,)):
        c.save(); c.translate(q,0); c.rotate(-.4); c.scale(1,.72); c.arc(0,0,8,0,7); c.restore(); c.fill(); c.rectangle(q+5,-38,2.8,38); c.fill()
    if two: c.move_to(5,-38); c.line_to(33.8,-38); c.line_to(33.8,-30); c.line_to(5,-30); c.fill()
    else: c.move_to(6,-38); c.curve_to(10,-26,24,-24,18,-8); c.curve_to(18,-18,12,-22,6,-24); c.fill()
    w.lay(im,c1,c2,rag=1.2,edge=1,k=1.9,blooms=.4)
note(700,140,1.1,PLUM,RUST,True,-.1); note(800,120,.95,BLUE,VIO,False,.15); note(650,250,.9,TEAL,BLUE,False,-.1); note(868,170,.85,RUST,PLUM,False,.2); note(770,60,.8,MOSS,TEAL,True,.1)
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
