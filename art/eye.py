"""The LED wall's picture: one violet iris, very close. python eye.py <out.png>"""
import sys
import numpy as np
from PIL import Image
W, H = 660, 888
y, x = np.mgrid[0:H, 0:W].astype(float)
x = (x - W * .5) / (W * .5); y = (y - H * .5) / (W * .5)
r, a = np.hypot(x, y), np.arctan2(y, x)
rng = np.random.default_rng(4)
fib = sum(np.sin(a * k + rng.uniform(0, 6.3) + r * rng.uniform(-6, 6)) / k ** .35 for k in rng.integers(18, 190, 46)) / 7
R0, P = .80, .27
iris = np.clip((R0 - r) / .05, 0, 1) * np.clip((r - P) / .03, 0, 1)
t = np.clip((r - P) / (R0 - P), 0, 1)
v = (.35 + .65 * np.clip(.5 + fib, 0, 1.4)) * (.25 + 1.1 * np.exp(-((t - .28) / .24) ** 2) + .35 * t) * (1 - .75 * t ** 5)
rgb = np.stack([v * (.55 + .5 * (1 - t)), v * (.10 + .55 * (1 - t) ** 3), v * 1.0], -1) * iris[..., None]
sclera = np.clip((r - R0) / .3, 0, 1) * .16
rgb += sclera[..., None] * np.array([.55, .35, 1.])
lid = np.clip((1.02 - np.abs(y) - .34 * x ** 2) / .10, 0, 1)                      # eyelids
rgb *= lid[..., None]
for hx, hy, s, k in ((-.25, -.30, .085, 1.5), (-.13, -.20, .035, .9)):              # window catchlights
    rgb += (k * np.exp(-(((x - hx) / s) ** 4 + ((y - hy) / (s * 1.4)) ** 4)))[..., None] * np.array([.85, .9, 1.])
rgb *= (.72 + .28 * (np.arange(H) % 6 < 4))[:, None, None]                         # LED rows
Image.fromarray((np.clip(rgb, 0, 1) ** (1 / 2.2) * 255).astype('uint8')).save(sys.argv[1])
