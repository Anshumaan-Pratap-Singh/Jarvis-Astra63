# Turns every model that was found good by eye into a file of boxes, with the names it is found by and its maker.
# Args: folder for the files, workers
import hashlib,shutil,json,os,re,sys,numpy as np,pack,names,review,own
from fsheet import best
from multiprocessing import Pool
WANT=12000
LIC={'by':'CC BY 4.0','cc0':'CC0 1.0'}
def tint(c,rgb):
    l=c@np.array([.3,.59,.11]); l=l/max(np.median(l),1); return (np.array(rgb)*l.clip(.35,1.45)[:,None]).clip(0,255)
def lift(c):
    """Nearly black things can't be seen against the dark."""
    l=c@np.array([.3,.59,.11]); q=np.percentile(l,70)
    if q>=88: return c
    g=np.log(88/255)/np.log(max(q,14)/255); return 255*(c/255.)**max(g,.45)
def shape(t,u,key):
    z=np.load('fin/%s.npz'%u); p,n,c=z['p']/32000.,z['n']/127.,z['c'].astype(float); az,_=best(t,z); s,j=key
    if j in review.TINT[s]: c=tint(c,review.TINT[s][j])
    if key in review.CROP: k=p[:,1]>review.CROP[key]; p,n,c=p[k],n[k],c[k]
    if key in review.NEAR: k=np.linalg.norm(p[:,[0,2]]-np.median(p[:,[0,2]],0),axis=1)<review.NEAR[key]; p,n,c=p[k],n[k],c[k]
    c=lift(c); p,n=pack.fitturn(p,n,(az+review.TURN[s].get(j,0))%360)
    if j in review.TILT[s]:
        a=np.radians(review.TILT[s][j]); R=np.array([[1,0,0],[0,np.cos(a),-np.sin(a)],[0,np.sin(a),np.cos(a)]]); p,n=p@R.T,n@R.T
    p=p-(p.max(0)+p.min(0))/2; return p/np.linalg.norm(p,axis=1).max()*.999,n,c
def one(x):
    t,u,key=x; f=names.slug(t); k=hashlib.md5(repr((t,u,WANT)+(tuple(review.__dict__[d].get(key[0],{}).get(key[1]) for d in('TINT','TURN','TILT'))+(review.CROP.get(key),) if u else ())).encode()).hexdigest(); h=f'packed/{k}'
    if not os.path.exists(h):
        b=pack.pack(*(shape(t,u,key) if u else own.shape(t)),WANT if u else 16000); open(h+'~','wb').write(b); os.rename(h+'~',h)
    shutil.copyfile(h,f'{OUT}/{f}.thing'); return t,os.path.getsize(h)
def chosen():
    """The good ones: (thing, model, place in its list). The first with a name keeps it."""
    out=[(t,None,None) for t in own.OWN]; seen=set(own.OWN)
    for s,f in review.LISTS.items():
        if not os.path.exists(f): continue
        for j,(t,u) in enumerate(json.load(open(f))):
            t=t.split('#')[0]
            if j in review.DROP[s] or t in seen or not os.path.exists('fin/%s.npz'%u): continue
            seen.add(t); out.append((t,u,(s,j)))
    return out
if __name__=='__main__':
    OUT=sys.argv[1]; os.makedirs(OUT,exist_ok=True); L=chosen(); R={r[0]:r for r in json.load(open('rows.json')) if r[0] in {x[1] for x in L}}
    for f in os.listdir(OUT):
        if f.endswith('.thing'): os.remove(f'{OUT}/{f}')
    with Pool(int(sys.argv[2])) as P: size=dict(P.imap_unordered(one,L,8))
    used=set(); lines=[]
    own={names.names(t)[0] for t,_,_ in L}
    for t,u,k in L:
        a=names.names(t); a=[a[0]]+[x for x in a[1:] if x not in own and x not in used]; used|=set(a); lines.append('|'.join([names.slug(t)]+(['='+names.written(t)] if names.written(t) else [])+a))
    open(f'{OUT}/names.txt','w').write('\n'.join(lines)+'\n')
    clean=lambda s:re.sub(r'\s+',' ',s).strip()
    open(f'{OUT}/credits.txt','w').write('\n'.join(sorted(f"{names.names(t)[0].capitalize()}: “{clean(R[u][1])}” by {clean(R[u][6]) or 'an unnamed maker'}, {LIC[R[u][2]]}, https://sketchfab.com/3d-models/{u}" for t,u,_ in L if u))+'\n')
    print(len(L),'things',sum(size.values())//1024,'KB')
