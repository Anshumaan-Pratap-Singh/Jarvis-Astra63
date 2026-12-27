import json,re,math,gzip
rows=json.load(open('rows.json')); lvis=json.load(gzip.open('lvis.json.gz'))
R={r[0]:r for r in rows}
norm=lambda s:re.sub(r'[^a-z0-9]+',' ',s.lower().replace("'",'')).strip()
SKIP=set('''Band_Aid Bible Dixie_cup Sharpie Tabasco_sauce alcohol aerosol_can antenna atomizer automatic_washer award awning bait ball banner barrow bath_mat bath_towel beeper bedpan bobbin bolo_tie bullhorn cabana cabin_car calf cast cayenne_(spice) chaise_longue chinaware chocolate_mousse cincture cistern clasp cleansing_agent coaster coloring_material condiment control cooking_utensil cornice cornmeal cover coverall crabmeat crape crossbar cylinder deadbolt die dish_antenna dishrag dishtowel detergent dishwasher_detergent dispenser domestic_ass earphone edible_corn egg_yolk eel elevator_car fireplug flannel flap flash fleece freshener fume_hood futon garbage gargle gelatin gourd gravestone gravy_boat green_bean green_onion grits hairnet halter_top hamper hand_glass hatbox headset headstall_(for_horses) hinge horned_cow hotplate ice_pack iPod igniter inkpad jean legging_(clothing) legume lip_balm liquor loveseat mail_slot manger manhole mascot mast medicine milestone money motor motor_vehicle mound_(baseball) musical_instrument napkin neckerchief packet pan_(for_cooking) parasail_(sports) passenger_car_(part_of_a_train) pegboard pennant person pet pipe_bowl place_mat pole pop_(soda) potholder projectile_(weapon) prune pudding punching puncher rag raft railcar_(part_of_a_train) reamer_(juicer) receipt reflector rib_(food) road_map rodent runner_(carpet) saddle_blanket safety_pin salsa scraper scoreboard scrubbing_brush shaker sherbert signboard silo softball solar_array soya_milk sportswear spice_rack squid_(food) steak_knife stereo_(sound_system) stew stirrer strainer strap string_cheese stylus sweatband tachometer tag tank_(storage_vessel) tapestry tarp tassel thread thumbtack tinfoil tinsel tissue_paper towel towel_rack toy tray trunk tux underdrawers underwear urn veil vent vinegar visor wall_socket water_cooler water_heater water_scooter whipped_cream window_box_(for_plants) wine_bucket wooden_leg wristlet brassiere breechcloth duffel_bag checkbook cigar_box cigarette_case clutch_bag dress_suit dress_hat hand_towel handkerchief hairbrush card carton casserole'''.split())
want={}
for t in open('extra.txt').read().replace('\n','|').split('|'):
    if t.strip(): want.setdefault(t.strip(),set())
alias={'icecream':'ice cream','giant_panda':'panda','polar_bear':'polar bear','television_set':'television','sofa':'sofa','aubergine':'aubergine','eggplant':'aubergine','teakettle':'kettle','cellular_telephone':'smartphone','domestic_ass':'donkey','cab_(taxi)':'taxi','airplane':'aeroplane','bat_(animal)':'bat animal','lightbulb':'light bulb','laptop_computer':'laptop','computer_keyboard':'keyboard','orange_(fruit)':'orange fruit','kiwi_fruit':'kiwi fruit','bus_(vehicle)':'bus','car_(automobile)':'car','race_car':'racing car','soccer_ball':'football','football_(American)':'american football','hot-air_balloon':'hot air balloon'}
for c,us in lvis.items():
    if c in SKIP: continue
    n=alias.get(c) or re.sub(r'_?\(.*\)','',c).replace('_',' ').lower()
    want.setdefault(n,set()).update(us)
BAD=set('pack set collection scene room kit pokemon disney minecraft sonic mario fortnite marvel starwars lego roblox naruto anime broken damaged destroyed base part parts interior environment level map test wip unfinished untitled wall diorama rig bundle assets asset props prop various many group street city town landscape logo keychain stl print skin necklace sculpture relief exploded sectioned cutaway nude naked sexy girl fbx weapon gun cage house holder stand box'.split())

import csv
cap={}
for r in csv.reader(open('cap.csv',encoding='utf8')):
    if len(r)>1 and len(r[0])==32: cap[r[0]]=norm(re.sub(r'(?i)^(a |an )?3d (model|rendering|render|scan) (of |showing |featuring )?','',r[1]))
print('caps',len(cap))
names=[norm(r[1]) for r in rows]; caps=[cap.get(r[0],'') for r in rows]
PLAIN=set('toy figurine miniature cartoon chibi anthropomorphic character voxel minecraft logo costume mask skull skeleton head inspired shaped themed wearing holding riding next surrounded scene sculpture statue relief silhouette abstract fragment broken damaged t pose pixelated blocky keychain various several multiple two three and with on table plate stand pedestal base'.split())
idx={}; ok=[]
for i,r in enumerate(rows):
    if r[2] not in('by','cc0') or not(100_000<r[4]<14_000_000) or not(300<r[5]<500_000): continue
    for w in set(names[i].split())|set(caps[i].split()[:9]): idx.setdefault(w,[]).append(i)
SYN={'aeroplane':'airplane','aubergine':'eggplant','spanner':'wrench','torch':'flashlight','lorry':'truck','fridge':'refrigerator','skeleton':'human skeleton','bin':'trash can','post box':'mailbox','telephone box':'phone booth','trainer':'sneaker','ice lolly':'popsicle','jumper':'sweater','football':'soccer ball','fire engine':'fire truck','ladybird':'ladybug','doughnut':'donut','bat animal':'bat','ruby gem':'ruby','diamond gem':'diamond','emerald gem':'emerald','robin bird':'robin','turkey bird':'turkey','mole animal':'mole','formula one car':'formula 1 car','music note':'musical note','high heel shoe':'high heel','rope knot':'knot','great wall of china':'great wall','pyramid of giza':'pyramid','london eye':'ferris wheel','sydney opera house':'opera house','christmas bauble':'christmas ornament','road sign':'road sign','noughts':'','sledge':'sled','armour':'armor','street lamp':'street light','tap':'faucet','grey':'gray','chess rook':'rook','biscuit':'cookie','sofa':'couch','ship wheel':'ship wheel','earth globe':'earth','human man':'man','human woman':'woman','heart anatomy':'human heart','star shape':'star','diya lamp':'oil lamp','thumbs up hand':'thumbs up','muscle anatomy':'muscular system','bow and arrow':'bow','jupiter planet':'jupiter','mars planet':'mars','venus planet':'venus','neptune planet':'neptune','uranus planet':'uranus','saturn planet':'saturn','kiwi bird':'kiwi','desert dune':'sand dune','orange fruit':'orange','kiwi fruit':'kiwi','brachiosaurus':'brachiosaurus','t-rex':'tyrannosaurus rex','four leaf clover':'clover','gondola boat':'gondola'}
out={}
for t,us in want.items():
    tn=norm(t); alt=[tn]+([norm(SYN[t])] if SYN.get(t) else []); cand={}
    for u in us: cand[u]=2.0
    for a in alt:
        tw=a.split(); base=None
        for w in tw: base=set(idx.get(w,[])) if base is None else base&set(idx.get(w,[]))
        rx=re.compile(r'^(?:(?:a|an|the|detailed|single) )?(?:\w+ ){0,4}?'+re.escape(a)+r'(?:s|es)?\b(?! (?:head|skull|mask|statue|character|inspired|shaped|themed|costume|helmet|logo|figurine|leaf|house|skeleton|cage|like|bone|egg))')
        for i in base or ():
            u=rows[i][0]; n=' '+names[i]+' '; k=0
            if names[i]==a: k+=2.2
            elif ' '+a+' ' in n: k+=1.2
            m=rx.match(caps[i])
            if m: k+=3-.25*m.group(0).count(' ')
            if k: cand[u]=max(cand.get(u,0),k+(2.0 if u in us else 0))
    sc=[]
    for u,s in cand.items():
        r=R[u]
        if r[2] not in('by','cc0') or not(100_000<r[4]<14_000_000) or not(300<r[5]<500_000): continue
        w=norm(r[1]).split(); cw=cap.get(u,'').split()
        s+=1.0*math.log10(1+r[3])+(.6 if r[7] else 0)-.08*len(w)-1.2*len((BAD&set(w))-set(tn.split()))-.55*len((PLAIN&set(cw[:14]))-set(tn.split()))-.3*max(0,math.log2(r[4]/3e6))+.6*('realistic' in cw or 'detailed' in cw)
        if cap.get(u) and not any(set(a.split())<=set(cw) for a in alt): s-=1.0
        if r[5]<1500: s-=.7
        if 'poly' in cw+w or 'lowpoly' in w: s-=.5
        if r[10]==0: s-=.6
        sc.append((s,u))
    sc.sort(reverse=True); out[t]=[u for s,u in sc[:8]]
json.dump(out,open('cands.json','w')); json.dump({u:cap.get(u,'') for v in out.values() for u in v},open('capsel.json','w'))
print(len(out),'none:',[t for t in out if not out[t]],'few:',sum(len(v)<3 for v in out.values()))
for t in('wolf','yak','big ben','lotus flower','cat','saraswati','anteater','octopus','cheetah'): print(t,[(R[u][1][:30],R[u][3],cap.get(u,'')[:60]) for u in out[t][:4]])
