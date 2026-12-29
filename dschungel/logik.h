// Spielregeln ohne Hardware, damit das Level auch am PC durchgespielt und geprueft werden kann.
#include "level.h"
enum{B_SELECT=1,B_START=8,B_UP=16,B_RIGHT=32,B_DOWN=64,B_LEFT=128,B_CROSS=0x4000,B_SQUARE=0x8000};
enum{S_JUMP=1,S_COIN=2,S_HIT=4,S_THROW=8,S_KILL=16,S_ITEM=32,S_GRAB=64,S_STEP=128,S_WIN=256,S_CHK=512};
typedef struct{int x,y,vx,vy,on;}Shot;
typedef struct{int x,dir,live,t;}Foe;
typedef struct{
  int px,py,vx,vy,dir,on,rope,ropeT,coy,f,hp,lives,inv,thr,ammo,coins,foxi,chk,chase,rx,rstop,win,dead,stun,old,snd,time;
  unsigned char got[NIT]; Foe e[NEN]; Shot s[3],c[4];
}Game;
static Game G;
// sin*256, 64 Schritte je Umlauf
static const short sn[64]={0,25,50,74,98,121,142,162,181,198,213,226,237,245,251,255,256,255,251,245,237,226,213,198,181,162,142,121,98,74,50,25,0,-25,-50,-74,-98,-121,-142,-162,-181,-198,-213,-226,-237,-245,-251,-255,-256,-255,-251,-245,-237,-226,-213,-198,-181,-162,-142,-121,-98,-74,-50,-25};
static int isin(int a){int i=(a>>8)&63,k=a&255;return (sn[i]*(256-k)+sn[(i+1)&63]*k)>>8;}
static int iabs(int a){return a<0?-a:a;}
// Liane: Winkel schwingt um etwa 38 Grad; liefert das Ende bzw. den Punkt bei r
static int vang(int i,int f){return isin(f*150+i*3000)*1730>>8;} // 64*256=voller Kreis
static void vpos(int i,int f,int r,int*x,int*y){int a=vang(i,f);*x=vine[i].x*256+isin(a)*r;*y=vine[i].y*256+isin(a+16*256)*r;}
static int segy(int i,int x){const Seg*s=&seg[i];return s->y0==s->y1?s->y0*256:s->y0*256+(x-s->x0*256)*(s->y1-s->y0)/(s->x1-s->x0);}
static int inseg(int i,int x){return x>(seg[i].x0-5)*256&&x<(seg[i].x1+5)*256;}

static void place(void){ // an den letzten Kontrollpunkt setzen
  int i; G.px=(G.chk?chk[G.chk-1]:40)*256; G.py=200*256; G.vx=G.vy=0; G.dir=1; G.on=-1; G.rope=-1; G.inv=60; G.hp=3; G.dead=0; G.chase=0; G.stun=0; G.thr=0;
  if(G.ammo<3)G.ammo=3;
  for(i=0;i<3;i++)G.s[i].on=0; for(i=0;i<4;i++)G.c[i].on=0;
  for(i=0;i<NEN;i++){G.e[i].x=en0[i].x*256;G.e[i].dir=-1;G.e[i].t=0;G.e[i].live=1;}
}
static void newgame(void){char*p=(char*)&G;int i;for(i=0;i<(int)sizeof G;i++)p[i]=0;G.lives=5;G.ammo=5;place();}
static void die(void){if(G.dead)return;G.dead=1;G.snd|=S_HIT;G.vy=-1300;G.on=-1;G.rope=-1;}
static void hurt(int fromx){if(G.inv||G.dead||G.win)return;G.hp--;G.snd|=S_HIT;if(G.hp<=0){die();return;}G.inv=90;G.rope=-1;G.on=-1;G.vy=-700;G.vx=fromx>G.px?-450:450;G.stun=16;}
static void foekill(int i){G.e[i].live=0;G.snd|=S_KILL;}

static void step(int p){
  int i,hit=p&~G.old; G.old=p; G.snd=0; G.f++;
  if(G.dead){G.dead++;G.vy+=70;G.py+=G.vy;if(G.dead>70){if(--G.lives>0)place();}return;}
  if(G.win){G.win++;p=0;hit=0;}
  G.time++; if(G.inv)G.inv--; if(G.thr)G.thr--; if(G.stun)G.stun--;
  if(G.rope>=0){
    int x,y,x2,y2; vpos(G.rope,G.f,vine[G.rope].len-8,&x,&y); vpos(G.rope,G.f-1,vine[G.rope].len-8,&x2,&y2);
    G.px=x;G.py=y+26*256; if(p&B_RIGHT)G.dir=1; if(p&B_LEFT)G.dir=-1;
    if(hit&B_CROSS){G.vx=(x-x2)+G.dir*330;if(G.vx>800)G.vx=800;if(G.vx<-800)G.vx=-800;G.vy=-1250;G.ropeT=30;G.rope=-1;G.snd|=S_JUMP;}
  }else{
    int sl=G.on>=0&&seg[G.on].t==SLD,mx=600,ox=G.px,oy=G.py;
    if(!G.stun){
      if(sl){G.vx+=34;if(p&B_LEFT)G.vx-=16;if(G.vx>900)G.vx=900;if(G.vx<200)G.vx=200;G.dir=1;}
      else if(p&B_RIGHT){if(G.vx<mx)G.vx+=G.on>=0?52:40;else G.vx-=6;G.dir=1;}
      else if(p&B_LEFT){if(G.vx>-mx)G.vx-=G.on>=0?52:40;else G.vx+=6;G.dir=-1;}
      else G.vx=G.vx*(G.on>=0?12:15)/16;
    }
    if(G.coy)G.coy--; if(G.on>=0)G.coy=6;
    if((hit&B_CROSS)&&G.coy&&!G.stun){G.vy=-1500;G.on=-1;G.coy=0;G.snd|=S_JUMP;}
    if(!(p&B_CROSS)&&G.vy<-550&&!G.stun)G.vy=-550;
    G.px+=G.vx; if(G.px<12*256){G.px=12*256;G.vx=0;} if(G.px>(WORLD-14)*256){G.px=(WORLD-14)*256;G.vx=0;}
    if(G.on>=0){ if(inseg(G.on,G.px))G.py=segy(G.on,G.px); else {G.on=-1;G.vy=0;} }
    if(G.on<0){
      G.vy+=70;if(G.vy>1500)G.vy=1500;G.py+=G.vy;
      if(G.vy>=0)for(i=0;i<NSEG;i++)if(inseg(i,G.px)&&oy<=segy(i,ox)+512&&G.py>=segy(i,G.px)){G.py=segy(i,G.px);G.on=i;G.vy=0;if(oy<G.py-300)G.snd|=S_STEP;break;}
    }
    if(G.ropeT)G.ropeT--;
    if(G.on<0&&!G.ropeT&&!G.stun)for(i=0;i<NVINE;i++)if(iabs(vine[i].x*256-G.px)<100*256){int r;for(r=vine[i].len-34;r<=vine[i].len;r+=10){int x,y;vpos(i,G.f,r,&x,&y);if(iabs(x-G.px)<13*256&&iabs(y-(G.py-22*256))<14*256){G.rope=i;G.snd|=S_GRAB;G.vx=G.vy=0;break;}}if(G.rope>=0)break;}
    if((G.py>>8)>285){die();G.dead=30;return;}
  }
  // Werfen
  if((hit&B_SQUARE)&&G.ammo&&!G.thr)for(i=0;i<3;i++)if(!G.s[i].on){G.s[i].on=1;G.s[i].x=G.px+G.dir*3000;G.s[i].y=G.py-20*256;G.s[i].vx=G.dir*1150+G.vx/3;G.s[i].vy=-260;G.ammo--;G.thr=14;G.snd|=S_THROW;break;}
  for(i=0;i<3;i++)if(G.s[i].on){Shot*s=&G.s[i];int k;s->x+=s->vx;s->y+=s->vy;s->vy+=34;if(iabs(s->x-G.px)>240*256||s->y>205*256)s->on=0;
    for(k=0;k<NEN;k++)if(G.e[k].live&&iabs(s->x-G.e[k].x)<17*256&&s->y<en0[k].y*256+512&&s->y>(en0[k].y-32)*256){s->on=0;foekill(k);break;}}
  // Gegner
  for(i=0;i<NEN;i++){
    Foe*e=&G.e[i];const En*d=&en0[i];int dx,dy,w,hgt; if(!e->live){if(e->t<60)e->t++;continue;} dx=G.px-e->x;dy=G.py-d->y*256; if(iabs(dx)>300*256)continue;
    if(d->t==MONKEY){e->dir=dx>0?1:-1;e->t++;if(e->t>=110&&iabs(dx)<170*256){int k;e->t=0;for(k=0;k<4;k++)if(!G.c[k].on){G.c[k].on=1;G.c[k].x=e->x;G.c[k].y=(d->y-26)*256;G.c[k].vy=-700;G.c[k].vx=dx/62;if(G.c[k].vx>640)G.c[k].vx=640;if(G.c[k].vx<-640)G.c[k].vx=-640;break;}}}
    else{int v=110; if(d->t==BOAR){ if(e->t>0){e->t--;v=470;}else if(iabs(dx)<120*256&&iabs(dy)<30*256&&(dx>0)==(e->dir>0))e->t=70; else v=150; }
      e->x+=e->dir*v;if(e->x<d->a*256){e->dir=1;e->t=0;}if(e->x>d->b*256){e->dir=-1;e->t=0;}}
    w=d->t==BOAR?20:15;hgt=d->t==SNAKE?14:26;
    if(!G.dead&&iabs(dx)<w*256&&dy>-hgt*256&&G.py-30*256<d->y*256){
      if(G.vy>150&&G.on<0&&G.rope<0&&dy<-(hgt-13)*256){foekill(i);G.vy=(p&B_CROSS)?-1300:-900;}else hurt(e->x);}
  }
  for(i=0;i<4;i++)if(G.c[i].on){Shot*s=&G.c[i];s->x+=s->vx;s->y+=s->vy;s->vy+=40;if(s->y>200*256){s->on=0;continue;}if(iabs(s->x-G.px)<12*256&&s->y>G.py-30*256&&s->y<G.py){s->on=0;hurt(s->x);}}
  if(G.dead)return;
  // Sammeln
  for(i=0;i<NIT;i++)if(!G.got[i]&&iabs(item[i].x*256-G.px)<17*256){int dy=G.py-14*256-item[i].y*256;if(iabs(dy)<21*256){
    if(item[i].t==HEART&&G.hp>=3)continue; if(item[i].t==FRUIT&&G.ammo>=9)continue; G.got[i]=1;
    if(item[i].t==COIN){G.coins++;G.snd|=S_COIN;}else{G.snd|=S_ITEM;if(item[i].t==FRUIT){G.ammo+=4;if(G.ammo>9)G.ammo=9;}else if(item[i].t==HEART)G.hp++;else G.foxi++;}}}
  for(i=G.chk;i<NCHK;i++)if((G.px>>8)>=chk[i]&&G.on>=0){G.chk=i+1;G.snd|=S_CHK;}
  // Nashorn
  if(!G.chase&&(G.px>>8)>CHASE&&!G.win){G.chase=1;G.rx=G.px-215*256;}
  if(G.chase){
    int v=505; if(G.rx>(EDGE-160)*256)v=250; if(G.rx<(EDGE-70)*256)G.rx+=v;
    if((G.px-G.rx)>178*256&&G.rx<(EDGE-250)*256)G.rx=G.px-178*256;
    if(iabs(G.px-G.rx)<34*256&&G.py>152*256){G.hp=0;die();return;}
    for(i=0;i<NST;i++)if(G.rx<stump[i]*256-30*256&&iabs(stump[i]*256-G.px)<14*256&&G.py>184*256&&G.vx>200&&!G.stun){G.vx=-150;G.vy=-650;G.on=-1;G.stun=14;G.snd|=S_HIT;}
  }
  if(!G.win&&(G.px>>8)>GOAL&&G.on>=0){G.win=1;G.snd|=S_WIN;G.chase=0;}
}
