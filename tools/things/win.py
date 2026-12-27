import json,os,re,numpy as np,onnxruntime as ort
from tokenizers import Tokenizer
c=json.load(open('cands.json')); T=Tokenizer.from_file('clip/tokenizer.json').compile(); so=ort.SessionOptions(); so.intra_op_num_threads=1; S=ort.InferenceSession('clip/text_model_quantized.onnx',so)
terms=[t for t in c if c[t]]
def emb(L):
    o=[]
    for i in range(0,len(L),64):
        e=[T.encode(x).ids for x in L[i:i+64]]; m=max(map(len,e)); ids=np.array([x+[49407]*(m-len(x)) for x in e],'int64'); f={n.name:(ids if 'ids' in n.name else np.array([[1]*len(x)+[0]*(m-len(x)) for x in e],'int64')) for n in S.get_inputs()}
        r=[x for x in S.run(None,f) if x.ndim==2][0]; o.append(r/np.linalg.norm(r,axis=1,keepdims=True))
    return np.concatenate(o)
E_=np.load('text.npy') if os.path.exists('text.npy') else (emb([f'a 3D model of a {t}' for t in terms])+emb([f'a photo of a {t}' for t in terms])); np.save('text.npy',E_); E_/=np.linalg.norm(E_,axis=1,keepdims=True)
out={}
for i,t in enumerate(terms):
    L=[]
    for k,u in enumerate(c[t]):
        f=f'scr/{u}.npz'
        if not os.path.exists(f): continue
        try: e=np.load(f)['e'].astype('f')
        except Exception: continue
        s=e@E_.T; own=s[:,i]; r=int((s.mean(0)>s.mean(0)[i]).sum())   # how many other things it looks more like
        L.append((float(own.mean()*.6+own.max()*.4),r,u,int([45,135,225,315][own.argmax()]),k))
    L.sort(key=lambda x:-(x[0]-.004*x[4])); out[t]=L
json.dump(out,open('win.json','w'))
if __name__=='__main__':
    D=[t for t in terms if len(out[t])>=1]; print(len(D)); b=[out[t][0] for t in D]; print('score',np.percentile([x[0] for x in b],[5,25,50,75]),'rank<5',np.mean([x[1]<5 for x in b]),'rank<30',np.mean([x[1]<30 for x in b]))
