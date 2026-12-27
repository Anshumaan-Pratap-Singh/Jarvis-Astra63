import numpy as np,zlib,struct
def fitturn(p,n,az):
    a=np.radians(az); R=np.array([[np.cos(a),0,-np.sin(a)],[0,1,0],[np.sin(a),0,np.cos(a)]]); return p@R.T,n@R.T
def voxels(p,n,c,G):
    i=((p+1)/2*G).astype(int).clip(0,G-1); k=i[:,0]*G*G+i[:,1]*G+i[:,2]; o=np.argsort(k,kind='stable'); k=k[o]; u,s,m=np.unique(k,return_index=True,return_counts=True)
    ad=lambda x:np.add.reduceat(x[o].astype(float),s,0)
    # the side with most normals wins; both sides when they fight
    nn=n[o]; first=np.repeat(nn[s],m,0); same=np.sign((nn*first).sum(1)); same[same==0]=1
    ns=np.add.reduceat(nn*same[:,None],s,0); bal=np.add.reduceat(same,s)/m; ns*=np.where(bal<0,-1,1)[:,None]; two=np.abs(bal)<.55; ns/=np.maximum(np.linalg.norm(ns,axis=1,keepdims=True),1e-6)
    lin=ad(c)/m[:,None]; return u,ns,lin,two,ad(p)/m[:,None],m
def octa(n):
    n=n/np.maximum(np.abs(n).sum(1,keepdims=True),1e-9); x,y,z=n.T; lo=z<0; X=np.where(lo,(1-np.abs(y))*np.where(x>=0,1,-1),x); Y=np.where(lo,(1-np.abs(x))*np.where(y>=0,1,-1),y)
    return (np.round((X+1)*7.5).clip(0,15)*16+np.round((Y+1)*7.5).clip(0,15)).astype(np.uint8)
def palette(c,k=96):
    from PIL import Image
    im=Image.fromarray(c.clip(0,255).astype(np.uint8)[None]).quantize(k,Image.Quantize.MEDIANCUT,kmeans=1,dither=0); q=np.asarray(im)[0]; P=np.asarray(im.getpalette()[:768],np.uint8).reshape(-1,3); used=np.unique(q); P=P[used]; o=np.argsort(P@[.3,.59,.11]); r=np.zeros(256,int); r[used[o]]=np.arange(len(o)); return r[q].astype(np.uint8),P[o]
def pack(p,n,c,want=15000):
    lo,hi=30,250
    while hi-lo>2:
        G=(lo+hi)//2; k=((p+1)/2*G).astype(int).clip(0,G-1); m=len(np.unique(k[:,0]*G*G+k[:,1]*G+k[:,2]))
        if m<want: lo=G
        else: hi=G
    G=lo; u,ns,col,two,mid,cnt=voxels(p,n,c,G)
    x,y,z=u//(G*G),u//G%G,u%G
    def spread(v):
        r=np.zeros_like(v)
        for b in range(8): r|=((v>>b)&1)<<(3*b)
        return r
    mo=spread(x)<<2|spread(y)<<1|spread(z); o=np.argsort(mo); mo=mo[o]
    occ=[]
    for l in range(7,-1,-1):
        ch=np.unique(mo>>(3*l)); pa,s=np.unique(ch>>3,return_index=True); occ.append(np.bitwise_or.reduceat(1<<(ch&7),s).astype(np.uint8))
    q,P=palette(col[o]); nb=octa(ns[o])
    # how far the surface is from the middle of the box, along its normal
    ctr=(np.stack([x,y,z],1)[o]+.5)/G*2-1; off=((mid[o]-ctr)*ns[o]).sum(1)*G/2; ob=(np.round(off/.866*7)+8).clip(1,15).astype(np.uint8); N=len(o)
    fl=ob[: N//2*2].reshape(-1,2); half=(fl[:,0]<<4|fl[:,1]); half=np.append(half,ob[-1]<<4 if N%2 else 0).astype(np.uint8)
    # colour as the step from the one before
    body=b''.join(a.tobytes() for a in occ)+np.packbits(two[o]).tobytes()+nb.tobytes()+q.tobytes()+half.tobytes()
    comp=zlib.compressobj(9,zlib.DEFLATED,-15); z_=comp.compress(body)+comp.flush()
    return b'T1'+struct.pack('>BBI',G,len(P),N)+P.tobytes()+z_
def unpack(b,dots=48000,seed=1):
    G,k,N=struct.unpack('>BBI',b[2:8]); P=np.frombuffer(b,np.uint8,k*3,8).reshape(-1,3); d=np.frombuffer(zlib.decompress(b[8+k*3:],-15),np.uint8); at=0; mo=np.zeros(1,int)
    for l in range(8):
        oc=d[at:at+len(mo)]; at+=len(mo); bits=(oc[:,None]>>np.arange(8))&1; r,cc=np.nonzero(bits); mo=mo[r]<<3|cc
    assert len(mo)==N; h=(N+7)//8; two=np.unpackbits(d[at:at+h])[:N].astype(bool); at+=h; nb=d[at:at+N].astype(int); at+=N; q=d[at:at+N]; at+=N; hf=d[at:]; ob=np.stack([hf>>4,hf&15],1).ravel()[:N]
    X=(nb>>4)/7.5-1; Y=(nb&15)/7.5-1; Z=1-abs(X)-abs(Y); t=np.maximum(-Z,0); X=X-np.sign(X)*t; Y=Y-np.sign(Y)*t; n=np.stack([X,Y,Z],1); n/=np.linalg.norm(n,axis=1,keepdims=True)
    g=lambda s:sum(((mo>>(3*b+s))&1)<<b for b in range(8)); ctr=(np.stack([g(2),g(1),g(0)],1)+.5)/G*2-1; p=ctr+n*((ob.astype(float)-8)/7*.866*2/G)[:,None]
    return p,n,P[q],two,G
