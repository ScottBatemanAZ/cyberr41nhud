"""The car in the foreground, built from the owner's concept picture.

A Viper nose on a Zonda tail. Body and cabin are lofted from the tables below; glass, lamps, vents and
trim are 2D outlines dropped onto that surface. Every lamp belongs to one of the passes in scene.py.
Metres, nose -Y, left side +X, tyres on z = 0. Look at it with studio.py.
"""
import math, os
import bpy, bmesh
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
from scipy.interpolate import CubicSpline, PchipInterpolator

HERE = os.path.dirname(os.path.abspath(__file__))


def polar(r, deg):
    a = math.radians(deg); return (r * math.sin(a), r * math.cos(a))


def outline(pts, step=3.0):
    """(r, degrees) corners to xy points; edges along one radius become arcs."""
    out = []
    for (r0, a0), (r1, a1) in zip(pts, pts[1:] + pts[:1]):
        n = max(1, int(abs(a1 - a0) / step)) if abs(r1 - r0) < 1e-6 else 1
        out += [polar(r0 + (r1 - r0) * i / n, a0 + (a1 - a0) * i / n) for i in range(n)]
    return out


def flat(g, name, loops, depth, bevel, mat, M):
    """A plate cut from 2D outlines; inner loops are holes."""
    c = bpy.data.curves.new(name, 'CURVE'); c.dimensions = '2D'; c.fill_mode = 'BOTH'
    c.extrude = depth; c.bevel_depth = bevel; c.bevel_resolution = 2
    for l in loops:
        s = c.splines.new('POLY'); s.points.add(len(l) - 1); s.use_cyclic_u = True
        for p, q in zip(s.points, l): p.co = (*q, 0, 1)
    c.materials.append(mat)
    o = bpy.data.objects.new(name, c); g['COL'].objects.link(o); o.matrix_world = M
    return o


def wire(g, name, pts, r, mat, M, closed=False):
    o = g['tube'](name, [(*p, 0) if len(p) == 2 else p for p in pts], r, mat); o.data.splines[0].use_cyclic_u = closed
    o.matrix_world = M
    return o


def wheel(g, M, R, W, m):
    """Five deep windows and five short pockets, each edged in light. +Z of M points out of the car."""
    k = R * .775                                           # rim radius
    big, small = [], []
    for i in range(5):
        a = i * 72
        big.append([(.955 * k, a - 20), (.955 * k, a + 20), (.72 * k, a + 21), (.61 * k, a + 29.5), (.27 * k, a + 22), (.27 * k, a - 22), (.61 * k, a - 29.5), (.72 * k, a - 21)])
        small.append([(.955 * k, a + 25), (.955 * k, a + 47), (.73 * k, a + 46), (.73 * k, a + 26)])
    circle = [polar(k * 1.0, i * 3) for i in range(120)]
    z = W / 2
    face = M @ Matrix.Translation((0, 0, z - .026))
    parts = [flat(g, 'rim', [circle] + [outline(p) for p in big + small], .010, .003, m['rim'], face)]
    lit = M @ Matrix.Translation((0, 0, z - .012))
    glow = .0030
    for p in small: parts.append(wire(g, 'rim light', outline(p), glow, m['wheel'], lit, True))
    for p in big: parts.append(wire(g, 'rim light', [polar(*p[6]), polar(*p[7])] + outline([p[0], p[1]])[:len(outline([p[0], p[1]])) // 2] + [polar(*q) for q in p[1:4]], glow, m['wheel'], lit))
    for i in range(5):                                     # the slot down each spoke
        parts.append(wire(g, 'spoke edge', [polar(.26 * k, i * 72 + 36), polar(.66 * k, i * 72 + 36)], .0035, m['silver'], lit))

    def spin(name, prof, mat, seg=96):
        o = g['lathe'](name, prof, mat, (0, 0, 0), seg); o.matrix_world = M
        for f in o.data.polygons: f.use_smooth = True
        parts.append(o); return o
    s = .93 * R
    spin('tyre', [(k * .99, z - .03), (k * 1.0, z - .006), (k * 1.03, z + .002), (.88 * R, z + .004), (s, z - .003), (.975 * R, z - .016), (R, z - .04),
                  (R, -z + .04), (.975 * R, -z + .016), (s, -z), (k, -z)], m['tyre'])
    spin('lip', [(k * .955, z - .014), (k * .975, z - .004), (k * 1.0, z + .001), (k * 1.02, z - .004)], m['silver'])
    spin('barrel', [(k * .97, z - .02), (k * .93, z - .06), (k * .93, -z)], m['barrel'])
    spin('back', [(0, -z + .03), (k * .95, -z + .03)], m['black'])
    spin('disc', [(.10 * R, -.01), (.62 * k, -.01), (.62 * k, .012), (.10 * R, .012)], m['disc'])
    spin('hub', [(0, z - .004), (.045 * R, z - .004), (.055 * R, z - .010), (.09 * R, z - .010), (.10 * R, z - .002), (.13 * R, z - .002), (.155 * R, z - .012), (.24 * k, z - .02), (.27 * k, z - .03)], m['rim'], 48)
    spin('hub ring', [(.115 * R, z), (.125 * R, z)], m['wheel'], 48)
    for a0, a1 in ((200, 300), (20, 120)):                 # the painted arcs on the sidewall
        pts = [(*polar(.865 * R, a0 + (a1 - a0) * i / 40), 0) for i in range(41)]
        parts.append(wire(g, 'sidewall', pts, .006, m['sidewall'], M @ Matrix.Translation((0, 0, z + .0005))))
    b = outline([(.60 * k, 60), (.60 * k, 118), (.40 * k, 118), (.40 * k, 60)])
    parts.append(flat(g, 'caliper', [b], .03, .008, m['caliper'], M @ Matrix.Translation((0, 0, .03))))
    return parts


def materials(g):
    surface, light, Nodes = g['surface'], g['light'], g['Nodes']
    return {'rim': surface('rim', (.045, .043, .052), .22, 1, .6), 'silver': surface('rim edge', (.62, .62, .68), .16, 1),
            'tyre': surface('tyre', (.013, .013, .015), .62), 'black': surface('car black', (.006, .006, .008), .45),
            'barrel': surface('barrel', (.05, .045, .065), .3, .9), 'disc': surface('disc', (.32, .32, .35), .28, 1),
            'caliper': surface('caliper', (.16, .03, .5), .3, .2, 1), 'sidewall': surface('sidewall', (.22, .13, .62), .45),
            'wheel': light('wheel light', 'wheel', g['WHITE'], 2.4)}


# ---------------------------------------------------------------- body
FRONT, REAR, RF, RR = -1.36, 1.32, .350, .364               # axles and tyre radii
# stations along the car, and for each the half section: centre, valley, fender crest, shoulder, waist, sill
Y = [-2.30, -2.24, -2.08, -1.80, -1.36, -.95, -.50, .00, .50, .92, 1.32, 1.75, 2.08, 2.24]
BODY = [  # (x table, z table)
    ([0] * 14, [.44, .550, .660, .762, .838, .872, .885, .88, .88, .90, .90, .87, .82, .79]),
    ([.30, .32, .36, .40, .43, .44, .44, .44, .44, .46, .48, .48, .46, .44], [.44, .540, .628, .702, .765, .808, .842, .85, .86, .885, .885, .855, .81, .78]),
    ([.60, .66, .73, .78, .80, .79, .78, .78, .79, .82, .84, .83, .79, .74], [.43, .530, .665, .800, .880, .845, .800, .80, .835, .925, .975, .955, .89, .83]),
    ([.72, .80, .89, .955, .985, .955, .92, .915, .935, .985, 1.015, 1.0, .945, .86], [.39, .45, .53, .62, .67, .64, .62, .635, .665, .72, .755, .75, .72, .69]),
    ([.72, .81, .90, .96, .985, .93, .855, .845, .875, .97, 1.01, .99, .93, .84], [.33, .35, .38, .42, .45, .42, .40, .40, .42, .46, .48, .48, .48, .48]),
    ([.72, .82, .90, .95, .965, .955, .935, .935, .945, .965, .985, .96, .90, .80], [.18, .175, .17, .17, .18, .18, .17, .17, .17, .18, .20, .24, .29, .33]),
    ([.64, .74, .83, .87, .88, .88, .87, .87, .87, .88, .89, .86, .80, .70], [.105, .10, .10, .10, .11, .11, .11, .11, .11, .12, .13, .19, .26, .31]),
]
YC = [-.86, -.66, -.40, -.10, .20, .50, .85, 1.20, 1.60, 1.95]
CABIN = [  # centre, roof edge, belt, buried foot
    ([0] * 10, [.84, .945, 1.055, 1.140, 1.168, 1.160, 1.110, 1.035, .950, .89]),
    ([.26, .32, .38, .42, .43, .42, .36, .27, .17, .10], [.835, .935, 1.042, 1.125, 1.150, 1.140, 1.085, 1.010, .930, .875]),
    ([.44, .52, .565, .590, .595, .575, .50, .39, .26, .15], [.82, .895, .975, 1.030, 1.045, 1.030, .985, .935, .89, .85]),
    ([.56, .66, .72, .755, .765, .745, .67, .54, .36, .20], [.78, .81, .825, .835, .845, .85, .85, .84, .82, .80]),
    ([.57, .68, .74, .775, .785, .765, .69, .55, .37, .21], [.70] * 10),
]


def loft(ys, tables, ny, nu, warp=None):
    """Half sections splined around, then along; returns a mirrored vertex grid."""
    yy = np.linspace(ys[0], ys[-1], ny)
    X = np.stack([PchipInterpolator(ys, x)(yy) for x, _ in tables], 1); Z = np.stack([PchipInterpolator(ys, z)(yy) for _, z in tables], 1)
    grid = []
    for x, z, y in zip(X, Z, yy):
        d = np.r_[0, np.cumsum(np.sqrt(np.hypot(np.diff(x), np.diff(z))) + 1e-4)]
        t = np.linspace(0, d[-1], nu); P = np.c_[x, z]
        c = CubicSpline(d, P, bc_type=((1, (1.0 * math.sqrt(max(x[1], .01)) * 1.6, 0)), 'natural'))(t)
        c[0, 0] = 0
        half = np.c_[c[:, 0], np.full(nu, y), c[:, 1]]
        if warp: half[:, 1] += warp(half[:, 0], y)
        full = np.vstack([half[::-1], (half * [-1, 1, 1])[1:]])
        grid.append(full)
    return np.array(grid)


def bow(x, y):
    """In plan the nose is an arrow and the tail is gently rounded."""
    k = np.clip((-1.35 - y) / .95, 0, 1) ** 1.3 * .50 * np.abs(x) ** 2.1
    return k - np.clip((y - 1.5) / .75, 0, 1) ** 1.3 * .20 * np.abs(x) ** 2.4


def skin(g, name, grid, mat):
    bm = bmesh.new(); vs = [[bm.verts.new(p) for p in row] for row in grid]
    for a, b in zip(vs, vs[1:]):
        n = len(a)
        for i in range(n): bm.faces.new((a[i], a[(i + 1) % n], b[(i + 1) % n], b[i]))   # the last strip is the floor
    bm.faces.new(vs[0][::-1]); bm.faces.new(vs[-1])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return g['mesh'](name, bm, mat, True)


class Drape:
    """Drops outlines onto the bodywork. side: 'top' takes (x, y), 'left' (y, z), 'front' (x, z)."""
    def __init__(self, g, root, solids):
        self.g, self.root = g, root
        self.trees = [BVHTree.FromObject(o, bpy.context.evaluated_depsgraph_get()) for o in solids]

    def hit(self, side, a, b, solid=None):
        o, d = {'top': ((a, b, 3), (0, 0, -1)), 'left': ((3, a, b), (-1, 0, 0)), 'front': ((a, -4, b), (0, 1, 0)), 'back': ((a, 4, b), (0, -1, 0))}[side]
        best = None
        for t in (self.trees if solid is None else [self.trees[solid]]):
            p, n, _, dist = t.ray_cast(Vector(o), Vector(d))
            if p and (best is None or dist < best[2]): best = (p, n if n.dot(Vector(d)) < 0 else -n, dist)
        return best

    def both(self, o):
        o.parent = self.root
        m = o.copy(); g = self.g; m.data = o.data; g['COL'].objects.link(m); m.parent = self.root
        m.matrix_basis = Matrix.Scale(-1, 4, (1, 0, 0)) @ o.matrix_basis
        return o

    def patch(self, name, side, poly, mat, lift=.004, step=.014, solid=None, pair=True):
        """A panel that follows the body inside a 2D outline."""
        from mathutils.geometry import delaunay_2d_cdt
        q = np.array(poly, float); edge = []
        for a, b in zip(q, np.roll(q, -1, 0)):
            n = max(1, int(np.hypot(*(b - a)) / step)); edge += [a + (b - a) * i / n for i in range(n)]
        lo, hi = q.min(0), q.max(0); pts = [Vector(e) for e in edge]
        poly_ = np.array(edge)
        for x in np.arange(lo[0] + step / 2, hi[0], step):
            for y in np.arange(lo[1] + step / 2, hi[1], step):
                if np.min(np.hypot(*(poly_ - (x, y)).T)) > step * .5: pts.append(Vector((x, y)))
        vs, _, fs, *_ = delaunay_2d_cdt(pts, [], [list(range(len(edge)))], 1, 1e-5)
        bm = bmesh.new(); bv = []
        for v in vs:
            h = self.hit(side, v.x, v.y, solid); bv.append(bm.verts.new(h[0] + h[1] * lift) if h else None)
        for f in fs:
            k = [bv[i] for i in f]
            if None not in k and max((a.co - b.co).length for a in k for b in k) < step * 9: bm.faces.new(k)
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        o = self.g['mesh'](name, bm, mat, True)
        return self.both(o) if pair else self.one(o)

    def one(self, o):
        o.parent = self.root; return o

    def line(self, name, side, pts, r, mat, lift=.0, step=.02, solid=None, pair=True):
        out = []
        for a, b in zip(pts, pts[1:]):
            n = max(1, int(math.dist(a, b) / step))
            for i in range(n + (b is pts[-1])):
                h = self.hit(side, a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n, solid)
                if h: out.append(h[0] + h[1] * lift)
        o = self.g['tube'](name, out, r, mat)
        return self.both(o) if pair else self.one(o)


def lettering(g, D, body, font, at, height, slant, mat):
    """A wordmark laid onto both doors; the right side is spelled backwards first so it reads forwards."""
    c = bpy.data.curves.new('word', 'FONT'); c.body = body; c.font = bpy.data.fonts.load(font, check_existing=True); c.size = 1; c.resolution_u = 6
    o = bpy.data.objects.new('word', c); g['COL'].objects.link(o); bpy.context.view_layer.update()
    flat_ = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get())); bpy.data.objects.remove(o)
    top = max(v.co.y for v in flat_.vertices); w = max(v.co.x for v in flat_.vertices); k = height / top
    for right in (False, True):
        bm = bmesh.new(); bm.from_mesh(flat_)
        bmesh.ops.triangulate(bm, faces=bm.faces); bmesh.ops.subdivide_edges(bm, edges=[e for e in bm.edges if e.calc_length() * k > .02], cuts=3, use_grid_fill=False)
        for v in bm.verts:
            u = (v.co.x + v.co.y * slant - w / 2) * k * (-1 if right else 1); h = D.hit('left', at[0] + u, at[1] + v.co.y * k + u * .10, 0)
            v.co = (h[0] + h[1] * .004) if h else (0, 0, .3)
            if right: v.co.x *= -1
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces); D.one(g['mesh']('wordmark', bm, mat))


def snake_badge(g, D, m, cz, w):
    """A viper's face in a shield, drawn for this car."""
    matt = g['surface']('badge field', (.002, .002, .003), 1); matt.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value = 0
    put = lambda pts: [(x * w, cz + z * w) for x, z in pts]
    shield = curve([(0, .62), (.30, .60), (.56, .66), (.60, .25), (.46, -.25), (0, -.78)], 6)
    head = [(0, .46), (.16, .50), (.34, .44), (.47, .26), (.44, .06), (.30, -.10), (.24, -.34), (.13, -.52), (0, -.58)]
    D.patch('badge field', 'front', put(mirrored(shield)), matt, .004, .010, pair=False)
    D.line('badge rim', 'front', put(mirrored(shield) + shield[:1]), .0060, m['silver'], .006, .01, pair=False)
    face = g['light']('viper face', 'base', (.70, .68, .80), .09); face.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value = 0   # lit, never a mirror
    D.patch('badge viper', 'front', put([(x * .92, z * .92) for x, z in mirrored(head)]), face, .009, .008, pair=False)
    D.patch('badge eye', 'front', put([(.06, .02), (.36, .27), (.40, .10), (.22, -.05)]), g['light']('viper eye', 'under', g['VIOLET'], 5), .013, .006)
    for a, b in (((.05, .40), (.09, -.10)), ((.09, -.10), (.05, -.30)), ((.16, -.20), (.12, -.44))): D.line('badge cut', 'front', put([a, b]), .0028, m['black'], .010, .008)


def curve(pts, n=8, closed=False):
    """Smooth 2D line through a few points."""
    p = np.array(pts + pts[:1] if closed else pts, float); d = np.r_[0, np.cumsum(np.hypot(*np.diff(p, axis=0).T))]
    c = CubicSpline(d, p, bc_type='periodic' if closed else 'natural')(np.linspace(0, d[-1], n * (len(p) - 1) + 1))
    return [tuple(q) for q in (c[:-1] if closed else c)]


def slab(g, name, pts, a, b, mat, plane='xy', bevel=.004):
    """An outline given thickness from a to b along the third axis."""
    bm = bmesh.new()
    put = {'xy': lambda p, t: (p[0], p[1], t), 'yz': lambda p, t: (t, p[0], p[1]), 'xz': lambda p, t: (p[0], t, p[1])}[plane]
    lo, hi = [bm.verts.new(put(p, a)) for p in pts], [bm.verts.new(put(p, b)) for p in pts]
    bm.faces.new(lo); bm.faces.new(hi)
    for i in range(len(pts)): j = (i + 1) % len(pts); bm.faces.new((lo[i], lo[j], hi[j], hi[i]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    o = g['mesh'](name, bm, mat)
    if bevel: m = o.modifiers.new('b', 'BEVEL'); m.width = bevel; m.segments = 2; m.limit_method = 'ANGLE'
    return o


def carbon(g, root, name='carbon', rough=.30):
    """2x2 twill under clear coat, with the violet-to-teal shift of the concept at grazing angles."""
    n = g['Nodes'](name); tc = n.add('TexCoord'); tc.object = root; sep = n.add('SeparateXYZ'); n.link(tc.outputs['Object'], sep.inputs[0])
    x, y, z = sep.outputs
    a, b = n.math('FLOOR', n.math('MULTIPLY', n.math('ADD', x, n.math('MULTIPLY', z, .6)), 150)), n.math('FLOOR', n.math('MULTIPLY', n.math('SUBTRACT', y, n.math('MULTIPLY', z, .6)), 150))
    tow = n.math('LESS_THAN', n.math('FLOORED_MODULO', n.math('ADD', a, b), 4), 1.5)
    weave = n.ramp(tow, [(0, (.010, .010, .013)), (1, (.027, .026, .033))])
    lw = n.add('LayerWeight'); lw.inputs[0].default_value = .35
    nz = n.add('TexNoise'); nz.inputs['Scale'].default_value = 1.3; n.link(tc.outputs['Object'], nz.inputs['Vector'])
    pearl = n.ramp(nz.outputs[0], [(.38, (.05, .30, .32)), (.55, (.26, .10, .60)), (.70, (.40, .16, .55))])
    mix = n.add('Mix', data_type='RGBA'); n.link(n.math('MULTIPLY', n.math('POWER', lw.outputs[1], 2.2), .55), mix.inputs[0]); n.link(weave, mix.inputs[6]); n.link(pearl, mix.inputs[7])
    return n.set(Base_Color=mix.outputs[2], Metallic=.8, Roughness=rough, Coat_Weight=1., Coat_Roughness=.03)


def ball(g, name, at, size, mat, seg=40):
    bm = bmesh.new(); bmesh.ops.create_uvsphere(bm, u_segments=seg, v_segments=seg // 2, radius=1, matrix=Matrix.Translation(at) @ Matrix.Diagonal((*size, 1)))
    return g['mesh'](name, bm, mat, True)


WING = ('wing', 'wing lip', 'flap', 'flap rib', 'end plate', 'end plate edge', 'pylon', 'pylon edge')


def nose(x, y=-2.345): return y + .56 * abs(x) ** 2.0        # the splitter follows the nose


def mirrored(half): return half + [(-x, y) for x, y in half[::-1] if abs(x) > 1e-6]


def build(g, M=Matrix()):
    root = bpy.data.objects.new('car', None); g['COL'].objects.link(root)
    m = materials(g); light, surface = g['light'], g['surface']
    cf, black = carbon(g, root), m['black']
    glass = surface('car glass', (.010, .012, .020), .04, .0, 1.); glass.node_tree.nodes['Principled BSDF'].inputs['Specular Tint'].default_value = (.80, .72, 1, 1)
    gb = glass.node_tree.nodes['Principled BSDF']; gb.inputs['Thin Film Thickness'].default_value = 430; gb.inputs['Thin Film IOR'].default_value = 1.9
    violet = light('car trim', 'under', g['VIOLET'], 1.1)
    anod = surface('violet anodised', (.17, .06, .46), .26, .9, .6)
    drl, lens = light('running light', 'head', g['ICE'], 30), light('projector', 'head', g['ICE'], 110)
    tail, strip = light('tail light', 'base', g['RED'], 14), light('sill lamp', 'under', (.55, .30, 1), 14)
    mesh_ = surface('mesh grille', (.002, .002, .003), 1); mesh_.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value = .08

    body = skin(g, 'body', loft(Y, BODY, 230, 90, bow), cf); cabin = skin(g, 'cabin', loft(YC, CABIN, 110, 54), cf)
    D = Drape(g, root, [body, cabin]); one, both = D.one, D.both
    one(cabin); one(body)

    # ---- arches and wheels
    for y, r in ((FRONT, RF), (REAR, RR)):
        for sx in (-1, 1):
            cut = g['lathe']('arch cut', [(0, 0), (r + .038, 0), (r + .038, .75), (0, .75)], black, (0, 0, 0), 72)
            cut.matrix_world = Matrix.Translation((sx * .60, y, r)) @ Matrix.Rotation(sx * math.pi / 2, 4, 'Y')
            b = body.modifiers.new('arch', 'BOOLEAN'); b.operation = 'DIFFERENCE'; b.object = cut; b.solver = 'EXACT'
            cut.hide_render = cut.hide_viewport = True; cut.parent = root
            outer = .972 if y == FRONT else 1.002
            for o in wheel(g, Matrix.Translation((sx * (outer - .14), y, r)) @ Matrix.Rotation(sx * math.pi / 2, 4, 'Y'), r, .28, m):
                w = o.matrix_world.copy(); o.parent = root; o.matrix_world = w
    # ---- glass
    screen = curve([(0, -.815), (.27, -.775), (.44, -.665), (.498, -.52), (.478, -.33), (.425, -.155), (.22, -.135), (0, -.13)], 6)
    D.patch('windscreen', 'top', mirrored(screen), glass, solid=1, pair=False)
    D.patch('side glass', 'left', curve([(-.47, .875), (-.30, .955), (-.05, 1.045), (.22, 1.078), (.46, 1.066), (.60, .955)], 8) + [(.40, .895), (0, .868)], glass, solid=1)
    D.patch('quarter glass', 'left', [(.655, .945), (.545, 1.050), (.68, 1.032), (.86, .985), (.80, .958)], glass, solid=1)
    D.patch('roof glass', 'top', curve([(.17, -.07), (.33, -.08), (.385, .06), (.38, .40), (.30, .62), (.17, .60), (.15, .25)], 8, True), glass, solid=1)
    D.line('wiper', 'top', [(-.30, -.765), (.02, -.40)], .006, black, .012, solid=1, pair=False)
    # roof scoop
    one(ball(g, 'scoop', (0, .34, 1.150), (.125, .52, .052), cf)); one(ball(g, 'scoop mouth', (0, -.095, 1.152), (.088, .05, .024), black)); one(ball(g, 'scoop lip', (0, -.075, 1.153), (.100, .05, .031), anod))
    # ---- lamps
    low = curve([(.475, -2.115), (.60, -2.085), (.73, -1.985), (.825, -1.84), (.872, -1.62)], 8)
    D.patch('lamp glass', 'top', low + curve([(.865, -1.615), (.76, -1.70), (.62, -1.88), (.50, -2.06)], 8), glass, .003, .010)
    q = [(a - .016, b + .012) for a, b in low]
    D.line('running light', 'top', q[1:-3], .0065, drl, .006, .012)
    D.line('eyebrow', 'top', curve([(.82, -1.665), (.74, -1.755), (.63, -1.90)], 8), .0035, light('eyebrow', 'head', g['ICE'], 14), .006, .012)
    h = D.hit('top', .715, -1.885)
    both(ball(g, 'projector', h[0] + Vector((0, 0, .004)), (.026, .026, .022), lens)); both(ball(g, 'projector ring', h[0] - Vector((0, 0, .004)), (.040, .040, .019), m['rim']))
    D.patch('tail lamp', 'top', [(.60, 1.985), (.74, 1.86), (.885, 1.70), (.945, 1.74), (.93, 1.86), (.80, 1.98), (.64, 2.06)], tail, .006, .010)
    D.line('tail lamp side', 'left', [(1.80, .845), (1.95, .80), (2.03, .70)], .010, tail, .004)
    # ---- nose
    mouth = curve([(0, .228), (.32, .232), (.52, .252), (.655, .315), (.63, .378), (.38, .412), (0, .422)], 6)
    D.patch('mouth', 'front', mirrored(mouth), mesh_, .004, .016, pair=False)
    for z, w in ((.372, .58), (.328, .61), (.284, .55)): D.line('bar', 'front', [(-w, z), (w, z)], .0050, m['silver'], .012, pair=False)
    D.line('mouth edge', 'front', [p for p in mirrored(mouth)] + [mouth[0]], .0065, cf, .006, pair=False)
    D.patch('corner duct', 'front', curve([(.64, .30), (.76, .315), (.82, .36), (.78, .245), (.66, .235)], 5, True), mesh_, .004, .012)
    one(slab(g, 'nose post', [(-.035, .235), (.035, .235), (.05, .41), (-.05, .41)], -2.312, -2.24, cf, 'xz'))
    front = [(x, nose(x)) for x in np.linspace(0, .97, 26)]
    one(slab(g, 'splitter', mirrored(front + [(1.0, -1.76), (.80, -1.72), (0, -1.9)]), .078, .098, cf))
    one(g['tube']('splitter edge', [(x, y, .088) for x, y in [(-a, b) for a, b in front[::-1]] + front[1:]], .0060, violet))
    both(slab(g, 'splitter fence', [(-1.98, .09), (-1.755, .09), (-1.745, .235), (-1.80, .215)], .985, .997, cf, 'yz'))
    both(g['tube']('fence edge', [(1.0, -1.98, .098), (1.0, -1.80, .218), (1.0, -1.745, .238)], .005, violet))
    both(g['tube']('strut', [(.30, -2.29, .097), (.29, -2.262, .19)], .0045, m['silver']))
    for z, k in ((.345, 0), (.235, .015)):
        both(slab(g, 'canard', [(.84, -2.03), (.945 + k, -1.90), (1.005 + k, -1.755), (.93, -1.745)], z, z + .007, cf)); both(g['tube']('canard lip', [(.86, -2.02, z + .006), (.945 + k, -1.90, z + .012), (1.005 + k, -1.755, z + .03)], .0045, m['silver']))
    # ---- hood
    D.patch('hood scoop', 'top', curve([(0, -1.80), (.085, -1.785), (.135, -1.70), (0, -1.665), (-.135, -1.70), (-.085, -1.785)], 6, True), mesh_, .004, .012, pair=False)
    D.line('scoop brow', 'top', curve([(-.150, -1.735), (-.125, -1.685), (0, -1.650), (.125, -1.685), (.150, -1.735)], 6), .011, cf, .004, pair=False)
    for x, y in ((.36, -1.62), (.415, -1.40), (.455, -1.18)):
        e = [(x + .098 * math.cos(t) - .012 * math.sin(t), y + .034 * math.sin(t) + .030 * math.cos(t)) for t in np.linspace(0, math.tau, 28, False)]
        D.patch('hood vent', 'top', e, mesh_, .004, .010); D.line('vent brow', 'top', e[2:14], .0075, cf, .003, .012)
    for i in range(6): D.line('louvre', 'top', [(.775 + .004 * i, -1.13 + .062 * i), (.885, -1.105 + .062 * i)], .0085, black, .001)
    m['badge'] = light('badge silver', 'base', (.78, .74, 1), .55)      # catches light a mirror would miss
    b = m['badge'].node_tree.nodes['Principled BSDF']; b.inputs['Base Color'].default_value = (.72, .72, .78, 1); b.inputs['Roughness'].default_value = .35; b.inputs['Metallic'].default_value = .4
    snake_badge(g, D, m, .535, .150)
    lettering(g, D, 'VIPER', HERE + '/../app/src/main/res/font/orbitron.ttf', (.03, .535), .150, .22, m['badge'])
    D.line('hood shut line', 'top', curve([(.47, -2.11), (.25, -2.20), (0, -2.232)], 8), .0035, black, .0005)
    D.line('hood shut line', 'top', curve([(.865, -1.62), (.74, -1.36), (.66, -1.0), (.60, -.80)], 8), .0030, black, .0005)
    # ---- flanks
    D.line('door', 'left', curve([(-.50, .775), (-.60, .58), (-.52, .30), (-.40, .235)], 8), .0032, black, .0005); D.line('door', 'left', curve([(.62, .80), (.74, .62), (.66, .36), (.56, .25)], 8), .0032, black, .0005)
    D.line('belt light', 'left', curve([(-.80, .375), (-.30, .405), (.25, .455), (.90, .545)], 8), .0055, violet, .001)
    D.patch('side duct', 'left', [(-.955, .575), (-.62, .625), (-.77, .515), (-.90, .405), (-.955, .39)], mesh_, .004, .012)
    both(g['tube']('duct blade', [(.985, -.955, .555), (.985, -.80, .570), (.955, -.60, .632)], .012, m['silver'], [.7, 1, .3])); both(g['tube']('duct blade', [(.985, -.95, .47), (.975, -.80, .475), (.945, -.70, .50)], .009, m['silver'], [.7, 1, .3]))
    D.line('sill lamp', 'left', [(.60, .335), (.80, .262)], .009, strip, .004)
    D.line('sill light', 'left', curve([(-.90, .170), (-.2, .185), (.45, .205), (.85, .26)], 8), .0050, m['silver'], .002)
    blade = [(.80, -.98), (1.02, -.98), (1.005, -.80), (.985, -.3), (.985, .40), (1.035, .78), (1.045, .95), (.80, .95)]
    both(slab(g, 'skirt', blade, .078, .100, cf)); both(g['tube']('skirt edge', [(x + .003, y, .090) for x, y in blade[1:-1]], .0058, violet))
    both(slab(g, 'skirt fin', [(.50, .09), (.95, .09), (.955, .33), (.88, .325), (.72, .19)], 1.018, 1.030, cf, 'yz')); both(g['tube']('fin edge', [(1.03, .50, .10), (1.03, .72, .195), (1.03, .88, .33), (1.03, .955, .335)], .0050, violet))
    # mirrors
    both(g['tube']('mirror stalk', [(.735, -.66, .80), (.80, -.675, .90), (.875, -.66, .955)], .014, cf, [1.4, .8, .8])); both(ball(g, 'mirror', (.925, -.64, .972), (.108, .062, .044), cf)); both(ball(g, 'mirror cap', (.965, -.655, .955), (.066, .052, .026), anod))
    # ---- haunches and tail
    D.patch('haunch intake', 'top', [(.665, .62), (.80, .69), (.835, .83), (.70, .80)], mesh_, .004, .010); D.line('intake brow', 'top', [(.655, .60), (.70, .805), (.845, .84)], .008, cf, .003)
    D.patch('haunch intake', 'top', [(.74, .93), (.845, .99), (.885, 1.15), (.785, 1.07)], mesh_, .004, .010); D.line('intake brow', 'top', [(.73, .91), (.783, 1.08), (.892, 1.165)], .008, cf, .003)
    for i in range(5): D.line('engine louvre', 'top', [(.17 + .012 * i, .98 + .085 * i), (.36 - .02 * i, 1.02 + .085 * i)], .010, black, -.002)
    D.patch('tail panel', 'back', mirrored(curve([(0, .42), (.45, .42), (.68, .48), (.66, .66), (.40, .70), (0, .71)], 5)), mesh_, .004, .02, pair=False)
    D.line('tail bar', 'back', [(-.62, .665), (.62, .665)], .009, tail, .012, pair=False)
    one(slab(g, 'diffuser', mirrored([(0, 1.75), (.95, 1.75), (.95, 2.20), (.72, 2.36), (0, 2.38)]), .16, .18, cf)); both(g['tube']('diffuser edge', [(.955, 1.78, .175), (.955, 2.20, .175), (.72, 2.365, .175)], .006, violet))
    # ---- wing
    foil = curve([(1.86, 1.176), (1.90, 1.198), (2.05, 1.214), (2.20, 1.236), (2.27, 1.256), (2.20, 1.222), (2.05, 1.186), (1.90, 1.168)], 5, True)
    one(slab(g, 'wing', foil, -.985, .985, cf, 'yz', 0)); one(g['tube']('wing lip', [(-.985, 1.862, 1.177), (.985, 1.862, 1.177)], .006, m['silver']))
    both(slab(g, 'flap', [(2.24, 1.292), (2.27, 1.290), (2.375, 1.352), (2.372, 1.366)], .20, .965, cf, 'yz')); both(slab(g, 'flap rib', [(1.98, 1.21), (2.24, 1.24), (2.36, 1.350), (2.24, 1.292)], .575, .585, cf, 'yz'))
    plate = [(1.80, 1.185), (1.86, 1.235), (2.34, 1.385), (2.415, 1.385), (2.415, 1.10), (2.36, 1.05), (2.20, 1.055), (2.10, 1.13), (1.84, 1.140)]
    both(slab(g, 'end plate', plate, .985, 1.000, anod, 'yz')); both(g['tube']('end plate edge', [(1.002, *p) for p in plate[:5]], .0045, violet))
    pylon = [(1.12, .925), (1.68, .905), (1.86, 1.06), (2.16, 1.236), (1.93, 1.212), (1.74, 1.12), (1.42, .965)]
    both(slab(g, 'pylon', pylon, .262, .280, cf, 'yz')); both(g['tube']('pylon edge', [(.281, *p) for p in curve([pylon[0], pylon[6], pylon[5], pylon[4]], 8)], .0055, violet))
    for o in root.children:
        if o.name.split('.')[0] in WING: o.matrix_basis = Matrix.Translation((0, -.10, -.055)) @ o.matrix_basis
    root.matrix_world = M
    bpy.context.view_layer.update()
    return root
