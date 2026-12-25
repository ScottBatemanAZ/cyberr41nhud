"""Look at the car by itself, all lights on: python studio.py <out dir> [view,view...] [percent] [samples]
plan-side, plan-front, plan-back and plan-top are flat views at the concept pictures' own scale."""
import math, sys, os
sys.argv = [sys.argv[0]] + sys.argv[1:]
OUT, VIEW = sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else 'concept'
PCT_, N_ = int(sys.argv[3]) if len(sys.argv) > 3 else 60, int(sys.argv[4]) if len(sys.argv) > 4 else 64
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.argv = ['scene.py', 'studio']
g = {'__file__': HERE + '/scene.py', '__name__': 'scene'}
src = open(HERE + '/scene.py', encoding='utf-8').read().split('# ---------------------------------------------------------------- city')[0]
exec(compile(src, 'scene.py', 'exec'), g)
import bpy
from mathutils import Matrix, Vector
import car
S, V = g['S'], Vector
WHEEL = (.55, .34, 1)
def light(name, group, col, power):
    return g['Nodes'](name).set(Base_Color=(.02, .02, .02), Emission_Color=WHEEL if group == 'wheel' else col, Emission_Strength=power)
g['light'] = light
root = car.build(g)
print('faces', {o.name: len(o.data.polygons) for o in root.children})
VIEWS = {'concept': ((5.6, -7.6, 3.9), (.1, .05, .50), 66), 'deck': ((6.6, -9.8, 2.6), (0, 0, .6), 85), 'nose': ((2.6, -4.6, 1.5), (.3, -1.6, .5), 60), 'rear': ((4.6, 7.6, 2.4), (0, .2, .55), 66),
         'tail': ((1.5, 5.2, 1.3), (.1, 1.9, .6), 60), 'door': ((4.2, -1.6, 1.1), (.9, 0, .55), 60), 'badge': ((.5, -4.2, 1.1), (0, -2.3, .5), 110), 'cabin': ((2.2, -3.2, 2.4), (0, -.3, .9), 60), 'roof': ((2.6, 3.6, 2.7), (0, .25, .95), 75), 'scoop': ((1.3, -3.6, 1.75), (0, -.2, 1.08), 95), 'profile': ((6.5, -1.2, 1.35), (0, -.02, .72), 80),
         'wheel': ((2.4, -2.2, .55), (.9, -1.42, .36), 80)}
PLAN = {'plan-side': ((12, (672 - 700) / 255, (567 - 378) / 255), (-1, 0, 0), 1344 / 255), 'plan-front': ((0, -12, .77), (0, 1, 0), 1344 / 374),
        'plan-back': ((0, 12, (655 - 378) / 415), (0, -1, 0), 1344 / 415), 'plan-top': ((0, (672 - 145) / 239 - 2.365, 12), (0, 0, -1), 1344 / 239)}
g['boxes']('floor', [(-30, 30, -30, 30, -.1, 0)], g['surface']('floor', (.02, .02, .023), .22, 0, .3))
c = bpy.data.objects.new('c', bpy.data.cameras.new('c')); g['COL'].objects.link(c); S.camera = c
g['PASS'] = 'studio'
for loc, size, col, e in (((0, 0, 7), (7, 5), (.9, .92, 1), 620), ((8, -1, 4.5), (3, 11), (.86, .86, 1), 620), ((-9, -2, 4), (3, 9), (.62, .50, 1), 420), ((0, -11, 4), (9, 3), (.85, .9, 1), 480), ((1, 11, 4), (9, 3), (.86, .74, 1), 480)):
    g['area']('k', 'studio', loc, (0, 0, .4), size, col, e)
w = bpy.data.worlds.new('w'); S.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.012, .012, .016, 1)
p = bpy.context.preferences.addons['cycles'].preferences; p.compute_device_type = 'OPTIX'; p.get_devices()
for d in p.devices: d.use = d.type == 'OPTIX'
S.render.engine = 'CYCLES'; C = S.cycles; C.device = 'GPU'; C.samples = N_; C.use_denoising = True; C.denoiser = 'OPENIMAGEDENOISE'; C.max_bounces = 6
S.render.resolution_x, S.render.resolution_y, S.render.resolution_percentage = 1920, 1080, PCT_
S.view_settings.view_transform = 'AgX'; S.view_settings.look = 'AgX - Medium High Contrast'
for v in VIEW.split(','):
    if v in PLAN:
        at, d, size = PLAN[v]; c.data.type = 'ORTHO'; c.data.ortho_scale = size; c.location = at
        c.matrix_world = Matrix.Translation(at) @ (Matrix(((0, -1, 0), (1, 0, 0), (0, 0, 1))).to_4x4() if v == 'plan-top' else V(d).to_track_quat('-Z', 'Y').to_matrix().to_4x4())
    else:
        at, aim, lens = VIEWS[v]; c.data.type = 'PERSP'; c.data.lens = lens; c.matrix_world = Matrix.Translation(at) @ (V(aim) - V(at)).to_track_quat('-Z', 'Y').to_matrix().to_4x4()
    S.render.filepath = os.path.join(os.path.abspath(OUT), f'v_{v}.png'); bpy.ops.render.render(write_still=True)
