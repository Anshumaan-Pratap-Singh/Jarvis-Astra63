# Fetches the chosen models, turns each into dots, throws away stray parts and packs it. Args: picks.json workers
import json,sys,os,time,numpy as np,gzip,batch,glb,pack
from scipy import ndimage as nd
from multiprocessing import Pool
def tidy(p):
    """What belongs to the thing: far-away small parts go."""
    G=56; i=((p-p.min(0))/(np.ptp(p,0).max()+1e-9)*(G-1)).astype(int); g=np.zeros((G,)*3,bool); g[tuple(i.T)]=1
    l,k=nd.label(nd.binary_dilation(g,np.ones((3,3,3)))); w=l[tuple(i.T)]; m=np.bincount(w,minlength=k+1)/len(p); keep=np.ones(k+1,bool)
    full=np.ptp(p,0).max()
    for a in np.argsort(m)[:]:
        if a==0 or m[a]==0 or m[a]>.03: continue
        t=keep.copy(); t[a]=False; q=p[t[w]]
        keep[a]=False
        if not len(q): keep[a]=True
    if np.ptp(p[keep[w]],0).max()<full*.8: return keep[w]   # only worth it when they made it small
    return np.ones(len(p),bool)
def one(j):
    t,u=j; f='fin/%s.npz'%u
    if os.path.exists(f): return u,1
    try:
        old='pts/%s.npz'%u
        b=batch.get(u); p,n,q=glb.sample(b,110000); k=tidy(p); p,n,q=p[k],n[k],q[k]; p=glb.fit(p); s,n=glb.visible(p.astype(np.float32),n.astype(np.float32),22,150); p,n,q=p[s],n[s],q[s]
        im=np.stack([glb.draw(p[::3],n[::3],q[::3],a) for a in batch.AZ]).astype(np.float32)/255; x=((im-[.48145466,.4578275,.40821073])/[.26862954,.26130258,.27577711]).astype(np.float32).transpose(0,3,1,2)
        e=batch.S.run(None,{batch.S.get_inputs()[0].name:x})[0]; e/=np.linalg.norm(e,axis=1,keepdims=True)
        np.savez(f,p=(p*32000).astype(np.int16),n=(n*127).astype(np.int8),c=q,e=e.astype(np.float16)); return u,1
    except Exception as x: return u,type(x).__name__+' '+str(x)[:80]
if __name__=='__main__':
    os.makedirs('fin',exist_ok=True); L=json.load(open(sys.argv[1])); a=time.time(); bad={}; print(len(L),flush=True)
    with Pool(int(sys.argv[2]),batch.init) as P:
        for i,(u,r) in enumerate(P.imap_unordered(one,L)):
            if r!=1: bad[u]=r
            if i%50==0: print(i,len(bad),int(time.time()-a),flush=True)
    json.dump(bad,open('finbad.json','w')); print('END',len(bad),flush=True)
