"""The car in the foreground: a carbon Viper with a Zonda tail, modelled from the owner's concept views.

Outlines are kept as the pixels they were traced at, so any part can be checked against its view:
S() side, T() top, F() front, B() back turn those pixels into metres. The body and cabin are lofted;
vents, lamps and windows are really cut into them. Nose -Y, left side +X, tyres on z = 0.

scene.py parks it on the deck, studio.py looks at it alone, asset.py saves it as a .blend and a .glb.
"""
import math, os
import bpy, bmesh
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
from mathutils.geometry import delaunay_2d_cdt
from scipy.interpolate import CubicSpline, PchipInterpolator

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = HERE + '/../app/src/main/res/font/orbitron.ttf'
FRONT, REAR, RF, RR = -1.424, 1.424, .342, .352             # axles and tyre radii

S = lambda *p: [((x - 700) / 255, (567 - y) / 255) for x, y in p]                    # (y, z)
T = lambda *p: [((380 - y) / 239, (x - 145) / 239 - 2.365) for x, y in p]            # (x, y)
F = lambda *p: [((672 - x) / 374, float(np.interp(y, [130, 385, 478, 525, 598, 640], [1.2, .70, .515, .40, .243, .085]))) for x, y in p]    # (x, z)
B = lambda *p: [((672 - x) / 415, (655 - y) / 415) for x, y in p]                    # (x, z)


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
    """Five deep windows and five split ones between ten spokes, edged in light. +Z of M points out of the car."""
    k = R * .80                                            # rim radius
    big, small, under = [], [], []
    for i in range(5):
        a, b = i * 72, i * 72 + 36
        small.append([(.955 * k, a - 14.5), (.955 * k, a + 14.5), (.67 * k, a + 13), (.67 * k, a - 13)])
        under.append([(.595 * k, a - 12.5), (.595 * k, a + 12.5), (.31 * k, a + 8), (.31 * k, a - 8)])
        big.append([(.955 * k, b - 14.5), (.955 * k, b + 14.5), (.62 * k, b + 15.5), (.29 * k, b + 13), (.29 * k, b - 13), (.62 * k, b - 15.5)])
    z = W / 2
    parts = [flat(g, 'rim', [[polar(k, i * 3) for i in range(120)]] + [outline(p) for p in big + small + under], .014, .004, m['rim'], M @ Matrix.Translation((0, 0, z - .028)))]
    lit = M @ Matrix.Translation((0, 0, z - .012))
    for p in small: parts.append(wire(g, 'rim light', outline(p), .0034, m['wheel'], lit, True))
    for p in big: n = outline(p[:2]); parts.append(wire(g, 'rim light', [polar(*p[5])] + n[:len(n) // 2] + [polar(*p[1]), polar(*p[2])], .0034, m['wheel'], lit))
    for i in range(5):                                     # polished edges along every spoke
        for t in (-1, 1):
            for r0, a0, r1, a1 in ((.32, 9.5, .60, 14), (.32, 21.5, .60, 19)): parts.append(wire(g, 'spoke edge', [polar(r0 * k, i * 72 + t * a0), polar(r1 * k, i * 72 + t * a1)], .0018, m['silver'], lit))

    def spin(name, prof, mat, seg=96):
        o = g['lathe'](name, prof, mat, (0, 0, 0), seg); o.matrix_world = M
        for f in o.data.polygons: f.use_smooth = True
        parts.append(o); return o
    spin('tyre', [(k * .99, z - .03), (k, z - .006), (k * 1.03, z + .002), (.88 * R, z + .005), (.94 * R, z - .002), (.98 * R, z - .016), (R, z - .038),
                  (R, -z + .038), (.98 * R, -z + .016), (.94 * R, -z), (k, -z)], m['tyre'], 128)
    for x in (-.075, -.03, .03, .075): spin('groove', [(R + .0004, x - .004), (R + .0004, x + .004)], m['black'])
    spin('lip', [(k * .955, z - .014), (k * .975, z - .004), (k, z + .001), (k * 1.02, z - .004)], m['silver'])
    spin('barrel', [(k * .97, z - .02), (k * .93, z - .06), (k * .93, -z)], m['barrel'])
    spin('back', [(0, -z + .03), (k * .95, -z + .03)], m['black'])
    spin('disc', [(.10 * R, .0), (.66 * k, .0), (.66 * k, .022), (.10 * R, .022)], m['disc'])
    spin('hub', [(0, z - .002), (.045 * R, z - .002), (.055 * R, z - .010), (.09 * R, z - .010), (.10 * R, z), (.13 * R, z), (.155 * R, z - .012), (.24 * k, z - .02), (.28 * k, z - .03)], m['rim'], 48)
    spin('hub ring', [(.108 * R, z + .001), (.120 * R, z + .001)], m['silver'], 48)
    for i in range(5):
        a = math.radians(i * 72); parts.append(ball(g, 'lug', (0, 0, 0), (.008, .008, .006), m['silver'], 12)); parts[-1].matrix_world = M @ Matrix.Translation((.19 * R * math.sin(a), .19 * R * math.cos(a), z - .012))
    for a0, a1 in ((20, 160), (200, 340)):                 # the painted arcs on the sidewall
        pts = [(*polar(.900 * R, a0 + (a1 - a0) * i / 48), 0) for i in range(49)]
        parts.append(wire(g, 'sidewall', pts, .0080, m['sidewall'], M @ Matrix.Translation((0, 0, z - .001))))
    for base in (0, 180):                                  # and the name, top and bottom
        for i, ch in enumerate('VIPER'):
            c = bpy.data.curves.new('tyre letter', 'FONT'); c.body = ch; c.font = bpy.data.fonts.load(FONT, check_existing=True); c.size = .075 * R; c.align_x = 'CENTER'; c.align_y = 'CENTER'; c.extrude = .0008; c.materials.append(m['sidewall'])
            o = bpy.data.objects.new('tyre letter', c); g['COL'].objects.link(o); a = (i - 2) * 5.2
            o.matrix_world = M @ Matrix.Rotation(math.radians(base - a), 4, 'Z') @ Matrix.Translation((0, .905 * R, z + .0045)); parts.append(o)
    b = outline([(.66 * k, 60), (.66 * k, 118), (.42 * k, 118), (.42 * k, 60)])
    parts.append(flat(g, 'caliper', [b], .03, .008, m['caliper'], M @ Matrix.Translation((0, 0, .035))))
    return parts


# ---------------------------------------------------------------- materials
def tile(name, px, rough=False):
    """A small repeating texture, packed into the file so it travels with the car."""
    im = bpy.data.images.new(name, px.shape[1], px.shape[0]); a = np.ones((*px.shape[:2], 4), np.float32); a[..., :3] = px
    im.pixels.foreach_set(a.ravel()); im.update(); im.pack(); return im


def twill(n=256, tows=8):
    y, x = np.mgrid[0:n, 0:n] / n * tows; over = (np.floor(x) + np.floor(y)) % 4 < 2
    fibre = np.where(over, np.abs((x % 1) - .5), np.abs((y % 1) - .5)); shade = (1 - fibre * .9) * np.where(over, 1, .55)
    return np.repeat((.46 * shade)[..., None], 3, 2) * [.98, .97, 1.06]


def honeycomb(n=256):
    y, x = np.mgrid[0:n, 0:n] / n; d = np.full((n, n), 9.); e = d.copy()
    for i in range(-1, 6):
        for j in range(-1, 6):
            cx, cy = (i + (j % 2) * .5) / 4, j / 4; r = np.hypot((x - cx), (y - cy)); e = np.where(r < d, d, np.minimum(e, r)); d = np.minimum(d, r)
    return np.repeat(np.where(e - d < .035, .42, .004)[..., None], 3, 2)


def textured(g, name, image, scale, portable, **kw):
    n = g['Nodes'](name); uv = n.add('UVMap'); uv.uv_map = 'UVMap'; mp = n.add('Mapping'); mp.inputs['Scale'].default_value = (scale, scale, scale)
    n.link(uv.outputs[0], mp.inputs[0]); t = n.add('TexImage'); t.image = image; n.link(mp.outputs[0], t.inputs[0]); col = t.outputs[0]
    if name == 'carbon' and not portable:                  # the concept's violet-to-teal shift where the paint turns away
        tc = n.add('TexCoord'); nz = n.add('TexNoise'); nz.inputs['Scale'].default_value = 1.4; n.link(tc.outputs['Object'], nz.inputs['Vector'])
        pearl = n.ramp(nz.outputs[0], [(.36, (.08, .34, .36)), (.50, (.24, .14, .55)), (.66, (.42, .22, .58))])
        lw = n.add('LayerWeight'); lw.inputs[0].default_value = .30; mix = n.add('Mix', data_type='RGBA')
        n.link(n.math('MULTIPLY', n.math('POWER', lw.outputs[1], 2.0), .50), mix.inputs[0]); n.link(col, mix.inputs[6]); n.link(pearl, mix.inputs[7]); col = mix.outputs[2]
    return n.set(Base_Color=col, **kw)


def materials(g, portable=False):
    surface, light = g['surface'], g['light']
    glass = surface('glass', (.012, .014, .022), .03, 0, 1.); b = glass.node_tree.nodes['Principled BSDF']
    b.inputs['Alpha'].default_value = .52; b.inputs['Thin Film Thickness'].default_value = 420; b.inputs['Thin Film IOR'].default_value = 1.8
    lens = surface('lamp lens', (.30, .33, .40), .02, 0, 1.); lens.node_tree.nodes['Principled BSDF'].inputs['Alpha'].default_value = .10
    return {'rim': surface('rim', (.075, .072, .088), .24, 1, .6), 'silver': surface('polished', (.62, .62, .68), .16, 1),
            'tyre': surface('tyre', (.013, .013, .015), .62), 'black': surface('black', (.005, .005, .006), .85),
            'barrel': surface('barrel', (.10, .06, .22), .3, .9), 'disc': surface('disc', (.32, .32, .35), .28, 1),
            'caliper': surface('caliper', (.16, .03, .5), .3, .2, 1), 'sidewall': surface('sidewall', (.24, .15, .66), .45),
            'anod': surface('violet anodised', (.13, .055, .34), .30, .8, .6), 'cloth': surface('seat', (.030, .026, .045), .7), 'glass': glass, 'lens': lens,
            'carbon': textured(g, 'carbon', tile('carbon twill', twill()), 30, portable, Metallic=.85, Roughness=.38, Coat_Weight=1., Coat_Roughness=.03),
            'comb': textured(g, 'honeycomb', tile('honeycomb', honeycomb()), 9, portable, Roughness=.5, Metallic=.5),
            'wheel': light('wheel light', 'wheel', g['WHITE'], 2.4), 'violet': light('violet trim', 'under', g['VIOLET'], .8),
            'drl': light('running light', 'head', g['ICE'], 30), 'beam': light('projector', 'head', g['ICE'], 60), 'brow': light('lamp brow', 'head', g['ICE'], 5),
            'tail': light('tail light', 'base', g['RED'], 7), 'strip': light('sill light', 'under', (.55, .34, 1), 9), 'red': surface('reflector', (.30, .006, .012), .25, 0, 1),
            'clear': surface('clear lamp', (.36, .36, .40), .18, .3, 1), 'mark': g['light']('wordmark', 'base', (.78, .74, 1), .30)}


# ---------------------------------------------------------------- surfaces
#      nose                                                                                                      tail
Y = [-2.300, -2.270, -2.200, -2.080, -1.850, -1.424, -1.050, -.600, .000, .550, 1.000, 1.424, 1.760, 1.930, 2.030, 2.095, 2.135]
BODY = [  # half section, (x table, z table): centre, valley, fender crest, shoulder, waist, sill, floor
    ([0] * 17, [.440, .505, .585, .672, .768, .858, .850, .845, .845, .880, .930, .870, .815, .785, .765, .690, .560]),
    ([.30, .32, .35, .40, .44, .46, .50, .59, .62, .56, .46, .46, .46, .46, .44, .42, .40], [.438, .495, .568, .640, .722, .800, .808, .772, .768, .805, .845, .805, .780, .770, .757, .685, .555]),
    ([.56, .60, .65, .71, .76, .79, .80, .80, .80, .81, .82, .82, .80, .77, .74, .71, .68], [.430, .470, .535, .625, .748, .835, .800, .752, .765, .800, .862, .905, .845, .815, .795, .700, .555]),
    ([.66, .71, .79, .88, .955, .985, .945, .905, .900, .925, .965, .990, .975, .955, .930, .900, .860], [.390, .410, .445, .500, .585, .670, .660, .640, .650, .680, .715, .735, .710, .690, .665, .620, .520]),
    ([.67, .72, .80, .88, .950, .985, .930, .880, .865, .890, .950, .985, .985, .970, .950, .925, .890], [.330, .335, .345, .365, .400, .440, .430, .410, .410, .420, .450, .470, .490, .500, .500, .490, .470]),
    ([.66, .71, .79, .86, .925, .960, .950, .930, .920, .930, .950, .965, .930, .900, .870, .850, .820], [.215, .205, .195, .185, .180, .190, .185, .175, .175, .180, .185, .220, .215, .235, .255, .275, .300]),
    ([.60, .65, .72, .80, .860, .880, .880, .870, .870, .870, .880, .890, .850, .820, .790, .770, .740], [.150, .140, .130, .120, .115, .115, .115, .115, .115, .115, .120, .150, .205, .235, .265, .300, .345]),
]
YC = [-1.095, -.95, -.72, -.50, -.345, -.10, .16, .39, .55, .66, .90, 1.18, 1.45]
CABIN = [  # centre (a shallow channel for the scoop), roof crown, roof edge, glass middle, belt, buried foot
    ([0] * 13, [.822, .902, 1.018, 1.105, 1.145, 1.158, 1.142, 1.104, 1.053, 1.012, .975, .925, .85]),
    ([.12, .17, .22, .24, .25, .25, .25, .23, .21, .19, .16, .13, .10], [.820, .897, 1.009, 1.108, 1.165, 1.190, 1.177, 1.131, 1.068, 1.012, .970, .919, .845]),
    ([.24, .33, .41, .435, .435, .43, .42, .39, .36, .34, .30, .24, .18], [.812, .872, .968, 1.075, 1.134, 1.160, 1.150, 1.103, 1.040, .990, .950, .900, .83]),
    ([.34, .45, .53, .555, .570, .572, .55, .50, .45, .42, .38, .31, .24], [.800, .832, .888, .955, .985, 1.003, .998, .970, .938, .920, .890, .855, .80]),
    ([.40, .52, .605, .645, .660, .662, .640, .585, .53, .49, .44, .37, .29], [.785, .788, .795, .805, .825, .852, .880, .900, .892, .880, .860, .830, .78]),
    ([.42, .54, .625, .665, .680, .684, .662, .607, .55, .51, .46, .39, .31], [.70] * 13),
]
YS = [-.373, -.314, -.196, -.078, .078, .196, .32, .47, .627, .80, .90, .945]
SCOOP = [  # a slim intake with a crowned top that narrows into the spine: centre, crown, shoulder, foot, buried
    ([0] * 12, [1.231, 1.239, 1.245, 1.247, 1.239, 1.224, 1.195, 1.153, 1.110, 1.066, 1.020, .985]),
    ([.080, .082, .084, .085, .085, .085, .085, .080, .070, .045, .020, .006], [1.227, 1.235, 1.241, 1.243, 1.235, 1.220, 1.191, 1.149, 1.106, 1.062, 1.017, .983]),
    ([.132, .135, .137, .138, .138, .138, .138, .130, .115, .076, .036, .010], [1.207, 1.215, 1.221, 1.222, 1.214, 1.199, 1.170, 1.127, 1.084, 1.042, 1.002, .976]),
    ([.148, .150, .151, .152, .152, .152, .153, .185, .215, .150, .085, .025], [1.178, 1.176, 1.172, 1.168, 1.160, 1.145, 1.118, 1.066, 1.016, .990, .974, .966]),
    ([.148, .150, .151, .152, .152, .152, .155, .195, .228, .162, .092, .028], [1.105, 1.10, 1.10, 1.10, 1.09, 1.08, 1.05, .99, .95, .93, .93, .93]),
]


def loft(ys, tables, ny, nu, warp=None):
    """Half sections splined around, then along; returns a mirrored vertex grid."""
    yy = np.linspace(ys[0], ys[-1], ny); grid = []
    X = np.stack([PchipInterpolator(ys, x)(yy) for x, _ in tables], 1); Z = np.stack([PchipInterpolator(ys, z)(yy) for _, z in tables], 1)
    for x, z, y in zip(X, Z, yy):
        d = np.r_[0, np.cumsum(np.sqrt(np.hypot(np.diff(x), np.diff(z))) + 1e-4)]
        c = CubicSpline(d, np.c_[x, z], bc_type=((1, (1.6 * math.sqrt(max(x[1], .01)), 0)), 'natural'))(np.linspace(0, d[-1], nu))
        c[0, 0] = 0
        half = np.c_[np.maximum(c[:, 0], 0), np.full(nu, y), c[:, 1]]
        if warp: half[:, 1] += warp(half[:, 0], y)
        grid.append(np.vstack([half[::-1], (half * [-1, 1, 1])[1:]]))
    return np.array(grid)


def bow(x, y):
    """In plan the nose is an arrow with rounded corners; the tail curves gently round."""
    x = np.abs(x)
    return np.clip((-1.45 - y) / .85, 0, 1) ** 1.2 * (.13 * x ** 2 + .42 * x ** 6) - np.clip((y - 1.5) / .63, 0, 1) ** 1.3 * (.05 * x ** 2 + .20 * x ** 6)


def skin(g, name, grid, mat):
    bm = bmesh.new(); vs = [[bm.verts.new(p) for p in row] for row in grid]
    for a, b in zip(vs, vs[1:]):
        n = len(a)
        for i in range(n): bm.faces.new((a[i], a[(i + 1) % n], b[(i + 1) % n], b[i]))   # the last strip is the floor
    bm.faces.new(vs[0][::-1]); bm.faces.new(vs[-1])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return g['mesh'](name, bm, mat, True)


def curve(pts, n=8, closed=False):
    """Smooth 2D line through a few points."""
    p = np.array(pts + pts[:1] if closed else pts, float); d = np.r_[0, np.cumsum(np.hypot(*np.diff(p, axis=0).T))]
    c = CubicSpline(d, p, bc_type='periodic' if closed else 'natural')(np.linspace(0, d[-1], n * (len(p) - 1) + 1))
    return [tuple(q) for q in (c[:-1] if closed else c)]


def eased(pts, r, n=5):
    """A line with its corners rounded off."""
    p = [Vector(q) for q in pts]; out = [p[0]]
    for a, b, c in zip(p, p[1:], p[2:]):
        k = min(r, (a - b).length * .48, (c - b).length * .48); u, v = b + (a - b).normalized() * k, b + (c - b).normalized() * k
        out += [u * (1 - t) ** 2 + b * 2 * t * (1 - t) + v * t * t for t in np.linspace(0, 1, n)]
    return [tuple(q) for q in out + [p[-1]]]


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


def ball(g, name, at, size, mat, seg=40):
    bm = bmesh.new(); bmesh.ops.create_uvsphere(bm, u_segments=seg, v_segments=seg // 2, radius=1, matrix=Matrix.Translation(at) @ Matrix.Diagonal((*size, 1)))
    return g['mesh'](name, bm, mat, True)


def mirrored(half): return half + [(-x, y) for x, y in half[::-1] if abs(x) > 1e-6]


AIM = {'top': (lambda a, b: (a, b, 3), (0, 0, -1)), 'left': (lambda a, b: (3, a, b), (-1, 0, 0)), 'front': (lambda a, b: (a, -4, b), (0, 1, 0)), 'back': (lambda a, b: (a, 4, b), (0, -1, 0))}


def inside(q, x, y):
    (x0, y0), (x1, y1) = q.T, np.roll(q, -1, 0).T; k = (y0 > y) != (y1 > y)
    return np.count_nonzero(x < (x1[k] - x0[k]) * (y - y0[k]) / (y1[k] - y0[k]) + x0[k]) % 2 == 1


class Shop:
    """Fits parts to the bodywork by dropping 2D outlines onto it, and sorts them into named groups."""
    def __init__(self, g, solids):
        self.g, self.group, self.parts = g, 'Body', {}
        dg = bpy.context.evaluated_depsgraph_get(); self.trees = [BVHTree.FromObject(o, dg) for o in solids]

    def one(self, o): self.parts.setdefault(self.group, []).append(o); return o

    def both(self, o):
        m = o.copy(); self.g['COL'].objects.link(m); m.matrix_basis = Matrix.Scale(-1, 4, (1, 0, 0)) @ o.matrix_basis
        self.one(m); return self.one(o)

    def hit(self, side, a, b, solid=None):
        o, d = AIM[side][0](a, b), Vector(AIM[side][1]); best = None
        for t in (self.trees if solid is None else [self.trees[solid]]):
            p, n, _, dist = t.ray_cast(Vector(o), d)
            if p and (best is None or dist < best[2]): best = (p, n if n.dot(d) < 0 else -n, dist)
        return best

    def grid(self, poly, step):
        q = np.array(poly, float); edge = []
        for a, b in zip(q, np.roll(q, -1, 0)):
            n = max(1, int(np.hypot(*(b - a)) / step)); edge += [a + (b - a) * i / n for i in range(n)]
        e = np.array(edge); pts = [Vector(p) for p in edge]; lo, hi = q.min(0), q.max(0)
        for x in np.arange(lo[0] + step / 2, hi[0], step):
            for y in np.arange(lo[1] + step / 2, hi[1], step):
                if inside(q, x, y) and np.min(np.hypot(*(e - (x, y)).T)) > step * .5: pts.append(Vector((x, y)))
        vs, es, fs, *_ = delaunay_2d_cdt(pts, [], [list(range(len(edge)))], 1, 1e-6)
        return vs, fs

    def patch(self, name, side, poly, mat, lift=.003, step=.014, solid=None, pair=True):
        """A panel that follows the body inside a 2D outline."""
        vs, fs = self.grid(poly, step); bm = bmesh.new(); bv = []
        for v in vs:
            h = self.hit(side, v.x, v.y, solid); bv.append(bm.verts.new(h[0] + h[1] * lift) if h else None)
        for f in fs:
            k = [bv[i] for i in f]
            if None not in k and max((a.co - b.co).length for a in k for b in k) < step * 10: bm.faces.new(k)
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        if len(bm.faces) and sum((f.normal.dot(Vector(AIM[side][1])) for f in bm.faces)) > 0: bmesh.ops.reverse_faces(bm, faces=bm.faces)
        o = self.g['mesh'](name, bm, mat, True)
        return self.both(o) if pair else self.one(o)

    def pocket(self, side, poly, depth, floor, wall, step=.016, solid=None, pair=True):
        """A cutter: straight walls along the view, a floor that follows the body `depth` down (a number or f(a, b))."""
        vs, fs = self.grid(poly, step); d = Vector(AIM[side][1]); bm = bmesh.new(); up, dn = [], []
        for v in vs:
            h = self.hit(side, v.x, v.y, solid)
            if not h: raise ValueError(f'pocket misses the body at {side} {tuple(v)}')
            k = depth(v.x, v.y) if callable(depth) else depth
            up.append(bm.verts.new(h[0] - d * .03)); dn.append(bm.verts.new(h[0] + d * k))
        count = {}
        for f in fs:
            bm.faces.new([up[i] for i in f]); bm.faces.new([dn[i] for i in f]).material_index = 1
            for a, b in zip(f, f[1:] + f[:1]): count[frozenset((a, b))] = count.get(frozenset((a, b)), 0) + 1
        for e, c in count.items():
            if c == 1: a, b = e; bm.faces.new((up[a], up[b], dn[b], dn[a]))
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        if pair:
            geo = bmesh.ops.duplicate(bm, geom=bm.verts[:] + bm.edges[:] + bm.faces[:])['geom']
            for v in geo:
                if isinstance(v, bmesh.types.BMVert): v.co.x *= -1
            bmesh.ops.reverse_faces(bm, faces=[f for f in geo if isinstance(f, bmesh.types.BMFace)])
        o = self.g['mesh']('cutter', bm, wall); o.data.materials.append(floor); return o

    def cut(self, solid, cutters):
        """Carves the cutters out of a solid and gives the new faces the cutters' own materials."""
        for c in cutters:
            m = solid.modifiers.new('cut', 'BOOLEAN'); m.operation = 'DIFFERENCE'; m.object = c; m.solver = 'EXACT'; m.material_mode = 'TRANSFER'
        bpy.context.view_layer.update(); me = bpy.data.meshes.new_from_object(solid.evaluated_get(bpy.context.evaluated_depsgraph_get()))
        solid.modifiers.clear(); solid.data = me; me.set_sharp_from_angle(angle=math.radians(38))

    def line(self, name, side, pts, r, mat, lift=.0, step=.02, solid=None, pair=True):
        out = []
        for i, (a, b) in enumerate(zip(pts, pts[1:])):
            n = max(1, int(math.dist(a, b) / step))
            for j in range(n + (i == len(pts) - 2)):
                h = self.hit(side, a[0] + (b[0] - a[0]) * j / n, a[1] + (b[1] - a[1]) * j / n, solid)
                if h: out.append(h[0] + h[1] * lift)
        o = self.g['tube'](name, out, r, mat)
        return self.both(o) if pair else self.one(o)


def band(pts, w):
    """A ribbon's outline around a line."""
    p = np.array(pts); t = np.gradient(p, axis=0); n = np.c_[-t[:, 1], t[:, 0]] / np.hypot(*t.T)[:, None] * w / 2
    return [tuple(q) for q in np.vstack([p + n, (p - n)[::-1]])]


def lettering(g, D, body, at, height, slant, rise, mat):
    """A wordmark laid onto both flanks; the right side is spelled backwards first so it reads forwards."""
    c = bpy.data.curves.new('word', 'FONT'); c.body = body; c.font = bpy.data.fonts.load(FONT, check_existing=True); c.size = 1; c.resolution_u = 6
    o = bpy.data.objects.new('word', c); g['COL'].objects.link(o); bpy.context.view_layer.update()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get())); bpy.data.objects.remove(o)
    w = max(v.co.x for v in me.vertices); k = height / max(v.co.y for v in me.vertices)
    for right in (False, True):
        bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.triangulate(bm, faces=bm.faces)
        bmesh.ops.subdivide_edges(bm, edges=[e for e in bm.edges if e.calc_length() * k > .02], cuts=3)
        for v in bm.verts:
            u = (v.co.x + v.co.y * slant - w / 2) * k * (-1 if right else 1); h = D.hit('left', at[0] + u, at[1] + v.co.y * k + (-u if right else u) * rise * (-1 if right else 1), 0); v.co = h[0] + h[1] * .003
            if right: v.co.x *= -1
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces); D.one(g['mesh']('wordmark', bm, mat))


def snake_badge(g, D, m, cz, w):
    """A viper's face in a shield, drawn for this car."""
    put = lambda pts: [(x * w, cz + z * w) for x, z in pts]
    shield = [(0, .36), (.30, .34), (.50, .40), (.50, .02), (.36, -.24), (0, -.42)]
    head = [(0, .24), (.12, .27), (.26, .24), (.37, .14), (.33, .02), (.22, -.06), (.16, -.20), (.08, -.29), (0, -.32)]
    D.patch('badge field', 'front', put(mirrored(shield)), m['black'], .003, .008, pair=False)
    D.line('badge rim', 'front', put(mirrored(shield) + shield[:1]), .0032, m['silver'], .004, .01, pair=False)
    D.patch('badge viper', 'front', put(mirrored(head)), m['mark'], .006, .006, pair=False)
    D.patch('badge eye', 'front', put([(.05, .0), (.27, .15), (.29, .05), (.16, -.03)]), m['violet'], .009, .005)


# ---------------------------------------------------------------- the car
def build(g, M=Matrix(), portable=False):
    m = materials(g, portable); cf, black, comb, violet, silver, anod = (m[k] for k in ('carbon', 'black', 'comb', 'violet', 'silver', 'anod'))
    tube, COL = g['tube'], g['COL']
    body = skin(g, 'body', loft(Y, BODY, 260, 96, bow), cf); cabin = skin(g, 'cabin', loft(YC, CABIN, 150, 60), cf); air = loft(YS, SCOOP, 90, 30); rake = lambda z: (1.231 - z) * .42
    air[..., 1] += np.clip((-.22 - air[..., 1]) / .15, 0, 1) * rake(air[..., 2]); scoop = skin(g, 'scoop', air, cf)
    D = Shop(g, [body, cabin, scoop]); one, both = D.one, D.both
    ramp = lambda y0, y1, d0, d1: (lambda a, b: d0 + (d1 - d0) * min(1, max(0, (b - y0) / (y1 - y0))))

    # ---- what gets cut out of the body
    cut = []
    mouth = curve(F((672, 526), (560, 526), (490, 527), (455, 540), (436, 568), (446, 586), (500, 596), (600, 598), (672, 598)), 5)
    cut.append(D.pocket('front', mirrored(mouth), .10, black, black, .022, 0, False))
    cut.append(D.pocket('front', curve(F((395, 520), (356, 521), (340, 545), (346, 575), (372, 582), (398, 560)), 5, True), .07, black, black, .014, 0))
    lamp = curve(T((203, 257), (207, 236), (222, 208), (243, 189), (268, 179), (292, 175)), 6) + curve(T((284, 187), (262, 208), (235, 233), (212, 252)), 5)
    cut.append(D.pocket('top', lamp, .055, black, black, .012, 0))
    vents = [T((256, 318), (261, 288), (274, 271), (293, 269), (287, 299), (276, 310)), T((304, 309), (311, 272), (324, 257), (343, 254), (336, 289), (326, 302)), T((354, 297), (361, 266), (374, 249), (393, 245), (388, 279), (377, 293))]
    for v in vents: y = [p[1] for p in v]; cut.append(D.pocket('top', v, ramp(min(y), max(y), .012, .050), comb, black, .012, 0))
    mouth2 = T((190, 380), (194, 368), (215, 359), (245, 347), (246, 380)); cut.append(D.pocket('top', mirrored(mouth2), ramp(-2.17, -1.94, .004, .070), black, cf, .012, 0, False))
    for i in range(5): x = 17.6 * i; cut.append(D.pocket('top', T((350 + x, 215 - .8 * i), (355 + x, 188), (362 + x, 168), (374 + x, 168), (367 + x, 188), (363 + x, 214 - .8 * i)), .030, black, black, .012, 0))
    cut.append(D.pocket('top', T((880, 186), (937, 179), (940, 184), (937, 209), (880, 198)), ramp(.71, .96, .004, .060), black, cf, .012, 0))
    cut.append(D.pocket('top', T((822, 203), (906, 222), (893, 256), (822, 236)), ramp(.47, .81, .003, .060), cf, black, .014, 0))
    recess = S((463, 429), (479, 409), (520, 402), (564, 400), (526, 413), (531, 471), (503, 478)); cut.append(D.pocket('left', recess, .060, cf, black, .014, 0))
    lampbox = B((315, 334), (424, 320), (448, 341), (506, 356), (506, 368), (455, 398), (434, 416), (420, 427), (342, 424), (320, 409)); cut.append(D.pocket('back', lampbox, .035, cf, black, .016, 0))
    cut.append(D.pocket('back', B((540, 361), (613, 358), (613, 434), (546, 430), (508, 398)), .05, comb, black, .016, 0))
    cut.append(D.pocket('back', mirrored(B((672, 512), (545, 512), (532, 495), (515, 489), (500, 489), (500, 505), (400, 507)))[:0] or mirrored([(0, .355), (.29, .355), (.29, .372), (0, .372)]), .05, black, black, .03, 0, False))
    arches = []
    for y, r in ((FRONT, RF), (REAR, RR)):
        for sx in (-1, 1):
            c = g['lathe']('cutter', [(0, 0), (r + .036, 0), (r + .036, .75), (0, .75)], black, (0, 0, 0), 96)
            c.matrix_world = Matrix.Translation((sx * .60, y, r + .006)) @ Matrix.Rotation(sx * math.pi / 2, 4, 'Y'); arches.append(c)
    tub = g['boxes']('cutter', [(-.60, .60, -.84, .52, .30, 1.0)], black)
    louvres = [D.pocket('top', T((884 + 25 * i, 292 + 6 * i), (900 + 25 * i, 298 + 6 * i), (911 + 25 * i, 312 + 6 * i), (917 + 25 * i, 327 + 6 * i), (907 + 25 * i, 324 + 6 * i), (898 + 25 * i, 309 + 6 * i)), .040, black, black, .012) for i in range(4)]
    joined = cut[0]
    with bpy.context.temp_override(active_object=joined, selected_editable_objects=cut, selected_objects=cut): bpy.ops.object.join()
    D.cut(body, arches + [tub, joined] + louvres)

    # ---- cabin: a shell with real windows
    screen = curve(T((451, 380), (455, 335), (467, 300), (489, 268), (517, 247), (543, 239), (565, 241), (582, 250), (603, 263), (628, 274)), 5) + T((632, 300), (630, 345), (629, 380))
    door = curve(S((577, 361), (582, 337), (592, 318), (609, 301), (630, 291), (656, 285), (690, 283), (725, 285), (752, 289)), 5) + S((771, 336), (700, 345), (640, 353))
    quarter = curve(S((764, 292), (790, 297), (816, 306), (839, 318)), 5) + S((831, 324), (784, 335))
    panel = T((643, 283), (776, 285), (781, 340), (642, 342)); back = T((788, 285), (862, 283), (873, 300), (876, 328), (850, 328), (815, 343), (790, 342))
    inner = cabin.copy(); inner.data = cabin.data.copy(); COL.objects.link(inner)
    for v in inner.data.vertices: v.co -= v.normal * .022
    for v in inner.data.vertices:
        if v.co.z < .75: v.co.z = .55
    holes = [D.pocket('top', mirrored(screen), .14, black, black, .025, 1, False)] + [D.pocket('left', q, .16, black, black, .025, 1) for q in (door, quarter)] + [D.pocket('top', q, .09, black, black, .02, 1) for q in (panel, back)]
    D.cut(cabin, [inner] + holes + louvres)
    D.group = 'Body'; one(body); one(cabin)
    for c in arches + [tub, joined, inner] + holes + louvres: bpy.data.objects.remove(c)
    D.group = 'Glass'
    D.patch('windscreen', 'top', mirrored(screen), m['glass'], .001, .025, 1, False)
    for n, q in (('door glass', door), ('quarter glass', quarter)): D.patch(n, 'left', q, m['glass'], .001, .025, 1)
    for n, q in (('roof glass', panel), ('rear glass', back)): D.patch(n, 'top', q, m['glass'], .001, .02, 1)
    D.group = 'Body'
    D.line('screen seal', 'top', [(-x, y) for x, y in screen[::-1]][1:-1] + screen[1:-1], .0045, black, .001, solid=1, pair=False)
    D.line('door seal', 'left', door + door[:1], .0060, black, .001, solid=1); D.line('quarter seal', 'left', quarter + quarter[:1], .0055, black, .001, solid=1)
    one(tube('wiper', [D.hit('top', .0, y, 1)[0] + Vector((0, 0, .016)) for y in np.linspace(-1.06, -.56, 12)], .0055, black)); one(ball(g, 'wiper pivot', D.hit('top', 0, -1.075)[0], (.018, .022, .014), black, 16))
    lens = [(.128 * math.copysign(abs(math.cos(a)) ** .85, math.cos(a)), 1.200 + (.021 if math.sin(a) > 0 else .017) * math.copysign(abs(math.sin(a)) ** .85, math.sin(a))) for a in np.linspace(0, math.tau, 64, False)]
    hole = D.pocket('front', lens, .16, black, black, .008, 2, False); scoop.data.materials.append(anod)
    for f in scoop.data.polygons:
        if f.center.y - rake(f.center.z) < -.345: f.material_index = 1
    D.cut(scoop, [hole]); bpy.data.objects.remove(hole); one(scoop); D.line('scoop lip', 'front', lens + lens[:1], .0030, violet, .001, .01, 2, False)

    # ---- inside
    D.group = 'Interior'
    one(ball(g, 'dash', (0, -.80, .70), (.62, .22, .14), black)); one(slab(g, 'tunnel', [(-.085, .32), (.085, .32), (.07, .60), (-.07, .60)], -.75, .50, m['cloth'], 'xz', .015))
    for x in (-.31, .31):
        one(slab(g, 'seat', [(-.34, .36), (.16, .33), (.30, .88), (.23, .98), (.14, .95), (.04, .52), (-.32, .50)], x - .20, x + .20, m['cloth'], 'yz', .045)); one(slab(g, 'seat stripe', [(.045, .56), (.05, .55), (.150, .93), (.145, .94)], x - .035, x + .035, anod, 'yz', 0))
    for x in (-.07, .07): one(ball(g, 'gauge', (x, -.745, .845), (.045, .05, .040), silver, 20))
    ring = [Vector((.31 + .155 * math.cos(a), -.50 + .055 * math.sin(a), .77 + .145 * math.sin(a))) for a in np.linspace(0, math.tau, 40)]
    one(tube('steering wheel', ring, .012, black)); one(tube('steering column', [(.31, -.50, .77), (.31, -.72, .72)], .028, black)); one(tube('steering spokes', [ring[0], (.31, -.50, .77), ring[20]], .010, silver))

    # ---- head lamps
    D.group = 'Lights'
    D.patch('lamp cover', 'top', lamp, m['lens'], .001, .012, 0)
    inset = lambda pts, k: [(p[0] + (sum(q[0] for q in lamp) / len(lamp) - p[0]) * k, p[1] + (sum(q[1] for q in lamp) / len(lamp) - p[1]) * k) for p in pts]
    D.line('running light', 'top', inset(lamp[1:27], .10), .0075, m['drl'], -.010, .012, 0); D.line('lamp brow', 'top', inset(lamp[30:-1], .12), .0045, m['brow'], -.010, .012, 0)
    h = D.hit('top', *T((247, 200))[0], 0)[0]
    aim = Matrix.Translation(h + Vector((0, .010, -.020))) @ Matrix.Rotation(math.radians(62), 4, 'X')
    for n, prof, mat in (('projector', [(0, .012), (.018, .010), (.026, .002)], m['beam']), ('projector ring', [(.026, -.004), (.030, .008), (.036, .006), (.040, -.02)], silver)):
        o = g['lathe'](n, prof, mat, (0, 0, 0), 40); o.matrix_world = aim
        for f in o.data.polygons: f.use_smooth = True
        both(o)

    # ---- nose
    D.group = 'Body'; snake_badge(g, D, m, .478, .100)
    D.line('hood shut line', 'front', F((459, 472), (480, 470), (520, 472), (600, 474), (672, 474)), .0030, black, .0003, solid=0)
    D.line('lamp shut line', 'left', S((153, 431), (200, 431), (250, 432)), .0028, black, .0003, solid=0)
    D.line('hood edge', 'top', T((292, 176), (330, 193), (400, 222), (455, 225)), .0024, black, .0002, solid=0)
    D.group = 'Aero'
    y0 = D.hit('front', 0, .33, 0)[0].y
    for a, b in ((547, 551), (560, 565)): one(tube('grille bar', [(-x, y, z) for x, y, z in [(px, y0 + .045 + .12 * px * px, pz) for px, pz in F((650, b), (600, b - 1), (520, a + 2), (462, a))][::-1]], .0055, m['rim'])); one(tube('grille bar', [(px, y0 + .045 + .12 * px * px, pz) for px, pz in F((650, b), (600, b - 1), (520, a + 2), (462, a))], .0055, m['rim']))
    one(slab(g, 'grille post', mirrored(F((672, 526), (657, 527), (660, 570), (666, 596), (672, 597))), y0 + .012, y0 + .09, comb, 'xz', .003)); both(tube('post edge', [(x, y0 + .012, z) for x, z in F((655, 526), (658, 570), (665, 597))], .006, cf))
    both(tube('grille duct', [(x, y0 + .05 + .15 * x * x, z) for x, z in F((455, 562), (480, 580), (520, 585), (543, 582), (535, 568))], .0045, m['rim']))
    lipx = curve([(0, -2.378), (.20, -2.376), (.27, -2.345), (.36, -2.350), (.54, -2.285), (.72, -2.165), (.85, -2.01), (.925, -1.88), (.945, -1.79)], 6)
    one(slab(g, 'splitter', mirrored(lipx + [(.80, -1.76), (0, -1.9)]), .098, .114, cf)); one(tube('splitter edge', [(x, y, .104) for x, y in [(-a, b) for a, b in lipx[::-1]] + lipx[1:]], .0060, violet))
    chin = [(x * .985, y + .045 + .03 * x) for x, y in lipx]; one(slab(g, 'chin', mirrored(chin + [(.78, -1.80), (0, -2.0)]), .165, .185, cf))
    both(slab(g, 'splitter fence', S((178, 541), (200, 524), (236, 519), (242, 541)), .935, .948, cf, 'yz')); both(tube('fence edge', [(.950, y, z) for y, z in S((165, 541), (182, 538), (200, 524), (236, 519))], .0045, violet))
    both(tube('strut', [(.335, -2.335, .112), (.330, -2.285, .215)], .0060, violet))
    for q in (S((172, 481), (184, 478), (200, 470), (214, 458), (226, 450), (238, 445)), S((166, 507), (182, 503), (200, 499), (214, 493), (226, 485), (238, 480))):
        q = curve(q, 4); n = len(q) - 1; xs = [D.hit('left', y, z, 0)[0].x for y, z in q]; out = [(x + .006 + .042 * math.sin(math.pi * min(1, i / n * .62)), y, z) for i, (x, (y, z)) in enumerate(zip(xs, q))]
        bm = bmesh.new(); rows = [[bm.verts.new(p) for p in ((x - .03, y, z - .003), (o[0], y, z - .003), (o[0], y, z + .003), (x - .03, y, z + .003))] for x, (y, z), o in zip(xs, q, out)]
        for a, b in zip(rows, rows[1:]):
            for i in range(4): bm.faces.new((a[i], a[(i + 1) % 4], b[(i + 1) % 4], b[i]))
        bm.faces.new(rows[0]); bm.faces.new(rows[-1]); bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        both(g['mesh']('canard', bm, cf)); both(tube('canard lip', out, .0036, silver))

    # ---- flanks
    D.group = 'Body'
    for q in (((472, 366), (440, 392), (404, 415)), ((512, 375), (495, 386), (478, 402)), ((540, 377), (560, 361), (580, 340)), ((764, 262), (772, 300), (783, 360), (793, 374), (790, 392), (756, 462)), ((398, 431), (462, 431)), ((523, 404), (527, 440), (532, 473))): D.line('shut line', 'left', S(*q), .0030, black, .0003)
    D.patch('belt', 'left', band(S((572, 474), (660, 468), (760, 460), (870, 449), (964, 441)), .020), anod, .003, .014, 0); D.line('belt glow', 'left', S((572, 477), (660, 471), (760, 463), (870, 452), (964, 444)), .0030, violet, .003, solid=0)
    D.patch('tail belt', 'back', band(B((264, 432), (290, 424), (318, 416)), .018), anod, .003, .010, 0); D.patch('tail belt', 'left', band(S((1152, 426), (1175, 421), (1198, 416)), .020), anod, .003, .012, 0)
    D.line('lower shut line', 'left', S((520, 487), (580, 479), (700, 470), (860, 460), (934, 453)), .0030, silver, .0002, solid=0)
    both(ball(g, 'door button', D.hit('left', *S((761, 389))[0], 0)[0], (.006, .013, .013), silver, 16)); D.patch('door pull', 'left', S((793, 383), (799, 386), (796, 402), (782, 405), (788, 393)), black, .003, .008, 0)
    lettering(g, D, 'VIPER', ((925 - 700) / 255, .505), .052, .30, .10, m['mark'])
    D.group = 'Aero'
    xb = D.hit('left', *S((465, 431))[0], 0)[0].x
    both(tube('spear', [(xb - .012, y, z) for y, z in S((464, 433), (485, 433), (512, 431), (540, 428), (566, 425))], .021, cf, [.25, .9, 1, .6, .12])); both(tube('spear edge', [(xb + .008, y, z) for y, z in S((466, 429), (512, 424), (566, 423))], .0035, silver))
    D.group = 'Lights'
    both(tube('spear lamp', [(xb + .010, y, z) for y, z in S((486, 434), (515, 432))], .0060, silver)); both(tube('recess light', [(xb - .030, y, z) for y, z in S((506, 478), (540, 475), (570, 474))], .0055, m['strip']))
    D.line('sill flash', 'left', S((801, 485), (845, 515)), .0065, m['strip'], .003, solid=0)
    D.group = 'Aero'
    sill = [(.86, -1.02), (.975, -1.02), (.972, -.85), (.945, -.70), (.935, .35), (.955, .62), (.985, .80), (.985, 1.03), (.86, 1.03)]
    one_ = slab(g, 'skirt', sill, .100, .118, cf); both(one_); both(tube('skirt edge', [(x + .003, y, .108) for x, y in sill[1:-1]], .0052, violet))
    both(tube('sill bar', [(.940, y, .150) for y in np.linspace(-.83, .62, 20)], .020, cf)); D.group = 'Lights'
    both(tube('sill light', [(.960, y, z) for y, z in S((484, 530), (560, 528), (626, 527))], .0050, m['strip'])); both(tube('sill light', [(.960, y, z) for y, z in S((726, 526), (800, 528), (866, 529))], .0050, m['strip'])); D.group = 'Aero'
    both(slab(g, 'skirt plate', S((437, 509), (488, 508), (480, 541), (430, 541)), .970, .984, anod, 'yz')); both(slab(g, 'skirt fin', S((845, 541), (868, 527), (900, 516), (960, 514), (966, 541)), .975, .989, cf, 'yz'))
    both(tube('fin edge', [(.991, y, z) for y, z in S((845, 541), (868, 527), (900, 516), (960, 514))], .0038, violet)); both(slab(g, 'rear plate', S((938, 453), (963, 450), (959, 514), (928, 514)), .955, .975, anod, 'yz'))
    # mirrors
    p = D.hit('top', *T((450, 191))[0], 0)[0]
    both(tube('mirror stalk', [p, p + Vector((.05, .0, .075)), p + Vector((.11, .015, .115)), (.965, -1.045, .925)], .016, cf, [1.3, 1, .85, .8]))
    o = ball(g, 'mirror', (1.005, -.985, .925), (.090, .115, .052), cf); bm = bmesh.new(); bm.from_mesh(o.data)
    bmesh.ops.bisect_plane(bm, geom=bm.verts[:] + bm.edges[:] + bm.faces[:], plane_co=(0, -.965, 0), plane_no=(-.25, 1, 0), clear_outer=True); bm.to_mesh(o.data); bm.free(); both(o)
    q = [(1.005 + .078 * math.cos(a), .925 + .044 * math.sin(a)) for a in np.linspace(0, math.tau, 32, False)]; o = slab(g, 'mirror glass', q, -.003, .003, silver, 'xz', 0); o.matrix_world = Matrix.Translation((1.005, -.968, 0)) @ Matrix.Rotation(math.atan(.25), 4, 'Z') @ Matrix.Translation((-1.005, 0, 0)); both(o)
    both(tube('mirror trim', [(1.085, -1.02, .905), (1.03, -1.09, .905), (.96, -1.07, .905)], .006, anod))

    # ---- tail
    D.group = 'Lights'
    loop = eased(B((426, 326), (334, 339), (324, 351), (329, 377), (345, 388), (386, 386), (414, 367), (506, 364)), .022); D.line('tail light', 'back', loop, .0115, m['tail'], -.004, .010, 0)
    D.patch('tail comb', 'back', B((342, 352), (386, 347), (406, 364), (382, 376), (346, 376)), comb, -.028, .012, 0); D.patch('tail comb', 'back', B((330, 399), (344, 398), (436, 409), (420, 424), (344, 420)), comb, -.028, .012, 0)
    D.patch('reverse lamp', 'back', B((402, 389), (420, 376), (486, 372), (450, 395)), m['clear'], -.026, .010, 0); both(tube('side marker', [D.hit('left', y, .745, 0)[0] for y in (1.90, 1.93)], .007, m['clear']))
    D.patch('reflector', 'back', B((420, 494), (474, 492), (474, 505), (412, 505)), m['red'], .004, .012, 0); D.patch('reverse lamp', 'back', B((476, 492), (508, 492), (500, 505), (476, 505)), m['clear'], .004, .012, 0)
    D.group = 'Aero'
    ye, ze = 2.072, .627
    turn = Matrix.Translation((0, ye, ze)) @ Matrix.Rotation(-math.pi / 2, 4, 'X')
    def ringed(n, prof, mat, x=0, z=0, seg=64):
        o = g['lathe'](n, prof, mat, (0, 0, 0), seg); o.matrix_world = Matrix.Translation((x, 0, z)) @ turn
        for f in o.data.polygons: f.use_smooth = True
        return one(o)
    ringed('exhaust shroud', [(.118, .02), (.122, .055), (.138, .065), (.152, .050), (.156, -.10)], cf); ringed('exhaust well', [(0, -.01), (.120, -.01), (.120, .05)], black); ringed('exhaust glow', [(.108, -.006), (.117, .030)], violet)
    for x in (-.0525, .0525):
        for z in (-.0525, .0525): ringed('exhaust pipe', [(.034, -.01), (.034, .060), (.038, .066), (.043, .060), (.043, -.01)], silver, x, z, 40); ringed('exhaust bore', [(0, .0), (.034, .0)], black, x, z, 32)
    D.line('grille blade', 'back', B((502, 397), (560, 395), (612, 395)), .0060, violet, .002, solid=0)
    box = B((374, 600), (398, 538), (412, 530), (596, 528), (612, 536), (632, 600), (620, 607), (386, 604)); both(slab(g, 'diffuser', box, 1.80, 2.06, cf, 'xz', .006))
    inner_ = [(.42 + (x - .42) * .93, .195 + (z - .195) * .88) for x, z in box]; both(slab(g, 'diffuser well', inner_, 2.055, 2.063, black, 'xz', 0)); both(tube('diffuser edge', [(x, 2.064, z) for x, z in box[:6]], .0050, anod))
    for px in (458, 536): x = (672 - px) / 415; both(slab(g, 'diffuser fin', [(1.86, .125), (2.10, .108), (2.12, .135), (2.07, .285), (1.90, .285)], x - .006, x + .006, cf, 'yz', .002))
    wing = B((272, 528), (284, 526), (304, 574), (376, 566), (373, 579), (297, 592)); both(slab(g, 'corner wing', wing, 1.94, 2.06, cf, 'xz')); both(tube('corner wing edge', [(x, 2.062, z) for x, z in wing[1:4]], .0048, violet))
    one(slab(g, 'diffuser floor', [(-.74, 1.70), (.74, 1.70), (.70, 2.02), (-.70, 2.02)], .20, .24, black))
    both(slab(g, 'corner fin', S((1165, 500), (1197, 492), (1226, 521), (1160, 533)), .925, .940, cf, 'yz')); both(tube('corner fin edge', [(.943, y, z) for y, z in S((1160, 533), (1226, 521))], .0055, violet)); both(slab(g, 'corner fin', S((1219, 509), (1234, 482), (1244, 480), (1240, 524), (1228, 526)), .935, .948, cf, 'yz')); both(slab(g, 'corner shelf', [(.70, 1.86), (.935, 1.80), (.940, 2.06), (.70, 2.06)], .185, .198, cf))
    lip2 = [D.hit('top', x, 1.975 - .03 * abs(x), 0)[0] + Vector((0, 0, .006)) for x in np.linspace(-.72, .72, 31)]; one(tube('deck lip', lip2, .011, cf))

    # ---- wing
    D.group = 'Wing'
    sweep = lambda x: .105 * (1 - min(1, abs(x) / .86))
    def foil(name, prof, x0, x1, mat, n=24):
        rows = [[(x, y + sweep(x) * min(1, (2.12 - y) / .36), z) for y, z in prof] for x in np.linspace(x0, x1, n)]; bm = bmesh.new(); vs = [[bm.verts.new(p) for p in r] for r in rows]
        for a, b in zip(vs, vs[1:]):
            for i in range(len(a)): j = (i + 1) % len(a); bm.faces.new((a[i], a[j], b[j], b[i]))
        bm.faces.new(vs[0]); bm.faces.new(vs[-1]); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); o = g['mesh'](name, bm, mat, True); o.data.set_sharp_from_angle(angle=math.radians(40)); return o
    one(foil('wing', curve([(1.735, .992), (1.755, 1.010), (1.83, 1.024), (1.95, 1.036), (1.955, 1.028), (1.83, .996), (1.76, .982)], 5, True), -.86, .86, cf, 48))
    both(foil('flap', curve([(1.925, 1.052), (1.95, 1.066), (2.095, 1.104), (2.098, 1.097), (1.96, 1.050), (1.93, 1.044)], 5, True), .215, .855, cf)); both(slab(g, 'flap rib', [(1.85, 1.020), (1.98, 1.03), (2.10, 1.105), (1.98, 1.08)], .505, .512, cf, 'yz', 0))
    one(tube('wing lip', [(x, 1.734 + sweep(x), .992) for x in np.linspace(-.86, .86, 49)], .0040, silver))
    up = S((1156, 321), (1163, 307), (1185, 304), (1238, 298), (1238, 306), (1222, 326), (1180, 328)); dn = S((1176, 328), (1224, 324), (1240, 309), (1216, 357), (1201, 355), (1192, 338))
    both(slab(g, 'end plate', up, .862, .876, anod, 'yz')); both(slab(g, 'end plate foot', dn, .864, .874, cf, 'yz')); both(tube('end plate edge', [(.878, y, z) for y, z in S((1163, 307), (1185, 304), (1238, 298))], .0042, violet))
    foot = [(y, D.hit('top', .169, y, 0)[0].z - .008) for y in (1.592, 1.686)]
    both(slab(g, 'pylon', foot[:1] + S((1108, 340), (1150, 306), (1166, 296), (1200, 296), (1180, 306), (1158, 316), (1134, 340)) + foot[1:], .153, .185, anod, 'yz')); both(tube('pylon edge', [(.169, y, z + .003) for y, z in S((1106, 341), (1150, 305), (1166, 295), (1200, 295))], .0042, violet))
    both(ball(g, 'pylon foot', D.hit('top', .169, (1112 - 700) / 255, 0)[0], (.042, .095, .020), cf, 24))
    one(slab(g, 'shark fin', S((915, 306), (960, 313), (1000, 316), (1030, 313), (1060, 305), (1090, 304), (1120, 318), (1150, 345), (1000, 345), (915, 325)), -.007, .007, cf, 'yz', .003))

    # ---- wheels, each its own group
    for tag, y, r, w, outer in (('F', FRONT, RF, .27, .962), ('R', REAR, RR, .32, .975)):
        for side, sx in (('L', 1), ('R', -1)):
            D.group = f'Wheel_{tag}{side}'
            for o in wheel(g, Matrix.Translation((sx * (outer - w / 2), y, r)) @ Matrix.Rotation(sx * math.pi / 2, 4, 'Y') @ Matrix.Rotation(sx * math.pi / 2, 4, 'Z'), r, w, m): one(o)
            D.parts[D.group].insert(0, Vector((sx * (outer - w / 2), y, r)))
    return assemble(g, D.parts, M)


def assemble(g, parts, M):
    """One clean mesh per group, real transforms, UVs in metres; wheels keep their hubs as origins."""
    root = bpy.data.objects.new('Viper', None); g['COL'].objects.link(root); bpy.context.view_layer.update(); dg = bpy.context.evaluated_depsgraph_get()
    for name, items in parts.items():
        at = items.pop(0) if isinstance(items[0], Vector) else Vector(); bm = bmesh.new(); mats = []
        for o in items:
            me = bpy.data.meshes.new_from_object(o.evaluated_get(dg), depsgraph=dg); X = Matrix.Translation(-at) @ o.matrix_world; me.transform(X)
            if X.determinant() < 0: me.flip_normals()
            index = []
            for s in (me.materials or [None]):
                if s not in mats: mats.append(s)
                index.append(mats.index(s))
            n = len(bm.faces); bm.from_mesh(me); bm.faces.ensure_lookup_table()
            for f in bm.faces[n:]: f.material_index = index[min(f.material_index, len(index) - 1)]
            bpy.data.meshes.remove(me)
        for o in items: bpy.data.objects.remove(o)
        for l in list(bm.loops.layers.uv)[1:]: bm.loops.layers.uv.remove(l)
        uv = bm.loops.layers.uv.active or bm.loops.layers.uv.new('UVMap')
        for f in bm.faces:                                 # each face is mapped flat from the axis it faces
            a = max(range(3), key=lambda i: abs(f.normal[i])); u, v = ((1, 2), (0, 2), (0, 1))[a]
            for l in f.loops: l[uv].uv = (l.vert.co[u], l.vert.co[v])
        me = bpy.data.meshes.new(name); bm.to_mesh(me); bm.free(); me.uv_layers[0].name = 'UVMap'
        for s in mats: me.materials.append(s)
        o = bpy.data.objects.new(name, me); g['COL'].objects.link(o); o.parent = root; o.location = at
    root.matrix_world = M; bpy.context.view_layer.update()
    return root
