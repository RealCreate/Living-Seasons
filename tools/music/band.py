"""Small band: notes in text -> fluidsynth stems -> own hall -> mix. All music here is written for Living Seasons.
Instruments: MuseScore_General_Full.sf2 (MIT, parts CC0/PD), apt musescore-general-soundfont-lossless."""
import os, numpy as np, fluidsynth, soundfile as sf, subprocess, re
from scipy.signal import fftconvolve, butter, sosfilt
SR=44100; SF='/usr/share/sounds/sf2/MuseScore_General_Full.sf2'
N={'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11}
GM=dict(piano=0,celesta=8,glock=9,musicbox=10,vibes=11,marimba=12,bells=14,dulcimer=15,guitar=24,violin=40,viola=41,cello=42,bass=43,harpsi=6,organ=19,trem=44,pizz=45,harp=46,timp=47,strings=48,slow=49,aah=52,ooh=53,horn=60,trumpet=56,trombone=57,tuba=58,brass=61,oboe=68,cor=69,clar=71,flute=73,recorder=74,pan=75,shaku=77,warm=89,choirpad=91,bowed=92,halo=94,bagpipe=109,fiddle=110,kalimba=108,bottle=76,ocarina=79,accordion=21,sitar=104,koto=107,harmonium=20,taiko=116)
def pit(s):
    m=re.fullmatch(r'([A-G])([#b]?)(-?\d)',s); return N[m[1]]+{'#':1,'b':-1,'':0}[m[2]]+12*(int(m[3])+1)
Q={'':(0,4,7),'m':(0,3,7),'maj7':(0,4,7,11),'m7':(0,3,7,10),'7':(0,4,7,10),'add9':(0,4,7,14),'madd9':(0,3,7,14),'maj9':(0,4,11,14),'m9':(0,3,10,14),'sus2':(0,2,7),'sus4':(0,5,7),'7sus4':(0,5,7,10),'6':(0,4,7,9),'m6':(0,3,7,9),'5':(0,7),'dim':(0,3,6),'dim7':(0,3,6,9),'aug':(0,4,8),'maj7#11':(0,4,11,18)}
def chord(s,prev=None,mid=60):
    """'Fmaj7' or 'D/F#' -> (bass note, upper notes close to the chord before)"""
    s,_,low=s.partition('/'); m=re.fullmatch(r'([A-G][#b]?)(.*)',s); r=pit(m[1]+'0')%12; pcs=[(r+i)%12 for i in Q[m[2]]]
    b=pit((low or m[1])+'0')%12; goal=sum(prev)/len(prev) if prev else mid; goal=.6*goal+.4*mid; best=None
    for i in range(len(pcs)):
        for o in (36,48,60,72):
            u=[]; k=o+pcs[i]
            for q in pcs[i:]+pcs[:i]:
                while u and k%12!=q: k+=1
                u.append(k)
            c=abs(sum(u)/len(u)-goal)+(30 if any(y-x in (1,13) for i,x in enumerate(u) for y in u[i+1:]) else 0)+(4 if any(y-x==1 for x,y in zip(u,u[1:])) else 0)
            if best is None or c<best[0]: best=(c,u)
    return b,best[1]
def seq(s,start=0,vel=70,tr=0,leg=1.0):
    """'D4:1 A4+F4:2 r:1 | ...' -> [(beat,len,pitch,vel)]; bars are only for reading; ^ accents"""
    t=start; out=[]
    for w in s.replace('|',' ').split():
        p,l=w.split(':'); l=float(l); v=vel+(12 if '^' in p else 0); p=p.replace('^','')
        if p!='r': out+=[(t,l*leg,pit(x)+tr,v) for x in p.split('+')]
        t+=l
    return out
def end(s): return sum(float(w.split(':')[1]) for w in s.replace('|',' ').split())
PADS=('slow','warm','halo','ooh','aah','bass','trem')
def tidy(notes,tie):
    """A note that is played again while it still sounds: pads hold on, the rest let go just before."""
    by={}; out=[]
    for n in sorted(notes): by.setdefault(n[2],[]).append(list(n))
    for l in by.values():
        r=[l[0]]
        for n in l[1:]:
            p=r[-1]
            if p[0]+p[1]>=n[0]-.03:
                if tie and p[3]==n[3]: p[1]=n[0]+n[1]-p[0]; continue
                p[1]=max(.05,n[0]-p[0]-.05)
            r.append(n)
        out+=r
    return sorted(map(tuple,out))
ROLE=dict(mel=-18,two=-23,arp=-25,pad=-28,bass=-26,perc=-29, lead=-15,choir=-19,ost=-20,low=-19,drum=-17,hit=-19,spark=-25)
SYNTH=('anvil','boom','shake','wind')
def made(kind,notes,b,L):
    """Sounds the instrument set does not have: a struck anvil, a deep blow, a shaker, wind."""
    out=np.zeros(L+SR*8); r=np.random.default_rng(3)
    for at,l,k,v in notes:
        i=int(max(0,at*b)*SR); g=(v/100)**1.6
        if kind=='anvil': t=np.arange(int(SR*1.6))/SR; f=440*2**((k-69)/12); y=sum(a*np.sin(2*np.pi*f*q*t)*np.exp(-t*d) for q,a,d in((1,.5,5),(2.76,.8,6),(5.4,.6,8),(8.93,.4,12),(11.3,.2,16)))+r.normal(size=len(t))*np.exp(-t*160)*.8
        elif kind=='boom': t=np.arange(int(SR*2.2))/SR; y=np.sin(2*np.pi*(46*t+34*(1-np.exp(-t*18))/18*2))*np.exp(-t*2.6)+r.normal(size=len(t))*np.exp(-t*60)*.25
        elif kind=='shake': t=np.arange(int(SR*.09))/SR; y=np.diff(r.normal(size=len(t)+1))*np.sin(np.pi*t/.09)**2*.4
        else: n=int(l*b*SR); y=sosfilt(butter(2,(260,900),'band',fs=SR,output='sos'),r.normal(size=n))*np.sin(np.pi*np.arange(n)/n)**2*(1+.5*np.sin(np.arange(n)/SR*1.3))
        out[i:i+len(y)]+=(y*g)[:len(out)-i]
    return np.stack([out[:L]]*2,1)
class Song:
    def __init__(s,bpm,seed=1): s.b=60/bpm; s.parts=[]; s.rng=np.random.default_rng(seed)
    def add(s,inst,notes,gain=1.0,pan=0.0,wet=.3,lp=None,hp=None,loose=.012,swell=None,attack=None,bank=0,role=None):
        s.parts.append(dict(inst=inst,notes=notes,gain=gain,pan=pan,wet=wet,lp=lp,hp=hp,loose=loose,swell=swell,bank=bank,role=role))
    def check(s,name):
        import collections; ev=[(b,b+l,k,p['inst']) for p in s.parts if p['inst'] not in('drums','taiko','timp','bells')+SYNTH for b,l,k,v in p['notes']]; c=collections.Counter()
        for i,x in enumerate(ev):
            for y in ev[i+1:]:
                o=min(x[1],y[1])-max(x[0],y[0])
                if o>=1.2 and abs(x[2]-y[2]) in (1,13): c[(round(max(x[0],y[0]),1),min(x[2],y[2]),max(x[2],y[2]),x[3],y[3],round(o,1))]+=1
        print(name,'clashes:',sorted(c)[:40])
    def render(s,tail=5,decay=2.6,slowend=0):
        if os.environ.get('CHECK'): s.check(''); s.lv=[]
        T=max(n[0]+n[1] for p in s.parts for n in p['notes'])*s.b+tail; L=int(T*SR); mix=np.zeros((L,2)); send=np.zeros((L,2))
        for p in s.parts:
            fs=fluidsynth.Synth(samplerate=SR,gain=.5); fs.setting('synth.reverb.active',0); fs.setting('synth.chorus.active',0); fs.setting('synth.polyphony',256)
            i=fs.sfload(SF); ch=9 if p['inst']=='drums' else 0
            fs.program_select(ch,i,128 if ch==9 else p['bank'],(48 if p['bank'] else 0) if ch==9 else GM.get(p['inst'],0))
            ev=[]
            for b,l,k,v in tidy(p['notes'],p['inst'] in PADS):
                t=max(0,b*s.b+s.rng.normal(0,p['loose'])); v=int(np.clip(v+s.rng.normal(0,3),8,120))
                ev+=[(int(t*SR),1,k,v),(int((t+l*s.b-.01)*SR),0,k,0)]
            if p['swell']:  # list of (beat, level 0..1)
                bs,vs=zip(*p['swell'])
                for t in np.arange(0,T,.05): ev.append((int(t*SR),-1,11,int(127*np.interp(t/s.b,bs,vs))))
            ev.sort(key=lambda e:(e[0],e[1])); buf=[]; pos=0
            for t,kind,a,v in ev:
                t=min(t,L)
                if t>pos: buf.append(fs.get_samples(t-pos)); pos=t
                fs.noteon(ch,a,v) if kind==1 else fs.noteoff(ch,a) if kind==0 else fs.cc(ch,a,v)
            if L>pos: buf.append(fs.get_samples(L-pos))
            x=np.concatenate(buf).reshape(-1,2)[:L]/32768; fs.delete()
            if p['inst'] in SYNTH: x=made(p['inst'],p['notes'],s.b,L)
            if p['lp']: x=sosfilt(butter(2,p['lp'],fs=SR,output='sos'),x,axis=0)
            if p['hp']: x=sosfilt(butter(2,p['hp'],'high',fs=SR,output='sos'),x,axis=0)
            if p['role']:  # every part gets the loudness of its place in the band, whatever its samples are like
                f=np.sqrt((x[:len(x)//4410*4410].reshape(-1,8820)**2).mean(1)); f=np.sort(f[f>f.max()*.05]); x=x*(10**(ROLE[p['role']]/20)/(np.sqrt((f[len(f)//3:]**2).mean())+1e-9))
            g=p['gain']; pa=p['pan']; x=x*[g*min(1,1-pa),g*min(1,1+pa)]
            if os.environ.get('CHECK'): e=x[np.abs(x).max(1)>1e-4]; print('  ',p['inst'],round(20*np.log10(np.sqrt((e**2).mean())+1e-9),1),'dB')
            mix+=x; send+=x*p['wet']
        n=int(SR*decay*1.5); t=np.arange(n)/SR; r=np.random.default_rng(7).normal(size=(n,2))
        lo=sosfilt(butter(1,2200,fs=SR,output='sos'),r,axis=0)*np.exp(-t*6.9/decay)[:,None]; hi=sosfilt(butter(1,2200,'high',fs=SR,output='sos'),r,axis=0)*np.exp(-t*6.9/(decay*.45))[:,None]
        ir=lo+.35*hi; ir[:int(.02*SR)]=0; ir*=np.minimum(1,t/.05)[:,None]; ir=sosfilt(butter(1,150,'high',fs=SR,output='sos'),ir,axis=0); ir/=np.sqrt((ir**2).sum(0))
        w=np.stack([fftconvolve(send[:,c],ir[:,c])[:L] for c in (0,1)],1)
        y=mix+w; f=int(SR*min(tail*.6,3)); y[-f:]*=np.linspace(1,0,f)[:,None]**1.5
        return y
def save(y,path,lufs=-18,q=2):
    y=y/np.abs(y).max()*.7; sf.write('/tmp/m/t%d.wav'%os.getpid()+'',y,SR)
    m=subprocess.run(['ffmpeg','-i','/tmp/m/t%d.wav'%os.getpid()+'','-af','ebur128=peak=true','-f','null','-'],capture_output=True,text=True).stderr
    I=float(re.findall(r'I:\s+(-?[\d.]+) LUFS',m)[-1]); pk=float(re.findall(r'Peak:\s+(-?[\d.]+) dBFS',m)[-1]); g=lufs-I
    subprocess.run(['ffmpeg','-loglevel','error','-y','-i','/tmp/m/t%d.wav'%os.getpid()+'','-af',f'volume={g}dB,alimiter=limit=0.84:attack=5:release=80:level=0','-ar','44100',*(['-c:a','libvorbis','-q:a',str(q)] if path.endswith('.ogg') else ['-b:a','192k']),path],check=True)
    print(path.split('/')[-1],round(len(y)/SR,1),'s',f'gain {g:+.1f} dB, peak after {pk+g:.1f}')
