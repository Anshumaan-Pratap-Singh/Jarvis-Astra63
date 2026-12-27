import json,sys,time,urllib.request,urllib.error,glb,gzip,os,re,traceback
import numpy as np
from multiprocessing import Pool
import onnxruntime as ort
c=json.load(open('cands.json')); pa=None
AZ=[0,45,90,135,180,225,270,315]
def init():
    global S,pa
    o=ort.SessionOptions(); o.intra_op_num_threads=1; S=ort.InferenceSession('clip/vision_model_quantized.onnx',o); pa=json.load(gzip.open('paths.json.gz'))
def get(u):
    for k in range(12):
        try: return urllib.request.urlopen('https://huggingface.co/datasets/allenai/objaverse/resolve/main/'+pa[u],timeout=90).read()
        except urllib.error.HTTPError as e:
            if e.code!=429: raise
            m=re.search(r't=(\d+)',e.headers.get('ratelimit') or ''); time.sleep(min(300,int(m.group(1))+1 if m else 60)+np.random.rand()*4)
        except (urllib.error.URLError,TimeoutError,ConnectionError): time.sleep(5)
    raise IOError('gone')
def one(u):
    f='pts/%s.npz'%u
    if os.path.exists(f): return u,1
    try:
        b=get(u); p,n,q=glb.sample(b,110000); p=glb.fit(p); s,n=glb.visible(p,n,30,180); p,n,q=p[s],n[s],q[s]
        im=np.stack([glb.draw(p[::2],n[::2],q[::2],a) for a in AZ]).astype(np.float32)/255
        im=((im-[.48145466,.4578275,.40821073])/[.26862954,.26130258,.27577711]).astype(np.float32).transpose(0,3,1,2)
        e=S.run(None,{S.get_inputs()[0].name:im})[0]; e/=np.linalg.norm(e,axis=1,keepdims=True)
        np.savez(f,p=(p*32000).astype(np.int16),n=(n*127).astype(np.int8),c=q,e=e.astype(np.float16)); return u,1
    except Exception as x: return u,type(x).__name__+' '+str(x)[:80]
if __name__=='__main__':
    top=int(sys.argv[1]); order=[]
    for k in range(top):
        for t in c:
            if len(c[t])>k: order.append(c[t][k])
    order=list(dict.fromkeys(order)); print(len(order),flush=True); a=time.time(); bad=0
    with Pool(int(sys.argv[2]),init) as P, open('bad.log','a') as L:
        for i,(u,r) in enumerate(P.imap_unordered(one,order,1)):
            if r!=1: bad+=1; L.write(u+' '+r+'\n'); L.flush()
            if i%50==0: print(i,bad,int(time.time()-a),flush=True)
    print('END',flush=True)
