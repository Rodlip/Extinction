"""Item/block/armor textures, client JSON, data pack JSON and structures."""
import os, json, math, gzip, struct, random
import numpy as np
from PIL import Image
from rig import noise, ramp, hexc
import dinos
R=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../src/main/resources'); A=R+'/assets/extinction'; D=R+'/data/extinction'; NS='extinction:'; MC='minecraft:'
def w(path,obj):
    os.makedirs(os.path.dirname(path),exist_ok=True); json.dump(obj,open(path,'w'),indent=1)
def save(im,path): os.makedirs(os.path.dirname(path),exist_ok=True); im.save(path)
TIERS=['amber','cretacite','pyrolite','iridium']
PAL=dict(amber=['5e2606','9c4a0a','d9790f','f7a823','ffd866','fff3b8'],cretacite=['10302b','1b5548','2a8468','43b88a','86e6b4','d6ffe6'],pyrolite=['3a0a0a','7a1410','c22a12','f2591a','ffa040','ffe39a'],iridium=['23264a','3f4685','6a78bf','9fb2e8','d3e2ff','ffffff'])
MAT=dict(amber='amber',cretacite='cretacite_ingot',pyrolite='pyrolite_ingot',iridium='iridium_ingot')
TEMPLATE=dict(cretacite='broodmother_claw',pyrolite='titan_plate',iridium='storm_core')
BOSSES=['broodmother','stonehide','skytyrant','omega_rex','red_giant']; TOTEMS=dict(broodmother='brood_totem',stonehide='titan_totem',skytyrant='storm_totem',omega_rex='extinction_totem')
WILD=['velociraptor','dilophosaurus','tyrannosaurus','triceratops','stegosaurus','brachiosaurus','pteranodon','dodo']
HANDLE=['2a1a10','4a2f1c','6e4a2c','916741']
# saddles, easiest to hardest; each recipe leans on the next stage of the boss progression
SADDLES=dict(stegosaurus=(['LLL','BLB'],{}),triceratops=(['LLL','ALA','B B'],dict(A='amber')),velociraptor=(['LAL','CLC','C C'],dict(A='amber_block',C='raptor_claw')),
 dilophosaurus=(['LTL','XLX','B B'],dict(T='broodmother_claw',X='cretacite_ingot')),brachiosaurus=(['LLL','XTX','B B'],dict(T='broodmother_claw',X='cretacite_block')),
 pteranodon=(['FTF','XLX','B B'],dict(T='titan_plate',X='pyrolite_ingot',F='minecraft:feather')),tyrannosaurus=(['LSL','XLX','T T'],dict(S='storm_core',X='iridium_block',T='titan_plate')))
sheet=[]
class Sprite:
    def __init__(s,n=16): s.n=n; s.a=np.zeros((n,n,4),np.uint8)
    def put(s,x,y,c):
        if 0<=x<s.n and 0<=y<s.n: s.a[y,x]=[*hexc(c),255]
    def outline(s,dark='140d0c',k=.38):
        f=s.a[...,3]>0; o=s.a.copy()
        for y in range(s.n):
            for x in range(s.n):
                if not f[y,x]:
                    nb=[s.a[y+dy,x+dx,:3] for dx,dy in((1,0),(-1,0),(0,1),(0,-1)) if 0<=x+dx<s.n and 0<=y+dy<s.n and f[y+dy,x+dx]]
                    if nb: o[y,x]=[*(np.mean(nb,0)*k),255]
        s.a=o; return s
    def save(s,name,path='item'):
        im=Image.fromarray(s.a); save(im,f'{A}/textures/{path}/{name}.png'); sheet.append(im); return s
def ascii_sprite(rows,cmap):
    s=Sprite(len(rows))
    for y,r in enumerate(rows):
        for x,c in enumerate(r):
            if c in cmap: s.put(x,y,cmap[c])
    return s
def tool(kind,p,t):
    s=Sprite(); H=HANDLE if t<3 else ['1a1c30','2c3050','474d78','6a72a4']
    def handle(x0,y0,n):
        for i in range(n): s.put(x0-i,y0+i,H[3 if i%3 else 2]); s.put(x0-i,y0+i+1,H[1])
    if kind=='sword':
        L=9
        for i in range(L):
            x,y=14-i,1+i; s.put(x,y,p[4]); s.put(x-1,y,p[5] if i%3==0 else p[3]); s.put(x,y+1,p[2] if i%4 else p[1])
            if t>=2 and i%3==1: s.put(x-2,y,p[3])
            if t>=3 and i%3==2: s.put(x,y+2,p[2])
        for i,(x,y) in enumerate([(3,8),(4,9),(5,10),(6,11),(7,12)]): s.put(x,y,p[2 if i in(0,4) else 1])
        s.put(5,10,p[5]); handle(4,11,2); s.put(2,13,p[3])
    elif kind=='pickaxe':
        handle(10,5,9); pts=[(4,3),(5,2),(6,2),(7,2),(8,2),(9,2),(10,3),(11,3),(12,4),(12,5),(13,6),(13,7),(13,8),(13,9),(13,10),(12,11)]
        for i,(x,y) in enumerate(pts): s.put(x,y,p[4 if i%4 else 5]); s.put(x-(i>7),y+(i<=7),p[2 if i%3 else 3])
        s.put(11,4,p[1]); s.put(10,4,p[2])
    elif kind=='axe':
        handle(10,5,9)
        for y,(a,b) in enumerate([(8,10),(7,11),(6,12),(5,12),(5,10),(5,8),(6,7)]):
            for x in range(a,b+1): s.put(x,y+1,p[5 if x==a else 4 if x==a+1 else 3 if (x+y)%3 else 2])
        for x,y in((12,5),(12,6),(11,5)): s.put(x,y,p[2])
    elif kind=='shovel':
        handle(9,6,8)
        for y,(a,b) in enumerate([(11,13),(10,14),(9,14),(9,14),(9,13),(10,12)]):
            for x in range(a,b+1): s.put(x,y+1,p[5 if x-y==9 else 4 if x-y>9 else 3 if x-y>7 else 2])
    else:
        handle(10,5,9)
        for i,(x,y) in enumerate([(5,3),(6,2),(7,2),(8,2),(9,2),(10,2),(11,3),(12,4),(12,5)]): s.put(x,y,p[4 if i%3 else 5]); s.put(x,y+1,p[2])
    s.outline().save(f'{TIERS[t]}_{kind}')
ARM=dict(helmet=["","","","....345543....","...34554432...","..3455443322..","..3445433222..","..34a3aa3a22..","..34......22..","..33......22..","..32......21.."],
 chestplate=["",".33........22.","3443......2332","34443.aa.33322","34455443333222",".345a4433a222.","..3454433222..","..3454433222..","..344a43a222..","..3444333222..","..3344333221..","...33333222...","....aaaaaa...."],
 leggings=["","..aaaaaaaaaa..","..3455443322..","..3445433222..","..344333222 ..".replace(' ','2'),"..345....322..","..345....322..","..3a4....3a2..","..344....322..","..344....322..","..333....221.."],
 boots=["","","","","..34....33....","..345...332...","..345...332...","..3a4...3a2...","3445..33332...","34443.333322..","aaaaa.aaaaaa.."])
def armor(kind,p,t):
    cm={'1':p[1],'2':p[2],'3':p[3],'4':p[4],'5':p[5],'a':p[1] if t<3 else 'ffd45a'}
    rows=ARM[kind]; rows=[('.'+r+'.'*16)[:16] for r in rows]+['.'*16]*16; ascii_sprite((['.'*16]+rows)[:16],cm).outline().save(f'{TIERS[t]}_{kind}')
def blob(name,p,seed,R0=5.2,extra=None):
    s=Sprite()
    for y in range(16):
        for x in range(16):
            r=math.hypot(x-7.5,(y-8)*1.1)+noise(np.array([x,y,seed],float),2.5,seed)*4-2
            if r<R0: k=int(np.clip(2.6-(x-7.5)*.16-(y-8)*.24+noise(np.array([x,y,0.]),1.4,seed+3)*2.4-1,0,5)); s.put(x,y,p[k])
    if extra: extra(s)
    s.outline().save(name)
def ingot(name,p):
    ascii_sprite((["."*16]*4+["......55554.....","....5544444433..","..554444444332..",".5444444433322..",".4333333322211..",".3322222221111..",".322222211111...","..22211111......"]+["."*16]*8)[:16],{str(i):p[i] for i in range(6)}).outline().save(name)
def gem(name,p):
    ascii_sprite((["."*16]*2+["......5544......",".....554443.....","....55444433....","...5544a44332...","...544aa43332...","...544a433322...","...4443333222...","....33332221....","....3332221.....",".....32221......","......211......."]+["."*16]*8)[:16],{**{str(i):p[i] for i in range(6)},'a':'3b1a06'}).outline().save(name)
def totem(name,p,eye,crest):
    rows=["................","......2442......",".....345543.....",".....3e44e3.....",".....344443.....","......3t3t......","...2.334433.2...","...343455432343.".ljust(16,'.')[:16],"...33.3443.33...","......3553......","......3443......",".....334433.....",".....32..23.....","....332..233....","................","................"]
    s=ascii_sprite(rows,{**{str(i):p[i] for i in range(6)},'e':eye,'t':'fff6de'})
    for x,y in crest: s.put(x,y,p[4])
    s.outline().save(name)
def eggs(c):
    s=Sprite(); f=c.paint
    for y in range(16):
        ry=(y-8.6)/6.3; hw=5*math.sqrt(max(0,1-ry*ry))*(1-.16*(-ry if ry<0 else 0))
        for x in range(16):
            if abs(x-7.5)<hw and abs(ry)<1:
                P=np.array([[[x-7.5,(y-20),x*1.3+3.]]]); rgb,_,_=f(dict(face='west',p=P,wp=P,n=np.array([-1,(y-8)*.12*1.0,0]),w=1,h=1,bone='x',mat='skin',box=dict(o=(0,-60,0),s=(9,9,9))))
                k=1.45-.05*(x-4)-.045*(y-3); s.a[y,x]=[*np.clip(rgb[0,0]*k,0,255),255]
    s.outline().save(c.name+'_spawn_egg')
def lerp(a,b,t): return ''.join('%02x'%int(v) for v in (hexc(a)*(1-t)+hexc(b)*t))
def item_art():
    for t,n in enumerate(TIERS):
        for k in('sword','pickaxe','axe','shovel','hoe'): tool(k,PAL[n],t)
        for k in ARM: armor(k,PAL[n],t)
        if t: ingot(n+'_ingot',PAL[n]); blob('raw_'+n,PAL[n],20+t)
    gem('amber',PAL['amber'])
    blob('raw_dino_meat',['5c1420','8c2030','b83244','d9505e','f08a8c','ffc9c0'],5,5.6,lambda s:[s.put(x,y,'efe6d0') for x,y in((3,12),(2,13),(3,13),(2,12),(4,11))])
    blob('cooked_dino_meat',['3a1a0c','5a2c14','804420','a5622f','c98a4c','ecc080'],5,5.6,lambda s:[s.put(x,y,'efe6d0') for x,y in((3,12),(2,13),(3,13),(2,12),(4,11))])
    s=Sprite()
    for i in range(9):
        for d in(0,1): s.put(3+i,12-i+d,'e6dcc0' if d==0 else 'b9aa84')
    for x,y in((2,11),(2,12),(3,13),(4,13),(11,3),(12,2),(13,4),(13,3)): s.put(x,y,'f4ecd6')
    s.outline().save('dino_bone')
    def claw(name,p,big):
        s=Sprite()
        for i in range(24 if big else 18):
            a=math.pi*(1.05-.95*i/(23 if big else 17)); r=6.2 if big else 5; cx,cy=7.5,11 if big else 10.5; th=(1-i/26)*(2.6 if big else 1.9)
            for q in np.arange(-th,th+.1,.5): s.put(int(round(cx+(r+q)*math.cos(a))),int(round(cy-(r+q)*1.15*math.sin(a))),p[int(np.clip(3+q,0,5))])
        s.outline().save(name)
    claw('raptor_claw',['1c1a1b','332f30','524c4c','7a7271','a89e9a','d8cec6'],False); claw('broodmother_claw',['2a0d14','56162a','9a2350','d8437a','c8ff3a','f2ffc0'],True)
    s=Sprite()
    for y in range(16):
        for x in range(16):
            d=max(abs(x-7.5)*.95+abs(y-8)*.42,abs(y-8)*1.02)
            if d<6.4: s.put(x,y,['ffc04a','f97316','6b5a49','8d7a62','b8a686','8d7a62','54483c'][min(6,int(d))])
    s.outline().save('titan_plate')
    s=Sprite()
    for y in range(16):
        for x in range(16):
            d=math.hypot(x-7.5,y-7.5); a=math.atan2(y-7.5,x-7.5)
            if d<5.8: s.put(x,y,['ffffff','d8fbff','74e4ff','38c6ff','2f62cc','24356e'][min(5,int(d+1.1*math.sin(a*3+d)))])
    s.outline().save('storm_core')
    fr=[]
    for k in range(8):
        s=Sprite(); b=1+.16*math.sin(k/8*2*math.pi)
        for y in range(16):
            for x in range(16):
                X=(x-7.5)/6.3/b; Y=-(y-7.2)/6/b; v=(X*X+Y*Y-.62)**3-X*X*Y**3
                if v<0:
                    n=noise(np.array([x,y,1.]),2.6,3); s.put(x,y,(['fff0a0','ffb030','ff6414'] if abs(n-.5)<.09 else ['2d2325','3a2d2d','5a2a20'])[min(2,int(math.hypot(X,Y)*3))])
        fr.append(s.outline().a)
    save(Image.fromarray(np.concatenate(fr)),f'{A}/textures/item/extinction_heart.png'); w(f'{A}/textures/item/extinction_heart.png.mcmeta',dict(animation=dict(frametime=3))); sheet.append(Image.fromarray(fr[0]))
    # Chicxulub: 32px staff, meteor caged in horns, 12 animated frames
    fr=[]
    for k in range(12):
        s=Sprite(32)
        for i in range(21):
            x,y=19-i,12+i
            for d,c in((0,'5a5f8c'),(1,'2c3050'),(-1,'8d95c8')): s.put(x+d,y,c)
            if i%5==2: s.put(x,y,'ffb43a'); s.put(x+1,y,'ff6414')
        cx,cy=22.5,8.5
        for y in range(32):
            for x in range(32):
                d=math.hypot(x-cx,y-cy)+ (noise(np.array([x,y,0.]),2.2,5)-.5)*1.6
                if d<5.6:
                    n=noise(np.array([x*1.,y*1.,k*.0]),2.6,9); g=.5+.5*math.sin(k/12*2*math.pi+d); hot=abs(n-.5)<.10+.04*g
                    s.put(x,y,['fff8d0','ffd060','ff8a1c','ff5a10'][min(3,int(d*.55+(1-g)))] if hot else ['4a3434','382728','281c1e','1c1416'][min(3,int(d*.7))])
        for q in(1,-1):
            for i in range(9):
                a=math.radians(-45+q*(150-i*15)); r=8.2-.12*i
                x,y=int(round(cx+r*math.cos(a+math.pi))),int(round(cy+r*math.sin(a+math.pi)))
                a2=math.radians(135+q*(20+i*14)); x,y=int(round(cx+7.6*math.cos(a2))),int(round(cy+7.6*math.sin(a2)))
                s.put(x,y,'e2d6b3' if i>6 else 'a89470'); s.put(x+1,y,'6b5a44')
        s.outline()
        for i in range(5):
            a=k/12*2*math.pi+i*1.257; x,y=int(round(cx+9*math.cos(a))),int(round(cy+9*math.sin(a)))
            if 0<=x<32 and 0<=y<32: s.a[y,x]=[255,200,80,255]
        fr.append(s.a)
    save(Image.fromarray(np.concatenate(fr)),f'{A}/textures/item/chicxulub.png'); w(f'{A}/textures/item/chicxulub.png.mcmeta',dict(animation=dict(frametime=2))); sheet.append(Image.fromarray(fr[3]))
    totem('brood_totem',['2a0d14','4a1518','752321','b02d6e','ef5a6e','ffd0c0'],'d8ff3a',((6,0),(7,0),(9,0)))
    totem('titan_totem',['2d2a2c','4b4648','6b6464','8d7a62','b8a686','e2d6b3'],'ff8f1f',((4,1),(11,1),(4,2),(11,2)))
    totem('storm_totem',['141c36','283861','41598f','4a8cf0','74e4ff','e0ffff'],'ffffff',((8,0),(9,0),(10,0)))
    totem('extinction_totem',['0d0a0c','211a1d','3a2d2d','c23410','ff7a1c','ffe99a'],'fff0a0',((4,0),(5,1),(10,1),(11,0)))
    for n in SADDLES:
        tr=dinos.TRIM[n].split(','); ascii_sprite(["................","................","...33......44...","...344....4443..","...3444..44432..","...23444444432..","..t.334444332.t.","..ttt333332ttt..","..tuttttttttut..","..tutt2332ttut..","...tut2..2tut...","....t.2..2.t....","......2..2......",".....sss.sss....",".....s.s.s.s....",".....sss.sss...."],
            {'2':'54321d','3':'7c4d2b','4':'a3703f','t':tr[1],'u':tr[3],'s':'9aa0a8'}).outline().save(n+'_saddle')
    for c in dinos.CREATURES:
        if c.name in WILD+BOSSES: eggs(c)
def grid(n=16): y,x=np.mgrid[0:n,0:n]; return np.stack([x+.5,y+.5,np.zeros((n,n))],-1)
def block_art():
    def out(name,rgb,a=None):
        im=np.dstack([rgb,np.full(rgb.shape[:2],255) if a is None else a]).clip(0,255).astype(np.uint8); im=Image.fromarray(im); save(im,f'{A}/textures/block/{name}.png'); sheet.append(im)
    rnd=random.Random(4)
    for t,n in enumerate(TIERS):
        a=np.zeros((16,16)); v=np.zeros((16,16)); 
        for cx,cy,r in[(4,3.6,2.3),(11.5,4.6,2.0),(7.5,9,2.2),(3,12.4,1.7),(12.6,11.8,2.4)]:
            for y in range(16):
                for x in range(16):
                    d=math.hypot(x-cx,(y-cy)*(1.0 if t%2 else 1.2))+rnd.random()*.9
                    if d<r+.5: a[y,x]=255; v[y,x]=.9-.28*d+(cx-x+cy-y)*.07
        rgb=ramp(PAL[n],v); edge=(a>0)&(np.roll(a,-1,0)==0); rgb[edge]*=.62; out(f'{n}_ore_overlay',rgb,a)
        g=grid(); v=.52+(noise(g,3.4,t)-.5)*.55+(noise(g,1.1,t+9)-.5)*.2
        v[0,:]+=.25; v[:,0]+=.2; v[-1,:]-=.3; v[:,-1]-=.25; v[2:14,2]-=.18; v[2,2:14]-=.18; v[13,2:14]+=.16; v[2:14,13]+=.16
        out(f'{n}_block',ramp(PAL[n],v))
    st=['1a1719','25212400'[:6],'332d31','433b40','564c52']; g=grid()
    v=.5+(noise(g,2.6,1)-.5)*.6+(noise(g,1.,2)-.5)*.3; side=ramp(st,v); side[0]*=1.3; side[-1]*=.6; side[7]*=.55
    out('primeval_altar_side',side.copy()); ov=np.zeros((16,16)); rows=["","","..x..xxx..x.x...","..x..x.x..xxx...","..xx.x.x.xx.x...","","","","",".xx..x..xxx.x...","..x.xxx.x...xx..",".xx..x..xx..x...",""]
    for y,r in enumerate(rows):
        for x,c in enumerate(r):
            if c=='x': ov[y,x]=255
    out('primeval_altar_runes',np.tile(hexc('ff9a2a'),(16,16,1)),ov)
    top=ramp(st,v+.1); c=np.hypot(g[...,0]-8,g[...,1]-8); m=(abs(c-6)<.6)|(abs(c-3)<.5)|((c<6)&(abs((np.arctan2(g[...,1]-8,g[...,0]-8)/math.pi*3)%1-.5)<.06)); out('primeval_altar_top',top); out('primeval_altar_glyph',np.tile(hexc('ffb43a'),(16,16,1)),np.where(m,255,0))
def smoke():
    v=(178+70*noise(grid(),2.3,3)+18*noise(grid(),1.,4)-20).clip(0,255); save(Image.fromarray(np.dstack([v,v,v,np.full((16,16),255)]).astype(np.uint8)),f'{A}/textures/entity/smoke.png')
def armor_layers():
    for t,n in enumerate(TIERS):
        p=PAL[n]
        for layer in(1,2):
            im=np.zeros((32,64,4))
            def face(x,y,wd,h,fn=None,lo=0,hi=None):
                hi=h if hi is None else hi; yy,xx=np.mgrid[0:h,0:wd]; q=np.stack([xx+x+.5,yy+y+.5,np.zeros((h,wd))],-1)
                v=.56+(noise(q,2.4,t+layer)-.5)*.5-.018*yy; v[:,0]+=.16; v[:,-1]-=.18; v[lo]+=.22; v[hi-1]-=.25
                rgb=ramp(p,v); al=np.where((yy>=lo)&(yy<hi),255,0)
                if fn: fn(rgb,al,xx,yy)
                im[y:y+h,x:x+wd,:3]=rgb; im[y:y+h,x:x+wd,3]=al
            gold=hexc('ffd45a') if t==3 else hexc(p[5]); dark=hexc(p[0])
            def box(u,v,bw,bh,bd,lo=0,hi=None,front=None,top=True):
                if top: face(u+bd,v,bw,bd); face(u+bd+bw,v,bw,bd)
                for k,(fx,fw) in enumerate(((u,bd),(u+bd,bw),(u+bd+bw,bd),(u+2*bd+bw,bw))): face(fx,v+bd,fw,bh,front if k==1 else None,lo,hi)
            if layer==1:
                def visor(r,al,x,y): al[(y>=3)&(y<=5)&(x>=1)&(x<=6)&~((x>=3)&(x<=4))]=0; al[(y>5)&(x>=2)&(x<=5)]=0; r[(y==2)]=dark; r[(x>=3)&(x<=4)&(y<=2)]=gold
                box(0,0,8,8,8,0,7,visor)
                def chest(r,al,x,y):
                    d=np.hypot(x-3.5,y-3.5); r[(d<2)]=gold; r[(d<1)]=hexc(p[5]); r[(abs(d-2.6)<.5)]=dark; r[(y>7)&(y%2==0)]*=.72
                box(16,16,8,12,4,0,11,chest)
                def pad(r,al,x,y): r[y==4]=gold; r[y==5]=dark
                box(40,16,4,12,4,0,6,pad)
                def boot(r,al,x,y): r[y==7]=gold; r[y==11]=dark
                box(0,16,4,12,4,7,12,boot,False); face(8,16,4,4)
            else:
                def belt(r,al,x,y): r[y==8]=gold; r[(y==9)&(x>2)&(x<5)]=gold
                box(16,16,8,12,4,7,12,belt,False)
                def leg(r,al,x,y): r[(y==5)]=gold; r[y==6]=dark
                box(0,16,4,12,4,0,9,leg)
            save(Image.fromarray(im.clip(0,255).astype(np.uint8)),f"{A}/textures/entity/equipment/{'humanoid' if layer==1 else 'humanoid_leggings'}/{n}.png")
        w(f'{A}/equipment/{n}.json',dict(layers=dict(humanoid=[dict(texture=NS+n)],humanoid_leggings=[dict(texture=NS+n)])))
# ---------------------------------------------------------------- client json
BLOCKS={'amber_ore':('stone','amber'),'deepslate_amber_ore':('deepslate','amber'),'cretacite_ore':('deepslate','cretacite'),'pyrolite_ore':('netherrack','pyrolite'),'iridium_ore':('end_stone','iridium')}
def client():
    items=[]
    def it(n,model=None): w(f'{A}/items/{n}.json',dict(model=dict(type=MC+'model',model=model or f'{NS}item/{n}'))); items.append(n)
    def gen(n,parent='item/generated',**k): w(f'{A}/models/item/{n}.json',dict(parent=MC+parent,textures=dict(layer0=f'{NS}item/{n}'),**k)); it(n)
    faces=lambda tex,cull=True,uv=None:{d:dict(uv=uv or [0,0,16,16],texture=tex,**(dict(cullface=d) if cull else {})) for d in('down','up','north','south','west','east')}
    for n,(base,t) in BLOCKS.items():
        ov=dict(**{'from':[0,0,0],'to':[16,16,16]},faces=faces('#overlay'))
        if t in('pyrolite','iridium'): ov['light_emission']=9
        w(f'{A}/models/block/{n}.json',dict(parent=MC+'block/block',textures=dict(particle=MC+'block/'+base,all=MC+'block/'+base,overlay=f'{NS}block/{t}_ore_overlay'),elements=[dict(**{'from':[0,0,0],'to':[16,16,16]},faces=faces('#all')),ov]))
    for t in TIERS: w(f'{A}/models/block/{t}_block.json',dict(parent=MC+'block/cube_all',textures=dict(all=f'{NS}block/{t}_block')))
    def el(a,b,side='#side',top='#top',em=0):
        f={d:dict(texture=side,uv=[a[0] if d in('north','south') else a[2],16-b[1],b[0] if d in('north','south') else b[2],16-a[1]]) for d in('north','south','east','west')}; f['up']=dict(texture=top,uv=[a[0],a[2],b[0],b[2]]); f['down']=dict(texture=side,uv=[a[0],a[2],b[0],b[2]])
        if em: f={k:v for k,v in f.items() if k!='down' and (top!='' or k!='up')}
        r=dict(**{'from':a,'to':b},faces=f)
        if em: r['light_emission']=em
        return r
    glyph=dict(**{'from':[0,16.01,0],'to':[16,16.01,16]},light_emission=15,faces=dict(up=dict(texture='#glyph',uv=[0,0,16,16])))
    w(f'{A}/models/block/primeval_altar.json',dict(parent=MC+'block/block',textures=dict(particle=NS+'block/primeval_altar_side',side=NS+'block/primeval_altar_side',top=NS+'block/primeval_altar_top',runes=NS+'block/primeval_altar_runes',glyph=NS+'block/primeval_altar_glyph'),
        elements=[el([0,0,0],[16,4,16]),el([3,4,3],[13,11,13]),el([0,11,0],[16,16,16]),el([2.98,4,2.98],[13.02,11,13.02],'#runes','',15),glyph]))
    for n in [*BLOCKS,*(t+'_block' for t in TIERS),'primeval_altar']:
        w(f'{A}/blockstates/{n}.json',dict(variants={'':dict(model=f'{NS}block/{n}')})); it(n,f'{NS}block/{n}')
    for t in TIERS:
        for k in('sword','pickaxe','axe','shovel','hoe'): gen(f'{t}_{k}','item/handheld')
        for k in ARM: gen(f'{t}_{k}')
        if t!='amber': gen(t+'_ingot'); gen('raw_'+t)
    for n in['amber','raw_dino_meat','cooked_dino_meat','dino_bone','raptor_claw','broodmother_claw','titan_plate','storm_core','extinction_heart',*TOTEMS.values(),*(c+'_saddle' for c in SADDLES),*(c+'_spawn_egg' for c in WILD+BOSSES+['last_owner'])]: gen(n)
    big=lambda y,s,r:dict(rotation=[0,r,55 if y else 25],translation=[0,7,1] if y else [1.13,3.6,1.13],scale=[s]*3)
    it('bloodmoon'); bb=lambda i:dict(type=MC+'model',model=f'{NS}item/broken_bloodmoon_{i}')
    w(f'{A}/items/broken_bloodmoon.json',dict(model=dict(type=MC+'range_dispatch',property=MC+'custom_model_data',index=0,entries=[dict(threshold=i,model=bb(i)) for i in range(1,5)],fallback=bb(0)))); items.append('broken_bloodmoon')
    # A button on a hazard-striped box, as a real 3D model
    el=lambda a,b,t,**k:dict(**{'from':a,'to':b},faces={d:dict(uv=[0,0,16,16] if d in('up','down') else [0,0,16,max(1,16*(b[1]-a[1])/(b[0]-a[0]))],texture=t) for d in('down','up','north','south','west','east')},**k)
    for bt,caps in(('red_button',[el([4.5,5,4.5],[11.5,8.5,11.5],'#red',light_emission=12)]),('clash_button',[el([4.5,5,4.5],[8,8.5,11.5],'#blue',light_emission=13),el([8,5,4.5],[11.5,8.5,11.5],'#green',light_emission=13)]),('race_button',[el([4.5,5,4.5],[8,8.5,11.5],'#pink',light_emission=12),el([8,5,4.5],[11.5,8.5,11.5],'#mint',light_emission=12)])): w(f'{A}/models/item/{bt}.json',dict(textures=dict(base=f'{NS}item/red_button_base',warn=f'{NS}item/{bt}_warn',particle=f'{NS}item/{bt}_warn',**({'red':f'{NS}item/red_button_red'} if bt=='red_button' else dict(blue=f'{NS}item/clash_button_blue',green=f'{NS}item/clash_button_green') if bt=='clash_button' else dict(pink=f'{NS}item/race_button_pink',mint=f'{NS}item/race_button_mint'))),
        elements=[el([2,0,2],[14,4,14],'#base'),el([3,4,3],[13,5,13],'#warn')]+caps,
        display=dict(gui=dict(rotation=[30,225,0],translation=[0,2,0],scale=[.95]*3),ground=dict(translation=[0,3,0],scale=[.4]*3),fixed=dict(rotation=[-90,0,0],translation=[0,0,-3],scale=[.9]*3),head=dict(translation=[0,13,0],scale=[1]*3),
            thirdperson_righthand=dict(rotation=[70,45,0],translation=[0,2,1],scale=[.5]*3),thirdperson_lefthand=dict(rotation=[70,45,0],translation=[0,2,1],scale=[.5]*3),firstperson_righthand=dict(rotation=[12,38,0],translation=[0,2.5,0],scale=[.55]*3),firstperson_lefthand=dict(rotation=[12,218,0],translation=[0,2.5,0],scale=[.55]*3)))); it(bt)
    gen('chicxulub','item/handheld',display=dict(thirdperson_righthand=big(1,1.55,-90),thirdperson_lefthand=dict(rotation=[0,90,-55],translation=[0,7,1],scale=[1.55]*3),firstperson_righthand=big(0,.74,-90),firstperson_lefthand=dict(rotation=[0,90,-25],translation=[1.13,3.6,1.13],scale=[.74]*3)))
    L={}; nice=lambda n:n.replace('_',' ').title()
    for n in items: L[('block.' if n in BLOCKS or n.endswith('_block') or n=='primeval_altar' else 'item.')+'extinction.'+n]=nice(n)
    names=dict(omega_rex='Omega Rex, the Last Tyrant',last_owner='Kagero, the Last Owner',red_giant='Brakkus, the Red Giant',broodmother='Vexra, the Broodmother',stonehide='Gorrath, the Stonehide',skytyrant='Zephyrax, the Sky Tyrant',tyrannosaurus='Tyrannosaurus Rex')
    for c in WILD+BOSSES+['last_owner']: L['entity.extinction.'+c]=names.get(c,nice(c)); L[f'item.extinction.{c}_spawn_egg']=nice(c)+' Spawn Egg'
    for c in SADDLES: nm=names.get(c,nice(c)); L[f'item.extinction.{c}_saddle']=nm+' Saddle'; L[f'tooltip.extinction.saddle.{c}']=f'Right-click a tamed {nm} to put it on'
    L.update({'item.extinction.bloodmoon':'Bloodmoon','tooltip.extinction.bloodmoon.1':'It has never been clean.','tooltip.extinction.bloodmoon.2':'Right-click a creature within 24 blocks',
     'tooltip.extinction.bloodmoon.3':'Kills with the blade recharge it',
     'item.extinction.broken_bloodmoon':'Broken Bloodmoon','tooltip.extinction.broken_bloodmoon.1':'It is hungry.','tooltip.extinction.broken_bloodmoon.2':'Land the final blow with it on:','tooltip.extinction.broken_bloodmoon.full':'Right-click under the night sky. Somebody wants it back.',
     'message.extinction.blade_fed':'The blade drinks. %s of %s','message.extinction.blade_full':'The blade is full. Use it at night','message.extinction.blade_hungry':'It is still hungry','message.extinction.duel_day':'He only comes at night, in the Overworld','message.extinction.duel_tomorrow':'He has already come tonight. Try tomorrow',
     'message.extinction.duel_creative':'He only fights the living. Try Survival','message.extinction.duel_other':'Another duel is too close','message.extinction.duel_room':'A duel needs open, level ground','message.extinction.duel_blade_only':'Not in a duel','title.extinction.last_owner':'Kagero','message.extinction.duel_begins':'The last owner wants it back.','message.extinction.duel_lost':'He lets you keep it. Come back another night.',
     'message.extinction.duel_won':'It is yours now.','message.extinction.duel_no_blade':'You came without the blade.','message.extinction.combo_parried':'He turns the blade aside','message.extinction.combo_busy':'Not now','message.extinction.combo_none':'Nothing to cut','message.extinction.combo_no':'It cannot be cut right now','death.attack.extinction.severed':'%1$s came apart','death.attack.extinction.severed.player':'%1$s was already dead before %2$s put the blade away'})
    L.update({'item.extinction.red_button':'Red Button','tooltip.extinction.red_button.1':'Do not press.','tooltip.extinction.red_button.2':'Right-click any spot within 200 blocks. Stand really, really far back.',
     'item.extinction.race_button':'Race Button','tooltip.extinction.race_button.1':'On your marks.','tooltip.extinction.race_button.2':'Right-click any spot within 200 blocks for the fireworks. Nothing gets destroyed.','message.extinction.race_busy':'The race is still on',
     'race.extinction.title':'THE CRETACEOUS CUP','race.extinction.title.sub':'1000 metres, dirt, no brakes','race.extinction.pepper':'PEPPER COMET','race.extinction.pepper.sub':'Number 7. Leads from the gate. Always has.','race.extinction.marble':'TIDAL MARBLE','race.extinction.marble.sub':'Number 2. Comes from nowhere. Never the same nowhere.',
     'race.extinction.meteor':'METEOR LANE','race.extinction.meteor.sub':'Pepper Comet is in the zone','race.extinction.tide':'HIGH TIDE','race.extinction.tide.sub':'Tidal Marble is in the zone','race.extinction.photo':'PHOTO FINISH','race.extinction.winner':'TIDAL MARBLE','race.extinction.winner.sub':'wins it by one ear-fin',
     'race.extinction.say.gate':'"The last one is in. The crowd holds its breath."','race.extinction.say.start':'"And they are off! Pepper Comet takes it from the gate!"','race.extinction.say.weave':'"Marble is boxed in at the back... no. No, she is not!"','race.extinction.say.stretch':'"Into the straight, and it is only those two now!"','race.extinction.say.meteor':'"She is pulling away! Nobody has ever run this fast!"','race.extinction.say.tide':'"Where is that water coming from? MARBLE!"','race.extinction.say.both':'"Side by side! I cannot call it! I cannot CALL it!"',
     'item.extinction.clash_button':'Clash Button','tooltip.extinction.clash_button.1':'They were already fighting.','tooltip.extinction.clash_button.2':'Right-click any spot within 200 blocks. That is where it ends.',
     'message.extinction.clash_busy':'One fight at a time','death.attack.extinction.shattered':'%1$s was standing between two fists','death.attack.extinction.shattered.player':'%1$s was standing between two fists, thanks to %2$s',
     'clash.extinction.blue':'GO-GETTER','clash.extinction.blue.sub':'Fused. Blue. On a time limit.','clash.extinction.green':'BROCCOLI','clash.extinction.green.sub':'Legendary. Super. Vegetable.','clash.extinction.prism':'SOMEWHERE ELSE','clash.extinction.prism.sub':'They broke the last place',
     'message.extinction.gleep_busy':'John is on another call','death.attack.extinction.gleeped':'%1$s got gleeped','death.attack.extinction.gleeped.player':'%1$s got gleeped by %2$s',
     'gleep.extinction.orbit':'LOW EARTH ORBIT','gleep.extinction.orbit.sub':'408 km up','gleep.extinction.name':'JOHN GLEEP','gleep.extinction.role':'Galactic Demolitions, Senior Partner','gleep.extinction.says':'"gleep gleep."','gleep.extinction.galaxies':'MILKY WAY  x  ANDROMEDA','gleep.extinction.galaxies.sub':'4.5 billion years ahead of schedule'})
    L.update({'boss.extinction.last_dawn':'The Last Dawn','message.extinction.dawn_anchors':'Break all %s anchors!','message.extinction.dawn_rune':'Charge the rune, four times!','message.extinction.dawn_runes':'Charge all %s runes together, one player on each!',
     'message.extinction.dawn_anchors_left':'Anchors left: %s   |   Hits left: %s   |   %ss','message.extinction.dawn_runes_left':'Runes charged: %s/%s   |   Round %s/%s   |   %ss','message.extinction.his_own':'Brakkus laughs. That meteor answers to him.','message.extinction.dawn_saved':'The meteor shatters. Hit him now!',
     'message.extinction.hardened':'His hide hardens. Shots bounce back: get in close!','death.attack.extinction.last_dawn':'%1$s did not live to see another dawn','death.attack.extinction.last_dawn.player':'%1$s did not live to see another dawn','entity.extinction.omen':'Dawn Anchor','entity.extinction.roar_blast':'Roar'})
    L.update({'message.extinction.needs_saddle':'You need a %s to ride this','message.extinction.saddle_misfit':'That saddle does not fit','message.extinction.saddle_untamed':'Tame it first','item.extinction.amber':'Living Amber','item.extinction.chicxulub':'Chicxulub, the Last Dawn','item.extinction.broodmother_claw':"Broodmother's Claw",'item.extinction.titan_plate':'Titan Plate','item.extinction.amber_sword':'Amber Fang','item.extinction.cretacite_sword':'Cretacite Ripper','item.extinction.pyrolite_sword':'Pyrolite Cleaver','item.extinction.iridium_sword':'Iridium Starblade',
     'entity.extinction.chicxulub_strike':'Chicxulub','entity.extinction.venom':'Venom','entity.extinction.boulder':'Molten Boulder','itemGroup.extinction':'Extinction','gamerule.extinction.chicxulub_breaks_blocks':'Chicxulub destroys terrain','gamerule.extinction.chicxulub_breaks_blocks.description':'When off, the strike still kills everything in range but leaves blocks alone.',
     'tooltip.extinction.amber_sword':'Right-click: entomb your target in amber','tooltip.extinction.cretacite_sword':'Right-click: raptor pounce','tooltip.extinction.pyrolite_sword':'Right-click: eruption wave','tooltip.extinction.iridium_sword':'Right-click: call a falling star',
     'tooltip.extinction.set.amber':'Full set: regenerates you when badly hurt','tooltip.extinction.set.cretacite':'Full set: raptor speed and leap','tooltip.extinction.set.pyrolite':'Full set: fireproof, burns attackers','tooltip.extinction.set.iridium':'Full set: every earlier bonus, plus strength, resistance and no fall damage',
     'tooltip.extinction.chicxulub.1':'The sky remembers.','tooltip.extinction.chicxulub.2':'Right-click a target up to 160 blocks away','tooltip.extinction.chicxulub.3':'Nothing there will survive. Stand well back.',
     'tooltip.extinction.totem':'Use on a Primeval Altar','tooltip.extinction.template':'Smithing template','message.extinction.no_target':'No target in range','message.extinction.too_close':'Too close. You would not survive this','message.extinction.active':'The sky is already falling','message.extinction.no_room':'The altar needs open space above it','message.extinction.boss_alive':'A titan already walks here','message.extinction.peaceful':'The titans refuse to wake in Peaceful','message.extinction.tamed':'%s trusts you now',
     'death.attack.extinction.meteor':'%1$s went extinct','death.attack.extinction.meteor.player':'%1$s was made extinct by %2$s'})
    SUB=dict(slash='Blade cuts',sever='Something comes apart',sheathe='Blade slides',button='Button clicks ominously',gleep='John Gleep gleeps',galaxies='Galaxies approach',cosmic_impact='Two galaxies collide',punch='Punch lands',aura='Aura flares',blink='Someone vanishes',ki='Energy blast',fists='Fists collide',glass='Reality shatters',crowd='Crowd roars',strides='Feet pound the track',gate='Starting gate opens',zone='Someone enters the zone',wave='Wave breaks',rex_roar='Tyrannosaurus roars',raptor_screech='Raptor screeches',raptor_call='Raptor chirps',dino_grunt='Dinosaur grunts',dino_hurt='Dinosaur hurts',dino_death='Dinosaur dies',trike_bellow='Triceratops bellows',ptera_cry='Pteranodon cries',dodo_call='Dodo honks',brood_roar='Broodmother shrieks',stone_roar='Stonehide rumbles',sky_scream='Sky Tyrant screams',omega_roar='Omega Rex roars',slam='Ground shatters',stomp='Heavy footstep',venom_spit='Venom spat',summon='Altar awakens',meteor_charge='Sky tears open',meteor_beam='Beam fires',meteor_fall='Meteor falls',meteor_impact='Meteor impact',ability='Ancient power stirs',giant_roar='Red Giant bellows',giant_grunt='Red Giant grunts',giant_hurt='Red Giant hurts')
    w(f'{A}/sounds.json',{k:dict(subtitle='subtitles.extinction.'+k,sounds=[dict(name=NS+k,**(dict(attenuation_distance=128) if k.startswith('meteor') or k in('omega_roar','sky_scream','giant_roar','fists','glass') else dict(attenuation_distance=48) if 'roar' in k or k in('slam','summon') else {}))]) for k in SUB})
    for k,v in SUB.items(): L['subtitles.extinction.'+k]=v
    ADV=dict(root=('Extinction','They were never gone. Only waiting','raptor_claw'),amber=('Sixty-Six Million Years','Mine Living Amber','amber'),altar=('Bad Idea, Great View','Build or find a Primeval Altar','primeval_altar'),broodmother=('Clever Girl','Defeat Vexra, the Broodmother','broodmother_claw'),cretacite=('Cold-Blooded','Forge a Cretacite chestplate','cretacite_chestplate'),stonehide=('Immovable Object','Defeat Gorrath, the Stonehide','titan_plate'),pyrolite=('Igneous Fashion','Forge a Pyrolite chestplate','pyrolite_chestplate'),skytyrant=('Grounded','Defeat Zephyrax, the Sky Tyrant','storm_core'),iridium=('Boundary Layer','Forge an Iridium chestplate','iridium_chestplate'),omega_rex=('Apex','Defeat the Omega Rex','extinction_totem'),red_giant=('This Time It Is Personal','Defeat Brakkus, the Red Giant','extinction_heart'),chicxulub=('The Last Dawn','Claim Chicxulub','chicxulub'),broken_bloodmoon=('Finders Keepers','Find a Broken Bloodmoon in an End City','broken_bloodmoon'),bloodmoon=('Under New Ownership','Win Bloodmoon from its last owner','bloodmoon'))
    prev=None
    for k,(t,d,ic) in ADV.items():
        L[f'advancements.extinction.{k}.title']=t; L[f'advancements.extinction.{k}.description']=d
        if k in BOSSES: cr=dict(trigger=MC+'player_killed_entity',conditions=dict(entity=dict(type=MC+'entity_properties',entity='this',predicate={MC+'entity_type':NS+k})))
        elif k=='root': cr=dict(trigger=MC+'tick')
        else: cr=dict(trigger=MC+'inventory_changed',conditions=dict(items=[dict(items=NS+ic)]))
        a=dict(criteria=dict(done=cr),display=dict(title=dict(translate=f'advancements.extinction.{k}.title'),description=dict(translate=f'advancements.extinction.{k}.description'),icon=dict(id=NS+ic),frame='challenge' if k in BOSSES+['chicxulub','bloodmoon'] else 'task'),requirements=[['done']])
        if k=='root': a['display'].update(background=NS+'block/amber_block',show_toast=False,announce_to_chat=False)
        else: a['parent']=NS+prev
        prev=k; w(f'{D}/advancement/{k}.json',a)
    w(f'{A}/lang/en_us.json',L); return items
# ---------------------------------------------------------------- data
def data():
    rc=lambda n,o:w(f'{D}/recipe/{n}.json',o)
    def shaped(n,pat,key,count=1,cat='misc'): rc(n,dict(type=MC+'crafting_shaped',category=cat,pattern=pat,key=key,result=dict(id=NS+n.split('__')[0],**(dict(count=count) if count>1 else {}))))
    I=lambda n:NS+n; m=I('amber')
    P=dict(sword=['X','X','#'],pickaxe=['XXX',' # ',' # '],axe=['XX','X#',' #'],shovel=['X','#','#'],hoe=['XX',' #',' #'],helmet=['XXX','X X'],chestplate=['X X','XXX','XXX'],leggings=['XXX','X X','X X'],boots=['X X','X X'])
    for k,p in P.items():
        shaped('amber_'+k,p,{'X':m,**({'#':MC+'stick'} if '#' in ''.join(p) else {})},cat='equipment')
        for a,b in zip(TIERS,TIERS[1:]): rc(f'{b}_{k}_smithing',dict(type=MC+'smithing_transform',template=I(TEMPLATE[b]),base=I(f'{a}_{k}'),addition=I(MAT[b]),result=dict(id=I(f'{b}_{k}'))))
    for a,b in zip(TIERS,TIERS[1:]):
        shaped(TEMPLATE[b],['XCX','XTX','XXX'],{'X':I(MAT[a]),'T':I(TEMPLATE[b]),'C':I('dino_bone')},2)
        for src in(f'raw_{b}',b+'_ore'):
            for ty,tm in(('smelting',200),('blasting',100)): rc(f'{b}_ingot_from_{ty}_{src}',dict(type=MC+ty,ingredient=I(src),result=dict(id=I(b+'_ingot')),experience=1.5,cookingtime=tm,group=b+'_ingot'))
    for t in TIERS:
        shaped(t+'_block',['XXX']*3,{'X':I(MAT[t])},cat='building'); rc(MAT[t]+'_from_block',dict(type=MC+'crafting_shapeless',ingredients=[I(t+'_block')],result=dict(id=I(MAT[t]),count=9)))
    for ty,tm in(('smelting',200),('smoking',100),('campfire_cooking',600)): rc('cooked_dino_meat_'+ty,dict(type=MC+ty,ingredient=I('raw_dino_meat'),result=dict(id=I('cooked_dino_meat')),experience=.35,cookingtime=tm))
    shaped('primeval_altar',['BAB','SAS','SSS'],{'B':I('dino_bone'),'A':I('amber_block'),'S':MC+'stone_bricks'})
    shaped('brood_totem',['CAC','AMA','CAC'],{'C':I('raptor_claw'),'A':I('amber'),'M':I('raw_dino_meat')})
    shaped('titan_totem',['BXB','XTX','BXB'],{'B':I('dino_bone'),'X':I('cretacite_ingot'),'T':I('broodmother_claw')})
    shaped('storm_totem',['LXL','XTX','LXL'],{'L':MC+'copper_ingot','X':I('pyrolite_ingot'),'T':I('titan_plate')})
    shaped('extinction_totem',['BXB','XTX','BXB'],{'B':I('dino_bone'),'X':I('iridium_ingot'),'T':I('storm_core')})
    for n,(pat,key) in SADDLES.items():
        k={**{'L':MC+'leather','B':I('dino_bone')},**{a:b if ':' in b else I(b) for a,b in key.items()}}; shaped(n+'_saddle',pat,{a:k[a] for a in k if a in ''.join(pat)},cat='equipment')
    shaped('chicxulub',['ISI','CHP','IRI'],{'I':I('iridium_block'),'S':I('storm_core'),'C':I('broodmother_claw'),'P':I('titan_plate'),'H':I('extinction_heart'),'R':MC+'breeze_rod'},cat='equipment')
    # loot
    sc=lambda a,b:dict(type=MC+'set_count',count=dict(type=MC+'uniform',min=a,max=b)); loot=dict(type=MC+'enchanted_count_increase',enchantment=MC+'looting',count=dict(type=MC+'uniform',min=0,max=1))
    e=lambda n,a,b,l=True,**k:dict(type=MC+'item',name=n,modifier=[sc(a,b)]+([loot] if l else []),**k)
    pool=lambda *es,**k:dict(rolls=1,entries=list(es),**k)
    def ent(n,*ps): w(f'{D}/loot_table/entities/{n}.json',dict(type=MC+'entity',pools=list(ps),random_sequence=NS+'entities/'+n))
    meat=lambda a,b:pool(e(I('raw_dino_meat'),a,b)); bone=lambda a,b:pool(e(I('dino_bone'),a,b))
    ent('velociraptor',meat(0,1),bone(0,1),pool(e(I('raptor_claw'),0,1))); ent('dilophosaurus',meat(1,2),bone(0,1),pool(e(MC+'slime_ball',0,2))); ent('tyrannosaurus',meat(4,8),bone(3,6),pool(e(I('raptor_claw'),2,4)),pool(e(I('amber'),2,5)))
    ent('triceratops',meat(2,4),bone(1,3)); ent('stegosaurus',meat(2,4),bone(1,3)); ent('brachiosaurus',meat(6,12),bone(4,8)); ent('pteranodon',meat(0,2),bone(0,1),pool(e(MC+'feather',0,2)))
    ent('dodo',meat(1,1),pool(e(MC+'feather',1,3))); ent('broodmother',pool(e(I('broodmother_claw'),2,3,False)),pool(e(I('raptor_claw'),4,8)),pool(e(I('raw_cretacite'),6,10)),meat(4,8)); ent('stonehide',pool(e(I('titan_plate'),2,3,False)),pool(e(I('raw_pyrolite'),6,10)),bone(6,12)); ent('skytyrant',pool(e(I('storm_core'),2,3,False)),pool(e(I('raw_iridium'),6,10)),bone(4,8))
    ent('red_giant',pool(e(I('chicxulub'),1,1,False)),pool(e(I('extinction_heart'),1,1,False)),pool(e(I('iridium_ingot'),10,18)),pool(e(MC+'netherite_scrap',2,4)))
    ent('omega_rex',pool(e(I('iridium_ingot'),8,14)),bone(10,16),pool(e(I('storm_core'),1,1,False)),pool(e(I('titan_plate'),1,1,False)),pool(e(I('broodmother_claw'),1,1,False)))
    for n in['amber_ore','deepslate_amber_ore','cretacite_ore','pyrolite_ore','iridium_ore']:
        d='amber' if 'amber' in n else 'raw_'+n[:-4]
        w(f'{D}/loot_table/blocks/{n}.json',dict(type=MC+'block',pools=[pool(dict(type=MC+'alternatives',children=[dict(type=MC+'item',condition=MC+'tool/can_silk_touch',name=I(n)),dict(type=MC+'item',name=I(d),modifier=[dict(type=MC+'apply_bonus',enchantment=MC+'fortune',formula=MC+'ore_drops'),dict(type=MC+'explosion_decay')])]))],random_sequence=NS+'blocks/'+n))
    for n in[t+'_block' for t in TIERS]+['primeval_altar']: w(f'{D}/loot_table/blocks/{n}.json',dict(type=MC+'block',pools=[pool(dict(type=MC+'item',name=I(n)),condition=dict(type=MC+'survives_explosion'))],random_sequence=NS+'blocks/'+n))
    ch=lambda n,rolls,*es:w(f'{D}/loot_table/chests/{n}.json',dict(type=MC+'chest',pools=[dict(rolls=dict(type=MC+'uniform',min=rolls[0],max=rolls[1]),entries=list(es))],random_sequence=NS+'chests/'+n))
    c=lambda n,a,b,wt:e(n,a,b,False,weight=wt)
    ch('fossil_dig',(4,7),c(I('dino_bone'),1,4,20),c(I('amber'),1,3,14),c(I('raptor_claw'),1,2,10),c(MC+'iron_ingot',1,4,12),c(MC+'brush',1,1,4),c(MC+'bone',2,6,14),c(MC+'emerald',1,3,6))
    ch('arena',(5,9),c(I('amber'),3,8,18),c(I('dino_bone'),2,6,16),c(I('raptor_claw'),2,5,14),c(I('raw_cretacite'),1,3,6),c(I('brood_totem'),1,1,5),c(MC+'golden_apple',1,2,8),c(MC+'diamond',1,3,7),c(MC+'arrow',8,24,10))
    # tags
    tag=lambda ns,p,v:w(f'{R}/data/{ns}/tags/{p}.json',dict(values=v))
    for k in('sword','pickaxe','axe','shovel','hoe'): tag('minecraft',f'item/{k}s',[I(f'{t}_{k}') for t in TIERS]+([I('bloodmoon'),I('broken_bloodmoon')] if k=='sword' else []))
    for k,s in(('helmet','head'),('chestplate','chest'),('leggings','leg'),('boots','foot')): tag('minecraft',f'item/{s}_armor',[I(f'{t}_{k}') for t in TIERS])
    for t in TIERS: tag('extinction',f'item/{t}_materials',[I(MAT[t])])
    tag('minecraft','item/meat',[I('raw_dino_meat'),I('cooked_dino_meat')]); tag('minecraft','item/beacon_payment_items',[I(MAT[t]) for t in TIERS]); tag('minecraft','block/beacon_base_blocks',[I(t+'_block') for t in TIERS])
    allb=[*BLOCKS,*(t+'_block' for t in TIERS),'primeval_altar']; tag('minecraft','block/mineable/pickaxe',[I(b) for b in allb])
    tag('minecraft','block/needs_iron_tool',[I('amber_ore'),I('deepslate_amber_ore'),I('amber_block'),I('primeval_altar')]); tag('minecraft','block/needs_diamond_tool',[I('cretacite_ore'),I('cretacite_block')])
    tag('extinction','block/needs_cretacite_tool',[I('pyrolite_ore'),I('pyrolite_block')]); tag('extinction','block/needs_pyrolite_tool',[I('iridium_ore'),I('iridium_block')])
    both=['#'+I('needs_cretacite_tool'),'#'+I('needs_pyrolite_tool')]
    for t in('wooden','stone','copper','iron','gold','diamond','netherite'): tag('minecraft',f'block/incorrect_for_{t}_tool',both)
    tag('extinction','block/incorrect_for_amber_tool',both); tag('extinction','block/incorrect_for_cretacite_tool',both[1:]); tag('extinction','block/incorrect_for_pyrolite_tool',[]); tag('extinction','block/incorrect_for_iridium_tool',[])
    tag('extinction','item/herbivore_food',[MC+x for x in('wheat','hay_block','melon_slice','sweet_berries','apple')]); tag('extinction','item/carnivore_food',[I('raw_dino_meat'),I('cooked_dino_meat'),*(MC+c+x for x in('beef','mutton','porkchop','chicken','rabbit') for c in('','cooked_'))]); tag('extinction','item/dodo_food',[MC+x+'_seeds' for x in('wheat','melon','pumpkin','beetroot','torchflower')]); tag('extinction','item/pteranodon_food',[MC+'cod',MC+'salmon',MC+'tropical_fish'])
    for n in('boss_blow','boss_rock'): w(f'{D}/damage_type/{n}.json',dict(exhaustion=0.1,message_id='mob',scaling='never'))
    tag('minecraft','damage_type/panic_causes',[I('boss_blow'),I('boss_rock')]); tag('minecraft','damage_type/is_projectile',[I('boss_rock')])
    w(f'{D}/damage_type/severed.json',dict(exhaustion=0.0,message_id='extinction.severed',scaling='never'))
    for n in('gleeped','shattered'): w(f'{D}/damage_type/{n}.json',dict(exhaustion=0.0,message_id='extinction.'+n,scaling='never'))
    w(f'{D}/damage_type/last_dawn.json',dict(exhaustion=0.0,message_id='extinction.last_dawn',scaling='never'))
    w(f'{D}/damage_type/meteor.json',dict(exhaustion=0.0,message_id='extinction.meteor',scaling='never'))
    for t in('bypasses_armor','bypasses_shield','bypasses_resistance','bypasses_enchantments','bypasses_effects','bypasses_cooldown'): tag('minecraft','damage_type/'+t,[I('meteor'),I('last_dawn'),I('gleeped'),I('shattered'),I('severed')])
    # worldgen
    tm=lambda t:dict(predicate_type=MC+'tag_match',tag=MC+t); bm=lambda b:dict(predicate_type=MC+'block_match',block=MC+b)
    def ore(n,targets,size,count,lo,hi,disc=0.,shape='trapezoid'):
        w(f'{D}/worldgen/feature/{n}.json',dict(type=MC+'ore',size=size,discard_chance_on_air_exposure=disc,targets=[dict(target=t,state=I(b)) for t,b in targets]))
        w(f'{D}/worldgen/placed_feature/{n}.json',dict(feature=I(n),placement=[dict(type=MC+'count',count=count),dict(type=MC+'in_square'),dict(type=MC+'height_range',height=dict(type=MC+shape,min_inclusive=dict(absolute=lo),max_inclusive=dict(absolute=hi))),dict(type=MC+'biome')]))
    ore('ore_amber',[(tm('stone_ore_replaceables'),'amber_ore'),(tm('deepslate_ore_replaceables'),'deepslate_amber_ore')],6,5,-24,72); ore('ore_cretacite',[(tm('deepslate_ore_replaceables'),'cretacite_ore')],5,6,-64,8,.3)
    ore('ore_pyrolite',[(tm('base_stone_nether'),'pyrolite_ore')],5,8,8,118,.2,'uniform'); ore('ore_iridium',[(bm('end_stone'),'iridium_ore')],5,10,4,70,.0,'uniform')
    has=dict(arena_verdant=['#'+MC+'is_jungle','#'+MC+'is_forest',MC+'plains',MC+'sunflower_plains',MC+'swamp'],arena_scorched=[MC+'desert','#'+MC+'is_badlands','#'+MC+'is_savanna'],arena_frozen=[MC+'snowy_plains','#'+MC+'is_taiga',MC+'ice_spikes'],fossil_dig=[MC+'desert','#'+MC+'is_badlands','#'+MC+'is_savanna',MC+'plains','#'+MC+'is_forest','#'+MC+'is_jungle','#'+MC+'is_taiga',MC+'snowy_plains'])
    for n,b in has.items():
        tag('extinction',f'worldgen/biome/has_structure/{n}',b)
        w(f'{D}/worldgen/template_pool/{n}.json',dict(fallback=MC+'empty',elements=[dict(weight=1,element=dict(element_type=MC+'single_pool_element',location=I(n),processors=dict(processors=[]),projection='rigid'))]))
        w(f'{D}/worldgen/structure/{n}.json',dict(type=MC+'jigsaw',biomes='#'+I('has_structure/'+n),spawn_overrides={},step='surface_structures',terrain_adaptation='beard_box' if 'arena' in n else 'beard_thin',start_pool=I(n),size=1,start_height=dict(absolute=-1),project_start_to_heightmap='WORLD_SURFACE_WG',max_distance_from_center=80,use_expansion_hack=False))
    ss=lambda n,st,sp,se,salt:w(f'{D}/worldgen/structure_set/{n}.json',dict(structures=[dict(structure=I(s),weight=1) for s in st],placement=dict(type=MC+'random_spread',spacing=sp,separation=se,salt=salt)))
    ss('arenas',['arena_verdant','arena_scorched','arena_frozen'],74,27,66038001); ss('fossil_digs',['fossil_dig'],13,5,66038002)
# ---------------------------------------------------------------- structures (hand-rolled NBT)
def nbt(v,name=None):
    def pay(v):
        if isinstance(v,bool): return 1,struct.pack('>b',v)
        if isinstance(v,int): return 3,struct.pack('>i',v)
        if isinstance(v,float): return 6,struct.pack('>d',v)
        if isinstance(v,str): b=v.encode(); return 8,struct.pack('>H',len(b))+b
        if isinstance(v,list):
            ps=[pay(x) for x in v]; return 9,struct.pack('>bi',ps[0][0] if ps else 0,len(ps))+b''.join(p for _,p in ps)
        out=b''
        for k,x in v.items(): t,p=pay(x); b=k.encode(); out+=struct.pack('>bH',t,len(b))+b+p
        return 10,out+b'\0'
    return b'\x0a\0\0'+pay(v)[1]
class Build:
    def __init__(s): s.b={}
    def set(s,x,y,z,name,nbt=None,**pr): s.b[(int(x),int(y),int(z))]=(name if ':' in name else MC+name,tuple(sorted(pr.items())),nbt)
    def save(s,n):
        ks=list(s.b); lo=[min(k[i] for k in ks) for i in range(3)]; hi=[max(k[i] for k in ks) for i in range(3)]; pal=[]; bl=[]
        for k,(nm,pr,nb) in sorted(s.b.items(),key=lambda t:(t[0][1],t[0][2],t[0][0])):
            if (nm,pr) not in pal: pal.append((nm,pr))
            e=dict(pos=[k[i]-lo[i] for i in range(3)],state=pal.index((nm,pr)))
            if nb: e['nbt']=nb
            bl.append(e)
        os.makedirs(f'{D}/structure',exist_ok=True)
        with gzip.GzipFile(f'{D}/structure/{n}.nbt','wb',mtime=0) as f: f.write(nbt(dict(DataVersion=5023,size=[hi[i]-lo[i]+1 for i in range(3)],palette=[dict(id=a,**(dict(properties={x:str(y) for x,y in p}) if p else {})) for a,p in pal],blocks=bl,entities=[])))
        print(n,[hi[i]-lo[i]+1 for i in range(3)],len(bl))
def arena(n,floor,brick,crack,accent,light,plant,seed):
    r=random.Random(seed); B=Build(); R0=21
    for x in range(-R0-1,R0+2):
        for z in range(-R0-1,R0+2):
            d=math.hypot(x,z)
            if d>R0+.5: continue
            for y in range(1,13): B.set(x,y,z,'air')
            B.set(x,-1,z,floor[0]); ring=int(d)%6==0 or (abs(abs(math.degrees(math.atan2(z,x)))%45-22.5)>21.4 and d>4)
            B.set(x,0,z,accent if ring and r.random()<.86 else r.choice(floor))
            if d>R0-1.6:
                h=int(3+2.6*math.sin(math.atan2(z,x)*3+seed)+r.random()*1.6); gate=abs(z)<3 or abs(x)<3
                if not gate:
                    for y in range(1,max(2,h+1)): B.set(x,y,z,brick if r.random()<.72 else crack)
                    if r.random()<.18: B.set(x,max(2,h+1),z,plant)
    for k in range(8):
        a=math.pi/8+k*math.pi/4; cx,cz=round(15*math.cos(a)),round(15*math.sin(a)); h=r.choice((5,7,8)) 
        for y in range(1,h+1):
            for dx,dz in((0,0),(1,0),(0,1),(1,1)): B.set(cx+dx,y,cz+dz,brick if y not in(1,h) else accent)
        B.set(cx,h+1,cz,light)
    for s in(-1,1):          # giant rib arches flanking the altar
        for k in range(4):
            z=-7.5+k*5
            for i in range(12):
                a=math.pi*i/22; x=s*(10.5-3.2*(1-math.cos(a)) if i<11 else 7); y=1+9*math.sin(a); B.set(round(x),round(y),round(z),'bone_block',axis='y')
    for x in range(-3,4):
        for z in range(-3,4):
            if math.hypot(x,z)<3.4: B.set(x,1,z,brick if (abs(x)+abs(z))%3 else accent)
    B.set(0,2,0,NS+'primeval_altar')
    for x,z in((2,2),(-2,2),(2,-2),(-2,-2)): B.set(x,2,z,light)
    for x,f in((13,'west'),(-13,'east')): B.set(x,1,0,'chest',dict(id=MC+'chest',LootTable=NS+'chests/arena'),facing=f,type='single',waterlogged='false')
    B.save(n)
def fossil():
    B=Build(); r=random.Random(9)
    for x in range(-5,6):
        for z in range(-9,10):
            if (x/5.4)**2+(z/9.4)**2<1:
                B.set(x,0,z,r.choice(('coarse_dirt','gravel','dirt','packed_mud')))
                for y in range(1,6): B.set(x,y,z,'air')
    for z in range(-8,8): B.set(0,1,z,'bone_block',axis='z')
    for k in range(4):
        for s in(-1,1):
            for x,y in((1,2),(2,3),(3,3),(4,2),(4,1)): B.set(s*x,y,-3+k*2,'bone_block',axis='y')
    for x in(-1,0,1):
        for y in(1,2,3):
            for z in(-9,-8): B.set(x,y,z,'bone_block',axis='y')
    for s in(-1,1): B.set(s,2,-9,'air')
    B.set(0,1,-10,'bone_block',axis='z')
    for x,z in((3,6),(-3,5)): B.set(x,1,z,'barrel',dict(id=MC+'barrel',LootTable=NS+'chests/fossil_dig'),facing='up',open='false')
    B.set(2,1,8,'lantern',hanging='false',waterlogged='false'); B.save('fossil_dig')
def bloodmoon():
    katana_item(dinos.katana(),'bloodmoon',['bloodmoon'],[1.7,.66,1]); names=[f'broken_bloodmoon_{i}' for i in range(5)]
    for i,n in enumerate(names): katana_item(dinos.broken_katana(i),'broken_katana',[n],[1.5,.8,1],3.2)
    samurai(); from types import SimpleNamespace as NSp
    eggs(NSp(name='last_owner',paint=lambda f:(np.where((np.abs(f['p'][...,1]+11)<1)[...,None],hexc('9c0f1e'),ramp(['0d0c11','1a1820','2a2733','3c3948'],noise(f['p'],2.4,5))),None,None)))
def katana_item(k,rig,names,gui,up=0):
    # The item is the same boxes and the same skin as the rig, stood upright with its flat side to the viewer
    import tempfile
    with tempfile.TemporaryDirectory() as tmp: k.build(tmp,tmp); skin=Image.open(f'{tmp}/{k.name}.png').copy()
    W,H=k.size; assert W==H; name=names[0]; save(skin,f'{A}/textures/item/{name}.png'); els=[]
    for b in k.bones['main'].boxes:
        (x,y,z),(w_,h_,d_),(u,v)=b['o'],b['s'],b['uv']; r=lambda a,c,e,g:[round(q*16/W,4) for q in(a,c,a+e,c+g)]; top=-y*.5-3; lo=-(y+h_)*.5-3
        els.append({'from':[round(8+z*.5,3),round(lo,3),round(8-(x+w_)*.5,3)],'to':[round(8+(z+d_)*.5,3),round(top,3),round(8-x*.5,3)],'faces':dict(north=dict(uv=r(u+d_+w_,v+d_,d_,h_),texture='#skin'),south=dict(uv=r(u,v+d_,d_,h_)[2::-2]+[0,0],texture='#skin'),
            east=dict(uv=r(u+2*d_+w_,v+d_,w_,h_),texture='#skin'),west=dict(uv=r(u+d_,v+d_,w_,h_),texture='#skin'),up=dict(uv=r(u+d_,v,w_,d_),rotation=90,texture='#skin'),down=dict(uv=r(u+d_+w_,v,w_,d_),rotation=90,texture='#skin'))})
        q=r(u,v+d_,d_,h_); els[-1]['faces']['south']['uv']=[q[2],q[1],q[0],q[3]]
    hand=dict(rotation=[0,-90,0],translation=[0,3,1],scale=[.85]*3)
    w(f'{A}/models/item/{name}.json',dict(textures=dict(skin=f'{NS}item/{name}',particle=f'{NS}item/{name}'),elements=els,display=dict(gui=dict(rotation=[0,0,-45],translation=[0,0,0],scale=gui),ground=dict(rotation=[0,0,-90],translation=[0,1,0],scale=[.6]*3),
        fixed=dict(rotation=[0,180,-45],translation=[0,0,0],scale=[.8]*3),thirdperson_righthand=hand,thirdperson_lefthand=hand,firstperson_righthand=dict(rotation=[0,-90,20],translation=[1-up*.5,3+up,1],scale=[.8]*3),firstperson_lefthand=dict(rotation=[0,-90,20],translation=[1-up*.5,3+up,1],scale=[.8]*3))))
def samurai():
    # A player skin, 64x64: worn black robe, red sash, grey hair; the eyes have a layer of their own
    im=np.zeros((64,64,4)); gl=np.zeros((64,64,4))
    def part(u,v,w_,h_,d_,fn):
        for face,(x,y,a,b) in dict(top=(u+d_,v,w_,d_),bot=(u+d_+w_,v,w_,d_),right=(u,v+d_,d_,h_),front=(u+d_,v+d_,w_,h_),left=(u+d_+w_,v+d_,d_,h_),back=(u+2*d_+w_,v+d_,w_,h_)).items():
            yy,xx=np.mgrid[0:b,0:a]; r=fn(face,xx,yy,np.stack([xx+x*1.7,yy+y*1.3,xx*0+len(face)],-1).astype(float))
            if r is not None: im[y:y+b,x:x+a]=r
    rgba=lambda c,m=None:np.dstack([c,np.full(c.shape[:2],255.) if m is None else np.where(m,255.,0)])
    cloth=lambda p,k=0.:ramp(['0d0c11','15131a','1e1b25','2a2632','383343'],.28+.42*noise(p*np.array([1.6,.5,1]),2.6,3)+k); skinc=lambda p,k=0.:ramp(['6f5646','8d6f5a','ab8a71','c0a086'],.45+.35*noise(p,2.2,7)+k); hair=lambda p:ramp(['17161a','27262c','3c3a42','57545f'],.2+.6*noise(p*np.array([2.2,.4,1]),1.8,11)); red=lambda p:ramp(['3d050b','63090f','8c1018'],.2+.6*noise(p,1.7,13)); leather=lambda p:ramp(['1a0f0b','2b1a12','3c261a'],.3+.5*noise(p,1.6,15))
    def head(f,x,y,p):
        if f!='front': return rgba(np.where(((y>5)&(f!='top'))[...,None],skinc(p,-.2),hair(p)) if f!='bot' else skinc(p,-.3))
        c=skinc(p,-.12*(y<4)); c=np.where((y<2)[...,None],hair(p),c); c=np.where(((y==4)&((x==1)|(x==2)|(x==5)|(x==6)))[...,None],hexc('ff2a2a'),c); c=np.where(((y==3)&(x>0)&(x<7)&(x!=3)&(x!=4))[...,None],hexc('17120f'),c); c=np.where(((y>5))[...,None],ramp(['1b1a1f','2a282f'],noise(p,1.4,3)),c); return rgba(np.where(((x==6)&(y>4)&(y<7))[...,None],hexc('7a1c1c'),c))
    part(0,0,8,8,8,head); gl[12,[9,10,13,14]]=[255,40,40,255]
    def body(f,x,y,p):
        c=cloth(p); 
        if f=='front': v=(np.abs(x-3.5)<(4-y)*.8)&(y<4); c=np.where(v[...,None],skinc(p,-.1),c); c=np.where((np.abs(np.abs(x-3.5)-(4.6-y)*.8)<.6)[...,None]&(y<5)[...,None],cloth(p,.45),c)
        return rgba(np.where(((y>7)&(y<11)&(f not in('top','bot')))[...,None],red(p),c))
    part(16,16,8,12,4,body)
    def arm(f,x,y,p):
        if f in('top','bot'): return rgba(cloth(p) if f=='top' else skinc(p))
        c=np.where((y>8)[...,None],skinc(p),np.where((y>5)[...,None],leather(p),cloth(p))); return rgba(np.where(((y==6)|(y==8))[...,None],red(p),c))
    def leg(f,x,y,p):
        if f in('top','bot'): return rgba(cloth(p) if f=='top' else leather(p))
        return rgba(np.where((y>9)[...,None],leather(p),cloth(p*np.array([2.2,.3,1]),.06*((x%2)==0))))
    part(40,16,4,12,4,arm); part(32,48,4,12,4,arm); part(0,16,4,12,4,leg); part(16,48,4,12,4,leg)
    # second layer: long hair, a torn coat, wide sleeves and trousers
    part(32,0,8,8,8,lambda f,x,y,p:rgba(hair(p),(y<7+(x*5%3)) if f=='back' else (y<3+(x*7%4)) if f in('left','right') else (y<1+(x*3%2)) if f=='front' else y>=0*y) if f!='bot' else None)
    part(16,32,8,12,4,lambda f,x,y,p:rgba(ramp(['1c1016','2a161d','3b1d26'],.2+.6*noise(p*np.array([1.5,.4,1]),2.2,21)),(((x<2)|(x>5))&(y<11-(x*5%3))) if f=='front' else y<11.5-(x*7%4)*.8) if f!='bot' else None)
    slv=lambda f,x,y,p:rgba(ramp(['1c1016','2a161d','3b1d26'],.2+.6*noise(p*np.array([1.5,.4,1]),2.2,23)),y<6-(x*5%3)*.7) if f!='bot' else None
    part(40,32,4,12,4,slv); part(48,48,4,12,4,slv); trs=lambda f,x,y,p:rgba(cloth(p*np.array([2.4,.3,1]),-.08+.10*((x%2)==0)),y<10-(x*3%2)) if f not in('top','bot') else None
    part(0,32,4,12,4,trs); part(0,48,4,12,4,trs)
    save(Image.fromarray(im.clip(0,255).astype('uint8'),'RGBA'),A+'/textures/entity/last_owner.png'); save(Image.fromarray(gl.clip(0,255).astype('uint8'),'RGBA'),A+'/textures/entity/last_owner_glow.png')
def red_button():
    yy,xx=np.mgrid[0:16,0:16]; n=noise(np.stack([xx,yy,xx*0],-1),4,9); e=np.minimum(np.minimum(xx,yy),np.minimum(15-xx,15-yy))
    a=np.full((16,16,1),255.); put=lambda n_,c:save(Image.fromarray(np.concatenate([c,a],-1).clip(0,255).astype('uint8'),'RGBA'),f'{A}/textures/item/red_button_{n_}.png')
    put('base',ramp(['2a2e38','3a404d','4b5262','616a7c'],n*.7+.25*(e<1)+.05)); put('warn',np.where(((xx+yy)//3%2==0)[...,None],hexc('ffc21a'),hexc('17171a')))
    put('red',ramp(['8f0505','c40c0c','ee1c14','ff5038','ffb09a'],.55-.10*(e<1)+.12*(n-.5)+.42*((xx-5)**2+(yy-4)**2<5)))
def clash_button():
    yy,xx=np.mgrid[0:16,0:16]; n=noise(np.stack([xx,yy,xx*0],-1),4,9); e=np.minimum(np.minimum(xx,yy),np.minimum(15-xx,15-yy)); a=np.full((16,16,1),255.)
    put=lambda n_,c:save(Image.fromarray(np.concatenate([c,a],-1).clip(0,255).astype('uint8'),'RGBA'),f'{A}/textures/item/clash_button_{n_}.png'); shine=.55-.10*(e<1)+.12*(n-.5)+.42*((xx-5)**2+(yy-4)**2<5)
    put('warn',np.where(((xx+yy)//3%2==0)[...,None],hexc('e8ecf4'),hexc('17171a'))); put('blue',ramp(['0a3f8f','0f6fd0','1f9bff','62c8ff','c8f0ff'],shine)); put('green',ramp(['1c6a10','2f9a18','55d022','98f050','e0ffb0'],shine))
def race_button():
    yy,xx=np.mgrid[0:16,0:16]; n=noise(np.stack([xx,yy,xx*0],-1),4,9); e=np.minimum(np.minimum(xx,yy),np.minimum(15-xx,15-yy)); a=np.full((16,16,1),255.)
    put=lambda n_,c:save(Image.fromarray(np.concatenate([c,a],-1).clip(0,255).astype('uint8'),'RGBA'),f'{A}/textures/item/race_button_{n_}.png'); shine=.55-.10*(e<1)+.12*(n-.5)+.42*((xx-5)**2+(yy-4)**2<5)
    put('warn',np.where(((xx//2+yy//2)%2==0)[...,None],hexc('f4f4f0'),hexc('17171a'))); put('pink',ramp(['7a1254','a81c74','d83a9c','ff78c8','ffc4e8'],shine)); put('mint',ramp(['1f8a68','36b58c','62dcb2','aef8dc','e8fff6'],shine))
def omega_hide():
    # Tileable streaks of heat for the Omega Rex below half health; drawn additively, so black is clear.
    n=256; y,x=np.mgrid[0:n,0:n]/n*2*np.pi; f=np.zeros((n,n))
    for a,b,k,p in((5,3,1.,0),(-7,8,.8,1.3),(13,-5,.6,2.1),(9,14,.5,4.),(-21,11,.35,.7)): f+=k*np.sin(a*x+b*y+p+1.2*np.sin(3*y+p)+.9*np.cos(2*x-p))
    f=np.clip(1-np.abs(f)/.62,0,1); f=np.round(f*5)/5
    save(Image.fromarray(np.dstack([255*np.clip(.16+f,0,1),150*f**1.6+14,70*f**3+4,np.full((n,n),255)]).astype('uint8'),'RGBA'),A+'/textures/entity/omega_hide.png')

if __name__=='__main__':
    save(Image.new('RGBA',(4,4),(255,255,255,255)),A+'/textures/entity/white.png'); omega_hide(); red_button(); clash_button(); race_button(); bloodmoon()
    item_art(); block_art(); armor_layers(); smoke(); it=client(); data()
    arena('arena_verdant',['mossy_stone_bricks','stone_bricks','cracked_stone_bricks','moss_block'],'stone_bricks','mossy_stone_bricks','chiseled_stone_bricks','jack_o_lantern','moss_carpet',3)
    arena('arena_scorched',['smooth_sandstone','cut_sandstone','sandstone','red_sandstone'],'cut_sandstone','sandstone','chiseled_red_sandstone','glowstone','dead_bush',5)
    arena('arena_frozen',['packed_ice','deepslate_tiles','cracked_deepslate_tiles','snow_block'],'deepslate_bricks','cracked_deepslate_bricks','chiseled_deepslate','sea_lantern','snow',7); fossil()
    # icon
    om=dinos.CREATURES[10].build(A+'/dino_models',A+'/textures/entity'); im=om.preview(256,yaw=-140,pitch=-6); a=np.asarray(im).astype(float); bg=np.all(a==[150,178,196],-1); yy,xx=np.mgrid[0:256,0:256]
    sky=ramp(['1a0a14','2e0f1c','551a1e','8c2c1c','cc5418','f28a2a','ffc45a'],yy/300+.12); a=np.where(bg[...,None],sky,a); save(Image.fromarray(a.astype(np.uint8)).resize((128,128),Image.LANCZOS),A+'/icon.png')
    import sys
    if len(sys.argv)>1:
        S=80; cols=16; sh=Image.new('RGB',(S*cols,S*((len(sheet)+cols-1)//cols)),(96,100,108))
        for i,im in enumerate(sheet): q=im.convert('RGBA').resize((S-8,S-8),Image.NEAREST); sh.paste(q,(S*(i%cols)+4,S*(i//cols)+4),q)
        sh.save(sys.argv[1])
    print(len(it),'items')
