"""Save the car on its own, ready for another project: python asset.py <out dir>

viper.blend  the full materials, textures packed, everything in one 'Viper' collection to append or link
viper.glb    the same car for game engines and web viewers, with materials glTF can carry
Both: 1 unit = 1 m, tyres on the ground at the origin, nose along -Y (+Z in glTF), wheels pivot on their hubs."""
import os, sys
OUT = os.path.abspath(sys.argv[1]); os.makedirs(OUT, exist_ok=True)
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.argv = ['scene.py', 'asset']
SRC = open(HERE + '/scene.py', encoding='utf-8').read().split('# ---------------------------------------------------------------- city')[0]
import bpy
import car


def fresh(portable):
    g = {'__file__': HERE + '/scene.py', '__name__': 'scene'}; exec(compile(SRC, 'scene.py', 'exec'), g)
    g['light'] = lambda name, group, col, power: g['Nodes'](name).set(Base_Color=(.02, .02, .02), Emission_Color=(.55, .34, 1) if group == 'wheel' else col, Emission_Strength=power)
    root = car.build(g, portable=portable); c = bpy.data.collections.new('Viper'); bpy.context.scene.collection.children.link(c)
    for o in [root, *root.children]:
        for old in list(o.users_collection): old.objects.unlink(o)
        c.objects.link(o)
    bpy.data.orphans_purge(do_recursive=True)
    return root


root = fresh(False); bpy.data.collections['Viper'].asset_mark()
bpy.ops.file.pack_all(); bpy.ops.wm.save_as_mainfile(filepath=OUT + '/viper.blend', compress=True)
root = fresh(True)
for o in bpy.data.objects: o.select_set(o == root or o.parent == root)
bpy.ops.export_scene.gltf(filepath=OUT + '/viper.glb', use_selection=True, export_apply=True, export_yup=True)
print('asset', {n: os.path.getsize(f'{OUT}/{n}') // 1024 for n in ('viper.blend', 'viper.glb')}, 'KB;', sum(len(o.data.polygons) for o in root.children), 'faces')
