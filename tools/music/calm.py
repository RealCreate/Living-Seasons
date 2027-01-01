"""The quiet songs: biomes, villages and caves. Each is a list of sections: chords, then who plays what over them."""
from band import *
FEEL={ # patterns over the notes low, chord 1, 2, 3 ... ; None is a rest
 'roll':(.5,[0,2,3,4]),'wave':(.5,[0,2,3,4,3,2]),'rock':(1,[0,3,2,3]),'drip':(.5,[None,4,None,2,None,None,3,None]),'waltz':(1,[0,3,3]),'walk':(.5,[0,None,2,3,1,2]),
 'skip':(.5,[0,2,None,3,None,2]),'pluck':(.5,[0,None,2,3,None,4,3,None]),'sway':(.5,[0,2,3,2,4,3]),'fast':(.25,[0,2,3,4,3,2,3,4]),'bell':(2,[4,3]),'gnaw':(.5,[0,1,0,2,0,1,3,0])}
def song(name,bpm,bar,secs,seed=1,tail=6,hall=2.8):
    """secs: [(chords, bars each lasts, [(kind, instrument, what, loudness)])]"""
    s=Song(bpm,seed); parts={}; t=0
    def put(k,i,notes,**o): parts.setdefault((k,i),[[],o])[0].extend(notes)
    for chs,each,who in secs:
        C=[]; prev=None
        for c in chs.split(): b,prev=chord(c,prev); C.append((b,prev))
        L=bar*each; T=len(C)*L
        for w in who:
            kind,inst,what=w[:3]; v=w[3] if len(w)>3 else 48
            if kind in('mel','two'):
                e=end(what); assert abs(e-T)<.01 or abs(e*2-T)<.01,(name,inst,'has',e,'of',T)
                put(kind,inst,seq(what,t,v,leg=1.5 if inst in('piano','celesta','harp','kalimba','vibes','musicbox','dulcimer','koto','glock') else 1.0))
            elif kind=='pad':
                put(kind,inst,[(t+i*L,L*1.02,k,v) for i,(b,u) in enumerate(C) for k in ([b+48] if what=='low' else [b+36,b+43]*0+u+([b+48] if what=='full' else []) if what!='high' else [x+12 for x in u])])
            elif kind=='bass': put(kind,inst,[(t+i*L,L*1.01,b+36+(12 if b<4 and inst!='bass' else 0),v) for i,(b,u) in enumerate(C)])
            elif kind=='arp':
                step,pat=FEEL[what]; n=int(T/step)
                for i in range(n):
                    b,u=C[int(i*step//L)]; j=pat[int((i*step%bar)/step)%len(pat)] if len(pat)*step<=bar else pat[i%len(pat)]
                    if j is None: continue
                    ns=[b+(48 if b<5 else 36),b+(55 if b<5 else 43)]+u+[u[0]+12,u[1]+12]
                    put(kind,inst,[(t+i*step,min(3,L-(i*step%L)+.3),ns[j if j<2 else j],v+(6 if i*step%bar==0 else 0)-(3 if i%2 else 0))])
            elif kind=='perc':
                for x in range(int(T/bar)):
                    for at,k,vv in what: put(kind,inst,[(t+x*bar+at,1,k,vv)])
            elif kind=='wind': put('perc','wind',[(t,T,60,v)])
        t+=T
    tune=[n for (k,i),(ns,o) in parts.items() if k in('mel','two') for n in ns]  # the band makes room: no half tone against a long note of the tune
    rub=lambda n:any(abs(n[2]-m[2]) in (1,13) and min(n[0]+n[1],m[0]+m[1])-max(n[0],m[0])>=1.1 for m in tune)
    for (k,i),v in parts.items():
        if k in('pad','arp'): v[0][:]=[n for n in v[0] if not rub(n)]
    pans={'mel':.08,'two':-.28,'arp':-.15,'pad':0,'bass':.1,'perc':.15}; wet={'mel':.5,'two':.6,'arp':.4,'pad':.6,'bass':.3,'perc':.4}; lp={'pad':2400,'bass':1400,'arp':4500,'mel':4800,'two':5000}
    for (k,i),(n,o) in parts.items():
        s.add(i,n,1,pans[k],wet[k],lp=lp.get(k),role=k,loose=.018 if k!='pad' else 0,swell=[(0,.35),(bar*2,.9)]+[(q,.8+.2*((q//(bar*2))%2)) for q in range(bar*4,int(t)-bar*2,bar*2)]+[(t-bar,.8),(t+bar,.25)] if k in('pad','bass') else None)
    return s,tail,hall
R=lambda n:f"r:{n}"
def book():
    b={}
    def S(name,*a,**k): b[name]=(a,k)
    # --- forest
    S('forest_2',62,4,[("Dmaj9 Bm7",1,[('arp','piano','roll',42),('pad','warm','mid')]),
      ("Dmaj9 Bm7 Gmaj7 A7sus4 Dmaj9 F#m7 Gmaj7 A7sus4",1,[('arp','piano','roll',42),('pad','warm','mid'),('mel','oboe',"r:1 A4:1 C#5:1 E5:1|D5:3 B4:1|r:1 B4:1 D5:1 F#5:1|E5:4|r:1 E5:1 F#5:1 A5:1|G#5:1 E5:1 C#5:2|B4:1 D5:2 A4:1|B4:4",50)]),
      ("Bm7 Gmaj7 Em7 F#m7 Gmaj7 A7sus4 Dadd9 Dadd9",1,[('arp','harp','roll',42),('pad','slow','full'),('mel','piano',"F#5:2 D5:2|r:2 B4:1 D5:1|G5:2 E5:1 D5:1|C#5:4|r:2 D5:1 F#5:1|E5:2 D5:2|A4:4|r:4",52),('bass','cello','x')])],2)
    S('forest_3',54,4,[("Cm9 Abmaj7",1,[('pad','slow','full'),('arp','harp','drip',34)]),
      ("Cm9 Abmaj7 Fm9 Gm7 Cm9 Ebmaj7 Abmaj7 Gsus4",1,[('pad','slow','full'),('arp','harp','drip',34),('mel','clar',"r:1 G4:1 C5:2|Bb4:1 G4:3|r:1 Ab4:1 C5:1 Eb5:1|D5:4|r:1 G4:1 C5:1 D5:1|Eb5:2 Bb4:2|C5:2 Ab4:1 C5:1|D5:2 C5:2",48)]),
      ("Fm9 Cm9 Abmaj7 Gm7 Fm9 Abmaj7 Cm9 Cm9",1,[('pad','slow','full'),('arp','piano','rock',36),('mel','cor',"Ab4:2 G4:1 F4:1|G4:4|r:1 C5:1 Eb5:1 C5:1|Bb4:4|r:1 F4:1 G4:1 Ab4:1|C5:3 Bb4:1|G4:4|r:4",48),('bass','cello','x')])],3)
    # --- meadows and plains
    S('meadow_1',76,3,[("G G Cmaj7 Cmaj7",1,[('arp','harp','sway',44)]),
      ("G D/F# Em7 Cmaj7 G Bm7 Am7 D7sus4",1,[('arp','harp','sway',44),('pad','slow','mid'),('mel','flute',"r:1 D5:1 G5:1|F#5:2 D5:1|E5:1 G5:1 B5:1|B5:3|r:1 D5:1 G5:1|A5:2 F#5:1|E5:1 D5:1 C5:1|D5:3",50)]),
      ("Cmaj7 G/B Am7 G Cmaj7 G/B Am7 D7sus4",1,[('arp','harp','sway',44),('pad','slow','full'),('bass','cello','x'),('mel','oboe',"E5:2 G5:1|D5:3|C5:1 D5:1 E5:1|B4:3|E5:1 G5:1 B5:1|G5:2 D5:1|E5:1 C5:1 A4:1|A4:3",50)]),
      ("G D/F# Em7 Cmaj7 G D/F# Cmaj7 G",1,[('arp','harp','sway',44),('pad','slow','full'),('mel','piano',"r:1 D5:1 G5:1|F#5:2 D5:1|E5:1 G5:1 B5:1|B5:3|r:1 B4:1 D5:1|A4:2 D5:1|E5:1 D5:1 B4:1|G4:3",48),('two','flute',"r:3|r:3|r:3|r:1 G5:1 E5:1|D5:3|r:3|r:3|D5:3",42)])],4)
    S('meadow_2',70,4,[("Aadd9 Dmaj7",1,[('arp','guitar','roll',46)]),
      ("Aadd9 Dmaj7 F#m7 Esus4 Aadd9 Dmaj7 Bm7 E",1,[('arp','guitar','roll',46),('pad','warm','mid'),('mel','piano',"r:1 E5:1 A5:1 G#5:1|F#5:3 E5:1|C#5:1 E5:3|r:4|r:1 E5:1 A5:1 B5:1|C#6:2 A5:2|F#5:1 A5:1 F#5:1 D5:1|E5:4",48)]),
      ("Dmaj7 E F#m7 C#m7 Dmaj7 E Aadd9 Aadd9",1,[('arp','guitar','roll',46),('pad','slow','full'),('bass','cello','x'),('mel','clar',"A4:2 C#5:2|B4:3 G#4:1|A4:1 C#5:1 E5:2|E5:4|F#5:2 E5:1 D5:1|B4:4|C#5:3 B4:1|A4:4",48),('two','harp',"r:4|r:2 E5:.5 G#5:.5 B5:1|r:4|r:4|r:4|r:2 E5:.5 G#5:.5 B5:1|r:4|r:2 E5:.5 A5:.5 C#6:1",36)])],5)
    # --- taiga and mountains
    S('mountain_1',58,4,[("D5 D5",1,[('pad','slow','full'),('wind','','',34)]),
      ("D Cadd9 G/B Bbmaj7 F C Gm7 Asus4",1,[('pad','slow','full'),('mel','horn',"D4:1 A4:2 G4:1|E4:4|D4:1 G4:1 B4:2|A4:4|C5:2 A4:1 F4:1|G4:4|Bb4:1 A4:1 G4:1 D4:1|E4:4",56),('arp','harp','roll',36)]),
      ("Bbmaj7 F Gm7 Dm7 Bbmaj7 C Dsus2 D",1,[('pad','slow','full'),('pad','ooh','mid',44),('arp','harp','roll',40),('bass','bass','x'),('mel','strings',"D5:2 F5:2|C5:3 A4:1|Bb4:1 D5:1 G5:2|F5:4|D5:1 F5:1 A5:2|G5:3 E5:1|D5:4|r:4",54),('wind','','',34)])],6,hall=4)
    S('mountain_2',60,3,[("Em9 Em9 Cmaj7 Cmaj7",1,[('arp','piano','sway',40)]),
      ("Em9 G Cmaj7 Am7 Em9 Bm7 Cmaj7 Dsus4",1,[('arp','piano','sway',40),('pad','slow','mid'),('mel','cor',"B4:2 E5:1|D5:3|r:1 E5:1 G5:1|E5:3|B4:1 E5:1 F#5:1|D5:2 B4:1|G4:1 B4:1 E5:1|D5:3",50)]),
      ("G D Am7 Em Cmaj7 G Am7 Bsus4",1,[('arp','harp','sway',42),('pad','slow','full'),('bass','cello','x'),('mel','flute',"G5:2 D5:1|A5:2 F#5:1|E5:1 G5:1 C6:1|B5:3|G5:1 E5:1 D5:1|B4:2 D5:1|C5:1 E5:1 A5:1|F#5:3",50)]),
      ("Em9 Cmaj7 G Em9",1,[('arp','piano','sway',38),('pad','slow','full'),('two','horn',"B3:2 E4:1|G4:3|D4:2 B3:1|E4:3",42)])],7,hall=3.6)
    # --- snow
    S('snow_2',50,4,[("Abmaj7 Fm9",1,[('pad','halo','mid'),('pad','ooh','mid')]),
      ("Abmaj7 Fm9 Dbmaj7 Ebsus4 Abmaj7 Cm7 Dbmaj7 Ebsus4",1,[('pad','slow','mid'),('arp','vibes','drip',36),('mel','piano',"r:1 Eb5:1 C5:2|r:2 Ab4:1 C5:1|F5:3 Eb5:1|Bb4:4|r:1 Eb5:1 Ab5:2|G5:2 Eb5:2|F5:1 Ab5:1 F5:2|Eb5:4",44)]),
      ("Fm9 Dbmaj7 Abmaj7 Ebsus4 Dbmaj7 Ebsus4 Abadd9 Abadd9",1,[('pad','slow','full'),('pad','ooh','mid'),('mel','musicbox',"C6:2 Ab5:2|F5:1 Ab5:1 C6:2|Bb5:1 Eb5:3|r:4|Ab5:2 F5:2|Eb5:1 F5:1 Bb5:2|Ab5:4|r:4",40),('bass','cello','x')])],8,hall=4)
    # --- desert and badlands
    S('desert_2',64,4,[("Am Am",1,[('arp','sitar','pluck',34),('perc','drums',[(0,41,34),(2.5,45,22)])]),
      ("Am G Fmaj7 Em Am Dm Em Am",1,[('arp','guitar','pluck',44),('pad','slow','low'),('perc','drums',[(0,41,36),(1.5,45,20),(2.5,45,26),(3.5,45,18)]),('mel','harmonium',"A4:2 C5:1 B4:1|G4:4|A4:1 C5:1 E5:2|D5:1 B4:3|E5:2 D5:1 C5:1|D5:1 F5:1 E5:1 D5:1|B4:4|A4:4",44)]),
      ("F G Am Am F G Esus4 E",1,[('arp','guitar','pluck',46),('pad','slow','full'),('bass','cello','x'),('perc','drums',[(0,41,38),(1.5,45,22),(2,42,16),(2.5,45,26),(3.5,45,20)]),('mel','fiddle',"C5:2 A4:2|B4:1 D5:3|E5:3 D5:1|C5:4|A4:1 C5:1 F5:2|E5:1 D5:1 B4:2|A4:4|G#4:4",48)]),
      ("Am G Am Am",1,[('arp','guitar','pluck',40),('two','sitar',"r:1 E4:1 A4:2|D4:4|C4:1 D4:1 E4:2|A4:4",38)])],9)
    # --- savanna
    S('savanna_1',88,4,[("F F Bb Bb",1,[('arp','kalimba','pluck',46),('perc','shake',[(x,60,40+10*(x%1==0)) for x in (0,.5,1,1.5,2,2.5,3,3.5)])]),
      ("F Bb F C Dm7 Bb C7sus4 F",1,[('arp','kalimba','pluck',46),('perc','shake',[(x,60,40+10*(x%1==0)) for x in (0,.5,1,1.5,2,2.5,3,3.5)]),('pad','warm','mid'),('mel','pan',"r:.5 C5:.5 F5:1 A5:2|G5:1 F5:1 D5:2|C5:1 F5:1 A5:1 F5:1|G5:4|A5:1.5 G5:.5 F5:2|D5:1 F5:1 G5:2|F5:1 D5:1 C5:1 Bb4:1|C5:4",50)]),
      ("Bb F/A Gm7 C Bb F/A C7sus4 F",1,[('arp','marimba','pluck',44),('perc','drums',[(0,64,34),(1.5,63,22),(2,64,26),(3,63,24)]),('pad','ooh','mid'),('bass','cello','x'),('mel','guitar',"D5:1 F5:1 Bb5:1 A5:1|A5:3 F5:1|G5:1 F5:1 D5:2|E5:4|D5:1 F5:1 Bb5:1 C6:1|A5:2 F5:2|G5:1 F5:1 C5:2|F5:4",52)])],10,hall=2)
    S('savanna_2',66,4,[("Dmaj7 Gmaj7",1,[('arp','guitar','skip',42)]),
      ("Dmaj7 Gmaj7 Bm7 Asus4 Dmaj7 F#m7 Gmaj7 A",1,[('arp','guitar','roll',42),('pad','slow','mid'),('mel','ocarina',"r:1 F#5:1 A5:2|B5:1 A5:1 F#5:2|D5:2 F#5:2|E5:4|r:1 F#5:1 A5:1 D6:1|C#6:2 A5:2|B5:1 A5:1 D5:2|E5:4",46)]),
      ("Gmaj7 D/F# Em7 D Gmaj7 A Dadd9 Dadd9",1,[('arp','kalimba','roll',40),('pad','slow','full'),('bass','cello','x'),('perc','drums',[(0,41,28),(2.5,45,20)]),('mel','piano',"B4:1 D5:1 F#5:2|A5:4|G5:1 E5:1 D5:1 B4:1|A4:4|B4:1 D5:1 G5:1 F#5:1|E5:4|F#5:1 E5:1 D5:2|r:4",50)])],11)
    # --- jungle
    S('jungle_2',72,3,[("Em9 Em9 A6 A6",1,[('arp','marimba','sway',40),('perc','shake',[(1,60,40),(2,60,34)])]),
      ("Em9 A6 Em9 A6 Cmaj7 D6 Em9 Em9",1,[('arp','marimba','sway',40),('pad','warm','mid'),('perc','shake',[(1,60,40),(2,60,34)]),('mel','pan',"B4:1 E5:1 F#5:1|E5:2 C#5:1|B4:1 G5:1 F#5:1|E5:3|G5:1 E5:1 B4:1|A4:2 D5:1|B4:3|r:3",50)]),
      ("Cmaj7 D6 G Em9 Cmaj7 D6 Em9 Em9",1,[('arp','kalimba','sway',42),('pad','ooh','mid'),('bass','cello','x'),('perc','drums',[(0,64,30),(1.5,63,22),(2,63,18)]),('mel','flute',"E5:1 G5:1 B5:1|A5:2 F#5:1|G5:1 D5:1 B4:1|E5:3|G5:1 B5:1 C6:1|B5:2 A5:1|F#5:1 G5:1 E5:1|B4:3",50)])],12,hall=2.4)
    # --- swamp
    S('swamp_1',56,4,[("Dm Dm",1,[('arp','bass','bell',40),('pad','warm','full')]),
      ("Dm Gm6 Dm A7sus4 Bbmaj7 Gm7 Dm Asus4",1,[('arp','vibes','drip',36),('pad','warm','full'),('mel','clar',"r:1 D4:1 F4:1 A4:1|G4:3 E4:1|F4:2 D4:2|E4:4|r:1 D4:1 F4:1 Bb4:1|A4:1 G4:3|F4:1 E4:1 D4:2|E4:4",50)]),
      ("Gm7 Dm Bbmaj7 F Gm7 Bbmaj7 A7sus4 Dm",1,[('arp','harp','drip',36),('pad','slow','full'),('bass','cello','x'),('mel','bottle',"Bb4:2 D5:2|A4:4|D5:1 F5:1 D5:2|C5:4|r:1 Bb4:1 D5:1 G5:1|F5:2 D5:2|E5:1 D5:3|D5:4",46)])],13,hall=3.2)
    S('swamp_2',52,3,[("Fm9 Fm9 Dbmaj7 Dbmaj7",1,[('pad','warm','full'),('arp','piano','rock',34)]),
      ("Fm9 Dbmaj7 Bbm7 C7sus4 Fm9 Abmaj7 Dbmaj7 C7sus4",1,[('arp','piano','waltz',36),('pad','slow','full'),('mel','accordion',"C5:2 Ab4:1|F4:1 Ab4:1 C5:1|Db5:2 Bb4:1|C5:3|F5:2 Eb5:1|C5:2 Ab4:1|Ab4:1 Bb4:1 C5:1|Bb4:3",42)]),
      ("Bbm7 Fm9 Dbmaj7 Abmaj7 Bbm7 C7sus4 Fm9 Fm9",1,[('arp','harp','sway',36),('pad','ooh','mid'),('pad','slow','full'),('mel','cor',"Db5:1 F5:1 Db5:1|C5:3|Ab4:1 C5:1 F5:1|Eb5:3|Db5:1 C5:1 Bb4:1|G4:2 Bb4:1|C5:3|r:3",46)])],14,hall=3.4)
    # --- sea and coast
    S('sea_1',60,6,[("Dmaj9 Dmaj9",1,[('arp','harp','wave',42),('wind','','',30)]),
      ("Dmaj9 Gmaj7 Bm7 A6 Dmaj9 Gmaj7 Em7 A7sus4",1,[('arp','harp','wave',42),('pad','slow','full'),('mel','flute',"r:1 A4:1 D5:1 F#5:3|E5:1 D5:1 B4:4|r:1 D5:1 F#5:1 A5:3|F#5:2 E5:4|r:1 A4:1 D5:1 F#5:1 A5:2|B5:2 A5:1 F#5:3|G5:2 E5:1 D5:3|E5:6",50)]),
      ("Bm7 F#m7 Gmaj7 Dmaj9 Em7 A7sus4 Dadd9",1,[('arp','piano','wave',40),('pad','slow','full'),('pad','ooh','mid'),('bass','cello','x'),('mel','oboe',"D5:3 F#5:3|E5:2 C#5:4|B4:1 D5:1 F#5:1 B5:3|A5:6|G5:2 F#5:1 E5:3|D5:3 E5:3|A4:6",48)])],15,hall=3.6)
    S('sea_2',58,4,[("Ebmaj7 Ebmaj7",1,[('pad','warm','full'),('arp','vibes','bell',36)]),
      ("Ebmaj7 Cm9 Abmaj7 Bb6 Ebmaj7 Gm7 Abmaj7 Bbsus4",1,[('arp','piano','wave',38),('pad','warm','mid'),('mel','vibes',"r:1 Bb4:1 Eb5:1 G5:1|F5:1 Eb5:1 C5:2|r:1 Eb5:1 G5:1 C6:1|Bb5:4|r:1 G5:1 Bb5:2|D5:1 F5:3|Eb5:1 G5:1 Eb5:2|F5:4",44)]),
      ("Cm9 Gm7 Abmaj7 Ebmaj7 Fm9 Bbsus4 Ebadd9 Ebadd9",1,[('arp','harp','wave',40),('pad','slow','full'),('bass','cello','x'),('mel','piano',"G5:2 Eb5:2|D5:3 Bb4:1|C5:1 Eb5:1 G5:2|Bb5:4|Ab5:2 G5:1 F5:1|Eb5:2 F5:2|G5:4|r:4",48)])],16,hall=3.6)
    S('under_water',48,4,[("Bmaj7 C#6",2,[('pad','halo','mid'),('pad','warm','full'),('arp','vibes','drip',32)]),
      ("G#m9 Emaj7 Bmaj7 F#6 G#m9 Emaj7 C#m9 F#6",1,[('pad','ooh','mid'),('pad','warm','full'),('arp','harp','drip',34),('mel','piano',"r:2 B4:1 D#5:1|G#5:4|r:1 F#5:1 D#5:2|C#5:4|r:2 D#5:1 F#5:1|B5:2 G#5:2|r:1 E5:1 D#5:2|C#5:4",42)]),
      ("Emaj7 F#6 G#m9 G#m9 Emaj7 F#6 Bmaj7 Bmaj7",1,[('pad','ooh','mid'),('pad','slow','full'),('arp','celesta','drip',32),('mel','cello',"G#3:2 B3:2|C#4:4|D#4:3 C#4:1|B3:4|G#3:1 B3:1 E4:2|D#4:2 C#4:2|B3:4|r:4",48)])],17,hall=5)
    # --- caves
    S('cave_1',50,4,[("Am9 Am9",1,[('pad','warm','full'),('arp','celesta','drip',30)]),
      ("Am9 Fmaj7#11 Am9 Em7 Fmaj7#11 Dm9 Esus4 Esus4",1,[('pad','warm','full'),('pad','bowed','mid',36),('arp','celesta','drip',30),('mel','piano',"r:2 E4:1 B4:1|A4:4|r:1 C5:1 B4:2|G4:4|r:2 A4:1 E5:1|D5:2 F4:2|E4:4|r:4",42)]),
      ("Dm9 Am9 Fmaj7#11 Em7 Dm9 Fmaj7#11 Am9 Am9",1,[('pad','slow','full'),('pad','ooh','mid'),('mel','cello',"D3:2 F3:2|E3:4|A3:3 G3:1|B3:4|A3:2 F3:2|E3:4|C4:2 B3:2|A3:4",46),('two','vibes',"r:3 A5:1|r:4|r:2 E5:1 B5:1|r:4|r:3 E5:1|r:4|r:2 B5:1 E6:1|r:4",32)])],18,hall=5)
    S('cave_2',46,4,[("C#m C#m",1,[('pad','halo','mid'),('pad','slow','low')]),
      ("C#m Amaj7 F#m9 G#m7 C#m Bsus4 Amaj7 G#sus4",1,[('pad','halo','mid'),('pad','slow','full'),('mel','bottle',"r:2 G#4:2|C#5:3 B4:1|A4:4|r:4|r:1 E5:1 D#5:2|B4:4|C#5:1 E5:1 C#5:2|G#4:4",42),('two','musicbox',"r:4|r:4|r:1 G#5:1 C#6:2|r:4|r:4|r:2 F#5:1 B5:1|r:4|r:4",32)]),
      ("F#m9 C#m Amaj7 E F#m9 G#m7 C#m C#m",1,[('pad','aah','mid',38),('pad','slow','full'),('arp','harp','drip',32),('mel','viola',"A4:2 G#4:2|E4:4|C#4:1 E4:1 A4:2|B4:4|C#5:2 A4:2|B4:2 D#4:2|E4:4|r:4",44)])],19,hall=5.5)
    S('cave_3',54,4,[("Ebm Bmaj7",2,[('pad','bowed','full'),('perc','taiko',[(0,45,34)])]),
      ("Ebm Bmaj7 Abm Bbsus4 Ebm Gbmaj7 Abm Bbm",1,[('pad','slow','full'),('perc','taiko',[(0,45,32),(3.5,45,20)]),('arp','piano','rock',32),('mel','clar',"r:1 Eb4:1 Gb4:1 Bb4:1|Bb4:4|Ab4:1 Cb5:1 Ab4:2|F4:4|r:1 Bb4:1 Eb5:1 Db5:1|Bb4:4|Ab4:2 Gb4:1 Eb4:1|F4:4",44)]),
      ("Bmaj7 Gbmaj7 Abm Ebm Bmaj7 Bbsus4 Ebm Ebm",1,[('pad','ooh','mid'),('pad','slow','full'),('mel','celesta',"r:1 Gb5:1 Bb5:2|Db6:1 Bb5:3|r:1 Ab5:1 Eb5:2|Gb5:4|r:1 Eb5:1 Gb5:1 Bb5:1|Ab5:2 F5:2|Eb5:4|r:4",36),('bass','bass','x')])],20,hall=5)
    # --- magical groves
    S('grove_1',68,3,[("Emaj9 Emaj9 C#m9 C#m9",1,[('arp','celesta','sway',34),('pad','halo','mid')]),
      ("Emaj9 C#m9 Amaj7 Bsus4 Emaj9 G#m7 Amaj7 B6",1,[('arp','celesta','sway',34),('pad','ooh','mid'),('mel','flute',"B4:1 E5:1 G#5:1|F#5:2 D#5:1|E5:1 G#5:1 C#6:1|B5:3|G#5:1 F#5:1 E5:1|D#5:2 F#5:1|E5:1 C#5:1 A4:1|B4:3",48)]),
      ("Cmaj7 D Em9 Bm7 Cmaj7 D Emaj9 Emaj9",1,[('arp','harp','sway',42),('pad','aah','mid',40),('pad','slow','full'),('bass','cello','x'),('mel','violin',"G5:2 E5:1|F#5:2 A5:1|B5:1 G5:1 F#5:1|D5:3|E5:1 G5:1 B5:1|A5:2 F#5:1|G#5:3|r:3",48),('two','glock',"r:3|r:3|r:1 B5:1 E6:1|r:3|r:3|r:3|r:1 G#5:1 B5:1|E6:3",28)])],21,hall=4)
    S('grove_2',56,4,[("Gbmaj7 Abadd9",2,[('pad','halo','mid'),('pad','slow','full'),('arp','vibes','drip',34)]),
      ("Gbmaj7 Abadd9 Fm7 Bbm7 Gbmaj7 Abadd9 Bbm9 Bbm9",1,[('arp','harp','fast',32),('pad','slow','full'),('mel','ooh',"Bb4:2 Db5:2|Eb5:3 C5:1|Ab4:2 C5:2|Db5:4|F5:2 Db5:1 Bb4:1|C5:2 Eb5:2|F5:4|r:4",52)]),
      ("Ebm7 Fm7 Gbmaj7 Dbadd9 Ebm7 Abadd9 Dbadd9 Dbadd9",1,[('arp','celesta','roll',32),('pad','aah','mid',38),('pad','slow','full'),('mel','piano',"Gb5:1 Bb5:1 Gb5:2|Ab5:2 Eb5:2|F5:1 Db5:1 Bb4:2|Ab4:4|Db5:1 Eb5:1 Gb5:2|Eb5:2 C5:2|Db5:4|r:4",46)])],22,hall=4.5)
    # --- volcanoes
    S('volcano_1',60,4,[("C#5 C#5",1,[('pad','slow','full'),('perc','taiko',[(0,45,44),(.75,45,28)])]),
      ("C#m D C#m Bm7 C#m Amaj7 D C#m",1,[('pad','slow','full'),('perc','taiko',[(0,45,44),(.75,45,28),(2.5,45,24)]),('mel','horn',"C#4:1 E4:1 G#4:2|F#4:2 D4:2|E4:3 C#4:1|D4:4|G#4:2 B4:1 A4:1|G#4:4|F#4:1 A4:1 F#4:2|G#4:4",50),('arp','cello','rock',36)]),
      ("Amaj7 Bm7 C#m C#m D Amaj7 G#sus4 C#5",1,[('pad','aah','mid',44),('pad','slow','full'),('bass','bass','x'),('perc','taiko',[(0,45,48),(1.5,45,28),(2,45,34),(3.5,45,24)]),('mel','cello',"E4:2 C#4:2|D4:2 F#4:2|E4:3 D#4:1|C#4:4|A3:1 D4:1 F#4:2|E4:4|D#4:2 C#4:2|C#4:4",52)])],23,hall=3.6)
    S('volcano_2',52,4,[("Gm Gm",1,[('pad','bowed','full'),('wind','','',44)]),
      ("Gm Ebmaj7 Cm Dsus4 Gm Bbadd9 Cm Dsus4",1,[('arp','piano','rock',36),('pad','slow','full'),('mel','cor',"r:1 D4:1 G4:1 A4:1|Bb4:3 G4:1|C5:1 Bb4:1 G4:2|A4:4|r:1 D5:1 Bb4:1 A4:1|F4:2 Bb4:2|G4:1 C5:1 Eb5:2|D5:4",48)]),
      ("Ebmaj7 F Gm Dm7 Ebmaj7 Cm Gadd9 Gadd9",1,[('arp','harp','roll',38),('pad','ooh','mid'),('pad','slow','full'),('bass','cello','x'),('mel','piano',"G5:2 Bb5:2|A5:1 F5:1 C5:2|D5:1 G5:1 Bb5:2|A5:4|G5:1 F5:1 Eb5:1 D5:1|C5:2 Eb5:2|D5:2 B4:2|r:4",48)])],24,hall=3.8)
    # --- nether
    S('nether_1',44,4,[("F5 F5",1,[('pad','bowed','full'),('pad','slow','low'),('wind','','',44)]),
      ("Fm Dbmaj7 Fm Gb Fm Bbm Gb C5",1,[('pad','bowed','full'),('pad','aah','mid',36),('perc','taiko',[(0,41,44)]),('mel','cello',"C3:2 F3:2|Ab3:3 F3:1|C4:4|Bb3:1 Db4:1 Bb3:2|Ab3:2 G3:1 F3:1|Db4:4|Bb3:2 Gb3:2|G3:4",48)]),
      ("Bbm Fm Gb Dbmaj7 Bbm Gb F5 F5",1,[('pad','slow','full'),('pad','aah','mid',40),('perc','taiko',[(0,41,48),(2.5,41,26)]),('two','bells',"F4:4|r:4|r:4|Ab4:4|r:4|r:4|F4:4|r:4",32),('mel','cor',"Db5:2 Bb4:2|C5:2 Ab4:2|Bb4:1 Db5:1 Gb4:2|F4:4|Db4:1 F4:1 Bb4:2|Bb4:2 Db5:2|C5:4|r:4",44)])],25,hall=5.5)
    S('nether_2',50,3,[("Dm Dm Eb Eb",1,[('pad','bowed','full'),('arp','piano','rock',34)]),
      ("Dm Eb Cm Dm Bbmaj7 Gm Eb A5",1,[('arp','piano','waltz',34),('pad','slow','full'),('mel','viola',"D4:1 F4:1 A4:1|G4:2 Bb4:1|G4:1 Eb4:1 C4:1|D4:3|F4:1 A4:1 D5:1|Bb4:2 G4:1|G4:1 Bb4:1 Eb5:1|E5:3",48)]),
      ("Gm Dm Eb Bbmaj7 Gm Eb D5 D5",1,[('arp','harp','sway',34),('pad','aah','mid',40),('pad','slow','full'),('perc','taiko',[(0,41,44)]),('mel','clar',"Bb4:2 G4:1|A4:3|G4:1 Bb4:1 Eb5:1|D5:3|D5:1 C5:1 Bb4:1|G4:2 Bb4:1|A4:3|r:3",46)])],26,hall=5)
    # --- end
    S('end_1',46,4,[("Emaj7 Cmaj7",2,[('pad','halo','mid'),('pad','slow','low')]),
      ("Emaj7 Cmaj7 G#m7 Gmaj7 Emaj7 Cmaj7 Am9 Bsus4",1,[('pad','halo','mid'),('pad','warm','full'),('mel','piano',"r:1 B4:1 D#5:1 G#5:1|G5:4|r:1 F#5:1 D#5:2|D5:2 B4:2|r:1 G#5:1 B5:2|G5:1 E5:3|C5:1 E5:1 B5:2|F#5:4",42)]),
      ("Cmaj7 Emaj7 Fmaj7 Am9 Cmaj7 Gmaj7 Emaj7 Emaj7",1,[('pad','ooh','high'),('pad','slow','full'),('arp','celesta','drip',30),('mel','violin',"E5:2 G5:2|G#5:4|A5:2 E5:2|C5:4|B4:1 E5:1 G5:2|F#5:2 D5:2|B4:4|r:4",42)])],27,hall=6)
    S('end_2',52,3,[("Bbm9 Bbm9 Dmaj7 Dmaj7",1,[('arp','vibes','sway',34),('pad','halo','mid')]),
      ("Bbm9 Dmaj7 Bbm9 Dmaj7 Gbmaj7 Fm7 Dmaj7 Dmaj7",1,[('arp','vibes','sway',34),('pad','halo','mid'),('pad','slow','full'),('mel','ocarina',"F5:2 Db5:1|D5:2 F#5:1|F5:1 Ab5:1 C6:1|A5:3|Bb5:2 F5:1|Ab5:2 Eb5:1|F#5:1 D5:1 A4:1|C#5:3",40)]),
      ("Gmaj7 F#m7 Bbmaj7 Am7 Gmaj7 F#m7 Dadd9 Dadd9",1,[('arp','harp','sway',36),('pad','aah','mid',36),('pad','slow','full'),('mel','piano',"B4:1 D5:1 F#5:1|A5:2 E5:1|D5:1 F5:1 A5:1|G5:3|F#5:1 D5:1 B4:1|C#5:2 E5:1|D5:3|r:3",44)])],28,hall=6)
    # --- villages
    S('village_2',100,4,[("D G D A",1,[('arp','dulcimer','pluck',46)]),
      ("D G Em A D/F# G Asus4 D",1,[('arp','guitar','pluck',48),('perc','drums',[(0,64,26),(1.5,63,18),(2,64,22),(3,63,20)]),('mel','fiddle',"A4:1 D5:1.5 E5:.5 F#5:1|G5:1 F#5:.5 E5:.5 D5:2|E5:1 G5:1 F#5:1 E5:1|C#5:1 A4:3|A5:1.5 G5:.5 F#5:1 D5:1|B4:1 D5:1 G5:1 F#5:1|E5:1 D5:1 E5:2|D5:4",54)]),
      ("Bm F#m G D Bm Em A7sus4 A",1,[('arp','guitar','pluck',46),('pad','slow','full'),('bass','cello','x'),('mel','recorder',"F#5:2 D5:1 B4:1|C#5:1 A4:3|B4:1 D5:1 G5:2|F#5:4|F#5:1 E5:1 D5:1 B4:1|E5:1 G5:1 B5:2|A5:1 G5:1 E5:1 D5:1|E5:4",50)]),
      ("D G Em A D/F# G A7sus4 D",1,[('arp','guitar','pluck',48),('arp','harp','roll',40),('pad','slow','mid'),('bass','cello','x'),('perc','drums',[(0,64,28),(1.5,63,20),(2,64,24),(3,63,22),(3.5,63,16)]),('mel','fiddle',"A4:1 D5:1.5 E5:.5 F#5:1|G5:1 F#5:.5 E5:.5 D5:2|E5:1 G5:1 F#5:1 E5:1|C#5:1 A4:3|A5:1.5 G5:.5 F#5:1 D5:1|B4:1 D5:1 G5:1 F#5:1|E5:1 D5:1 E5:2|D5:4",54),('two','flute',"r:4|D5:4|r:4|E5:4|r:4|G5:4|r:4|A5:4",42)])],29,hall=1.8)
    S('village_3',64,3,[("F F Bbmaj7 Bbmaj7",1,[('arp','piano','waltz',42)]),
      ("F Dm7 Bbmaj7 C F Am7 Gm7 C7sus4",1,[('arp','piano','waltz',42),('pad','slow','mid'),('mel','accordion',"A4:2 C5:1|F5:2 E5:1|D5:1 F5:1 A5:1|G5:3|F5:2 C5:1|E5:2 C5:1|D5:1 Bb4:1 G4:1|C5:3",44)]),
      ("Bbmaj7 F/A Gm7 F Bbmaj7 F/A Gm7 C",1,[('arp','guitar','sway',44),('pad','slow','full'),('bass','cello','x'),('mel','clar',"D5:2 F5:1|C5:3|Bb4:1 D5:1 G5:1|F5:3|D5:1 F5:1 A5:1|F5:2 C5:1|D5:1 C5:1 Bb4:1|G4:3",48)]),
      ("F Dm7 Bbmaj7 C F Bbmaj7 F F",1,[('arp','piano','waltz',42),('pad','slow','full'),('mel','violin',"A4:2 C5:1|F5:2 E5:1|D5:1 F5:1 A5:1|G5:3|F5:2 C5:1|D5:2 A4:1|F4:3|r:3",44)])],30,hall=2.2)
    return b
def make(name,out):
    a,k=book()[name]; s,tail,hall=song(name,*a,**k)
    if os.environ.get('CHECK'): return s.check(name)
    save(s.render(tail,hall),out,-20)
if __name__=='__main__':
    import sys
    if len(sys.argv)<2: print(*book())
    else: make(sys.argv[1],sys.argv[2])
