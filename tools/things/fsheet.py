import json,sys,os,glb,numpy as np
from PIL import Image,ImageDraw
order=json.load(open('order.json')); T=np.load('text.npy'); T=T/np.linalg.norm(T,axis=1,keepdims=True); AZ=range(0,360,45)
def area(p,az):
    a=np.radians(az); x=p[:,0]*np.cos(a)-p[:,2]*np.sin(a); i=((x+1)*39.9).astype(int)*80+((p[:,1]+1)*39.9).astype(int); return len(np.unique(i))
V={}
def vec(t):
    if t in order: return T[order.index(t)]
    if t not in V:
        import texts; V[t]=texts.emb(t)
    return V[t]
def best(t,z):
    e=z['e'].astype('f'); v=e@vec(t.split('#')[0])*100; p=z['p'][::4]/32000.; A=np.array([area(p,a) for a in AZ],float); return int(np.argmax(v+5*A/A.max()))*45, float(v.max())
def sheet(L,out,s=150,cols=10):
    W=Image.new('RGB',(cols*s,-(-len(L)//cols)*(s+14))); d=ImageDraw.Draw(W); 
    for i,(j,t,u) in enumerate(L):
        z=np.load('fin/%s.npz'%u); az,_=best(t,z); m=max(1,len(z['p'])//45000)
        im=glb.draw(z['p'][::m]/32000.,z['n'][::m]/127.,z['c'][::m],az,s); W.paste(Image.fromarray(im),(i%cols*s,i//cols*(s+14))); d.text((i%cols*s+2,i//cols*(s+14)+s+1),f'{j} {t}')
    W.save(out)
if __name__=='__main__':
    P=[(j,t,u) for j,(t,u) in enumerate(json.load(open(sys.argv[1])))][int(sys.argv[2]):int(sys.argv[3])]; sheet([x for x in P if os.path.exists('fin/%s.npz'%x[2])],sys.argv[4])
