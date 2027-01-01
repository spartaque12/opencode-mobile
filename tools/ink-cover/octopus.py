"""The octopus of 0.0.5 beta-4: it talks into a microphone, writes names down, conducts, and holds a sparkler.
octopus.py cover S   the release picture without the words (art_S.png, 1280x720 times S)
octopus.py frames S  pictures for the app on nothing: body, and each arm in a few positions (out/*.png)
Everything is watercolor from wc.py; the arms and the head are those of scene_orchestra.py."""
import sys,math,os,numpy as np,cairo
from PIL import Image
from wc import WC
MODE=sys.argv[1]; S=float(sys.argv[2])
INK=(26,38,92);DEEP=(18,30,70);BLUE=(38,92,176);TEAL=(66,150,178);SEA=(120,178,172);VIO=(74,84,170);SKY=(130,184,206);WOOD=(188,98,44);RUST=(142,58,34);GOLD=(228,166,58);OCHRE=(204,142,70);SAGE=(150,184,140);MOSS=(92,138,108);PLUM=(150,96,140);GREY=(70,74,88);STEEL=(138,146,160)
w=None
OX=0  # the whole octopus moves aside by this much
BOX=None  # only this part of the 1280x720 picture is painted: x, y, width, height; large frames take minutes less
class W2(WC):
    def __init__(s,S=1.0,seed=5):
        s.S=S; x,y,w,h=BOX or (0,0,1280,720); s.W=int(w*S); s.H=int(h*S); s.at=(-x+OX,-y); s.rng=np.random.default_rng(seed)
        s.fy=np.fft.fftfreq(s.H)[:,None]; s.fx=np.fft.rfftfreq(s.W)[None]; s.f2=(s.fy**2+s.fx**2).astype(np.float32)
        s.yy,s.xx=np.mgrid[0:s.H,0:s.W].astype(np.float32)
        n=s.noise(2.2)*.6+s.noise(5)*.4; s.paper=(n-n.mean())/n.std(); s.D=np.zeros((s.H,s.W,3),np.float32)
    def noise(s,r):
        k=max(r/2,1); gw,gh=max(int(s.W/s.S/k),4),max(int(s.H/s.S/k),4)
        n=np.asarray(Image.fromarray(s.rng.standard_normal((gh,gw)).astype(np.float32)).resize((s.W,s.H),Image.BICUBIC))
        n=s.blur(n,r*.7); return (n-n.mean())/max(n.std(),1e-6)
    def canvas(s):
        im,c=WC.canvas(s); c.translate(*s.at); return im,c
def g(c,v,a=1): c.set_source_rgba(v,v,v,a)
def spline(P,n=160):
    P=[np.array(p,float) for p in P]; P=[2*P[0]-P[1]]+P+[2*P[-1]-P[-2]]; o=[]; m=len(P)-3
    for i in range(m):
        a,b,c,d=P[i:i+4]
        for t in np.linspace(0,1,max(n//m,4),endpoint=False): o.append(.5*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3))
    return np.array(o)
def arm(P,w0,w1=3,side=1,t0=1.45,t1=.65,knock=.5):
    q=spline(P,200); n=len(q); d=np.gradient(q,axis=0); d/=np.linalg.norm(d,axis=1)[:,None]; nn=np.stack([-d[:,1],d[:,0]],1)*side
    u=np.linspace(0,1,n); W=(w1+(w0-w1)*(1-u)**1.15)/2; tone=t1+(t0-t1)*(1-u)**1.3
    im,c=w.canvas()
    for i in range(n): g(c,min(tone[i]/2,1)); c.arc(*q[i],W[i],0,7); c.fill()
    for i in range(n-1): p=q[i]+nn[i]*W[i]*.42; g(c,min(tone[i]*.62/2,1)); c.arc(*p,W[i]*.52,0,7); c.fill()
    i=int(n*.1)
    while i<n-6:
        r=max(W[i]*.24,1.1); p=q[i]+nn[i]*W[i]; g(c,min(tone[i]*1.15/2,1)); c.arc(*p,r*1.25,0,7); c.fill(); step=0
        while i<n-6 and step<r*3: step+=np.linalg.norm(q[i+1]-q[i]); i+=1
    w.lay(im,INK,BLUE,rag=2.2,edge=1,knock=knock,k=2,soft=.8)
    im,c=w.canvas(); i=int(n*.1)
    while i<n*.8:
        r=W[i]*.17
        if r<1.2: break
        p=q[i]+nn[i]*W[i]*.55; g(c,.45); c.set_line_width(max(r*.45,.7)); c.arc(*p,r,0,7); c.stroke(); step=0
        while i<n-6 and step<r*4.4: step+=np.linalg.norm(q[i+1]-q[i]); i+=1
    w.lay(im,DEEP,INK,rag=1,edge=.3,k=1.1,soft=.5,blooms=0)
def line(L,c1=DEEP,c2=INK,v=.9,rag=.7,k=2.2,put=None,edge=.3):
    im,c=w.canvas()
    if put: put(c)
    for wd,P in L:
        g(c,v); q=spline(P,40) if len(P)>2 else np.array(P,float); c.set_line_width(wd); c.move_to(*q[0]); [c.line_to(*p) for p in q[1:]]; c.stroke()
    w.lay(im,c1,c2,rag=rag,edge=edge,k=k,soft=.35,blooms=0,var=.3)
def lift(draw,amount,put=None,rag=1.2):
    im,c=w.canvas()
    if put: put(c)
    g(c,1); draw(c); A,_=w.read(im); A=w.warp(A,w.fbm(24)*rag,w.fbm(24)*rag); w.D*=(1-amount*A)[...,None]
def shape(draw,c1,c2,put=None,v=.6,rag=1.3,edge=1,k=1.8,knock=.7,blooms=.4):
    im,c=w.canvas()
    if put: put(c)
    g(c,v); draw(c); w.lay(im,c1,c2,rag=rag,edge=edge,k=k,knock=knock,blooms=blooms)
def put(x,y,a):
    def f(c): c.translate(x,y); c.rotate(math.radians(a))
    return f
# ---- what it holds
def mic(x,y,a):
    P=put(x,y,a)
    def head(c): c.save(); c.scale(1,1.12); c.arc(0,0,40,0,7); c.restore(); c.fill()
    def stem(c): c.move_to(-25,36); c.line_to(25,36); c.line_to(13,190); c.line_to(-13,190); c.close_path(); c.fill()
    lift(lambda c:(head(c),stem(c)),.9,P,2)
    shape(stem,DEEP,INK,P,v=.85,k=2.1); shape(head,STEEL,GREY,P,v=.62)
    line([(2,[(-36+i*12,-36+abs(i-3)*7),(-36+i*12,36-abs(i-3)*7)]) for i in range(7)]+[(2,[(-38+abs(i-3)*5,-36+i*12),(38-abs(i-3)*5,-36+i*12)]) for i in range(7)],DEEP,INK,v=.55,put=P,k=1.5)
    shape(lambda c:(c.rectangle(-29,30,58,12),c.fill()),GOLD,OCHRE,P,v=.8,k=2)
def pencil(x,y,a):
    P=put(x,y,a)
    lift(lambda c:(c.rectangle(-9,-150,18,150),c.fill()),.9,P,1)
    shape(lambda c:(c.rectangle(-9,-150,18,122),c.fill()),GOLD,OCHRE,P,v=.7)
    shape(lambda c:(c.move_to(-9,-28),c.line_to(9,-28),c.line_to(0,0),c.close_path(),c.fill()),OCHRE,(226,196,150),P,v=.4,k=1.3)
    shape(lambda c:(c.move_to(-3,-9),c.line_to(3,-9),c.line_to(0,1),c.close_path(),c.fill()),DEEP,INK,P,v=1,k=2.4,rag=.3)
    shape(lambda c:(c.rectangle(-9,-164,18,16),c.fill()),RUST,PLUM,P,v=.7)
def baton(x,y,a):
    P=put(x,y,a); line([(4.6,[(0,0),(0,-168)])],DEEP,INK,put=P,rag=.5); line([(11,[(0,18),(0,-12)])],RUST,WOOD,put=P,k=2)
def sparkler(x,y,a,seed=3,burn=1):
    P=put(x,y,a); line([(3.4,[(0,30),(0,-100)])],DEEP,GREY,put=P,rag=.4)
    r=np.random.default_rng(seed); L=[];M=[]
    for _ in range(46):
        t=r.uniform(0,2*math.pi); a0=r.uniform(8,20); a1=a0+r.uniform(10,62)*burn
        (L if r.random()<.6 else M).append((r.uniform(1.2,3),[(math.cos(t)*a0,-104+math.sin(t)*a0),(math.cos(t)*a1,-104+math.sin(t)*a1)]))
    line(L,GOLD,OCHRE,put=P,rag=1,k=1.9,v=.8); line(M,RUST,WOOD,put=P,rag=1,k=1.5,v=.7)
    im,c=w.canvas(); P(c); g(c,.8)
    for _ in range(30): t=r.uniform(0,7); q=r.uniform(30,84)*burn; c.arc(math.cos(t)*q,-104+math.sin(t)*q,r.uniform(1,3.4),0,7); c.fill()
    w.lay(im,GOLD,RUST,rag=.6,edge=.5,k=1.8,soft=.4,blooms=0)
def head():
    im,c=w.canvas(); g(c,.55)
    c.move_to(1010,250); c.curve_to(1006,290,985,308,968,318); c.curve_to(975,345,990,352,1004,372); c.curve_to(1020,398,1040,392,1056,404); c.curve_to(1075,412,1095,404,1108,384)
    c.curve_to(1125,368,1150,366,1172,352); c.curve_to(1180,335,1165,318,1150,300); c.curve_to(1142,285,1140,270,1138,250); c.close_path(); c.fill()
    A,T=w.read(im); A=np.clip((w.blur(A,9)-.3)/.4,0,1)
    w.lay(None,INK,BLUE,rag=4,edge=.25,k=1.7,soft=3,knock=.6,blooms=.4,var=.6,mask=(A,np.full_like(A,.55)))
    im,c=w.canvas(); g(c,.52); c.move_to(1012,300)
    c.curve_to(985,250,1005,215,1022,190); c.curve_to(1010,95,1075,28,1150,40); c.curve_to(1232,55,1245,150,1190,205)
    c.curve_to(1165,232,1150,250,1140,290); c.curve_to(1130,350,1040,360,1012,300); c.fill()
    w.lay(im,INK,BLUE,rag=2.6,edge=1.1,k=1.25,knock=.8,blooms=.8,var=.7)
    im,c=w.canvas(); g(c,.55); c.move_to(1010,295); c.curve_to(995,250,1015,215,1045,205); c.curve_to(1090,215,1120,235,1135,285); c.curve_to(1120,350,1040,350,1010,295); c.fill()
    w.lay(im,DEEP,VIO,rag=9,edge=.05,k=1.1,soft=16,blooms=.2)
    im,c=w.canvas()
    for px,py,r in [(1130,80,9),(1165,100,6),(1105,110,5),(1185,140,8),(1140,140,5),(1090,150,7),(1155,175,5),(1075,100,4),(1120,170,3),(1195,100,4)]: g(c,.35); c.arc(px,py,r,0,7); c.fill()
    w.lay(im,INK,VIO,rag=2,edge=.7,k=1.1,blooms=0)
    im,c=w.canvas(); g(c,1); c.save(); c.translate(1052,238); c.rotate(-.15); c.scale(1,.62); c.arc(0,0,15,0,7); c.restore(); c.fill()
    A,_=w.read(im); A=w.warp(A,w.fbm(12)*.7,w.fbm(12)*.7); w.D*=(1-.74*A)[...,None]
    im,c=w.canvas(); g(c,1); c.save(); c.translate(1050,238); c.rotate(-.15); c.scale(1,.42); c.arc(0,0,9,0,7); c.restore(); c.fill()
    c.set_line_width(3.2); c.move_to(1034,234); c.curve_to(1042,224,1062,222,1071,234); c.stroke()
    w.lay(im,DEEP,DEEP,rag=.7,edge=.2,k=2.6,soft=.4,blooms=0,var=.1)
def back():
    arm([(1090,300),(1190,345),(1262,330),(1250,410),(1180,440),(1158,420)],52,3,-1,1.2,.5,0)
    arm([(1110,320),(1190,420),(1252,500),(1235,590),(1170,630),(1112,618),(1092,592)],58,3,1,1.3,.5,0)
def front():
    arm([(1075,330),(1092,440),(1085,540),(1050,610),(1000,640),(962,628),(958,604),(978,600)],58,3,-1,1.4,.6,.45)
# ---- arms that work; t runs 0..1 and comes back to where it was
def a_mic(t):
    s=math.sin(2*math.pi*t); x,y=905+3*s,262+5*s
    mic(x,y,-20+2.5*s); arm([(1045,312),(1000,372),(958,420),(918,424),(x+18,y+118),(x+46,y+92),(x+62,y+112),(x+44,y+128)],46)
def a_pen(t):
    s=math.sin(2*math.pi*t); d=math.sin(4*math.pi*t); x,y=800+14*s,560+5*d
    pencil(x,y,28+4*s); arm([(1050,322),(1015,440),(985,520),(925,545),(x+58,y-62),(x+30,y-84),(x+48,y-112),(x+68,y-98)],56)
def a_bat(t):
    s=math.sin(2*math.pi*t); d=math.cos(4*math.pi*t); x,y=880+22*s,150+9*d
    baton(x,y,-38+16*s); arm([(1040,300),(1000,240),(1002,175),(960,128),(x+18,y-14),(x-8,y-2),(x-2,y+22),(x+18,y+12)],46)
def a_spark(t,burn=1,seed=3):
    s=math.sin(2*math.pi*t); x,y=1284+3*s,196+2*s
    sparkler(x,y,10+3*s,seed,burn); arm([(1100,305),(1200,330),(1290,318),(1318,258),(x+22,y+14),(x-10,y+10),(x-6,y+34),(x+12,y+28)],46,3,-1,1.2,.6)
def fresh(seed=37):
    global w; w=W2(S,seed)
if MODE=='cover':
    OX=-72; fresh(41); x=w.xx/S; y=w.yy/S
    def wash(cx,cy,rx,ry,c1,c2,t,edge=.5):
        r=np.sqrt(((x-cx)/rx)**2+((y-cy)/ry)**2); v=1-r+.30*w.fbm(130,6,.6); A=np.clip((v-.12)/.05,0,1); w.lay(None,c1,c2,rag=0,edge=edge,soft=0,var=.55,k=1,blooms=.5,mask=(A,np.full_like(A,t)))
    # a winter evening: cold blues, and the warm light of the sparkler
    wash(1140,190,330,270,SKY,VIO,.46); wash(1180,110,190,150,GOLD,OCHRE,.34); wash(980,690,560,150,VIO,TEAL,.44); wash(1190,620,300,180,TEAL,VIO,.46); wash(820,90,120,80,SKY,PLUM,.2); wash(880,740,420,80,INK,VIO,.45)
    a_spark(.0); back(); a_bat(.1); front(); a_pen(.2); head(); a_mic(0)
    # what was said: a trail of ink becoming lines of writing
    line([(3.4,[(640+i*2.1-7*math.sin(i*.9),574-(9+4*math.sin(i*.23))*math.cos(i*.9)) for i in range(0,78)])],DEEP,INK,k=2,v=.9,rag=.4)
    im,c=w.canvas(); r=np.random.default_rng(4)
    for _ in range(150):
        px=r.normal(990,190); py=r.normal(400,230)
        if px<610: continue
        g(c,.15+.5*r.random()); c.arc(px,py,1.1+3.2*r.random()**5,0,7); c.fill()
    w.lay(im,BLUE,INK,rag=.8,edge=.6,k=1.3,soft=.4,blooms=0)
    Image.fromarray(w.out()).save(f'art_{S:g}.png')
else:
    OX=-100; os.makedirs('out',exist_ok=True)
    def rgba(name):
        # the paint alone: how much light it takes is the alpha, the rest is its color
        T=np.exp(-w.D); a=1-T.min(2); a=np.where(a<.012,0,a); rgb=np.where(a[...,None]>0,(T-(1-a[...,None]))/np.maximum(a[...,None],1e-3),0)
        full=Image.new('RGBA',(int(1280*S),int(720*S))); full.paste(Image.fromarray((np.dstack([np.clip(rgb,0,1),a])*255+.5).astype(np.uint8),'RGBA'),(int(BOX[0]*S),int(BOX[1]*S))); full.save(f'out/{name}.png')
    only=sys.argv[3].split(',') if len(sys.argv)>3 else ['body','mic','pen','bat','spark']
    N=8; A={'body':(820,15,400,670),'mic':(734,190,260,310),'pen':(660,270,340,320),'bat':(600,0,390,350),'spark':(952,0,328,370)}
    BOX=A['body']
    if 'body' in only: fresh(); back(); front(); head(); rgba('body')
    for k,f in (('mic',a_mic),('pen',a_pen),('bat',a_bat)):
        BOX=A[k]
        if k in only:
            for i in range(N): fresh(50); f(i/N); rgba(f'{k}{i}')
    BOX=A['spark']
    if 'spark' in only:
        for i in range(N): fresh(50); a_spark(0,.75+.25*((i*5)%8)/7,seed=3+i); rgba(f'spark{i}')
