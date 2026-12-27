"""Tiny modelling kit: bones + boxes -> model JSON, solid-textured skin, glow map and preview."""
import json, math
import numpy as np
from PIL import Image

def rot(rx, ry, rz):
    a, b, c = (math.radians(v) for v in (rx, ry, rz))
    X = np.array([[1,0,0],[0,math.cos(a),-math.sin(a)],[0,math.sin(a),math.cos(a)]])
    Y = np.array([[math.cos(b),0,math.sin(b)],[0,1,0],[-math.sin(b),0,math.cos(b)]])
    Z = np.array([[math.cos(c),-math.sin(c),0],[math.sin(c),math.cos(c),0],[0,0,1]])
    return Z @ Y @ X

def noise(p, scale, seed=0):
    q = np.asarray(p, float) / scale + 1000.5
    i = np.floor(q).astype(np.int64); f = q - i; f = f*f*(3-2*f)
    def h(x, y, z):
        n = (x*374761393 + y*668265263 + z*2147483647 + seed*1274126177) & 0xffffffff
        n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
        return ((n ^ (n >> 16)) & 0xffff) / 65535.0
    r = 0
    for dx in (0,1):
        for dy in (0,1):
            for dz in (0,1):
                w = (f[...,0] if dx else 1-f[...,0])*(f[...,1] if dy else 1-f[...,1])*(f[...,2] if dz else 1-f[...,2])
                r = r + w*h(i[...,0]+dx, i[...,1]+dy, i[...,2]+dz)
    return r

def hexc(s): return np.array([int(s[k:k+2],16) for k in (0,2,4)], float)
def ramp(cols, t):
    c = np.array([hexc(x) for x in cols]); n = len(c)
    return c[np.clip((np.clip(t,0,.9999)*n).astype(int),0,n-1)]

class Bone:
    def __init__(s, m, name, parent, pivot, r):
        s.m, s.name, s.parent, s.pivot, s.r, s.boxes = m, name, parent, tuple(map(float,pivot)), tuple(map(float,r)), []
    def box(s, x, y, z, w, h, d, mat='skin', grow=0):
        s.boxes.append(dict(o=(x,y,z), s=(max(1,round(w)),max(1,round(h)),max(1,round(d))), mat=mat, grow=grow)); return s
    def world(s):
        R, T = rot(*s.r), np.array(s.pivot)
        if s.parent:
            PR, PT = s.m.bones[s.parent].world(); return PR@R, PR@T+PT
        return R, T

class Model:
    def __init__(s, name, paint): s.name, s.paint, s.bones = name, paint, {}
    def bone(s, name, parent=None, pivot=(0,0,0), r=(0,0,0)):
        b = Bone(s, name, parent, pivot, r); s.bones[name] = b; return b
    def pack(s):
        items = [(b, x) for b in s.bones.values() for x in b.boxes]
        items.sort(key=lambda t: -(t[1]['s'][2]+t[1]['s'][1]))
        for W, H in ((64,64),(128,64),(128,128),(256,128),(256,256),(512,256),(512,512),(1024,512)):
            x = y = row = 0; ok = True
            for _, bx in items:
                w, h, d = bx['s']; bw, bh = 2*(w+d), d+h
                if bw > W: ok = False; break
                if x+bw > W: x, y, row = 0, y+row, 0
                if y+bh > H: ok = False; break
                bx['uv'] = (x, y); x += bw; row = max(row, bh)
            if ok: s.size = (W, H); return
        raise ValueError(s.name+' too large')
    def faces(s, bx):
        """yield (rect, corner grid fn, normal); grid gives bone-space pixel centres."""
        (x,y,z),(w,h,d),(u,v) = bx['o'], bx['s'], bx['uv']
        def g(nu, nv, f):
            a, b = np.meshgrid((np.arange(nu)+.5), (np.arange(nv)+.5)); return np.stack(np.broadcast_arrays(*f(a,b)),-1).astype(float)
        yield 'top',(u+d,v,w,d), g(w,d,lambda a,b:(x+a,y+0*a,z+d-b)),(0,-1,0)
        yield 'bot',(u+d+w,v,w,d), g(w,d,lambda a,b:(x+a,y+h+0*a,z+d-b)),(0,1,0)
        yield 'west',(u,v+d,d,h), g(d,h,lambda a,b:(x+0*a,y+b,z+d-a)),(-1,0,0)
        yield 'north',(u+d,v+d,w,h), g(w,h,lambda a,b:(x+a,y+b,z+0*a)),(0,0,-1)
        yield 'east',(u+d+w,v+d,d,h), g(d,h,lambda a,b:(x+w+0*a,y+b,z+a)),(1,0,0)
        yield 'south',(u+d+w+d,v+d,w,h), g(w,h,lambda a,b:(x+w-a,y+b,z+d+0*a)),(0,0,1)
    def build(s, model_dir, tex_dir):
        s.pack(); W, H = s.size
        img = np.zeros((H,W,4)); glow = np.zeros((H,W,4))
        for b in s.bones.values():
            R, T = b.world()
            for bx in b.boxes:
                for face,(u,v,w,h),P,n in s.faces(bx):
                    wp = P@R.T + T; wn = R@np.array(n,float)
                    rgb, a, gl = s.paint(dict(face=face, p=P, wp=wp, n=wn, w=w, h=h, bone=b.name, mat=bx['mat'], box=bx))
                    img[v:v+h,u:u+w,:3] = rgb; img[v:v+h,u:u+w,3] = a
                    if gl is not None:
                        m = np.broadcast_to(gl,(h,w)); glow[v:v+h,u:u+w,:3] = rgb; glow[v:v+h,u:u+w,3] = np.where(m,255,0)
        s.img = img.clip(0,255).astype(np.uint8); s.glow = glow.clip(0,255).astype(np.uint8)
        Image.fromarray(s.img).save(f'{tex_dir}/{s.name}.png')
        s.has_glow = bool(s.glow[...,3].any())
        if s.has_glow: Image.fromarray(s.glow).save(f'{tex_dir}/{s.name}_glow.png')
        json.dump(dict(texture=[W,H], bones=[dict(name=b.name, parent=b.parent, pivot=[round(q,3) for q in b.pivot], rotation=[round(q,3) for q in b.r],
            boxes=[dict(uv=bx['uv'], origin=[round(q,3) for q in bx['o']], size=bx['s'], grow=bx['grow']) for bx in b.boxes]) for b in s.bones.values()]),
            open(f'{model_dir}/{s.name}.json','w'), separators=(',',':'))
        return s
    def preview(s, size=420, yaw=-125, pitch=-14):
        """orthographic splat render of every texel (z-buffered)."""
        V = rot(pitch,0,0)@rot(0,yaw,0); P=[];C=[];N=[]
        for b in s.bones.values():
            R,T = b.world()
            for bx in b.boxes:
                for _,(u,v,w,h),g,n in s.faces(bx):
                    P.append((g@R.T+T).reshape(-1,3)); C.append(s.img[v:v+h,u:u+w].reshape(-1,4)); N.append(np.repeat((R@np.array(n,float))[None],w*h,0))
        P=np.concatenate(P)@V.T; C=np.concatenate(C).astype(float); N=np.concatenate(N)
        k=C[:,3]>30; P,C,N=P[k],C[k],N[k]
        lo,hi=P.min(0),P.max(0); sc=(size-20)/max(hi[0]-lo[0],hi[1]-lo[1])
        out=np.full((size,size,3),(150,178,196),float); zb=np.full((size,size),1e9)
        shade=np.clip(.72-.28*N[:,1]+.12*np.abs(N[:,0]),.4,1.05)
        off=((size-(hi-lo)*sc)/2); r=int(math.ceil(sc*.75))
        X=((P[:,0]-lo[0])*sc+off[0]); Y=((P[:,1]-lo[1])*sc+off[1])
        o=np.argsort(-P[:,2]); X,Y,Z,C,shade=X[o],Y[o],P[o,2],C[o],shade[o]
        for dx in range(-r//2,r//2+1):
            for dy in range(-r//2,r//2+1):
                xi=(X+dx).astype(int).clip(0,size-1); yi=(Y+dy).astype(int).clip(0,size-1)
                np.minimum.at(zb,(yi,xi),Z)
        for dx in range(-r//2,r//2+1):
            for dy in range(-r//2,r//2+1):
                xi=(X+dx).astype(int).clip(0,size-1); yi=(Y+dy).astype(int).clip(0,size-1)
                k=Z<=zb[yi,xi]+.35; out[yi[k],xi[k]]=C[k,:3]*shade[k,None]
        return Image.fromarray(out.clip(0,255).astype(np.uint8))
