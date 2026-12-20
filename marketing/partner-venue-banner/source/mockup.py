# Place the 90x90in banner as a freestanding backdrop on the real turf frame with a pinhole camera fitted to the stumps.
import sys, math, numpy as np
from PIL import Image, ImageFilter, ImageDraw, ImageEnhance
Image.MAX_IMAGE_PIXELS=None
turf=Image.open(sys.argv[1]).convert('RGB'); banner=Image.open(sys.argv[2]).convert('RGB'); out=sys.argv[3]
F, H, CX, HC = 4218.0, 1725.0, 1322.0, 0.994          # focal px, horizon y, principal x, camera height m
def P(X,Y,Z): return (CX+F*X/Z, H+F*(HC-Y)/Z)
D, XC, YAW, W = 16.0, -3.18, math.radians(15), 2.286   # distance, lateral, yaw, size (m)
Y0 = 0.10
hx, hz = W/2*math.cos(YAW), W/2*math.sin(YAW)
L=(XC-hx, D-hz); R=(XC+hx, D+hz)
quad=[P(L[0],Y0+W,L[1]), P(R[0],Y0+W,R[1]), P(R[0],Y0,R[1]), P(L[0],Y0,L[1])]   # TL TR BR BL

def coeffs(src, dst):   # PIL perspective: maps output(dst) -> input(src)
    A=[];B=[]
    for (x,y),(u,v) in zip(dst,src):
        A+= [[x,y,1,0,0,0,-u*x,-u*y],[0,0,0,x,y,1,-v*x,-v*y]]; B+=[u,v]
    return np.linalg.solve(np.array(A,float),np.array(B,float)).tolist()

big=turf.copy(); Wt,Ht=big.size
# --- banner face: downsample, match photo (lifted blacks, haze, sun from front-right) ---
bw=1400; b=banner.resize((bw,bw),Image.LANCZOS)
a=np.asarray(b).astype(np.float32)
yy,xx=np.mgrid[0:bw,0:bw]/bw
light=0.93+0.07*(xx*0.6+(1-yy)*0.4)                   # brighter top-right
a=a*light[...,None]
a=a*0.94+10                                            # haze / lifted blacks like the footage
a+=np.random.default_rng(1).normal(0,1.6,a.shape[:2])[...,None]   # fabric tooth
b=Image.fromarray(np.clip(a,0,255).astype(np.uint8))
# --- shadow on turf (sun from front-right → shadow falls back-left) ---
sh=Image.new('L',(Wt,Ht),0); d=ImageDraw.Draw(sh)
off=(-1.5,1.1)
gp=[P(L[0],0,L[1]),P(R[0],0,R[1]),P(R[0]+off[0],0,R[1]+off[1]),P(L[0]+off[0],0,L[1]+off[1])]
d.polygon(gp,fill=120); sh=sh.filter(ImageFilter.GaussianBlur(14))
contact=Image.new('L',(Wt,Ht),0); d2=ImageDraw.Draw(contact)
d2.line([P(L[0]-.05,0,L[1]),P(R[0]+.05,0,R[1])],fill=200,width=9); contact=contact.filter(ImageFilter.GaussianBlur(6))
shadow=np.maximum(np.asarray(sh),np.asarray(contact)).astype(np.float32)/255
base=np.asarray(big).astype(np.float32)*(1-0.62*shadow[...,None])
big=Image.fromarray(base.astype(np.uint8))
# --- stand feet + side edge (backdrop has ~5 cm depth) ---
dr=ImageDraw.Draw(big)
for fx in (0.18,0.82):
    X=L[0]+(R[0]-L[0])*fx; Z=L[1]+(R[1]-L[1])*fx
    dr.polygon([P(X-.04,0.0,Z-0.25),P(X+.04,0.0,Z-0.25),P(X+.04,0.0,Z+0.45),P(X-.04,0.0,Z+0.45)],fill=(40,44,52))
    dr.polygon([P(X-.04,0.0,Z-0.25),P(X+.04,0.0,Z-0.25),P(X+.04,Y0,Z-0.05),P(X-.04,Y0,Z-0.05)],fill=(28,30,36))
dep=0.05; nx,nz=-math.sin(YAW),math.cos(YAW)   # back direction
edge=[P(R[0],Y0+W,R[1]),P(R[0]+nx*-dep*-1,Y0+W,R[1]+nz*dep),P(R[0]+nx*-dep*-1,Y0,R[1]+nz*dep),P(R[0],Y0,R[1])]
dr.polygon(edge,fill=(10,24,50))
# --- warp face in ---
c=coeffs([(0,0),(bw,0),(bw,bw),(0,bw)],quad)
warped=b.transform((Wt,Ht),Image.PERSPECTIVE,c,Image.BICUBIC).filter(ImageFilter.GaussianBlur(0.7))
m=Image.new('L',(Wt,Ht),0); ImageDraw.Draw(m).polygon(quad,fill=255)
m=m.filter(ImageFilter.GaussianBlur(0.8))
big.paste(warped,(0,0),m)
# top-edge highlight (sun catching the frame)
ImageDraw.Draw(big).line([quad[0],quad[1]],fill=(235,240,248),width=2)
big.crop((0,900,2160,2700)).save(out+'-wide.jpg',quality=92)
x0=int(min(q[0] for q in quad))-160; y0=int(min(q[1] for q in quad))-130
big.crop((max(0,x0),y0,max(0,x0)+1100,y0+880)).resize((1650,1320),Image.LANCZOS).save(out+'-detail.jpg',quality=92)
print([tuple(round(v) for v in q) for q in quad])
