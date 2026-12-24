"""Look at the car by itself: python studio.py <out.png> [view] [percent] [samples]   (all lights on)"""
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
if VIEW == 'wheel':
    car.wheel(g, Matrix.Rotation(math.pi / 2, 4, 'Y'), .34, .28, car.materials(g))
    eye, aim, lens = V((1.1, -.75, .35)), V((0, 0, 0)), 60
else:
    car.build(g, Matrix())
    eye, aim, lens = {'concept': (V((5.6, -7.6, 3.9)), V((.1, .05, .50)), 66), 'side': (V((12, 0, .9)), V((0, 0, .55)), 75), 'front': (V((0, -12, 1.2)), V((0, 0, .55)), 100),
                      'rear': (V((6, 7.5, 3.0)), V((0, 0, .5)), 55), 'top': (V((.01, 0, 14)), V((0, 0, 0)), 85), 'right': (V((-5.2, -7.6, 2.0)), V((0, -.05, .45)), 55),
                      'deck': (V((6.6, -9.8, 2.6)), V((0, 0, .6)), 85), 'nose': (V((2.6, -4.6, 1.5)), V((.3, -1.6, .5)), 60)}.get(VIEW, (V((1, 0, 0)), V((0, 0, 0)), 50))
    if VIEW == 'badge': eye, aim, lens = V((.5, -4.2, 1.1)), V((0, -2.3, .5)), 110
    if VIEW == 'door': eye, aim, lens = V((4.2, -1.6, 1.1)), V((.9, 0, .55)), 60
    floor = g['surface']('floor', (.02, .02, .023), .22, 0, .3)
    g['boxes']('floor', [(-30, 30, -30, 30, -.1, 0)], floor)
c = bpy.data.objects.new('c', bpy.data.cameras.new('c')); g['COL'].objects.link(c); S.camera = c; c.data.lens = lens
c.location = eye; c.rotation_euler = (aim - eye).to_track_quat('-Z', 'Y' if VIEW != 'top' else 'X').to_euler()
g['PASS'] = 'studio'
for loc, size, col, e in (((0, 0, 6), (5, 3.2), (.9, .92, 1), 900), ((6, -1, 5), (1.0, 7), (.85, .85, 1), 420), ((-7, -2, 3), (1.2, 6), (.6, .45, 1), 260), ((0, -9, 4), (6, .8), (.85, .9, 1), 200), ((2, 9, 4), (6, 1), (1, .5, .8), 260)):
    g['area']('k', 'studio', loc, (0, 0, .4), size, col, e * (.12 if VIEW == 'wheel' else 1))
w = bpy.data.worlds.new('w'); S.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.012, .012, .016, 1)
p = bpy.context.preferences.addons['cycles'].preferences; p.compute_device_type = 'OPTIX'; p.get_devices()
for d in p.devices: d.use = d.type == 'OPTIX'
S.render.engine = 'CYCLES'; C = S.cycles; C.device = 'GPU'; C.samples = N_; C.use_denoising = True; C.denoiser = 'OPENIMAGEDENOISE'; C.max_bounces = 6
S.render.resolution_x, S.render.resolution_y, S.render.resolution_percentage = 1920, 1080, PCT_
S.view_settings.view_transform = 'AgX'; S.view_settings.look = 'AgX - Medium High Contrast'
S.render.filepath = os.path.abspath(OUT); bpy.ops.render.render(write_still=True)
