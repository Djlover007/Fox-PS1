#!/usr/bin/env python3
# Zeichnet alle Figuren und Kacheln selbst und schreibt grafik.bin (256x256, 15 Bit, dazu gespiegelt) und daten.h
import math, struct, random
from PIL import Image, ImageDraw, ImageFilter, ImageChops
S=6
O=(244,122,30);OD=(190,82,16);C=(255,240,216);B=(46,24,12);R=(206,44,52)
class Bild:
    def __init__(s,w,h): s.w,s.h=w,h; s.i=Image.new('RGBA',(w*S,h*S)); s.d=ImageDraw.Draw(s.i)
    def l(s,p,w,c):
        p=[(x*S,y*S) for x,y in p]; s.d.line(p,fill=c,width=int(w*S),joint='curve')
        for x,y in p: r=w*S/2; s.d.ellipse((x-r,y-r,x+r,y+r),fill=c)
    def e(s,x,y,rx,ry,c,a=0):
        if a:
            t=Image.new('RGBA',s.i.size); ImageDraw.Draw(t).ellipse(((x-rx)*S,(y-ry)*S,(x+rx)*S,(y+ry)*S),fill=c); s.i.alpha_composite(t.rotate(a,center=(x*S,y*S),resample=Image.BICUBIC)); s.d=ImageDraw.Draw(s.i)
        else: s.d.ellipse(((x-rx)*S,(y-ry)*S,(x+rx)*S,(y+ry)*S),fill=c)
    def p(s,pts,c): s.d.polygon([(x*S,y*S) for x,y in pts],fill=c)
    def fertig(s,rand=(34,18,14),rot=0,mitte=None):
        i=s.i
        if rot: i=i.rotate(rot,center=(mitte[0]*S,mitte[1]*S),resample=Image.BICUBIC)
        k=i.resize((s.w,s.h),Image.LANCZOS); a=k.getchannel('A').point(lambda v:255 if v>120 else 0); k.putalpha(a)
        # weiches Licht von oben links
        hell=ImageChops.subtract(a,ImageChops.offset(a,1,2)); k=Image.composite(Image.blend(k,Image.new('RGBA',k.size,(255,255,255,255)),.22),k,hell); k.putalpha(a)
        if rand:
            g=a.filter(ImageFilter.MaxFilter(3)); o=Image.new('RGBA',k.size,rand+(0,)); o.putalpha(g); o.paste(k,(0,0),a); k=o
        return k
def fuchs(bein=(0,0),arm=(0,0),lean=0,tail=0,hoch=0,auge=1,knie=(0,0)):
    b=Bild(40,40); hx,hy=19,27-hoch
    def glied(x,y,w,l,c,kn=0,e=None):
        a=math.radians(w); x1,y1=x+math.sin(a)*l*.5,y+math.cos(a)*l*.5; a2=math.radians(w-kn); x2,y2=x1+math.sin(a2)*l*.5,y1+math.cos(a2)*l*.5
        b.l([(x,y),(x1,y1),(x2,y2)],3.4,c); b.e(x2+ (1 if e else 0),y2,2.3,1.9,e or B); return x2,y2
    # Schwanz
    t=tail; b.l([(hx-2,hy-1),(hx-7,hy+1-t),(hx-11,hy-4-t*1.5)],6.5,O); b.l([(hx-11,hy-4-t*1.5),(hx-12.5,hy-8-t*1.6)],4.2,C)
    lx=math.sin(math.radians(lean))
    sx,sy=hx+lx*9+1,hy-9
    glied(sx,sy+1,arm[1],17 if arm[1]>110 else 10,OD); glied(hx+1,hy,bein[1],12,OD,knie[1])
    b.l([(hx,hy-1),(sx,sy+1)],8.5,O); b.l([(hx+2,hy-1),(sx+2,sy+3)],4,C)
    glied(hx-1,hy,bein[0],12,O,knie[0])
    # Kopf
    kx,ky=sx+1.5,sy-6
    b.p([(kx-6,ky-2),(kx-5,ky-11),(kx,ky-5)],OD); b.p([(kx-1,ky-5),(kx+3,ky-12),(kx+6,ky-3)],O); b.p([(kx+1.3,ky-5),(kx+3,ky-9),(kx+4.4,ky-4)],B)
    b.e(kx,ky,7,6,O); b.p([(kx+3,ky-2),(kx+12,ky+2),(kx+4,ky+5.5)],O); b.p([(kx+1,ky+2),(kx+11.5,ky+2.3),(kx+3,ky+6),(kx-2,ky+5)],C); b.e(kx+11.5,ky+1.6,1.5,1.3,B)
    if auge: b.e(kx+3.4,ky-1.2,1.3,1.9,B); b.e(kx+3.8,ky-1.9,.5,.6,(255,255,255))
    else: b.l([(kx+2,ky-2.5),(kx+5,ky)],.9,B); b.l([(kx+5,ky-2.5),(kx+2,ky)],.9,B)
    # Halstuch
    b.l([(sx-4,sy+.2),(sx+4,sy+.8)],3,R); b.l([(sx-4,sy),(sx-9,sy+1+t*.6)],2.2,R)
    glied(sx-1,sy+1.5,arm[0],17 if arm[0]>110 else 10,O)
    return b.fertig()
F=[fuchs((6,-6),(12,-8)),fuchs((6,-6),(16,-12),tail=1.2,hoch=-.6)]
for i in range(6):
    a=i*math.pi/3; s=math.sin(a); c=math.cos(a)
    F.append(fuchs((s*48,-s*48),(-s*50,s*50),12,c*1.5,abs(c)*1.6,1,(max(0,-c)*70,max(0,c)*70)))
F+= [fuchs((40,-30),(150,120),6,-2.5,2,1,(60,40)),fuchs((25,-25),(130,-120),0,3,1),fuchs((18,-14),(172,186),0,-1.5,-1,1,(20,30)),fuchs((68,58),(-60,120),-22,1,-5),fuchs((14,-18),(95,-40),10,1),fuchs((40,-50),(120,-130),-14,3,0,0)]
def affe(w):
    b=Bild(32,32); H=(132,84,48);D=(96,58,32);G=(232,188,140)
    b.l([(9,26),(4,24),(3,17),(6,14)],2.2,D); b.e(16,24,7,6.5,H); b.e(17.5,25,4,4.5,G); b.l([(12,28),(10,30.5)],3.4,D); b.l([(20,28),(23,30.5)],3.4,D)
    b.e(8.5,11,3,3.2,G); b.e(23.5,11,3,3.2,G); b.e(16,11.5,7.6,7,H); b.e(17.5,13,5.4,4.8,G); b.e(15.5,10.8,1.1,1.6,B); b.e(20,10.8,1.1,1.6,B); b.l([(15.5,15.2),(19.5,15.2)],1,B)
    if w: b.l([(21,20),(27,13),(25,5)],3.4,H); b.e(25,4,3.2,3.2,(120,72,34))
    else: b.l([(21,20),(25,25)],3.4,H)
    b.l([(11,20),(7,25)],3.4,H); return b.fertig()
def schlange(f):
    b=Bild(32,18); G=(96,190,70);D=(48,120,50); p=[(2+x,14+ (1.8 if f else -1.8)*math.sin(x*.55)) for x in range(0,19)]
    b.l(p,4.6,G)
    for x,y in p[1::4]: b.e(x,y-.8,1.3,1,D)
    b.l([(20,14),(23,9),(25,6.5)],4.4,G); b.e(26,6,4,3.4,G); b.e(27,5,1.1,1.3,(255,240,90)); b.e(27.3,5,.5,1,B); b.l([(29.5,7),(31,8 if f else 7)],.8,(230,40,50)); return b.fertig()
def schwein(f):
    b=Bild(44,30); H=(112,74,60);D=(78,48,42); s=4 if f else -3
    for x,k in((12,s),(17,-s),(27,s),(31,-s)): b.l([(x,20),(x+k,27)],3.6,D)
    b.e(20,15,14.5,9,H); b.e(33,16,8,7,H)
    b.p([(8,10),(14,3),(18,7),(22,2),(26,6),(30,3),(32,10)],D); b.e(40,18.5,2.8,3.2,(214,150,130)); b.p([(27,10),(30,4),(33,10)],D); b.e(35,13.5,1.2,1.4,(255,220,80)); b.e(35.3,13.6,.7,.9,B)
    b.p([(36,21),(39,14.5),(40,21)],(250,244,226)); b.l([(6,13),(3,10)],1.6,D); return b.fertig()
def nashorn(f):
    b=Bild(84,56); H=(134,140,156);D=(96,100,118); s=8 if f else -6
    for x,k in((20,s),(30,-s),(50,s),(58,-s)): b.l([(x,36),(x+k*.5,45),(x+k,50)],9,D)
    b.e(35,28,29,17,H); b.e(58,28,14,13,H); b.e(70,32,11,8.5,H); b.p([(72,27),(82,8),(80,30)],(248,240,220)); b.p([(64,22),(69,12),(71,25)],(248,240,220)); b.p([(50,17),(51,6),(58,16)],D); b.e(66,26,1.9,2.1,(255,90,50)); b.e(66.5,26.2,1,1.2,B); b.e(78,33,1.2,1.5,D)
    b.l([(63,21.5),(69,24)],1.8,B); b.l([(30,14),(33,40)],1.4,D); b.l([(46,14),(47,40)],1.4,D); b.l([(7,25),(2,32)],2.4,D); return b.fertig()
random.seed(7)
def boden():
    i=Image.new('RGBA',(32,40)); p=i.load()
    for y in range(40):
        for x in range(32):
            n=random.randint(-7,7); c=(112+n-y,70+n-y//2,40+n//2-y//3)
            if (x*7+y*13)%61<3: c=(142,100,64)
            p[x,y]=c+(255,)
    for x in range(32):
        h=7+int(2.2*math.sin(x*math.pi/8)+1.4*math.sin(x*math.pi/4+1))
        for y in range(h): v=random.randint(-10,10); p[x,y]=((120+v,214+v,70) if y<2 else (66+v,164+v,58) if y<h-2 else (36,104+v,46))+(255,)
    return i
def ast():
    i=Image.new('RGBA',(32,16)); p=i.load()
    for x in range(32):
        for y in range(3,14):
            v=random.randint(-6,6); k=abs(y-7); c=(128-k*9+v,84-k*6+v,48-k*4)
            if (x+y*5)%17==0: c=(74,46,28)
            p[x,y]=c+(255,)
        h=4+(x*5%7<3)+(x*3%11<2)*2
        for y in range(h): v=random.randint(-8,8); p[x,y]=(98+v,(196 if y<2 else 146)+v,64,255)
    return i
def stamm():
    i=Image.new('RGBA',(24,32)); p=i.load()
    for y in range(32):
        for x in range(24):
            k=abs(x-9)/13; v=random.randint(-5,5)+(-16 if (x+int(1.5*math.sin(y*math.pi/16)))%6==0 else 0); p[x,y]=(int(150*(1-k*.6)+v),int(112*(1-k*.6)+v),int(80*(1-k*.6)+v),255)
    return i
def blatt(w,h,n,g):
    b=Bild(w,h); random.seed(n)
    for k in range(26):
        t=k/26; x=w*.5+(random.random()-.5)*w*.66; y=h*.5+(random.random()-.5)*h*.5; r=5+random.random()*4
        c=tuple(int(q*(.62+.5*t)) for q in g); b.e(x,y,r*1.7,r*.8,c,random.randint(-40,40))
    return b.fertig((16,48,30))
def farn():
    b=Bild(48,26)
    for a in(-72,-48,-24,0,24,48,72):
        r=math.radians(a); p=[(24+math.sin(r)*22*t,25-math.cos(r)*20*t+8*t*t*abs(math.sin(r))) for t in(0,.35,.7,1)]
        b.l(p[:3],2.8,(58,150,66)); b.l(p[1:],1.6,(110,204,84))
    return b.fertig((16,48,30))
def muenze(w):
    b=Bild(14,14); b.e(7,7,w,5.6,(250,186,32)); 
    if w>2: b.e(7,7,w*.62,3.6,(255,226,110))
    return b.fertig((92,54,8))
def mango():
    b=Bild(14,14); b.e(7,8,4.6,5,(250,150,40),20); b.e(5.6,6.6,1.6,2,(255,214,120)); b.l([(7,3),(8,1.6)],1.2,B); b.e(10,2.6,2.6,1.2,(90,190,70),20); return b.fertig()
def nuss(): b=Bild(14,14); b.e(7,7,4.8,4.8,(126,78,40)); b.e(8.4,6,.8,.8,B); b.e(6.4,5.4,.8,.8,B); b.e(7.6,8,.8,.8,B); return b.fertig()
def kopf(): 
    b=Bild(18,18); b.p([(2,2),(8,6),(3,11)],(255,210,70)); b.p([(16,2),(10,6),(15,11)],(255,210,70)); b.p([(2,7),(16,7),(9,16)],(255,190,40)); b.p([(5,11),(13,11),(9,16)],(255,246,200)); b.e(6.5,9,.9,1,B); b.e(11.5,9,.9,1,B); return b.fertig((110,60,6))
def herz(): b=Bild(14,14); b.e(4.6,5.2,3,3,(236,52,64)); b.e(9.4,5.2,3,3,(236,52,64)); b.p([(1.8,6.4),(12.2,6.4),(7,12.6)],(236,52,64)); return b.fertig()
def fahne(f):
    b=Bild(20,34); b.l([(5,3),(5,33)],2,(150,110,70)); c=(255,122,26) if f else (120,124,134); b.p([(6,4),(18,8),(6,14)],c); return b.fertig()
def stumpf(): b=Bild(28,22); b.p([(5,6),(23,6),(26,22),(2,22)],(118,78,48)); b.e(14,6,9,3.4,(206,160,104)); b.e(14,6,5,1.8,(160,112,68)); b.l([(9,12),(8,20)],1,B); b.l([(18,11),(19,19)],1,B); return b.fertig()
def totem():
    b=Bild(44,64); T=(150,120,92); b.p([(8,14),(36,14),(40,63),(4,63)],T); b.p([(6,16),(10,1),(20,14)],(170,136,102)); b.p([(38,16),(34,1),(24,14)],(170,136,102))
    b.p([(6,17),(38,17),(22,42)],(255,140,40)); b.p([(13,28),(31,28),(22,42)],C); b.e(15,23,2.6,3,B); b.e(29,23,2.6,3,B); b.e(22,40,2.4,2,B)
    b.p([(12,63),(12,54),(22,45),(32,54),(32,63)],(30,20,18)); b.l([(7,49),(12,49)],1.4,B); b.l([(32,49),(37,49)],1.4,B); return b.fertig()
def sonne():
    b=Bild(48,48); b.e(24,24,23,23,(255,226,150)); b.e(24,24,19,19,(255,240,190)); return b.fertig(None)
sheet=Image.new('RGBA',(256,256)); pos={}; x=y=zh=0
def setz(n,i):
    global x,y,zh
    if x+i.width>256: x=0; y+=zh; zh=0
    assert y+i.height<=256,(n,y,i.height)
    sheet.alpha_composite(i,(x,y)); pos.setdefault(n,[]).append((x,y,i.width,i.height)); x+=i.width; zh=max(zh,i.height)
for f in F: setz('FUCHS',f.crop((3,0,39,40)))   # 7 je Zeile, Fussmitte bei x=16
R2=[('BODEN',boden()),('FAHNE',fahne(0)),('FAHNE',fahne(1)),('TOTEM',totem()),('NASHORN',nashorn(0)),('SONNE',sonne()),('NASHORN',nashorn(1)),('BLATT',blatt(64,40,3,(70,170,84))),('BLATT',blatt(64,36,5,(84,184,74))),('SCHWEIN',schwein(0)),('SCHWEIN',schwein(1)),('AFFE',affe(0)),('AFFE',affe(1)),('STAMM',stamm()),('AST',ast()),('SCHLANGE',schlange(0)),('SCHLANGE',schlange(1))]
KLEIN=[('FARN',farn()),('STUMPF',stumpf()),('MUENZE',muenze(5.6)),('MUENZE',muenze(3.8)),('MUENZE',muenze(1.6)),('MUENZE',muenze(3.8)),('MANGO',mango()),('NUSS',nuss()),('HERZ',herz()),('KOPF',kopf())]
alle=R2+KLEIN; frei=y+zh; voll=[[0]*256 for _ in range(256)]; platz={}
for k in sorted(range(len(alle)),key=lambda k:-alle[k][1].height*1000-alle[k][1].width):   # groesste zuerst in die erste Luecke
    i=alle[k][1]; ok=None
    for yy in range(frei,257-i.height,2):
        for xx in range(0,257-i.width,2):
            if not any(voll[q][xx] or voll[q][xx+i.width-1] or any(voll[q][xx:xx+i.width]) for q in (yy,yy+i.height-1)) and not any(any(voll[q][xx:xx+i.width]) for q in range(yy,yy+i.height,4)): ok=(xx,yy);break
        if ok: break
    assert ok,(alle[k][0],'kein Platz')
    for q in range(ok[1],ok[1]+i.height):
        voll[q][ok[0]:ok[0]+i.width]=[1]*i.width
    sheet.alpha_composite(i,ok); platz[k]=ok+(i.width,i.height)
for k,(n,i) in enumerate(alle): pos.setdefault(n,[]).append(platz[k])
def wort(p): r,g,b,a=p; return 0 if a<128 else ((r>>3)|(g>>3)<<5|(b>>3)<<10) or 1
from PIL import ImageOps
m=ImageOps.mirror(sheet); out=b''.join(struct.pack('<H',wort(p)) for q in(sheet,m) for p in list(q.getdata()))
open('grafik.bin','wb').write(out); v=Image.new('RGB',(256,256),(70,110,140)); v.paste(sheet,(0,0),sheet); v.resize((768,768),0).save('/tmp/blatt.png')
h='// erzeugt von grafik.py\ntypedef struct{unsigned char u,v,w,h;}Spr;\n'
for n,l in pos.items(): h+='static const Spr %s[]={%s};\n'%(n,','.join('{%d,%d,%d,%d}'%t for t in l))
# Schrift 5x5
Z={'A':'01110 10001 11111 10001 10001','B':'11110 10001 11110 10001 11110','C':'01111 10000 10000 10000 01111','D':'11110 10001 10001 10001 11110','E':'11111 10000 11110 10000 11111','F':'11111 10000 11110 10000 10000','G':'01111 10000 10011 10001 01111','H':'10001 10001 11111 10001 10001','I':'01110 00100 00100 00100 01110','J':'00111 00010 00010 10010 01100','K':'10010 10100 11000 10100 10010','L':'10000 10000 10000 10000 11111','M':'10001 11011 10101 10001 10001','N':'10001 11001 10101 10011 10001','O':'01110 10001 10001 10001 01110','P':'11110 10001 11110 10000 10000','Q':'01110 10001 10101 10010 01101','R':'11110 10001 11110 10010 10001','S':'01111 10000 01110 00001 11110','T':'11111 00100 00100 00100 00100','U':'10001 10001 10001 10001 01110','V':'10001 10001 10001 01010 00100','W':'10001 10001 10101 11011 10001','X':'10001 01010 00100 01010 10001','Y':'10001 01010 00100 00100 00100','Z':'11111 00010 00100 01000 11111','0':'01110 10011 10101 11001 01110','1':'00100 01100 00100 00100 01110','2':'11110 00001 01110 10000 11111','3':'11110 00001 00110 00001 11110','4':'10010 10010 11111 00010 00010','5':'11111 10000 11110 00001 11110','6':'01110 10000 11110 10001 01110','7':'11111 00001 00010 00100 00100','8':'01110 10001 01110 10001 01110','9':'01110 10001 01111 00001 01110','!':'00100 00100 00100 00000 00100',':':'00000 00100 00000 00100 00000','/':'00001 00010 00100 01000 10000','-':'00000 00000 01110 00000 00000','.':'00000 00000 00000 00000 00100','#':'10001 01010 00100 01010 10001','[':'01010 01110 10001 11111 10001',']':'01010 00000 10001 10001 01110','*':'11111 10001 10001 10001 11111'}
h+='static const unsigned char schrift[96][5]={%s};\n'%','.join('{'+','.join(str(int(r,2)) for r in Z.get(chr(k),'0 0 0 0 0').split())+'}' for k in range(32,128))
# Klaenge: 28 Werte je Block, Filter 0
def adpcm(w,noise=False):
    o=b''
    for b in range(0,len(w),28):
        q=[max(-8,min(7,round(v*7))) for v in w[b:b+28]]; f=(4 if b==0 else 0)|(3 if b+28>=len(w) else 2); o+=bytes([1,f])+bytes((q[i]&15)|((q[i+1]&15)<<4) for i in range(0,28,2))
    return o
P=2*math.pi/28
marimba=[(math.sin(P*i)+.35*math.sin(4*P*i))/1.25 for i in range(28)]
floete=[(math.sin(P*i)+.3*math.sin(2*P*i)+.12*math.sin(3*P*i))/1.2 for i in range(28)]
random.seed(1); rausch=[random.uniform(-1,1) for _ in range(28*32)]
d=adpcm(marimba)+adpcm(floete)+adpcm(rausch); h+='static const unsigned char klang[]={%s};\n'%','.join(map(str,d))
open('daten.h','w').write(h); print('Klang',len(d))
