import sys,time,math,numpy as np,cairo
from PIL import Image
from wc import WC
S=float(sys.argv[1]); t0=time.time(); w=WC(S,23)
INK=(26,38,92);DEEP=(18,30,70);BLUE=(38,92,176);TEAL=(66,150,178);SEA=(120,178,172);VIO=(74,84,170);SKY=(130,184,206);ROSE=(226,138,120);PEACH=(240,186,132);PLUM=(150,96,140);GOLD=(226,164,72)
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
wash(1130,150,330,260,PEACH,ROSE,.50)
wash(1080,300,420,330,PEACH,GOLD,.26)
wash(1000,690,560,170,ROSE,PLUM,.42)
wash(1190,640,300,190,PLUM,ROSE,.45)
wash(700,120,170,110,PEACH,GOLD,.26)
wash(900,730,420,90,INK,PLUM,.45)
print('bg',time.time()-t0)
# ---------- arms behind
H=(1075,300)
arm([(1090,300),(1190,330),(1250,250),(1215,150),(1150,120),(1165,75),(1210,60)],52,3,-1,1.2,.5)
arm([(1110,320),(1200,400),(1265,470),(1240,570),(1150,590),(1130,540),(1170,515)],58,3,1,1.3,.5)
arm([(1040,300),(960,250),(890,150),(805,72),(738,72),(700,112),(702,160),(742,186),(782,166),(778,140)],50,3,-1,1.2,.55)
# ---------- ship
def poly(c,P,v,a=1):
    g(c,v,a); c.move_to(*P[0]); [c.line_to(*p) for p in P[1:]]; c.close_path(); c.fill()
def sail(c,x0,x1,y0,y1,v,b=10,sk=0):
    g(c,v); c.move_to(x0,y0); c.line_to(x1,y0+sk); c.curve_to(x1+b*1.4,y0+(y1-y0)*.4,x1+b*1.4,y0+(y1-y0)*.75,x1+7,y1+sk)
    c.curve_to((x0+x1)/2+8,y1-13,(x0+x1)/2-4,y1-13,x0-7,y1); c.curve_to(x0+b*.5,y0+(y1-y0)*.7,x0+b*.5,y0+(y1-y0)*.35,x0,y0); c.fill()
R=math.radians(-9)
def held(c): c.translate(812,338); c.rotate(R)
def rr(c,x,y,a,b,r):
    c.new_sub_path(); c.arc(x+a-r,y+r,r,-math.pi/2,0); c.arc(x+a-r,y+b-r,r,0,math.pi/2); c.arc(x+r,y+b-r,r,math.pi/2,math.pi); c.arc(x+r,y+r,r,math.pi,1.5*math.pi); c.close_path()
im,c=w.canvas(); held(c); g(c,.8); rr(c,-124,-236,248,472,38); c.fill() # the phone
w.lay(im,DEEP,INK,rag=1.6,edge=.9,k=2,knock=.9,var=.4,blooms=.4)
im,c=w.canvas(); held(c); g(c,1); rr(c,-111,-223,222,446,27); c.fill() # its screen, lifted back to paper
A,_=w.read(im); A=w.warp(A,w.fbm(24)*1.3,w.fbm(24)*1.3); w.D*=(1-.95*A)[...,None]
im,c=w.canvas(); held(c); g(c,.16); rr(c,-111,-223,222,446,27); c.fill()
w.lay(im,SKY,TEAL,rag=1.3,edge=.5,k=1,blooms=.7,var=.8)
def tile(x,y,z,c1,c2,v=.5):
    im,c=w.canvas(); held(c)
    g(c,v); rr(c,x-z/2,y-z/2,z,z,z*.27); c.fill(); w.lay(im,c1,c2,rag=1.5,edge=1.0,k=1.7,knock=.8,blooms=.5,var=.5)
P=[(BLUE,TEAL),(ROSE,PEACH),(GOLD,PEACH),(TEAL,SEA),(VIO,PLUM),(SEA,TEAL),(PEACH,ROSE),(BLUE,VIO),(PLUM,ROSE),(GOLD,ROSE),(TEAL,BLUE),(ROSE,PLUM),(SEA,SKY),(VIO,BLUE)]
k=0
for r in range(5):
    for q in range(3):
        tile(-66+q*66,-160+r*68,46,*P[k%len(P)]); k+=1
im,c=w.canvas(); held(c); g(c,.8); c.set_line_width(4); c.move_to(-30,208); c.line_to(30,208); c.stroke()
w.lay(im,DEEP,INK,rag=.6,edge=.2,k=1.8,soft=.4,blooms=0)
print('ship',time.time()-t0)
# ---------- arms in front, holding the ship
arm([(1050,320),(1015,430),(1000,530),(930,592),(820,606),(720,590),(668,535),(662,478),(690,452),(712,470)],64,3,1,1.5,.6,knock=.6)
arm([(1030,300),(985,345),(940,352),(900,330),(868,318),(838,330)],46,7,1,1.45,.9,knock=.55)
arm([(1075,330),(1080,440),(1060,560),(1010,640),(930,665),(900,640),(925,615)],60,3,-1,1.4,.5,knock=.35)
arm([(1055,325),(1045,410),(1000,455),(955,500),(905,505),(885,475),(900,450),(918,462)],44,3,-1,1.4,.7,knock=.55)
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
