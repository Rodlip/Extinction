"""Every sound is synthesised here: growl = noisy FM source -> formant filter -> drive -> cave reverb."""
import os, subprocess, tempfile, wave
from concurrent.futures import ThreadPoolExecutor
import numpy as np
SR=44100; rng=np.random.default_rng(66)
OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../src/main/resources/assets/extinction/sounds'); os.makedirs(OUT,exist_ok=True)
T=lambda d:np.arange(int(SR*d))/SR
def curve(t,pts): x,y=zip(*pts); return np.interp(t/t[-1],x,y)
def filt(s,fn): F=np.fft.rfft(s); f=np.fft.rfftfreq(len(s),1/SR); return np.fft.irfft(F*fn(f),len(s))
def formants(s,fs): return filt(s,lambda f:sum(g/(1+((f-c)/b)**2) for c,b,g in fs))
lp=lambda s,c,o=2:filt(s,lambda f:1/(1+(f/c)**(2*o))); hp=lambda s,c,o=2:filt(s,lambda f:1-1/(1+(f/c)**(2*o)))
def slow(n,hz): k=max(2,int(n/SR*hz)+2); return np.interp(np.linspace(0,k-1,n),np.arange(k),rng.standard_normal(k))
def reverb(s,d=1.2,mix=.3,tone=2500):
    t=T(d); ir=lp(rng.standard_normal(len(t))*np.exp(-t*5/d),tone); ir/=np.sqrt((ir**2).sum()); n=len(s)+len(ir); w=np.fft.irfft(np.fft.rfft(s,n)*np.fft.rfft(ir,n),n); return np.pad(s,(0,len(ir)))*(1-mix)+w*mix
def growl(d,f0,rough,forms,env,breath=.3,drive=3,sub=.5):
    t=T(d); f=curve(t,f0)*(1+.035*slow(len(t),18)+.05*rough*slow(len(t),60)); ph=2*np.pi*np.cumsum(f)/SR
    s=sum(np.sin(ph*k+.6*rough*np.sin(ph*.5*k))/k**.85 for k in range(1,16)); s+=sub*2*np.sin(ph*.5)
    s*=1+rough*.7*np.sin(ph*.25+2*slow(len(t),25)); s+=breath*4*rng.standard_normal(len(t))*(.6+.4*np.sin(ph))
    s=formants(s,forms); s/=np.abs(s).max(); s=np.tanh(s*drive)*curve(t,env); return s
def boom(d,f0,f1,dec,noise_=.6,tone=400):
    t=T(d); f=f1+(f0-f1)*np.exp(-t*9); s=np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-t*dec); return np.tanh(2.2*(s+noise_*lp(rng.standard_normal(len(t)),tone)*6*np.exp(-t*dec*1.5)))
def mix(*xs):
    n=max(int(o*SR)+len(x) for o,x in xs); r=np.zeros(n)
    for o,x in xs: r[int(o*SR):int(o*SR)+len(x)]+=x
    return r
def swish(d,a,b,k):
    n=rng.standard_normal(int(SR*d)); t=T(d)/d; parts=[(c,filt(n,lambda f,c=c:1/(1+((f-c)/(c*.28))**2))) for c in np.geomspace(a,b,7)]; pos=np.clip(t**k,0,1)*6
    return sum(p/np.abs(p).max()*np.clip(1-np.abs(pos-i),0,1) for i,(c,p) in enumerate(parts))*curve(T(d),[(0,0),(.25,1),(.6,.8),(1,0)])
def ring(d,fs,dec): t=T(d); return sum(np.sin(2*np.pi*f*t+i)*np.exp(-t*dec*(1+.35*i))/(1+.4*i) for i,f in enumerate(fs))*.5
def syl(d,a,b):
    t=T(d); x=t/d; f=(a+(b-a)*np.minimum(1,x*1.6))*(1+.03*np.sin(2*np.pi*22*t)); ph=2*np.pi*np.cumsum(f)/SR; s=sum(np.sin(ph*k)/k**.7 for k in range(1,22))
    lo=formants(s,[(330,90,1),(800,160,.5)]); hi=formants(s,[(300,80,.8),(2300,260,1),(3100,300,.6)]); m=np.clip(x*2.4-.25,0,1); s=lo/np.abs(lo).max()*(1-m)+hi/np.abs(hi).max()*m
    return s*curve(t,[(0,0),(.07,1),(.8,.9),(.93,.05),(1,0)])
BIG=[(110,60,1),(260,110,.9),(620,200,.5),(1500,500,.18)]; MID=[(300,120,1),(800,250,.8),(1900,500,.4)]; SM=[(900,350,1),(2200,600,.8),(4200,900,.4)]
E1=[(0,0),(.08,.9),(.3,1),(.7,.8),(1,0)]; HIT=[(0,0),(.04,1),(.3,.7),(1,0)]
t4=T(4.6); t35=T(3.6)
S=dict(
 rex_roar=lambda:reverb(growl(2.4,[(0,70),(.2,125),(.6,105),(1,48)],1,BIG,E1,.35,4),1.4,.3),
 omega_roar=lambda:reverb(mix((0,growl(3.6,[(0,45),(.18,92),(.6,74),(1,30)],1.2,BIG,E1,.45,6,.9)),(.1,.55*growl(3.3,[(0,160),(.25,330),(.7,250),(1,110)],1.2,MID,E1,.5,5)),(0,.7*boom(2.5,80,28,1.4))),2.4,.38),
 raptor_screech=lambda:reverb(growl(.95,[(0,500),(.2,1150),(.6,900),(1,420)],.9,SM,E1,.35,3,.2),.7,.2,5000),
 raptor_call=lambda:reverb(mix(*[(i*.13,growl(.11,[(0,620+60*i),(1,980)],.4,SM,HIT,.15,2,.2)) for i in range(4)]),.5,.2,5000),
 dino_grunt=lambda:reverb(growl(.8,[(0,95),(.3,125),(1,70)],.8,[(180,90,1),(480,160,.6),(1100,300,.2)],E1,.3,2.5),.6,.18),
 dino_hurt=lambda:growl(.5,[(0,210),(.2,290),(1,130)],1,MID,HIT,.35,3),
 dino_death=lambda:reverb(growl(1.8,[(0,190),(.2,230),(1,45)],1,BIG,[(0,0),(.05,1),(.5,.7),(1,0)],.35,3),1,.3),
 trike_bellow=lambda:reverb(growl(1.6,[(0,85),(.25,150),(.7,140),(1,80)],.6,[(230,90,1),(560,140,.7),(1200,300,.2)],E1,.2,3),1,.25),
 ptera_cry=lambda:reverb(growl(.9,[(0,900),(.3,1500),(.5,1250),(1,700)],.6,SM,E1,.25,2.5,.1),.9,.28,6000),
 dodo_call=lambda:reverb(mix((0,growl(.22,[(0,330),(.4,470),(1,300)],.3,[(520,160,1),(1150,260,.7),(2300,500,.3)],HIT,.12,2.5,.3)),(.27,growl(.34,[(0,360),(.3,560),(1,250)],.35,[(520,160,1),(1150,260,.7),(2300,500,.3)],HIT,.12,2.5,.3))),.5,.15,4500),
 brood_roar=lambda:reverb(mix((0,growl(2.1,[(0,260),(.15,720),(.6,560),(1,190)],1.1,[(500,200,1),(1300,400,.9),(3000,700,.4)],E1,.4,4,.4)),(0,.6*growl(2.1,[(0,90),(.2,150),(1,60)],1,BIG,E1,.3,4))),1.3,.3,4500),
 stone_roar=lambda:reverb(mix((0,growl(2.6,[(0,38),(.3,72),(.7,60),(1,30)],1.2,[(90,50,1),(210,80,.8),(480,150,.3)],E1,.5,5,1)),(0,.35*lp(rng.standard_normal(int(SR*2.4))*(np.abs(slow(int(SR*2.4),30))>1.1),900)*6)),1.6,.3,1800),
 sky_scream=lambda:reverb(mix((0,growl(2.5,[(0,700),(.15,1750),(.5,1500),(1,520)],.8,SM,E1,.4,4,.3)),(.05,.6*growl(2.4,[(0,180),(.2,350),(1,130)],1.1,MID,E1,.4,4))),2,.38,6000),
 giant_roar=lambda:reverb(mix((0,growl(2.8,[(0,95),(.12,190),(.45,175),(.75,150),(1,70)],1.15,[(420,130,1),(900,220,.9),(2300,500,.45),(130,70,.8)],[(0,0),(.05,1),(.6,.95),(1,0)],.45,5,.7)),(.02,.5*growl(2.6,[(0,60),(.2,96),(1,38)],1.2,BIG,E1,.4,5,.9)),(0,.5*boom(1.4,90,32,3))),1.7,.32,3500),
 giant_grunt=lambda:reverb(growl(.62,[(0,110),(.25,150),(1,72)],.8,[(380,120,1),(820,200,.7),(2100,450,.25)],[(0,0),(.08,1),(.45,.7),(1,0)],.35,3.5,.6),.6,.2),
 giant_hurt=lambda:reverb(growl(.55,[(0,150),(.2,225),(1,95)],1,[(520,150,1),(1100,250,.8),(2500,500,.3)],HIT,.4,4,.5),.5,.18),
 slam=lambda:reverb(mix((0,boom(1.3,120,32,3.5,1.,700)),(.02,.5*hp(rng.standard_normal(int(SR*.6)),700)*np.exp(-T(.6)*9)*.5)),1.1,.25),
 stomp=lambda:boom(.55,85,34,8,.6,260),
 venom_spit=lambda:hp(rng.standard_normal(int(SR*.35)),1200)*curve(T(.35),HIT)*(.6+.4*np.sin(2*np.pi*55*T(.35))),
 summon=lambda:reverb(mix((0,sum(np.sin(2*np.pi*f*T(3.4)*(1+.01*np.sin(2*np.pi*.7*T(3.4))))/k for k,f in enumerate((55,82.4,110,164.8,233),1))*curve(T(3.4),[(0,0),(.7,1),(.86,1),(1,0)])*.5),(2.7,boom(1.6,110,30,2.5))),1.8,.35),
 ability=lambda:reverb(mix((0,sum(np.sin(2*np.pi*f*T(.8))/k for k,f in enumerate((220,330,495,660),1))*curve(T(.8),HIT)*.5),(0,.6*boom(.6,190,60,6))),.9,.35,5000),
 meteor_charge=lambda:reverb((sum(np.sin(2*np.pi*np.cumsum(f*2**(t35/3.6*1.6)*(1+.004*np.sin(2*np.pi*(5+k)*t35)))/SR)/k**.7 for k,f in enumerate((41.2,61.7,82.4,123.5,185,247,370),1))*.4+lp(rng.standard_normal(len(t35)),900)*2.2*(t35/3.6)**2)*curve(t35,[(0,0),(.2,.4),(.96,1),(1,0)]),1.6,.32,4000),
 meteor_beam=lambda:reverb(mix((0,boom(2.2,900,55,2.2,.5,3000)),(0,growl(2.2,[(0,1400),(.1,220),(1,60)],.5,MID,[(0,1),(.3,.7),(1,0)],.4,3))),2,.4,5000),
 meteor_fall=lambda:(growl(4.6,[(0,950),(.5,420),(1,95)],.7,[(200,120,.9),(700,300,.8),(1700,700,.5)],[(0,0),(.6,.45),(.97,1),(1,.8)],.7,3)+lp(rng.standard_normal(len(t4)),500)*5*(t4/4.6)**2),
 slash=lambda:reverb(mix((0,swish(.26,1500,5200,.9)),(.05,.5*ring(.7,(2350,3710,5230,7440),7)),(.06,.55*boom(.22,300,90,14,.8,1500))),.5,.16,8000),
 sheathe=lambda:reverb(mix((0,.8*swish(1.05,2600,6200,.35)),(.02,.35*ring(1.1,(3120,4480,6900),3.2)*curve(T(1.1),[(0,.2),(.8,1),(1,0)]))),.8,.25,9000),
 sever=lambda:reverb(mix((0,1.2*boom(2.6,170,24,1.5,1.,1200)),(0,.9*swish(.5,900,7000,1.)),(.02,.55*ring(2.4,(1480,2230,3370,5010,6630),1.9)),(.07,.6*swish(.35,3000,900,1.)),(.16,.5*boom(1.6,70,20,2.2,.9,300))),2.2,.36,6000),
 button=lambda:mix((0,hp(rng.standard_normal(int(SR*.03)),1500)*np.exp(-T(.03)*160)*1.6),(0,boom(.35,240,70,16,.4,900)),(.09,.5*np.sign(np.sin(2*np.pi*196*T(.55)))*curve(T(.55),[(0,0),(.05,1),(.8,1),(1,0)])*.5),(.09,.35*np.sign(np.sin(2*np.pi*147*T(.55)))*curve(T(.55),[(0,0),(.05,1),(.8,1),(1,0)])*.5)),
 # A fight: knuckles on a jaw, two auras, a vanishing act, and the place it happens in giving out
 punch=lambda:reverb(mix((0,boom(.34,260,58,13,1.3,2600)),(0,.8*hp(rng.standard_normal(int(SR*.07)),900)*np.exp(-T(.07)*55)),(.012,.45*boom(.5,120,38,8,.5,300))),.45,.16,3500),
 aura=lambda:reverb((growl(2.6,[(0,60),(.15,150),(.6,120),(1,95)],.5,[(240,120,1),(900,400,.6),(2600,900,.5)],[(0,0),(.05,1),(.6,.7),(1,0)],.9,2.5,.6)+.8*lp(hp(rng.standard_normal(int(SR*2.6)),400),3800)*(.6+.4*np.sin(2*np.pi*21*T(2.6)))*curve(T(2.6),[(0,0),(.05,1),(.5,.6),(1,0)])),1,.25,5000),
 blink=lambda:reverb(mix((0,.8*swish(.16,1800,9000,.8)),(.02,.5*np.sin(2*np.pi*np.cumsum(np.linspace(2600,700,int(SR*.13)))/SR)*np.exp(-T(.13)*18))),.35,.2,9000),
 ki=lambda:reverb(mix((0,.8*np.tanh(3*np.sin(2*np.pi*np.cumsum(180+1500*np.exp(-T(.55)*9))/SR))*np.exp(-T(.55)*6)),(0,.6*boom(.4,300,80,10,.8,2000))),.6,.2,5000),
 fists=lambda:reverb(mix((0,1.4*boom(3.2,210,24,1.3,1.2,2200)),(0,1.1*hp(rng.standard_normal(int(SR*.5)),700)*np.exp(-T(.5)*11)),(.03,.5*ring(2.6,(196,293,440,659),1.6)),(.32,.7*boom(2.4,70,22,1.6,.8,260))),2.6,.38,3000),
 glass=lambda:reverb(mix((0,1.1*boom(1.8,140,30,2.4,1.,900)),(0,.9*hp(rng.standard_normal(int(SR*.35)),2500)*np.exp(-T(.35)*14)),*[(o,g*ring(d,(f,f*1.51,f*2.33,f*3.17),9/d)) for o,g,d,f in[(float(rng.uniform(0,1.5)**1.3),float(rng.uniform(.10,.34)),float(rng.uniform(.3,1.1)),float(rng.uniform(1400,5200))) for _ in range(46)]]),2.2,.34,9000),
 # A day at the races: a few thousand throats, two pairs of feet, the gate, and that moment when everything else goes quiet
 crowd=lambda:reverb(sum(formants(rng.standard_normal(int(SR*6))*(1+.5*slow(int(SR*6),3+k)),[(480+130*k,120,1),(1150+190*k,260,.6),(2500,700,.18)])/(1+.3*k) for k in range(4))*curve(T(6),[(0,0),(.12,.8),(.35,.65),(.6,1),(1,0)]),1.4,.35,4500),
 strides=lambda:mix(*[(i*.155,(1 if i%2 else .8)*mix((0,boom(.13,150,60,30,.9,900)),(0,.35*hp(rng.standard_normal(int(SR*.05)),1500)*np.exp(-T(.05)*70)))) for i in range(12)]),
 gate=lambda:reverb(mix((0,.5*np.sign(np.sin(2*np.pi*620*T(.7)))*curve(T(.7),[(0,0),(.03,1),(.9,1),(1,0)])*.4),(.02,boom(.4,260,80,12,1.2,2500)),(.06,.6*ring(.5,(820,1290,2110),10))),.9,.25,6000),
 zone=lambda:reverb(mix((0,sum(np.sin(2*np.pi*np.cumsum(f*(1+.5*(T(1.1)/1.1)**3))/SR)/k**.6 for k,f in enumerate((98,147,196,294,392,588),1))*curve(T(1.1),[(0,0),(.9,1),(1,0)])*.45),(0,.5*swish(1.1,300,7000,2.2)),(1.08,1.4*boom(2.4,190,30,1.7,1.,1500)),(1.08,.5*ring(2.6,(392,588,784,1176),1.5))),2.2,.38,6000),
 wave=lambda:reverb(lp(rng.standard_normal(int(SR*4)),2600)*curve(T(4),[(0,0),(.3,.6),(.42,1),(.6,.55),(1,0)])*(1+.3*slow(int(SR*4),6))+.7*lp(rng.standard_normal(int(SR*4)),160)*5*curve(T(4),[(0,0),(.35,1),(1,0)]),1.4,.3,5000),
 # "gleep": a rubbery vowel sliding from ooh to eee, shut off by the lips
 gleep=lambda:reverb(mix(*[(o,g*syl(d,a,b)) for o,d,a,b,g in((0,.30,190,330,1),(.38,.34,230,300,1),(1.02,.20,300,420,.7))]),.5,.16,6000),
 galaxies=lambda:reverb(sum(np.sin(2*np.pi*np.cumsum(f*2**(T(6.4)/6.4*o)*(1+.006*np.sin(2*np.pi*(.3+.13*k)*T(6.4)+k)))/SR)/k**.55 for k,(f,o) in enumerate(((55,.6),(82.5,.6),(110,1),(164.8,1),(220,1.5),(277.2,1.5),(329.6,2),(554.4,2)),1))*curve(T(6.4),[(0,0),(.25,.5),(.85,1),(.97,1),(1,0)])*.4+lp(rng.standard_normal(int(SR*6.4)),1400)*2.5*(T(6.4)/6.4)**3,2.4,.42,6000),
 cosmic_impact=lambda:reverb(mix((0,1.5*boom(7.5,190,17,.5,1.,1100)),(0,.9*hp(rng.standard_normal(int(SR*1.6)),260)*np.exp(-T(1.6)*4)),(.5,boom(6,70,16,.55,.9,240)),(1.6,.8*boom(5.5,52,15,.6,.8,200)),(.1,.45*sum(np.sin(2*np.pi*f*T(6)*(1-.05*T(6)/6)) for f in(41.2,61.7,82.4,164.8,247))*np.exp(-T(6)*.6)*.5),(1.2,.4*lp(rng.standard_normal(int(SR*6)),300)*4*np.exp(-T(6)*.6))),4,.42,2400),
 meteor_impact=lambda:reverb(mix((0,1.3*boom(5.5,150,20,.75,1.,900)),(0,.9*hp(rng.standard_normal(int(SR*1.2)),300)*np.exp(-T(1.2)*5)),(.35,.7*boom(4.5,60,18,.8,.8,260)),(.9,.4*lp(rng.standard_normal(int(SR*4.5)),320)*4*np.exp(-T(4.5)*.8))),3.2,.4,2200))
def go(k):
    s=S[k](); s=hp(s,22); s=s/np.abs(s).max()*.93; n=int(SR*.02); s[-n:]*=np.linspace(1,0,n)
    with tempfile.NamedTemporaryFile(suffix='.wav') as f:
        with wave.open(f.name,'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((s*32767).astype('<i2').tobytes())
        subprocess.run(['oggenc','-Q','-q','4','-o',f'{OUT}/{k}.ogg',f.name],check=True)
    return f'{k} {len(s)/SR:.1f}s'
import sys
for k in sys.argv[1:] or S: print(go(k),end=' | ')
