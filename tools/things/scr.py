import json,sys,os,time,struct,zlib,io,zipfile,numpy as np,rz,glb
from multiprocessing import Pool
AZ=[45,135,225,315]
def init():
    global S,F,D
    import onnxruntime as ort
    o=ort.SessionOptions(); o.intra_op_num_threads=1; S=ort.InferenceSession('clip/vision_model_quantized.onnx',o); F=[rz.R(i) for i in range(9)]; D=json.load(open('where.json'))
def cloud(b):
    n,x=struct.unpack_from('<HH',b,26); me=struct.unpack_from('<H',b,8)[0]; d=b[30+n+x:]
    if me==8: d=zlib.decompressobj(-15).decompress(d)
    z=zipfile.ZipFile(io.BytesIO(d)); nm=[i for i in z.infolist() if '/data/' in i.filename][0]; r=z.read(nm)
    k=len(r)//(16384*6); a=np.frombuffer(r,{8:np.float64,4:np.float32,2:np.float16}[k]).astype(np.float32); return a
def one(u):
    f='scr/%s.npz'%u
    if os.path.exists(f): return u,1
    try:
        i,(off,cz,me)=D[u]; b=F[i].read(off,cz+300); a=cloud(b); a=a.reshape(6,-1).T if abs(a[:16384*1]).max()<=1.5 and a.size==16384*6 and ORDER else a.reshape(-1,6)
        p=glb.fit(a[:,[0,2,1]].astype(float)*[1,1,-1]); c=a[:,3:]; c=c if c.max()<=1.01 else c/255; c=(c.clip(0,1)**(1/2.2)*255).astype(np.uint8)
        im=np.stack([draw(p,c,az) for az in AZ]).astype(np.float32)/255
        x=((im-[.48145466,.4578275,.40821073])/[.26862954,.26130258,.27577711]).astype(np.float32).transpose(0,3,1,2); e=S.run(None,{S.get_inputs()[0].name:x})[0]; e/=np.linalg.norm(e,axis=1,keepdims=True)
        np.savez(f,p=(p*32000).astype(np.int16),c=c,e=e.astype(np.float16)); return u,1
    except Exception as x: return u,type(x).__name__+' '+str(x)[:90]
ORDER=False
def draw(p,c,az,size=224,el=12):
    a,e=np.radians(az),np.radians(el); q=p@np.array([[np.cos(a),0,-np.sin(a)],[0,1,0],[np.sin(a),0,np.cos(a)]]).T; q=q@np.array([[1,0,0],[0,np.cos(e),-np.sin(e)],[0,np.sin(e),np.cos(e)]]).T
    o=np.argsort(q[:,2]); im=np.zeros((size,size,3),np.uint8)+np.array((225,228,235),np.uint8); s=max(2,size//75); x=((q[o,0]*.95+1)/2*size).astype(int).clip(0,size-s); y=((1-q[o,1]*.95)/2*size).astype(int).clip(0,size-s); sh=(.62+.38*(q[o,2:]+1)/2); v=(c[o]*sh).astype(np.uint8)
    for dx in range(s):
        for dy in range(s): im[y+dy,x+dx]=v
    return im
if __name__=='__main__':
    os.makedirs('scr',exist_ok=True); c=json.load(open('cands.json')); need={u for v in c.values() for u in v}
    if 1:
        w={}
        for i in range(9):
            for u,v in json.load(open('dir%d.json'%i)).items():
                if u in need: w[u]=[i,v]
        json.dump(w,open('where.json','w'))
    top=int(sys.argv[1]); order=[]
    for k in range(top):
        for t in c:
            if len(c[t])>k and c[t][k] in w: order.append(c[t][k])
    order=list(dict.fromkeys(order))[:int(sys.argv[2])]; print(len(order),flush=True); a=time.time(); bad=0
    with Pool(5,init) as P:
        for i,(u,r) in enumerate(P.imap_unordered(one,order)):
            if r!=1: bad+=1; print(u,r) if bad<6 else 0
            if i%200==0: print(i,bad,int(time.time()-a),flush=True)
    print('END',flush=True)
