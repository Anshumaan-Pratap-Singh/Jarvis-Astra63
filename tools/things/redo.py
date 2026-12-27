import json,re,scr,sys,time
from multiprocessing import Pool
D=json.load(open('order.json')); c=json.load(open('cands.json'))
I='4 9 14 19 20 22 25 27 28 29 30 32 53 58 71 74 78 86 104 112 128 129 132 148 150 156 157 158 159 160 165 166 167 170 175 176 177 178 179 180 182 187 188 189 196 197 198 199 200 201 202 203 205 206 211 213 214 220 232 234 235 246 249 250 254 256 259 260 266 267 268 273 282 283 284 285 300 301 309 316 317 324 327 331 332 333 338 339 340 346 347 351 352 371 383 389 392 400 405 410 412 434 473 488 504 539 543 551 555 572 588 598 623 633 652 657 667 678 690 702 721 741 757 763 765 770 782 791 792 799 804 805 809 826 835 857 861 880 891 893 896 897 898 900 907 908 926 929 931 932 933 947 961 1023 1033 1048 1060 1064 1107 1166 1232 1241 1247 1289 1316 1325 1328 1362 1411 1427 1510 1526 1531 1554 1587 1059 1086 979 1295 1281 1053'.split()
T=[D[int(i)] for i in I]+[t for t in c if not c[t]]
rows=json.load(open('rows.json')); norm=lambda s:re.sub(r'[^a-z0-9]+',' ',s.lower()).strip(); N=[' '+norm(r[1])+' ' for r in rows]
Q={'nataraja':'nataraj','lakshmi':'lakshmi','angkor wat':'angkor wat','golden temple':'golden temple','sagrada familia':'sagrada','robin bird':'robin','sponge':'sponge','engine':'engine','iron':'clothes iron','knight':'knight','queen':'queen','king':'king','pirate':'pirate','viking':'viking','peacock':'peacock','comet':'comet','ruby gem':'ruby','emerald gem':'emerald','iris flower':'iris','monkey':'monkey','mouse':'mouse','kali':'kali','rama':'rama','saturn planet':'saturn','neptune planet':'neptune','star shape':'star','shiva':'shiva','ashoka pillar':'ashoka','mole animal':'mole','turkey bird':'turkey','international space station':'iss'}
JUNK=set('room scene pokemon disney minecraft sonic mario fortnite marvel wars lego roblox naruto anime nude naked sexy girl fbx weapon gun pack set collection fnaf skin wip'.split())
out={}
for t in T:
    q=' '+Q.get(t,norm(t))+' '; L=[]
    for i,n in enumerate(N):
        if q in n:
            r=rows[i]
            if r[2] in('by','cc0') and r[4]<30_000_000 and r[5]>200 and not(set(n.split())&JUNK-set(q.split())): L.append((-(r[3] or 0)+4*len(n.split()),r[0]))
    L.sort(); out[t]=list(dict.fromkeys(c.get(t,[])[:7]+[u for _,u in L]))[:14]
json.dump(out,open('redo.json','w'))
if __name__=='__main__':
    need={u for v in out.values() for u in v}; w=json.load(open('where.json'))
    for i in range(9):
        for u,v in json.load(open('dir%d.json'%i)).items():
            if u in need: w[u]=[i,v]
    json.dump(w,open('where.json','w')); L=[u for v in out.values() for u in v if u in w]; L=list(dict.fromkeys(L)); print(len(T),len(L),flush=True); a=time.time()
    with Pool(6,scr.init) as P:
        for i,(u,r) in enumerate(P.imap_unordered(scr.one,L)):
            if i%100==0: print(i,int(time.time()-a),flush=True)
    print('END',flush=True)
