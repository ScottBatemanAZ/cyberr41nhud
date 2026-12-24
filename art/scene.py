"""Neo-Seattle from a wet rooftop parking deck: the scene behind CyberR41nHUD.

  python scene.py <pass> [percent] [samples]

Each light the TV animates on its own (a sign, the headlights, lightning...) is one pass, rendered
with every other light off. Light adds up, so the app can dim one and its reflections dim with it.
Lay things out in screen pixels of the 1920x1080 design with at(px, py, distance).
"""
import json, math, os, random, sys
import bpy, bmesh
from mathutils import Matrix, Vector

PASS = sys.argv[1]
PCT = int(sys.argv[2]) if len(sys.argv) > 2 else 100
SAMPLES = int(sys.argv[3]) if len(sys.argv) > 3 else 256
WORK = os.environ.get('CYBER_WORK', 'D:/tools/cyber-render')
HERE = os.path.dirname(os.path.abspath(__file__))
F, HORIZON, EYE = 1920 * 28 / 36, 680, 2.6
R = random.Random(41)

VIOLET, MAGENTA, CYAN, AMBER = (.36, .06, 1), (1, .03, .55), (.02, .72, 1), (1, .42, .03)
ICE, RED, SODIUM, WHITE = (.55, .72, 1), (1, .02, .03), (1, .5, .2), (1, .93, .85)


def at(px, py, d):
    return Vector(((px - 960) / F * d, d, EYE + (HORIZON - py) / F * d))


bpy.ops.wm.read_factory_settings(use_empty=True)
S = bpy.context.scene
COL = S.collection

# ---------------------------------------------------------------- materials
class Nodes:
    def __init__(self, name):
        self.m = bpy.data.materials.new(name)
        self.m.use_nodes = True
        self.t = self.m.node_tree
        self.b = next(n for n in self.t.nodes if n.type == 'BSDF_PRINCIPLED')

    def add(self, kind, **props):
        n = self.t.nodes.new('ShaderNode' + kind)
        for k, v in props.items():
            setattr(n, k, v)
        return n

    def link(self, a, b):
        self.t.links.new(a, b)

    def math(self, op, a, b=None, c=None):
        n = self.add('Math', operation=op)
        for i, v in enumerate((a, b, c)):
            if v is None: continue
            if isinstance(v, (int, float)): n.inputs[i].default_value = v
            else: self.link(v, n.inputs[i])
        return n.outputs[0]

    def ramp(self, src, stops):
        n = self.add('ValToRGB')
        e = n.color_ramp.elements
        while len(e) < len(stops): e.new(.5)
        for el, (pos, col) in zip(e, stops):
            el.position = pos
            el.color = (*col, 1) if isinstance(col, tuple) else (col, col, col, 1)
        self.link(src, n.inputs[0])
        return n.outputs[0]

    def set(self, **kw):
        for k, v in kw.items():
            s = self.b.inputs[k.replace('_', ' ')]
            if hasattr(v, 'links') or isinstance(v, bpy.types.NodeSocket): self.link(v, s)
            else: s.default_value = (*v, 1) if isinstance(v, tuple) and len(v) == 3 else v
        return self.m


def surface(name, col, rough=.5, metal=0., coat=0.):
    return Nodes(name).set(Base_Color=col, Roughness=rough, Metallic=metal, Coat_Weight=coat, Coat_Roughness=.04)


def light(name, group, col, power):
    on = PASS == group or (PASS == 'day' and group == 'base')
    return Nodes(name).set(Base_Color=(.02, .02, .02), Roughness=.3, Emission_Color=col,
                           Emission_Strength=power * (.25 if PASS == 'day' else 1) if on else 0.)


def facade(name, lit, cell=(1.7, 3.3), power=2.2, tint=(.030, .029, .036), warm=.45, rough=.32):
    """Window grid from world position: some floors busy, most dark, no two rooms alike."""
    n = Nodes(name)
    geo = n.add('NewGeometry')
    pos, nor = n.add('SeparateXYZ'), n.add('SeparateXYZ')
    n.link(geo.outputs['Position'], pos.inputs[0]); n.link(geo.outputs['Normal'], nor.inputs[0])
    front = n.math('GREATER_THAN', n.math('ABSOLUTE', nor.outputs[1]), .5)
    wall = n.math('LESS_THAN', n.math('ABSOLUTE', nor.outputs[2]), .5)
    u = n.math('ADD', n.math('MULTIPLY', pos.outputs[0], front),
               n.math('MULTIPLY', pos.outputs[1], n.math('SUBTRACT', 1, front)))
    u, v = n.math('DIVIDE', u, cell[0]), n.math('DIVIDE', pos.outputs[2], cell[1])
    fu, fv, iu, iv = n.math('FRACT', u), n.math('FRACT', v), n.math('FLOOR', u), n.math('FLOOR', v)
    inside = lambda x, a, b: n.math('MULTIPLY', n.math('GREATER_THAN', x, a), n.math('LESS_THAN', x, b))
    pane = n.math('MULTIPLY', n.math('MULTIPLY', inside(fu, .1, .9), inside(fv, .24, .86)), wall)
    obj = n.add('ObjectInfo').outputs['Random']

    def noise(x, y, k):
        c = n.add('CombineXYZ')
        for i, s in enumerate((x, y, n.math('ADD', n.math('MULTIPLY', obj, 91.7), k))):
            if isinstance(s, (int, float)): c.inputs[i].default_value = s
            else: n.link(s, c.inputs[i])
        w = n.add('TexWhiteNoise'); n.link(c.outputs[0], w.inputs[0])
        return w.outputs['Value']
    room = n.math('FLOOR', n.math('DIVIDE', iu, 3))
    busy = n.math('MULTIPLY', n.math('POWER', noise(0, iv, 3), 2.5), lit * 2.6)
    on = n.math('LESS_THAN', n.math('ADD', n.math('MULTIPLY', noise(room, iv, 1), .65),
                                    n.math('MULTIPLY', noise(iu, iv, 2), .35)), n.math('ADD', busy, lit * .42))
    level = n.math('ADD', .12, n.math('POWER', noise(iu, iv, 5), 3))
    blind = n.math('ADD', .35, n.math('MULTIPLY', fv, .8))
    col = n.ramp(noise(room, iv, 7), [(0, (1, .55, .24)), (warm, (1, .78, .52)), (warm + .02, (.6, .76, 1)), (.93, (.5, .62, 1)), (.94, (.62, .16, 1))])
    n.t.nodes[-1].color_ramp.interpolation = 'CONSTANT'
    k = {'base': power, 'day': power * .16}.get(PASS, 0)
    e = n.math('MULTIPLY', n.math('MULTIPLY', n.math('MULTIPLY', on, pane), n.math('MULTIPLY', level, blind)), k)
    grime = n.add('TexNoise'); grime.inputs['Scale'].default_value = .35; grime.inputs['Detail'].default_value = 8
    n.link(geo.outputs['Position'], grime.inputs['Vector'])
    dirt = n.ramp(grime.outputs[0], [(.3, tuple(c * .45 for c in tint)), (.7, tuple(c * 1.5 for c in tint))])
    bump = n.add('Bump'); bump.inputs['Strength'].default_value = .6; bump.inputs['Distance'].default_value = .25
    n.link(n.math('SUBTRACT', 1, pane), bump.inputs['Height'])
    n.set(Base_Color=dirt, Emission_Color=col, Emission_Strength=e, Normal=bump.outputs[0],
          Roughness=n.math('SUBTRACT', rough + .3, n.math('MULTIPLY', pane, rough + .18)))
    return n.m


# ---------------------------------------------------------------- geometry helpers
def mesh(name, bm, mat, smooth=False):
    me = bpy.data.meshes.new(name); bm.to_mesh(me); bm.free()
    if smooth:
        for p in me.polygons: p.use_smooth = True
    o = bpy.data.objects.new(name, me); COL.objects.link(o)
    me.materials.append(mat)
    return o


def boxes(name, items, mat):
    """items: (x0, x1, y0, y1, z0, z1)"""
    bm = bmesh.new()
    for x0, x1, y0, y1, z0, z1 in items:
        v = [bm.verts.new((x, y, z)) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)]
        for f in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)):
            bm.faces.new([v[i] for i in f])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return mesh(name, bm, mat)


def lathe(name, prof, mat, centre, seg=96):
    bm = bmesh.new()
    rings = [[bm.verts.new((r * math.cos(i * math.tau / seg), r * math.sin(i * math.tau / seg), z)) for i in range(seg)] for r, z in prof]
    for a, b in zip(rings, rings[1:]):
        for i in range(seg): bm.faces.new((a[i], a[(i + 1) % seg], b[(i + 1) % seg], b[i]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    o = mesh(name, bm, mat); o.location = centre
    return o


def tube(name, pts, r, mat, radii=None):
    c = bpy.data.curves.new(name, 'CURVE'); c.dimensions = '3D'; c.bevel_depth = r; c.bevel_resolution = 4; c.use_fill_caps = True
    s = c.splines.new('POLY'); s.points.add(len(pts) - 1)
    for i, (p, q) in enumerate(zip(s.points, pts)):
        p.co = (*q, 1)
        if radii: p.radius = radii[i]
    c.materials.append(mat)
    o = bpy.data.objects.new(name, c); COL.objects.link(o)
    return o


def area(name, group, loc, target, size, col, power):
    if PASS != group: return
    l = bpy.data.lights.new(name, 'AREA'); l.shape = 'RECTANGLE'; l.size, l.size_y = size; l.energy = power; l.color = col
    o = bpy.data.objects.new(name, l); COL.objects.link(o); o.location = loc
    o.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
    o.visible_camera = False
    return o


# ---------------------------------------------------------------- city
CONCRETE = surface('concrete', (.045, .043, .05), .7)
METAL = surface('dark metal', (.05, .05, .06), .35, .9)
SILVER = surface('silver', (.72, .73, .77), .18, 1)
BLACK = surface('black', (.008, .008, .01), .4)
FACADES = [facade('f%d' % i, lit, cell, 2.4, tint, warm) for i, (lit, cell, tint, warm) in enumerate([
    (.30, (1.05, 2.9), (.030, .029, .034), .55), (.20, (1.5, 3.2), (.022, .022, .028), .30),
    (.36, (.85, 2.7), (.040, .036, .036), .72), (.15, (1.9, 3.3), (.018, .018, .024), .40)])]
FAR = [facade('far%d' % i, lit, (3.2, 4.6), 3.4, (.03, .028, .04), w) for i, (lit, w) in enumerate([(.34, .4), (.24, .6)])]
STRIP = [light('strip%d' % i, 'base', c, 16) for i, c in enumerate((VIOLET, VIOLET, ICE, MAGENTA, SODIUM))]
BEACON = light('beacon', 'beacon', RED, 260)
GROUND = -70


def tower(px0, px1, top, d, mats, strips=.35, beacon=False):
    a, b = at(px0, top, d), at(px1, top, d)
    x0, x1, z1 = a.x, b.x, a.z
    w = x1 - x0; dep = w * R.uniform(.7, 1.1); y0 = d
    m = R.choice(mats)
    parts, ledges, clutter, z, ins = [], [], [], GROUND, 0
    n = R.choice((1, 2, 3, 3)) if z1 > 0 else 1
    cuts = sorted(R.uniform(.55, .95) for _ in range(n - 1)) + [1]
    for c in cuts:
        zt = GROUND + (z1 - GROUND) * c
        box = (x0 + ins * R.uniform(.3, 1), x1 - ins * R.uniform(.3, 1), y0 + ins, y0 + dep - ins, z, zt)
        parts.append(box)
        ledges.append((box[0] - .5, box[1] + .5, box[2] - .5, box[3] + .5, zt - .6, zt + .9))
        z = zt; ins += w * R.uniform(.05, .13)
    bx = parts[-1]; tw = bx[1] - bx[0]
    boxes('tower', parts, m)
    if R.random() < .6:      # vertical fins catch the edge light
        k = R.randint(3, 7)
        p = parts[0]
        for i in range(k + 1):
            x = p[0] + (p[1] - p[0]) * i / k
            ledges.append((x - .35, x + .35, p[2] - .9, p[2] + .1, p[4], p[5]))
    for _ in range(R.randint(3, 8)):
        x = R.uniform(bx[0], bx[1] - tw * .2); s = R.uniform(.06, .22) * tw; h = R.uniform(1.5, 6) * max(1, d / 300)
        clutter.append((x, min(x + s, bx[1]), bx[2] + 1, bx[2] + 1 + s, z1, z1 + h))
    for _ in range(R.randint(0, 3)):
        x = R.uniform(bx[0] + tw * .2, bx[1] - tw * .2); t = .0004 * d + .06
        clutter.append((x - t, x + t, bx[2] + 3, bx[2] + 3 + 2 * t, z1, z1 + R.uniform(10, 30) * d / 400))
    boxes('ledges', ledges, CONCRETE); boxes('clutter', clutter, METAL)
    if R.random() < strips:
        p = parts[0]; t = max(.12, .0006 * d); side = R.choice((0, 1)); x = p[side]
        boxes('strip', [(x - t, x + t, p[2] - 1.2, p[2] - .9, p[5] - (p[5] - GROUND) * R.uniform(.3, .6), p[5] - 1)], R.choice(STRIP))
    if beacon:
        t = .0010 * d; c = (bx[0] + bx[1]) / 2
        boxes('mast', [(c - t * .4, c + t * .4, bx[2] + 2, bx[2] + 2 + t, z1, z1 + 22 * d / 400)], METAL)
        boxes('beacon', [(c - t, c + t, bx[2] + 2 - t, bx[2] + 2 + t, z1 + 22 * d / 400, z1 + 22 * d / 400 + 2 * t)], BEACON)


NEEDLE_PX = (610, 845)
px = -60
while px < 1980:                                         # far ring, lost in the haze
    w = R.uniform(26, 78); top = R.gauss(505, 55)
    if NEEDLE_PX[0] - w < px < NEEDLE_PX[1]: top = max(top, 520)
    tower(px, px + w, top, R.uniform(900, 1700), FAR, .15, R.random() < .12); px += w * R.uniform(.7, 1.1)
px = -80
while px < 1960:                                         # middle ring
    w = R.uniform(55, 120); top = R.uniform(300, 560)
    if NEEDLE_PX[0] - w < px < NEEDLE_PX[1]: top = R.uniform(575, 625)
    tower(px, px + w, top, R.uniform(380, 640), FACADES + FAR, .4, R.random() < .25); px += w * R.uniform(.9, 1.5)
for a, b, t, d in ((60, 215, 250, 210), (262, 392, 402, 180), (430, 560, 332, 240), (845, 965, 470, 230),
                   (985, 1130, 300, 260), (560, 660, 640, 170), (780, 905, 648, 160), (1010, 1180, 612, 150), (1500, 1960, 420, 170)):
    tower(a, b, t, d, FACADES, .6, d > 200)
tower(-420, 48, -300, 62, FACADES[:1], 0)                 # dark frame on the left edge


def pyramid(cx, peak, half, d):
    """The arcology: a stepped glass pyramid with lit edges."""
    c, e = at(cx, peak, d), (half / F * d)
    h = c.z - GROUND; steps = 22; its, edge = [], []
    for i in range(steps):
        k = 1 - i / steps; r = e * k; z = GROUND + h * i / steps
        its.append((c.x - r, c.x + r, d - r, d + r, z, z + h / steps))
        if i % 3 == 2: edge.append((c.x - r - .5, c.x + r + .5, d - r - 1, d - r - .3, z - .5, z + .5))
    boxes('arcology', its, FACADES[1]); boxes('arcology edge', edge, STRIP[0])


pyramid(330, 283, 420, 760)


def needle(px, disc_py, d):
    o = at(px, disc_py, d) - Vector((0, 0, 150))
    white = surface('needle white', (.40, .40, .43), .4)
    glow = light('needle windows', 'base', (1, .70, .36), 3.2)
    rim = light('needle rim', 'base', VIOLET, 9)
    prof = [(0, 15.5), (.2, 10.6), (.4, 7.1), (.62, 4.9), (.8, 6.0), (1, 10.5)]
    def rad(t):
        for (a, x), (b, y) in zip(prof, prof[1:]):
            if t <= b:
                k = (t - a) / (b - a); k = k * k * (3 - 2 * k) * .35 + k * .65
                return x + (y - x) * k
    for leg in range(3):
        for off in (-.17, .17):
            pts = []
            for i in range(41):
                t = i / 40; a = leg * math.tau / 3 + .5 + off * (1.4 - t)
                pts.append((o.x + rad(t) * math.cos(a), o.y + rad(t) * math.sin(a), o.z + 143 * t))
            tube('leg', pts, .95, white, [1.15 - .3 * i / 40 for i in range(41)])
    lathe('core', [(2.6, 0), (2.6, 146)], METAL, o)
    lathe('dish', [(3, 139), (9, 143.5), (17, 146.2), (20.6, 147.4), (21, 148.1), (20.4, 148.8), (17.5, 149.1)], white, o)
    lathe('restaurant', [(17.4, 149.1), (17.9, 151.6)], glow, o)
    lathe('floor', [(18.1, 151.6), (18.5, 152.1), (17.0, 152.5), (15.6, 152.6)], white, o)
    lathe('observation', [(15.4, 152.6), (15.4, 154.6)], glow, o)
    lathe('roof', [(16.4, 154.6), (16.6, 155.1), (12, 157.2), (6.4, 159.2), (4.2, 161), (3.4, 164), (1.7, 166), (1.1, 172), (.5, 181), (.2, 190)], white, o)
    lathe('halo', [(21.0, 147.6), (21.25, 148.0), (21.0, 148.4)], rim, o)
    boxes('needle beacon', [(o.x - .8, o.x + .8, o.y - .8, o.y + .8, o.z + 190, o.z + 191.6)], BEACON)
    for a in range(3):                                    # uplight so the legs read against the haze
        q = a * math.tau / 3 - .55
        area('up', 'base', (o.x + 34 * math.cos(q), o.y + 34 * math.sin(q) - 20, o.z + 40), (o.x, o.y, o.z + 120), (14, 14), (.60, .50, 1), 17000)


needle(728, 168, 330)

# ---------------------------------------------------------------- the eye, an LED wall on a tower
def street_life():
    gothic = 'C:/Windows/Fonts/YuGothB.ttc'; orb = HERE + '/../app/src/main/res/font/orbitron.ttf'
    def ad(text, px, py, size, d, col, power, font=gothic, vertical=False, plate=True):
        for i, ch in enumerate(text if vertical else [text]):
            c = bpy.data.curves.new('ad', 'FONT'); c.body = ch; c.font = bpy.data.fonts.load(font, check_existing=True); c.size = size / F * d
            c.align_x = c.align_y = 'CENTER'; c.extrude = .1; c.materials.append(light('ad', 'base', col, power))
            o = bpy.data.objects.new('ad', c); COL.objects.link(o); o.location = at(px, py + i * size * 1.05, d); o.rotation_euler = (math.pi / 2, 0, 0)
        if plate:
            n = len(text); w, h = (size * .62, size * 1.05 * n / 2 + size * .1) if vertical else (size * .42 * n, size * .75)
            m = py + (n - 1) * size * .525 if vertical else py
            a, b = at(px - w, m - h, d + .6), at(px + w, m + h, d + .6)
            boxes('ad plate', [(a.x, b.x, d + .6, d + 2.5, b.z, a.z)], BLACK)
    ad('雨', 585, 372, 46, 228, CYAN, 5); ad('SOYKAF', 512, 356, 20, 228, SODIUM, 7, orb)
    ad('ラーメン', 872, 540, 25, 150, MAGENTA, 6, vertical=True); ad('酒', 612, 668, 34, 150, RED, 6)
    ad('義眼', 1092, 640, 30, 140, CYAN, 4, vertical=True); ad('ARC-9', 330, 318, 22, 700, ICE, 5, orb, plate=False)
    ad('質屋', 1392, 520, 30, 140, AMBER, 6, vertical=True); ad('HOTEL', 912, 486, 17, 205, MAGENTA, 6, orb)
    truss = []
    for ax, bx, py, d in ((560, 860, 598, 260), (1120, 1420, 470, 300), (60, 470, 470, 300)):       # skybridges
        a, b = at(ax, py, d), at(bx, py, d)
        truss.append((a.x, b.x, d, d + 5, a.z - 3.2, a.z))
    boxes('skybridge', truss, FACADES[2])
    for bxp, top, jib, d in ((1010, 262, -150, 420), (455, 300, 120, 420)):                          # tower cranes
        a = at(bxp, top, d); e = at(bxp + jib, top + 14, d).x - a.x
        boxes('crane', [(a.x - .7, a.x + .7, d, d + 1.4, GROUND, a.z + 7), (min(a.x - e * .3, a.x + e), max(a.x - e * .3, a.x + e), d, d + 1.2, a.z, a.z + 1.5)], METAL)
        tube('crane stay', [(a.x + e * .9, d, a.z + 1.5), (a.x, d, a.z + 7), (a.x - e * .28, d, a.z + 1.5)], .22, METAL)
        boxes('crane lamp', [(a.x + e - .8, a.x + e + .8, d - .5, d + 1, a.z + 1.5, a.z + 3)], BEACON)
    for (ax, ay, ad_), (bx, by, bd), sag in (((40, 150, 61), (1470, 268, 73), 7), ((40, 178, 61), (1470, 300, 73), 9), ((1465, 600, 73), (1040, 560, 150), 4)):
        a, b = at(ax, ay, ad_), at(bx, by, bd); pts = []
        for i in range(41):
            t = i / 40; q = a.lerp(b, t); q.z -= sag * 4 * t * (1 - t); pts.append(q)
        tube('cable', pts, .035, BLACK)


street_life()


def eye_tower():
    d = 215
    tower(1170, 1446, 8, d, FACADES[3:], 0)
    a, b = at(1208, 30, d - 3), at(1412, 304, d - 3)
    img = bpy.data.images.load(WORK + '/eye.png')
    n = Nodes('eye'); t = n.add('TexImage'); t.image = img; t.extension = 'EXTEND'
    n.set(Base_Color=(.01, .01, .01), Emission_Color=t.outputs[0], Emission_Strength=3.4 if PASS == 'eye' else 0.)
    bm = bmesh.new(); uv = bm.loops.layers.uv.new('uv')
    f = bm.faces.new([bm.verts.new(p) for p in ((a.x, a.y, b.z), (b.x, a.y, b.z), (b.x, a.y, a.z), (a.x, a.y, a.z))])
    for l, c in zip(f.loops, ((0, 0), (1, 0), (1, 1), (0, 1))): l[uv].uv = c
    mesh('eye', bm, n.m)
    t = .7
    boxes('eye frame', [(a.x - t, a.x, a.y - 1, d, b.z, a.z), (b.x, b.x + t, a.y - 1, d, b.z, a.z),
                        (a.x - t, b.x + t, a.y - 1, d, a.z, a.z + t), (a.x - t, b.x + t, a.y - 1, d, b.z - t, b.z)], METAL)


eye_tower()

# ---------------------------------------------------------------- the sign tower
SIGNS = {}


def sign_tower():
    d = 74
    a, b = at(1462, -260, d), at(2150, -260, d)
    boxes('sign tower', [(a.x, b.x, d, d + 7, GROUND, a.z)], facade('near', .17, (1.25, 3.4), 1.3, (.034, .032, .036), .6, .4))
    led, pipes = [], []
    z = -30.
    while z < a.z:
        led.append((a.x - .25, b.x, d - .55, d + .1, z, z + .35)); z += 3.4
    for x in (a.x + .4, a.x + 7.6, a.x + 12.9, a.x + 21):
        led.append((x - .3, x + .3, d - .8, d + .1, GROUND, a.z))
    boxes('slabs', led, CONCRETE)
    for i in range(46):                                   # window units, ducts, conduit
        x, zz = R.uniform(a.x + 1, a.x + 26), 1.2 + 3.4 * R.randint(-6, 16)
        pipes.append((x, x + 1.1, d - 1.1, d, zz, zz + .8))
    boxes('units', pipes, METAL)
    for x in (a.x + 1.5, a.x + 1.9, a.x + 13.6, a.x + 14.1, a.x + 14.6):
        tube('conduit', [(x, d - .9, -40), (x, d - .9, a.z)], .11, METAL)

    def blade(key, text, font, px, py, size, step, col, power, latin=False):
        """A blade cabinet with face-lit channel letters: dark returns, glowing faces, silver trim."""
        dd = d - 4.2; k = dd / F; fnt = bpy.data.fonts.load(font, check_existing=True)
        face, rects = light(key, key, col, power), []
        top, h = py, step * len(text)
        A, B = at(px - size * .66, top - size * .18, dd), at(px + size * .66, top + h + size * .10, dd)
        boxes('cabinet', [(A.x, B.x, dd, dd + .8, B.z, A.z)], BLACK)
        t = .07
        boxes('trim', [(A.x - t, A.x, dd - .12, dd + .85, B.z, A.z), (B.x, B.x + t, dd - .12, dd + .85, B.z, A.z),
                       (A.x - t, B.x + t, dd - .12, dd + .85, A.z, A.z + t), (A.x - t, B.x + t, dd - .12, dd + .85, B.z - t, B.z)], SILVER)
        boxes('arms', [((A.x + B.x) / 2 - .1, (A.x + B.x) / 2 + .1, dd + .8, d, zz, zz + .2) for zz in (A.z - 1.2, B.z + 1)], METAL)
        for i, ch in enumerate(text):
            y0 = top + step * i; rects.append([px - size * .66, y0, px + size * .66, y0 + step])
            if ch == ' ': continue
            for part in ('return', 'face'):
                c = bpy.data.curves.new(ch, 'FONT'); c.body = ch; c.font = fnt; c.size = size * k * 1.36
                c.align_x = 'CENTER'; c.align_y = 'CENTER'
                c.extrude = .22 if part == 'return' else .02
                if part == 'return': c.offset = .035
                c.materials.append(METAL if part == 'return' else face)
                o = bpy.data.objects.new(ch, c); COL.objects.link(o)
                bpy.context.view_layer.update()
                o.rotation_euler = (math.pi / 2, math.pi / 2 if latin else 0, 0)
                p = at(px, y0 + step / 2, dd)
                o.location = (p.x, dd - (.24 if part == 'return' else .47), p.z)
                bpy.context.view_layer.update()           # centre on the ink, not the font's em box
                bb = [o.matrix_world @ Vector(q) for q in o.bound_box]
                o.location.x += p.x - (min(q.x for q in bb) + max(q.x for q in bb)) / 2
                if not latin: o.location.z += p.z - (min(q.z for q in bb) + max(q.z for q in bb)) / 2
        SIGNS[key] = {'chars': len(text), 'x0': rects[0][0], 'x1': rects[0][2], 'y0': rects[0][1], 'step': step}

    gothic = 'C:/Windows/Fonts/YuGothB.ttc'
    blade('sign1', '夜市電脳', gothic, 1520, 306, 86, 98, MAGENTA, 15)
    blade('sign2', 'OPEN 24H', HERE + '/../app/src/main/res/font/orbitron.ttf', 1640, 322, 34, 40, AMBER, 17, True)
    blade('sign3', '義体診療', gothic, 1762, 392, 70, 80, CYAN, 12)


sign_tower()
json.dump(SIGNS, open(WORK + '/signs.json', 'w'))

# ---------------------------------------------------------------- the wet deck
def deck():
    n = Nodes('wet deck'); geo = n.add('NewGeometry'); P = geo.outputs['Position']
    def tex(scale, detail, rough=.55):
        t = n.add('TexNoise'); t.inputs['Scale'].default_value = scale; t.inputs['Detail'].default_value = detail
        t.inputs['Roughness'].default_value = rough; n.link(P, t.inputs['Vector']); return t.outputs[0]
    pool = n.ramp(tex(.21, 5), [(.43, 0.), (.55, 1.)])
    grit = tex(38, 6, .7); stain = tex(1.3, 8)
    sep = n.add('SeparateXYZ'); n.link(P, sep.inputs[0])
    # worn bay lines, slanted like the car
    s = n.math('ADD', sep.outputs[0], n.math('MULTIPLY', sep.outputs[1], .42))
    f = n.math('ABSOLUTE', n.math('SUBTRACT', n.math('FRACT', n.math('DIVIDE', n.math('ADD', s, 1.2), 5.2)), .5))
    line = n.math('MULTIPLY', n.math('LESS_THAN', f, .0135), n.math('MULTIPLY', n.math('LESS_THAN', sep.outputs[1], 19), n.math('GREATER_THAN', tex(9, 6, .75), .47)))
    asphalt = n.ramp(stain, [(.3, (.012, .012, .015)), (.72, (.040, .038, .044))])
    mix = n.add('Mix', data_type='RGBA'); n.link(line, mix.inputs[0]); n.link(asphalt, mix.inputs[6]); mix.inputs[7].default_value = (.36, .36, .40, 1)
    rough = n.math('ADD', .035, n.math('MULTIPLY', n.math('SUBTRACT', 1, pool), n.math('ADD', .13, n.math('MULTIPLY', grit, .22))))
    bump = n.add('Bump'); bump.inputs['Distance'].default_value = .02
    n.link(n.math('ADD', .012, n.math('MULTIPLY', n.math('SUBTRACT', 1, pool), .42)), bump.inputs['Strength']); n.link(grit, bump.inputs['Height'])
    n.set(Base_Color=mix.outputs[2], Roughness=rough, Normal=bump.outputs[0], Coat_Weight=.6, Coat_Roughness=.05)
    boxes('deck', [(-60, 60, -3, 28, -.5, 0)], n.m)
    boxes('parapet', [(-60, 60, 28, 28.6, -2, .55)], CONCRETE)
    for z, r in ((1.12, .06), (.82, .03)): tube('rail', [(-60, 28.2, z), (60, 28.2, z)], r, SILVER)
    boxes('posts', [(x - .04, x + .04, 28.16, 28.24, .5, 1.1) for x in [i * 2.4 for i in range(-24, 25)]], SILVER)
    boxes('curb light', [(-60, 60, 27.94, 27.985, .40, .46)], light('curb', 'base', VIOLET, 5))
    plant = []                                             # rooftop machinery along the parapet
    for x0, w, h in ((-15.5, 2.6, 1.25), (-12.5, 1.2, .8), (-9.8, 2.0, 1.0), (11.2, 1.4, .8), (13.2, 2.8, 1.3), (16.6, 1.6, .9)):
        plant.append((x0, x0 + w, 25.6, 27.2, .15, h))
        plant += [(x0 + .1 + i * .14, x0 + .16 + i * .14, 25.5, 25.62, .3, h - .15) for i in range(int((w - .2) / .14))]
        lathe('fan', [(.0, 0), (.42, 0), (.46, .02), (.46, .26), (.40, .26), (.38, .06)], METAL, (x0 + w / 2, 26.4, h), 32)
    boxes('plant', plant, METAL)
    for x, a, b in ((-16, -60, -9), (11, 10, 60)):
        for z in (.12, .30): tube('pipe', [(a, 27.5, z), (b, 27.5, z)], .07, METAL)


deck()

# ---------------------------------------------------------------- the car
def car():
    old = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=WORK + '/dl/CarConcept.glb')
    new = [o for o in bpy.data.objects if o not in old]
    root = bpy.data.objects.new('car', None); COL.objects.link(root)
    for o in new:
        if o.parent is None: o.parent = root
    for o in new:                                          # no third-party badge on the plate
        if o.name.startswith('License'): bpy.data.objects.remove(o)

    def paint(stripes):
        n = Nodes('carbon'); tc = n.add('TexCoord'); tc.object = root; sep = n.add('SeparateXYZ'); n.link(tc.outputs['Object'], sep.inputs[0])
        x, y, z = sep.outputs
        # 2x2 twill: alternate tows catch the light differently
        a, b = n.math('FLOOR', n.math('MULTIPLY', x, 34)), n.math('FLOOR', n.math('MULTIPLY', n.math('SUBTRACT', y, z), 34))
        tow = n.math('LESS_THAN', n.math('FLOORED_MODULO', n.math('ADD', a, b), 4), 1.5)
        weave = n.ramp(tow, [(0, (.006, .006, .008)), (1, (.030, .029, .036))])
        ax = n.math('ABSOLUTE', x)
        band = n.math('MULTIPLY', n.math('GREATER_THAN', ax, .07), n.math('LESS_THAN', ax, .31)) if stripes else 0
        mix = n.add('Mix', data_type='RGBA'); n.link(weave, mix.inputs[6]); mix.inputs[7].default_value = (.62, .63, .68, 1)
        if stripes: n.link(band, mix.inputs[0])
        else: mix.inputs[0].default_value = 0
        n.set(Base_Color=mix.outputs[2], Metallic=.75, Roughness=.34, Coat_Weight=1., Coat_Roughness=.025)
        return n.m
    swap = {'Paint 1 Carmine': paint(True), 'Paint 2 Carmine': paint(True), 'Tireside': BLACK, 'Rim1': SILVER, 'Hardware': SILVER,
            'Rim2': surface('rim', (.08, .08, .09), .2, 1), 'Brake': surface('caliper', (.16, .02, .5), .3, .2, 1),
            'Interior 3 Carmine': surface('trim', (.07, .02, .16), .5),
            'Headlight': light('headlight', 'head', ICE, 60), 'Brakelight': light('brake', 'base', RED, 18), 'Signallight': BLACK}
    for o in new:
        try: slots = o.material_slots
        except ReferenceError: continue
        for s in slots:
            if s.material and s.material.name in swap: s.material = swap[s.material.name]
    root.location = (.72, 13.2, 0); root.rotation_euler = (0, 0, math.radians(-38))
    bpy.context.view_layer.update()
    M = root.matrix_world
    if PASS == 'under':
        for x, y, w, h in ((0, 0, 1.35, 3.1), (0, -1.9, 1.2, .35), (0, 1.6, 1.2, .35)):
            l = bpy.data.lights.new('under', 'AREA'); l.shape = 'RECTANGLE'; l.size, l.size_y, l.energy, l.color = w, h, 60 * w * h, VIOLET
            o = bpy.data.objects.new('under', l); COL.objects.link(o)
            o.matrix_world = M @ Matrix.Translation((x, y, .13)); o.visible_camera = o.visible_glossy = False
        for x in (-1.0, 1.0):                              # spill past the sills
            l = bpy.data.lights.new('spill', 'AREA'); l.shape = 'RECTANGLE'; l.size, l.size_y, l.energy, l.color = .05, 2.0, 46, VIOLET
            o = bpy.data.objects.new('spill', l); COL.objects.link(o)
            o.matrix_world = M @ Matrix.Translation((x * .8, 0, .12)); o.visible_camera = o.visible_glossy = False
    if PASS == 'head':
        for sx in (-.62, .62):
            l = bpy.data.lights.new('beam', 'SPOT'); l.energy = 1500; l.color = (.72, .82, 1); l.spot_size = math.radians(52); l.spot_blend = .9; l.shadow_soft_size = .08
            o = bpy.data.objects.new('beam', l); COL.objects.link(o); o.location = M @ Vector((sx, -2.35, .42))
            tgt = M @ Vector((sx * 1.2, -8, -.5)); o.rotation_euler = (tgt - o.location).to_track_quat('-Z', 'Y').to_euler()


car()
# studio-style edge light so black paint has a shape
area('key', 'base', (-7, 9, 6.5), (.7, 13, .6), (7, .8), (.72, .66, 1), 420)
area('rim', 'base', (8, 19, 5.5), (.7, 13, .8), (6, 1.0), (1, .45, .75), 620)
area('top', 'base', (1, 15, 7.5), (.7, 13, .6), (8, .7), (.75, .82, 1), 380)

# ---------------------------------------------------------------- sky
def sky():
    w = bpy.data.worlds.new('sky'); S.world = w; w.use_nodes = True; t = w.node_tree; bg = t.nodes['Background']
    add = lambda k: t.nodes.new('ShaderNode' + k)
    if PASS not in ('base', 'day', 'flash'):
        bg.inputs[1].default_value = 0; return
    tc = add('TexCoord'); sep = add('SeparateXYZ'); t.links.new(tc.outputs['Generated'], sep.inputs[0])
    grad = add('ValToRGB'); t.links.new(sep.outputs[2], grad.inputs[0])
    stops = {'base': [(0, (.150, .062, .105)), (.07, (.074, .032, .095)), (.24, (.020, .013, .040)), (1, (.004, .004, .011))],
             'day': [(0, (1.00, .62, .40)), (.12, (.80, .50, .42)), (.4, (.38, .31, .40)), (1, (.20, .19, .28))],
             'flash': [(0, (.55, .50, .85)), (.15, (.62, .60, 1.0)), (.5, (.30, .30, .55)), (1, (.1, .1, .2))]}[PASS]
    e = grad.color_ramp.elements
    while len(e) < len(stops): e.new(.5)
    for el, (p, c) in zip(e, stops): el.position = p; el.color = (*c, 1)
    # cloud deck projected onto a plane overhead, so it recedes to the horizon
    div = add('Vector' + 'Math'); div.operation = 'DIVIDE'; comb = add('CombineXYZ'); up = add('Math'); up.operation = 'ADD'; up.inputs[1].default_value = .09
    t.links.new(sep.outputs[2], up.inputs[0])
    for i in range(3): t.links.new(up.outputs[0], comb.inputs[i])
    t.links.new(tc.outputs['Generated'], div.inputs[0]); t.links.new(comb.outputs[0], div.inputs[1])
    nz = add('TexNoise'); nz.inputs['Scale'].default_value = .85; nz.inputs['Detail'].default_value = 9; nz.inputs['Roughness'].default_value = .58; nz.inputs['Distortion'].default_value = .35
    t.links.new(div.outputs[0], nz.inputs['Vector'])
    cl = add('ValToRGB'); t.links.new(nz.outputs[0], cl.inputs[0])
    lo, hi = {'base': (.45, 1.9), 'day': (.7, 1.25), 'flash': (.25, 2.2)}[PASS]
    cl.color_ramp.elements[0].position = .34; cl.color_ramp.elements[0].color = (lo,) * 3 + (1,)
    cl.color_ramp.elements[1].position = .70; cl.color_ramp.elements[1].color = (hi,) * 3 + (1,)
    mul = add('VectorMath'); mul.operation = 'MULTIPLY'; t.links.new(grad.outputs[0], mul.inputs[0]); t.links.new(cl.outputs[0], mul.inputs[1])
    t.links.new(mul.outputs[0], bg.inputs[0]); bg.inputs[1].default_value = {'base': 1., 'day': 1.15, 'flash': 1.}[PASS]
    if PASS == 'day':
        l = bpy.data.lights.new('sun', 'SUN'); l.energy = 2.4; l.angle = .09; l.color = (1, .66, .40)
        o = bpy.data.objects.new('sun', l); COL.objects.link(o); o.rotation_euler = Vector((.55, -.75, -.33)).to_track_quat('-Z', 'Y').to_euler()


sky()

# ---------------------------------------------------------------- render
cam = bpy.data.cameras.new('cam'); cam.lens = 28; cam.sensor_width = 36; cam.shift_y = (HORIZON - 540) / 1920; cam.clip_end = 5000
co = bpy.data.objects.new('cam', cam); COL.objects.link(co); co.location = (0, 0, EYE); co.rotation_euler = (math.pi / 2, 0, 0); S.camera = co
prefs = bpy.context.preferences.addons['cycles'].preferences; prefs.compute_device_type = 'OPTIX'; prefs.get_devices()
for d in prefs.devices: d.use = d.type == 'OPTIX'
S.render.engine = 'CYCLES'; C = S.cycles
C.device = 'GPU'; C.samples = SAMPLES; C.use_adaptive_sampling = True; C.adaptive_threshold = .01
C.use_denoising = True; C.denoiser = 'OPENIMAGEDENOISE'; C.max_bounces = 6; C.sample_clamp_indirect = 6; C.caustics_reflective = False; C.caustics_refractive = False
S.render.resolution_x, S.render.resolution_y, S.render.resolution_percentage = 1920, 1080, PCT
S.view_settings.view_transform = 'Raw'
S.render.image_settings.file_format = 'OPEN_EXR'; S.render.image_settings.color_depth = '16'
if PASS == 'depth':                                        # distance, plus a mask of the wet deck
    S.render.film_transparent = False
    n = bpy.data.materials.new('d'); n.use_nodes = True; t = n.node_tree; t.nodes.clear()
    cd, em, out, gi = (t.nodes.new('ShaderNode' + k) for k in ('CameraData', 'Emission', 'OutputMaterial', 'ObjectInfo'))
    c = t.nodes.new('ShaderNodeCombineColor'); t.links.new(cd.outputs['View Z Depth'], c.inputs[0]); t.links.new(gi.outputs['Object Index'], c.inputs[1])
    t.links.new(c.outputs[0], em.inputs[0]); t.links.new(em.outputs[0], out.inputs[0])
    for o in bpy.data.objects: o.pass_index = 1 if o.name.startswith('deck') else 0
    bpy.context.view_layer.material_override = n
    C.samples = 16; C.use_denoising = False; C.max_bounces = 0
S.render.filepath = f'{WORK}/out/{PASS}.exr'
bpy.ops.render.render(write_still=True)
