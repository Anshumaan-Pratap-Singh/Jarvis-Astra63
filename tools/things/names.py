# The words by which each thing is found, beside its own.
import re
STRIP=re.compile(r'(?<=\w) (bird|animal|planet|gem|fruit|globe|anatomy|bull|insect|symbol|statue)$')
OWN={'printer':'3d printer','salmon':'salmon nigiri','slipper':'clog','post box':'mailbox','postbox':'post box','duck':'rubber duck','escargot':'snail','flag':'mexican flag','robin bird':'robin','turkey bird':'turkey','kiwi bird':'kiwi bird','bat animal':'bat','mole animal':'mole','mars planet':'mars','jupiter planet':'jupiter','venus planet':'venus','uranus planet':'uranus','saturn planet':'saturn','neptune planet':'neptune','earth globe':'earth','orange fruit':'orange','kiwi fruit':'kiwi','diamond gem':'diamond','emerald gem':'emerald','ruby gem':'ruby','om symbol':'om','infinity symbol':'infinity sign','heart anatomy':'human heart','high heel shoe':'high heel','rope knot':'knot','human man':'man','human woman':'woman','horus':'eye of horus','thor hammer':"thor's hammer",'thumbs up hand':'thumbs up','monitor computer monitor':'computer screen','david michelangelo':'david','pyramid of giza':'great pyramid','ashoka pillar':'ashoka chakra','desert dune':'sand dune','gondola boat':'gondola','cauliflower':'romanesco','cock':'cockerel','ax':'axe','nandi bull':'nandi','lego':'lego brick','bin':'bin','human eye':'eye','cricket insect':'cricket','boxer dog':'boxer','cardinal bird':'cardinal','triangle instrument':'triangle','lobster dish':'lobster on a plate','violet flower':'violet','human body':'human body','bust statue':'bust','angel statue':'angel statue','tribal mask':'tribal mask','saturn v rocket':'saturn v','falcon 9 rocket':'falcon 9','old telephone':'old telephone','torso anatomy':'torso'}
A='''black hole:
galaxy:spiral galaxy,milky way
comet:halley's comet,shooting star
solar system:planets
panda:giant panda,panda bear
mountain goat:
raccoon:racoon
orca:killer whale
great white shark:great white,white shark,shark
seal:sea lion pup
manta ray:manta
stingray:ray
hammerhead shark:hammerhead
clownfish:clown fish,nemo fish
anglerfish:angler fish,angler
jellyfish:jelly fish
octopus:
shrimp:
tarantula:
ladybird:ladybug,lady bird,lady bug
grasshopper:cricket
praying mantis:mantis
fly:housefly,house fly
worm:earthworm
cobra:king cobra
python:
macaw:
crow:blackbird
rooster:cockerel
bat animal:
chimpanzee:chimp,ape
hippopotamus:hippo
rhinoceros:rhino
ram:
boar:wild boar
donkey:mule
bull:ox
german shepherd:alsatian
golden retriever:labrador,retriever
starfish:sea star
seahorse:sea horse
seashell:shell,scallop
nautilus:
t-rex:t rex,trex,tyrannosaurus,tyrannosaurus rex,dinosaur
velociraptor:raptor
brachiosaurus:brontosaurus,diplodocus,long neck dinosaur
pteranodon:pterodactyl
mammoth:mammoth skeleton
dinosaur skeleton:dinosaur bones,triceratops skeleton
griffin:gryphon,griffon
vampire:dracula
grim reaper:death,reaper
spartan warrior:spartan
astronaut:spaceman,cosmonaut
diver:scuba diver
mummy:egyptian mummy
gnome:garden gnome
hanuman:lord hanuman
buddha:the buddha,gautama buddha,buddha statue
om symbol:aum,om sign
trishul:trishula,shiva's trident
lingam:shiva lingam,shivling
stupa:
venus de milo:
tutankhamun:king tut,mask of tutankhamun,tutankhamun's mask
horus:horus eye
moai:easter island head,easter island statue,moai statue
thor hammer:mjolnir,mjölnir,hammer of thor
big ben:elizabeth tower
london eye:
colosseum:coliseum,roman colosseum
leaning tower of pisa:tower of pisa,leaning tower
notre dame:notre-dame,notre dame cathedral
arc de triomphe:
mount fuji:mt fuji,fuji
torii gate:torii
burj khalifa:
pyramid of giza:pyramid,egyptian pyramid
mayan temple:mayan pyramid,chichen itza,aztec pyramid,aztec temple
christ the redeemer:
mosque:blue mosque
church:chapel
cottage:country cottage
log cabin:cabin
apartment building:block of flats,flats,apartment block
gas station:petrol station
water well:well,wishing well
bridge:railway bridge
roman column:column,pillar,roman pillar
wind turbine:
radio telescope:
flying saucer:ufo,u f o
satellite:
space shuttle:shuttle
saturn v rocket:saturn five,moon rocket,apollo rocket
falcon 9 rocket:falcon nine,spacex rocket
lunar module:moon lander,lunar lander
mars rover:rover,curiosity rover
astronaut helmet:space helmet
earth globe:planet earth,the world,world
moon:full moon
sun:
volcano:erupting volcano
mountain:
desert dune:dune,desert
crystal:crystals
diamond gem:gem,gemstone
gold bar:bar of gold,gold ingot,gold
rock:stone,boulder
lightning bolt:lightning,thunderbolt
lotus flower:lotus,lotus blossom
sunflower:sunflowers
rose:red rose
cherry blossom:cherry blossom tree,cherry tree,sakura,sakura tree
water lily:lily pad,waterlily
venus flytrap:venus fly trap
bonsai tree:bonsai
oak tree:oak
pine tree:pine,fir,fir tree
palm tree:palm,coconut tree
birch tree:birch
four leaf clover:clover,shamrock,four-leaf clover
mushroom:
wheat:ear of wheat
watermelon:slice of watermelon,water melon
papaya:
chili pepper:chilli,chilli pepper,chili,red chilli
bell pepper:capsicum,red pepper,sweet pepper
aubergine:eggplant,brinjal
peas:pea pod,pea
beetroot:beet
pine cone:pinecone
kidney:kidneys
heart anatomy:real heart,anatomical heart
lungs:lung
human skeleton:skeleton
skull:human skull,skeleton head
rib cage:ribs,ribcage
spine:backbone
hand:human hand
foot:
eyeball:eye,human eye
ear:human ear
dna:double helix,dna helix,dna strand
animal cell:cell,human cell
neuron:nerve cell,brain cell
coronavirus:covid,covid virus,corona virus
bacteria:bacterium,germ
red blood cell:blood cell
water molecule:h2o,molecule
embryo:foetus,fetus
aeroplane:airplane,plane,propeller plane
biplane:
fighter jet:jet fighter,fighter plane
stealth bomber:b-2,bomber
helicopter:chopper
drone:quadcopter
hot air balloon:hot-air balloon
airship:zeppelin,blimp
sports car:supercar,ferrari,lamborghini
racing car:race car
formula one car:f1 car,formula 1 car,f one car,formula one
vintage car:classic car,old car
pickup truck:pick-up truck,pickup
lorry:articulated lorry,semi truck
fire engine:fire truck
police car:cop car
taxi:cab,yellow taxi,yellow cab
double decker bus:double decker,london bus,red bus
steam locomotive:steam train,steam engine train,locomotive
bullet train:high speed train,shinkansen
excavator:digger,jcb
crane:tower crane
tank:
motorcycle:motorbike
scooter:vespa,moped
bicycle:bike,cycle,push bike
roller skate:roller skates,skates
horse carriage:carriage
sledge:sleigh
sailing ship:tall ship,galleon
viking ship:longship,viking longship
cruise ship:ocean liner
cargo ship:container ship,tanker
battleship:warship
yacht:
rowing boat:row boat,rowboat
fishing boat:trawler
ship wheel:ship's wheel,helm
sword:long sword,excalibur
battle axe:
bow and arrow:bow
knight helmet:knight's helmet
crown:king's crown
treasure chest:treasure,chest of gold
coin:gold coin
key:old key
padlock:lock
torch:
magic lamp:aladdin's lamp,genie lamp
magic wand:wand
potion bottle:potion,magic potion
hourglass:sand timer,egg timer
quill:quill pen,feather pen
gramophone:
old radio:radio
television:tv,telly,old television
camera:
globe:
computer:pc,desktop computer
laptop:laptop computer
keyboard:computer keyboard
computer mouse:
game controller:controller,gamepad
smartphone:phone,mobile phone,mobile,cell phone,iphone
old telephone:rotary phone,rotary telephone
telephone box:phone box,red telephone box
post box:mail box
headphones:
speaker:loudspeaker
light bulb:lightbulb,bulb
robot arm:robotic arm
humanoid robot:android
gear:cog,cogwheel
jet engine:
v8 engine:car engine
spanner:
light:
electric guitar:
acoustic guitar:guitar
drum kit:drums,drum set,drumkit
music note:musical note,quaver
treble clef:clef
record player:turntable
chess king:king chess piece
chess knight:knight chess piece
chess pawn:pawn
chess rook:rook
chess bishop:bishop
dice:die
rubik's cube:rubiks cube
jigsaw piece:puzzle piece,jigsaw
teddy bear:teddy
lego brick:lego,lego block
football:soccer ball,ball
american football:rugby ball
snooker table:billiard table
trophy:
roller coaster:rollercoaster
ferris wheel:big wheel
carousel:merry go round,merry-go-round
circus tent:big top
seesaw:see-saw
sofa:couch,settee
table:
teacup:cup of tea,tea cup,tea
mug:
wine glass:glass of wine,wine
beer glass:pint,pint of beer
kettle:
fridge:
vacuum cleaner:hoover,vacuum
bathtub:bath
trainer:sneaker,running shoe,trainers
high heel shoe:high heels,stiletto
t-shirt:t shirt,tee shirt
ring:
watch:wristwatch,wrist watch
hamburger:burger,cheeseburger
hot dog:hotdog
french fries:chips,fries
pizza slice:slice of pizza
bread loaf:loaf of bread,loaf
pancakes:pancake
doughnut:donut
gingerbread man:gingerbread
ice cream:ice cream cone
ice lolly:lolly
coffee cup:cup of coffee,coffee
christmas tree:xmas tree
santa claus:santa,father christmas
christmas present:present,gift,gift box
christmas bauble:bauble,christmas ball
jack o lantern:jack-o'-lantern,halloween pumpkin,carved pumpkin
matryoshka doll:russian doll,matryoshka,nesting doll
maneki neko:lucky cat
origami crane:paper crane
paper lantern:chinese lantern
bust statue:
gravestone:tombstone
star of david:
crescent moon:crescent,half moon
yin yang:yin and yang
peace sign:
heart shape:heart,love heart
spider web:spider's web,cobweb,spiderweb
fire hydrant:
bin:rubbish bin
human man:person,human,human being
police officer:policeman,police man,cop
firefighter:fireman
lab coat:doctor,scientist
yoga pose:meditating person,someone meditating,yogi
baby:
army tank:
bird:
butterfly:
camper:camper van,campervan
eagle:bald eagle
duck:rubber duckie
dog:
fish:
flashlight:
frog:
gun:
horse:
penguin:
propeller:
turtle:tortoise,sea turtle
snake:
spider:
train:
truck:
mallard:duck,mallard duck
cup:
owl:
convertible car:cabriolet
torus knot:knot torus
statue of liberty:
spitfire:
airplane:
international space station:iss,i s s
saturn planet:ringed planet
human woman:
heron:
hornet:
wok:
saraswati:goddess saraswati,saraswati statue,maa saraswati
ganesha:ganesh,lord ganesha,lord ganesh
shiva:nataraja,lord shiva,dancing shiva
krishna:lord krishna
vishnu:lord vishnu
durga:goddess durga,maa durga
lakshmi:goddess lakshmi,laxmi
veena:vina
athena:
medusa:gorgon
chinese dragon:
sabertooth:saber-toothed tiger,sabre-toothed tiger,sabre tooth tiger,saber tooth tiger,sabertooth tiger
great wall of china:great wall
hubble telescope:hubble,hubble space telescope
sagrada familia:
caffeine molecule:caffeine
paper plane:paper aeroplane,paper airplane
fly agaric:toadstool
corn:sweetcorn,corn on the cob
lamp:
statue:greek statue,marble statue
mobius strip:möbius strip,moebius strip
klein bottle:
penrose triangle:impossible triangle
monkey:
mouse:
rollerblade:inline skate
candle:
snowflake:
tornado:twister
willow tree:willow,weeping willow
spinning top:
pyramids:
beachball:beach ball
binoculars:pair of binoculars
flip-flop:flip flop,flip-flops
washing machine:
faucet:tap
hogs:
cigarette:
crutch:crutches
gazelle:impala
grill:barbecue,bbq
gun:handgun
hair dryer:hairdryer
postbox:red post box,letter box,pillar box,postbox
plow:plough
plume:feather
headscarf:hijab
popsicle:
necktie:tie
mandarin orange:tangerine,satsuma
life buoy:lifebuoy,life ring,life belt
trash can:garbage can,dustbin
truck:
trousers:pants
wrench:
zucchini:courgette
shopping cart:shopping trolley
ping-pong ball:table tennis ball
table-tennis table:table tennis table,ping pong table
snowmobile:
stove:
sweatshirt:hoodie
tobacco pipe:smoking pipe
refrigerator:
toilet tissue:toilet paper,toilet roll
water faucet:
wheel:car wheel
streetlight:
lamppost:lamp post
telephone:landline
earring:earrings
yo-yo:yoyo,yo yo
handcuff:handcuffs
sandal:sandals
moose:
bee:honey bee,honeybee
human eye:
rocket:space rocket
ufo:
house:home,building,medieval house
autumn leaf:maple leaf,fallen leaf
guinea:
tree:
star:
dragon:
sailboat:sailing boat,sail boat
katana:samurai sword
grenade:hand grenade
rickshaw:
auto rickshaw:tuk tuk,tuk-tuk
sputnik:sputnik satellite
magnifying glass:
pufferfish:puffer fish,blowfish
black panther:
opossum:possum
drum:
globe:
sphinx:great sphinx
tortoise:giant tortoise
seal:
death mask:'''
ALIAS={l.split(':',1)[0]:[x for x in l.split(':',1)[1].split(',') if x] for l in A.split('\n')}
def names(t):
    own=OWN.get(t,t); L=[own]+ALIAS.get(t,[])
    if t!=own and t not in('printer','salmon','slipper','post box','duck','escargot','flag','cauliflower','ashoka pillar','monitor computer monitor','lego','bin'): L.append(t)
    return list(dict.fromkeys(x.lower() for x in L))
def slug(t): return re.sub(r'[^a-z0-9]+','-',t.lower()).strip('-')
# How it is written when it has a name of its own, or none with "a" in front. Everything else is "a" or "an" and its first name.
THE='''statue of liberty=Statue of Liberty|london eye=London Eye|colosseum=Colosseum|leaning tower of pisa=Leaning Tower of Pisa|arc de triomphe=Arc de Triomphe|empire state building=Empire State Building|golden gate bridge=Golden Gate Bridge|taj mahal=Taj Mahal|qutub minar=Qutub Minar|burj khalifa=Burj Khalifa|pyramid of giza=Great Pyramid|parthenon=Parthenon|eiffel tower=Eiffel Tower|kremlin=Kremlin|hagia sophia=Hagia Sophia|great wall of china=Great Wall of China|sagrada familia=Sagrada Família|hubble telescope=Hubble telescope|international space station=International Space Station|venus de milo=Venus de Milo|sun=Sun|moon=Moon|solar system=solar system|grim reaper=grim reaper|horus=Eye of Horus|sphinx=Sphinx|great sphinx of giza=Great Sphinx|lotus temple=Lotus Temple|brandenburg gate=Brandenburg Gate|cn tower=CN Tower|space needle=Space Needle|chrysler building=Chrysler Building|pantheon=Pantheon|acropolis=Acropolis|gateway of india=Gateway of India|charminar=Charminar|forbidden city=Forbidden City|temple of heaven=Temple of Heaven|ashoka pillar=Ashoka Chakra|space shuttle=Space Shuttle'''
ALONE='''big ben=Big Ben|notre dame=Notre-Dame|mount fuji=Mount Fuji|christ the redeemer=Christ the Redeemer|petra=Petra|stonehenge=Stonehenge|david michelangelo=Michelangelo's David|hanuman=Hanuman|ganesha=Ganesha|shiva=Shiva|krishna=Krishna|vishnu=Vishnu|saraswati=the goddess Saraswati|durga=Durga|lakshmi=Lakshmi|athena=Athena|zeus=Zeus|poseidon=Poseidon|anubis=Anubis|medusa=Medusa|tutankhamun=Tutankhamun|nefertiti=Nefertiti|buddha=the Buddha|nandi bull=Nandi|santa claus=Santa Claus|thor hammer=Thor's hammer|earth globe=the Earth|mars planet=Mars|jupiter planet=Jupiter|venus planet=Venus|uranus planet=Uranus|saturn planet=Saturn|neptune planet=Neptune|pluto=Pluto|dna=DNA|cerberus=Cerberus|abu simbel=Abu Simbel|tikal=Tikal|chichen itza=Chichen Itza|sputnik=Sputnik|smurf=a Smurf|yin yang=yin and yang|om symbol=an Om'''
SOME='''french fries bacon spaghetti noodles corn popcorn lightning peas pancakes glasses sunglasses scissors headphones binoculars maracas trousers tights goggles teeth lungs seaweed ivy lavender wheat bamboo garlic ginger rice cheese bread broccoli toast sushi ramen celery butter coral bacteria armour armor milk orange juice lemonade soap toothpaste olive oil soup ham pepper shampoo overalls sweat pants short pants skis bongos panpipes churros grass spectacles curry samosa beef hot sauce shaving cream tobacco toilet tissue duct tape jewelry spinach kale lettuce cinnamon vanilla ketchup mustard mayonnaise fire flame amethyst quartz pliers nunchucks dentures holly mistletoe cereal ladle'''
CAPS={'mexican':'Mexican','christmas':'Christmas','easter':'Easter','santa':'Santa','german':'German','siamese':'Siamese','venus flytrap':'Venus flytrap','viking':'Viking','roman':'Roman','greek':'Greek','mayan':'Mayan','japanese':'Japanese','chinese':'Chinese','persian':'Persian','bengal':'Bengal','rubik':'Rubik','saturn v':'Saturn V','falcon 9':'Falcon 9','mars rover':'Mars rover','t-rex':'T-Rex','ferris':'Ferris','klein':'Klein','mobius':'Möbius','penrose':'Penrose','sierpinski':'Sierpinski','star of david':'Star of David','celtic':'Celtic','concorde':'Concorde','spitfire':'Spitfire','titanic':'Titanic','bengal':'Bengal','rottweiler':'Rottweiler','doberman':'Doberman','great dane':'Great Dane','jack russell':'Jack Russell','lego':'Lego','v8':'V8','ufo':'UFO','bunsen':'Bunsen',"newton's":"Newton's",'french':'French','hubble':'Hubble','spartan':'Spartan','swiss':'Swiss','irish':'Irish','tasmanian':'Tasmanian','komodo':'Komodo','sphynx':'Sphynx','dalmatian':'Dalmatian','venetian':'Venetian','tasmanian':'Tasmanian','chihuahua':'Chihuahua','shiba inu':'Shiba Inu','fly agaric':'fly agaric'}
_THE=dict(x.split('=') for x in THE.split('|')); _ALONE=dict(x.split('=') for x in ALONE.split('|'))
PLURAL=set('french fries|bacon|spaghetti|noodles|corn|popcorn|peas|pancakes|glasses|sunglasses|scissors|headphones|binoculars|maracas|trousers|tights|goggles|teeth|lungs|seaweed|ivy|lavender|wheat|bamboo|garlic|ginger|cheese|bread|broccoli|toast|sushi|ramen|celery|butter|coral|bacteria|armour|armor|milk|orange juice|lemonade|soap|toothpaste|olive oil|soup|ham|pepper|shampoo|overalls|sweat pants|short pants|skis|bongos|panpipes|churros|grass|spectacles|curry|hot sauce|shaving cream|toilet tissue|duct tape|jewelry|spinach|kale|lettuce|cinnamon|vanilla|ketchup|mustard|mayonnaise|flame|amethyst|quartz|pliers|nunchucks|dentures|holly|cereal|brussels sprouts|fruit juice|cocoa|celery|salad'.split('|'))
def written(t):
    """None when it is only a or an and its name."""
    if t in _THE: return 'the '+_THE[t]
    if t in _ALONE: return _ALONE[t]
    n=names(t)[0]; w=n
    for a,b in CAPS.items(): w=re.sub(r'(?<!\w)'+re.escape(a)+r'(?!\w)',b,w)
    if t in ('concorde','titanic'): return {'concorde':'Concorde','titanic':'the Titanic'}[t]
    if t in PLURAL: return w
    if w==n: return None
    return ('an ' if w[0] in 'AEIO' else 'a ')+w
