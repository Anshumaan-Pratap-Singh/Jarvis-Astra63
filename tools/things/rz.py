import urllib.request,urllib.error,struct,io,time,json,os,zipfile,re,threading
class R:
    def __init__(s,i): s.i=i; s.url=None; s.t=0; s.k=threading.Lock(); s.size=None
    def link(s):
        with s.k:
            if s.url and time.time()-s.t<2400: return s.url
            for k in range(40):
                q=urllib.request.Request('https://huggingface.co/datasets/tiange/Cap3D/resolve/main/PointCloud_pt_zips/compressed_pcs_pt_%02d.zip'%s.i,headers={'Range':'bytes=0-0'})
                try: r=urllib.request.urlopen(q,timeout=60); s.url=r.url; s.t=time.time(); s.size=int(r.headers['content-range'].split('/')[1]); return s.url
                except urllib.error.HTTPError as e:
                    if e.code!=429: raise
                    m=re.search(r't=(\d+)',e.headers.get('ratelimit') or ''); time.sleep(int(m.group(1))+1 if m else 30)
    def read(s,a,n):
        for k in range(5):
            try: return urllib.request.urlopen(urllib.request.Request(s.link(),headers={'Range':'bytes=%d-%d'%(a,a+n-1)}),timeout=90).read()
            except Exception as e: err=e; time.sleep(3); s.t=0 if k>2 else s.t
        raise err
    def dir(s):
        f='dir%d.json'%s.i
        if os.path.exists(f): return json.load(open(f))
        s.link(); tail=s.read(s.size-70000,70000); p=tail.rfind(b'PK\x06\x06'); e=struct.unpack_from('<QQQQ',tail,p+24); n,cs,co=e[1],e[2],e[3]
        b=b''.join(s.read(co+o,min(16<<20,cs-o)) for o in range(0,cs,16<<20)); d={}; o=0
        while o<len(b) and b[o:o+4]==b'PK\x01\x02':
            me,cz,us,nl,xl,cl=struct.unpack_from('<H8xIIHHH',b,o+10); off=struct.unpack_from('<I',b,o+42)[0]; nm=b[o+46:o+46+nl].decode(); x=b[o+46+nl:o+46+nl+xl]; q=0
            while q+4<=len(x):
                h,l=struct.unpack_from('<HH',x,q)
                if h==1:
                    v=list(struct.unpack_from('<%dQ'%(l//8),x,q+4))
                    if us==0xffffffff: us=v.pop(0)
                    if cz==0xffffffff: cz=v.pop(0)
                    if off==0xffffffff: off=v.pop(0)
                q+=4+l
            m=re.search(r'([0-9a-f]{32})\.pt$',nm)
            if m: d[m.group(1)]=[off,cz,me]
            o+=46+nl+xl+cl
        json.dump(d,open(f,'w')); return d
if __name__=='__main__':
    from concurrent.futures import ThreadPoolExecutor
    a=time.time()
    with ThreadPoolExecutor(9) as ex: D=list(ex.map(lambda i:R(i).dir(),range(9)))
    c=json.load(open('cands.json')); need={u for v in c.values() for u in v}; have={u for d in D for u in d}
    print([len(d) for d in D],len(need),len(need&have),time.time()-a); u=next(iter(D[0])); print(D[0][u])
