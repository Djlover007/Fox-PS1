// Fox Dschungel – ein eigenes PS1-Spiel. Design by Mr.Fox
typedef unsigned int u32; typedef unsigned short u16; typedef unsigned char u8;
#include "daten.h"
#include "logik.h"
#define R32(a) (*(volatile u32*)(a))
#define R16(a) (*(volatile u16*)(a))
#define R8(a)  (*(volatile u8*)(a))
#define GP0 R32(0x1F801810)
#define GP1 R32(0x1F801814)
#define I_STAT R32(0x1F801070)
#define SPU(a) R16(0x1F801C00+(a))
#define RGB(r,g,b) ((r)|((g)<<8)|((b)<<16))
extern const u32 grafik[];
// ---------------------------------------------------------------- Grafik
static void g0(u32 v){while(!(GP1&(1u<<26)));GP0=v;}
static u32 xy(int x,int y){return((u32)(y&0xffff)<<16)|(x&0xffff);}
static void rect(int x,int y,int w,int h,u32 c){if(x+w<=0||x>=320||w<=0)return;g0(0x60000000|c);g0(xy(x,y));g0(xy(w,h));}
static void glas(int x,int y,int w,int h,u32 c){g0(0x62000000|c);g0(xy(x,y));g0(xy(w,h));}
static void tri(int a,int b,int c,int d,int e,int f,u32 k){g0(0x20000000|k);g0(xy(a,b));g0(xy(c,d));g0(xy(e,f));}
static void quad(int a,int b,int c,int d,int e,int f,int g,int h,u32 k){g0(0x28000000|k);g0(xy(a,b));g0(xy(c,d));g0(xy(e,f));g0(xy(g,h));}
static void grad(int y0,int y1,u32 a,u32 b){g0(0x38000000|a);g0(xy(0,y0));g0(a);g0(xy(320,y0));g0(b);g0(xy(0,y1));g0(b);g0(xy(320,y1));}
static int seite;
static void tex(int n){if(n!=seite){seite=n;g0(0xE1000500|(n?9:5));}} // rechts/links gespiegelt
#define HELL 0x808080
static void teil(const Spr*s,int x,int y,int fl,u32 c,int du,int dv,int w,int h){
  if(x+w<=0||x>=320||y+h<=0||y>=240)return; tex(fl);
  g0(0x64000000|c);g0(xy(x,y));g0((fl?(256-s->u-s->w+du)&255:s->u+du)|((s->v+dv)<<8));g0(xy(w,h));}
static void spr(const Spr*s,int x,int y,int fl,u32 c){teil(s,x,y,fl,c,0,0,s->w,s->h);}
static void text(const char*t,int x,int y,int s,u32 c){
  for(;*t;t++,x+=6*s){const u8*g=schrift[(*t-32)&127];int r,b;for(r=0;r<5;r++)for(b=0;b<5;){int n=0;while(b+n<5&&(g[r]&(16>>(b+n))))n++;if(n)rect(x+b*s,y+r*s,n*s,s,c);b+=n+1;}}}
static int lang(const char*t){int n=0;while(t[n])n++;return n;}
static void mitte(const char*t,int y,int s,u32 c){int x=160-lang(t)*3*s;text(t,x+s,y+s,s,RGB(18,12,16));text(t,x,y,s,c);}
static char*zahl(char*b,int n,int st){int i;b[st]=0;for(i=st-1;i>=0;i--){b[i]='0'+n%10;n/=10;}return b;}
// ---------------------------------------------------------------- Controller
static void wait(int n){volatile int i=n;while(i-->0);}
static u8 sio(u8 v){int t=2000;while(!(R16(0x1F801044)&1)&&t--);R8(0x1F801040)=v;t=4000;while(!(R16(0x1F801044)&2)&&--t);return t?R8(0x1F801040):0xff;}
static u16 pad(void){u8 id,lo,hi;R16(0x1F80104A)=0x40;R16(0x1F801048)=0x0D;R16(0x1F80104E)=0x88;R16(0x1F80104A)=0x1003;wait(40);
  sio(1);wait(20);id=sio(0x42);wait(20);sio(0);wait(20);lo=sio(0);wait(20);hi=sio(0);wait(20);R16(0x1F80104A)=0;if(id==0xff||id==0)return 0;return(u16)~(lo|(hi<<8));}
// ---------------------------------------------------------------- Ton
enum{MARIMBA,FLOETE,RAUSCH};
static const u16 adr[3]={0x1000>>3,0x1010>>3,0x1020>>3};
static void ton_an(void){int i,k;SPU(0x1AA)=0;wait(200);SPU(0x180)=0x3fff;SPU(0x182)=0x3fff;SPU(0x18C)=0xffff;SPU(0x18E)=0xff;SPU(0x1AC)=4;SPU(0x1AA)=0xC000;
  for(i=0;i<(int)sizeof klang;i+=32){SPU(0x1A6)=(0x1000+i)>>3;for(k=0;k<32;k+=2)SPU(0x1A8)=klang[i+k]|(klang[i+k+1]<<8);SPU(0x1AA)=0xC010;wait(300);SPU(0x1AA)=0xC000;wait(60);}}
static void note(int v,int s,int pitch,int vol,int dec){int o=v*16;vol=vol*8/5;if(vol>0x3fff)vol=0x3fff;SPU(o)=vol;SPU(o+2)=vol;SPU(o+4)=pitch;SPU(o+6)=adr[s];SPU(o+8)=dec<<4;SPU(o+10)=0xC000|(dec<<8)|0x2A;SPU(0x188)=1<<v;}
static struct{int p,d,n;}fx[4];
static void effekt(int k,int s,int p,int d,int n,int vol,int dec){fx[k].p=p;fx[k].d=d;fx[k].n=n;note(8+k,s,p,vol,dec);}
static void klaenge(int m){
  if(m&S_JUMP)effekt(0,FLOETE,1100,90,12,0xB00,10); if(m&S_THROW)effekt(0,RAUSCH,2600,-120,10,0x900,8);
  if(m&S_COIN){effekt(1,MARIMBA,4100,0,0,0xE00,11);effekt(3,MARIMBA,5400,0,0,0xA00,12);} if(m&S_ITEM)effekt(1,MARIMBA,2050,130,16,0xF00,12);
  if(m&S_HIT)effekt(2,RAUSCH,1500,-60,16,0x1400,10); if(m&S_KILL)effekt(2,FLOETE,2300,-110,16,0xE00,10); if(m&S_GRAB)effekt(1,RAUSCH,3400,0,0,0x600,7);
  if(m&S_CHK)effekt(3,MARIMBA,2039,100,20,0xF00,13);}
static const u16 N[]={0,286,340,382,429,510,572,680,764,857,1019,1144,1361,1527,1715,2039,2288};
static const u8 bass[2][32]={{1,0,0,1,0,0,4,0, 1,0,0,1,0,5,4,0, 3,0,0,3,0,0,1,0, 2,0,0,2,0,3,4,0},{1,1,0,1,4,0,1,0,1,1,0,1,5,0,4,0,2,2,0,2,5,0,2,0,3,3,0,3,4,0,5,4}};
static const u8 mel[2][64]={{11,0,9,0,10,0,9,7,0,0,6,7,9,0,0,0,11,0,12,0,11,0,10,9,0,0,10,0,9,0,0,0,8,0,8,9,10,0,9,8,0,0,6,0,7,0,8,0,7,0,9,0,10,9,0,7,0,0,9,0,0,0,0,0},
 {11,0,11,12,0,11,9,0,11,0,11,12,0,14,12,0,11,0,11,12,0,11,9,0,10,0,9,7,0,9,0,0,12,0,12,13,0,12,10,0,12,0,14,13,0,12,11,0,13,0,13,14,0,13,11,0,14,14,0,15,0,16,0,0}};
static int mt,mp,mk;
static void musik(int k,int leise){int i; for(i=0;i<4;i++)if(fx[i].n){fx[i].n--;fx[i].p+=fx[i].d;if(fx[i].p>100)SPU((8+i)*16+4)=fx[i].p;}
  if(k!=mk){mk=k;mt=mp=0;} if(k<0)return; if(mt--)return; mt=k?6:8; i=mp&63;
  if(bass[k][i&31])note(0,MARIMBA,N[bass[k][i&31]],leise?0x700:0xD00,13);
  if(mel[k][i]&&(k||(mp&64)||(mp&128)))note(1+(i&1),k?FLOETE:MARIMBA,N[mel[k][i]],leise?0x400:0x800,13);
  if(!(i&3))note(3,RAUSCH,i&4?1500:420,i&4?0x380:0x700,i&4?7:8); else if(k||(i&1))note(4,RAUSCH,4000,0x1C0,6); mp++;}
// ---------------------------------------------------------------- Bild
static int t;
static void hinter(int cam){int i;
  grad(0,150,RGB(24,70,98),RGB(252,168,92));grad(150,240,RGB(252,168,92),RGB(70,96,70));
  spr(SONNE,226-cam/40,34,0,HELL);
  for(i=0;i<16;i++){int x=i*76-(cam>>3)-30,h=(i*37)%44;tri(x,206,x+72,104+h,x+150,206,i&1?RGB(86,120,112):RGB(74,106,104));}
  for(i=0;i<40;i++){int x=i*68-(cam*3>>3)-20+(i*29)%24;if(x<-60||x>330)continue;rect(x+20,70,9,140,RGB(44,70,66));spr(&BLATT[0],x-8,52+(i*31)%30,i&1,RGB(52,74,78));spr(&BLATT[1],x-4,30+(i*17)%24,i&1,RGB(46,68,76));}
  rect(0,204,320,36,RGB(30,60,52));}
static void liane(int i,int cam){int k,px=vine[i].x-cam,py=0; if(px<-120||px>440)return; rect(px-1,0,3,vine[i].y,RGB(60,120,50));py=vine[i].y;
  for(k=14;k<=vine[i].len;k+=14){int x,y;vpos(i,G.f,k,&x,&y);x=(x>>8)-cam;y>>=8;quad(px-1,py,px+2,py,x-1,y,x+2,y,(k/14)&1?RGB(76,150,58):RGB(60,124,48));if((k/14)%3==0)tri(x,y,x+7,y-3,x+5,y+3,RGB(110,190,80));px=x;py=y;}
  rect(px-2,py-2,5,5,RGB(120,84,46));}
static void welt(int cam){int i,k;
  for(i=0;i<NSEG;i++)if(seg[i].t!=GRD){int a=seg[i].x0,b=seg[i].x1,m=(a+b)/2-cam-12,y;if(seg[i].t==SLD)m=a+20-cam;if(m>-30&&m<330)for(y=seg[i].t==SLD?0:seg[i].y0;y<210;y+=32)spr(STAMM,m,y,0,RGB(92,92,100));}
  for(i=0;i<NVINE;i++)liane(i,cam);
  for(i=30;i<WORLD;i+=97){int y=200,j,ok=0;for(j=0;j<NSEG;j++)if(seg[j].t==GRD&&i>seg[j].x0+26&&i<seg[j].x1-26)ok=1;if(ok)spr(FARN,i-cam-24,y-24,i&1,(i&3)?HELL:RGB(110,140,110));}
  for(i=0;i<NCHK;i++)spr(&FAHNE[G.chk>i],chk[i]-cam-5,168,0,HELL);
  spr(TOTEM,GOAL+20-cam,138,0,HELL);
  for(i=0;i<NSEG;i++){const Seg*s=&seg[i];int x; if(s->x1<cam||s->x0>cam+320)continue;
    if(s->t==SLD)for(x=s->x0;x<s->x1;x+=8)teil(AST,x-cam,s->y0+(x+4-s->x0)*(s->y1-s->y0)/(s->x1-s->x0)-2,0,HELL,(x-s->x0)&24,0,8,16);
    else for(x=s->x0;x<s->x1;x+=32){int w=s->x1-x<32?s->x1-x:32;if(s->t==GRD)teil(BODEN,x-cam,s->y0-1,0,HELL,0,0,w,40);else teil(AST,x-cam,s->y0-2,0,HELL,0,0,w,16);}}
  // Wasser in den Schluchten
  for(i=0;i<NSEG;i++)if(seg[i].t==GRD){int j,e=seg[i].x1,n=99999;for(j=0;j<NSEG;j++)if(seg[j].t==GRD&&seg[j].x0>=e&&seg[j].x0<n)n=seg[j].x0;if(n<99999&&n>e){int x;rect(e-cam,224,n-e,16,RGB(30,110,150));for(x=e;x<n-7;x+=16)rect(x-cam+((t>>4)+x/16&3),224,8,2,RGB(150,220,230));}}
  for(i=0;i<NST;i++){int x=stump[i]-cam-14;if(!(G.chase&&G.rx>stump[i]*256))spr(STUMPF,x,180,0,HELL);}
  for(i=0;i<NIT;i++)if(!G.got[i]){int x=item[i].x-cam,y=item[i].y+(isin(t*300+i*2000)>>7);if(x<-10||x>330)continue;switch(item[i].t){case COIN:k=(t/7+i)&3;spr(&MUENZE[k],x-7,y-7,0,HELL);break;case FRUIT:spr(MANGO,x-7,y-7,0,HELL);break;case HEART:spr(HERZ,x-7,y-7,0,HELL);break;default:spr(KOPF,x-9,y-9,0,(t>>3)&1?0xA0A0A0:HELL);}}
  for(i=0;i<NEN;i++){const Foe*e=&G.e[i];const Spr*s;int x=(e->x>>8)-cam,y=en0[i].y,f=(t>>3)&1; s=en0[i].t==MONKEY?&AFFE[e->t>90]:en0[i].t==SNAKE?&SCHLANGE[f]:&SCHWEIN[e->t>0?(t>>2)&1:f];
    if(!e->live){if(e->t<50){y+=e->t*e->t/14-e->t*2;spr(s,x-s->w/2,y-s->h+1,e->dir<0,(e->t&2)?0xC0C0C0:HELL);}continue;}
    spr(s,x-s->w/2,y-s->h+1,e->dir<0,en0[i].t==BOAR&&e->t>0?RGB(170,110,110):HELL);if(en0[i].t==BOAR&&e->t>60)text("!",x-4,y-46,2,RGB(255,90,50));}
  for(i=0;i<3;i++)if(G.s[i].on)spr(MANGO,(G.s[i].x>>8)-cam-7,(G.s[i].y>>8)-7,(t>>2)&1,HELL);
  for(i=0;i<4;i++)if(G.c[i].on)spr(NUSS,(G.c[i].x>>8)-cam-7,(G.c[i].y>>8)-7,(t>>2)&1,HELL);
  if(G.chase){int x=(G.rx>>8)-cam-42,st=G.rx>=(EDGE-70)*256;spr(&NASHORN[st?0:(t>>2)&1],x,146+(st?0:(t>>2)&1),0,HELL);if(!st)for(i=0;i<5;i++)rect(x-4-i*7+(t&3),196-((t*3+i*5)&11),5,4,RGB(190,150,110));}
  // Fuchs
  if(!(G.inv&&(t&2)&&!G.dead)){int f,x=(G.px>>8)-cam,y=(G.py>>8)-38,v=iabs(G.vx);
    if(G.dead||G.stun)f=13;else if(G.rope>=0)f=10;else if(G.thr>5)f=12;else if(G.on<0)f=G.vy<0?8:9;else if(seg[G.on].t==SLD)f=11;else if(v>60)f=2+((G.px>>11)&0xffff)%6;else f=(t>>5)&1;
    if(G.win>20&&G.on>=0)f=(t>>3)&1?8:0; spr(&FUCHS[f],x-(G.dir<0?20:16),y,G.dir<0,HELL);}
  for(i=0;i<14;i++){int x=i*46-((cam*5>>2)%46)-46;spr(&BLATT[(i+(cam*5>>2)/46)&1],x,-20-(((i+(cam*5>>2)/46)*13)&7),0,RGB(58,84,66));}}
static void anzeige(void){char b[8];int i;
  glas(4,4,152,18,0);for(i=0;i<3;i++)spr(HERZ,8+i*14,6,0,i<G.hp?HELL:0x303030);spr(MUENZE,54,6,0,HELL);text(zahl(b,G.coins,2),70,9,2,RGB(255,255,255));spr(MANGO,98,6,0,HELL);text(zahl(b,G.ammo,1),113,9,2,RGB(255,255,255));teil(FUCHS,124,6,0,HELL,12,0,20,15);
  glas(140,4,16,18,0);text(zahl(b,G.lives,1),143,9,2,RGB(255,160,60));
  for(i=0;i<3;i++)spr(KOPF,258+i*19,4,0,i<G.foxi?HELL:0x282828);}
static int buf;
static void anfang(void){int oy=buf?0:240;seite=-1;g0(0xE3000000|(oy<<10));g0(0xE4000000|319|((oy+239)<<10));g0(0xE5000000|(oy<<11));tex(0);}
static void ende(void){while(!(GP1&(1u<<26)));while(!(GP1&(1u<<28)));I_STAT=~1u;while(!(I_STAT&1));I_STAT=~1u;GP1=0x05000000|((buf?0:240)<<10);buf^=1;t++;}

void main(void){
  int i,cam=0,ziel,old=0xffff,st=0,wt=0;u16 p;char b[8]; // st: 0 Titel, 1 Spiel, 2 Pause, 3 vorbei
  R32(0x1F801074)=0;GP1=0;GP1=0x08000001;GP1=0x06C60260;GP1=0x07042018;GP1=0x04000000;
  g0(0xE6000000);g0(0xA0000000);g0(xy(320,0));g0(xy(256,512>>1));for(i=0;i<32768;i++)GP0=grafik[i];
  g0(0xA0000000);g0(xy(576,0));g0(xy(256,256));for(i=0;i<32768;i++)GP0=grafik[32768+i];
  ton_an();mk=-9;GP1=0x03000000;newgame();
  for(;;){
    int hit;p=pad();hit=p&~old;old=p;
    if(st==0){G.f++;if((hit&(B_START|B_CROSS))&&wt>20){newgame();G.old=0xffff;st=1;cam=0;klaenge(S_CHK);}wt++;}
    else if(st==1){
      if((hit&B_START)&&!G.win)st=2;else{step(p);klaenge(G.snd);if(G.snd&S_WIN)musik(-1,0);
        if(G.lives<=0){st=3;wt=0;} if(G.win>90&&(hit&(B_START|B_CROSS))){st=0;wt=0;newgame();}}
    }else if(st==2){if(hit&(B_START|B_CROSS))st=1;else if(hit&B_SELECT){st=0;wt=0;newgame();}}
    else{wt++;if(wt>40&&(hit&(B_START|B_CROSS))){st=0;wt=0;newgame();}}
    musik(G.win?0:G.chase&&st?1:0,st==2);
    if(st==0){cam=(t/2)%2600;}
    else{ziel=(G.px>>8)-(G.chase?196:G.dir>0?120:180);if(ziel<0)ziel=0;if(ziel>WORLD-320)ziel=WORLD-320;i=ziel-cam;if(iabs(i)>400)cam=ziel;else if(i>7||i<-7)cam+=i/8;else cam+=(i>0)-(i<0);}
    anfang();hinter(cam);
    if(st==0){int inv=G.inv;G.inv=2;t|=0;welt(cam);G.inv=inv;
      glas(0,44,320,86,0);mitte("FOX",52,6,RGB(255,122,26));mitte("DSCHUNGEL",92,4,RGB(255,236,200));mitte("DESIGN BY MR.FOX",118,1,RGB(255,190,120));
      if(t&32)mitte("START DR]CKEN",146,2,RGB(255,255,255));glas(20,172,280,32,0);mitte("KREUZ: SPRINGEN UND LIANE LOSLASSEN",178,1,RGB(230,240,230));mitte("VIERECK: FRUCHT WERFEN",190,1,RGB(230,240,230));}
    else{welt(cam);anzeige();
      if(G.chase&&G.rx<(CHASE+260)*256&&(t&8))mitte("LAUF!",60,5,RGB(255,80,50));
      if(G.f<240&&st==1)mitte("LAUF NACH RECHTS",44,1,RGB(255,255,255));
      if(st==2){glas(0,0,320,240,0);mitte("PAUSE",80,5,RGB(255,236,200));mitte("START: WEITER",130,2,RGB(255,255,255));mitte("SELECT: ZUM TITEL",150,2,RGB(200,200,200));}
      if(st==3){glas(0,0,320,240,0);glas(0,0,320,240,0);mitte("VORBEI",84,5,RGB(255,90,60));mitte("NOCHMAL VERSUCHEN: START",136,2,RGB(255,255,255));}
      if(G.win>50){glas(30,46,260,142,0);glas(30,46,260,142,0);mitte("GESCHAFFT!",56,4,RGB(255,122,26));
        spr(MUENZE,96,90,0,HELL);text(zahl(b,G.coins,2),120,92,2,RGB(255,255,255));text("/ 40",152,92,2,RGB(180,180,180));
        for(i=0;i<3;i++)spr(KOPF,122+i*28,112,0,i<G.foxi?HELL:0x282828);
        i=G.time/60;b[0]='0'+i/600%10;b[1]='0'+i/60%10;b[2]=':';b[3]='0'+i%60/10;b[4]='0'+i%10;b[5]=0;text("ZEIT",96,140,2,RGB(180,180,180));text(b,160,140,2,RGB(255,255,255));
        if(t&32)mitte("START",164,2,RGB(255,190,120));}
    }
    ende();
  }
}
