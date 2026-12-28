// Fox Demo – kleines, eigenes PS1-Spiel zum Ausprobieren von Fox PS1. Design by Mr.Fox
// Laufen: Steuerkreuz · Springen: Kreuz · Neu anfangen: Start
typedef unsigned int u32; typedef unsigned short u16; typedef unsigned char u8;
#define R32(a) (*(volatile u32*)(a))
#define R16(a) (*(volatile u16*)(a))
#define R8(a)  (*(volatile u8*)(a))
#define GP0 R32(0x1F801810)
#define GP1 R32(0x1F801814)
#define I_STAT R32(0x1F801070)
#define I_MASK R32(0x1F801074)

static void g0(u32 v){ while(!(GP1 & (1u<<26))); GP0=v; }
static u32 xy(int x,int y){ return ((u32)(y&0xffff)<<16)|(x&0xffff); }
#define RGB(r,g,b) ((r)|((g)<<8)|((b)<<16))
static int vis(int a,int b){ return b>=0 && a<320; }
static void rect(int x,int y,int w,int h,u32 c){ if(!vis(x,x+w))return; g0(0x60000000|c); g0(xy(x,y)); g0(xy(w,h)); }
static void tri(int x0,int y0,int x1,int y1,int x2,int y2,u32 c){ g0(0x20000000|c); g0(xy(x0,y0)); g0(xy(x1,y1)); g0(xy(x2,y2)); }
static void grad(int y0,int y1,u32 a,u32 b){ g0(0x38000000|a);g0(xy(0,y0));g0(a);g0(xy(320,y0));g0(b);g0(xy(0,y1));g0(b);g0(xy(320,y1)); }

// ---- Controller direkt ueber die serielle Schnittstelle ----
static void wait(int n){ volatile int i=n; while(i-->0); }
static u8 sio(u8 v){ int t=2000; while(!(R16(0x1F801044)&1)&&t--); R8(0x1F801040)=v; t=4000; while(!(R16(0x1F801044)&2)&&--t); return t?R8(0x1F801040):0xff; }
static u16 pad(void){
  u8 id,lo,hi;
  R16(0x1F80104A)=0x40; R16(0x1F801048)=0x0D; R16(0x1F80104E)=0x88;
  R16(0x1F80104A)=0x1003; wait(40);
  sio(0x01); wait(20); id=sio(0x42); wait(20); sio(0); wait(20); lo=sio(0); wait(20); hi=sio(0); wait(20);
  R16(0x1F80104A)=0;
  if(id==0xff||id==0) return 0;
  return (u16)~(lo|(hi<<8));
}
enum{SELECT=1,START=8,UP=16,RIGHT=32,DOWN=64,LEFT=128,CROSS=0x4000};

// ---- Ton: kurze Rechteckwelle ----
#define SPU(a) R16(0x1F801C00+(a))
static void spu_init(void){
  static const u8 smp[32]={0x04,2,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,0x77,
                           0x04,3,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99,0x99};
  int i; u8 *s=(u8*)smp;
  SPU(0x1AA)=0; wait(200); SPU(0x180)=0x3fff; SPU(0x182)=0x3fff; SPU(0x1AC)=4; SPU(0x1A6)=0x1000>>3; 
  for(i=0;i<32;i+=2) SPU(0x1A8)=(i==0? 0x0601 : i==16 ? 0x0301 : (s[i]|(s[i+1]<<8)));
  SPU(0x1AA)=0xC010; wait(2000); SPU(0x1AA)=0xC000;
}
static void beep(int v,int pitch,int rel){
  int o=v*16; SPU(o+0)=0x1400; SPU(o+2)=0x1400; SPU(o+4)=pitch; SPU(o+6)=0x1000>>3; SPU(o+14)=0x1000>>3;
  SPU(o+8)=0x00ff; SPU(o+10)=0x0000|rel; SPU(0x188)=1<<v; wait(400); SPU(0x18C)=1<<v;
}

// ---- Welt ----
typedef struct{short x,y,w;}Pl;
static const Pl pl[]={{0,200,300},{330,200,170},{80,160,60},{170,125,60},{260,95,50},{370,150,60},{470,115,60},{540,200,240},{590,150,50},{670,110,70},{810,200,250},{860,160,50},{940,120,60}};
#define NP (int)(sizeof pl/sizeof*pl)
static const short co[][2]={{105,140},{195,105},{282,75},{395,130},{495,95},{612,130},{690,90},{715,90},{882,140},{968,100}};
#define NC 10
#define WORLD 1060
static u8 got[NC];
static const u8 font[11][5]={{7,5,5,5,7},{2,6,2,2,7},{7,1,7,4,7},{7,1,3,1,7},{5,5,7,1,1},{7,4,7,1,7},{7,4,7,5,7},{7,1,2,2,2},{7,5,7,5,7},{7,5,7,1,7},{1,1,2,4,4}};
static void dig(int n,int x,int y,int s,u32 c){int i,j;for(i=0;i<5;i++)for(j=0;j<3;j++)if(font[n][i]&(4>>j))rect(x+j*s,y+i*s,s,s,c);}

static void coin(int x,int y,int f){ int w=((f>>3)&3); w=w==0?8:w==2?2:5; rect(x-w/2,y-5,w,10,RGB(255,200,40)); rect(x-w/2+(w>2),y-3,w>4?w/3:1,6,RGB(255,240,150)); }
static void fox(int x,int y,int d,int f,int air,int run){ // x,y = Mitte unten
  const u32 O=RGB(245,124,31),D=RGB(190,80,12),C=RGB(255,241,220),B=RGB(42,22,8);
  int k=run?((f>>2)&3):0, a=k==1?3:k==3?-3:0, t=air?-6:((f>>3)&1);
#define X(v) (x+(v)*d)
  tri(X(-8),y-9,X(-23),y-20+t,X(-20),y-7+t,O); tri(X(-23),y-20+t,X(-25),y-12+t,X(-20),y-7+t,C);
  rect(X(-6+a)-2,y-6,4,air?4:6,B); rect(X(5-a)-2,y-6,4,air?4:6,B);
  rect(x-9,y-15,18,10,O); rect(x-6,y-7,12,2,C);
  tri(X(1),y-27,X(3),y-34,X(7),y-27,D); tri(X(7),y-27,X(11),y-34,X(13),y-26,O);
  rect(X(7)-7,y-27,14,12,O); tri(X(13),y-24,X(13),y-15,X(20),y-17,C); rect(X(19)-1,y-19,3,3,B);
  rect(X(9)-1,y-24,2,3,B);
#undef X
}

static u32 rnd=1;
void main(void){
  int px,py,vx,vy,dir,gr,cam,n,f=0,buf=0,i,win; u16 p,old=0;
  I_MASK=0;
  GP1=0x00000000; GP1=0x08000001; GP1=0x06C60260; GP1=0x07042018; GP1=0x04000000; GP1=0x03000000;
  spu_init();
reset:
  px=40<<8; py=200<<8; vx=vy=0; dir=1; gr=1; n=0; win=0; for(i=0;i<NC;i++)got[i]=0;
  for(;;){
    p=pad();
    if((p&START)&&!(old&START)){old=p;goto reset;}
    // Bewegung
    if(p&RIGHT){vx+=48;dir=1;} else if(p&LEFT){vx-=48;dir=-1;} else vx=vx*13/16;
    if(vx>560)vx=560; if(vx<-560)vx=-560;
    if((p&CROSS)&&!(old&CROSS)&&gr){vy=-1500;gr=0;beep(0,0x900,0x07);}
    if(!(p&CROSS)&&vy<-500)vy=-500;
    old=p; vy+=70; if(vy>1400)vy=1400;
    px+=vx; if(px<(12<<8))px=12<<8; if(px>((WORLD-12)<<8))px=(WORLD-12)<<8;
    { int oy=py>>8,ny; py+=vy; ny=py>>8; gr=0;
      if(vy>=0)for(i=0;i<NP;i++){int x=px>>8; if(x+6>pl[i].x&&x-6<pl[i].x+pl[i].w&&oy<=pl[i].y&&ny>=pl[i].y){py=pl[i].y<<8;vy=0;gr=1;break;}} }
    if((py>>8)>290){px=40<<8;py=150<<8;vx=vy=0;beep(1,0x300,0x09);}
    for(i=0;i<NC;i++)if(!got[i]){int dx=(px>>8)-co[i][0],dy=(py>>8)-14-co[i][1];if(dx>-16&&dx<16&&dy>-20&&dy<20){got[i]=1;n++;beep(2,0x1200+n*0x100,0x08);if(n==NC)win=1;}}
    cam=(px>>8)-150; if(cam<0)cam=0; if(cam>WORLD-320)cam=WORLD-320;

    // Zeichnen in den versteckten Puffer
    { int oy=buf?0:240;
      g0(0xE1000400); g0(0xE3000000|(oy<<10)); g0(0xE4000000|319|((oy+239)<<10)); g0(0xE5000000|(oy<<11)); }
    grad(0,150,RGB(20,60,90),RGB(250,150,80)); grad(150,240,RGB(250,150,80),RGB(40,60,40));
    rect(230-cam/16,40,34,34,RGB(255,220,140)); rect(226-cam/16,45,42,24,RGB(255,220,140));
    for(i=0;i<9;i++){int x=i*90-cam/4-40;if(vis(x,x+140))tri(x,190,x+70,90+(i*37%40),x+140,190,RGB(50,85,75));}
    for(i=0;i<14;i++){int x=i*60-cam/2;if(vis(x-30,x+40)){rect(x,70,9,140,RGB(48,38,28));tri(x-34,100,x+4,38+(i*13%20),x+42,100,RGB(24,84,48));tri(x-28,78,x+4,20+(i*13%20),x+36,78,RGB(30,100,56));}}
    for(i=0;i<NP;i++){int x=pl[i].x-cam,h=pl[i].y>=200?40:10;
      rect(x,pl[i].y,pl[i].w,h,RGB(96,60,34)); rect(x,pl[i].y,pl[i].w,4,RGB(80,190,70)); rect(x,pl[i].y+4,pl[i].w,2,RGB(50,130,50));}
    for(i=0;i<NC;i++)if(!got[i])coin(co[i][0]-cam,co[i][1]+((f>>4)&1),f+i*5);
    fox((px>>8)-cam,py>>8,dir,f,!gr,(p&(LEFT|RIGHT))!=0);
    // Anzeige
    rect(10,10,70,18,RGB(17,17,20)); coin(20,19,0); if(n>9)dig(1,32,14,2,RGB(255,255,255)); dig(n%10,40,14,2,RGB(255,255,255)); dig(10,48,14,2,RGB(255,122,26)); dig(1,58,14,2,RGB(255,255,255)); dig(0,66,14,2,RGB(255,255,255));
    if(win)for(i=0;i<24;i++){rnd=rnd*1103515245+12345;rect((i*53+f*(1+(i&1)))%320,(i*71+f*2)%240,4,4,(rnd>>8)&0xffffff|0x404040);}
    while(!(GP1&(1u<<26)));
    I_STAT=~1u; while(!(I_STAT&1)); I_STAT=~1u;
    while(!(GP1&(1u<<28)));
    GP1=0x05000000|((buf?0:240)<<10); buf^=1; f++;
  }
}
