import json,time,scr
from multiprocessing import Pool
c=json.load(open('cands2.json')); need={u for v in c.values() for u in v}; w=json.load(open('where.json'))
for i in range(9):
    for u,v in json.load(open('dir%d.json'%i)).items():
        if u in need: w[u]=[i,v]
json.dump(w,open('where.json','w')); L=[u for k in range(12) for v in c.values() if len(v)>k for u in [v[k]] if u in w]; L=list(dict.fromkeys(L)); print(len(L),flush=True); a=time.time()
with Pool(4,scr.init) as P:
    for i,(u,r) in enumerate(P.imap_unordered(scr.one,L)):
        if i%100==0: print(i,int(time.time()-a),flush=True)
print('END',flush=True)
