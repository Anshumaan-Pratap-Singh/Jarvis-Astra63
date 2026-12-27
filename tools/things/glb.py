import numpy as np,json,struct,io
from PIL import Image
Image.MAX_IMAGE_PIXELS=None
CT={5120:np.int8,5121:np.uint8,5122:np.int16,5123:np.uint16,5125:np.uint32,5126:np.float32}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}
def load(b):
    """triangles: P(n,3,3), UV or None..., returns per-face arrays + material list"""
    L=struct.unpack_from('<I',b,12)[0]; J=json.loads(b[20:20+L]); B=b[20+L+8:]
    if 'KHR_draco_mesh_compression' in J.get('extensionsRequired',[]): raise ValueError('draco')
    def acc(i):
        a=J['accessors'][i]; n=NC[a['type']]; t=np.dtype(CT[a['componentType']]); c=a['count']
        if 'bufferView' not in a: x=np.zeros((c,n),t)
        else:
            v=J['bufferViews'][a['bufferView']]; o=v.get('byteOffset',0)+a.get('byteOffset',0); s=v.get('byteStride',0) or t.itemsize*n
            if s==t.itemsize*n: x=np.frombuffer(B,t,c*n,o).reshape(c,n)
            else: x=np.lib.stride_tricks.as_strided(np.frombuffer(B,np.uint8,s*(c-1)+t.itemsize*n,o),(c,t.itemsize*n),(s,1)).copy().view(t).reshape(c,n)
        if a.get('normalized'): x=x.astype(np.float32)/np.iinfo(t).max
        return x
    N=J.get('nodes',[]); par={c:i for i,n in enumerate(N) for c in n.get('children',[])}
    def loc(n):
        if 'matrix' in n: return np.array(n['matrix'],float).reshape(4,4).T
        m=np.eye(4)
        x,y,z,w=n.get('rotation',[0,0,0,1]); s=n.get('scale',[1,1,1])
        r=np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
        m[:3,:3]=r*np.array(s); m[:3,3]=n.get('translation',[0,0,0]); return m
    G={}
    def glob(i):
        if i not in G: G[i]=(glob(par[i]) if i in par else np.eye(4))@loc(N[i])
        return G[i]
    sc=J.get('scenes',[{}])[J.get('scene',0)].get('nodes',range(len(N))); live=set(); st=list(sc)
    while st:
        i=st.pop(); live.add(i); st+=N[i].get('children',[])
    P=[];U=[];M=[];C=[]
    for i in sorted(live):
        n=N[i]
        if 'mesh' not in n: continue
        for pr in J['meshes'][n['mesh']]['primitives']:
            if pr.get('mode',4)!=4: continue
            at=pr['attributes']; p=acc(at['POSITION']).astype(float); h=np.c_[p,np.ones(len(p))]
            if 'skin' in n and 'JOINTS_0' in at:
                sk=J['skins'][n['skin']]; ib=acc(sk['inverseBindMatrices']).reshape(-1,4,4).transpose(0,2,1) if 'inverseBindMatrices' in sk else np.repeat(np.eye(4)[None],len(sk['joints']),0)
                jm=np.array([glob(j)@ib[k] for k,j in enumerate(sk['joints'])]); w=acc(at['WEIGHTS_0']).astype(float); w/=np.maximum(w.sum(1,keepdims=True),1e-9); q=acc(at['JOINTS_0']).astype(int)
                p=sum(w[:,k:k+1]*np.einsum('nij,nj->ni',jm[q[:,k]],h)[:,:3] for k in range(4))
            else: p=(h@glob(i).T)[:,:3]
            f=acc(pr['indices']).ravel().astype(int) if 'indices' in pr else np.arange(len(p))
            f=f[:len(f)//3*3].reshape(-1,3); P.append(p[f]); m=pr.get('material',-1); M.append(np.full(len(f),m))
            mt=J['materials'][m] if m>=0 else {}; pb=mt.get('pbrMetallicRoughness',{}); sg=mt.get('extensions',{}).get('KHR_materials_pbrSpecularGlossiness',{})
            tx=pb.get('baseColorTexture') or sg.get('diffuseTexture') or (mt.get('emissiveTexture') if not pb.get('baseColorFactor') else None) or {}
            k='TEXCOORD_%d'%tx.get('texCoord',0)
            uv=acc(at[k]).astype(np.float32)[f] if k in at else np.zeros((len(f),3,2),np.float32)
            tt=tx.get('extensions',{}).get('KHR_texture_transform')
            if tt: 
                r=tt.get('rotation',0); c_,s_=np.cos(r),np.sin(r); S=np.array(tt.get('scale',[1,1])); O=np.array(tt.get('offset',[0,0])); q=uv*S; uv=np.stack([c_*q[...,0]+s_*q[...,1],-s_*q[...,0]+c_*q[...,1]],-1)+O
            U.append(uv); c=acc(at['COLOR_0']).astype(np.float32)[f] if 'COLOR_0' in at else np.ones((len(f),3,4),np.float32)
            if c.shape[2]==3: c=np.concatenate([c,np.ones(c.shape[:2]+(1,),np.float32)],2)
            C.append(c)
    P=np.concatenate(P);U=np.concatenate(U);M=np.concatenate(M);C=np.concatenate(C)
    def mat(m):
        mt=J['materials'][m] if m>=0 else {}; pb=mt.get('pbrMetallicRoughness',{}); sg=mt.get('extensions',{}).get('KHR_materials_pbrSpecularGlossiness',{})
        fac=np.array(pb.get('baseColorFactor') or sg.get('diffuseFactor') or [1,1,1,1],float); tx=pb.get('baseColorTexture') or sg.get('diffuseTexture'); em=False
        if tx is None and mt.get('emissiveTexture') and (fac[:3].max()<.05 or not pb.get('baseColorFactor')): tx=mt['emissiveTexture']; fac=np.ones(4)
        ef=np.array(mt.get('emissiveFactor',[0,0,0]),float)
        if tx is None and fac[:3].max()<.05 and ef.max()>.05: fac[:3]=ef
        img=None
        if tx is not None:
            im=J['images'][J['textures'][tx['index']]['source']]; v=J['bufferViews'][im['bufferView']]; o=v.get('byteOffset',0)
            img=Image.open(io.BytesIO(B[o:o+v['byteLength']])); img.draft('RGB',(1024,1024)) if img.format=='JPEG' else None; img=img.convert('RGBA'); img.thumbnail((1024,1024)); img=np.asarray(img)
        return fac,img,mt.get('alphaMode','OPAQUE'),mt.get('alphaCutoff',.5)
    return P,U,M,C,mat
srgb=lambda x:np.where(x<=.0031308,12.92*x,1.055*np.maximum(x,1e-9)**(1/2.4)-.055)
def sample(b,n,seed=1):
    P,U,M,C,mat=load(b); rng=np.random.default_rng(seed)
    e=np.cross(P[:,1]-P[:,0],P[:,2]-P[:,0]); a=np.linalg.norm(e,axis=1); a=np.nan_to_num(a); lo,hi=P.reshape(-1,3).min(0),P.reshape(-1,3).max(0)
    i=np.searchsorted(np.cumsum(a)/a.sum(),(np.arange(n)+rng.random(n))/n).clip(0,len(a)-1)
    r=np.sqrt(rng.random(n));s=rng.random(n); w=np.stack([1-r,r*(1-s),r*s],1)[:,:,None]
    p=(P[i]*w).sum(1); nn=e[i]/np.maximum(a[i],1e-12)[:,None]; uv=(U[i]*w).sum(1); vc=(C[i]*w).sum(1); m=M[i]; col=np.zeros((n,3)); keep=np.ones(n,bool)
    for k in np.unique(m):
        z=m==k; fac,img,am,cut=mat(int(k)); al=np.full(z.sum(),fac[3])*vc[z,3]
        if img is not None:
            h,wd=img.shape[:2]; t=uv[z]; x=((t[:,0]%1)*wd).astype(int).clip(0,wd-1); y=((t[:,1]%1)*h).astype(int).clip(0,h-1); q=img[y,x]/255.; al=al*q[:,3]; lin=q[:,:3]**2.2
        else: lin=1.
        col[z]=srgb((lin*fac[:3]*vc[z,:3]).clip(0,1))
        if am=='MASK': keep[z]=al>=cut
        elif am=='BLEND': keep[z]=al>.25
    ok=keep&np.isfinite(p).all(1)
    return p[ok],nn[ok],(col[ok]*255).clip(0,255).astype(np.uint8)
def dirs(k):
    i=np.arange(k)+.5; f=np.arccos(1-2*i/k); t=np.pi*(1+5**.5)*i; return np.stack([np.cos(t)*np.sin(f),np.cos(f),np.sin(t)*np.sin(f)],1)
def fit(p):
    q=p; lo,hi=np.percentile(q,0.05,0),np.percentile(q,99.95,0); q=q-(lo+hi)/2; return q/np.linalg.norm(q,axis=1).max()
def visible(p,n,k=40,res=150):
    """seen from outside; normals turned to where it is seen from"""
    see=np.zeros(len(p)); face=np.zeros((len(p),3))
    for d in dirs(k):
        u=np.cross(d,[0,1,0] if abs(d[1])<.9 else [1,0,0]); u/=np.linalg.norm(u); v=np.cross(u,d)
        x=((p@u+1.02)/2.04*res).astype(int).clip(0,res-1); y=((p@v+1.02)/2.04*res).astype(int).clip(0,res-1); z=p@d; b=np.full(res*res,-9.); c=y*res+x; np.maximum.at(b,c,z)
        s=z>b[c]-.03; see+=s; face+=s[:,None]*d
    s=see>=1; f=np.where((n*face).sum(1)<0,-1,1)[:,None]; return s,n*f
def draw(p,n,c,az,size=224,el=12,bg=(8,20,44),dot=None):
    a,e=np.radians(az),np.radians(el); R=np.array([[np.cos(a),0,-np.sin(a)],[0,1,0],[np.sin(a),0,np.cos(a)]]); R=np.array([[1,0,0],[0,np.cos(e),-np.sin(e)],[0,np.sin(e),np.cos(e)]])@R
    q=p@R.T; m=n@R.T; l=np.array([-.35,.6,.72]); li=(.5+.6*np.abs(m@l)).clip(0,1.15); im=np.zeros((size,size,3),np.uint8)+np.array(bg,np.uint8)
    o=np.argsort(q[:,2]); x=((q[o,0]*.95+1)/2*size).astype(int).clip(0,size-2); y=((1-q[o,1]*.95)/2*size).astype(int).clip(0,size-2); v=(c[o]*li[o,None]).clip(0,255).astype(np.uint8)
    for dx in(0,1):
        for dy in(0,1): im[y+dy,x+dx]=v
    return im
