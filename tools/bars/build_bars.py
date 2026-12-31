"""
Draws every boss bar and the marks of the helpers into assets/livingseasons/textures/gui/bars. Run it from the root of the repository.
One pixel here is one pixel of the game's interface. Each bar has a file of 256 x 256:
  y 0    the frame with the empty trough, 240 x 44, the trough at 29, 20
  y 44   the slim frame, for the second bar and those below it
  y 88   16 pictures of what flows in it, 182 x 5 each
  y 168  the light that a hit leaves behind, y 173 the crystal that closes the bar
  x 241  what is at the end of the filling, 1 x 5
Client: client/bars/BossBars.
"""
import math, os, random
import numpy as np
from PIL import Image, ImageDraw

W, H = 240, 44
X0, X1, Y0, Y1 = 29, 211, 20, 25  # the trough: 182 x 5, as in the game

def hexes(s): return [tuple(int(c[i:i+2], 16) for i in (0, 2, 4)) for c in s.split()]

# --- shapes ---
YY, XX = np.mgrid[0:H, 0:W] + 0.5
def stroke(pts, r0, r1=None):
    r1 = r0 if r1 is None else r1
    m = np.zeros((H, W), bool)
    # a smooth line through the points
    p = [np.array(q, float) for q in pts]
    if len(p) > 2:
        q = [2*p[0]-p[1]] + p + [2*p[-1]-p[-2]]; out = []
        for i in range(1, len(q)-2):
            for t in np.linspace(0, 1, 10, endpoint=False):
                a, b, c, d = q[i-1:i+3]
                out.append(.5*((2*b)+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t**3))
        p = out + [p[-1]]
    n = len(p)-1
    for i in range(n):
        a, b = p[i], p[i+1]; d = b-a; L = max(1e-6, d@d)
        t = np.clip(((XX-a[0])*d[0]+(YY-a[1])*d[1])/L, 0, 1)
        r = r0+(r1-r0)*(i+t)/n
        m |= np.hypot(XX-a[0]-t*d[0], YY-a[1]-t*d[1]) <= r
    return m
def poly(pts):
    im = Image.new('L', (W*4, H*4)); ImageDraw.Draw(im).polygon([(x*4, y*4) for x, y in pts], fill=255)
    return np.asarray(im.resize((W, H), Image.BOX)) > 118
def ell(cx, cy, rx, ry=None): return ((XX-cx)/rx)**2+((YY-cy)/(ry or rx))**2 <= 1
def rect(x0, y0, x1, y1): return (XX > x0) & (XX < x1) & (YY > y0) & (YY < y1)
def grow(m):
    g = m.copy(); g[1:] |= m[:-1]; g[:-1] |= m[1:]; g[:, 1:] |= m[:, :-1]; g[:, :-1] |= m[:, 1:]; return g
def dist(m):
    d = np.zeros((H, W)); c = m.copy()
    while c.any(): d += c; c = ~grow(~c)
    return d

class Art:
    def __init__(s): s.px = np.zeros((H, W, 4), np.uint8); s.rng = np.random.default_rng(7)
    def flat(s, m, c): s.px[m] = (*c, 255)
    def part(s, m, ramp, out=None, depth=3, noise=.25, bias=0):
        """A rounded piece, lit from above left. ramp goes from dark to light."""
        if out is not None: s.flat(grow(m) & ~m, out)
        h = np.minimum(dist(m), depth); h = (h+np.roll(h, 1, 0)+np.roll(h, -1, 0)+np.roll(h, 1, 1)+np.roll(h, -1, 1))/5
        gy, gx = np.gradient(h)
        l = .5+.42*(gx*.6+gy*1.0)+bias+(s.rng.random((H, W))-.5)*noise
        i = np.clip((l*len(ramp)).astype(int), 0, len(ramp)-1)
        s.px[m] = np.concatenate([np.array(ramp, np.uint8)[i], np.full((H, W, 1), 255, np.uint8)], 2)[m]
    def dot(s, pts, c):
        for x, y in pts: s.px[int(y), int(x)] = (*c, 255)
    def pic(s, x, y, rows, pal):
        for j, r in enumerate(rows):
            for i, ch in enumerate(r):
                if ch in pal: s.px[y+j, x+i] = (*pal[ch], 255)
    def mirror(s):
        left = s.px[:, :W//2]; m = left[:, ::-1]; r = s.px[:, W//2:]; k = m[..., 3] > 0; r[k] = m[k]

def rail(a, ramp, out, wob=0, seg=0, noise=.35, x0=X0-3, x1=X1+3, seed=1):
    """The frame above and below the trough."""
    rnd = random.Random(seed); m = rect(x0, Y0-3, x1, Y1+3)
    if wob:
        for x in range(x0+4, x1-4):
            if rnd.random() < wob: m[Y0-4, x] = True
            if rnd.random() < wob: m[Y1+3, x] = True
            if rnd.random() < wob*.6: m[Y0-3, x] = False
            if rnd.random() < wob*.6: m[Y1+2, x] = False
    a.part(m, ramp, out, 2, noise)
    if seg:
        for k, x in enumerate(range(x0+seg, x1, seg)):
            a.px[Y0-3:Y0-1, x] = (*ramp[0], 255); a.px[Y1+1:Y1+3, min(x+seg//2, x1-1)] = (*ramp[0], 255)
    a.px[Y0-1, X0-1:X1+1] = a.px[Y1, X0-1:X1+1] = (*out, 255)
    a.px[Y0-1:Y1+1, X0-1] = a.px[Y0-1:Y1+1, X1] = (*out, 255)

# --- what flows in the bar ---
def fill(kind, ramp, seed=3, t=0.0):
    """ramp: four colours from dark to light. Returns full and empty, 182 x 5."""
    r = np.random.default_rng(seed); w = X1-X0; x = np.arange(w); base = np.array([2.1, 2.6, 2.0, 1.4, .8])[:, None]+np.zeros((5, w))
    yy = np.arange(5)[:, None]
    def wave(f, p): return np.sin(x*f+p+t)
    if kind == 'lava':
        base += .9*np.sin(x*.21+t+yy*.9)*np.sin(x*.083-t+2+yy*.5)+.5*np.sin(x*.47-yy*1.3+t)
    elif kind == 'leaf':
        base += np.where((x+yy*2) % 8 < 2, .8, 0)-np.where((x-yy*2) % 8 == 5, .8, 0)
    elif kind == 'soul':
        base += 1.1*np.sin(x*.17+yy*.8+t)*np.sin(x*.05-t)+.4*np.sin(x*.6-yy+t)
    elif kind == 'ice':
        base += np.where((x+yy*3) % 23 < 5, .9, 0)-np.where((x-yy*2) % 17 == 3, 1., 0)
    elif kind == 'scale':
        base += np.where((x+(yy % 2)*3) % 6 == 0, -1.1, 0)+np.where((x+(yy % 2)*3) % 6 == 2, .6, 0)
    elif kind == 'gem':
        k = ((x+yy*2)//7) % 3; base += (k-1)*.8
    elif kind == 'cloth':
        base += .7*np.sin(x*.35+t)+np.where((x+yy) % 2 == 0, .15, 0)
    elif kind == 'metal':
        base += np.where((x+yy) % 26 < 3, 1, 0)
    base += (r.random(base.shape)-.5)*.35
    if kind not in ('lava', 'soul', 'cloth'): base += .8*(((x-yy*2-91*t/(2*math.pi)) % 91) < 7)  # a light runs along it
    c = np.array(ramp, float)[np.clip(np.round(base), 0, 3).astype(int)]
    e = np.array(ramp[0], float)*np.array([.32, .42, .48, .48, .55])[:, None, None]*(1+(r.random((5, w, 1))-.5)*.2)
    return c.astype(np.uint8), np.clip(e, 0, 255).astype(np.uint8)

BLOSSOM = ['.p.p.', 'pPwPp', '.wyw.', 'pPwPp', '.p.p.']
PINK = dict(zip('pPwy', hexes('d978a6 f7a8cb ffe3ef ffd75e')))
def flower(a, x, y): a.pic(x-2, y-2, BLOSSOM, PINK)
def leaf(a, x, y, d=1, c=hexes('3f7a2a 6fbf3f a5e86a')):
    a.dot([(x, y), (x+d, y)], c[1]); a.dot([(x+d, y-1)], c[2]); a.dot([(x, y+1)], c[0])

# --- the bosses ---
def thorn_stag(a):
    wood = hexes('2c1a0f 4a2e1a 6b4526 8b5e34 b0814c'); o = hexes('1a0f08')[0]
    rail(a, wood, o, .25)
    for p, r, q in [([(33, 27), (24, 29), (18, 28), (11, 33)], 2, .6), ([(24, 29), (20, 34), (21, 37)], 1.2, .5),
                    ([(24, 20), (22, 13), (24, 8)], 1.4, .5), ([(15, 17), (6, 15), (2, 17)], 1.4, .5), ([(12, 13), (15, 7), (15, 3)], 1.3, .5),
                    ([(34, 21), (23, 21), (13, 16), (8, 8), (8, 3)], 2.8, .8)]:
        a.part(stroke(p, r, q), wood, o)
    for x, y in [(8, 4), (3, 16), (24, 9), (16, 5)]: flower(a, x, y)
    for x, y, d in [(12, 19, -1), (19, 23, 1), (10, 10, -1), (17, 27, -1), (27, 17, 1), (40, 17, 1), (47, 28, 1), (61, 16, -1), (72, 28, -1), (88, 17, 1), (101, 28, 1), (112, 16, -1)]: leaf(a, x, y, d)
    flower(a, 53, 28); flower(a, 66, 17); a.mirror()
def cinder_giant(a):
    rock = hexes('120d0d 1f1817 2f2523 43342f 5c4840'); o = hexes('080505')[0]; g = hexes('c23a08 ff7a14 ffc23a fff0a0')
    for px, c in [([(4, 24), (2, 13), (6, 16), (7, 4), (12, 13), (15, 1), (19, 12), (24, 5), (25, 14), (31, 10), (32, 24)], g[0]),
                  ([(7, 24), (5, 18), (8, 19), (9, 9), (13, 16), (16, 6), (19, 16), (23, 10), (25, 18), (29, 15), (30, 24)], g[1]),
                  ([(10, 24), (11, 15), (14, 19), (16, 11), (19, 20), (23, 15), (26, 24)], g[2])]: a.flat(poly(px), c)
    rail(a, rock, o, .3, 0, .6)
    for p in [[(3, 21), (10, 17), (15, 20), (14, 28), (7, 32), (2, 28)], [(13, 19), (20, 16), (26, 19), (25, 29), (18, 33), (12, 29)], [(23, 18), (31, 15), (36, 18), (35, 27), (30, 31), (24, 28)]]:
        a.part(poly(p), rock, o, 3, .5)
    for c in [[(6, 20), (8, 23), (7, 26), (10, 29)], [(8, 23), (12, 24)], [(18, 18), (17, 22), (21, 25), (19, 30)], [(21, 25), (24, 24)], [(29, 17), (31, 21), (28, 25), (30, 29)]]:
        a.flat(stroke(c, .55), g[1])
    a.dot([(8, 23), (7, 25), (17, 22), (20, 25), (30, 21), (29, 24)], g[2])
    for x in (44, 66, 90, 109):
        a.dot([(x, 17), (x+1, 18), (x+2, 18)], g[1]); a.dot([(x+9, 26), (x+10, 27), (x+11, 26)], g[1]); a.dot([(x+1, 18), (x+10, 27)], g[2])
    a.mirror()
def hollow_reaper(a):
    """The Harvestwing: its tail of leaves at both ends, a pumpkin before it, and a woven rail with corn and wheat."""
    wick = hexes('3a1f0c 5f3715 8a5522 b57c36 dcae62'); o = hexes('1a0c05')[0]; gold = hexes('8a5a12 c8902a f0c050 ffe79a')
    for i, d in enumerate((-76, -56, -36, -16, 4, 24)):
        t = math.radians(d-90); c = (math.cos(t), math.sin(t)); at = lambda r, s=0: (29+c[0]*r-c[1]*s, 25+c[1]*r+c[0]*s)
        if d < -60: at = lambda r, s=0, c=c: (29+c[0]*r-c[1]*s, 26+c[1]*r+c[0]*s)
        L = 27 if d < -20 else 23
        f = poly([at(5, -1.5), at(L-7, -4.2), at(L-2, -3.2), at(L), at(L-2, 3.2), at(L-7, 4.2), at(5, 1.5)])
        a.part(f, hexes('6d1f0a 9c3310 c9521a ec7d28') if i % 2 == 0 else hexes('8a4a0c b86c14 e09a26 f7c653'), o, 2, .3)
        far = np.hypot(XX-29, YY-25)
        a.flat(f & (far > L-7) & (far < L-5), hexes('3c1408')[0]); a.flat(f & (far > L-3.2), hexes('ffe3a0')[0]); a.flat(stroke([at(6), at(L-7)], .5) & f, wick[0])
    rail(a, wick, o, .15, 0, .3)
    for x in range(40, 121):  # woven
        if (x//3) % 2: a.px[Y0-3, x, :3] = wick[4]; a.px[Y1+1, x, :3] = wick[1]
        else: a.px[Y0-2, x, :3] = wick[1]; a.px[Y1+2, x, :3] = wick[4]
    for x, y, d in [(46, 28, 1), (72, 16, 1), (98, 28, -1)]:  # corn
        a.part(ell(x+3, y+.5, 5, 2.1), gold, o, 2, .5); a.dot([(x+k, y+(k % 2)) for k in range(0, 7, 2)], hexes('b8780a')[0])
        leaf(a, x-3 if d > 0 else x+8, y, -d); leaf(a, x-2 if d > 0 else x+7, y+1, -d)
    for x, y in [(58, 17), (86, 28), (110, 17)]: a.dot([(x, y), (x+1, y)], hexes('cf5a18')[0]); a.dot([(x+1, y-1)], hexes('ff9d35')[0]); a.dot([(x, y+1)], hexes('8a2f10')[0])
    p = hexes('8a3208 c4560e ee7c18 ffa63a ffcb70')
    a.part(ell(22.5, 29.5, 8.5, 7.2), p, o, 4, .15)
    for k in (-1, 0, 1): a.flat((abs((XX-22.5)-k*4.4*np.sqrt(np.clip(1-((YY-29.5)/7.2)**2, 0, 1))) < .55) & ell(22.5, 29.5, 7.6, 6.4), p[0 if k else 1])
    a.part(stroke([(22.5, 23), (23, 20.5), (25, 19)], 1.3, .9), hexes('2f5a24 4f8a34 86c050'), o, 1, .1); leaf(a, 18, 22, -1); leaf(a, 17, 23, -1); leaf(a, 27, 23, 1)
    for s in (0, 1, 2):  # wheat
        x0, x1, y1 = 31+s*2, 34+s*3, 37-s*1.6
        a.flat(stroke([(28, 30), (x0, 33), (x1, y1)], .5), gold[1]); a.dot([(x1, y1), (x1-1, y1-1.5), (x1+1, y1+1), (x1-2, y1-.5)], gold[2]); a.dot([(x1+1, y1-1)], gold[3])
    a.mirror()
def frost_matriarch(a):
    ice = hexes('2f5f94 4f8fc8 7fbdea b5e2fa f2fdff'); o = hexes('173354')[0]; fur = hexes('1f2c52 2e4070 41588f 5a74ac 7d97c8'); tusk = hexes('6b93b8 9cc3de c9e6f3 eaf8fd ffffff')
    for x, n in [(37, 5), (43, 8), (48, 4), (56, 6), (63, 9), (70, 4), (80, 6), (87, 3), (95, 8), (103, 5), (111, 7), (117, 10)]:
        a.part(poly([(x-1.6, 27), (x+2.6, 27), (x+.6, 28+n)]), ice, o, 2, .1)
    rail(a, ice, o, .2, 0, .3)
    a.part(poly([(20, 14), (25, 10), (30, 13), (36, 15), (37, 28), (33, 35), (30, 30), (27, 37), (24, 31), (20, 34), (18, 26)]), fur, o, 3, .5)
    for p in [[(23, 13), (22, 6), (26, 11)], [(27, 12), (28, 3), (31, 12)], [(32, 13), (35, 7), (36, 15)]]: a.part(poly(p), ice, o, 2, .1)
    a.part(stroke([(25, 26), (17, 32), (8, 30), (3, 21), (5, 11)], 3.3, .8), tusk, o, 3, .1)
    a.flat(rect(27, 19, 31, 21), hexes('dffaff')[0]); a.dot([(27, 20)], ice[1])
    a.mirror()
def shield(a, x, y, face, emblem, ec, rim, o):
    m = poly([(x-6, y-7), (x, y-8.5), (x+6, y-7), (x+6, y+2), (x, y+9), (x-6, y+2)]); a.part(m, rim, o, 2, .1)
    i = poly([(x-4, y-5), (x, y-6.4), (x+4, y-5), (x+4, y+1), (x, y+6.4), (x-4, y+1)]); a.part(i, face, None, 3, .15)
    a.pic(int(x)-3, int(y)-4, emblem, {'#': ec})
THORN = ['...#...', '.#.#.#.', '..###..', '...#...', '.#.#.#.', '..###..', '...#...']
FLAME = ['...#...', '..##...', '..###..', '.##.##.', '.#..##.', '.##.#..', '..###..']
LEAF = ['..###..', '.#...#.', '#.#.#.#', '#..#..#', '.#...#.', '..#.#..', '...#...']
FLAKE = ['...#...', '#..#..#', '.#.#.#.', '..###..', '.#.#.#.', '#..#..#', '...#...']
STONE = hexes('25272b 3a3d42 53575d 6f747a 92979c'); STO = hexes('121316')[0]
def keeper_thorn(a):
    mossy = hexes('252b22 3a4434 535e49 6e7a5e 90a07a'); wood = hexes('2c1a0f 4a2e1a 6b4526 8b5e34 b0814c'); g = hexes('1c4416 2f6e22 4fa032 86d850')
    for x, h in [(12, 8), (17, 3), (22, 1), (27, 3), (32, 8)]: a.part(poly([(x-2, 20), (x-2, h+3), (x, h), (x+2, h+3), (x+2, 20)]), wood, hexes('150c06')[0], 2, .3)
    rail(a, mossy, STO, 0, 12, .6)
    a.part(stroke([(24, 30), (13, 33), (4, 29), (4, 21), (9, 18), (12, 22)], 1.4, 1), g, hexes('0d220a')[0], 2, .2); a.part(poly([(9, 21), (15, 20), (12, 27)]), hexes('5a6160 8a9391 c4cccb'), STO, 1, .1)
    a.part(rect(13, 15, 31, 30), mossy, STO, 2, .6); shield(a, 22.5, 22, g[:3], THORN, hexes('c8ff8a')[0], wood[1:], hexes('150c06')[0])
    for x, y, d in [(14, 16, -1), (30, 28, 1), (38, 17, 1), (39, 18, 1), (52, 28, -1), (53, 29, -1), (54, 30, 1), (74, 17, 1), (92, 28, 1), (93, 29, 1), (110, 17, -1)]: leaf(a, x, y, d)
    a.mirror()
def keeper_cinder(a):
    iron = hexes('17161a 26252b 3a3940 55545c 7d7c85'); o = hexes('0a090b')[0]; cop = hexes('5a2512 8a3d1f b85c33 dd8453 f7b58a'); g = hexes('d2420a ff8c1a ffd257 fff3b0')
    rail(a, iron, o, 0, 16, .2)
    a.part(rect(28, 16, 37, 29), cop, o, 2, .15)
    m = poly([(6, 8), (9, 5), (22, 5), (26, 9), (26, 35), (22, 39), (9, 39), (6, 35)]); a.part(m, iron, o, 4, .3)
    a.part(rect(5, 12, 27, 16), cop, o, 2, .15); a.part(rect(5, 28, 27, 32), cop, o, 2, .15)
    e = poly([(6, 8), (9, 5), (22, 5), (26, 9), (26, 10), (6, 10)]); a.flat(e, g[1]); a.flat(rect(10, 5, 21, 7), g[2])
    e = poly([(6, 36), (9, 39), (22, 39), (26, 36), (26, 34), (6, 34)]); a.flat(e, g[0]); a.flat(rect(10, 36, 21, 38), g[1])
    a.pic(13, 19, FLAME, {'#': g[1]}); a.dot([(16, 19), (15, 20), (16, 21)], g[2])
    for x in range(40, 121, 16): a.dot([(x, 18), (x, 26)], cop[3]); a.dot([(x+1, 18), (x+1, 26)], cop[1])
    a.mirror()
def keeper_hollow(a):
    wood = hexes('151016 241b25 362a37 4e3f4f 6d5b6c'); o = hexes('08050a')[0]; s = hexes('4b1d78 8a3fd1 c78bff f5e6ff'); iron = hexes('1c1a22 302d39 4b4757 6e6a7c 9b97a8')
    rail(a, wood, o, .12, 0, .5)
    a.part(stroke([(36, 22), (28, 20), (24, 11), (17, 5), (11, 7), (12, 12)], 2.2, 1), wood, o)
    a.dot([(12, 12), (12, 13), (12, 14)], iron[4])
    a.part(poly([(12.5, 13), (18, 18), (7, 18)]), iron, o, 2, .1); a.part(rect(6, 18, 19, 33), iron, o, 2, .1)
    a.flat(rect(8, 19, 17, 31), s[0]); a.flat(ell(12.5, 25.5, 4, 5.4), s[1]); a.flat(ell(12.5, 26, 2.6, 4), s[2]); a.flat(ell(12.5, 27, 1.4, 2.4), s[3])
    a.px[19:31, 10] = (*iron[2], 255); a.px[19:31, 14] = (*iron[2], 255); a.part(rect(8, 34, 17, 36), iron, o, 1, .1)
    for x, y in [(25, 28), (22, 33), (28, 34), (4, 14), (21, 14)]: a.dot([(x, y)], s[1]); a.dot([(x, y-1)], s[2])
    for x in (46, 64):  # small lanterns under the bar
        a.dot([(x, 28), (x, 29)], iron[3]); a.flat(rect(x-1, 30, x+2, 34), s[1]); a.dot([(x, 31), (x, 32)], s[3]); a.dot([(x-1, 30), (x, 30), (x+1, 30), (x-1, 34), (x, 34), (x+1, 34)], iron[1])
    a.mirror()
def keeper_frost(a):
    br = hexes('1d3350 2f5078 47719e 6795c0 9cc4e2'); o = hexes('0e1a2b')[0]; horn = hexes('3c4a5e 6d8199 a3b9cc d6e6ef ffffff'); sil = hexes('3d5a72 6f9ab5 a8d4e6 e6fbff')
    rail(a, br, o, 0, 12, .4)
    a.part(stroke([(36, 27), (27, 31), (17, 29), (12, 20), (11, 11)], 2.2, 5.2), horn, o, 4, .12)
    a.part(ell(11, 8, 8, 3.6), sil, o, 2, .1); a.flat(ell(11, 8, 5.6, 1.9), hexes('0c1626')[0]); a.flat(ell(11, 8.7, 4, 1), hexes('5fd0ff')[0])
    for p in ([(19, 25), (14, 31)], [(28, 27), (27, 35)]): a.part(stroke(p, 1.1), sil, o, 1, .1)
    for x, y in [(5, 2), (11, 1), (17, 2), (8, 4), (14, 4)]: a.dot([(x, y)], hexes('dffaff')[0])
    a.part(ell(31, 20, 5.5), br, o); a.pic(28, 17, FLAKE, {'#': hexes('e6fbff')[0]})
    for x in range(44, 121, 12): a.px[28:28+(3 if x % 24 else 5), x] = (*sil[2], 255); a.px[28, x+1] = (*sil[1], 255)
    a.mirror()
def keeper_closed(a):
    gold = hexes('4a2f0a 80560f b98521 e6b93f ffeb95'); o = hexes('1d1203')[0]; dark = hexes('17161a 25232a 37343d 4d4954 6a6572')
    rail(a, dark, o, 0, 14, .4)
    a.px[Y0-3, X0-2:X1+2] = (*gold[3], 255); a.px[Y1+2, X0-2:X1+2] = (*gold[1], 255)
    # the whole bar is a key: a ring on the left ...
    ring = ell(13, 22.5, 12.5) & ~ell(13, 22.5, 6.6); a.part(ring, gold, o, 3, .1); a.flat(grow(ell(13, 22.5, 6.6)) & ~ell(13, 22.5, 6.6) & ring, o)
    a.part(poly([(13, 17), (18, 22.5), (13, 28), (8, 22.5)]), hexes('1b6f78 35b8c0 7cecec e2ffff'), o, 2, .1)
    for x, y, c in [(13, 12, '9cff6a'), (3, 22, 'ff9a3a'), (22, 22, 'c78bff'), (13, 32, '8fdcff')]: a.flat(rect(x-1, y-1, x+2, y+2), hexes(c)[0]); a.dot([(x-1, y-1)], (255, 255, 255))
    a.part(rect(26, 15, 32, 30), gold, o, 2, .1)
    # ... and its teeth on the right
    a.part(rect(208, 15, 213, 30), gold, o, 2, .1); a.part(rect(213, 19, 237, 26), gold, o, 3, .1)
    for x, w, h in [(217, 5, 37), (225, 4, 33), (232, 5, 38)]: a.part(rect(x, 25, x+w, h), gold, o, 2, .1)
    a.part(rect(217, 25, 237, 27), gold[1:4], None, 1, .1)
    for x, c in [(42, '9cff6a'), (58, 'ff9a3a'), (181, 'c78bff'), (197, '8fdcff')]:  # the four seals
        a.part(ell(x+.5, 27.5, 4), gold, o, 2, .1); a.flat(ell(x+.5, 27.5, 2), hexes(c)[0])
def wing(a, bone, skin, o, tips, root, wrist):
    pts = [root]+[tips[0]]
    for i in range(len(tips)-1):
        mx = (tips[i][0]+tips[i+1][0])/2; my = (tips[i][1]+tips[i+1][1])/2; k = .3
        pts += [(mx+(wrist[0]-mx)*k, my+(wrist[1]-my)*k), tips[i+1]]
    a.part(poly([wrist]+pts[1:]+[root]), skin, o, 4, .2)
    for t in tips: a.part(stroke([wrist, t], 1, .5), bone, None, 1, .1)
    a.part(stroke([root, wrist], 1.8, 1.4), bone, o, 2, .1)
KINDS = {'void': 'b45cff', 'ember': 'ff6a22', 'frost': '7fd4ff', 'bloom': 'ff8ec4', 'sun': 'ffd23e', 'soul': '4fe0b0', 'tide': '1cc4ff', 'alpha': 'f4ead2'}
def tones(c, ks): return [tuple(int(min(255, v*k+(max(0, k-1)*120))) for v in c) for k in ks]
def elder_dragon(a, kind='void'):
    c = hexes(KINDS[kind])[0]; o = hexes('0b0810')[0]; body = hexes('17131d 262030 3a3247 54496a 7a6d94'); skin = tones(c, (.25, .4, .55, .75))
    rail(a, body, o, 0, 0, .2)
    for x in range(X0, X1, 4): a.dot([(x, 18), (x+2, 26)], body[0]); a.dot([(x+1, 17), (x+3, 26)], body[4])
    wing(a, body[2:], skin, o, [(1, 11), (1, 22), (6, 31), (15, 36)], (31, 25), (18, 5))
    a.part(poly([(17, 6), (15, 1), (20, 4)]), body[1:], o, 1, .1)
    a.part(poly([(24, 24), (28, 15), (36, 16), (38, 22.5), (36, 29), (28, 30)]), body, o, 3, .2)
    a.part(poly([(31, 18), (34, 22.5), (31, 27), (28, 22.5)]), tones(c, (.6, .9, 1.2)), o, 1, 0)
    a.mirror()
    # the eye of the dragon below the middle
    a.part(poly([(105, 29), (111, 26), (129, 26), (135, 29), (127, 36), (120, 38), (113, 36)]), body, o, 3, .1)
    a.flat(poly([(108, 30), (114, 27.6), (126, 27.6), (132, 30), (126, 34), (114, 34)]), c); a.flat(rect(119, 28, 121, 34), o); a.dot([(115, 29), (116, 29)], (255, 255, 255))
    a.px[Y1, X0:X1] = (*o, 255)
def ender_dragon(a):
    ob = hexes('0a0810 15111d 221b30 352a4a 57467a'); o = hexes('030205')[0]; pk = hexes('8a2f9c d65ce0 ffa8f5 ffffff'); eye = hexes('e079fa')[0]
    rail(a, ob, o, .15, 0, .5)
    # the head looks outwards
    a.part(poly([(37, 13), (27, 12), (19, 14), (17, 18), (4, 20), (2, 25), (17, 27), (24, 29), (37, 30)]), ob, o, 4, .35)
    a.part(poly([(20, 29), (6, 28), (4, 31), (18, 34), (30, 32), (32, 28)]), ob, o, 2, .3)
    for x in (7, 11, 15): a.dot([(x, 27), (x, 28)], hexes('cfc4dc')[0])
    for p in ([(24, 13), (27, 7), (33, 4)], [(31, 13), (35, 9), (40, 8)]): a.part(stroke(p, 1.6, .6), hexes('4a4356 7d7489 b5adc0'), o, 1, .1)
    a.flat(rect(18, 17, 24, 20), pk[0]); a.flat(rect(19, 17, 23, 19), eye); a.dot([(19, 17)], pk[3]); a.dot([(5, 21), (6, 21)], ob[4])
    a.mirror()
    a.px[Y1, X0:X1] = (*o, 255)
def crystal_colossus(a):
    st = hexes('1a1826 2a2740 3f3a5e 5b5486 8a80b8'); o = hexes('0d0b18')[0]; cy = hexes('1c5f7c 2f9fc0 6fdcf0 c2fbff ffffff'); vi = hexes('4c2f94 7a55d6 a98bff d9caff ffffff')
    rail(a, st, o, .25, 0, .5)
    def shard(x, y, ang, L, w, r):
        d = np.array([math.cos(ang), math.sin(ang)]); n = np.array([-d[1], d[0]]); p = np.array([x, y]); e = p+d*L; s = p+d*L*.72
        a.part(poly([p+n*w*.7, s+n*w, e, s-n*w, p-n*w*.7]), r, o, 1, 0)
        a.flat(poly([p, s, e, s+n*w*.95, p+n*w*.6]), r[1]); a.flat(poly([p, s, e, s-n*w*.95, p-n*w*.6]), r[3] if d[1] < .3 else r[2]); a.flat(stroke([p, s], .35), r[2])
    for ang, L, w, r in [(-1.9, 20, 3.2, vi), (2.2, 18, 3, vi), (-2.45, 25, 3.6, cy), (2.7, 24, 3.2, cy), (3.18, 28, 3.6, vi)]: shard(30, 22.5, ang, L, w, r)
    a.part(poly([(26, 16), (35, 14), (39, 22), (36, 30), (27, 30), (23, 23)]), st, o, 3, .4); a.flat(poly([(31, 18), (35, 22.5), (31, 27), (27, 22.5)]), cy[2]); a.flat(poly([(31, 18), (31, 27), (27, 22.5)]), cy[3])
    for x, y, u, r in [(50, 18, 1, cy), (56, 18, 1, vi), (46, 27, 0, vi), (64, 27, 0, cy), (69, 27, 0, vi)]: shard(x, y, -math.pi/2+.25 if u else math.pi/2-.2, 7 if x % 2 else 5, 1.7, r)
    a.mirror()
CLANS = {'thorn': ('2f6e22 4fa032 86d850', THORN, 'e6ffc4'), 'cinder': ('a8430c e07018 ffa63a', FLAME, 'fff0a8'), 'hollow': ('4b1d78 7a35bd a862f0', LEAF, 'f0dcff'), 'frost': ('2b6fa8 4fa3dc 93d4f7', FLAKE, 'ffffff')}
def army(a, clan='thorn', lord=False):
    wood = hexes('2a1c12 452f1e 63452c 85603d ac8256'); o = hexes('150d07')[0]; iron = hexes('24262b 42464d 6b7079 9aa0a9 d3d8de'); gold = hexes('5c3a0c 96671a cf9a30 f7d264 fff2ae'); c, em, ec = CLANS[clan]; c = hexes(c)
    trim = gold if lord else iron
    rail(a, iron if lord else wood, o, 0 if lord else .12, 0, .4)
    a.part(rect(4, 17, 34, 21), wood, o, 2, .3); a.part(poly([(7, 13.5), (0, 19), (7, 24.5), (9, 19)]), trim, o, 2, .1)
    a.part(poly([(11, 20), (26, 20), (26, 36), (22, 33.5), (18.5, 38), (15, 33.5), (11, 36)]), c, o, 3, .2); a.part(rect(10, 18, 27, 21), trim, o, 1, .1)
    a.pic(15, 23, em, {'#': hexes(ec)[0]})
    for x in (44, 80): a.part(rect(x, 16, x+3, 29), trim if lord else hexes('6b5a3a 9c8656 c8b27c'), o, 1, .2)
    if lord:
        for x in range(50, 64, 7):
            a.part(poly([(x-1.8, 28), (x+.5, 33), (x+2.8, 28)]), iron, o, 1, .1)
        a.part(poly([(12, 15), (11, 8), (15, 4), (22, 4), (26, 8), (25, 15), (22, 18), (15, 18)]), hexes('7d7565 aba28c d8d0b8 f5f0dd'), o, 3, .1)
        a.flat(rect(13, 9, 17, 13), o); a.flat(rect(20, 9, 24, 13), o); a.dot([(15, 11), (21, 11)], c[2]); a.dot([(18, 14), (16, 16), (18, 16), (20, 16)], o)
        for s in (-1, 1): a.part(stroke([(18.5+s*6, 6), (18.5+s*11, 5), (18.5+s*12, 0.5)], 1.7, .5), gold, o, 2, .1)
    a.mirror()

BARS = {  # name, art, what flows, its colours, colour of the name
 'thorn_stag': ('Thorn Stag', thorn_stag, 'leaf', '2f6b1e 57a532 8fe05a d8ffa0', 'c9f7a0'),
 'cinder_giant': ('Cinder Giant', cinder_giant, 'lava', '8c1c06 e0480c ff961e ffe27a', 'ffc477'),
 'hollow_reaper': ('Harvestwing', hollow_reaper, 'leaf', '8a2f0a d05f12 f7a92c ffe99c', 'ffd27a'),
 'frost_matriarch': ('Frost Matriarch', frost_matriarch, 'ice', '2a64a8 4f9fe0 86cdf3 f0fcff', 'd5f3ff'),
 'keeper_thorn': ('Bramble Knight', keeper_thorn, 'leaf', '1f5a1a 3f8a2a 6cc53f b6f57a', 'c3e8a0'),
 'keeper_cinder': ('Last Smith', keeper_cinder, 'metal', '9a2c08 e8620e ffa52a fff0a0', 'ffcf8a'),
 'keeper_hollow': ('Lantern Bearer', keeper_hollow, 'soul', '43206b 7c43bd b883f5 f0dcff', 'dcc2ff'),
 'keeper_frost': ('Horn Blower', keeper_frost, 'ice', '1f5d86 3a94c0 6fd0ea e0fbff', 'c5ecff'),
 'keeper_closed': ('Waymaker', keeper_closed, 'gem', '1b6f78 2f9fa8 5fdcdc d2ffff', 'ffe38a'),
 'elder_dragon': ('Elder Dragon', elder_dragon, 'scale', None, None),
 'ender_dragon': ('Ender Dragon', ender_dragon, 'scale', '5a1470 9a2fb8 d65ce0 ffb8f8', 'eeb0ff'),
 'crystal_colossus': ('Crystal Colossus', crystal_colossus, 'gem', '2470a0 3fa8d8 7fe0f5 e8feff', 'bff4ff'),
 'army': ('', army, 'cloth', None, None), 'warlord': ('', army, 'cloth', None, None)}

# --- the marks of the helpers, one each below the bar ---
MARKS = {
 'flower': (['..p.p..', '.pPpPp.', 'pPwywPp', '.pwywp.', 'pPwywPp', '.pPpPp.', '..pgp..'], 'p d978a6 P f7a8cb w ffe3ef y ffd75e g 6fbf3f'),
 'turkey': (['.r.o.r.', 'rororor', 'orobbro', '.obbbyy', '.bbbbR.', '..bbb..', '..y.y..'], 'r b8431a o f2a03f b 8a5a34 y ffd257 R e0322a'),
 'guard': (['..ccc..', '.cCCCc.', 'cCkkkCc', 'cCekeCc', 'cCkkkCc', '.ccccc.', 'cc.c.cc'], 'k 141018'),
 'captain': (['.......', 'i.kkk.i', 'ikkkkki', '.kekek.', '.kkkkk.', '..CCC..', '.CCCCC.'], 'k 3b3036 i c4c8ce'),
 'shard': (['...w...', '..wa...', '.wwab..', '.wabb..', '.wabbd.', '..abd..', '...d...'], 'w e8feff a 7fe0f5 b 3fa8d8 d 7a55d6'),
 'crystal': (['...P...', '..PwP..', '.PwppP.', 'PwppppP', '.PppqP.', '..PqP..', '...P...'], 'P ffa8f5 w ffffff p d65ce0 q 8a2f9c'),
 'phantom': (['.......', '.......', 'ss.s.ss', 'dssssds', '.dgsgd.', '..ddd..', '.......'], 's 6f86c8 d 43538f g b6ff5a'),
 'raider': (['.......', '..kkk..', '.kkkkk.', '.kekek.', '.kkkkk.', '..CCC..', '.CCCCC.'], 'k 3b3036'),
 'lord': (['h..h..h', 'hhhhhhh', '.kkkkk.', '.kekek.', '.kkkkk.', '..CCC..', '.CCCCC.'], 'k 3b3036 h f7d264'),
}
def mark(im, kind, x, y, on=True, col=None):
    rows, pal = MARKS[kind]; p = pal.split(); pal = {p[i]: hexes(p[i+1])[0] for i in range(0, len(p), 2)}
    if col: pal.update({'C': hexes(col)[0], 'c': tuple(v*6//10 for v in hexes(col)[0]), 'e': tuple(min(255, v+110) for v in hexes(col)[0])})
    m = {(i, j) for j, r in enumerate(rows) for i, ch in enumerate(r) if ch != '.'}; q = im.load()
    for i, j in m:
        for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (i+a, j+b) not in m: q[x+i+a, y+j+b] = (12, 9, 14, 255)
    for i, j in m:
        c = pal[rows[j][i]]; q[x+i, y+j] = (*c, 255) if on else (*(int(34+sum(c)/3*.1),)*3, 255)
def shell(im):
    """Nothing hurts it while its helpers stand: crystal closes over the bar."""
    r = random.Random(4); q = im.load(); cols = hexes('8fb8d0 b9dcea e8fbff 6f8fc0')
    for x in range(X0, X1):
        for y in range(Y0, Y1):
            k = ((x+y*2)//9+(x-y*3)//13) % 4; c = cols[k]; b = q[x, y]; t = .72 if k != 2 else .9
            q[x, y] = (*(int(c[i]*t+b[i]*(1-t)) for i in range(3)), 255)

OUT = 'src/main/resources/assets/livingseasons/textures/gui/bars/'
def save(name, key, **kw):
    label, art, kind, ramp, _ = BARS[key]; a = Art()
    if key == 'elder_dragon': ramp = tones(hexes(KINDS[kw['kind']])[0], (.45, .72, 1, 1.35))
    elif key in ('army', 'warlord'): c = hexes(CLANS[kw['clan']][0]); ramp = [tuple(v*6//10 for v in c[0])]+c; kw['lord'] = key == 'warlord'
    else: ramp = hexes(ramp)
    art(a, **kw); n = {'army': 10, 'warlord': 10, 'keeper_closed': 12}.get(key, 6)
    def notch(p):
        for k in range(1, n): p[:, round(182*k/n), :3] = (p[:, round(182*k/n), :3]*.55).astype(np.uint8)
        return p
    out = np.zeros((256, 256, 4), np.uint8); a.px[Y0:Y1, X0:X1, 3] = 255; a.px[Y0:Y1, X0:X1, :3] = notch(fill(kind, ramp)[1])
    out[:H, :W] = a.px; out[H+Y0-4:H+Y1+4, X0-14:X1+14] = a.px[Y0-4:Y1+4, X0-14:X1+14]
    if key == 'elder_dragon': out[H+Y1:H+Y1+4, 100:140] = out[H+Y1:H+Y1+4, 60:100]  # without half an eye
    for f in range(16): out[88+f*5:93+f*5, :182, :3] = notch(fill(kind, ramp, t=f*math.pi/8)[0])
    out[168:173, :182, :3] = (np.array([255, 244, 214])*np.array([.8, 1, .9, .75, .6])[:, None, None]).astype(np.uint8)
    out[88:178, :182, 3] = 255; out[0:5, 241] = (*ramp[3], 255)
    if key in ('crystal_colossus', 'ender_dragon'):
        a.px[Y0:Y1, X0:X1, :3] = fill(kind, ramp)[0]; im = Image.fromarray(a.px).copy(); shell(im); out[173:178, :182] = notch(np.asarray(im)[Y0:Y1, X0:X1].copy())
    Image.fromarray(out).save(OUT+name+'.png', optimize=True)

def rainbow():
    """The last stage of the elder dragon has the breath of all seven kinds, so its bar is made of theirs."""
    kinds = [np.asarray(Image.open(OUT+'elder_dragon_'+k+'.png')) for k in ('ember', 'sun', 'soul', 'tide', 'frost', 'void', 'bloom')]; out = kinds[0].copy()
    yy, xx = np.mgrid[0:256, 0:256]; k = np.where((yy < H*2) & (yy % H > 25) & (abs(xx-120) < 30), np.clip((xx-104)//5, 0, 6), np.clip((yy % H)//5, 0, 6))
    f = (yy-88)//5; flow = (yy >= 88) & (yy < 168); k = np.where(flow, ((xx-f*182//16) % 182)//26, k)
    for i in range(7): out[k == i] = kinds[i][k == i]
    Image.fromarray(out).save(OUT+'elder_dragon_alpha.png', optimize=True)

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for key in BARS:
        if key == 'elder_dragon': [save('elder_dragon_'+k, key, kind=k) for k in KINDS if k != 'alpha']; rainbow()
        elif key in ('army', 'warlord'): [save(key+'_'+c, key, clan=c) for c in CLANS]
        else: save(key, key)
    # The marks: one column each in the order of helpers/Helper, alive above and fallen below.
    house = {'thorn': '4fa032', 'cinder': 'ff8c1a', 'hollow': 'a862f0', 'frost': '5fd0ff', 'closed': 'f7d264'}
    columns = [(k, None) for k in ('flower', 'turkey', 'shard', 'crystal', 'phantom')]+[('guard', c) for c in house.values()]
    columns += [(k, c) for k in ('raider', 'captain', 'lord') for c in list(house.values())[:4]]
    sheet = Image.new('RGBA', (256, 32))
    for i, (k, c) in enumerate(columns): mark(sheet, k, i*10+1, 1, True, c); mark(sheet, k, i*10+1, 11, False, c)
    sheet.save(OUT+'marks.png', optimize=True)
