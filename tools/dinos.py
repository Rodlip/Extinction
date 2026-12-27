"""All creatures. Units are pixels (16 = 1 block); -y is up, -z is forward."""
import os, sys, math
import numpy as np
from PIL import Image
from rig import Model, noise, ramp, hexc

def painter(skin, belly, accent, pattern, horn=('6b5a44','8a7657','a89470','c9b88f','e2d6b3'), eye='f2b81c', glow=None, feather=None, membrane=None, seed=1, crack=None, scale=1.0):
    teeth=('c9bc9a','ddd2b2','efe7cf','fbf6e6'); mouth=('5a1f26','7a2a30','97383a','b54a47'); claw=('1c1a1b','2b282a','3c383a','545054')
    def paint(f):
        p, wp, n, mat, w, h = f['p'], f['wp'], f['n'], f['mat'], f['w'], f['h']
        t = .5 + (noise(wp,2.2*scale,seed)-.5)*.55 + (noise(wp,.9,seed+7)-.5)*.35 - n[1]*.16
        edge = np.zeros((h,w))
        if w>3 and h>3: edge[0,:]=edge[-1,:]=edge[:,0]=edge[:,-1]=1
        t = t - edge*.10
        gl=None; a=np.full((h,w),255.)
        if mat=='eye':
            rgb=np.tile(hexc(eye),(h,w,1)).astype(float)
            if f['face'] in('west','east'):
                c=w//2; rgb[:,c]=hexc('120c08')
                if w>=4: rgb[:,c-1]=hexc('120c08')
                rgb[0]=rgb[0]*.55; gl=np.ones((h,w),bool)
                gl[:,c]=False; gl[0]=False
                if glow is None: gl=None
            else: rgb=ramp(skin,t*.6)
            return rgb,a,gl
        if mat=='tooth':
            # alternating triangular teeth cut out of a strip
            rgb=ramp(teeth,t)
            if f['face'] not in('top','bot'):
                k=np.arange(w)%3; a[-1,:]=np.where(k==1,255,0)
                if h>2: a[-2,:]=np.where(k==2,0,255)
            else: a[:]=0
            return rgb,a,None
        if mat=='toothup':
            rgb=ramp(teeth,t)
            if f['face'] not in('top','bot'):
                k=np.arange(w)%3; a[0,:]=np.where(k==1,255,0)
                if h>2: a[1,:]=np.where(k==2,0,255)
            else: a[:]=0
            return rgb,a,None
        if mat=='horn':
            ln=(wp[...,1]+wp[...,2])*.9; return ramp(horn,t*.8+.12*np.sin(ln)+.05),a,None
        if mat=='leather': return ramp(('3b2214','54321d','6f4527','8a5a35','a3703f'),t+.06*np.sin(p[...,2]*2.1)),a,None
        if mat.startswith('trim'):
            c=mat.split(':')[1].split(','); r=ramp(c,t)
            if w>5 and h>5: r[1,1:-1]=hexc(c[-1]); r[-2,1:-1]=hexc(c[-1]); r[1:-1,1]=hexc(c[-1]); r[1:-1,-2]=hexc(c[-1])
            return r,a,None
        if mat=='claw': return ramp(claw,t),a,None
        if mat=='mouth': return ramp(mouth,t),a,None
        if mat=='glow':
            g=ramp(glow or horn,t*.7+.3); return g,a,np.ones((h,w),bool)
        if mat=='feather':
            fr=feather or accent; s=np.sin(p[...,2]*1.6+p[...,0]*.6)*.16
            if f['face'] in('west','east') and h>4: a[-1,:]=np.where(np.arange(w)%2,255,0)
            return ramp(fr,t+s),a,None
        if mat=='membrane':
            mb=membrane or belly; vein=np.abs(((p[...,0]*.35+p[...,2]*.6)%6)-3)<.35
            rgb=ramp(mb,t); rgb[vein]*=.78
            if f['face'] in('top','bot') and h>6:
                for i in range(w):
                    cut=int(1.6+1.6*math.sin(i*.9)); a[:max(0,cut),i]=0
            return rgb,a,None
        # --- scaly skin, solid-textured in model space so pattern flows across boxes
        rgb=ramp(skin,t)
        y=wp[...,1]; z=wp[...,2]; x=wp[...,0]
        warp=(noise(wp,7*scale,seed+3)-.5)*9*scale
        if pattern=='stripes': m=(np.sin((z+warp)*.55/scale)>.25)&(n[1]<.5)
        elif pattern=='spots': m=noise(wp,3.4*scale,seed+5)>.64
        elif pattern=='patches': m=noise(wp,8*scale,seed+5)>.58
        elif pattern=='saddle': m=(n[1]<-.5)|(noise(wp,5*scale,seed+5)>.66)
        else: m=np.zeros((h,w),bool)
        if n[1]>.5: m=m&False
        rgb=np.where(m[...,None],ramp(accent,t),rgb)
        ylo=f['box']['o'][1]+f['box']['s'][1]; ph=p[...,1]
        low=(ylo-ph)/max(1,f['box']['s'][1])+(noise(wp,3,seed+9)-.5)*.35
        under=(n[1]>.5)|((low<.27)&(f['box']['s'][1]>=8)&(f['bone'] in('body','neck','tail1','tail2','tail3','jaw')))
        rgb=np.where(under[...,None],ramp(belly,t),rgb)
        sp=noise(wp*1.0,.75,seed+21)>.86; rgb=np.where(sp[...,None],rgb*.82,rgb)
        if crack:
            c=np.abs(noise(wp,5.5*scale,seed+31)-.5); k=(c<.028)&(noise(wp,13*scale,seed+33)>.36); k2=(c<.055)&(noise(wp,13*scale,seed+33)>.36)
            rgb=np.where(k2[...,None],rgb*.45,rgb); rgb=np.where(k[...,None],ramp(crack,.35+.65*noise(wp,3,seed+35)),rgb); gl=k
        return rgb,a,gl
    return paint

def theropod(name, paint, H, W, hb, Lb, Ln, neck_up, hw, hh, hl, Lt, arm, tail_n=4, extras=None, sickle=False, snout=.62):
    m=Model(name,paint); m.bone('main',None,(0,24,0))
    b=m.bone('body','main',(0,-H,0))
    b.box(-W/2,-hb*.55,-Lb*.55,W,hb,Lb*.55+hb*.45).box(-W*.44,-hb*.5,-Lb,W*.88,hb*.86,Lb*.5)
    b.box(-W*.2,-hb*.55-1,-Lb*.9,W*.4,2,Lb*1.05)
    n=m.bone('neck','body',(0,-hb*.18,-Lb+2),(-neck_up,0,0)); nw=W*.62; nh=hb*.62
    n.box(-nw/2,-nh*.5,-Ln,nw,nh,Ln+3)
    hd=m.bone('head','neck',(0,-nh*.05,-Ln+1),(neck_up,0,0)); sw=max(3,hw*.72); sl=hl*snout; bl=hl-sl
    hd.box(-hw/2,-hh*.62,-bl,hw,hh*.8,bl+2).box(-sw/2,-hh*.46,-hl,sw,hh*.62,sl+1)
    e=max(2,round(hh*.2)); hd.box(-(round(hw)+1)/2,-hh*.42,-bl*.72,round(hw)+1,e,max(3,round(e*1.4)),'eye')
    hd.box(-hw*.56,-hh*.62-1,-bl*.95,max(2,hw*.3),2,bl*.8,'horn').box(hw*.56-max(2,round(hw*.3)),-hh*.62-1,-bl*.95,max(2,hw*.3),2,bl*.8,'horn')
    th=max(1,round(hh*.16)); hd.box(-sw/2+.3,hh*.16-.2,-hl+.3,sw-.6,th,sl,'tooth')
    j=m.bone('jaw','head',(0,hh*.18,0)); jh=max(2,hh*.24)
    j.box(-sw*.46,0,-hl*.96,sw*.92,jh,hl*.96).box(-sw*.4,-.4,-hl*.9,sw*.8,1,hl*.85,'mouth').box(-sw*.44,-th+.2,-hl*.94,sw*.88,th,sl*.9,'toothup')
    tw,tt=W*.66,hb*.64; par,pz,py='body',hb*.42,-hb*.18
    for i in range(tail_n):
        L=Lt/tail_n; t=m.bone(f'tail{i+1}',par,(0,py,pz),(2 if i==0 else -1,0,0)); t.box(-tw/2,-tt/2,-1,tw,tt,L+1)
        par,pz,py=f'tail{i+1}',L-.5,0; tw*=.68; tt*=.68
    a_,b_,c_=.36*H,.36*H,.26*H; ft=max(2,H*.055); k=(H-ft)/(a_*math.cos(math.radians(28))+b_*math.cos(math.radians(32))+c_*math.cos(math.radians(12))); a_,b_,c_=a_*k,b_*k,c_*k
    for s,q in(('l',1),('r',-1)):
        tw=W*.36; l=m.bone('leg_'+s,'body',(q*W*.42,0,hb*.05),(-28,0,0)); l.box(-tw/2,-hb*.2,-W*.32,tw,a_+hb*.2,W*.64)
        sh=m.bone('shin_'+s,'leg_'+s,(0,a_,0),(60,0,0)); sh.box(-tw*.38,-2,-W*.2,tw*.76,b_+2,W*.38)
        fo=m.bone('foot_'+s,'shin_'+s,(0,b_,0),(-44,0,0)); fo.box(-tw*.3,-2,-W*.13,tw*.6,c_+2,W*.26)
        to=m.bone('toes_'+s,'foot_'+s,(0,c_,0),(12,0,0)); fl=max(4,W*.62); to.box(-tw*.55,0,-fl*.75,tw*1.1,ft,fl)
        for i in(-1,0,1): to.box(i*tw*.38-max(1,tw*.18)/2,ft*.25,-fl*.75-max(1,fl*.2),max(1,tw*.18),max(1,ft*.7),max(1,fl*.22),'claw')
        if sickle: to.box(-q*tw*.62-.5,-ft*1.6,-fl*.5,1,ft*1.6,2,'claw')
        ar=m.bone('arm_'+s,'body',(q*W*.44,hb*.12,-Lb+hb*.2),(25,0,0)); aw=max(2,arm*.3); ar.box(-aw/2,-1,-aw/2,aw,arm*.6,aw)
        fa=m.bone('hand_'+s,'arm_'+s,(0,arm*.55,0),(-75,0,0)); fa.box(-aw*.4,0,-aw*.4,aw*.8,arm*.5,aw*.8)
        for i in(0,1): fa.box(-aw*.4+i*aw*.5,arm*.5,-aw*.3,1,max(1,arm*.2),1,'claw')
    if name in TRIM: saddle(m,W,-hb*.55-1,hb)
    if extras: extras(m,dict(H=H,W=W,hb=hb,Lb=Lb,Ln=Ln,hw=hw,hh=hh,hl=hl,Lt=Lt,arm=arm,bl=bl,sl=sl))
    return m

def quad(name, paint, H, W, hb, Lf, Lr, Ln, neck_up, hw, hh, hl, Lt, lw, tail_n=3, extras=None, neck_n=1, tail_drop=8):
    m=Model(name,paint); m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-H,0))
    b.box(-W/2,-hb*.6,-Lf*.6,W,hb,Lf*.6+Lr*.7).box(-W*.43,-hb*.52,-Lf,W*.86,hb*.86,Lf*.45).box(-W*.42,-hb*.5,Lr*.6,W*.84,hb*.82,Lr*.4).box(-W*.36,-hb*.6-2,-Lf*.5,W*.72,2,Lf*.5+Lr*.6)
    par,pp='body',(0,-hb*.1,-Lf+2); nw=max(hw*.75,W*.4); nh=max(hh*.75,hb*.42)
    for i in range(neck_n):
        nm='neck' if i==0 else f'neck{i+1}'; L=Ln/neck_n; n=m.bone(nm,par,pp,(-neck_up if i==0 else -4,0,0)); n.box(-nw/2,-nh/2,-L,nw,nh,L+3); par,pp=nm,(0,0,-L+.5); nw*=.84; nh*=.84
    hd=m.bone('head',par,pp,(neck_up+4*(neck_n-1),0,0)); sn=hl*.45
    hd.box(-hw/2,-hh*.6,-hl+sn,hw,hh*.85,hl-sn+2).box(-hw*.36,-hh*.4,-hl,hw*.72,hh*.62,sn+1)
    e=max(2,round(hh*.18)); hd.box(-(round(hw)+1)/2,-hh*.36,-hl+sn+1,round(hw)+1,e,max(3,e+1),'eye')
    j=m.bone('jaw','head',(0,hh*.22,0)); j.box(-hw*.33,0,-hl*.95,hw*.66,max(2,hh*.22),hl*.95)
    tw,tt=W*.5,hb*.5; par,pz,py='body',Lr-1,-hb*.15
    for i in range(tail_n):
        L=Lt/tail_n; t=m.bone(f'tail{i+1}',par,(0,py,pz),(-tail_drop if i==0 else 3,0,0)); t.box(-tw/2,-tt/2,-1,tw,tt,L+1); par,pz,py=f'tail{i+1}',L-.5,0; tw*=.66; tt*=.66
    for nm,x,z in(('leg_fl',1,-Lf*.68),('leg_fr',-1,-Lf*.68),('leg_bl',1,Lr*.55),('leg_br',-1,Lr*.55)):
        y0=hb*.12; T=H-y0; l=m.bone(nm,'body',(x*W*.36,y0,z)); l.box(-lw/2,-hb*.12,-lw/2,lw,T*.55+hb*.12,lw)
        s=m.bone(nm.replace('leg','shin'),nm,(0,T*.52,0)); s.box(-lw*.42,0,-lw*.42,lw*.84,T*.48,lw*.84)
        for i in(-1,0,1): s.box(i*lw*.28-lw*.1,T*.48-max(1,lw*.2),-lw*.42-1,max(1,lw*.2),max(1,lw*.2),1,'claw')
    if name in TRIM: saddle(m,W,-hb*.6-2,hb)
    if extras: extras(m,dict(H=H,W=W,hb=hb,Lf=Lf,Lr=Lr,hw=hw,hh=hh,hl=hl,Lt=Lt,lw=lw))
    return m

def flyer(name, paint, H, W, hb, Lb, Ln, hw, hh, hl, wing, chord, extras=None):
    m=Model(name,paint); m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-H,0)); b.box(-W/2,-hb/2,-Lb/2,W,hb,Lb).box(-W*.35,-hb*.4,Lb*.45,W*.7,hb*.7,Lb*.25)
    n=m.bone('neck','body',(0,-hb*.1,-Lb/2+1),(-30,0,0)); n.box(-W*.25,-hb*.27,-Ln,W*.5,hb*.54,Ln+2)
    hd=m.bone('head','neck',(0,0,-Ln+1),(30,0,0)); hd.box(-hw/2,-hh*.6,-hl*.35,hw,hh,hl*.35+2).box(-hw*.28,-hh*.3,-hl,hw*.56,hh*.45,hl*.68,'horn')
    e=max(2,round(hh*.22)); hd.box(-(round(hw)+1)/2,-hh*.38,-hl*.26,round(hw)+1,e,max(3,e+1),'eye')
    j=m.bone('jaw','head',(0,hh*.2,0)); j.box(-hw*.25,0,-hl*.94,hw*.5,max(1,hh*.2),hl*.94,'horn')
    t=m.bone('tail1','body',(0,0,Lb*.68)); t.box(-W*.14,-1,0,W*.28,2,Lb*.3)
    for s,q in(('l',1),('r',-1)):
        w1,w2=wing*.45,wing*.55; g=m.bone('wing_'+s,'body',(q*W*.45,-hb*.25,-Lb*.3)); ox=0 if q>0 else -round(w1)
        bt=max(2,round(hb*.22)); g.box(ox,-bt/2,-bt/2,round(w1),bt,bt).box(ox,0,0,round(w1),1,chord,'membrane')
        o=m.bone('wingtip_'+s,'wing_'+s,(q*round(w1),0,0)); ox=0 if q>0 else -round(w2)
        o.box(ox,-bt*.4,-bt*.4,round(w2),max(1,bt*.8),max(1,bt*.8)).box(ox,0,0,round(w2),1,chord*.72,'membrane')
        for i in range(2): o.box(q*(1+i*2)-.5,-.5,-bt*.4-3,1,1,3,'claw')
        l=m.bone('leg_'+s,'body',(q*W*.28,hb*.35,Lb*.4)); lh=H-hb*.35; lw=max(2,W*.22); l.box(-lw/2,0,-lw/2,lw,lh*.5,lw)
        s2=m.bone('shin_'+s,'leg_'+s,(0,lh*.5,0)); s2.box(-lw*.35,0,-lw*.35,lw*.7,lh*.5,lw*.7).box(-lw*.6,lh*.5-1,-lw*1.3,lw*1.2,1,lw*1.6,'claw')
    if name in TRIM: saddle(m,W,-hb/2,hb,False)
    if extras: extras(m,dict(H=H,W=W,hb=hb,Lb=Lb,hw=hw,hh=hh,hl=hl,wing=wing,chord=chord))
    return m

# ---- saddles: a 'saddle' bone the game only shows when one is worn; 'hideN' bones make room for it
TRIM=dict(stegosaurus='7a4a26,93602f,ad7a3e,d2a562',triceratops='b86a10,d9861a,f0a92c,ffd866',velociraptor='2f4a52,3d626b,4f7d86,9fe0e8',dilophosaurus='1b5548,2a8468,43b88a,d6ffe6',
 brachiosaurus='4a2160,64307f,8245a0,e0b0ff',pteranodon='7a1410,a8200f,d8401a,ffc86a',tyrannosaurus='2a2f5c,3f4685,5a68b0,ffd45a')
def saddle(m,W,top,hb,flaps=True):
    tr='trim:'+TRIM[m.name]; b=m.bone('saddle','body',(0,top,0)); sw=max(6,min(W*.72,11)); sl=max(7,min(W*.5+4,14)); zl=sl+5
    b.box(-W/2-.6,-1,-zl/2,W+1.2,2,zl,tr); b.box(-sw/2,-3,-sl/2,sw,2,sl,'leather').box(-sw/2,-6,sl/2-1,sw,4,2,'leather').box(-1.5,-6,-sl/2-1,3,4,2,tr)
    if flaps:
        for q in(1,-1): x=W/2+.1 if q>0 else -W/2-1.1; b.box(x,0,-zl*.36,1,hb*.42,zl*.72,tr).box(x+q*.35,0,-1.5,1,hb*.98,3,'leather').box(x+q*.8,hb*.42,-2.5,1,3,5,'claw')
        b.box(-W/2-1,hb*.96,-1.5,W+2,1,3,'leather')
    else: b.box(-W/2-.8,0,-1.5,1,hb,3,'leather').box(W/2-.2,0,-1.5,1,hb,3,'leather').box(-W/2-.8,hb,-1.5,W+1.6,1,3,'leather')
# ---- species details -------------------------------------------------------
def spikes(m,bone,n,z0,z1,y,h,w,mat='horn',x=0,lean=-20,gap=None):
    for i in range(n):
        t=i/max(1,n-1)
        if gap and gap[0]<z0+(z1-z0)*t<gap[1]: continue
        k=.55+.45*math.sin(math.pi*(.15+.7*t)); hh=max(2,h*k)
        m.bone(f'{bone}_sp{mat}{i}_{int(x)}',bone,(x,y,z0+(z1-z0)*t),(lean,0,(x>0)*18-(x<0)*18)).box(-w/2,-hh,-w*.7,w,hh,w*1.4,mat).box(-w/4,-hh*1.45,-w*.35,w/2,hh*.5,w*.7,mat)
def x_raptor(m,d):
    hd=m.bones['head']; hd.box(-1,-d['hh']*.62-3,-3,2,3,6,'feather')
    for s,q in(('l',1),('r',-1)): m.bones['hand_'+s].box(-.5+q*.8,0,0,1,d['arm']*.5,5,'feather')
    m.bones['tail4'].box(-3.5,-.5,3,7,1,8,'feather')
def x_dilo(m,d):
    for q in(1,-1): m.bone(f'crest{q}','head',(q*d['hw']*.28,-d['hh']*.55,-d['bl']-3),(0,0,q*14)).box(-.5,-6,-3,1,7,9,'feather')
    for q,n in((1,'l'),(-1,'r')): m.bone('frill_'+n,'neck',(q*2,0,-d['Ln']+2),(0,-q*20,0)).box(0 if q>0 else -9,-8,0,9,14,1,'feather')
def x_rex(m,d): spikes(m,'body',4,-d['Lb']*.88,-d['Lb']*.42,-d['hb']*.55-1,4,2)
def x_omega(m,d):
    gap=(-40,1); top=-d['hb']*.55; W=d['W']
    spikes(m,'body',7,-d['Lb']*.95,d['hb']*.35,top,17,5,'horn',gap=gap)
    for q in(1,-1): spikes(m,'body',5,-d['Lb']*.8,d['hb']*.2,-d['hb']*.5,10,4,'glow',q*W*.34,gap=gap)
    # war saddle for the Red Giant; the game hangs him on the 'seat' bone
    tr='trim:1c1213,2c1a1a,45211c,8c2c1c'; b=m.bones['body']
    b.box(-W/2-1,top-2,-35,W+2,3,32,tr).box(-9,top-5,-31,18,3,24,'leather').box(-9,top-12,-8,18,8,3,'leather').box(-3,top-15,-36,6,14,4,'horn').box(-8,top-14,-36.5,16,4,5,'horn')
    for q in(1,-1): x=W/2 if q>0 else -W/2-2; b.box(x,top,-30,2,d['hb']*.5,22,tr).box(x+q*1.2,top+2,-21,2,d['hb']*.72,4,'claw')
    m.bone('seat','body',(0,top-5,-19))
    for i in(1,2,3): spikes(m,f'tail{i}',3,2,d['Lt']/4-3,-d['hb']*.32*.68**(i-1),10-2*i,3)
    for q in(1,-1):
        h1=m.bone(f'horn{q}','head',(q*d['hw']*.42,-d['hh']*.55,-d['bl']*.35),(-42,q*-18,q*18)); h1.box(-2.5,-13,-2.5,5,13,5,'horn')
        m.bone(f'horntip{q}',f'horn{q}',(0,-12,0),(38,0,0)).box(-1.5,-10,-1.5,3,10,3,'glow')
    m.bones['head'].box(-2,-d['hh']*.46-5,-d['hl']*.92,4,6,5,'horn')
def x_brood(m,d):
    for i in range(6): m.bone(f'crown{i}','head',((i-2.5)*2.4,-d['hh']*.6,-1),(-35-abs(i-2.5)*4,0,(i-2.5)*13)).box(-1,-13,-.5,2,13,1,'feather')
    for s,q in(('l',1),('r',-1)): m.bones['hand_'+s].box(-.5+q*1.4,-3,0,1,d['arm']*.62,10,'feather'); m.bones['arm_'+s].box(-.5+q*1.4,0,1,1,d['arm']*.5,8,'feather')
    m.bones['tail4'].box(-8,-.5,4,16,1,16,'feather'); m.bones['tail3'].box(-6,-.5,2,12,1,12,'feather'); spikes(m,'body',5,-d['Lb']*.9,d['hb']*.2,-d['hb']*.55,7,2,'feather')
def x_trike(m,d):
    fr=m.bone('frill','head',(0,-d['hh']*.3,1),(-28,0,0)); w=d['hw']*2.1; fr.box(-w/2,-d['hh']*1.35,-1,w,d['hh']*1.6,3)
    for i in range(7): t=(i-3)/3; fr.box(t*w*.44-1.5,-d['hh']*1.35-2+abs(t)*2,-.5,3,3,2,'horn')
    for q in(1,-1): m.bone(f'browhorn{q}','head',(q*d['hw']*.3,-d['hh']*.55,-d['hl']*.35),(48,q*-6,0)).box(-2,-9,-2,4,9,4,'horn').box(-1,-17,-1,2,9,2,'horn')
    m.bone('nosehorn','head',(0,-d['hh']*.38,-d['hl']*.85),(25,0,0)).box(-1.5,-5,-1.5,3,5,3,'horn'); m.bones['head'].box(-d['hw']*.22,-d['hh']*.1,-d['hl']-2,d['hw']*.44,d['hh']*.45,3,'horn')
def x_stego(m,d):
    for i in range(9):
        t=i/8; k=math.sin(math.pi*(.12+.76*t)); h=5+13*k; w=4+8*k; z=-d['Lf']*.85+(d['Lf']+d['Lr'])*.92*t; x=(1.8 if i%2 else -1.8)
        m.bone(f"{'hide' if abs(z)<13 else 'plate'}{i}",'body',(x,-d['hb']*.6-1+(1-k)*3,z),(-8,0,x*5)).box(-.5,-h*.7,-w/2,1,h*.75,w,'feather').box(-.5,-h,-w*.28,1,h*.32,w*.56,'feather')
    for z in(2,7):
        for q in(1,-1): m.bone(f'thag{z}{q}','tail3',(q*1.5,-1,d['Lt']/3-9+z),(-25,0,q*58)).box(-1,-10,-1,2,10,2,'horn')
def x_stone(m,d):
    for r in range(5):
        for c in range(4): x=(c-1.5)*d['W']*.25; z=-d['Lf']*.8+r*(d['Lf']+d['Lr'])*.19; m.bones['body'].box(x-3.5,-d['hb']*.6-5+abs(c-1.5)*1.2,z,7,6,8,'horn')
    for r in range(5):
        for q in(1,-1): z=-d['Lf']*.75+r*(d['Lf']+d['Lr'])*.2; m.bone(f'side{r}{q}','body',(q*d['W']*.48,-d['hb']*.1,z),(0,0,q*98)).box(-2.5,-11,-3,5,11,6,'horn').box(-1.5,-17,-1.5,3,7,3,'glow')
    cl=m.bone('club','tail3',(0,0,d['Lt']/3-1)); cl.box(-12,-7,0,24,13,17,'horn').box(-7,-9,3,14,17,11,'glow').box(-16,-4,3,5,8,10,'horn').box(11,-4,3,5,8,10,'horn')
    for q in(1,-1): m.bone(f'hh{q}','head',(q*d['hw']*.42,-d['hh']*.45,0),(-30,0,q*50)).box(-2,-9,-2,4,9,4,'horn')
    m.bones['head'].box(-d['hw']*.4,-d['hh']*.6-3,-d['hl']*.5,d['hw']*.8,4,d['hl']*.5,'horn')
def x_brachio(m,d): m.bones['head'].box(-d['hw']*.22,-d['hh']*.6-4,-d['hl']*.45,d['hw']*.44,5,d['hl']*.4)
def x_ptera(m,d): m.bone('crest','head',(0,-d['hh']*.5,0),(-22,0,0)).box(-.5,-3,-1,1,4,14,'feather')
def x_sky(m,d):
    m.bone('crest','head',(0,-d['hh']*.55,-2),(-28,0,0)).box(-1,-10,-3,2,12,24,'feather').box(-.5,-14,6,1,6,20,'glow')
    for s,q in(('l',1),('r',-1)): m.bones['wingtip_'+s].box(q*d['wing']*.55*.98-(3 if q>0 else 0),-1.5,-2,3,3,6,'glow')
    spikes(m,'body',6,-d['Lb']*.42,d['Lb']*.5,-d['hb']*.5,9,2,'glow'); m.bones['tail1'].box(-7,-.5,6,14,1,14,'membrane')

G=lambda *a:a
CREATURES=[
 theropod('velociraptor',painter(G('5d4a2c','70592f','846a37','9a7e43'),G('b9a479','cbb88d','dbcba3'),G('33261a','40301f','4e3b26'),'stripes',eye='ffc414',feather=G('2f4a52','3d626b','4f7d86','6a9aa0'),seed=3),18,8,8,13,8,42,6,6,12,26,8,extras=x_raptor,sickle=True),
 theropod('dilophosaurus',painter(G('35543a','416846','507d52','639462'),G('a8b07c','bcc48e','ced5a4'),G('23382b','2b4634','36553f'),'spots',eye='ff7a1a',feather=G('a3301f','c8441f','e0651f','f0912c'),seed=5),26,10,11,17,11,45,8,8,16,34,9,extras=x_dilo),
 theropod('tyrannosaurus',painter(G('4b3a2a','5a4732','6b553b','7e6647'),G('a08a66','b29c76','c3ae88'),G('2f241b','3a2d21','463728'),'stripes',eye='ff9d1e',seed=8,scale=1.6),46,22,24,32,16,34,18,19,32,62,10,extras=x_rex),
 quad('triceratops',painter(G('5b6350','6b745c','7d866a','90987b'),G('a9a585','bab696','cbc7a9'),G('4a3d33','59493c','695746'),'patches',eye='e8b64a',seed=11,scale=1.4),26,24,24,24,20,8,4,14,14,18,26,9,extras=x_trike),
 quad('stegosaurus',painter(G('4d5a2f','5d6c38','6f7f43','839352'),G('a8a572','bab784','cbc998'),G('37431f','425027','4f5e30'),'saddle',eye='d9a53a',feather=G('a4461f','c25f24','d97d30','eba048'),seed=13,scale=1.3),24,20,24,22,22,12,6,8,8,13,34,8,extras=x_stego),
 quad('brachiosaurus',painter(G('4f5f6e','5d6f80','6d8092','8093a4'),G('a7b0ad','b8c1bc','c9d1cb'),G('3f4c59','4a5967','566776'),'patches',eye='c9a04a',seed=17,scale=2.4),66,38,40,40,36,80,58,15,14,22,84,15,tail_n=4,extras=x_brachio,neck_n=3,tail_drop=14),
 flyer('pteranodon',painter(G('7a4a33','8d5a3d','a26c4a','b8815a'),G('d3b48c','e0c69f','ead5b3'),G('5a3425','6a3f2c','7b4a34'),'spots',eye='ffd23e',feather=G('b8322a','d44a30','ea6d3a'),membrane=G('9c6a4c','ae7b59','c08d69'),seed=19),14,9,8,16,9,6,7,20,46,15,extras=x_ptera),
 theropod('broodmother',painter(G('4a1518','5e1b1c','752321','8c2e28'),G('b98a62','caa077','d9b58c'),G('170e10','211316','2d191c'),'stripes',eye='d8ff3a',glow=G('9be31e','c8ff3a','ecff9a'),feather=G('1a1720','2a2236','6a1f5a','b02d6e','ef5a6e'),seed=23,scale=1.5),40,18,18,28,18,40,14,13,28,64,19,extras=x_brood,sickle=True),
 quad('stonehide',painter(G('3e3a3c','4b4648','5a5455','6b6464'),G('7f7468','918577','a39686'),G('2d2a2c','363234','413c3e'),'patches',horn=G('54483c','6a5b4a','83715a','9d8a6d','b8a686'),eye='ffb02e',glow=G('e8660f','ff8f1f','ffc04a','ffe48a'),crack=G('c2410c','f97316','ffb347'),seed=29,scale=2),30,44,34,36,34,10,2,20,17,24,54,14,extras=x_stone),
 flyer('skytyrant',painter(G('1f2b4d','283861','334777','41598f'),G('8fa3c4','a4b7d3','bacbe1'),G('141c36','1a2443','212d52'),'stripes',horn=G('3b4260','525b80','6e78a0','8f99bd','b4bcd8'),eye='7ff6ff',glow=G('38c6ff','74e4ff','b8f6ff','f0ffff'),feather=G('24459a','2f62cc','4a8cf0'),membrane=G('2b3a78','364a92','4660b0'),crack=G('38c6ff','74e4ff','d8fbff'),seed=31,scale=1.5),36,20,18,34,26,13,14,48,116,36,extras=x_sky),
 theropod('omega_rex',painter(G('171316','211a1d','2d2325','3a2d2d'),G('4a3532','5a403a','6b4d44'),G('0d0a0c','130f11','1a1417'),'stripes',horn=G('241d1f','3a2f2e','54443d','70594b','8c7460'),eye='ff3b1a',glow=G('ff4a12','ff7a1c','ffb43a','ffe99a'),crack=G('e02c08','ff6414','ffb030','fff0a0'),seed=37,scale=2.2),74,36,38,52,26,36,30,30,50,100,20,extras=x_omega),
]
def rock(name,R,crack,cols,seed):
    m=Model(name,painter(cols,cols,cols,'none',glow=crack,crack=crack,seed=seed,scale=.9)); r=m.bone('main',None,(0,0,0)); s=R
    for q,t in((1,.38),(.86,.66)):
        for ax in range(3):
            e=[t,t,t]; e[ax]=q; r.box(-s*e[0],-s*e[1],-s*e[2],s*2*e[0],s*2*e[1],s*2*e[2])
    return m
CREATURES+=[rock('meteor',16,G('ff3a08','ff7a18','ffc040','fff2b0'),G('1c1517','2a1f20','3a2a28','4a3530'),41), rock('boulder',6,G('ff5a10','ffa030'),G('4a4244','5a5052','6a6060'),43)]
v=Model('venom',lambda f:(ramp(G('3f8f1e','62c22a','9bea4a','d8ff9a'),noise(f['wp'],1.3,2)),np.full((f['h'],f['w']),255.),np.ones((f['h'],f['w']),bool))); v.bone('main',None,(0,0,0)).box(-2,-2,-2,4,4,4).box(-1,-1,2,2,2,3); CREATURES.append(v)

def dodo():
    m=Model('dodo',painter(G('6d7482','818896','969daa','adb3be'),G('c9ccd2','d9dce0','ebedf0'),G('5a606d','6a707e','7b8190'),'patches',horn=G('8f6a1c','b98a28','dba83a','f0c65a','f8dc8c'),eye='f7e27a',feather=G('c4c8d0','dcdfe5','f2f4f7','ffffff'),seed=53,scale=.8))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-9,0)); b.box(-4,-5,-5,8,8,10).box(-3,-4,-7,6,6,2).box(-3,-6,-3,6,1,7)
    n=m.bone('neck','body',(0,-3,-5.5),(-6,0,0)); n.box(-1.5,-6,-1.5,3,8,3)
    h=m.bone('head','neck',(0,-5.5,0),(6,0,0)); h.box(-2.5,-4,-3,5,5,5).box(-3,-3,-2,6,2,2,'eye').box(-1.5,-2.5,-8,3,3,5,'horn').box(-1,-.5,-9,2,2,2,'horn').box(-1.5,-5.5,-.5,3,2,3,'feather')
    m.bone('jaw','head',(0,.4,-2.5)).box(-1.2,0,-4.5,2.4,1,5,'horn')
    t=m.bone('tail1','body',(0,-3.5,4.5),(34,0,0)); t.box(-2.5,-1,0,5,2,4,'feather'); m.bone('tail2','tail1',(0,-.5,3),(28,0,0)).box(-1.5,-1.5,0,3,3,3,'feather')
    for s_,q in(('l',1),('r',-1)):
        m.bone('arm_'+s_,'body',(q*4,-2.5,-2),(14,0,q*-9)).box(-.5+q*.3,-1,-1,1,5,6,'feather')
        l=m.bone('leg_'+s_,'body',(q*2.1,2.5,.5)); l.box(-1.2,-.5,-1.2,2.4,3,2.4); k=m.bone('shin_'+s_,'leg_'+s_,(0,2.5,0)); k.box(-.7,0,-.7,1.4,4,1.4,'horn')
        k.box(-1.6,3.2,-3.2,3.2,1,4,'horn')
    return m
CREATURES.append(dodo())

def giant():
    skin=painter(G('6a0d0c','8a1512','a8201a','c6322a','d9493a'),G('9a2a22','b53a2e','c94e3e'),G('4a0808','5c0c0a','700f0d'),'none',horn=G('6b5a44','8a7657','a89470','c9b88f','e2d6b3'),glow=G('ff7a1c','ffb43a','ffe99a','fff6c8'),crack=G('ff3a08','ff7a18','ffc040','fff2b0'),seed=61,scale=1.7)
    stone=painter(G('3a3436','4a4244','5a5052','6e6264'),G('3a3436','4a4244','5a5052'),G('2a2628','332e30','3c3638'),'patches',crack=G('ff5a10','ffa030','ffe08a'),seed=43,scale=1.0)
    face=painter(G('7a100e','94170f','ae231a','c6322a'),G('9a2a22','b53a2e','c94e3e'),G('4a0808','5c0c0a'),'none',seed=61,scale=1.7); dark=painter(G('350606','430908','520c0b','63110f'),G('350606','430908'),G('350606','430908'),'none',seed=62)
    from rig import rot
    tilt=rot(27,41,19)  # keeps cracks from smearing along flat faces
    def paint(f):
        if f['mat']=='rock': return stone(dict(f,mat='skin'))
        if f['mat'] in('face','dark'): return (face if f['mat']=='face' else dark)(dict(f,mat='skin'))
        return skin(dict(f,wp=f['wp']@tilt) if f['mat']=='skin' else f)
    m=Model('red_giant',paint); H=33; iron='trim:17161a,27252b,3b3840,6a6570'; hide='trim:2a1810,3f2517,5a3723,7a4f33'
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-H,0))
    b.box(-12,-6,-8,24,11,16).box(-13,-7,-9,26,5,18,iron).box(-5,-9,-11,10,9,3,'horn').box(-3.5,-6.5,-11.4,2,2,1,'claw').box(1.5,-6.5,-11.4,2,2,1,'claw')
    b.box(-8,-2,-9.5,16,17,2,hide).box(-9,-2,7.5,18,19,2,hide).box(-13.5,-2,-7,2,11,14,hide).box(11.5,-2,-7,2,11,14,hide)
    c=m.bone('chest','body',(0,-6,0),(10,0,0))
    c.box(-13,-12,-8,26,14,15).box(-19,-29,-11,38,19,21).box(-17,-27,-13.5,16,12,4).box(1,-27,-13.5,16,12,4).box(-12,-34,-6,24,7,14)
    for q in(1,-1):
        for r in(0,1): c.box(-1-6*(q<0)+1*(q>0),-11+r*6,-9.2,6,5,2)
    # rex-hide strap, trophy teeth
    st=m.bone('strap','chest',(0,-18,-14),(0,0,38)); st.box(-19,-2.5,0,38,5,2,hide)
    for i in range(6): st.box(-15+i*6,1.5,-.8,2,5,2,'horn')
    n=m.bone('neck','chest',(0,-30,-5),(-4,0,0)); n.box(-7,-6,-6,14,9,12)
    h=m.bone('head','neck',(0,-5,-3),(-6,0,0)); h.box(-8,-15,-9,16,13,16,'face').box(-9,-13,-10.5,18,3,4,'dark').box(-2.5,-8,-11.5,5,5,3,'face').box(-7,-5,-9.6,14,2,1,'dark').box(-11,-10,-3,3,6,4,'face').box(8,-10,-3,3,6,4,'face').box(-11.5,-5,-2,1,3,1,'horn')
    for q in(1,-1): h.box(q*4.7-2,-10,-9.8,4,3,1,'glow').box(q*4.7-2.5,-10.3,-9.4,5,4,1,'claw'); m.bone(f'brow{q}','head',(q*4.8,-10.6,-10.4),(0,0,q*-24)).box(-5,-2,-1.6,10,3,3,'dark')
    h.box(-3,-20,-9,6,6,16,'claw').box(-2,-22,-3,4,3,10,'claw'); m.bone('hair','head',(0,-15,6),(24,0,0)).box(-3,-3,0,6,19,5,'claw').box(-2,14,.5,4,8,4,'claw')
    j=m.bone('jaw','head',(0,-3,-1)); j.box(-8,1,-10.5,16,6,12,'face').box(-6.5,.2,-9.8,13,1,8,'mouth').box(-6,-1,-10.4,12,3,1,'toothup').box(-5,6,-11,10,6,4,'claw')
    for q in(1,-1): m.bone(f'tusk{q}','jaw',(q*7,1.5,-10.5),(0,0,q*14)).box(-1.5,-6,-1.5,3,7,3,'horn')
    for s_,q in(('l',1),('r',-1)):
        a=m.bone('arm_'+s_,'chest',(q*20,-23,0),(4,0,q*-9)); a.box(-6 if q>0 else -11,-8,-9,17,17,18).box(-6.5+q*2,7,-7,13,14,14)
        f=m.bone('fore_'+s_,'arm_'+s_,(q*2,20,0),(-22,0,0)); f.box(-7.5,-2,-7.5,15,18,15).box(-8.5,7,-8.5,17,8,17,iron)
        for z in(-5,1): f.box(q*8.4-1.5,8.5,z,3,5,4,'horn')
        k=m.bone('fist_'+s_,'fore_'+s_,(0,16,0)); k.box(-8,0,-8.5,16,14,17)
        for i in range(3): k.box(-6.5+i*4.7,13,-6,3.6,2,12,'claw')
        k.box(-q*8-1.5,1,-6,3,9,6)
    # half a raptor skull as a pauldron
    p=m.bone('pauldron','arm_r',(-6,-8,0),(0,0,-14)); p.box(-9,-4,-9.5,17,6,19,'horn').box(-13,-1,-9,5,10,18,'horn')
    for i in range(3): m.bone(f'pspike{i}','pauldron',(-7,-2,-6+i*6),(0,0,-38)).box(-1.5,-10,-1.5,3,10,3,'horn')
    r=m.bone('rock','fist_r',(24,14,0)); r.box(-14,-11,-13,28,22,26,'rock').box(-11,-15,-10,22,30,20,'rock').box(-17,-8,-9,34,16,18,'rock')
    for s_,q in(('l',1),('r',-1)):
        l=m.bone('leg_'+s_,'body',(q*7.5,0,0),(-12,0,q*-4)); l.box(-7.5,-2,-8,15,19,16)
        t=m.bone('shin_'+s_,'leg_'+s_,(0,16,0),(20,0,0)); t.box(-6.5,-2,-6.5,13,16,13).box(-7.5,3,-7.5,15,7,15,hide)
        o=m.bone('foot_'+s_,'shin_'+s_,(0,13,0),(-8,0,q*4)); o.box(-7.5,0,-13,15,5,20)
        for i in(-1,0,1): o.box(i*4.8-2,1,-15,4,4,3,'claw')
    return m
CREATURES.append(giant())

def flat(mats,glowing=(),grain=.10,seed=5):
    """Painter for made things: one ramp per material, a little grain, darker rims."""
    def paint(f):
        ramp_,k=mats[f['mat']]; h,w=f['h'],f['w']; yy,xx=np.mgrid[0:h,0:w]
        t=noise(f['wp'],k,seed)*.7+.15+.12*(yy<1)-.18*(yy>=h-1)*(h>2)+grain*(noise(f['wp']*3.1,1.7,seed+1)-.5)
        return ramp(ramp_,t),np.full((h,w),255.),(np.ones((h,w),bool) if f['mat'] in glowing else np.zeros((h,w),bool))
    return paint
def gleep():
    """John Gleep. Dresses for the job."""
    m=Model('john_gleep',flat(dict(skin=(G('2f8f2a','3fae36','55c944','74e05c','9af07e'),7),pale=(G('6fd65c','8fe87a','b4f7a0'),5),eye=(G('050507','0a0a10','14141f'),4),glint=(G('ffffff','ffffff'),3),shirt=(G('c9ced8','dfe3ea','f2f4f8'),5),
        suit=(G('23262f','2d313c','383d4a'),4),tie=(G('b01515','d92020','f04040'),3),mouth=(G('0f3a12','174f1a'),3),tip=(G('b8ff5a','e4ff9a','ffffff'),3),shoe=(G('121216','1d1d24'),3)),('tip','glint')))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-6,0))
    b.box(-4,-10,-2.5,8,10,5,'suit').box(-1.5,-10,-2.8,3,7,1,'shirt').box(-.5,-9.5,-3.3,1,6,1,'tie').box(-1,-10,-3.3,2,1,1,'tie')
    for n,q in(('l',1),('r',-1)): m.bone('leg_'+n,'body',(q*2,0,0)).box(-1.5,0,-1.5,3,5,3,'suit').box(-1.5,4,-3,3,2,5,'shoe')
    m.bone('neck','body',(0,-10,0)).box(-1.5,-2,-1.5,3,2,3)
    h=m.bone('head','neck',(0,-1.5,0)); h.box(-8,-14,-6.5,16,10,13).box(-6.5,-4.5,-6,13,3,11).box(-4.5,-2,-5.5,9,2,9).box(-7,-15.5,-5.5,14,2,11).box(-2,-2.3,-5.9,4,1,1,'mouth').box(-1,-4.8,-6.4,1,1,1,'mouth').box(1,-4.8,-6.4,1,1,1,'mouth')
    for n,q in(('l',1),('r',-1)):
        e=m.bone('eye_'+n,'head',(q*4,-8.5,-6.6),(0,0,q*24)); e.box(-2.5,-4,-.6,5,8,1,'eye'); m.bone('glint_'+n,'eye_'+n,(0,0,0)).box(-1.5,-3,-.9,2,2,1,'glint')
        m.bone('lid_'+n,'eye_'+n,(0,0,0)).box(-3,-4.5,-1,6,9,1,'pale')
        a=m.bone('ant_'+n,'head',(q*3.5,-15,0),(0,0,q*16)); a.box(-.5,-6,-.5,1,6,1); m.bone('tip_'+n,'ant_'+n,(0,-7,0)).box(-1.5,-1.5,-1.5,3,3,3,'tip')
        r=m.bone('arm_'+n,'body',(q*5,-9,0),(0,0,q*-8)); r.box(-1.25,-1,-1.25,2.5,6,2.5,'suit').box(-1.25,4.5,-1.25,2.5,1,2.5,'shirt')
        k=m.bone('hand_'+n,'arm_'+n,(0,5.5,0)); k.box(-1,0,-1,2,4,2).box(-1.75,3.5,-1.5,1,3,1).box(.75,3.5,-1.5,1,3,1).box(-.5,3.5,.5,1,3,1)
    return m
def saucer():
    m=Model('gleep_saucer',flat(dict(hull=(G('6a7384','7f899b','98a3b5','b4bfcf','d0d9e4'),11),dark=(G('2a2f3a','383e4c','474e5e'),6),lamp=(G('5affc8','a8ffe6','ffffff'),3),belly=(G('b45aff','d89aff','ffffff'),4)),('lamp','belly')))
    m.bone('main',None,(0,24,0))
    for k in range(4):
        r=m.bone(f'ring{k}','main',(0,0,0),(0,k*45,0)); r.box(-40,-3,-16,80,5,32,'hull').box(-30,-6,-12,60,3,24,'hull').box(-26,2,-10,52,4,20,'dark')
        for q in(1,-1): r.box(q*39-2,-2,-3,4,3,6,'lamp')
    m.bone('belly','main',(0,0,0)).box(-9,5,-9,18,2,18,'belly')
    return m
def console():
    m=Model('gleep_console',flat(dict(hull=(G('3c4250','4a5162','5a6274'),6),dark=(G('17191f','22252e'),5),red=(G('b30808','e01414','ff3a2a','ff7a5a'),5),lamp=(G('ffd23a','fff0a0'),3),screen=(G('0c3a2a','15694a','3aff9a'),2.2)),('red','lamp','screen')))
    def warn(f,base=m.paint):
        if f['mat']!='warn': return base(f)
        k=((f['wp'][...,0]+f['wp'][...,1]+f['wp'][...,2])%4<2); return np.where(k[...,None],hexc('ffc21a'),hexc('17171a')),np.full((f['h'],f['w']),255.),np.zeros((f['h'],f['w']),bool)
    m.paint=warn; m.bone('main',None,(0,24,0)); t=m.bone('desk','main',(0,0,0)); t.box(-9,-9,-5,18,9,10,'hull').box(-7,-8,-5.4,6,4,1,'screen').box(2,-7.5,-5.4,1,1,1,'lamp').box(4,-7.5,-5.4,1,1,1,'lamp').box(6,-7.5,-5.4,1,1,1,'lamp')
    t.box(-6,-10.5,-4.5,12,2,9,'warn').box(-4.5,-11.5,-3.5,9,1,7,'dark'); m.bone('button','desk',(0,-11.5,0)).box(-3.5,-2.5,-3,7,3,6,'red')
    return m
def earth():
    def paint(f):
        p=f['wp']; h,w=f['h'],f['w']; n=noise(p,9,3)*.65+noise(p,4.2,8)*.35; lat=np.abs(p[...,1])/16
        if f['mat']=='cloud': return np.full((h,w,3),250.),np.where(noise(p,5.5,21)*.7+noise(p,2.4,22)*.3>.60,255.,0.),np.zeros((h,w),bool)
        c=ramp(G('123a86','1a51a8','2468c4','3a86dc'),n/.52); land=ramp(G('d9c886','7fae4a','4f8f36','3a7430','8a7a5a','b8b0a0'),(n-.52)/.30); c=np.where((n>.52)[...,None],land,c)
        ice=lat+.25*(noise(p,3,30)-.5)>.86; return np.where(ice[...,None],hexc('f2f7fb'),c),np.full((h,w),255.),np.zeros((h,w),bool)
    m=Model('gleep_earth',paint); m.bone('main',None,(0,0,0)).box(-16,-16,-16,32,32,32); m.bone('clouds','main',(0,0,0)).box(-17,-17,-17,34,34,34,'cloud'); return m
CREATURES+=[gleep(),saucer(),console(),earth()]
# ---- Bloodmoon: blade along -y, edge towards +z, the middle of the grip at the origin; drawn at half size
CURVE=[(0,3,8),(0,3,8),(-1,3,8),(-1,3,8),(-2,3,6),(-2,2,2)]
def katana_paint(f):
    p=f['wp']; h,w=f['h'],f['w']; y,z,m=-p[...,1],p[...,2],f['mat']; one=np.ones((h,w)); no=np.zeros((h,w),bool)
    if m=='steel':
        # Polished back, pale edge with a wavy temper line, and blood that ran down from the tip
        s=next((q for q,(o,wd,l) in enumerate(CURVE) if y.mean()-10<sum(c[2] for c in CURVE[:q+1])),5); edge=(z-CURVE[s][0]+1.5)/CURVE[s][1]
        c=ramp(G('3a3d48','565b69','7f8696','aab1c0'),.30+.35*noise(p*np.array([1,.25,1]),2.2,4)+.12*(edge<.3)); c=np.where((edge+.10*np.sin(y*1.1)>.62)[...,None],ramp(G('c3c9d6','e4e8f0','ffffff'),noise(p,2.,8)),c)
        wet=noise(p*np.array([1,.45,1.2]),3.1,17)+.018*(y-26)+.10*(edge>.6)>.66; return np.where(wet[...,None],ramp(G('5c040c','8f0815','c01022','e8283a'),noise(p,1.7,31)),c),one*255,no
    if m=='wrap': k=((np.round(y*.5+z*1.)+np.round(y*.5-z*1.))%3==0); return np.where(k[...,None],ramp(G('d8c9a8','efe4c8'),noise(p,2,3)),ramp(G('4a060e','7a0c18','a01424'),noise(p,2.1,5))),one*255,no
    if m=='gold': return ramp(G('5a3f14','8d6a22','c79a3a','f0cf74'),.2+.7*noise(p,1.8,6)),one*255,no
    if m=='cord': return ramp(G('6a0a16','a01222','cf2434'),noise(p,1.3,7)),one*255,no
    c=ramp(G('0c0a10','15121b','221d2a','3a3246'),.18+.5*noise(p*np.array([1,.3,1]),3,9)+.22*(np.abs(z+1)<.6)); drip=(noise(p*np.array([1.5,.22,1.5]),2.,41)>.71)&(y<34); return np.where(drip[...,None],ramp(G('5c040c','9a0a18'),noise(p,2,3)),c),one*255,no
def katana():
    m=Model('katana',katana_paint); b=m.bone('main',None,(0,0,0)); b.box(-1,-7,-1.5,2,14,3,'wrap').box(-1.5,7,-2,3,2,4,'gold').box(-3,-8,-3.5,6,1,7,'gold').box(-3.5,-8,-2.5,7,1,5,'gold').box(-1,-10,-1.5,2,2,3,'gold'); y=10
    for o,wd,l in CURVE: b.box(-.5,-y-l,o-1.5,1,l,wd,'steel'); y+=l
    return m
def saya():
    m=Model('saya',katana_paint); b=m.bone('main',None,(0,0,0)); b.box(-2,-10.5,-2.5,4,2,5,'gold'); y=10
    for o,wd,l in CURVE[:5]: b.box(-1.5,-y-l,o-2,3,l,4,'lacquer'); y+=l
    b.box(-2,-y-3,-4.5,4,4,5,'gold').box(-2,-17,-2.5,4,2,5,'cord').box(-2,-21,-2.5,4,1,5,'cord').box(1.5,-19,-1,2,3,3,'cord'); return m
def broken_paint(level):
    # Dull and dry when found; every titan it has tasted leaves more on it, from the break down to the guard
    def paint(f):
        rgb,a,gl=katana_paint({**f,'mat':'lacquer' if f['mat']=='lacquer' else f['mat']}); p=f['wp']; y=-p[...,1]
        if f['mat']!='steel': return (rgb if level else rgb*.72),a,gl
        c=ramp(G('2f2b2c','453f40','5d5757','7a7270'),.25+.5*noise(p*np.array([1,.3,1]),2.4,4)); c=np.where((noise(p,1.9,23)>.68)[...,None],ramp(G('4a2a1a','6b3d22'),noise(p,1.5,8)),c)
        wet=noise(p*np.array([1,.5,1.2]),2.8,17)+.014*(y-18)>[9,.66,.52,.38,.2][level]; return np.where(wet[...,None],ramp(G('5c040c','8f0815','c01022','e8283a'),noise(p,1.7,31)),c),a,gl
    return paint
def broken_katana(level):
    m=Model('broken_katana',broken_paint(level)); b=m.bone('main',None,(0,0,0)); b.box(-1,-7,-1.5,2,14,3,'wrap').box(-1.5,7,-2,3,2,4,'gold').box(-3,-8,-3.5,6,1,7,'gold').box(-3.5,-8,-2.5,7,1,5,'gold').box(-1,-10,-1.5,2,2,3,'gold')
    # Snapped on a slant
    b.box(-.5,-18,-1.5,1,8,3,'steel').box(-.5,-23,-1.5,1,5,3,'steel').box(-.5,-25,-.5,1,2,2,'steel').box(-.5,-26,.5,1,1,1,'steel'); return m
def kasa():
    def paint(f):
        p=f['wp']; r=np.hypot(p[...,0],p[...,2]); a=np.arctan2(p[...,2],p[...,0]); c=ramp(G('2e2115','4a3620','6b5030','8a6b40','a5854f'),.30+.34*noise(p*np.array([1,2,1]),1.6,5)+.16*(np.sin(a*22)>.2)-.12*((r%3)<.8)+.1*(f['n'][1]<0))
        c=np.where((f['n'][1]>0)[...,None] if np.ndim(f['n'][1]) else f['n'][1]>0,c*.45,c); stain=noise(p,3.4,51)>.74; return np.where(stain[...,None],ramp(G('3f0509','660810'),noise(p,2,9)),c),np.full((f['h'],f['w']),255.),np.zeros((f['h'],f['w']),bool)
    m=Model('kasa',paint); b=m.bone('main',None,(0,0,0))
    for i,(w_,y) in enumerate(((18,-6.4),(16,-7.4),(12,-8.4),(8,-9.4),(4,-10.4))): b.box(-w_/2,y,-w_/2,w_,1,w_)
    return m
CREATURES+=[katana(),saya(),kasa()]
# ---- the two behind the Clash Button. Built at twice Minecraft's resolution, so the faces have room.
def pixels(art,key):
    return lambda: (np.array([[hexc(key[c][0]) for c in r] for r in art]),np.array([[key[c][1] for c in r] for r in art]))
def fighter_paint(mats,glowing,face,ears,seed):
    base=flat(mats,glowing,.12,seed); px=face()
    def paint(f):
        mat=f['mat']
        if mat=='face' and f['face']=='north': return px[0].astype(float),np.full((f['h'],f['w']),255.),px[1].astype(bool)
        rgb,a,gl=base(dict(f,mat='skin' if mat=='face' else mat)); h,w=f['h'],f['w']; yy,xx=np.mgrid[0:h,0:w]
        if mat=='pants' and f['face'] not in('top','bot'): rgb=rgb*(1-.13*((xx+(yy//5))%4==0))[...,None]
        if mat in('hair','pelt') and f['face'] not in('top','bot'): rgb=rgb*(1-.16*((xx*7+3)%5==0))[...,None]
        if mat=='trim' and h>2: rgb=rgb*(1-.22*((xx+yy)%4==0))[...,None]
        return rgb,a,gl
    return paint
def spike(m,name,parent,at,r,w,L,bend=(0,0,0),mat='hair',n=3):
    """A lock of hair: tapering boxes, bent once halfway."""
    b=m.bone(name,parent,at,r); k=L/(2*n); y=1; par=b
    for i in range(2*n):
        if i==n: par=m.bone(name+'b',name,(0,-y+.5,0),bend); y=0
        s=max(1,round(w*(1-i/(2*n))**.8)); par.box(-s/2,-y-round(k)-(i==0),-s/2,s,round(k)+1+(i==0),s,mat); y+=round(k)
def limbs(m,shoulder,hip,arm,leg,skin='skin',band='band',boot='boot',hand=None):
    """shoulder/hip: (x,y[,z]); arm: (upper w,length,fore w,length,fist); leg: (w,length,shin w,length,foot length)."""
    hand=hand or skin; uw,ul,fw,fl,fs=arm; lw,ll,sw,sl,ft=leg
    for s_,q in(('l',1),('r',-1)):
        a=m.bone('arm_'+s_,'chest',(q*shoulder[0],shoulder[1],0)); a.box(-uw/2-.5,-uw*.55,-uw/2-.5,uw+1,uw*1.1,uw+1,skin).box(-uw/2+.5,uw*.3,-uw/2+.3,uw-1,ul-uw*.3+1,uw-1,skin).box(-uw/2+1,ul*.35,-uw/2-.6,uw-2,ul*.42,2,skin)
        f=m.bone('fore_'+s_,'arm_'+s_,(0,ul,0)); f.box(-fw/2,-1,-fw/2,fw,fl*.62,fw,skin).box(-fw/2+.5,fl*.4,-fw/2+.5,fw-1,fl*.6,fw-1,skin).box(-fw/2-.5,fl*.55,-fw/2-.5,fw+1,round(fl*.38),fw+1,band)
        k=m.bone('fist_'+s_,'fore_'+s_,(0,fl,0)); k.box(-fs/2,0,-fs/2-.5,fs,fs,fs+1,hand)
        for i in range(4): k.box(-fs/2+.2+i*fs/4,fs-1,-fs/2-1,max(1,fs/4-.4),2,fs*.7,hand)
        k.box(-q*fs/2-1,1,-fs/2-1,2,round(fs*.6),round(fs*.5),hand)
        l=m.bone('leg_'+s_,'body',(q*hip[0],hip[1],0)); l.box(-lw/2,-1,-lw/2,lw,ll+1,lw,'pants')
        t=m.bone('shin_'+s_,'leg_'+s_,(0,ll,0)); t.box(-lw/2+.5,-2,-lw/2+.5,lw-1,round(sl*.62),lw-1,'pants').box(-sw/2,sl*.45,-sw/2,sw,round(sl*.55),sw,boot).box(-sw/2-.5,sl*.45,-sw/2-.5,sw+1,2,sw+1,'cuff')
        o=m.bone('foot_'+s_,'shin_'+s_,(0,sl-3,0)); o.box(-sw/2,0,-ft+sw/2,sw,3,ft,boot).box(-sw/2+.5,-1,-ft*.6,sw-1,2,ft*.4,boot)
def go_getter():
    K={'H':('1f8fe0',0),'h':('57c4ff',0),'S':('f0b48c',0),'D':('c9875f',0),'B':('0f5fb0',0),'W':('ffffff',0),'I':('27b8ff',1),'P':('06263f',0),'L':('3a1f18',0),'M':('8a4a38',0)}
    art=('HhHHhHHhHHhH','HSHHSSHhSHSH','SSHSSSSHSSSS','SBBSSSSSSBBS','SSBBBSSBBBSS','DLLLLDDLLLLD','SWIPWSSWPIWS','DSWWSDDSWWSD','SSSSSDDSSSSS','DSSSSSSSSSSD','DSSSLLLLSSSD','DDSSSSSSSSDD')
    m=Model('go_getter',fighter_paint(dict(skin=(G('b5734c','d39468','eab088','f7c8a2','ffdcbc'),6),hair=(G('0b57a8','1277d0','2496f0','4fbcff','8fe0ff'),7),vest=(G('0c0d14','161824','222536','30344a'),5),trim=(G('b05c10','d97c18','f59c2c','ffbe55'),4),sash=(G('0f6f8c','1893b0','2cb6d0','5cdcec'),4),
        pants=(G('b9b6ae','d3d0c8','e8e6df','f8f7f3'),8),boot=(G('0d0d12','191a22','272935'),4),cuff=(G('b05c10','d97c18','f59c2c'),4),band=(G('10111a','1c1e2b','2a2d3e'),4),maw=(G('3a0a0c','5a1214'),3),teeth=(G('e8e4da','ffffff'),3)),(),pixels(art,K),0,71))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-30,0)); b.box(-7,-3,-4.5,14,6,9,'pants').box(-7.5,-6,-5,15,4,10,'sash')
    s=m.bone('sash','body',(6,-3,-4),(-6,0,-6)); s.box(-2,0,-1,4,13,1,'sash').box(1,0,-1.4,3,10,1,'sash')
    c=m.bone('chest','body',(0,-5,0)); c.box(-6,-8,-3.5,12,9,7,'skin')
    for i in range(3):
        for x in(-4.5,.5): c.box(x,-7.5+i*2.7,-4.3,4,2,1,'skin')
    c.box(-9,-20,-5,18,13,10,'skin').box(-7.5,-18,-6,7,7,2,'skin').box(.5,-18,-6,7,7,2,'skin').box(-9.5,-20.5,1,19,15,5,'vest')
    for q in(1,-1): c.box(q*7.6-2.4,-20.5,-6.6,5,15,12,'vest').box(q*4.7-1,-20.5,-7.1,2,14,3,'trim').box(q*9.5-3.5,-22.5,-6,7,4,12,'trim')
    c.box(-6,-23,1,12,4,5,'trim')
    n=m.bone('neck','chest',(0,-20,0)); n.box(-3,-5,-3,6,6,6,'skin')
    h=m.bone('head','neck',(0,-4,-.5)); h.box(-6,-12,-6,12,12,12,'face').box(-7,-7,-1,1,4,3,'skin').box(6,-7,-1,1,4,3,'skin').box(-6.5,-14,-5.5,13,5,12,'hair').box(-6.5,-11,1,13,8,6,'hair').box(-6.6,-10,-4,1,4,4,'hair').box(5.6,-10,-4,1,4,4,'hair')
    m.bone('maw','head',(0,-1.6,-6)).box(-2.5,-2,-.6,5,3,1,'maw').box(-2,-2.2,-.9,4,1,1,'teeth')
    for i,(x,y,z,rx,rz,w,L,bx,bz) in enumerate(((0,-13,-4,-14,0,6,17,-16,0),(-3.5,-13,-3.5,-10,-22,6,15,-14,14),(3.5,-13,-3.5,-10,22,6,16,-14,-14),(0,-13,1,-34,4,7,19,-10,0),(-4,-12.5,1.5,-30,-34,6,16,-8,20),(4,-12.5,1.5,-30,34,6,16,-8,-20),
        (-5.5,-10,0,-18,-62,5,12,0,30),(5.5,-10,0,-18,62,5,12,0,-30),(0,-10,5,-70,0,7,15,24,0),(-4,-9,5,-74,-30,6,13,24,0),(4,-9,5,-74,30,6,13,24,0),(-3,-6,6,-104,-12,5,9,20,0),(3,-6,6,-104,12,5,9,20,0),(-5.5,-7,3,-60,-80,4,9,0,20),(5.5,-7,3,-60,80,4,9,0,-20))):
        spike(m,f'lock{i}','head',(x,y,z),(rx,0,rz),w,L,(bx,0,bz))
    # The one lock that never obeys
    spike(m,'bang','head',(1.5,-13,-5.8),(150,0,14),3,10,(22,0,-6))
    limbs(m,(12,-17),(3.9,0),(7,11,6,11,6),(8,14,7,16,12)); return m
def broccoli():
    K={'H':('3f9a1e',0),'h':('8fe83a',0),'S':('d99a6c',0),'D':('a8683f',0),'B':('2c6e12',0),'W':('f4fff0',1),'L':('4a2014',0),'T':('fbf7ea',0),'m':('5a1010',0)}
    art=('HhHHhHHhHHhH','HHSHHSSHHSHH','SHSSDSSDSSHS','BBBSSDDSSBBB','DBBBBDDBBBBD','DLLLLDDLLLLD','DWWWLDDLWWWD','DLWWDSSDWWLD','SDLDSDDSDLDS','DLLLLLLLLLLD','DLTLTTTTLTLD','DDLLLLLLLLDD')
    m=Model('broccoli',fighter_paint(dict(skin=(G('9a5c38','bd7d52','d59a6d','e8b68c','f6cfab'),8),hair=(G('2c7a12','46a31c','69c92a','96ec4a','d0ff8c'),7),pelt=(G('1d4d16','2f6d20','468f2e','68b344'),3),pants=(G('1c1a2c','29263f','383455','4a456c'),8),boot=(G('2a2a30','3c3d46','53555f'),4),cuff=(G('2f6d20','468f2e','68b344'),3),
        band=(G('15151c','22232d','32343f'),4),scar=(G('8a4028','a8543a'),3),maw=(G('3a0508','6a0f12'),3),teeth=(G('e8e4da','ffffff'),3)),(),pixels(art,K),0,83))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-34,0)); b.box(-10,-4,-6,20,8,12,'pants').box(-11,-7,-7,22,5,14,'pelt')
    for i,(x,z,ry) in enumerate(((-8,-6.5,0),(-3,-7,0),(3,-7,0),(8,-6.5,0),(-11,0,90),(11,0,-90),(-7,7,180),(0,7,180),(7,7,180))): m.bone(f'pelt{i}','body',(x,-4,z),(-7 if ry==0 else 0,ry,(i*37)%13-6)).box(-3,0,-.8,6,7+(i*5)%4,2,'pelt').box(-1.5,6,-.6,3,5,1,'pelt')
    c=m.bone('chest','body',(0,-6,0),(5,0,0)); c.box(-9,-12,-5.5,18,13,11,'skin')
    for i in range(4):
        for x in(-7,1): c.box(x,-12+i*3.2,-6.6,6,3,2,'skin')
    c.box(-16,-30,-8,32,19,16,'skin').box(-15,-28,-10,14.5,12,4,'skin').box(.5,-28,-10,14.5,12,4,'skin').box(-13,-16,-7,26,6,14,'skin').box(-11,-35,-4.5,22,7,10,'skin').box(-7,-38,-4,14,5,9,'skin')
    m.bone('scar','chest',(7,-20,-10.2),(0,0,28)).box(-1,-6,0,1,13,1,'scar')
    n=m.bone('neck','chest',(0,-33,-3)); n.box(-5,-6,-4,10,8,9,'skin')
    h=m.bone('head','neck',(0,-5,-1.5)); h.box(-6,-12,-6,12,12,12,'face').box(-5,-1,-6.4,10,2,8,'skin').box(-7,-7,-1,1,4,3,'skin').box(6,-7,-1,1,4,3,'skin').box(-7,-14,-5.5,14,6,13,'hair').box(-7,-11,1,14,12,7,'hair')
    m.bone('maw','head',(0,-1.8,-6)).box(-4,-2.6,-.7,8,5,1,'maw').box(-3.5,-2.8,-1,7,1,1,'teeth').box(-3.5,1.4,-1,7,1,1,'teeth')
    for i,(x,y,z,rx,rz,w,L,bx,bz) in enumerate(((0,-13,-3,-18,0,8,23,-14,0),(-4,-13,-3,-14,-26,7,21,-12,14),(4,-13,-3,-14,26,7,21,-12,-14),(0,-13,3,-42,0,9,25,8,0),(-5,-12,2,-36,-44,8,22,6,22),(5,-12,2,-36,44,8,22,6,-22),(-6.5,-9,0,-20,-72,7,18,0,34),(6.5,-9,0,-20,72,7,18,0,-34),
        (0,-8,6,-78,0,9,23,28,0),(-5,-7,6,-84,-30,8,21,30,0),(5,-7,6,-84,30,8,21,30,0),(-3,-2,7,-112,-10,8,19,26,0),(3,-2,7,-112,10,8,19,26,0),(-6.5,-3,4,-88,-66,7,17,10,24),(6.5,-3,4,-88,66,7,17,10,-24),(-6.3,-13,-4.5,8,-56,4,11,0,34),(6.3,-13,-4.5,8,56,4,11,0,-34))):
        spike(m,f'lock{i}','head',(x,y,z),(rx,0,rz),w,L,(bx,0,bz))
    spike(m,'bang','head',(-4,-13.5,-5.6),(150,0,-34),3,5,(14,0,10)); spike(m,'bang2','head',(4,-13.5,-5.6),(150,0,34),3,5,(14,0,-10))
    limbs(m,(20,-25),(5.8,0),(12,15,10,14,9),(11,16,10,18,15)); return m
CREATURES+=[go_getter(),broccoli()]
# ---- the three behind the Realm Button, and the one nobody asked
def seg(m,name,parent,at,r,w,L,n,mat,taper=.9):
    """A hanging chain: braid, sash, tail."""
    par=parent; p=at; rr=r
    for i in range(n):
        b=m.bone(f'{name}{i}',par,p,rr); s=max(1,round(w*taper**i)); b.box(-s/2,0,-s/2,s,round(L/n)+1,s,mat); par=f'{name}{i}'; p=(0,L/n,0); rr=(4,0,0)
def skirt(m,mat,w,d,L,y=-4,split=0):
    for i,(x,z,ry,ww) in enumerate(((-w/4-split,-d/2,0,w/2),(w/4+split,-d/2,0,w/2),(-w/2,0,90,d),(w/2,0,-90,d),(-w/4,d/2,180,w/2),(w/4,d/2,180,w/2))): m.bone(f'hem{i}','body',(x,y,z),(-7,ry,0)).box(-ww/2,0,-1,ww,L,2,mat)
def maren():
    K={'H':('c8432e',0),'h':('f07a55',0),'S':('f3d3bd',0),'D':('d3a58c',0),'B':('9c2f20',0),'W':('ffffff',0),'I':('2fc9b0',1),'P':('0c3a36',0),'L':('3f1d1a',0),'M':('b5605a',0),'F':('dd9a7c',0)}
    art=('HhHHhHHhHHhH','HHhHSSSSHHhH','HhSSSSSSSSHH','HSBBSSSSBBSH','HSSSSSSSSSSH','SLLLLSSLLLLS','SWIPWSSWPIWS','SDWWDSSDWWDS','SFSFSDDSFSFS','SSSSSSSSSSSS','SSSSMMMMSSSS','DSSSSSSSSSSD')
    m=Model('maren',fighter_paint(dict(skin=(G('c99a80','e0b79f','f3d3bd','fbe5d6'),6),hair=(G('8f2a1c','b83a27','dc563b','f58a63'),5),coat=(G('0c4a4c','12666a','1a8288','35a4a6'),7),trim=(G('6a4a18','9a6f24','c9993a','f0cc70'),4),vest=(G('e6ddc8','f4eede','fffaf0'),5),pants=(G('2a2430','3a3242','4b4156'),7),boot=(G('3a2417','533521','6d482e'),4),cuff=(G('9a6f24','c9993a'),3),
        band=(G('9a6f24','c9993a','f0cc70'),4),bronze=(G('5a3a14','86591f','b57f30','dcab55','f7da94'),6),pole=(G('2c1a10','432a1a','5a3a24'),4),maw=(G('4a1214','6a1c1e'),3),teeth=(G('ffffff','ffffff'),3)),(),pixels(art,K),0,91))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-30,0)); b.box(-6.5,-3,-4,13,6,8,'coat').box(-7,-5,-4.5,14,3,9,'trim'); skirt(m,'coat',13,9,19,-3,1)
    c=m.bone('chest','body',(0,-4,0)); c.box(-6,-9,-3.5,12,10,7,'coat').box(-8,-19,-4.5,16,11,9,'coat').box(-2.5,-18,-5,5,17,1,'vest').box(-8.5,-20.5,-5,17,3,10,'trim').box(-4.5,-22,-4,9,3,8,'coat')
    n=m.bone('neck','chest',(0,-19,0)); n.box(-2.5,-5,-2.5,5,6,5,'skin')
    h=m.bone('head','neck',(0,-4,-.5)); h.box(-6,-12,-6,12,12,12,'face').box(-6.5,-13.5,-6.3,13,4,13,'hair').box(-6.5,-10,-1,13,10,7.6,'hair').box(-7,-10,-6.4,2,9,6,'hair').box(5,-10,-6.4,2,9,6,'hair').box(-4,-15,-3,8,2,8,'hair')
    m.bone('maw','head',(0,-1.6,-6)).box(-2,-1.4,-.5,4,2,1,'maw'); seg(m,'braid','head',(0,-4,6),(14,0,0),5,34,7,'hair',.93)
    limbs(m,(10.5,-16),(3.6,0),(6,11,6,11,5),(7,14,6,16,11),'coat',hand='skin')
    # A bell, on a stick, in the wrong hands
    w=m.bone('weapon','fist_r',(0,3,0),(0,0,0)); w.box(-1,-1,-26,2,2,46,'pole').box(-2,-2,18,4,4,3,'bronze'); g=m.bone('bell','weapon',(0,0,-28)); g.box(-5,-12,-5,10,5,10,'bronze').box(-6,-8,-6,12,9,12,'bronze').box(-7,0,-7,14,4,14,'bronze').box(-8,4,-8,16,3,16,'bronze').box(-2,7,-2,4,4,4,'trim').box(-2,-15,-2,4,4,4,'trim'); return m
def juno():
    K={'H':('aeb6c6',0),'h':('e8edf6',0),'S':('7a4a32',0),'D':('5a3322',0),'B':('d8dfec',0),'W':('ffffff',0),'I':('ffc83a',1),'P':('3a2408',0),'L':('24120c',0),'M':('a8574a',0),'G':('ffd45a',1)}
    art=('HHhHHhHHhHHh','HhHHhHHhHHhH','HHhHHhHHhHHH','hHHhHHhHHhHH','SBBBSSSSBBBS','SSSSSGGSSSSS','SLLLLSSLLLLS','SWPIWSSWIPWS','SDWWDSSDWWDS','SSSSSDDSSSSS','SSSSMMMMSSSS','DSSSSSSSSSSD')
    m=Model('juno',fighter_paint(dict(skin=(G('4e2c1d','663c29','7f4e36','9a6548'),6),hair=(G('8d96a8','b0b9ca','d3dae8','f6f9ff'),5),robe=(G('b06a0a','d98a14','f5ab28','ffcf62'),8),under=(G('4a1440','661f58','842c72'),6),trim=(G('4a1440','6a225c','94357f'),4),pants=(G('4a1440','661f58','842c72'),7),boot=(G('e0d8cc','f2ece2'),4),cuff=(G('94357f','b04a98'),3),band=(G('661f58','94357f'),4),
        needle=(G('aab4c8','d6deee','ffffff'),4),thread=(G('ffc83a','ffe48a','fff6cc'),3),maw=(G('3a0f12','561a1c'),3)),('thread',),pixels(art,K),0,97))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-30,0)); b.box(-6,-3,-4,12,6,8,'robe').box(-7,-7,-5,14,5,10,'trim'); skirt(m,'robe',13,9,25,-3); b.box(-3,-6,4.5,6,6,3,'trim')
    c=m.bone('chest','body',(0,-5,0)); c.box(-5.5,-8,-3.5,11,9,7,'robe').box(-7.5,-18,-4.5,15,11,9,'robe').box(-1.5,-18,-5,3,12,1,'under').box(-6,-20,-4,12,3,8,'under')
    for q in(1,-1): c.box(q*3.5-1.5,-18.5,-5.3,3,12,1,'trim')
    for i,(x,y,rz) in enumerate(((-13,-24,-34),(-7,-31,-13),(7,-31,13),(13,-24,34))): nb=m.bone(f'needle{i}','chest',(x,y,9),(8,0,rz)); nb.box(-1,-12,-1,2,22,2,'needle').box(-.5,-17,-.5,1,5,1,'needle').box(-1.5,6,-1.5,3,2,3,'thread')
    n=m.bone('neck','chest',(0,-18,0)); n.box(-2.5,-5,-2.5,5,6,5,'skin')
    h=m.bone('head','neck',(0,-4,-.5)); h.box(-6,-12,-6,12,12,12,'face').box(-7,-14,-6.8,14,5,14,'hair').box(-7,-10,-3,14,12,10,'hair').box(-7.5,-9,-6.5,2,10,8,'hair').box(5.5,-9,-6.5,2,10,8,'hair').box(5.8,-15,-4,3,3,3,'thread'); m.bone('maw','head',(0,-1,-6)).box(-1.5,-1.2,-.5,3,2,1,'maw')
    limbs(m,(9.5,-15),(3.4,0),(6,11,6,11,5),(6,14,5,16,10),'robe',hand='skin')
    for s_ in 'lr': m.bone('sleeve_'+s_,'fore_'+s_,(0,3,0)).box(-4.5,0,-4.5,9,9,9,'robe').box(-5,7,-3,10,3,11,'trim')
    return m
def orrin():
    K={'H':('8a4a22',0),'h':('d98a4a',0),'S':('b9805f',0),'D':('8f5d42',0),'B':('a35a28',0),'W':('ffffff',0),'I':('ff7a1c',1),'P':('2a0e04',0),'L':('3a1c10',0),'c':('6a3a1c',0)}
    art=('SSSSSSSSSSSS','SSSSSSSSSSSS','SDSSSSSSSSDS','SBBBSSSSBBBS','SBBBBDDBBBBS','SLLLLDDLLLLS','SWIPWSSWPIWS','DDWDSDDSDWDD','HhHDDSSDDHhH','hHHhHHhHHHhH','HHhLLLLLLhHH','hHHhHHhHHhHh')
    m=Model('orrin',fighter_paint(dict(skin=(G('8a5a40','a87154','c08a69','d8a684'),7),hair=(G('6e3514','96501f','c4722f','ec9d56'),4),suit=(G('2f3340','3f4454','525869'),8),apron=(G('3c2214','573421','74492f','91613f'),7),iron=(G('17181d','26282f','383b45','555965'),5),fire=(G('ff4a0c','ff8a1c','ffc940','fff3b0'),2.2),pants=(G('2f3340','3f4454','525869'),7),boot=(G('17181d','26282f','383b45'),4),cuff=(G('96501f','c4722f'),3),band=(G('96501f','c4722f','ec9d56'),4),
        lens=(G('58e0c8','b8fff0'),3),maw=(G('3a0f0a','561a10'),3)),('fire','lens'),pixels(art,K),0,103))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-25,0)); b.box(-9.5,-4,-6,19,8,12,'suit').box(-10,-6,-6.5,20,3,13,'apron').box(-8,-3,-7.5,16,17,2,'apron')
    c=m.bone('chest','body',(0,-5,0)); c.box(-10.5,-9,-7,21,10,14,'suit').box(-12.5,-21,-7.5,25,13,15,'suit').box(-9,-20,-9.5,18,20,3,'apron').box(-7,-18,-11,14,13,3,'iron').box(-5.5,-16.5,-11.4,11,10,1,'fire').box(-6,-24,-5,12,4,10,'suit')
    for i in range(4): c.box(-5+i*3,-17,-12,1,11,1,'iron')
    for q in(1,-1): m.bone(f'pipe{q}','chest',(q*7,-18,7),(-14,0,q*10)).box(-2.5,-14,-1,5,18,5,'iron').box(-3,-16,-1.5,6,3,6,'band')
    n=m.bone('neck','chest',(0,-21,-1)); n.box(-4,-4,-4,8,5,8,'skin')
    h=m.bone('head','neck',(0,-3,-.5)); h.box(-6,-12,-6,12,12,12,'face').box(-7,-7,-1,1,4,3,'skin').box(6,-7,-1,1,4,3,'skin').box(-6.5,-11.5,-6.6,13,2,13,'apron')
    for q in(1,-1): h.box(q*3-2.5,-13,-8,5,4,2,'band').box(q*3-1.5,-12,-8.4,3,2,1,'lens')
    j=m.bone('beard','head',(0,-3,-5.5),(-4,0,0)); j.box(-6.5,-1,-2,13,6,8,'hair').box(-5,4,-2.5,10,6,6,'hair').box(-3,9,-2,6,5,4,'hair').box(-1.5,13,-1.5,3,3,3,'band')
    m.bone('maw','head',(0,-2,-6)).box(-3,-1,-2,6,2,2,'maw'); limbs(m,(15.5,-17),(5,0),(9,10,10,11,9),(9,11,8,14,13),'suit',band='iron',hand='iron'); return m
def uninvited():
    """Hermit crab. The shell was somebody's front door, and most of the porch."""
    m=Model('uninvited',flat(dict(shell=(G('8d84a8','b0a7cc','d2cbe6','f0ecfa'),8),pale=(G('c9c0dd','e6e0f2','ffffff'),6),dark=(G('2a2238','40355a'),4),eye=(G('ff2a6a','ff7aa8','ffd0e0'),3),door=(G('14406a','1d5a92','2b78ba'),9),frame=(G('d8d2c4','f0ebdf','ffffff'),6),brass=(G('a8781c','e0ac3a','ffe08a'),3),roof=(G('6a2a22','8c3a2e','ad5040'),5),lamp=(G('ffd860','fff4c0'),2),mat=(G('5a4a2a','77643c'),3)),('eye','lamp')))
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-16,0)); b.box(-14,-7,-16,28,12,26,'shell').box(-11,-10,-13,22,4,18,'pale').box(-8,1,-18,16,4,4,'dark')
    for i in range(5): b.box(-7+i*3,3,-19,2,4,2,'pale')
    for q in(1,-1): e=m.bone(f'stalk{q}','body',(q*6,-9,-12),(-14,0,q*10)); e.box(-1.5,-13,-1.5,3,14,3,'shell').box(-3,-18,-3,6,6,6,'eye').box(-1,-17,-3.6,2,4,1,'dark')
    d=m.bone('house','body',(0,-8,8),(-10,0,0)); d.box(-15,-46,-3,30,48,8,'frame').box(-11,-41,-4.5,22,42,3,'door').box(-8,-37,-5.2,7,14,1,'frame').box(1,-37,-5.2,7,14,1,'frame').box(-8,-18,-5.2,16,14,1,'frame').box(7,-21,-6.5,3,3,3,'brass').box(-1.5,-25,-6.2,3,4,2,'brass').box(-18,-50,-8,36,5,16,'roof').box(-13,-54,-7,26,5,13,'roof').box(-7,-58,-6,14,5,10,'roof').box(-15,-44,5,30,46,8,'roof').box(16,-38,-7,4,7,4,'lamp')
    for n,q in(('l',1),('r',-1)):
        a=m.bone('arm_'+n,'body',(q*14,-1,-12),(0,q*-30,0)); a.box(-4,-4,-16,8,8,18,'shell'); k=m.bone('claw_'+n,'arm_'+n,(0,0,-16),(0,q*42,0)); k.box(-7,-6,-14,14,12,15,'shell').box(-7,-5,-27,5,10,14,'pale'); m.bone('pinch_'+n,'claw_'+n,(3,0,-13)).box(-1,-5,-14,5,10,15,'pale')
        for i in range(3): l=m.bone(f'leg_{n}{i}','body',(q*13,2,-6+i*8),(0,(i-1)*-24*q,q*-28)); l.box(-1 if q>0 else -15,-2,-2,16,4,4,'shell'); m.bone(f'tip_{n}{i}',f'leg_{n}{i}',(q*15,0,0),(0,0,q*96)).box(-1 if q>0 else -17,-1.5,-1.5,18,3,3,'pale')
    return m
CREATURES+=[maren(),juno(),orrin(),uninvited()]
# ---- the two rivals behind the Race Button: part dinosaur, all legs
def runner_body(m,number):
    m.bone('main',None,(0,24,0)); b=m.bone('body','main',(0,-31,0)); b.box(-6,-3,-4,12,7,8,'shorts').box(-6.5,-5,-4.5,13,3,9,'trim')
    c=m.bone('chest','body',(0,-4,0)); c.box(-5.5,-9,-3.5,11,10,7,'kit').box(-7.5,-18,-4.5,15,10,9,'kit').box(-8,-19,-4.8,16,2,10,'trim').box(-4,-15,-5,8,7,1,'bib').box(-4,-15,4,8,7,1,'bib')
    for z in(-5.4,4.6):
        for x,y,w,h in number: c.box(x if z<0 else -x-w,y,z,w,h,1,'ink')
    m.bone('neck','chest',(0,-18,0)).box(-2.5,-5,-2.5,5,6,5,'skin')
    h=m.bone('head','neck',(0,-4,-.5)); h.box(-6,-12,-6,12,12,12,'face'); m.bone('maw','head',(0,-1.4,-6)).box(-2,-1.6,-.5,4,2,1,'maw').box(-1.5,-1.8,-.7,3,1,1,'teeth'); return h
def tail(m,w,L,n,mat,fan=None):
    par,at,r='body',(0,-1,3.5),(-24,0,0)
    for i in range(n):
        b=m.bone(f'tail{i}',par,at,r); s=max(2,round(w*(1-i/(n+1)))); b.box(-s/2,-s/2,-1,s,s,round(L/n)+2,mat if i%2==0 or fan else mat+'2')
        if fan: 
            for q in(1,-1): b.box(q*s/2-(0 if q>0 else 3+i),-1,1,3+i,1,round(L/n),fan)
        par,at,r=f'tail{i}',(0,0,L/n),(5,0,0)
def pepper():
    K={'H':('b01e78',0),'h':('f05ab8',0),'S':('6e4028',0),'D':('4e2b1a',0),'B':('8a1660',0),'W':('ffffff',0),'I':('ff9a2a',1),'P':('2a0e04',0),'L':('20100a',0),'M':('9a4a40',0),'F':('ff9a2a',0)}
    art=('HhHHhHHhHHhH','HSSSSSSSSSSH','SSSSSSSSSSSS','SBBBSSSSBBBS','SSSSSSSSSSSS','SLLLLSSLLLLS','SWIPWSSWPIWS','SWIPWSSWPIWS','FFSSSDDSSSFF','SSSSSSSSSSSS','SSSMMMMMMSSS','DSSSSSSSSSSD')
    m=Model('pepper',fighter_paint(dict(skin=(G('4a2918','613722','7a4a30','93603f'),6),hair=(G('7a1254','a81c74','d83a9c','ff78c8'),4),kit=(G('0e1a3c','162858','20397a','2e4f9e'),8),trim=(G('c85a08','ee7c14','ff9e34','ffc878'),4),shorts=(G('0e1a3c','162858','20397a'),7),pants=(G('0a1430','12214a','1b3068'),8),boot=(G('d8dde8','f2f5fb'),4),cuff=(G('c85a08','ee7c14','ff9e34'),3),band=(G('c85a08','ee7c14','ff9e34'),4),bib=(G('f2f2ee','ffffff'),5),ink=(G('101018','1c1c28'),3),
        plume=(G('8a3408','c4560e','f07c1c','ffa648'),4),fan=(G('ffb84a','ffd98a','fff0c4'),3),maw=(G('3a0f12','6a1c20'),3),teeth=(G('ffffff','ffffff'),3)),(),pixels(art,K),0,113))
    h=runner_body(m,((-2.5,-14,5,1),(1.5,-13,1,4))); h.box(-6.5,-13.5,-6,13,4,12.6,'hair').box(-6.5,-10,0,13,7,6.6,'hair').box(-7,-10.5,-6.6,14,1,13,'trim')
    for q in(1,-1): p=m.bone(f'puff{q}','head',(q*6.5,-13,1),(0,0,q*18)); p.box(-4.5,-8,-4.5,9,9,9,'hair').box(-3.5,-9.5,-3.5,7,12,7,'hair').box(-5.5,-6.5,-3.5,11,6,7,'hair').box(-3.5,-6.5,-5.5,7,6,11,'hair')
    for i,x in enumerate((-1.5,0,1.5)): m.bone(f'crest{i}','head',(x,-13,-3),(-24-i*6,0,x*14)).box(-1,-9,-.5,2,10,1,'plume').box(-1,-11,-.5,2,3,1,'fan')
    tail(m,7,40,5,'plume','fan'); limbs(m,(9.5,-15),(3.4,1),(5,11,5,11,5),(7,14,6,17,12)); return m
def marble():
    K={'H':('3fc79a',0),'h':('a5f5d6',0),'S':('f0c9a8',0),'D':('cf9d7c',0),'B':('2a9a76',0),'W':('ffffff',0),'I':('8a4ae0',1),'P':('1e0a3a',0),'L':('3a2030',0),'M':('b5645a',0),'c':('ff9a8a',0)}
    art=('HhHHHhHHhHHH','HHhHHhHHSHhH','HHHhHSSSSSHH','HSHBBSSSBBBH','HSSSSSSSSSSS','SLLLLSSLLLLS','SWIPWSSWPIWS','SWIPWSSWPIWS','SccSSDDSSccS','SSSSSSSSSSSS','SSSSSMMMSSSS','DSSSSSSSSSSD')
    m=Model('marble',fighter_paint(dict(skin=(G('c09274','dbb08f','f0c9a8','fbe0c8'),6),hair=(G('1f8a68','36b58c','62dcb2','aef8dc'),5),kit=(G('d9d6d2','f0eeea','ffffff'),8),trim=(G('c8443e','ea6458','ff8a7a','ffb8aa'),4),shorts=(G('c8443e','ea6458','ff8a7a'),7),pants=(G('9c302c','bd4a42','dd655a'),8),boot=(G('c8443e','ea6458','ff8a7a'),4),cuff=(G('ffffff','ffffff'),3),band=(G('c8443e','ea6458','ff8a7a'),4),bib=(G('1f3f5a','2c5678'),5),ink=(G('ffffff','ffffff'),3),
        scale=(G('155a66','1f7c8a','2fa3ae','58c8cc'),4),scale2=(G('1f7c8a','43b6bc','86dfdc'),4),fin=(G('ff8a7a','ffb8aa','ffe0d8'),3),maw=(G('4a1214','7a2428'),3),teeth=(G('ffffff','ffffff'),3)),(),pixels(art,K),0,127))
    h=runner_body(m,((-2.5,-14,5,1),(1.5,-13,1,2),(-2.5,-12,5,1),(-2.5,-11,1,2),(-2.5,-10,5,1))); h.box(-6.5,-13.5,-6.4,13,4,13,'hair').box(-6.5,-10,-1,13,9,7.6,'hair').box(-7,-10,-6.5,2,10,6,'hair')
    for q in(1,-1): m.bone(f'ear{q}','head',(q*6.5,-8,0),(0,q*-24,q*-14)).box(0 if q>0 else -7,-4,0,7,2,1,'fin').box(0 if q>0 else -9,-2,0,9,3,1,'fin').box(0 if q>0 else -6,1,0,6,2,1,'fin')
    h.box(-3,-15,2,6,4,6,'trim'); seg(m,'pony','head',(0,-13,7),(52,0,0),6,38,6,'hair',.92)
    tail(m,8,44,6,'scale'); m.bone('fluke','tail5',(0,0,7),(0,0,0)).box(-9,-1,0,18,2,5,'fin').box(-12,-.5,4,8,1,6,'fin').box(4,-.5,4,8,1,6,'fin')
    limbs(m,(9.5,-15),(3.4,1),(5,11,5,11,5),(7,14,6,17,12)); return m
CREATURES+=[pepper(),marble()]




if __name__=='__main__':
    A=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../src/main/resources/assets/extinction'); mp,tp=A+'/dino_models',A+'/textures/entity'
    os.makedirs(mp,exist_ok=True); os.makedirs(tp,exist_ok=True)
    for c in CREATURES: c.build(mp,tp); print(c.name,c.size,len(c.bones),'glow' if c.has_glow else '')
    if len(sys.argv)>1:
        S=420; sh=Image.new('RGB',(S*4,S*3))
        for i,c in enumerate(CREATURES[:11]+CREATURES[-15:-14]): sh.paste(c.preview(S),(S*(i%4),S*(i//4)))
        sh.save(sys.argv[1])
