import gzip,json,urllib.request,time,re,sys
from concurrent.futures import ThreadPoolExecutor
H='https://huggingface.co/datasets/allenai/objaverse/resolve/main/metadata/000-%03d.json.gz'
def one(i):
    for t in range(6):
        try:
            b=urllib.request.urlopen(H%i,timeout=90).read(); m=json.loads(gzip.decompress(b)); break
        except Exception as e: time.sleep(15*(t+1)); m=None
    if m is None: return i,None
    out=[]
    for u,d in m.items():
        g=(d.get('archives') or {}).get('glb') or {}
        out.append([u,d.get('name') or '',d.get('license'),d.get('likeCount') or 0,g.get('size') or 0,g.get('faceCount') or d.get('faceCount') or 0,(d.get('user') or {}).get('displayName') or '',bool(d.get('staffpickedAt')),d.get('animationCount') or 0,[t['name'] for t in d.get('tags') or []][:12],g.get('textureCount') or 0])
    return i,out
rows=[];bad=[]
with ThreadPoolExecutor(6) as ex:
    for i,o in ex.map(one,range(160)):
        if o is None: bad.append(i)
        else: rows+=o
        if i%20==0: print(i,len(rows),flush=True)
json.dump(rows,open('rows.json','w'));print('done',len(rows),bad)
