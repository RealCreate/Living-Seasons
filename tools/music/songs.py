import sys, os; from band import *
OUT=os.environ.get('OUT','/tmp/music')+'/'
def chords(rows,start,vel,bar=4,leg=1.02):
    out=[]; t=start
    for r in rows:
        for w in r.split(','):
            p,l=(w.strip().split(':')+[str(bar)])[:2]; out+=[(t,float(l)*leg,pit(x),vel) for x in p.split('+')]; t+=float(l)
    return out
def arp(rows,start,vel,step=.5,bar=4,ring=2.0,shape=None):
    out=[]; t=start
    for r in rows:
        ns=[pit(x) for x in r.split('+')]; k=int(bar/step); sh=shape or (list(range(len(ns)))+list(range(len(ns)-2,0,-1)))
        for i in range(k):
            j=sh[i%len(sh)]
            if j is not None: out.append((t+i*step,ring,ns[j%len(ns)]+12*(j//len(ns)),vel+(7 if i==0 else 0)-(4 if i%2 else 0)))
        t+=bar
    return out
# ---- THE THEME: a breath in (the climb) and a breath out (the way down)
A="D4:1 A4:2 B4:1 | A4:1.5 F#4:.5 E4:2 | D4:1 B4:2 C#5:1 | A4:4 | D4:1 A4:2 D5:1 | C#5:1.5 B4:.5 A4:1 F#4:1 | G4:1 F#4:1 E4:2 | D4:4"
B="F#5:2 E5:1 D5:1 | E5:1.5 C#5:.5 A4:2 | D5:2 C#5:1 B4:1 | A4:3 F#4:1 | G4:1 A4:1 B4:1 D5:1 | E5:3 D5:1 | C5:2 E5:2 | D5:2 C#5:2"
cA=['D3+A3+D4+F#4','C#3+A3+C#4+E4','B2+F#3+B3+D4','G2+D3+B3+D4','F#2+D3+A3+D4','G2+D3+B3+D4','E3+G3+B3+D4:2,A2+E3+A3+C#4:2','D3+A3+D4+F#4']
cB=['B2+F#3+B3+D4','F#2+C#3+A3+C#4','G2+D3+B3+D4','F#2+D3+A3+D4','E2+B2+G3+B3','A2+E3+A3+C#4','C3+G3+C4+E4','A2+E3+A3+D4:2,A2+E3+A3+C#4:2']
aA=['D3+A3+D4+F#4+A4','C#3+A3+C#4+E4+A4','B2+F#3+B3+D4+F#4','G2+D3+A3+B3+D4','F#2+D3+A3+D4+F#4','G2+D3+B3+D4+F#4','E3+G3+B3+D4+G4','D3+A3+D4+E4+A4']
aB=['B2+F#3+B3+D4+F#4','F#2+C#3+A3+C#4+E4','G2+D3+B3+D4+G4','F#2+D3+A3+D4+F#4','E2+B2+G3+B3+E4','A2+E3+A3+C#4+E4','C3+G3+C4+E4+G4','A2+E3+A3+D4+E4']
low=lambda rows:[r.split('+')[0] if ':' not in r else ','.join(x.split('+')[0]+':'+x.split(':')[1] for x in r.split(',')) for r in rows]
def theme():
    s=Song(76); i,a1,a2,b,a3,o=0,16,48,80,112,144
    s.add('slow',chords(['D2+A2+D3','D2+A2+E3','D2+A2+F#3','D2+A2+E3'],i,55)+chords(cA,a1,46)+chords(cA,a2,58)+chords(cB,b,70)+chords(cA,a3,82)+chords(['G2+D3+B3+D4','E3+G3+B3+D4','D2+A2+D3+F#3','D2+A2+D3+E3'],o,50),0.4,-.15,.4,swell=[(0,.25),(12,.7),(16,.55),(46,.65),(48,.75),(80,.8),(110,1),(143,1),(146,.7),(158,.45)])
    s.add('piano',seq("r:3 A4:1 | r:3 E5:1 | r:3 F#5:1 | E5:4",i,42)+seq(A,a1,62)+arp(aA,a1,38,1,shape=[0,1,2,1],ring=2.5)+seq("A4:1 D5:2 B4:1 | A4:4 | D4:1 A4:2 E4:1 | D4+A4+E5:6",o,50)+seq("r:16 D2+A2:6",o,40)[0:2],1.9,.05,.4,lp=5200)
    s.add('harp',arp(aA,a2,50,.5,ring=2)+arp(aB,b,56,.5,ring=2)+arp(aA,a3,62,.5,ring=2),.65,.3,.4)
    s.add('horn',seq(A,a2,66,leg=1.03)+seq(A,a3,86,leg=1.03),.62,-.25,.5,swell=[(48,.8),(80,.9),(112,1),(144,.9)],loose=.018)
    s.add('strings',seq(B,b,74,leg=1.04)+seq(A,a3,88,tr=12,leg=1.04)+seq(A,a3,74,leg=1.04),.6,-.1,.45,swell=[(80,.6),(92,.8),(108,1),(143,1),(144,.8)])
    s.add('flute',seq("r:4 | r:2 C#5:1 E5:1 | F#5:4 | r:1 D5:1 E5:1 F#5:1 | A5:4 | r:4 | B4:1 D5:1 C#5:2 | D5:4",a2,50),0.59,.2,.5)
    s.add('aah',chords([r.replace('C#3+','').replace('B2+','').replace('G2+','').replace('F#2+','') for r in cB],b,58)+chords(cA,a3,78),0.44,0,.55,swell=[(80,.35),(110,.9),(143,1),(144,.6)])
    s.add('ooh',chords(['A3+D4','A3+E4','A3+F#4','A3+E4'],i,48),1.2,0,.6,swell=[(0,.2),(8,.8),(16,.4)])
    s.add('bass',chords(low(cB),b,66)+chords(low(cA),a3,80)+chords(['G2','E2','D2:8'],o,55),.7,.1,.25,swell=[(80,.7),(112,1),(144,.8),(158,.4)])
    s.add('cello',seq("D3:4 | C#3:4 | B2:4 | G2:4 | F#2:4 | G2:4 | E2:2 A2:2 | D3:4",a1,50,leg=1.02)+seq("F#3:4|E3:4|D3:2 F#3:2|B3:4|A3:4|B3:4|G3:2 E3:2|F#3:4",a2,58,leg=1.02),.6,.2,.35)
    d=lambda t,v,p='D2':(t,2,pit(p),v)
    s.add('timp',[d(b+k*4,45+k*3,q) for k,q in enumerate(['B2','F#2','G2','F#2','E2','A2'])]+[(b+24+k*.25,.4,pit('C3') if k<16 else pit('A2'),30+k*1.6) for k in range(32)]+[d(a3+k*4,84,q) for k,q in enumerate(['D3','A2','B2','G2','F#2','G2','E2','D2'])],.7,.05,.45)
    s.add('taiko',[(a3+k*4+e,2,pit('C3'),v) for k in range(8) for e,v in ((0,82),(2.5,52),(3,62))]+[(b+16+k*4,2,pit('C3'),50+k*6) for k in range(4)],.5,0,.5,lp=1800)
    s.add('celesta',seq("r:4|r:2 A5:1 E6:1|r:4|r:2 F#6:1 A6:1",o,40),1.2,.3,.6)
    save(s.render(7,3.0),OUT+'theme.ogg',-17)
def village():
    s=Song(92,2); A="D5:2 B4:1|C5:1 B4:1 A4:1|B4:2 G4:1|A4:3|B4:1 C5:1 D5:1|E5:2 D5:1|B4:1 A4:1 B4:1|G4:3"; B="E5:2 F#5:1|G5:2 D5:1|E5:1 D5:1 B4:1|A4:3|C5:1 B4:1 A4:1|B4:2 D5:1|A4:1 B4:1 A4:1|G4:3"
    gA=['G2+D3+G3+B3','C3+G3+C4+E4','E2+B2+G3+B3','D3+A3+D4+F#4','B2+G3+B3+D4','C3+G3+C4+E4','D3+A3+C4+F#4','G2+D3+G3+B3']; gB=['C3+G3+C4+E4','B2+G3+B3+D4','E2+B2+G3+B3','D3+A3+D4+F#4','A2+E3+A3+C4','G2+D3+G3+B3','D3+A3+C4+F#4','G2+D3+G3+B3']
    w=[0,None,2,3,1,2]
    s.add('guitar',arp(['G2+D3+G3+B3','C3+G3+C4+E4']*2,0,56,.5,3,1.6,w)+arp(gA+gA+gB+gA,12,56,.5,3,1.6,w)+arp(['C3+G3+C4+E4','D3+A3+C4+F#4','C3+G3+B3+E4'],108,48,.5,3,1.6,w)+chords(['G2+D3+G3+B3+D4:5'],117,46),0.59,-.2,.3)
    s.add('recorder',seq(A,12,58,leg=.97)+seq(A,84,60,leg=.97),0.84,.15,.45,lp=5000)
    s.add('piano',seq(A,36,50)+seq("r:3|r:2 G4:1|r:3|r:1 D5:1 F#5:1|r:3|r:2 G4:1|r:3|r:1 D4:1 G4:1",36,38)+seq("r:3|r:1 G5:1 B5:1|r:3|r:1 A5:1 F#5:1|r:3|r:1 D5:1 G5:1|r:3|r:3",84,36)+seq("r:3|r:3|D5:1 B4:1 A4:1|G4+B4+D5:5",108,44),1.76,.1,.4,lp=4500)
    s.add('flute',seq(B,60,58,leg=1),0.59,.1,.45)
    s.add('cello',chords(low(gA+gB+gA),36,52,3)+chords(['C3','D3','C3','G2:5'],108,44,3),0.59,.25,.35,swell=[(36,.5),(60,.8),(84,.9),(118,.5)])
    s.add('violin',seq("B4:3|G4:3|G4:3|F#4:3|G4:3|G4:3|F#4:3|D4:3",84,46,leg=1.02),0.9,-.3,.5,swell=[(84,.5),(96,.8),(108,.5)])
    s.add('slow',chords(gA,12,40,3)+chords(gB,60,46,3)+chords(gA,84,46,3),0.17,0,.5,lp=3000)
    save(s.render(5,2.0),OUT+'village_1.ogg',-19)
def forest():
    s=Song(66,3); L=['F2+C3+A3','F2+C3+E3','Bb2+F3+A3','Bb2+F3+C4','D2+A2+F3','D2+A2+C4','C3+G3+D4','C3+G3+E3','F2+C3+E3','A2+E3+G3','Bb2+F3+A3','D3+A3+C4','G2+D3+Bb3','G2+D3+F3','C3+G3+F3','C3+G3+E3','F2+C3+A3']
    m="r:1 E5:1 C5:2|r:2 A4:1 C5:1|D5:4|r:4|r:1 D5:1 A4:2|r:2 F4:1 A4:1|G4:4|r:4|r:1 E5:1 C5:1 F5:1|E5:2 C5:2|r:1 D5:1 A4:1 C5:1|A4:4|r:1 Bb4:1 D5:1 F5:1|G5:2 D5:2|C5:3 D5:1|E5:2 G4:2|A4+C5+G5:6"
    roll=[(k*4+j*.5,3.6-j*.5,pit(p),40-j*2) for k,r in enumerate(L) for j,p in enumerate(r.split('+'))]
    s.add('piano',seq(m,0,50,leg=1.6)+roll,1,0,.5,lp=3800,loose=.025)
    s.add('warm',chords([r for r in L],0,46),0.22,0,.6,lp=1500,swell=[(0,0),(16,.7),(40,1),(60,.8),(70,.3)])
    s.add('clar',seq("C4:3 D4:1|E4:4|D4:2 C4:2|A3:4",12+16,46,leg=1.02)+seq("D4:4|F4:3 G4:1|F4:2 D4:2|E4:4|C4:4",48,46,leg=1.02),1.0,-.25,.55,swell=[(28,.4),(36,.8),(44,.4),(48,.4),(58,.85),(68,.3)])
    s.add('harp',seq("r:3 C5:.5 F5:.5|A5:4|r:4|r:4|r:3 D5:.5 F5:.5|A5:4",12,34,leg=2)+seq("r:3 A5:.5 C6:.5|F6:4",40,32,leg=2),1.5,.35,.6)
    save(s.render(6,3.0),OUT+'forest_1.ogg',-20)
def snow():
    s=Song(56,4); C=['E3+B3+F#4','C3+G3+B3+F#4','G2+D3+B3+F#4','D3+A3+E4','E3+B3+G4','C3+G3+D4+E4','A2+E3+G3+C4','B2+F#3+A3+E4','C3+G3+B3+D4','D3+A3+F#4','E3+B3+G4','E3+B3+F#4']
    s.add('halo',chords(C,0,40),.2,0,.7,lp=2600,swell=[(0,.1),(8,.8),(40,.9),(50,.3)])
    s.add('ooh',chords(['E4+B4','D4+B4','D4+F#4','D4+A4','E4+G4','E4+G4','C4+E4','B3+E4','D4+G4','D4+F#4','E4+G4','E4+B4'],0,44),.3,0,.7,lp=3000,swell=[(0,0),(14,.2),(20,.9),(28,.5),(36,1),(48,.2)])
    s.add('celesta',seq("r:1 B5:1 F#6:2|r:2 G6:1 E6:1|D6:3 r:1|r:2 E6:1 A5:1|B5:4|r:1 E6:1 G6:1 F#6:1|E6:4|r:4|r:1 D6:1 G6:1 B6:1|A6:2 F#6:2|r:1 G6:1 F#6:1 B5:1|E6:4",0,44,leg=1.5),.6,.2,.6)
    s.add('piano',seq("E3:4|C3:4|G2:4|D3:4|E3:1 B3:3|C3:1 G3:3|A2:1 E3:3|B2:1 F#3:3|C3:1 G3:3|D3:1 A3:3|E3:1 B3:3|E2+B2:6",0,36,leg=1.1)+seq("r:4|r:4|r:3 F#4:1|A4:4|r:3 B4:1|D5:3 B4:1|C5:2 B4:2|A4:1 F#4:3|r:2 B4:1 D5:1|F#5:2 E5:2|B4:4|F#4+B4:6",0,44,leg=1.4),.95,-.1,.6,lp=3500,loose=.025)
    s.add('slow',chords(C[4:],16,40),.3,-.1,.6,lp=2400,swell=[(16,.1),(30,.8),(42,.7),(50,.2)])
    save(s.render(7,4.0),OUT+'snow_1.ogg',-20)
def desert():
    s=Song(72,5); dr=lambda t:[(t,1,41,46),(t+1.5,1,45,28),(t+2,1,45,36),(t+3.5,1,45,24)]
    s.add('slow',chords(['E2+B2+E3']*20,0,44),.4,0,.5,lp=1600,swell=[(0,.2),(12,.7),(40,.6),(64,.9),(80,.2)])
    s.add('guitar',arp(['E2+B2+E3+G3']*4+['E2+B2+E3+G3','F2+C3+E3+A3','D2+A2+D3+F3','E2+B2+E3+G3']*3+['E2+B2+E3+G3']*3,0,48,.5,4,2,[0,None,1,2,None,3,2,None])+chords(['E2+B2+E3+B3:4'],76,46),0.54,-.2,.35)
    s.add('dulcimer',seq("r:2 B4:.5 C5:.5 B4:1|A4:4|r:2 G4:.5 A4:.5 G4:.5 F4:.5|E4:4",32,42,leg=1.6)+seq("r:2 B4:.5 C5:.5 D5:1|C5:4|A4:1 G4:.5 F4:.5 G4:2|E4:4",64-16+0,38,leg=1.6),1.4,.3,.55)
    m="E5:3 D5:.5 C5:.5|C5:4|r:1 C5:1 D5:1 E5:1|C5:1.5 B4:.5 A4:2|A4:1 B4:.5 A4:.5 G4:1 F4:1|E4:4"
    s.add('pan',seq("B4:3 C5:.5 D5:.5|E5:4|r:2 D5:1 C5:1|B4:4",12,50,leg=1.02)+seq(m,40+8,52,leg=1.02),0.95,.1,.6,swell=[(12,.6),(20,.9),(30,.5),(48,.6),(60,1),(72,.4)])
    s.add('drums',[x for k in range(5,18) for x in dr(k*4)],0.88,.05,.4,lp=2500)
    s.add('cello',seq("E3:4|F3:4|D3:4|E3:4",48,48,leg=1.02),.4,.2,.4,swell=[(48,.4),(58,.9),(64,.4)])
    save(s.render(6,2.8),OUT+'desert_1.ogg',-20)
def jungle():
    s=Song(84,6); C=['A2+E3+A3+C#4+F#4','D3+A3+C#4+F#4','B2+F#3+A3+D4+E4','E3+B3+D4+G#4']
    s.add('kalimba',arp(C*5,0,50,.5,4,1.5,[0,2,3,None,4,2,None,3])[:-6],0.68,-.25,.4)
    s.add('marimba',arp(C*4,16,42,.5,4,1,[None,1,None,3,1,None,2,None]),.55,.3,.35)
    s.add('flute',seq("r:1 C#5:1 E5:1 F#5:1|A5:3 F#5:1|E5:1.5 D5:.5 B4:2|r:4|r:1 C#5:1 E5:1 A5:1|G#5:1 F#5:1 D5:2|E5:3 F#5:1|B4:4",32,50,leg=1.0),0.77,.1,.55,swell=[(32,.7),(48,1),(62,.6)])
    s.add('piano',seq("r:4|r:2 A4:1 C#5:1|D5:4|r:2 B4:1 G#4:1|r:4|r:2 F#5:1 E5:1|D5:2 B4:2|E5:4",0,44,leg=1.6)+seq("C#5:1 E5:1 A4:2|F#5:2 C#5:2|D5:1 B4:3|r:4|A4+E5:5",64,44,leg=1.6),1.17,.05,.5,lp=4000)
    s.add('warm',chords(C*5,0,44),.25,0,.5,lp=1600,swell=[(0,.1),(16,.7),(60,1),(80,.2)])
    s.add('drums',[(k*4+e,1,p,v) for k in range(8,16) for e,p,v in ((0,64,34),(1.5,63,24),(2.5,64,28),(3,63,22))],0.68,-.1,.4,lp=3000)
    save(s.render(5,2.2),OUT+'jungle_1.ogg',-20)
MOODS=dict( # chords, choir, fragment of the theme, top shimmer
 wonder=(['D3+A3+E4','G3+B3+D4','B2+F#3+A3+D4','G3+D4+A4','D3+A3+F#4','E3+B3+G4','G3+D4+F#4','A3+D4+E4'],['F#4+A4','D4+G4','D4+F#4','D4+A4','D4+F#4','E4+G4','D4+F#4','D4+E4'],"D4:1 A4:2 B4:1|A4:4","halo"),
 sorrow=(['D3+A3+F4','Bb2+F3+D4','G3+Bb3+D4','A3+C4+E4','D3+A3+F4','G3+Bb3+D4','Bb2+F3+D4','A3+C#4+E4'],['D4+F4','D4+F4','D4+G4','C4+E4','D4+A4','D4+Bb4','D4+F4','C#4+E4'],"D4:1 A4:2 Bb4:1|A4:4",None),
 threat=(['D3+A3+D4','D3+A3+Eb4','D3+Bb3+D4','C3+G3+Eb4','D3+A3+D4','Bb2+F3+D4','Eb3+Bb3+Eb4','D3+A3+D4'],['D4+A4','Eb4+A4','D4+Bb4','Eb4+G4','D4+F4','D4+F4','Eb4+G4','D4+A4'],"D3:1 A3:2 Bb3:1|A3:4","trem"),
 dragon=(['D3+A3+D4','C3+G3+E4','Bb2+F3+D4','G3+Bb3+D4','D3+A3+F4','C3+G3+E4','Bb2+F3+D4','D3+A3+D4+F#4'],['A3+D4+F4','G3+C4+E4','F3+Bb3+D4','G3+Bb3+D4','A3+D4+F4','G4+C4+E4','F4+Bb3+D4','F#4+A4+D4'],"D3:1 A3:2 D4:1|C4:4","horn"))
def bed(mood,loop=True):
    """The narrator's music: slow strings and a far choir, no piano, no plucked strings, no drums. 8 bars at 48 bpm = 40 s.
    Played three times round and the middle one cut out, so its end runs into its start without a seam."""
    C,V,F,X=MOODS[mood]; s=Song(48,9); s.b=1.25; r=3; H=32
    wave=[(k*4+o,l) for k in range(8*r) for o,l in ((0,.74),(2,.95))]
    s.add('slow',chords(C*r,0,58),.75,-.1,.6,lp=1900,hp=130,swell=wave,loose=0)
    s.add('viola' if mood!='dragon' else 'horn',[x for q in range(r) for x in seq(F,q*H,52,leg=1.02)],1.2,-.25,.9,lp=1500,hp=150,loose=0)
    s.add('aah' if mood in('dragon','threat') else 'ooh',chords(V*r,0,60),.7 if mood=='dragon' else .5,.1,.85,lp=2200,hp=180,swell=[(b,l*(1 if mood=='dragon' else .8)) for b,l in wave],loose=0)
    if X=='halo': s.add('halo',chords([v for v in V]*r,0,40),.14,0,.8,lp=3500,hp=300,loose=0)
    if X=='trem': s.add('trem',chords(['D4','Eb4','D4','Eb4','D4','F4','Eb4','D4']*r,0,46),.32,.3,.7,lp=2600,hp=200,swell=wave,loose=0)
    if X=='horn': s.add('brass',chords([c.split('+')[0]+'+'+c.split('+')[1] for c in C]*r,0,40),.3,0,.8,lp=700,hp=100,swell=wave,loose=0)
    y=s.render(4,4.5); n=int(40*SR); x=int(1.5*SR)
    if not loop: return y[n:3*n]
    o=y[n:2*n].copy(); q=np.linspace(0,np.pi/2,x)[:,None]; o[-x:]=o[-x:]*np.cos(q)+y[n-x:n]*np.sin(q); return o
def fade(y,a,b): t=np.arange(len(y))/SR; T=len(y)/SR; return y*np.minimum(np.clip(t/a,0,1),np.clip((T-t)/b,0,1))[:,None]**1.3
def rms(y): return np.sqrt((y**2).mean())
def story():
    for m in MOODS: save(bed(m),OUT+'story_'+m+'.ogg',-22)
def victory():
    """After a battle that was won: the theme's climb, once, in full light."""
    s=Song(88,9); C=['D3+A3+D4+F#4','G2+D3+B3+D4','A2+E3+A3+C#4','D3+A3+D4+F#4','D3+A3+D4+F#4:6']; M="D4:1 A4:2 B4:1|D5:3 B4:1|C#5:1 E5:3|D5:2 A4:2|D5:6"
    s.add('horn',seq(M,0,96),1,-.2,.5,role='lead'); s.add('trumpet',seq(M,0,88),.8,.1,.5,role='two'); s.add('strings',seq(M,0,92,12),1,0,.5,role='ost')
    s.add('aah',chords(C,0,86),1,0,.6,role='choir'); s.add('slow',chords(C,0,80),1,0,.5,role='pad'); s.add('bass',chords(low(C),0,84),1,.05,.3,role='low')
    s.add('timp',[(k*4,2,pit(q),100) for k,q in enumerate(['D2','G2','A2','D2','D2'])]+[(12+k*.25,.3,pit('A2'),44+k*4) for k in range(16)],1,0,.4,role='hit'); s.add('drums',[(16,5,49,100),(0,4,49,80)],1,0,.4,bank=1,role='hit')
    s.add('harp',arp(['D3+A3+D4+F#4+A4']*2,16,60,.25,4,2)[:20],1,.3,.5,role='two'); save(s.render(5,3),OUT+'victory.ogg',-17)
if __name__=='__main__':
    for f in (sys.argv[1:] or ['theme','village','forest','snow','desert','jungle','story','victory']): globals()[f]()
