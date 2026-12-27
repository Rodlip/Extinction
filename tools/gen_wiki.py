"""Pictures for WIKI/, drawn from the mod's own models, textures and recipes. The pages themselves are written by hand.

python3 tools/gen_wiki.py          redraw everything in WIKI/Assets
python3 tools/gen_wiki.py --check  only look for broken links, missing pictures and pictures nobody uses
"""
import glob, json, math, os, re, sys, tempfile
import numpy as np
from PIL import Image, ImageDraw
import dinos
from rig import Model, hexc, noise, ramp, rot

ROOT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..'); WIKI=os.path.join(ROOT,'WIKI'); OUT=os.path.join(WIKI,'Assets')
A=os.path.join(ROOT,'src/main/resources/assets/extinction'); D=os.path.join(ROOT,'src/main/resources/data/extinction')
def save(im,path):
    path=os.path.join(OUT,path); os.makedirs(os.path.dirname(path),exist_ok=True); im.save(path,optimize=True)
def tex(path): return np.asarray(Image.open(f'{A}/textures/{path}.png').convert('RGBA'))

# ---- a small software renderer: textured parallelograms, orthographic, with a depth buffer ------------------
def render(quads,size,yaw,pitch,pad=.05,ss=2,light=(-.35,-.85,-.55)):
    """quads: (corner, along u, along v, pixels[h,w,4], glows). y points down, -z is forward; yaw 0 looks it in the face."""
    V=np.diag((-1,1,1))@rot(-pitch,0,0)@rot(0,180-yaw,0); S=size*ss; L=np.array(light)/np.linalg.norm(light); P=[]
    for o,u,v,px,gl in quads: P.append((V@o,V@u,V@v,px,gl))
    pts=np.concatenate([[o,o+u,o+v,o+u+v] for o,u,v,_,_ in P]); lo,hi=pts.min(0),pts.max(0); sc=S*(1-2*pad)/max(hi[0]-lo[0],hi[1]-lo[1]); off=(S-(lo+hi)[:2]*sc)/2
    img=np.zeros((S,S,4)); zb=np.full((S,S),-1e9)
    for o,u,v,px,gl in P:
        h,w=px.shape[:2]; a=np.array([[u[0],v[0]],[u[1],v[1]]])*sc; det=np.linalg.det(a)
        if abs(det)<1e-6: continue
        n=np.cross(u,v); n=n/np.linalg.norm(n); n=n if n[2]>0 else -n
        o2=o[:2]*sc+off; c=np.array([o2,o2+a[:,0],o2+a[:,1],o2+a[:,0]+a[:,1]]); x0,y0=np.floor(c.min(0)).astype(int).clip(0,S-1); x1,y1=(np.ceil(c.max(0)).astype(int)+1).clip(1,S)
        yy,xx=np.mgrid[y0:y1,x0:x1]; q=np.stack([xx+.5-o2[0],yy+.5-o2[1]]); s,t=np.tensordot(np.linalg.inv(a),q,1)
        ok=(s>=0)&(s<1)&(t>=0)&(t<1); z=o[2]+s*u[2]+t*v[2]; ok&=z>zb[y0:y1,x0:x1]+1e-4
        if not ok.any(): continue
        col=px[(t*h).astype(int).clip(0,h-1),(s*w).astype(int).clip(0,w-1)]; ok&=col[...,3]>40
        shade=1 if gl else np.clip(.66+.44*max(0,n@(-L*[1,1,-1])),0,1.06)
        img[y0:y1,x0:x1][ok]=np.concatenate([col[...,:3][ok]*shade,np.full((ok.sum(),1),255.)],1); zb[y0:y1,x0:x1][ok]=z[ok]
    rgb,al=img[...,:3],img[...,3:]/255; k=lambda x:x.reshape(size,ss,size,ss,-1).mean((1,3)); m=k(al); c=k(rgb*al)/np.maximum(m,1e-6)
    return Image.fromarray(np.concatenate([c.clip(0,255),m*255],-1).astype(np.uint8),'RGBA')

def box_quads(o,s,uv,img,glow,R,T,grow=0):
    """One Minecraft model box, unfolded the usual way."""
    (x,y,z),(w,h,d),(u,v)=[np.array(q,float) for q in(o,s,uv)]; g=grow; x-=g;y-=g;z-=g; W,H,Dp=w+2*g,h+2*g,d+2*g
    F=((u+d,v,w,d,(x,y,z+Dp),(W,0,0),(0,0,-Dp)),(u+d+w,v,w,d,(x,y+H,z+Dp),(W,0,0),(0,0,-Dp)),(u,v+d,d,h,(x,y,z+Dp),(0,0,-Dp),(0,H,0)),(u+d,v+d,w,h,(x,y,z),(W,0,0),(0,H,0)),(u+d+w,v+d,d,h,(x+W,y,z),(0,0,Dp),(0,H,0)),(u+2*d+w,v+d,w,h,(x+W,y,z+Dp),(-W,0,0),(0,H,0)))
    out=[]
    for a,b,pw,ph,c,du,dv in F:
        a,b,pw,ph=int(a),int(b),int(pw),int(ph); px=img[b:b+ph,a:a+pw].astype(float)
        if not px.size: continue
        c,du,dv=(np.array(q,float) for q in(c,du,dv)); out.append((R@c+T,R@du,R@dv,px,False))
        if glow is not None:
            gp=glow[b:b+ph,a:a+pw].astype(float)
            if gp[...,3].any(): e=R@np.cross(du,dv); e=e/np.linalg.norm(e); mid=R@(c+du/2+dv/2-np.array([x+W/2,y+H/2,z+Dp/2])); e=e if e@mid>0 else -e; out.append((R@c+T+e*.02,R@du,R@dv,gp,True))
    return out
def model_quads(m,hide=(),turn={}):
    with tempfile.TemporaryDirectory() as t: m.build(t,t)
    for n,r in turn.items(): m.bones[n].r=tuple(np.add(m.bones[n].r,r))
    def hidden(b): return any(b.name.startswith(h) for h in hide) or b.parent and hidden(m.bones[b.parent])
    return [q for b in m.bones.values() if not hidden(b) for x in b.boxes for q in box_quads(x['o'],x['s'],x['uv'],m.img,m.glow if m.has_glow else None,*b.world(),x['grow'])]
def trim(im,pad=14):
    b=im.getbbox(); c=im.crop(b); o=Image.new('RGBA',(c.width+2*pad,c.height+2*pad)); o.paste(c,(pad,pad)); return o
def views(name,quads,folder='Creatures',size=640,yaw=38,pitch=14):
    save(trim(render(quads,size,yaw,pitch)),f'{folder}/{name}.png')
    ims=[trim(render(quads,380,y,4),10) for y in(0,90,180)]; h=max(i.height for i in ims); sh=Image.new('RGBA',(sum(i.width for i in ims)+40,h)); x=0
    for i in ims: sh.paste(i,(x,h-i.height)); x+=i.width+20
    save(sh,f'{folder}/{name}_views.png')

# ---- creatures ------------------------------------------------------------------------------------------------
POSE=dict(velociraptor=dict(neck=(8,-14,0),jaw=(16,0,0)),dilophosaurus=dict(neck=(4,-12,0),jaw=(12,0,0)),tyrannosaurus=dict(jaw=(20,0,0),neck=(4,-10,0)),broodmother=dict(jaw=(18,0,0),neck=(4,-12,0)),omega_rex=dict(jaw=(20,0,0),neck=(4,-8,0)),red_giant=dict(arm_l=(-24,0,-14),arm_r=(-10,0,14),fore_l=(-24,0,0),fore_r=(-18,0,0)),
    pepper=dict(arm_l=(26,0,-6),arm_r=(-40,0,6),fore_l=(-70,0,0),fore_r=(-80,0,0),leg_l=(-34,0,0),shin_l=(50,0,0),leg_r=(22,0,0),shin_r=(24,0,0)),marble=dict(arm_l=(-40,0,-6),arm_r=(26,0,6),fore_l=(-80,0,0),fore_r=(-70,0,0),leg_r=(-34,0,0),shin_r=(50,0,0),leg_l=(22,0,0),shin_l=(24,0,0)))
WILD=('velociraptor','dilophosaurus','tyrannosaurus','triceratops','stegosaurus','brachiosaurus','pteranodon','dodo'); BOSSES=('broodmother','stonehide','skytyrant','omega_rex','red_giant'); EXTRA=('john_gleep','pepper','marble')
PARTS=(('skin','Hide'),('belly','Belly'),('accent','Markings'),('feather','Crest and feathers'),('membrane','Wing skin'),('horn','Horn and bone'),('crack','Glowing cracks'),('glow','Glow'),('eye','Eyes'))
def palette(m):
    p=m.paint; v=dict(zip(p.__code__.co_freevars,(c.cell_contents for c in p.__closure__ or ())))
    if 'skin' in v and callable(v['skin']): p=v['skin']; v=dict(zip(p.__code__.co_freevars,(c.cell_contents for c in p.__closure__)))
    mats={x['mat'] for b in m.bones.values() if not b.name.startswith('saddle') for x in b.boxes}; use=dict(feather='feather' in mats,membrane='membrane' in mats,glow='glow' in mats,horn=bool(mats&{'horn'}))
    return v.get('pattern'),[(k,n,(v[k],) if isinstance(v[k],str) else v[k]) for k,n in PARTS if v.get(k) and use.get(k,True)]
def swatches(name,rows):
    for k,_,cols in rows:
        im=Image.new('RGBA',(36*len(cols),24)); d=ImageDraw.Draw(im)
        for i,c in enumerate(cols): d.rectangle((i*36,0,i*36+35,23),fill='#'+c)
        save(im,f'Palettes/{name}_{k}.png')
def creatures():
    info={}
    for m in dinos.CREATURES:
        if m.name not in WILD+BOSSES+EXTRA: continue
        hide=('saddle','rock','maw','lid'); turn=POSE.get(m.name,{}); rest={n:m.bones[n].r for n in turn}
        views(m.name,model_quads(m,hide,turn))
        if m.name in WILD and any(b.startswith('saddle') for b in m.bones):
            for n,r in rest.items(): m.bones[n].r=r
            save(trim(render(model_quads(m,('rock','hide'),turn),520,130,20)),f'Creatures/{m.name}_saddled.png')
        for n,r in rest.items(): m.bones[n].r=r
        if m.name in WILD+BOSSES: info[m.name]=palette(m); swatches(m.name,info[m.name][1])
    return info

# ---- people: a player-shaped figure, for Kagero and for the armor -------------------------------------------------
LIMBS=dict(head=((-4,-8,-4),(8,8,8),(0,0),(0,0,0)),body=((-4,0,-2),(8,12,4),(16,16),(0,0,0)),arm_r=((-3,-2,-2),(4,12,4),(40,16),(-5,2,0)),arm_l=((-1,-2,-2),(4,12,4),(32,48),(5,2,0)),leg_r=((-2,0,-2),(4,12,4),(0,16),(-1.9,12,0)),leg_l=((-2,0,-2),(4,12,4),(16,48),(1.9,12,0)))
OVER=dict(head=(32,0),body=(16,32),arm_r=(40,32),arm_l=(48,48),leg_r=(0,32),leg_l=(0,48)); STANCE=dict(arm_r=(-18,0,6),arm_l=(12,0,-6),leg_r=(10,0,2),leg_l=(-12,0,-2))
def figure(img,glow=None,over=False,only=None,uvs=None,grow=0):
    q=[]
    for n,(o,s,uv,p) in LIMBS.items():
        if only and n not in only: continue
        R,T=rot(*STANCE.get(n,(0,0,0))),np.array(p,float); q+=box_quads(o,s,(uvs or {}).get(n,uv),img,glow,R,T,grow)
        if over: q+=box_quads(o,s,OVER[n],img,None,R,T,.5 if n=='head' else .28)
    return q
def moved(quads,R,T,s=1): return [(R@(o*s)+T,R@u*s,R@v*s,px,g) for o,u,v,px,g in quads]
def kagero():
    skin=tex('entity/last_owner'); q=figure(skin,tex('entity/last_owner_glow'),True); q+=moved(model_quads(dinos.kasa()),np.eye(3),np.array([0,0,0]))
    R=rot(*STANCE['arm_r']); q+=moved(model_quads(dinos.katana()),R@rot(78,0,0),R@np.array([-1,9,-1])+np.array([-5,2,0]),.95); views('last_owner',q,yaw=30)
def armor():
    grey=np.zeros((64,64,4)); yy,xx=np.mgrid[0:64,0:64]; grey[...,:3]=(148+10*((xx//2+yy//2)%2))[...,None]; grey[...,3]=255; row=[]
    leg={'arm_l':(40,16),'leg_l':(0,16)}
    for t in('amber','cretacite','pyrolite','iridium'):
        a,b=tex(f'entity/equipment/humanoid/{t}'),tex(f'entity/equipment/humanoid_leggings/{t}')
        a=a.copy(); a[16:20,48:52,3]=0  # the caps under the sleeves, which would float below the hands
        q=figure(grey)+figure(b,only=('body','leg_r','leg_l'),uvs=leg,grow=.5)+figure(a,only=('head','body','arm_r','arm_l'),uvs=leg,grow=1)+figure(a,only=('leg_r','leg_l'),uvs=leg,grow=1)
        im=trim(render(q,520,32,10)); save(im,f'Armor/{t}.png'); row.append(im)
    h=max(i.height for i in row); sh=Image.new('RGBA',(sum(i.width for i in row)+60,h)); x=0
    for i in row: sh.paste(i,(x,h-i.height)); x+=i.width+20
    save(sh,'Armor/all_sets.png')

# ---- blocks and items -------------------------------------------------------------------------------------------
def ground(name):
    """Stand-ins for the vanilla rock an ore sits in, drawn here."""
    yy,xx=np.mgrid[0:16,0:16]; p=np.stack([xx,yy,xx*0],-1); c=dict(stone=('6b6b6b','777777','828282','8c8c8c'),deepslate=('3a3a3f','46464b','525258','5e5e64'),netherrack=('4c1f1f','5e2727','713232','864040'),end_stone=('cfd29a','d9dca6','e2e5b4','ecefc4'))[name]
    s=np.array([1,2.6,1]) if name=='deepslate' else 1; return np.concatenate([ramp(c,noise(p*s,2.3,11)*.6+noise(p*s,1.1,5)*.4),np.full((16,16,1),255.)],-1)
def picture(ref,textures):
    while ref.startswith('#'): ref=textures[ref[1:]]
    ns,p=ref.split(':') if ':' in ref else ('minecraft',ref); im=tex(p) if ns=='extinction' else ground(p.split('/')[-1]); return im[:im.shape[1]].astype(float) if im.shape[0]>im.shape[1] and p.endswith('chicxulub') else im.astype(float)
FACES=dict(up=((0,1,0),(1,0,0),(0,0,1)),down=((0,0,1),(1,0,0),(0,0,-1)),north=((1,1,0),(-1,0,0),(0,-1,0)),south=((0,1,1),(1,0,0),(0,-1,0)),west=((0,1,0),(0,0,1),(0,-1,0)),east=((1,1,1),(0,0,-1),(0,-1,0)))
def element_quads(path):
    j=json.load(open(f'{A}/models/{path}.json')); T=j['textures']; E=j.get('elements') or [{'from':[0,0,0],'to':[16,16,16],'faces':{f:dict(uv=[0,0,16,16],texture='#all') for f in FACES}}]; q=[]
    for k,e in enumerate(E):
        a,b=np.array(e['from'],float),np.array(e['to'],float); s=b-a; Q,piv=np.eye(3),np.zeros(3)
        if 'rotation' in e and 'axis' in e['rotation']: r=e['rotation']; g=[0,0,0]; g['xyz'.index(r['axis'])]=r['angle']; Q,piv=rot(*g),np.array(r['origin'],float)
        for f,d in e['faces'].items():
            c,du,dv=(np.array(v,float) for v in FACES[f]); u0,v0,u1,v1=d.get('uv',(0,0,16,16)); im=picture(d['texture'],T); H,W=im.shape[:2]; X=sorted((u0*W/16,u1*W/16)); Y=sorted((v0*H/16,v1*H/16))
            px=im[int(round(Y[0])):max(int(round(Y[1])),int(round(Y[0]))+1),int(round(X[0])):max(int(round(X[1])),int(round(X[0]))+1)]
            if u1<u0: px=px[:,::-1]
            if v1<v0: px=px[::-1]
            px=np.rot90(px,-(d.get('rotation',0)//90))
            o=Q@(a+c*s-piv)+piv; u,v=Q@(du*s),Q@(dv*s); n=np.cross(u,v); n=n/max(np.linalg.norm(n),1e-9); mid=o+u/2+v/2-(Q@(a+s/2-piv)+piv); n=n if n@mid>0 else -n; o=o+n*.01*(k%7)
            fl=np.array([1,-1,-1.]); q.append((o*fl,u*fl,v*fl,px,bool(e.get('light_emission'))))
    return q
BLOCKS=('amber_ore','deepslate_amber_ore','cretacite_ore','pyrolite_ore','iridium_ore','amber_block','cretacite_block','pyrolite_block','iridium_block','primeval_altar'); BUTTONS=('red_button','clash_button','race_button')
def icon(name):
    """The item the way an inventory shows it, 16 pixels made big."""
    if name in BLOCKS: return render(element_quads('block/'+name),128,-45,30,.04)
    if name in BUTTONS: return render(element_quads('item/'+name),128,-45,30,.04)
    if name.split('_blood')[0] in('bloodmoon','broken') and 'bloodmoon' in name: return blade(name)
    if name in VANILLA: return vanilla(name)
    im=Image.open(f'{A}/textures/item/{name}.png').convert('RGBA'); return im.crop((0,0,im.width,im.width)).resize((128,128),Image.NEAREST)
def blade(name,size=128): return render([(rot(0,0,40)@o,rot(0,0,40)@u,rot(0,0,40)@v,p,g) for o,u,v,p,g in element_quads('item/'+(name if name!='broken_bloodmoon' else 'broken_bloodmoon_0'))],size,0,0,.03)
def items():
    names=[os.path.basename(f)[:-5] for f in glob.glob(f'{A}/items/*.json')]
    for n in names: save(icon(n),f'Items/{n}.png')
    for n in BLOCKS+BUTTONS: q=element_quads(('block/' if n in BLOCKS else 'item/')+n); save(trim(render(q,300,-45,30),8),f'Blocks/{n}.png')
    save(trim(blade('bloodmoon',640),8),'Items/bloodmoon_large.png')
    row=[blade(f'broken_bloodmoon_{i}',260) for i in range(5)]; sh=Image.new('RGBA',(270*5,260))
    for i,im in enumerate(row): sh.paste(im,(i*270,0))
    save(sh,'Items/broken_bloodmoon_stages.png')
    sh=Image.new('RGBA',(8*76,2*76)); eggs=[n for n in WILD+BOSSES+('last_owner',)]
    for i,n in enumerate(eggs): sh.paste(icon(n+'_spawn_egg').resize((64,64),Image.NEAREST),(i%8*76+6,i//8*76+6))
    save(sh,'Items/spawn_eggs.png')

# ---- recipes: our own icons, and simple drawings for vanilla ingredients ------------------------------------------
VANILLA=dict(stick=('7a5230','9b6b3f'),leather=('8a4a26','b8683a'),feather=('c9ced6','f4f6fa'),stone_bricks=('6f6f6f','8d8d8d'),copper_ingot=('a84f33','e08a5f'),breeze_rod=('5a6fae','a9c2f2'))
ART=dict(stick=('............##..','...........###..','..........###...','.........###....','........###.....','.......###......','......###.......','.....###........','....###.........','...###..........','..###...........','..##............'),leather=('...##....##.....','..####..####....','.############...','.############...','..##########....','..##########....','..##########....','.############...','.############...','..####..####....','...##....##.....'),
    feather=('...........###..','.........#####..','.......#######..','......#######...','.....#######....','....#######.....','....######......','...#####........','...####.........','..##............','.##.............'),stone_bricks=('################','#######.########','#######.########','#######.########','................','###.########.###','###.########.###','###.########.###','................','#######.########','#######.########','#######.########','................','###.########.###','###.########.###','###.########.###'),
    copper_ingot=('........####....','......########..','....##########..','..###########...','.###########....','.#########......','..#####.........'),breeze_rod=('............###.','...........####.','..........####..','.........####...','........####....','.......####.....','......####......','.....####.......','....####........','...####.........','..####..........','..##............'))
def vanilla(n):
    a=ART[n]; dark,lite=(hexc(c) for c in VANILLA[n]); im=np.zeros((16,16,4)); top=(16-len(a))//2
    for y,r in enumerate(a):
        for x,c in enumerate(r):
            if c=='#': im[y+top,x]=[*(lite if (x*3+y*5)%7>2 else (lite+dark)/2),255]
            elif n=='stone_bricks': im[y+top,x]=[*dark,255]
    s=im[...,3]>0; e=s&~(np.roll(s,1,0)&np.roll(s,-1,0)&np.roll(s,1,1)&np.roll(s,-1,1)); im[e&(n!='stone_bricks')]=[*dark,255]
    return Image.fromarray(im.astype(np.uint8),'RGBA').resize((128,128),Image.NEAREST)
C=60
def slot(d,x,y): d.rectangle((x,y,x+C-4,y+C-4),fill='#8b8b93',outline='#4a4a55',width=2)
def put(im,name,x,y,count=1):
    i=icon(name.split(':')[-1]).resize((48,48),Image.NEAREST if name.split(':')[-1] not in BLOCKS+BUTTONS else Image.LANCZOS); im.paste(i,(x+4,y+4),i)
    if count>1: d=ImageDraw.Draw(im); d.text((x+39,y+38),str(count),fill='#22222a',font_size=17); d.text((x+37,y+36),str(count),fill='white',font_size=17)
def arrow(d,x,y): d.rectangle((x,y+10,x+24,y+18),fill='#5a5a66'); d.polygon(((x+24,y),(x+42,y+14),(x+24,y+28)),fill='#5a5a66')
def recipe(n):
    j=json.load(open(f'{D}/recipe/{n}.json')); t=j['type'].split(':')[-1]; res=j['result']
    if t=='smithing_transform':
        im=Image.new('RGBA',(C*3+146,C+20),'#c9c9d0'); d=ImageDraw.Draw(im)
        for i,k in enumerate(('template','base','addition')): slot(d,12+i*C,12); put(im,j[k],12+i*C,12)
        x=C*3; y=12
    else:
        im=Image.new('RGBA',(C*3+146,C*3+20),'#c9c9d0'); d=ImageDraw.Draw(im); P=j.get('pattern') or ['X']; key=j.get('key') or {'X':(j.get('ingredients') or [j.get('ingredient')])[0]}
        for r in range(3):
            for c in range(3): slot(d,12+c*C,12+r*C)
        oy,ox=(1,1) if P==['X'] else (0,0)
        for r,l in enumerate(P):
            for c,ch in enumerate(l):
                if ch!=' ': put(im,key[ch],12+(c+ox)*C,12+(r+oy)*C)
        x=C*3; y=12+C
    arrow(d,x+18,y+14); slot(d,x+72,y); put(im,res['id'],x+72,y,res.get('count',1)); ImageDraw.Draw(im).rectangle((0,0,im.width-1,im.height-1),outline='#6d6d78',width=3); save(im,f'Recipes/{n}.png')
def recipes():
    for f in glob.glob(f'{D}/recipe/*.json'):
        n=os.path.basename(f)[:-5]
        if json.load(open(f))['type'].split(':')[-1] in('crafting_shaped','crafting_shapeless','smithing_transform'): recipe(n)

# ---- is the wiki whole? -------------------------------------------------------------------------------------------
def check():
    pages=glob.glob(f'{WIKI}/**/*.md',recursive=True); used=set(); bad=[]; slug=lambda h:re.sub(r'[^\w\- ]','',h.strip().lower()).replace(' ','-'); heads={os.path.normpath(p):{slug(h) for h in re.findall(r'^#+ (.+)$',open(p).read(),re.M)} for p in pages}; linked=set()
    for p in pages:
        t=open(p).read()
        for l in re.findall(r'\]\(([^)]+)\)',t)+re.findall(r'src="([^"]+)"',t)+re.findall(r'href="([^"]+)"',t):
            if l.startswith('http'): continue
            if ' ' in l: bad.append(f'{os.path.relpath(p,WIKI)}: space in {l}'); continue
            f,_,a=l.partition('#'); q=os.path.normpath(os.path.join(os.path.dirname(p),f)) if f else os.path.normpath(p)
            if not os.path.exists(q): bad.append(f'{os.path.relpath(p,WIKI)}: missing {l}')
            elif a and a not in heads.get(q,{a}): bad.append(f'{os.path.relpath(p,WIKI)}: no heading #{a} in {f or "this page"}')
            used.add(q); linked|={q} if q!=os.path.normpath(p) else set()
    spare=[os.path.relpath(f,WIKI) for f in glob.glob(f'{OUT}/**/*.png',recursive=True) if os.path.normpath(f) not in used and '/Items/' not in f]; lost=[os.path.relpath(p,WIKI) for p in pages if os.path.normpath(p) not in linked and os.path.basename(p)!='README.md']
    print(f'{len(pages)} pages, {len(used)} things linked, {len(bad)} broken'); print('\n'.join(bad))
    if lost: print('pages nobody links to:',', '.join(lost))
    if spare: print(len(spare),'unused pictures:',', '.join(sorted(spare)))
    return not bad

# ---- arenas and digs, straight from the structure files ------------------------------------------------------------
def nbt(b):
    import struct
    p=3
    def take(f): nonlocal p; n=struct.calcsize(f); v=struct.unpack('>'+f,b[p:p+n])[0]; p+=n; return v
    def text(): nonlocal p; n=take('H'); v=b[p:p+n].decode(); p+=n; return v
    def pay(t):
        if t==1: return take('b')
        if t==3: return take('i')
        if t==6: return take('d')
        if t==8: return text()
        if t==9: k=take('b'); return [pay(k) for _ in range(take('i'))]
        out={}
        while (k:=take('b')): n=text(); out[n]=pay(k)
        return out
    return pay(10)
TINT=dict(mossy_stone_bricks='6f7a5a',stone_bricks='7f7f7f',cracked_stone_bricks='747474',moss_block='5a7030',jack_o_lantern='e08a24',moss_carpet='5f7834',smooth_sandstone='dccf9c',cut_sandstone='d8c994',sandstone='d6c68e',red_sandstone='b9632a',chiseled_stone_bricks='8a8a8a',chiseled_red_sandstone='b35c24',glowstone='f0c878',dead_bush='7a5a34',packed_ice='8fb4f0',deepslate_tiles='3a3a40',cracked_deepslate_tiles='34343a',snow_block='f4fafa',deepslate_bricks='4a4a50',cracked_deepslate_bricks='44444a',chiseled_deepslate='3c3c42',sea_lantern='c8ded6',snow='f8fcfc',bone_block='e2dcc2',primeval_altar='ff8a1c',chest='9a6a2c',barrel='82602f',coarse_dirt='77553b',gravel='837f7e',dirt='866043',packed_mud='8e6b50',lantern='ffcf6a')
def structures():
    import gzip
    for f in glob.glob(f'{D}/structure/*.nbt'):
        j=nbt(gzip.open(f).read()); names=[p.get('id',p.get('Name')).split(':')[-1] for p in j['palette']]; B={tuple(b['pos']):names[b['state']] for b in j['blocks'] if names[b['state']]!='air'}; q=[]
        for (x,y,z),n in B.items():
            c=hexc(TINT[n])*(1+.10*(noise(np.array([[x*3.1,y*2.7,z*3.3]]),1.7,4)[0]-.5)); px=np.array([[[*c.clip(0,255),255.]]]); flat=n in('snow','moss_carpet'); lit=n in('jack_o_lantern','glowstone','sea_lantern','lantern','primeval_altar')
            for k,(o,u,v,near) in enumerate((((0,0,0),(1,0,0),(0,0,1),(0,1,0)),((0,0,0),(1,0,0),(0,-1,0),(0,0,-1)),((1,0,0),(0,0,1),(0,-1,0),(1,0,0)))):
                nb=B.get((x+near[0],y+near[1],z+near[2]))
                if nb and nb not in('snow','moss_carpet','dead_bush','lantern'): continue
                if flat and k: continue
                q.append((np.array([x+o[0],-(y+1-(.93 if flat else 0)),z+o[2]],float),np.array(u,float),np.array([v[0],-v[1],v[2]],float),px,lit))
        save(trim(render(q,760,-38,42,ss=2)),f'Scenes/{os.path.basename(f)[:-4]}_layout.png')

if __name__=='__main__':
    if '--check' not in sys.argv: creatures(); kagero(); armor(); items(); recipes(); structures()
    sys.exit(0 if check() else 1)
