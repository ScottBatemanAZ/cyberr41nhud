"""Turns the rendered passes into the app's textures, and a still to judge them by.

  python plates.py preview <out.png> [day]     a still, graded the way the app's shader grades it
  python plates.py ship <assets dir>           city_night / city_day / lights_a / lights_b / lights_c .png

Every texture stores sqrt(linear light / RANGE), so 8 bits are spent where the eye needs them: the darks.
"""
import json, os, sys
import numpy as np
import OpenEXR
from PIL import Image
from scipy.ndimage import gaussian_filter, zoom

WORK = os.environ.get('CYBER_WORK', 'D:/tools/cyber-render')
RANGE = 4.0
# name: colour the shader paints it with. The passes are single-hue, so one channel each is enough.
LIGHTS_A = ['sign1', 'sign2', 'sign3', 'flash']
LIGHTS_B = ['eye', 'under', 'head']                    # + the wet-deck mask
CAR = (600, 760, 960, 320)                             # x, y, w, h of lights_c, the wheels: only the car and its puddles
W601 = np.array([.30, .50, .20])


def load(name):
    p = OpenEXR.File(f'{WORK}/out/{name}.exr').parts[0].channels
    k = next(iter(p)); a = p[k].pixels if k in ('RGB', 'RGBA') else np.stack([p[c].pixels for c in 'RGB'], -1)
    return np.nan_to_num(a[..., :3].astype(np.float32))


def blur(a, s):
    f = max(1, int(s / 6))
    if f == 1: return gaussian_filter(a, (s, s, 0), mode='nearest')
    h, w = a.shape[:2]; H, W = h // f * f, w // f * f
    lo = a[:H, :W].reshape(H // f, f, W // f, f, -1).mean((1, 3))
    lo = gaussian_filter(lo, (s / f, s / f, 0), mode='nearest')
    return np.stack([zoom(lo[..., i], (h / lo.shape[0], w / lo.shape[1]), order=1) for i in range(a.shape[2])], -1)


def finish(name, depth):
    """Air and lens: distance fades into lit haze, bright things bleed."""
    a = load(name); k = a.shape[1] / 1920
    sky = depth > 4500
    fog = np.where(sky, 0, 1 - np.exp(-np.maximum(depth - 60, 0) / (620 if name == 'day' else 1150)))[..., None]
    y = np.linspace(0, 1, a.shape[0])[:, None, None]
    low = np.clip((y - .12) / .5, 0, 1)                 # the haze lies in the streets
    air = {'base': np.array([.105, .048, .110]), 'day': np.array([.95, .62, .44]), 'flash': np.array([.34, .32, .55])}.get(name, np.zeros(3))
    fog = fog * (.35 + .65 * low)
    soft = blur(np.minimum(a, 12), 70 * k)
    street = {'base': np.array([.34, .130, .150]), 'day': np.array([.12, .07, .04])}.get(name, np.zeros(3))
    air = air + street * np.clip((y - .36) / .27, 0, 1) ** 2   # the avenues glow up between the towers
    a = a * (1 - fog) + (air + soft * .8) * fog
    b = np.minimum(a, 30 if name != 'day' else 2)
    g = {'day': .25}.get(name, 1.)
    return a + g * (.050 * blur(b, 3 * k) + .040 * blur(b, 11 * k) + .030 * blur(b, 38 * k) + .022 * blur(b, 130 * k))


def hue(a, name=''):
    if name == 'wheel': return np.array([1.05, .52, 2.9])      # City.java cycles it
    if name == 'eye': return np.array([.95, .55, 2.2]) / (np.array([.95, .55, 2.2]) @ W601)   # violet, not the average pink
    v = (a * a.sum(-1, keepdims=True)).sum((0, 1)); return v / (v @ W601)


def tone(x):
    """Same curve as city.frag: a filmic shoulder that lets bright neon burn towards white."""
    lum = x @ W601
    x = x + np.maximum(lum - 1.2, 0)[..., None] * .16
    x = np.maximum(x, 0); x = x * (2.51 * x + .03) / (x * (2.43 * x + .59) + .14)
    return np.clip(x, 0, 1) ** (1 / 2.2)


def main():
    d = load('depth'); depth, mask = d[..., 0], d[..., 1]
    mode, out = sys.argv[1], sys.argv[2]
    if mode == 'preview':
        day = 'day' in sys.argv
        x = finish('day' if day else 'base', depth)
        for n in LIGHTS_A[:3] + LIGHTS_B + ['wheel']:
            if os.path.exists(f'{WORK}/out/{n}.exr'):
                l = finish(n, depth); x = x + (.45 if day else 1) * (l @ W601)[..., None] * hue(l, n)
        Image.fromarray((tone(x * (.62 if day else 1.25)) * 255).astype('uint8')).save(out)
        return
    enc = lambda x: (np.sqrt(np.clip(x / RANGE, 0, 1)) * 255 + .5).astype('uint8')
    hues, chan = {}, {}
    for n in LIGHTS_A + LIGHTS_B:
        l = finish(n, depth); hues[n] = [round(float(v), 4) for v in hue(l, n)]; chan[n] = enc(l @ W601)
    chan['wet'] = (np.clip(mask, 0, 1) * 255).astype('uint8')
    # distance on a log scale, 1 m to 4 km: what the traffic, beams and fog are hidden by
    far = (np.log2(np.clip(depth, 1, 4096)) / 12 * 255 + .5).astype('uint8')
    save = lambda n, ch: Image.fromarray(np.dstack(ch)).save(f'{out}/{n}.png', optimize=True)
    save('city_night', [enc(finish('base', depth)), far]); save('city_day', [enc(finish('day', depth))])
    save('lights_a', [chan[n] for n in LIGHTS_A]); save('lights_b', [chan[n] for n in LIGHTS_B + ['wet']])
    x, y, w, h = CAR; edge = np.minimum(np.minimum(np.arange(w), np.arange(w)[::-1])[None], np.arange(h)[:, None]) / 60.
    wheel = (finish('wheel', depth) @ W601)[y:y + h, x:x + w] * np.clip(edge, 0, 1)
    Image.fromarray(enc(wheel)).save(f'{out}/lights_c.png', optimize=True)
    json.dump({'hues': hues, 'signs': json.load(open(WORK + '/signs.json'))}, open(WORK + '/lights.json', 'w'), indent=1)
    print(open(WORK + '/lights.json').read())


main()
