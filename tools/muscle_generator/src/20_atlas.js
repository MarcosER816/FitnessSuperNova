/* ---------- muscle catalogue ---------- */
const GROUPS=['Neck','Chest','Shoulders','Back','Upper arm','Forearm','Hand','Core','Hips & glutes','Thigh','Lower leg','Foot'];
// id: [name, group, action, origin → insertion, train it]
const INFO={
scm:['Sternocleidomastoid','Neck','Turns the head to the opposite side; both sides flex the neck','Sternum and clavicle → mastoid process','Neck flexion, resisted head turns'],
scal:['Scalenes','Neck','Side-bend the neck; lift the first ribs in hard breathing','Cervical vertebrae → ribs 1–2','Lateral neck flexion'],
sth:['Sternohyoid','Neck','Depresses the hyoid bone (swallowing, speech)','Manubrium of sternum → hyoid bone','Not trained'],
omo:['Omohyoid','Neck','Depresses the hyoid; crosses the posterior triangle','Upper border of scapula → hyoid bone','Not trained'],
splc:['Splenius capitis','Neck','Extends and turns the head to the same side','Nuchal ligament, C7–T3 → mastoid process and occiput','Neck extension'],
levs:['Levator scapulae','Neck','Elevates and downwardly rotates the scapula','C1–C4 → upper medial scapula','Shrugs; neck mobility work'],
pecc:['Pectoralis major, clavicular head','Chest','Flexes and horizontally adducts the arm (upper chest)','Medial clavicle → humerus, bicipital groove','Incline press, low‑to‑high cable fly'],
pecs:['Pectoralis major, sternal head','Chest','Adducts and internally rotates the arm; extends it from overhead','Sternum and ribs → humerus, bicipital groove','Bench press, dips, cable fly'],
pmin:['Pectoralis minor','Chest','Draws the scapula forward and down; lifts ribs','Ribs 3–5 → coracoid process','Dips, push-ups (deep to pec major)'],
serr:['Serratus anterior','Chest','Protracts and upwardly rotates the scapula','Ribs 1–8 → medial border of scapula','Scap push-ups, landmine press, ab wheel'],
dela:['Deltoid, anterior','Shoulders','Flexes and internally rotates the arm','Lateral clavicle → deltoid tuberosity','Overhead press, front raise'],
dell:['Deltoid, lateral','Shoulders','Abducts the arm (shoulder width)','Acromion → deltoid tuberosity','Lateral raise, upright row'],
delp:['Deltoid, posterior','Shoulders','Extends and externally rotates the arm','Spine of scapula → deltoid tuberosity','Reverse fly, face pull'],
infra:['Infraspinatus','Shoulders','Externally rotates the arm; rotator cuff stabilizer','Infraspinous fossa → greater tubercle','Cable external rotation, face pull'],
supra:['Supraspinatus','Shoulders','Starts arm abduction; rotator cuff stabilizer','Supraspinous fossa → greater tubercle','Light lateral raise, scaption'],
termin:['Teres minor','Shoulders','Externally rotates the arm; rotator cuff','Lateral border of scapula → greater tubercle','Side-lying external rotation'],
termaj:['Teres major','Back','Extends, adducts and internally rotates the arm','Inferior angle of scapula → humerus','Rows, pull-ups, straight-arm pulldown'],
trapu:['Trapezius, upper','Back','Elevates and upwardly rotates the scapula','Occiput and nuchal ligament → lateral clavicle','Shrugs, farmer carries'],
trapm:['Trapezius, middle','Back','Retracts the scapula','C7–T3 → acromion and spine of scapula','Rows, band pull-aparts'],
trapl:['Trapezius, lower','Back','Depresses and upwardly rotates the scapula','T4–T12 → root of scapular spine','Prone Y-raises, low-trap raises'],
lat:['Latissimus dorsi','Back','Extends, adducts and internally rotates the arm','T7–L5, thoracolumbar fascia, iliac crest → humerus','Pull-ups, lat pulldown, rows'],
rhomb:['Rhomboids','Back','Retract and elevate the scapula','C7–T5 spinous processes → medial border of scapula','Rows, band pull-aparts'],
erec:['Erector spinae','Back','Extends and stabilizes the spine','Sacrum and iliac crest → ribs and vertebrae','Deadlift, back extension, good morning'],
bic:['Biceps brachii','Upper arm','Flexes the elbow and supinates the forearm','Scapula (two heads) → radial tuberosity','Curls, chin-ups'],
brach:['Brachialis','Upper arm','Flexes the elbow in any grip','Lower humerus → ulnar tuberosity','Hammer curl, reverse curl'],
trilong:['Triceps, long head','Upper arm','Extends the elbow; helps extend the shoulder','Infraglenoid tubercle → olecranon','Overhead triceps extension'],
trilat:['Triceps, lateral head','Upper arm','Extends the elbow','Posterior humerus → olecranon','Pushdowns, close-grip bench'],
cbr:['Coracobrachialis','Upper arm','Flexes and adducts the arm','Coracoid process → mid-medial humerus','Front raise, cable fly'],
anc:['Anconeus','Upper arm','Assists elbow extension; steadies the elbow','Lateral epicondyle → olecranon','Triceps extensions'],
trimed:['Triceps, medial head','Upper arm','Extends the elbow (works in every rep)','Lower posterior humerus → olecranon','Reverse-grip pushdown'],
brad:['Brachioradialis','Forearm','Flexes the elbow in a neutral grip','Lateral supracondylar ridge → radial styloid','Hammer curl, reverse curl'],
ecrl:['Extensor carpi radialis longus','Forearm','Extends and radially deviates the wrist','Lateral supracondylar ridge → 2nd metacarpal','Reverse wrist curls'],
extd:['Extensor digitorum','Forearm','Extends the fingers and wrist','Lateral epicondyle → fingers 2–5','Band finger extensions'],
ecu:['Extensor carpi ulnaris','Forearm','Extends and ulnarly deviates the wrist','Lateral epicondyle → 5th metacarpal','Reverse wrist curls'],
fcr:['Flexor carpi radialis','Forearm','Flexes and radially deviates the wrist','Medial epicondyle → 2nd metacarpal','Wrist curls'],
fds:['Flexor digitorum superficialis','Forearm','Flexes the fingers','Medial epicondyle and radius → middle phalanges','Dead hangs, grippers'],
fcu:['Flexor carpi ulnaris','Forearm','Flexes and ulnarly deviates the wrist','Medial epicondyle → pisiform','Wrist curls'],
palm:['Palmaris longus','Forearm','Flexes the wrist; tenses the palmar aponeurosis','Medial epicondyle → palmar aponeurosis','Wrist curls'],
ecrb:['Extensor carpi radialis brevis','Forearm','Extends and radially deviates the wrist','Lateral epicondyle → 3rd metacarpal','Reverse wrist curls'],
edm:['Extensor digiti minimi','Forearm','Extends the little finger','Lateral epicondyle → little finger','Band finger extensions'],
aplb:['Abductor pollicis longus & extensor pollicis brevis','Forearm','Abduct and extend the thumb','Back of radius and ulna → base of thumb','Thumb extension with a band'],
epl:['Extensor pollicis longus','Forearm','Extends the thumb tip','Back of ulna → distal phalanx of thumb','Thumb extension with a band'],
pron:['Pronator teres','Forearm','Pronates the forearm; assists elbow flexion','Medial epicondyle → mid radius','Dumbbell pronation'],
then:['Thenar muscles','Hand','Abduct, flex and oppose the thumb','Flexor retinaculum, carpals → thumb','Pinch grip, grippers'],
hypo:['Hypothenar muscles','Hand','Abduct and flex the little finger','Pisiform, hamate → little finger','Grip work'],
fdi:['Dorsal interossei','Hand','Spread the fingers; the first one helps pinch','Between the metacarpals → bases of the fingers','Pinch grip, finger spreading with a band'],
hext:['Extensor tendons (hand)','Hand','Carry finger extension to the fingers','Extensor digitorum → finger extensor hoods','Not trained directly'],
paln:['Palmar aponeurosis','Hand','Protects palm tendons; anchors palm skin','Palmaris longus → finger sheaths','Not a muscle'],
iobl:['Internal oblique','Core','Rotates and side-bends the trunk (deep to external oblique)','Thoracolumbar fascia, iliac crest → lower ribs, linea alba','Woodchoppers, side plank'],
rect:['Rectus abdominis','Core','Flexes the trunk (the "six-pack")','Pubic crest → ribs 5–7','Hanging leg raise, crunches, ab wheel'],
eobl:['External oblique','Core','Rotates and side-bends the trunk','Ribs 5–12 → linea alba, iliac crest','Woodchoppers, side plank, Pallof press'],
lalba:['Linea alba','Core','Tendinous midline seam of the abdominal wall','Xiphoid process → pubic symphysis','Not trained directly'],
gmax:['Gluteus maximus','Hips & glutes','Extends and externally rotates the hip','Ilium, sacrum, coccyx → IT band and gluteal tuberosity','Hip thrust, squat, deadlift'],
gmed:['Gluteus medius','Hips & glutes','Abducts the hip; keeps the pelvis level on one leg','Outer ilium → greater trochanter','Side-lying abduction, single-leg work'],
tfl:['Tensor fasciae latae','Hips & glutes','Flexes, abducts and internally rotates the hip','ASIS → iliotibial band','Cable hip abduction'],
itb:['Iliotibial band','Hips & glutes','Thick fascia that carries TFL and glute force and steadies the knee','Ilium → lateral tibia (Gerdy’s tubercle)','Not a muscle; trained via glutes and TFL'],
sart:['Sartorius','Thigh','Flexes, abducts and externally rotates the hip; flexes the knee','ASIS → medial tibia (pes anserinus)','Hip flexion with external rotation'],
ilps:['Iliopsoas','Hips & glutes','Flexes the hip; the main muscle for lifting the thigh','Lumbar vertebrae and inner ilium → lesser trochanter of the femur','Hanging leg raise, resisted knee raise'],
rf:['Rectus femoris','Thigh','Extends the knee and flexes the hip','AIIS → patella, via the quadriceps tendon','Squat, leg extension, sissy squat'],
vl:['Vastus lateralis','Thigh','Extends the knee (outer quad sweep)','Greater trochanter, linea aspera → patella','Squat, leg press'],
vm:['Vastus medialis','Thigh','Extends the knee (the "teardrop")','Linea aspera → patella','Deep squat, split squat'],
vi:['Vastus intermedius','Thigh','Extends the knee (deep to rectus femoris)','Front of femur → patella','Squat, leg extension'],
qten:['Quadriceps tendon','Thigh','Joins the four quadriceps to the patella','Quadriceps → patella','Loaded by squats'],
addl:['Adductor longus','Thigh','Adducts the hip','Pubis → linea aspera','Copenhagen plank, adductor machine'],
addm:['Adductor magnus','Thigh','Adducts and extends the hip','Ischiopubic ramus → linea aspera, adductor tubercle','Sumo deadlift, wide squat'],
grac:['Gracilis','Thigh','Adducts the hip and flexes the knee','Pubis → medial tibia (pes anserinus)','Adductor work'],
pect:['Pectineus','Thigh','Adducts and flexes the hip','Pubis → upper femur','Adductor machine'],
bf:['Biceps femoris','Thigh','Flexes the knee and extends the hip','Ischial tuberosity and femur → fibular head','Romanian deadlift, Nordic curl, leg curl'],
st:['Semitendinosus','Thigh','Flexes the knee, extends the hip, rotates the tibia inward','Ischial tuberosity → medial tibia','Romanian deadlift, leg curl'],
sm:['Semimembranosus','Thigh','Flexes the knee and extends the hip','Ischial tuberosity → medial tibial condyle','Romanian deadlift, leg curl'],
gasm:['Gastrocnemius, medial head','Lower leg','Plantarflexes the ankle; flexes the knee','Medial femoral condyle → calcaneus via Achilles','Standing calf raise'],
gasl:['Gastrocnemius, lateral head','Lower leg','Plantarflexes the ankle; flexes the knee','Lateral femoral condyle → calcaneus via Achilles','Standing calf raise'],
sol:['Soleus','Lower leg','Plantarflexes the ankle (bent-knee calf work)','Tibia and fibula → calcaneus','Seated calf raise'],
plant:['Plantaris','Lower leg','Weakly assists calf and knee flexion','Lateral femur above the knee → calcaneus','Calf raises'],
fdl:['Flexor digitorum longus','Lower leg','Flexes toes 2–5; plantarflexes','Back of tibia → toes 2–5','Towel curls, calf raises'],
fbr:['Fibularis brevis','Lower leg','Everts and plantarflexes the foot','Lower fibula → 5th metatarsal','Banded eversion'],
ehl:['Extensor hallucis longus','Lower leg','Extends the big toe; dorsiflexes','Middle fibula → big toe','Toe raises'],
achi:['Achilles tendon','Lower leg','Transmits calf force to the heel','Gastrocnemius and soleus → calcaneus','Loaded via calf raises and jumping'],
ta:['Tibialis anterior','Lower leg','Dorsiflexes and inverts the foot','Lateral tibia → 1st cuneiform and metatarsal','Tib raises, toe walks'],
edl:['Extensor digitorum longus','Lower leg','Extends the toes; dorsiflexes the ankle','Tibia and fibula → toes 2–5','Tib raises'],
pl:['Fibularis longus','Lower leg','Everts and plantarflexes the foot','Upper fibula → 1st metatarsal (under the foot)','Banded eversion, calf raises'],
edb:['Extensor digitorum brevis','Foot','Extends toes 1–4','Calcaneus → toes 1–4','Toe raises'],
abh:['Abductor hallucis','Foot','Abducts the big toe; supports the arch','Calcaneus → big toe','Short-foot drill'],
adm:['Abductor digiti minimi (foot)','Foot','Abducts the little toe; supports outer foot','Calcaneus → little toe','Toe spreading'],
fext:['Extensor tendons (foot)','Foot','Tibialis anterior, extensor hallucis and extensor digitorum tendons crossing the foot','Shin muscles → foot and toes','Not trained directly'],
patt:['Patellar tendon','Thigh','Carries quadriceps force to the tibia','Patella → tibial tuberosity','Loaded by squats and leg extensions'],
};
/* ---------- laying muscles out ----------
   Limb coordinates: s along the bone (0 to 1), phi around it (0 front, 90 outer side, 180 back, -90 inner side), rho out from it.
   Trunk: FR / BK / SD drop a point onto the front, back or side of the trunk; TR goes around it by angle. `off` lifts it. */
function limb(A,B){const a=nrm(sub(B,A)),l=nrm(sub([1,0,0],sc(a,a[0]))),f=nrm(cross(l,a)),F=dot(f,[0,0,1])<0?sc(f,-1):f;
  const g=(s,phi,rho)=>{const c=Math.cos(phi*RAD),d=Math.sin(phi*RAD);return add(add(A,sc(sub(B,A),s)),add(sc(F,rho*c),sc(l,rho*d)))};g.A=A;g.B=B;g.ax=a;return g}
const AR=limb(S0,E0),FA=limb(E0,W0),TH=limb(H0,K0),LG=limb(K0,A0);
const tsd=(x,y,z)=>sdfL(TRK,x,y,z);
function cast(o,d,off){let t=.0;for(let i=0;i<40;i++){const p=add(o,sc(d,.32-t)),v=tsd(p[0],p[1],p[2])-off;if(v<2e-4)break;t+=v*.9}return add(o,sc(d,.32-t))}
const FR=(x,y,off=0)=>cast([x,y,0],[0,0,1],off),BK=(x,y,off=0)=>cast([x,y,0],[0,0,-1],off),SD=(y,z,off=0)=>cast([0,y,z],[1,0,0],off);
const TR=(ang,y,off=0)=>cast([0,y,-.005],[Math.sin(ang*RAD),0,Math.cos(ang*RAD)],off);

/* Each entry: c = one centre line with half widths w and half heights h (a belly), or f = several fiber lines side by side
   with heights h (a sheet; the lines run along its inner face). ta, tb: share that is tendon at the origin and insertion
   (a list gives it across the width). tg: how far tendon reaches up the middle. type: which bones carry it; o / i: the bone at
   the origin / insertion and how far its hold reaches. L: layer, deep to superficial. on: lie on whatever is beneath. */
const M=[];
const mus=(id,L,type,d)=>M.push({id,L,type,...d});
const G='girdle',SB='scap',HU_='shoulder';
// neck
mus('scal',1,'neck',{c:[[.026,1.575,-.008],[.037,1.525,-.009],[.056,1.474,.004]],w:[.011,.016,.016],h:[.004,.007,.005],o:['neck',.3],i:['t3',.5]});
mus('levs',1,'neck',{c:[[.036,1.596,-.024],[.042,1.535,-.030],[.076,1.452,-.080]],w:[.011,.015,.012],h:[.004,.007,.005],i:[SB,.6]});
mus('splc',1,'neck',{c:[[.006,1.475,-.066],[.029,1.545,-.047],[.047,1.614,-.034]],w:[.013,.021,.017],h:[.006,.010,.006],i:['head',.4]});
mus('sth',2,'neck',{c:[[.010,1.452,.062],[.0125,1.50,.054],[.0105,1.552,.045]],w:[.008,.0085,.006],h:[.004,.0055,.003],o:['t3',.3]});
mus('omo',2,'neck',{c:[[.105,1.468,-.03],[.056,1.480,.004],[.025,1.512,.034],[.013,1.553,.041]],w:[.005,.005,.0055,.005],h:[.003,.003,.003,.0025],o:[SB,.4]});
mus('scm',5,'neck',{multi:[{c:[[.0125,1.453,.066],[.0215,1.495,.050],[.0350,1.55,.021],[.0460,1.598,-.008],[.0535,1.634,-.027]],w:[.0065,.0105,.0140,.0145,.011],h:[.005,.0068,.0080,.0072,.005],ta:.13},
  {c:[[.046,1.460,.058],[.0400,1.505,.036],[.0425,1.555,.008],[.0500,1.605,-.017],[.0545,1.634,-.031]],w:[.012,.0110,.010,.010,.008],h:[.0035,.0055,.0065,.0060,.004],ta:.08}],o:['t3',.25],i:['head',.35]});
mus('trapu',6,'neck',{f:[[[.030,1.645,-.058],[.041,1.575,-.044],[.064,1.514,-.032],[.112,1.482,-.004],[.152,1.482,.006]],[[.012,1.632,-.072],[.033,1.56,-.061],[.066,1.506,-.049],[.122,1.485,-.026],[.168,1.482,-.010]],
  [[.004,1.58,-.064],[.030,1.525,-.069],[.075,1.49,-.066],[.13,1.483,-.046],[.177,1.480,-.026]],[[.003,1.525,-.068],[.030,1.492,-.077],[.080,1.475,-.080],[.135,1.473,-.063],[.180,1.476,-.040]],[[.003,1.478,-.080],[.035,1.465,-.090],[.085,1.460,-.097],[.13,1.462,-.082],[.176,1.472,-.050]]],
  h:[.004,.010,.0135,.011,.004],ta:[.02,.04,.08,.12,.16],tb:.03,bn:7,o:['neck',.2],i:[G,.75]});
// chest
mus('pmin',1,'trunk',{f:[[FR(.060,1.372,.002),FR(.092,1.40,.003),[.137,1.436,.012]],[FR(.075,1.335,.002),FR(.105,1.375,.004),[.138,1.434,.014]],[FR(.088,1.298,.002),FR(.114,1.35,.004),[.139,1.432,.016]]],h:[.003,.009,.004],tb:.15,i:[SB,.6]});
mus('pecs',3,'trunk',{f:[[FR(.0045,1.440,.003),FR(.05,1.418,.007),FR(.10,1.396,.012),[.158,1.372,.052],AR(.27,38,.0195)],[FR(.0045,1.385,.003),FR(.05,1.372,.006),FR(.10,1.366,.010),[.160,1.357,.047],AR(.245,30,.0195)],
  [FR(.0045,1.335,.003),FR(.05,1.325,.005),FR(.098,1.33,.008),[.160,1.342,.042],AR(.22,22,.0195)],[FR(.007,1.285,.003),FR(.052,1.278,.005),FR(.098,1.292,.007),[.160,1.328,.037],AR(.195,14,.0195)],
  [FR(.018,1.243,.003),FR(.058,1.242,.004),TR(50,1.262,.006),[.158,1.314,.031],AR(.165,6,.0195)]],h:[.004,.018,.026,.020,.005],ta:[.03,.04,.05,.06,.1],tb:.11,bn:9,bg:.10,i:[HU_,.42]});
mus('pecc',4,'trunk',{f:[[[.116,1.466,.041],[.143,1.439,.049],[.172,1.40,.044],AR(.33,48,.0205)],[[.090,1.461,.054],[.126,1.426,.064],[.166,1.386,.053],AR(.32,44,.0205)],[[.064,1.455,.066],[.109,1.416,.076],[.161,1.373,.058],AR(.31,40,.0205)],
  [[.038,1.450,.069],[.092,1.408,.083],[.157,1.361,.060],AR(.30,36,.0205)],[[.013,1.444,.069],[.078,1.396,.085],[.153,1.350,.060],AR(.29,32,.0205)]],h:[.005,.0155,.0165,.005],ta:.03,tb:.08,bn:7,bg:.08,sq:2.6,o:[G,.25],i:[HU_,.42]});
mus('serr',2,'trunk',{multi:[0,1,2,3,4].map(i=>{const y=1.318-i*.0345,a=53+i*6;return{c:[TR(a,y-.002,.004),TR(a+16,y+.004,.007),TR(a+38,y+.021,.006),TR(a+58,y+.044,-.002)],w:[.0065,.0155,.0175,.013],h:[.004,.0125,.0115,.002],ta:.04,sq:2.4}}),i:[SB,.4,.5]});
// shoulder
mus('dela',5,'arm',{f:[[[.100,1.462,.053],[.147,1.442,.066],AR(.20,14,.056),AR(.36,40,.040),AR(.52,72,.0165)],[[.125,1.468,.040],[.170,1.449,.057],AR(.19,32,.057),AR(.36,52,.041),AR(.525,76,.0165)],[[.147,1.471,.022],[.189,1.452,.042],AR(.18,50,.0565),AR(.36,64,.041),AR(.53,81,.0165)],[[.170,1.475,.000],[.209,1.453,.020],AR(.175,70,.0545),AR(.36,77,.040),AR(.535,86,.0165)]],
  h:[.004,.015,.018,.012,.004],ta:.02,tb:.10,bn:5,bg:.10,sq:3.4,o:[G,.5]});
mus('dell',5,'arm',{f:[[[.160,1.475,.010],[.201,1.455,.030],AR(.17,59,.0535),AR(.36,70,.0395),AR(.535,84,.0165)],[[.180,1.476,-.010],[.216,1.453,.0035],AR(.17,80,.0525),AR(.36,83,.0395),AR(.545,89,.0165)],[[.187,1.475,-.024],[.219,1.45,-.014],AR(.17,99,.0525),AR(.36,96,.0395),AR(.545,93,.0165)],[[.185,1.471,-.046],[.212,1.444,-.040],AR(.17,120,.0535),AR(.36,110,.0395),AR(.535,98,.0165)]],
  h:[.005,.019,.0215,.0135,.004],ta:.02,tb:.09,bn:6,bg:.12,sq:3.2,o:[SB,.5]});
mus('delp',5,'arm',{f:[[[.187,1.472,-.038],[.215,1.444,-.032],AR(.17,111,.053),AR(.35,105,.0395),AR(.53,96,.0165)],[[.160,1.462,-.070],[.196,1.434,-.063],AR(.18,132,.0525),AR(.35,120,.039),AR(.525,101,.0165)],[[.130,1.450,-.092],[.176,1.420,-.082],AR(.20,149,.051),AR(.36,132,.038),AR(.52,105,.0165)],[[.098,1.434,-.106],[.155,1.402,-.094],AR(.23,163,.049),AR(.38,143,.037),AR(.515,109,.0165)]],
  h:[.004,.014,.0175,.011,.004],ta:[.03,.05,.08,.14],tb:.10,bn:5,bg:.10,sq:3.4,o:[SB,.5]});
mus('supra',1,'girdle',{c:[[.084,1.443,-.100],[.130,1.462,-.070],[.172,1.452,-.035],AR(-.02,95,.029)],w:[.012,.016,.011,.008],h:[.007,.011,.007,.004],tb:.2,i:[HU_,.3]});
mus('infra',2,'girdle',{f:[[[.079,1.421,-.113],[.125,1.427,-.112],[.170,1.421,-.076],AR(.03,120,.030)],[[.073,1.385,-.117],[.124,1.402,-.116],[.171,1.410,-.078],AR(.05,132,.030)],[[.075,1.338,-.121],[.126,1.374,-.117],[.171,1.398,-.080],AR(.075,142,.030)],[[.088,1.295,-.121],[.130,1.347,-.114],[.170,1.386,-.080],AR(.10,150,.030)]],h:[.005,.0135,.012,.004],ta:.02,tb:.14,bn:5,sq:2.7,i:[HU_,.35]});
mus('termin',2,'girdle',{c:[[.118,1.318,-.113],[.143,1.350,-.106],[.172,1.378,-.078],AR(.13,152,.030)],w:[.007,.0105,.009,.006],h:[.005,.0095,.008,.004],tb:.12,i:[HU_,.35]});
mus('termaj',3,'girdle',{c:[[.105,1.290,-.121],[.133,1.313,-.112],[.166,1.337,-.078],[.182,1.345,-.040],AR(.27,-35,.0165)],w:[.013,.0185,.0185,.014,.010],h:[.007,.0175,.0185,.011,.003],tb:.14,i:[HU_,.45]});
// back
mus('erec',1,'trunk',{multi:[{c:[BK(.018,.945,.008),BK(.026,1.02,.008),BK(.030,1.09,.009),BK(.031,1.17,.007),BK(.029,1.27,.006),BK(.024,1.38,.006),[.020,1.47,-.062]],w:[.012,.021,.024,.0215,.0175,.0145,.010],h:[.008,.019,.0215,.017,.0125,.010,.006],ta:.12},
  {c:[BK(.046,1.055,.002),BK(.055,1.10,.004),BK(.062,1.16,.004),BK(.060,1.26,.003),BK(.054,1.35,.002)],w:[.008,.016,.019,.0145,.009],h:[.004,.010,.013,.009,.004],ta:.1}],o:['pelvis',.12]});
mus('rhomb',2,'trunk',{f:[[BK(.004,1.475,.010),BK(.04,1.462,.013),[.074,1.447,-.104]],[BK(.004,1.44,.010),BK(.04,1.42,.013),[.074,1.413,-.112]],[BK(.004,1.40,.011),BK(.04,1.378,.013),[.075,1.372,-.116]],[BK(.004,1.355,.011),BK(.045,1.335,.012),[.084,1.325,-.118]]],h:[.003,.007,.004],ta:.06,tb:.04,bn:6,i:[SB,.8]});
mus('lat',4,'trunk',{f:[[BK(.004,1.275,.014),BK(.055,1.292,.017),TR(138,1.308,.024),[.163,1.338,-.064],[.186,1.345,-.030],AR(.235,-28,.0155)],[BK(.004,1.195,.013),BK(.055,1.215,.017),TR(128,1.25,.017),[.164,1.318,-.056],[.187,1.338,-.027],AR(.25,-30,.0155)],[BK(.005,1.105,.014),BK(.055,1.145,.017),TR(122,1.21,.014),[.164,1.304,-.050],[.187,1.331,-.024],AR(.265,-32,.0155)],
  [BK(.022,1.025,.013),BK(.070,1.09,.014),TR(113,1.175,.012),[.163,1.290,-.043],[.187,1.324,-.021],AR(.28,-34,.0155)],[TR(133,1.025,.010),TR(121,1.09,.010),TR(103,1.18,.011),[.161,1.276,-.035],[.186,1.317,-.018],AR(.295,-36,.0155)]],
  h:[.003,.0065,.0155,.021,.014,.004],ta:[.06,.14,.24,.27,.10],tb:.09,bn:11,bg:.10,i:[HU_,.34]});
mus('trapm',6,'trunk',{f:[[BK(.003,1.478,.010),[.040,1.468,-.092],[.090,1.466,-.100],[.142,1.468,-.082],[.182,1.476,-.046]],[BK(.003,1.45,.011),BK(.045,1.445,.020),[.095,1.449,-.111],[.137,1.458,-.092],[.168,1.470,-.066]],[BK(.003,1.42,.012),BK(.045,1.42,.021),[.090,1.436,-.117],[.124,1.447,-.102],[.150,1.460,-.082]],[BK(.003,1.385,.013),BK(.040,1.395,.022),[.076,1.418,-.121],[.104,1.432,-.112],[.128,1.450,-.096]],[BK(.003,1.35,.014),BK(.035,1.365,.022),[.062,1.394,-.124],[.084,1.413,-.119],[.104,1.438,-.107]]],
  h:[.003,.0085,.0115,.008,.0035],ta:[.12,.18,.2,.14,.08],tb:.05,bn:8,bg:.08,i:[SB,.75]});
mus('trapl',6,'trunk',{f:[[BK(.003,1.352,.014),BK(.030,1.370,.022),[.058,1.396,-.124],[.092,1.428,-.113]],[BK(.003,1.30,.014),BK(.028,1.330,.022),[.056,1.374,-.126],[.088,1.423,-.115]],[BK(.003,1.245,.014),BK(.027,1.292,.021),[.055,1.354,-.127],[.084,1.418,-.117]],[BK(.003,1.19,.014),BK(.026,1.255,.021),[.054,1.336,-.128],[.081,1.413,-.118]],[BK(.003,1.13,.014),BK(.024,1.215,.021),[.052,1.316,-.128],[.078,1.408,-.119]]],
  h:[.0025,.007,.0095,.004],ta:[.08,.08,.1,.14,.2],tb:.12,bn:6,bg:.08,i:[SB,.65]});
// core
mus('iobl',1,'trunk',{f:[[TR(118,1.03,.001),TR(100,1.075,.001),TR(80,1.125,.001),TR(62,1.165,.001)],[TR(100,1.02,.001),TR(82,1.06,.001),TR(62,1.105,.001),TR(44,1.135,.001)],[TR(82,1.01,.001),TR(65,1.045,.001),TR(47,1.08,.001),TR(33,1.10,.001)],[TR(66,.995,.001),TR(50,1.015,.001),TR(38,1.03,.001),TR(30,1.04,.001)]],h:[.003,.008,.0075,.002],ta:.05,tb:.12,bn:8,o:['pelvis',.3]});
mus('eobl',3,'trunk',{f:[[TR(57,1.262,.004),TR(46,1.225,.007),TR(37,1.180,.006),TR(30,1.135,.004)],[TR(76,1.228,.004),TR(61,1.165,.009),TR(45,1.095,.008),TR(31,1.035,.004)],[TR(95,1.188,.005),TR(80,1.12,.010),TR(61,1.045,.009),TR(40,.975,.006),FR(.026,.905,.006)],[TR(112,1.150,.005),TR(99,1.09,.010),TR(83,1.035,.011),TR(62,.99,.009),FR(.108,.968,.010)],[TR(127,1.12,.004),TR(117,1.075,.009),TR(105,1.045,.010),TR(90,1.018,.009)]],
  h:[.0045,.0105,.0115,.003],ta:.02,tb:[.24,.26,.40,.13,.04],bn:6,bg:.34,bf:.42,i:['pelvis',.3]});
mus('rect',3,'trunk',{c:[FR(.0125,.895,.006),FR(.0225,.95,.007),FR(.0305,1.02,.007),FR(.0345,1.09,.007),FR(.037,1.155,.007),FR(.041,1.215,.005),FR(.046,1.258,.003)],w:[.0085,.019,.0275,.0315,.034,.036,.034],h:[.005,.010,.013,.014,.014,.012,.005],ta:.06,tb:.03,sq:3.4,bands:[.46,.645,.815],o:['pelvis',.12]});
mus('lalba',4,'trunk',{mid:1,ten:1,c:[FR(0,.90,.006),FR(0,1.0,.010),FR(0,1.12,.011),FR(0,1.235,.006)],w:[.004,.0045,.006,.006],h:[.0015,.002,.002,.0015],sq:3,o:['pelvis',.12]});
// arm
mus('cbr',2,'arm',{c:[[.143,1.432,.018],AR(.05,-45,.034),AR(.25,-68,.027),AR(.47,-85,.014)],w:[.005,.0095,.0105,.007],h:[.004,.0095,.0095,.004],ta:.1,o:[SB,.4]});
mus('brach',1,'arm',{c:[AR(.42,40,.017),AR(.55,30,.023),AR(.72,18,.026),AR(.88,10,.025),FA(.00,2,.022),FA(.10,-8,.013)],w:[.012,.028,.034,.031,.020,.008],h:[.006,.0135,.0165,.0145,.010,.004],tb:.12,bow:.7});
mus('bic',3,'arm',{c:[[.158,1.424,.022],AR(.10,-2,.034),AR(.28,-2,.039),AR(.47,0,.0435),AR(.64,2,.0435),AR(.81,4,.0385),AR(.94,6,.0325),FA(.06,14,.0245),FA(.185,28,.013)],w:[.006,.014,.0245,.0315,.0325,.0245,.0125,.007,.005],h:[.004,.011,.0185,.0245,.0265,.0185,.0085,.0045,.003],ta:.13,tb:.17,tg:.05,gr:.16,o:[SB,.16],bow:.7});
mus('trilong',2,'arm',{c:[[.170,1.390,-.040],AR(.12,212,.034),AR(.28,210,.039),AR(.45,205,.038),AR(.62,197,.033),AR(.80,187,.0285),AR(.99,180,.0255)],w:[.007,.018,.0255,.0265,.022,.0165,.012],h:[.006,.017,.0235,.0225,.0135,.0065,.004],ta:.07,tb:.36,tg:.08,o:[SB,.2],i:['elbow',.22]});
mus('trilat',3,'arm',{c:[AR(.12,128,.024),AR(.26,132,.032),AR(.42,138,.036),AR(.57,146,.034),AR(.74,160,.0295),AR(.90,174,.027),AR(1.0,180,.0255)],w:[.008,.018,.0235,.022,.0155,.011,.009],h:[.006,.0165,.0215,.018,.0095,.005,.004],ta:.04,tb:.36,tg:.06,i:['elbow',.22]});
mus('trimed',1,'arm',{c:[AR(.48,-150,.018),AR(.65,-160,.024),AR(.82,-170,.0245),AR(.98,180,.022)],w:[.010,.026,.0285,.014],h:[.005,.0125,.012,.005],tb:.14,i:['elbow',.22]});
mus('anc',2,'fore',{c:[AR(.985,142,.030),FA(.06,170,.031),FA(.19,-168,.021)],w:[.005,.0115,.005],h:[.003,.0065,.003],o:[HU_,.3]});
// forearm
mus('brad',4,'fore',{c:[AR(.66,82,.020),AR(.80,72,.032),AR(.94,64,.0385),FA(.08,56,.0405),FA(.24,52,.037),FA(.42,58,.0295),FA(.62,72,.0215),FA(.96,86,.0185)],w:[.006,.0125,.0175,.0205,.020,.014,.0055,.005],h:[.005,.012,.0155,.0165,.0145,.0085,.003,.002],ta:.03,tb:.31,tg:.05,bow:.7});
mus('ecrl',3,'fore',{c:[AR(.82,96,.024),AR(.95,95,.036),FA(.09,90,.0395),FA(.24,92,.0345),FA(.42,102,.0265),FA(.62,115,.0205),FA(.95,128,.0185),HP(.032,.019,-.0135)],w:[.005,.012,.0155,.014,.0075,.004,.0038,.0036],h:[.004,.0105,.013,.0105,.005,.0022,.002,.0018],ta:.03,tb:.45,tg:.03});
mus('ecrb',2,'fore',{c:[AR(.965,108,.029),FA(.10,112,.033),FA(.27,114,.0325),FA(.45,116,.027),FA(.62,120,.021),FA(.95,138,.018),HP(.032,.007,-.0135)],w:[.004,.010,.0125,.011,.0055,.004,.0036],h:[.003,.0095,.011,.0085,.004,.002,.0018],ta:.05,tb:.44});
mus('extd',3,'fore',{c:[AR(.965,122,.031),FA(.09,133,.0355),FA(.25,139,.034),FA(.42,144,.0285),FA(.60,150,.023),FA(.80,160,.0195),FA(1.0,170,.0185)],w:[.005,.012,.0155,.014,.0098,.0072,.0085],h:[.004,.0095,.0115,.0095,.006,.003,.0025],ta:.05,tb:.31,tg:.05,bn:3,bg:.12});
mus('edm',3,'fore',{c:[FA(.06,152,.033),FA(.20,156,.033),FA(.38,161,.028),FA(.58,168,.022),FA(1.0,186,.0185),HP(.045,-.019,-.0135)],w:[.004,.0065,.0068,.005,.0035,.003],h:[.003,.0075,.0075,.0045,.0022,.0016],tb:.46});
mus('ecu',3,'fore',{c:[AR(.975,138,.031),FA(.10,168,.0335),FA(.26,174,.0325),FA(.44,180,.0275),FA(.62,188,.022),FA(.95,212,.0195),HP(.02,-.024,-.0095)],w:[.004,.0095,.0115,.0095,.0058,.0042,.004],h:[.003,.009,.0105,.0085,.0045,.0024,.002],ta:.05,tb:.4});
mus('aplb',4,'fore',{c:[FA(.40,158,.017),FA(.56,140,.0215),FA(.72,120,.0225),FA(.88,98,.0205),FA(1.0,82,.0205),HP(.022,.030,.004)],w:[.005,.0105,.012,.0085,.0052,.0045],h:[.003,.0065,.0075,.0045,.0026,.002],ta:.05,tb:.36,bn:2,bg:.16});
mus('epl',2,'fore',{c:[FA(.45,176,.017),FA(.62,170,.0205),FA(.80,160,.0195),FA(1.0,138,.0185),HP(.030,.036,-.003),HP(.055,.047,.014)],w:[.004,.0065,.0055,.0036,.0032,.003],h:[.003,.005,.004,.002,.0018,.0016],tb:.56});
mus('fds',1,'fore',{c:[AR(.965,-96,.028),FA(.10,-78,.030),FA(.27,-58,.029),FA(.46,-38,.0255),FA(.66,-20,.021),FA(.86,-10,.0175),FA(1.02,-6,.0155)],w:[.008,.0215,.0275,.026,.021,.015,.0125],h:[.005,.0155,.017,.0145,.0105,.007,.005],ta:.05,tb:.28,tg:.1,bn:4,bg:.1});
mus('pron',2,'fore',{c:[AR(.93,-86,.026),FA(.02,-55,.0325),FA(.13,-22,.0345),FA(.26,18,.0295),FA(.42,58,.0185)],w:[.005,.0115,.0135,.0115,.006],h:[.004,.0105,.012,.009,.003],ta:.07,tb:.1});
mus('fcr',3,'fore',{c:[AR(.96,-100,.030),FA(.09,-70,.0365),FA(.24,-42,.0355),FA(.40,-20,.0305),FA(.56,-4,.0255),FA(.78,10,.0205),FA(1.0,18,.0185),HP(.02,.012,.013)],w:[.004,.0105,.0135,.0115,.006,.004,.0038,.0036],h:[.003,.0095,.0115,.0095,.0048,.0026,.0022,.002],ta:.06,tb:.41,tg:.03});
mus('palm',4,'fore',{c:[AR(.96,-104,.032),FA(.09,-90,.0385),FA(.22,-72,.0395),FA(.36,-50,.035),FA(.50,-30,.029),FA(.76,-10,.0225),FA(1.0,-2,.0205),HP(.014,0,.0185)],w:[.003,.0072,.0088,.0072,.0036,.0028,.0032,.005],h:[.003,.0068,.0078,.0058,.0026,.0018,.0016,.0012],ta:.06,tb:.54});
mus('fcu',3,'fore',{c:[AR(.965,-114,.031),FA(.09,-114,.0365),FA(.25,-112,.036),FA(.44,-104,.0305),FA(.64,-90,.0245),FA(.84,-74,.0205),FA(1.0,-60,.0195),HP(.008,-.019,.0115)],w:[.004,.0125,.0155,.0135,.0092,.0055,.0045,.0045],h:[.003,.0105,.0125,.011,.007,.0036,.0028,.002],ta:.05,tb:.3,tg:.12});
// hand
mus('then',3,'hand',{multi:[{c:[HP(.008,.012,.0145),HP(.030,.027,.0195),HP(.052,.039,.0265),HP(.066,.046,.031)],w:[.006,.0145,.012,.006],h:[.004,.0105,.0088,.004],tb:.12,i:['th0',.45]},{c:[HP(.012,.002,.0155),HP(.032,.014,.0185),HP(.052,.030,.0225),HP(.064,.040,.0265)],w:[.007,.0125,.0095,.005],h:[.003,.007,.006,.003],tb:.12,i:['th0',.3]},{c:[HP(.052,-.002,.0155),HP(.055,.016,.0175),HP(.06,.034,.0215)],w:[.014,.012,.005],h:[.003,.006,.003],i:['th0',.3]}]});
mus('hypo',3,'hand',{multi:[{c:[HP(.010,-.021,.0115),HP(.034,-.0295,.0125),HP(.060,-.0315,.0105),HP(.080,-.0305,.0065)],w:[.005,.0105,.0095,.005],h:[.004,.0095,.0085,.004],tb:.1},{c:[HP(.014,-.012,.0145),HP(.038,-.0195,.0155),HP(.066,-.024,.0125)],w:[.005,.0085,.005],h:[.003,.006,.003],tb:.1}]});
mus('fdi',1,'hand',{multi:[{c:[HP(.030,.031,-.001),HP(.052,.0365,-.002),HP(.074,.034,-.003),HP(.090,.031,-.003)],w:[.006,.0125,.0105,.004],h:[.004,.0095,.008,.003],tb:.14},...[[.0165,.0145],[0,0],[-.0165,-.0145]].map(([b,a])=>({c:[HP(.030,a,-.0085),HP(.055,b*.95,-.0095),HP(.082,b,-.0085)],w:[.003,.0048,.003],h:[.002,.0042,.002]}))]});
mus('hext',4,'hand',{ten:1,multi:[...[.0255,.0085,-.0085,-.0245].map((b,i)=>({c:[HP(-.012,b*.25,-.0165),HP(.018,b*.42,-.0148),HP(.052,b*.78,-.0135),HP(.082,b*.99,-.0135),HP(.104,b*1.05,-.0118)],w:[.0024,.0026,.0029,.0036,.003],h:[.0013,.0015,.0016,.0016,.0012],i:['d'+(i+2)+'0',.22]}))]});
mus('paln',5,'hand',{ten:1,f:[[HP(.006,.004,.0175),HP(.036,.012,.0185),HP(.066,.0215,.0165),HP(.088,.0275,.0125)],[HP(.006,.0014,.0178),HP(.036,.0045,.0188),HP(.066,.0078,.0168),HP(.088,.0095,.0128)],[HP(.006,-.0014,.0178),HP(.036,-.0045,.0188),HP(.066,-.0078,.0168),HP(.088,-.0095,.0128)],[HP(.006,-.004,.0175),HP(.036,-.012,.0182),HP(.066,-.0205,.0155),HP(.084,-.026,.0115)]],h:[.0012,.0018,.0018,.0009],bn:4,bg:.55,bf:-1});
// hips
mus('gmed',2,'leg',{f:[[[.136,1.000,.044],[.158,.955,.042],[.168,.91,.022],[.1605,.873,.004]],[[.150,1.018,.014],[.169,.965,.016],[.173,.912,.006],[.1625,.872,-.003]],[[.144,1.026,-.026],[.166,.970,-.020],[.173,.912,-.012],[.1625,.872,-.010]],[[.118,1.028,-.056],[.148,.975,-.056],[.166,.915,-.034],[.160,.874,-.018]]],h:[.004,.017,.017,.004],ta:.05,tb:.16,bn:7,bg:.08,o:['pelvis',.85]});
mus('gmax',4,'leg',{f:[[[.080,1.012,-.074],[.122,.975,-.072],[.158,.925,-.048],[.168,.868,-.024],TH(.17,102,.071)],[[.045,.995,-.088],[.098,.952,-.090],[.147,.898,-.068],[.166,.842,-.036],TH(.215,108,.067)],[[.020,.955,-.098],[.074,.915,-.103],[.128,.866,-.084],[.157,.814,-.050],TH(.26,116,.061)],[[.012,.905,-.094],[.060,.872,-.104],[.110,.832,-.092],[.144,.786,-.062],TH(.305,126,.054)],[[.013,.868,-.080],[.050,.836,-.094],[.092,.804,-.088],[.127,.765,-.066],TH(.35,138,.046)]],
  h:[.007,.034,.043,.026,.005],ta:[.08,.06,.05,.04,.03],tb:.12,bn:12,bg:.07,o:['pelvis',.62],p:1.5});
mus('tfl',5,'leg',{c:[[.133,.992,.050],[.153,.940,.057],[.166,.885,.048],TH(.08,72,.086)],w:[.007,.0165,.0195,.014],h:[.006,.0145,.0155,.006],ta:.06,tb:.12,o:['pelvis',.6]});
mus('itb',5,'leg',{ten:1,c:[TH(.02,86,.0895),TH(.22,94,.0905),TH(.45,96,.0875),TH(.70,88,.0755),TH(.90,76,.0585),LG(.045,58,.0435)],w:[.030,.022,.0175,.014,.012,.008],h:[.0016,.0016,.0016,.0018,.0022,.0018],sq:4,on:.0});
// thigh
mus('vi',1,'leg',{c:[TH(.10,28,.040),TH(.30,20,.042),TH(.55,12,.040),TH(.78,4,.040),TH(.92,0,.044)],w:[.018,.036,.040,.032,.016],h:[.010,.019,.019,.013,.004],tb:.14,i:['kneeH',.24]});
mus('addm',1,'leg',{f:[[[.030,.862,.020],TH(.10,-70,.050),TH(.20,-85,.030),TH(.30,-100,.016)],[[.036,.848,.000],TH(.17,-95,.058),TH(.32,-100,.042),TH(.45,-110,.018)],[[.046,.838,-.024],TH(.20,-122,.062),TH(.44,-120,.048),TH(.62,-118,.022)],[[.056,.834,-.044],TH(.22,-140,.058),TH(.55,-128,.048),TH(.93,-98,.038)]],h:[.008,.021,.018,.004],ta:.05,tb:[.08,.08,.1,.34],bn:7,o:['pelvis',.4]});
mus('ilps',2,'leg',{c:[[.098,.985,.030],[.092,.945,.050],[.084,.905,.058],TH(.05,-14,.046),TH(.14,-40,.026)],w:[.022,.021,.0175,.014,.008],h:[.008,.013,.0145,.012,.005],tb:.14,o:['pelvis',.6]});
mus('pect',2,'leg',{c:[[.036,.898,.058],[.062,.872,.060],TH(.13,-22,.036)],w:[.012,.0175,.010],h:[.006,.0135,.006],o:['pelvis',.5]});
mus('addl',3,'leg',{c:[[.018,.884,.056],TH(.06,-58,.070),TH(.20,-60,.066),TH(.34,-64,.046),TH(.46,-72,.022)],w:[.005,.015,.0235,.0235,.013],h:[.005,.0145,.0185,.0145,.005],ta:.1,o:['pelvis',.35]});
mus('grac',3,'leg',{c:[[.010,.872,.036],TH(.12,-88,.0815),TH(.32,-96,.0795),TH(.54,-106,.0685),TH(.76,-116,.0565),TH(.95,-120,.0495),LG(.06,-86,.040),LG(.125,-52,.0325)],w:[.009,.0165,.0165,.0135,.0095,.0055,.0045,.006],h:[.006,.0105,.0115,.0095,.007,.004,.003,.002],ta:.05,tb:.27,o:['pelvis',.25],bow:.7});
mus('vl',2,'leg',{c:[TH(.02,100,.064),TH(.15,88,.064),TH(.32,78,.0635),TH(.50,70,.0605),TH(.66,60,.0555),TH(.80,47,.0495),TH(.92,32,.0475),TH(.985,20,.0505)],w:[.016,.036,.0475,.0485,.042,.031,.019,.010],h:[.008,.0215,.028,.0285,.0245,.018,.0095,.003],ta:.05,tb:.07,tg:.09,sq:2.3,i:['kneeH',.24]});
mus('vm',2,'leg',{c:[TH(.22,-28,.044),TH(.42,-42,.050),TH(.58,-48,.0535),TH(.72,-50,.054),TH(.84,-45,.0525),TH(.94,-32,.0495),TH(.985,-20,.0505)],w:[.012,.024,.0315,.036,.0345,.024,.010],h:[.007,.0185,.0245,.0275,.0265,.0165,.004],ta:.05,tb:.08,i:['kneeH',.24]});
mus('rf',4,'leg',{c:[[.108,.952,.050],[.110,.905,.066],TH(.08,14,.071),TH(.24,11,.0755),TH(.42,8,.0745),TH(.58,5,.0675),TH(.74,2,.0575),TH(.88,0,.051),TH(.97,0,.0525)],w:[.006,.0125,.0225,.0325,.034,.0295,.0205,.0165,.0165],h:[.005,.011,.0185,.0235,.0245,.0195,.0095,.0042,.0028],ta:.07,tb:.20,tg:.09,ga:.05,o:['pelvis',.2],i:['kneeH',.24]});
mus('qten',5,'leg',{ten:1,c:[TH(.86,0,.0535),TH(.925,0,.0545),[.105,.516,.0625]],w:[.012,.019,.0195],h:[.0016,.0028,.0022],sq:3,i:['kneeH',.4]});
mus('sart',5,'leg',{c:[[.127,.978,.062],[.123,.925,.076],TH(.08,24,.0905),TH(.22,-8,.0925),TH(.37,-38,.0865),TH(.54,-68,.0785),TH(.72,-92,.0665),TH(.88,-108,.057),TH(1.0,-108,.050),LG(.075,-74,.0405),LG(.125,-42,.0335)],w:[.006,.013,.0165,.0185,.0185,.0185,.0175,.0145,.011,.0085,.0075],h:[.005,.0085,.0095,.0095,.0095,.0095,.009,.007,.005,.003,.002],ta:.04,tb:.1,sq:2.5,o:['pelvis',.16]});
mus('bf',3,'leg',{c:[[.066,.838,-.056],TH(.16,176,.062),TH(.32,166,.0655),TH(.50,158,.0635),TH(.68,150,.057),TH(.84,140,.0505),TH(.97,126,.0455),LG(.035,108,.0425)],w:[.007,.0195,.0265,.028,.0245,.0175,.0095,.006],h:[.006,.0185,.025,.0255,.0215,.0145,.0075,.004],ta:.08,tb:.17,tg:.1,o:['pelvis',.18],bow:.7});
mus('sm',2,'leg',{c:[[.062,.836,-.056],TH(.18,205,.054),TH(.38,212,.0565),TH(.58,217,.0565),TH(.76,220,.0525),TH(.92,222,.0465),LG(.035,-128,.038)],w:[.006,.018,.0285,.0325,.030,.019,.009],h:[.004,.0115,.0175,.0205,.0195,.0115,.004],ta:.22,tb:.13,o:['pelvis',.18],bow:.7});
mus('st',3,'leg',{c:[[.063,.838,-.060],TH(.16,195,.066),TH(.34,196,.0705),TH(.52,199,.069),TH(.68,205,.0635),TH(.84,215,.0575),TH(.97,226,.0525),LG(.055,-104,.043),LG(.125,-60,.0325)],w:[.007,.0175,.022,.0215,.0155,.0075,.0045,.0045,.006],h:[.005,.0165,.0205,.020,.0145,.007,.0042,.0032,.002],ta:.07,tb:.38,o:['pelvis',.18],bow:.7});
mus('patt',5,'leg',{ten:1,c:[[.1055,.482,.0585],[.1065,.458,.052],[.107,.436,.0455]],w:[.0125,.0115,.0085],h:[.0018,.0028,.0016],sq:2.4,o:['kneeH',.5],i:['knee',.5]});
// lower leg
mus('sol',1,'leg',{c:[LG(.06,172,.028),LG(.18,178,.034),LG(.34,180,.038),LG(.50,180,.037),LG(.64,180,.034),LG(.78,180,.033)],w:[.016,.038,.0475,.0425,.028,.013],h:[.008,.018,.0205,.018,.0125,.005],tb:.16,tg:.3,sl:1});
mus('fdl',1,'leg',{c:[LG(.26,-112,.021),LG(.44,-114,.025),LG(.62,-118,.0265),LG(.80,-122,.0285),LG(.965,-118,.0335),[.095,.050,.006],[.102,.030,.045]],w:[.006,.0125,.0125,.009,.005,.0045,.004],h:[.004,.0095,.0095,.0065,.0034,.003,.0025],tb:.42});
mus('plant',2,'leg',{c:[TH(.955,152,.034),LG(.04,164,.037),LG(.14,190,.0395),LG(.45,-148,.044),LG(.80,-168,.043)],w:[.005,.0088,.004,.0022,.002],h:[.004,.0068,.0025,.001,.001],tb:.78,sl:1});
mus('ta',3,'leg',{c:[LG(.045,34,.0355),LG(.14,31,.0385),LG(.27,28,.0385),LG(.42,23,.0345),LG(.58,16,.0285),LG(.75,6,.0255),LG(.93,-6,.0285),[.103,.066,.032],[.094,.042,.055]],w:[.007,.0155,.0195,.0165,.0105,.0058,.0052,.0055,.005],h:[.005,.0135,.0175,.0155,.0095,.004,.0034,.003,.0025],ta:.03,tb:.42,tg:.1});
mus('edl',2,'leg',{c:[LG(.05,58,.036),LG(.18,57,.0395),LG(.36,54,.0375),LG(.56,46,.031),LG(.76,30,.0275),LG(.95,14,.029),[.121,.068,.036]],w:[.006,.0105,.0115,.0105,.0068,.0052,.0068],h:[.004,.0095,.0105,.009,.0052,.0032,.0026],tb:.36});
mus('ehl',2,'leg',{c:[LG(.36,38,.028),LG(.55,32,.029),LG(.74,18,.0265),LG(.94,4,.028),[.109,.071,.036],[.101,.050,.082]],w:[.004,.0075,.0068,.0042,.004,.0036],h:[.003,.0065,.0055,.003,.0026,.002],tb:.5});
mus('pl',3,'leg',{c:[LG(.035,96,.0405),LG(.15,93,.0435),LG(.32,94,.0415),LG(.50,100,.0355),LG(.70,112,.0305),LG(.93,138,.0325),[.147,.050,-.018],[.151,.030,.020]],w:[.006,.0115,.0125,.0105,.0052,.0038,.0036,.0034],h:[.005,.0115,.012,.0095,.0042,.0026,.0024,.002],ta:.03,tb:.5,tg:.08});
mus('fbr',2,'leg',{c:[LG(.44,104,.0285),LG(.60,110,.0305),LG(.76,120,.0295),LG(.92,132,.0295),[.1445,.056,-.016],[.153,.036,.030]],w:[.005,.0105,.010,.006,.0038,.0036],h:[.004,.0085,.008,.0046,.0024,.002],tb:.34});
mus('gasm',4,'leg',{c:[TH(.955,-146,.037),LG(.03,-146,.0445),LG(.12,-148,.0525),LG(.22,-150,.0575),LG(.32,-154,.0565),LG(.42,-160,.0505),LG(.50,-168,.0455)],w:[.009,.0185,.0265,.0315,.031,.0215,.009],h:[.007,.0165,.0235,.0275,.0245,.0125,.003],ta:.04,tb:.10,tg:-.12,p:1.2,sl:1});
mus('gasl',4,'leg',{c:[TH(.955,146,.037),LG(.03,147,.0435),LG(.12,149,.0505),LG(.21,151,.0545),LG(.30,155,.0535),LG(.39,161,.0485),LG(.46,169,.0450)],w:[.009,.0175,.0245,.0285,.0275,.0185,.008],h:[.006,.0145,.0205,.0235,.0205,.0105,.003],ta:.04,tb:.10,tg:-.12,p:1.2,sl:1});
mus('achi',3,'leg',{ten:1,c:[LG(.40,180,.0515),LG(.52,180,.0505),LG(.66,180,.0475),LG(.80,180,.0435),LG(.93,180,.0425),[.1175,.055,-.0655],[.1175,.030,-.0705]],w:[.024,.022,.0145,.0088,.0074,.0095,.0115],h:[.0018,.0026,.0042,.0052,.0052,.004,.002],sq:2.3,sl:-1});
// foot
mus('edb',2,'foot',{c:[[.143,.0605,.012],[.140,.0645,.038],[.134,.0535,.078],[.130,.0405,.108]],w:[.006,.0125,.0105,.005],h:[.003,.0075,.006,.002],tb:.25,bn:3,bg:.2});
mus('abh',2,'foot',{c:[[.104,.024,-.042],[.0905,.027,-.005],[.0865,.026,.045],[.0835,.024,.10],[.083,.021,.140]],w:[.007,.0125,.0125,.0085,.0045],h:[.004,.0075,.0085,.0055,.002],tb:.3});
mus('adm',2,'foot',{c:[[.136,.020,-.044],[.1505,.022,-.005],[.1605,.020,.045],[.1675,.0165,.095]],w:[.006,.0105,.0095,.0045],h:[.004,.0075,.0065,.002],tb:.22});
mus('fext',4,'foot',{ten:1,multi:[...[[.120,.029,.139,.123,.022,.166],[.134,.028,.133,.138,.021,.158],[.147,.0255,.126,.152,.0195,.148],[.1595,.023,.115,.164,.0185,.134]].map(([x,y,z,x2,y2,z2],i)=>({c:[[.119+i*.0022,.071,.034],[mix(.12+i*.004,x,.45),.0595-i*.002,.072],[x,y+.0075,z-.012],[x2,y2+.0035,z2]],w:[.002,.0022,.0024,.002],h:[.0012,.0014,.0014,.001],i:['toes',.12]})),{c:[[.108,.0705,.040],[.103,.055,.080],[.0995,.041,.132],[.0995,.0335,.170]],w:[.003,.003,.0032,.0028],h:[.0016,.0018,.0018,.0012],i:['toes',.14]}]});
