"""The battle songs. Every house has its own few notes: its season boss and the keeper of its hall share them, in another dress.
Drums and low strings carry the beat, brass and choir the tune. Form: rise, tune, answer, a held breath, everything at once, and back to the start."""
from band import *
HOUSE=dict(thorn="r",cinder="r",hollow="r",frost="r")
def scale(root,mode): return [pit(root+'0')%12+i for i in dict(dorian=(0,2,3,5,7,9,10),minor=(0,2,3,5,7,8,10),harm=(0,2,3,5,7,8,11),phryg=(0,1,3,5,7,8,10),dom=(0,1,4,5,7,8,10),lyd=(0,2,4,6,7,9,11))[mode]]
def battle(name,bpm,bar,rise,A,B,hush,tuneA,tuneB,ost,beat,big,cast,extra=(),seed=5,up=0,hall=2.4,again=False):
    """rise/A/B/hush: chords, one a bar. ost: rhythm of the low strings [(at, step of the chord: 0 low 1 fifth 2.. chord)], beat: drums [(at, kit, key, loud)], big: drums at full.
    cast: who plays: tune, tune2, answer, choir, spark. extra: (section, kind, instrument, what, loudness)."""
    s=Song(bpm,seed); P={}; form=[('rise',rise),('A',A),('A2',A),('B',B),('hush',hush),('A3',A),('B2',B)]; form+=form[3:] if again else []; t=0; at={}; peak={'rise':.62,'A':.78,'A2':.88,'B':.92,'hush':.5,'A3':1,'B2':1}
    def put(role,i,notes): P.setdefault((role,i),[]).extend(notes)
    for sec,ch in form:
        C=[]; prev=None; tr=up if sec in('A3','B2') else 0
        for c in ch.split(): b,prev=chord(c,prev); C.append((b,prev))
        T=len(C)*bar; at[sec]=t; f=peak[sec]; full=sec in('A3','B2')
        for i,(b,u) in enumerate(C):
            T0=t+i*bar; lo=b+36 if b>=2 else b+48; ns=[lo,lo+7]+u
            if sec!='hush' or i>=len(C)//2:
                g=f*(.6+.4*i/len(C) if sec in('rise','hush') else 1)
                for a,j in ost:
                    st=min([x for x,_ in ost if x>a] or [bar])-a
                    put('ost','cello',[(T0+a,st*.8,ns[j]+tr,int((78 if a==int(a) else 66)*g+8))]); put('ost','strings',[(T0+a,st*.75,ns[j]+12+tr,int((74 if a==int(a) else 60)*g+8))])
                for a,kit,k,v in (big if full else beat):
                    if sec=='rise' and i<len(C)//2 and kit=='drums': continue
                    put('drum',kit,[(T0+a,1,k,int(v*g))])
            put('low','bass',[(T0,bar*1.01,lo-(12 if lo>=40 else 0)+tr,int(84*f))])
            if sec in('B','A3','B2','hush'): put('choir','aah',[(T0,bar*1.02,x+tr,int(82*f)) for x in u]+([(T0,bar*1.02,u[-1]+(12 if u[-1]<66 else 0)+tr,int(80*f))] if full else []))
            if sec in('A','A2','rise','hush'): put('pad','slow',[(T0,bar*1.02,x+tr,int(70*f)) for x in u])
            if sec in('A2','B','A3','B2') and cast.get('stabs',1): put('two','trombone',[(T0,bar*.45,x-(12 if x>62 else 0)+tr,int(80*f)) for x in u[:3]])
        if sec=='A': put('lead',cast['tune'],seq(tuneA,t,92,leg=.98))
        if sec=='A2': put('lead',cast['tune'],seq(tuneA,t,96,leg=.98)); put('two',cast['answer'],[(a,l,k+12,v-14) for a,l,k,v in seq(tuneA,t,90)])
        if sec=='B': put('lead',cast['tune2'],seq(tuneB,t,94))
        if sec=='A3':
            put('lead',cast['tune'],seq(tuneA,t,108,tr)); put('lead','trumpet',seq(tuneA,t,100,tr+(0 if min(n[2] for n in seq(tuneA))>=55 else 12))); put('two',cast['answer'],seq(tuneA,t,96,tr+12))
        if sec=='B2': put('lead',cast['tune2'],seq(tuneB,t,106,tr)); put('lead','trumpet',seq(tuneB,t,98,tr)); put('two',cast['answer'],seq(tuneB,t,92,tr+12 if max(n[2] for n in seq(tuneB))<78 else tr))
        for es,role,inst,what,v in extra:
            if sec in es.split(): put(role,inst,seq(what,t,int(v*(.6+.4*f)),tr))
        if sec in('A','B','A3','hush'): put('hit','boom',[(t,3,40,100 if full else 80)]); put('hit','timp',[(t,3,pit('C2')+C[0][0]%12+tr,100)]); put('hit','drums',[(t,4,49,int(100*f))])
        if sec in('rise','hush','A2'):  # a roll that leads into the next part
            n=int(bar/.25); put('hit','timp',[(t+T-bar+k*.25,.3,pit('C2')+C[-1][0]%12,int(40+60*k/n)) for k in range(n)])
        t+=T
    put('hit','boom',[(t,3,40,110)]); put('hit','timp',[(t,3,pit('C2')+chord(rise.split()[0])[0]%12+up*0,110)])
    put('ost','cello',[(t,1,chord(rise.split()[0])[0]+36,100)]); put('low','bass',[(t,2,chord(rise.split()[0])[0]+24,90)])
    pan=dict(lead=-.05,two=.22,choir=0,ost=-.12,low=.05,pad=0,drum=.05,hit=0,spark=.35); wet=dict(lead=.35,two=.4,choir=.5,ost=.22,low=.2,pad=.5,drum=.3,hit=.4,spark=.5)
    for (r,i),n in P.items(): s.add(i,n,1,pan[r],wet[r],lp=9000 if r!='pad' else 2600,role=r,loose=.004,bank=1 if i=='drums' else 0,swell=None)
    s.len=t; return s,hall
def D(*hits): return [(a,{'t':'taiko','k':'drums','s':'drums','d':'drums','a':'anvil','c':'drums','w':'drums','h':'shake'}[x],{'t':45,'k':36,'s':38,'d':41,'a':64,'c':49,'w':76,'h':60}[x],v) for a,x,v in hits]
def book():
    b={}
    def S(name,*a,**k): b[name]=(a,k)
    # Thorn: D dorian, quick and light-footed, a hunt in the woods. Its notes: up a fifth, a skip, and back
    TA="D4:1.5 A4:.5 C5:1 B4:1|A4:1 G4:.5 F4:.5 E4:2|D4:1.5 A4:.5 D5:1 E5:1|C5:1 A4:3|F5:1.5 E5:.5 D5:1 C5:1|B4:1 G4:1 D5:2|C5:.5 B4:.5 A4:1 G4:1 E4:1|D4:4"
    S('thorn_stag',144,4,"Dm Dm C C",'Dm C Dm Am F G C Dm','F C G Dm Bbmaj7 F C A',"Dm Am Bb A",TA,"A4:2 C5:1 F5:1|E5:3 C5:1|D5:2 B4:1 G4:1|A4:4|D5:2 F5:1 A5:1|G5:1 F5:1 C5:2|E5:2 G5:2|C#5:4",
      [(0,0),(.5,1),(1,2),(1.5,1),(2,0),(2.5,2),(3,1),(3.5,2)],D((0,'t',90),(1.5,'t',70),(2.5,'t',80),(3,'w',50),(3.5,'w',44)),D((0,'t',110),(0,'k',96),(1,'s',70),(1.5,'t',84),(2,'k',80),(2.5,'t',96),(3,'s',90),(3.5,'s',50),(3.5,'t',70)),
      dict(tune='horn',tune2='strings',answer='fiddle'),[('A A2 A3','spark','flute',"D6:.5 A5:.5 r:3|r:4|D6:.5 A5:.5 F6:1 r:2|r:4|r:4|r:2 G5:.5 B5:.5 D6:1|r:4|D6:.5 A5:.5 D6:3",70),('hush','lead','fiddle',"D5:3 C5:1|A4:4|Bb4:2 D5:2|C#5:4",70)],11,2)
    S('keeper_thorn',132,3,"Dm Dm Gm Gm",'Dm C Bb A Dm F Gm A','Gm Dm C F Gm Bb A A',"Bb A Dm Dm","D4:1.5 A4:.5 C5:1|G4:2 E4:1|D4:1 F4:1 Bb4:1|A4:3|D5:1.5 A4:.5 F4:1|C5:2 A4:1|Bb4:1 A4:1 G4:1|A4:3","Bb4:2 D5:1|A4:3|G4:1 C5:1 E5:1|F5:3|D5:1 Bb4:1 G4:1|F5:2 D5:1|E5:2 C#5:1|A4:3",
      [(0,0),(.5,2),(1,1),(1.5,2),(2,3),(2.5,2)],D((0,'t',94),(1,'w',54),(2,'t',64),(2.5,'w',40)),D((0,'t',110),(0,'k',90),(1,'s',64),(1.5,'t',70),(2,'s',84),(2.5,'t',74)),
      dict(tune='viola',tune2='strings',answer='dulcimer'),[('hush','lead','flute',"D5:2 F5:1|E5:3|D5:1 A4:2|A4:3",70)],12,3,again=True)
    # Cinder: E phrygian, slow giant steps and hammers. Its notes: a heavy half step up and down
    CA="E3:2 F3:1 E3:1|G3:3 F3:1|E3:2 B3:2|C4:2 B3:2|E4:2 F4:1 E4:1|D4:2 B3:2|C4:1 A3:1 F3:2|E3:4"
    S('cinder_giant',112,4,"E5 E5 F E5",'Em F Em C Em G F E5','C G Am Em F C B7 B7',"F E5 F B7",CA,"E4:2 G4:2|D5:3 B4:1|C5:2 A4:2|B4:4|A4:1 C5:1 F5:2|E5:2 G4:2|F#4:2 A4:2|D#5:4",
      [(0,0),(.5,0),(1.5,0),(2,0),(2.75,0),(3,1),(3.5,0)],D((0,'t',110),(0,'a',70),(1.5,'t',76),(2,'t',90),(2,'a',50),(3,'t',70),(3,'a',84)),D((0,'t',120),(0,'k',110),(0,'a',86),(1,'s',80),(1.5,'t',84),(2,'k',100),(2,'a',70),(2.5,'t',80),(3,'s',100),(3,'a',96),(3.5,'t',90),(3.75,'t',80)),
      dict(tune='trombone',tune2='horn',answer='brass'),[('A3 B2','two','tuba',"E2:4|r:4|E2:4|r:4|E2:4|r:4|F2:4|E2:4",96)],13,1)
    S('keeper_cinder',138,4,"Em Em F F",'Em Em F G Em Am F B7','Am Em F C Am F B7 B7',"F G Em B7","E4:1 E4:.5 F4:.5 E4:1 B3:1|E4:1 G4:1 F4:1 E4:1|F4:1 F4:.5 A4:.5 G4:1 F4:1|D4:1 G4:1 B4:2|E5:1 D5:.5 C5:.5 B4:1 G4:1|A4:1 C5:1 E5:2|C5:1 A4:1 F4:2|D#4:2 F#4:2","E5:1.5 C5:.5 A4:2|G4:1 B4:1 E5:2|F5:1.5 C5:.5 A4:2|G4:1 C5:1 E5:2|E5:1 D5:1 C5:1 A4:1|A4:1 C5:1 F5:2|D#5:2 B4:2|F#4:4",
      [(0,0),(.5,0),(.75,0),(1,1),(1.5,0),(2,0),(2.5,0),(2.75,0),(3,2),(3.5,1)],D((0,'t',94),(1,'a',80),(1.5,'t',60),(2,'t',84),(3,'a',92),(3.5,'a',50)),D((0,'t',110),(0,'k',100),(1,'a',92),(1,'s',80),(2,'k',96),(2.5,'k',80),(3,'a',98),(3,'s',94),(3.5,'a',60),(3.5,'t',80)),
      dict(tune='brass',tune2='horn',answer='strings'),(),14,2)
    # Hollow: C minor with an organ for the keeper. Its notes: a turn around the fifth that falls away
    # The Harvestwing dances to the same notes in D minor: a reel for a harvest feast, with a hymn of thanks in the middle
    HA="A4:1.5 Bb4:.5 A4:1 F4:1|G4:2 E4:1 C4:1|D4:1 F4:1 Bb4:2|A4:3 C5:1|D5:1.5 C5:.5 Bb4:1 G4:1|A4:2 F4:1 D4:1|F4:1 G4:1 A4:1 Bb4:1|C#5:2 A4:2"
    HB="C5:2 A4:1 C5:1|G4:1 C5:1 E5:2|F5:2 D5:1 A4:1|D5:3 Bb4:1|C5:1 F5:1 A5:2|G5:1.5 F5:.5 D5:2|E5:2 G5:2|E5:2 C#5:2"
    S('hollow_reaper',146,4,"Dm Dm Bb A",'Dm C Bb F Gm Dm Bb A','F C Dm Bb F Gm C A',"Bb C Dm A",HA,HB,
      [(0,0),(.5,2),(1,1),(1.5,2),(2,0),(2.5,3),(3,1),(3.5,2)],D((0,'t',98),(1,'w',46),(1.5,'t',66),(2,'t',84),(2.5,'w',40),(3,'w',54),(3.5,'t',60)),D((0,'t',118),(0,'k',104),(1,'s',86),(1.5,'t',84),(2,'k',94),(2.5,'t',90),(3,'s',98),(3.5,'t',84),(3.75,'t',70)),
      dict(tune='horn',tune2='strings',answer='fiddle'),[('A2 A3','spark','fiddle',"D6:.5 A5:.5 F5:.5 A5:.5 D6:.5 A5:.5 F5:.5 A5:.5|C6:.5 G5:.5 E5:.5 G5:.5 C6:.5 G5:.5 E5:.5 G5:.5|D6:.5 Bb5:.5 F5:.5 Bb5:.5 D6:.5 Bb5:.5 F5:.5 Bb5:.5|C6:.5 A5:.5 F5:.5 A5:.5 C6:.5 A5:.5 F5:.5 A5:.5|Bb5:.5 G5:.5 D5:.5 G5:.5 Bb5:.5 G5:.5 D5:.5 G5:.5|A5:.5 F5:.5 D5:.5 F5:.5 A5:.5 F5:.5 D5:.5 F5:.5|D6:.5 Bb5:.5 F5:.5 Bb5:.5 D6:.5 Bb5:.5 F5:.5 Bb5:.5|C#6:.5 A5:.5 E5:.5 A5:.5 C#6:.5 A5:.5 E5:.5 A5:.5",66),('hush','lead','cor',"D5:3 F5:1|E5:4|F5:2 A5:2|C#5:4",84),('B2','two','brass',HB,86),('rise','spark','bells',"D4:4|r:4|r:4|A3:4",66)],15,2,hall=2.8)
    S('keeper_hollow',120,4,"Cm Cm Db Db",'Cm Ab Fm G Cm Eb Db G','Fm Cm Db Ab Fm Bbm G G',"Db Cm Db G","G4:1.5 Ab4:.5 G4:1 Eb4:1|C5:2 Ab4:2|F4:1.5 G4:.5 Ab4:1 C5:1|B4:4|G4:1.5 Ab4:.5 G4:1 C5:1|Eb5:2 Bb4:2|Db5:1 F5:1 Ab4:2|G4:2 B4:2","C5:2 F5:1 Ab5:1|G5:3 Eb5:1|F5:2 Db5:2|Eb5:4|C5:1 Ab4:1 F4:1 C5:1|Db5:2 F5:2|D5:2 B4:2|G4:4",
      [(0,0),(.75,0),(1.5,1),(2,0),(2.75,2),(3.5,1)],D((0,'t',100),(.75,'t',56),(2,'t',80),(2.75,'t',50),(3.5,'w',44)),D((0,'t',116),(0,'k',100),(.75,'t',80),(1.5,'t',76),(2,'s',94),(2.75,'t',84),(3.5,'s',60),(3.5,'k',80)),
      dict(tune='organ',tune2='horn',answer='cello'),[('rise A A2 hush','spark','bells',None,72)],16,1,hall=3.4)
    # Frost: B minor in long six-beat bars, heavy and wide like ice that moves. Its notes: down a fourth, up an octave
    FA="B4:3 F#4:3|B4:2 C#5:1 D5:3|E5:3 D5:2 C#5:1|F#5:6|G5:3 F#5:2 E5:1|D5:3 B4:3|C#5:2 D5:1 E5:3|F#5:3 A#4:3"
    FB="D5:3 F#5:3|A5:4 F#5:2|G5:3 E5:2 D5:1|C#5:6|B4:2 D5:1 G5:3|F#5:3 D5:3|E5:2 F#5:1 G5:3|F#5:6"
    S('frost_matriarch',168,6,"Bm Bm G F#",'Bm Bm Em F# G Bm A F#','Bm D Em F#m G Bm Em F#',"G Em C F#",FA,FB,
      [(0,0),(1,2),(2,1),(3,0),(4,2),(5,1)],D((0,'t',110),(3,'t',84),(4,'t',50),(5,'t',56)),D((0,'t',122),(0,'k',110),(2,'t',70),(3,'s',96),(3,'t',90),(4,'t',70),(5,'t',84),(5,'s',50)),
      dict(tune='horn',tune2='strings',answer='trumpet'),[('A A2 A3 B B2','spark','glock',"B5:1 F#6:1 D6:1 r:3|r:6|G5:1 E6:1 B5:1 r:3|r:6|G5:1 D6:1 B5:1 r:3|r:6|E6:1 C#6:1 A5:1 r:3|r:6",60),('hush','lead','ooh',"B4:3 D5:3|E5:6|G5:3 E5:3|F#5:6",86)],17,2,hall=3.4)
    S('keeper_frost',126,4,"Bm Bm C C",'Bm G Em F# Bm D C F#','Em Bm C G Em A F# F#',"C Bm C F#","B4:1 F#4:1 B4:1 D5:1|D5:1 C#5:.5 B4:.5 G4:2|E5:1 B4:1 G4:1 B4:1|C#5:2 A#4:2|B4:1 F#4:1 D5:1 F#5:1|A5:1.5 G5:.5 F#5:2|E5:1 G5:1 E5:1 C5:1|C#5:4","G5:2 E5:1 B4:1|D5:2 F#5:2|E5:2 C5:2|D5:1 B4:3|E5:1 F#5:1 G5:1 B5:1|A5:2 E5:2|F#5:2 C#5:2|A#4:4",
      [(0,0),(.25,2),(.5,1),(1,2),(1.5,1),(2,0),(2.25,2),(2.5,1),(3,3),(3.5,2)],D((0,'t',94),(1.5,'t',60),(2,'w',46),(3,'t',76)),D((0,'t',112),(0,'k',100),(1,'s',84),(1.5,'t',76),(2,'k',84),(2.5,'k',70),(3,'s',96),(3.5,'t',86)),
      dict(tune='strings',tune2='horn',answer='trem'),[('A A2 A3','spark','celesta',"B5:.5 D6:.5 F#6:.5 D6:.5 r:2|r:4|G5:.5 B5:.5 E6:.5 B5:.5 r:2|r:4|B5:.5 D6:.5 F#6:.5 D6:.5 r:2|r:4|C6:.5 E6:.5 G6:.5 E6:.5 r:2|r:4",70)],18,1)
    # The Closed Stones: all four houses in turn, over the theme's own climb, in D minor
    S('keeper_closed',134,4,"Dm Dm Bb A",'Dm C F A Dm Bb Gm A','Bb C Dm Am Bb Gm A A',"Bb Gm Eb A","D4:1.5 A4:.5 C5:1 B4:1|G4:2 C5:1 G4:1|A4:2 Bb4:1 A4:1|A4:2 E4:2|D4:1 A4:2 D5:1|D5:1.5 C5:.5 Bb4:2|Bb4:1 A4:1 G4:2|A4:4","F5:2 D5:1 Bb4:1|E5:3 G5:1|F5:1 E5:1 D5:2|C5:1 A4:3|D5:2 F5:2|G5:1 F5:1 D5:1 Bb4:1|A4:1 C#5:1 E5:2|A5:4",
      [(0,0),(.5,1),(1,0),(1.5,2),(2,0),(2.5,1),(3,3),(3.5,2)],D((0,'t',100),(1,'w',40),(1.5,'t',70),(2,'a',50),(2.5,'t',76),(3.5,'t',66)),D((0,'t',120),(0,'k',106),(1,'s',86),(1,'a',50),(1.5,'t',84),(2,'k',96),(2.5,'t',90),(3,'s',100),(3,'a',70),(3.5,'t',86),(3.75,'t',76)),
      dict(tune='horn',tune2='strings',answer='organ'),[('hush','lead','ooh',"D5:1 F5:2 G5:1|D5:4|Bb4:1 Eb5:2 G5:1|C#5:4",86),('rise A A2','spark','bells',"D4:4|r:4|r:4|A3:4",70)],19,2,hall=3)
    # The elder dragon: the theme itself, turned dark, and bright again when all play
    S('elder_dragon',140,4,"Dm Dm Bb C Dm Dm Bb A",'Dm C Bb A Dm Bb Gm Dm','Bb C Dm F Gm Bb C A',"Bb F Gm Dm Bb C A A","D4:1 A4:2 Bb4:1|A4:1.5 G4:.5 E4:2|D4:1 Bb4:2 C5:1|A4:4|D4:1 A4:2 D5:1|D5:1.5 C5:.5 Bb4:1 F4:1|G4:1 F4:1 Bb4:1 G4:1|A4:4","F5:2 E5:1 D5:1|E5:1.5 C5:.5 G4:2|D5:2 C5:1 A4:1|A4:3 F4:1|G4:1 A4:1 Bb4:1 D5:1|F5:3 D5:1|C5:2 E5:2|E5:2 C#5:2",
      [(0,0),(.5,0),(1,2),(1.5,0),(2,1),(2.5,0),(3,3),(3.5,2)],D((0,'t',110),(.5,'t',50),(1.5,'t',80),(2,'t',64),(3,'t',90),(3.5,'t',60)),D((0,'t',124),(0,'k',112),(1,'s',90),(1.5,'t',90),(1.75,'t',70),(2,'k',100),(2.5,'t',92),(3,'s',106),(3,'t',90),(3.5,'t',90),(3.75,'t',80)),
      dict(tune='horn',tune2='strings',answer='brass'),[('hush','lead','ooh',"D5:1 A5:2 Bb5:1|A5:4|G5:1 D5:2 Bb4:1|A4:4|D5:1 F5:3|E5:4|C#5:4|E5:4",90),('B B2','two','organ',"D4:4|C4:4|D4:4|C4:4|Bb3:4|Bb3:4|C4:4|A3:4",80)],20,2,hall=3.4)
    # The Ender Dragon: five beats, E minor with a cold major next to it, as strange as the End
    S('ender_dragon',150,5,"Em Em Cm Cm",'Em Cm Em Ab Em Cm G B','C Em Ab Cm C Em B B',"Em Ab Cm B","E4:2 B4:1 G4:2|Eb4:2 G4:1 C5:2|B4:3 F#5:2|Eb5:3 C5:2|E5:2 D5:1 B4:2|C5:3 G4:2|B4:1 D5:1 G5:3|F#5:5","E5:3 G5:2|B5:3 G5:2|C5:3 Eb5:2|G5:5|E5:1 G5:1 C6:3|B5:3 E5:2|D#5:3 F#5:2|B4:5",
      [(0,0),(.5,1),(1,2),(1.5,1),(2,3),(3,0),(3.5,2),(4,1),(4.5,2)],D((0,'t',104),(2,'t',70),(3,'t',90),(4.5,'t',50)),D((0,'t',120),(0,'k',106),(1,'t',70),(2,'s',90),(3,'t',104),(3,'k',90),(4,'s',90),(4.5,'t',80)),
      dict(tune='brass',tune2='strings',answer='violin'),[('A A2 A3','spark','vibes',"E6:.5 B5:.5 r:4|C6:.5 G5:.5 r:4|E6:.5 B5:.5 r:4|C6:.5 Ab5:.5 r:4|E6:.5 B5:.5 r:4|C6:.5 G5:.5 r:4|D6:.5 B5:.5 r:4|D#6:.5 B5:.5 r:4",74),('hush','lead','ooh',"B4:3 E5:2|Eb5:5|G5:3 Eb5:2|F#5:5",88)],21,1,hall=3.8)
    # The Crystal Colossus: seven beats, bright glass over blows that shake the ground
    S('crystal_colossus',152,7,"Fm Fm Db Eb",'Fm Db Ab Eb Fm Db Bbm C','Db Eb Fm Ab Db Eb C C',"Db Ab Bbm C","F4:2 C5:2 Ab4:3|F5:4 Db5:3|Eb5:2 C5:2 Ab4:3|G4:4 Bb4:3|Ab4:2 C5:2 F5:3|Ab5:4 F5:3|F5:2 Db5:2 Bb4:3|E5:4 G4:3","F5:4 Ab5:3|G5:4 Eb5:3|Ab5:2 G5:2 F5:3|Eb5:4 C5:3|Db5:2 F5:2 Ab5:3|Bb5:4 G5:3|G5:4 E5:3|C5:7",
      [(0,0),(1,2),(2,1),(3,2),(4,0),(5,3),(6,2)],D((0,'t',110),(2,'t',60),(4,'t',90),(6,'t',50)),D((0,'t',124),(0,'k',110),(2,'s',80),(3,'t',70),(4,'t',104),(4,'k',90),(6,'s',94),(6.5,'t',70)),
      dict(tune='horn',tune2='strings',answer='vibes'),[('rise A A2 A3 hush','spark','glock',None,64),('A2 B B2','spark','celesta',"F6:.5 C6:.5 Ab5:.5 C6:.5 r:5|r:7|C6:.5 Ab5:.5 Eb5:.5 Ab5:.5 r:5|r:7|F6:.5 C6:.5 Ab5:.5 C6:.5 r:5|r:7|Bb5:.5 F5:.5 Db5:.5 F5:.5 r:5|r:7",70)],22,2,hall=4)
    # An army of a house, and its warlord: a march with a snare, then the same march with nothing held back
    MA="G4:1.5 G4:.5 D5:1 Bb4:1|A4:1 F4:1 C5:2|G4:1.5 A4:.5 Bb4:1 D5:1|D5:4|Eb5:1.5 D5:.5 C5:1 Bb4:1|D5:1 Bb4:1 G4:2|A4:1 C5:1 Bb4:1 A4:1|G4:4"; MB="D5:2 G5:2|F5:1.5 D5:.5 Bb4:2|C5:1 Eb5:1 G5:2|F5:4|Eb5:2 C5:1 G4:1|D5:2 Bb4:2|A4:1 Bb4:1 C5:1 D5:1|F#5:4"
    march=[(0,'k',90),(1,'s',56),(1.5,'s',40),(1.75,'s',44),(2,'k',80),(3,'s',64),(3.25,'s',40),(3.5,'s',50),(3.75,'s',44)]
    S('army',116,4,"Gm Gm F F",'Gm F Gm D Eb Gm F Gm','Gm Bb Cm Bb Cm Gm F D',"Eb Cm Gm D",MA,MB,[(0,0),(.5,0),(1,1),(2,0),(2.5,0),(3,1),(3.5,2)],D((0,'t',90),*march),D((0,'t',112),(1,'t',70),(2,'t',96),(3,'t',84),(3.5,'t',80),*march),dict(tune='horn',tune2='brass',answer='trumpet'),(),23,2)
    S('warlord',138,4,"Gm Ab Gm Ab",'Gm Ab Gm Eb Cm Gm Ab D','Eb F Gm Bb Cm Ab D D',"Ab Gm Ab D","G4:1.5 G4:.5 D5:1 Bb4:1|C5:1.5 Ab4:.5 Eb4:2|G4:1.5 A4:.5 Bb4:1 D5:1|G5:3 Eb5:1|Eb5:1.5 D5:.5 C5:1 G4:1|D5:1 Bb4:1 G4:2|C5:1 Eb5:1 Ab5:2|F#5:4","G5:2 Eb5:1 Bb4:1|A4:1 C5:1 F5:2|D5:2 G5:2|F5:3 D5:1|Eb5:1 G5:1 C6:2|Ab5:2 Eb5:2|D5:1 F#5:1 A5:2|D5:4",
      [(0,0),(.5,0),(.75,0),(1,0),(1.5,1),(2,0),(2.5,0),(2.75,0),(3,2),(3.5,1)],D((0,'t',104),(1.5,'t',70),(2.5,'t',84),*march),D((0,'t',122),(1,'t',80),(1.5,'t',84),(2,'t',100),(2.5,'t',90),(3,'t',96),(3.5,'t',90),(3.75,'t',84),*march),dict(tune='brass',tune2='horn',answer='trumpet'),(),24,1)
    return b
def make(name,out):
    a,k=book()[name]; a=list(a)
    if len(a)>12: # songs whose sparkle follows the chords by itself
        fix=[]
        for e in a[12]:
            if e[3] is None:
                for sec in e[0].split():
                    ch=dict(rise=a[2],A=a[3],A2=a[3],A3=a[3],hush=a[5])[sec].split(); bar=a[1]; w=[]
                    for i,c in enumerate(ch):
                        b,u=chord(c); nm=lambda k:'C C# D D# E F F# G G# A A# B'.split()[k%12]+str(k//12-1)
                        w.append(f"{nm(b+60)}:{bar}" if e[2]=='bells' and i%2==0 else f"r:{bar}" if e[2]=='bells' else ' '.join(f"{nm(x+24)}:1" for x in (u*2)[:4])+f" r:{bar-4}")
                    fix.append((sec,e[1],e[2],'|'.join(w),e[4]))
            else: fix.append(e)
        a[12]=fix
    s,hall=battle(name,*a,**k); T=s.len*s.b
    if os.environ.get('CHECK'): print(round(T),'s',end=' '); return s.check(name)
    y=s.render(3.5,hall); save(y,out,-16)
if __name__=='__main__':
    import sys
    if len(sys.argv)<2: print(*book())
    else: make(sys.argv[1],sys.argv[2])
