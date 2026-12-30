#!/usr/bin/env python3
"""Draws what the call filters put on people: a knitted beanie, a Santa hat, sunglasses, a flower crown, a bow and a party hat.

They lie on a real face in a camera picture, so they have the depth, cloth and light of real things and no drawn outline.
Light comes from the upper left; the call adds the room's own light. Run from the repository's root; needs Pillow, numpy, scipy.
"""
import numpy as np
from PIL import Image
from scipy import ndimage

OUT = "core/calls/src/main/res/drawable-nodpi/fx_%s.webp"
dice = np.random.default_rng(11)


def grid(w, h):
    y, x = np.mgrid[0:h, 0:w].astype(float)
    return (x + .5) / w, (y + .5) / h


def noise(shape, size, seed=0):
    n = ndimage.gaussian_filter(np.random.default_rng(seed).normal(size=shape), size, mode="wrap")
    return n / (n.std() + 1e-9)


def step(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def light(height, strength=1.0, shine=0.0, sharp=24):
    """Brightness of a surface with this height, lit from the upper left; and its glint."""
    gy, gx = np.gradient(height * strength)
    n = np.dstack([-gx, -gy, np.ones_like(gx)])
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    to = np.array([-.42, -.62, .72]) / np.linalg.norm([-.42, -.62, .72])
    half = (to + [0, 0, 1]) / np.linalg.norm(to + [0, 0, 1])
    return .42 + .78 * np.clip(n @ to, 0, 1), shine * np.clip(n @ half, 0, 1) ** sharp


class Paper:
    """Layers with straight alpha, from the back to the front."""

    def __init__(self, w, h):
        self.w, self.h = w, h
        self.rgb = np.zeros((h, w, 3))
        self.a = np.zeros((h, w))

    def put(self, rgb, alpha):
        alpha = np.clip(alpha, 0, 1)
        out = alpha + self.a * (1 - alpha)
        self.rgb = (rgb * alpha[..., None] + self.rgb * (self.a * (1 - alpha))[..., None]) / np.maximum(out, 1e-5)[..., None]
        self.a = out

    def shade(self, dark, where=1.0):
        """A soft shadow, only on what is already there."""
        self.rgb = self.rgb * (1 - np.clip(dark * where, 0, 1))[..., None]

    def save(self, name, width, crop=True):
        img = Image.fromarray(np.dstack([np.clip(self.rgb, 0, 1) * 255, np.clip(self.a, 0, 1) * 255]).astype("uint8"))
        if crop:
            img = img.crop(img.getchannel("A").point(lambda v: 255 if v > 6 else 0).getbbox())
        h = round(img.height * width / img.width)
        img.resize((width, h), Image.LANCZOS).save(OUT % name, "WEBP", quality=92, method=6)
        print(name, width, h, round(h / width, 3))


def hairs(paper, roots, directions, length, colour, thick=1.6, bend=.35, vary=.07, seed=1):
    """Fluff: tapered hairs, the ones further back darker."""
    from PIL import ImageDraw
    r = np.random.default_rng(seed)
    k = 2
    layer = Image.new("RGBA", (paper.w * k, paper.h * k), (0, 0, 0, 0))
    pen = ImageDraw.Draw(layer)
    n = len(roots)
    for i in range(n):
        d = directions[i] / (np.linalg.norm(directions[i]) + 1e-6)
        size = length * r.uniform(.5, 1.2)
        side = np.array([-d[1], d[0]]) * r.normal(0, bend) * size
        c = np.clip(np.array(colour) * (.74 + .30 * i / n) + r.normal(0, vary), 0, 1)
        points = [roots[i] + d * size * t / 5 + side * (t / 5) ** 2 for t in range(6)]
        for t in range(5):
            pen.line([tuple(points[t] * k), tuple(points[t + 1] * k)], fill=tuple(int(v * 255) for v in c) + (int(235 * (1 - t / 6.5)),), width=max(1, round(k * thick * (1 - t / 6))))
    a = np.asarray(layer.resize((paper.w, paper.h), Image.BOX)).astype(float) / 255
    paper.put(a[..., :3], a[..., 3])


def pom(paper, cx, cy, radius, colour, seed=2):
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:paper.h, 0:paper.w].astype(float)
    d = np.hypot(x - cx, y - cy) / radius
    paper.put(np.array(colour) * (.80 - .22 * np.clip((x - cx + (y - cy) * 1.3) / radius, -1, 1))[..., None], step(.92, .72, d))
    n = 3400
    a = r.uniform(0, 2 * np.pi, n)
    q = np.sqrt(r.uniform(0, 1, n))
    order = np.argsort(-q)
    a, q = a[order], q[order]
    roots = np.stack([cx + np.cos(a) * q * radius * .84, cy + np.sin(a) * q * radius * .84], 1)
    out = np.stack([np.cos(a) * q, np.sin(a) * q], 1) + r.normal(0, .30, (n, 2)) + [0, -.05]
    before = paper.rgb.copy()
    hairs(paper, roots, out, radius * .34, colour, 1.7, .3, .035, seed)
    # Round: the side away from the light is darker.
    side = np.clip(((x - cx) * .5 + (y - cy) * .85) / radius, -1, 1)
    near = step(1.35, .9, d)
    paper.rgb = np.where((paper.rgb != before).any(axis=2)[..., None], paper.rgb * (1 - .20 * near * np.clip(side + .15, 0, 1))[..., None], paper.rgb)


def knit(u, v, across, rows):
    """Height of plain knitting: rows of small V's. u and v run from 0 to 1 over the cloth."""
    x = u * across
    f = (x % 1) - .5
    y = v * rows + np.abs(f) * 1.15
    g = (y % 1) - .5
    return np.sqrt(np.clip(1 - (f * 2) ** 2 * .55 - (g * 2) ** 2 * .85, 0, 1)) - .55 * np.exp(-(f / .07) ** 2) - .35 * np.exp(-((np.abs(f) - .5) / .06) ** 2)


def beanie():
    w, h = 1000, 800
    p = Paper(w, h)
    x, y = np.mgrid[0:h, 0:w][::-1].astype(float)
    cx = w / 2
    top, brim, wide = 120., 640., 395.
    # The dome.
    t = np.clip((y - top) / (brim - top), 0, 1)
    half = wide * np.sqrt(np.clip(1 - (1 - t) ** 2.15, 0, 1))
    curve = 34 * (1 - ((x - cx) / wide) ** 2)
    e = np.clip((x - cx) / np.maximum(half, 1), -1, 1)
    dome = step(1.5, -1.5, np.abs(x - cx) - half) * (y > top - 2) * (y < brim + curve)
    dome = ndimage.gaussian_filter(dome, .8)
    u = np.arcsin(e) / np.pi + .5
    v = 1 - np.arcsin(np.clip(1 - t, 0, 1)) / (np.pi / 2)
    cloth = knit(u, v, 46, 40)
    round_ = np.sqrt(np.clip(1 - e ** 2, 0, 1)) * half * .55
    bright, _ = light(ndimage.gaussian_filter(round_, 5) + cloth * 5.2, 1)
    stripe = step(.44, .455, v) * step(.62, .605, v)
    thin = step(.665, .675, v) * step(.715, .705, v)
    colour = np.array([.56, .47, .88])[None, None] * (1 - stripe - thin)[..., None] + np.array([.97, .47, .62])[None, None] * stripe[..., None] + np.array([.97, .93, .98])[None, None] * thin[..., None]
    bright = bright * (.93 + .05 * noise((h, w), 2, 3)) * (1 - .36 * np.abs(e) ** 5) * (1 - .12 * np.clip(e, 0, 1))
    p.put(colour * bright[..., None], dome)
    # Gathered under the pompom.
    p.shade(.45 * np.exp(-(((x - cx) / 120) ** 2 + ((y - top - 22) / 40) ** 2)))
    # The folded cuff, thicker and ribbed.
    c0, c1, cw = 540., 712., 424.
    bow = 46 * (1 - ((x - cx) / cw) ** 2)
    e2 = np.clip((x - cx) / cw, -1, 1)
    s = np.clip((y - bow - c0) / (c1 - c0), 0, 1)
    cuff = step(1.5, -1.5, np.abs(x - cx) - (cw - 16 * (np.abs(s - .5) * 2) ** 3)) * step(-1.5, 1.5, y - bow - c0) * step(1.5, -1.5, y - bow - c1)
    p.shade(.5 * np.exp(-np.clip((c0 + bow - y) / 20, 0, 9)) * (y < c0 + bow))
    u2 = np.arcsin(e2) / np.pi + .5
    rib = np.abs(np.sin(u2 * np.pi * 44))
    rows = np.abs(np.sin(s * np.pi * 9 + rib * .7))
    belly = np.sqrt(np.clip(1 - (s * 2 - 1) ** 2, 0, 1)) * 26
    bright, _ = light(ndimage.gaussian_filter(belly, 3) + np.sqrt(np.clip(1 - e2 ** 2, 0, 1)) * 150 + rib * 11 + rows * 2.6, 1)
    p.put(np.array([.47, .37, .80]) * (bright * (.96 + .04 * noise((h, w), 1.5, 4)) * (1 - .34 * np.abs(e2) ** 5) * (.62 + .38 * step(0, .28, rib)))[..., None], cuff)
    # Loose wool along every edge.
    r = np.random.default_rng(5)
    a = r.uniform(-1, 1, 900)
    roots = np.stack([cx + a * (cw - 4), c1 + 46 * (1 - a ** 2) - 3], 1)
    hairs(p, roots, np.stack([a * .6 + r.normal(0, .5, 900), np.abs(r.normal(.6, .4, 900))], 1), 11, (.56, .47, .88), .8, .6)
    pom(p, cx, 108, 100, (.99, .95, .98))
    p.save("beanie", 640)


def santa():
    w, h = 1200, 760
    p = Paper(w, h)
    x, y = np.mgrid[0:h, 0:w][::-1].astype(float)
    # The cloth: a cone that falls over to the right.
    path = np.array([(500, 610), (505, 500), (530, 370), (605, 262), (725, 215), (850, 232), (950, 295), (1010, 385)], float)
    size = np.array([402, 372, 300, 218, 160, 118, 82, 46], float)
    k = np.linspace(0, 1, len(path))
    fine = np.linspace(0, 1, 260)
    from scipy.interpolate import CubicSpline
    line = CubicSpline(k, path)(fine)
    rad = np.interp(fine, k, size)
    along = CubicSpline(k, path)(fine, 1)
    along /= np.linalg.norm(along, axis=1, keepdims=True)
    height = np.full((h, w), -1.)
    where = np.zeros((h, w))
    across = np.zeros((h, w))
    for i in range(len(fine)):
        dx, dy = x - line[i, 0], y - line[i, 1]
        side = dx * -along[i, 1] + dy * along[i, 0]
        ahead = dx * along[i, 0] + dy * along[i, 1]
        z = 1 - (side / rad[i]) ** 2 - (ahead / (rad[i] * .8 + 12)) ** 2
        z = np.sqrt(np.clip(z, 0, 1)) * rad[i] * .8 + i * .25
        better = z > height + 1e-9
        inside = (np.abs(side) < rad[i]) & better & (z > i * .25)
        height[inside] = z[inside]
        where[inside] = fine[i]
        across[inside] = side[inside] / rad[i]
    cloth = (height > 0) & (y < 640)
    soft = ndimage.gaussian_filter(np.where(cloth, height, 0), 7)
    folds = 9 * np.sin(across * 6 + where * 17 + 1.2 * noise((h, w), 60, 6)) * step(.12, .45, where) + 5 * np.sin(across * 13 - where * 30) * step(.3, .6, where)
    bright, glint = light(soft + ndimage.gaussian_filter(folds, 5) + noise((h, w), 1.1, 7) * .34, 1, .14, 9)
    rim = np.clip(1 - ndimage.distance_transform_edt(cloth) / 46, 0, 1) ** 2
    red = np.array([.80, .055, .075]) * bright[..., None] + np.array([1., .45, .42]) * (glint + .10 * rim)[..., None]
    p.put(red, ndimage.gaussian_filter(cloth.astype(float), 1.0))
    # Fur around the edge.
    cx, cy, wide = 500., 606., 452.
    r = np.random.default_rng(8)
    n = 15000
    a = r.uniform(-1, 1, n)
    q = r.uniform(-1, 1, n)
    lift = 40 * (1 - a ** 2)
    base = np.abs(x - cx) < wide
    s = (y - (cy + 40 * (1 - ((x - cx) / wide) ** 2))) / 60
    p.shade(.55 * np.exp(-np.clip((-s - .7) * 60 / 22, 0, 9)) * base * (s < 0))
    band = step(1.02, .9, np.hypot(np.clip((np.abs(x - cx) - (wide - 60)) / 60, 0, 9), s))
    p.put(np.array([.90, .89, .90]) * (.86 - .22 * s)[..., None], band)
    order = np.argsort(-np.abs(q) + r.normal(0, .3, n))
    a, q, lift = a[order], q[order], lift[order]
    ends = np.sqrt(np.clip(1 - np.clip((np.abs(a) - .87) / .13, 0, 1) ** 2, 0, 1))
    roots = np.stack([cx + a * wide * .985, cy + lift + q * 52 * ends], 1)
    way = np.stack([a * .8 + r.normal(0, .55, n), q * .95 + r.normal(0, .4, n) + .12], 1)
    # Lower hairs are in shadow.
    for part, tone in ((q > .35, .84), ((q <= .35) & (q > -.3), .96), (q <= -.3, 1.02)):
        hairs(p, roots[part], way[part], 34, np.array((.98, .975, .985)) * tone, 1.7, .5, .03, 9)
    pom(p, 1022, 440, 92, (.99, .985, .99), 10)
    p.save("santa_hat", 760)


def shades():
    w, h = 1200, 400
    p = Paper(w, h)
    x, y = np.mgrid[0:h, 0:w][::-1].astype(float)

    def lens(cx, cy, grow=0.):
        dx, dy = (x - cx) / (224 + grow), (y - cy) / (138 + grow)
        # Flat at the top, rounder below.
        dy = np.where(dy < 0, dy * 1.34, dy)
        # Narrower towards the cheeks, higher at the temples.
        dx = dx * (1 + .13 * np.clip(dy, -1, 1))
        return (np.abs(dx) ** 3.4 + np.abs(dy) ** 2.7) ** (1 / 3.0)

    frame = np.zeros((h, w))
    for cx in (340, 860):
        frame = np.maximum(frame, step(1.006, .994, lens(cx, 195, 24)))
    bridge = np.exp(-(((x - 600) / 74) ** 4)) * step(2, -2, np.abs(y - 128 - ((x - 600) / 74) ** 2 * 10) - 17)
    arms = np.zeros((h, w))
    for way in (-1, 1):
        along = (x - 600) * way
        arms = np.maximum(arms, step(488, 494, along) * step(598, 592, along) * step(2, -2, np.abs(y - 118 + (along - 490) * .06) - 25 + (along - 490) * .05))
    frame = np.maximum(np.maximum(frame, bridge), arms)
    deep = np.minimum(ndimage.distance_transform_edt(frame > .5), 15)
    bright, glint = light(np.sqrt(np.clip(1 - (1 - deep / 15) ** 2, 0, 1)) * 15, 1, 1.0, 20)
    p.put(np.array([.055, .05, .06]) * bright[..., None] + (glint * .75)[..., None] * np.array([1, .97, .93]), frame)
    for cx in (340, 860):
        m = lens(cx, 195, 0)
        inside = step(1.006, .994, m)
        down = np.clip((y - 60) / 275, 0, 1)
        dark = np.array([.035, .035, .05]) * (1 - down)[..., None] + np.array([.20, .15, .16]) * down[..., None]
        # The room in the glass: a bright window, and a softer second one.
        sky = np.exp(-(((x - cx) * .92 + (y - 195) * .75 + 92) / 40) ** 4) * step(1.0, .8, m) * step(330, 90, y)
        thin = np.exp(-(((x - cx) * .92 + (y - 195) * .75 + 18) / 12) ** 4) * step(1.0, .82, m) * step(330, 90, y)
        edge = step(.80, 1.0, m) * step(150, 330, y) * .16
        tone = dark + ((sky * .34 + thin * .22) * (1 - .55 * down) + edge)[..., None] * np.array([.86, .93, 1.])
        # Clear enough to guess the eyes behind.
        solid = inside * (.965 - .21 * down + .1 * sky)
        p.rgb = np.where(inside[..., None] > .02, p.rgb * (1 - inside)[..., None] + tone * inside[..., None], p.rgb)
        p.a = p.a * (1 - inside) + solid * inside
        ring = np.exp(-((m - 1.0) / .022) ** 2)
        p.shade(ring * .5)
    p.save("shades", 720)


def petal_field(x, y, cx, cy, angle, long, wide):
    c, s = np.cos(angle), np.sin(angle)
    a = ((x - cx) * c + (y - cy) * s) / long
    b = (-(x - cx) * s + (y - cy) * c) / wide
    reach = np.sqrt(np.clip(a, 0, 1)) * np.sqrt(np.clip(1.02 - np.clip(a, 0, 2) ** 3.2, 0, 1)) * 1.12
    return a, b / np.maximum(reach, 1e-3), (a > 0) & (a < 1.02)


def flower(p, cx, cy, size, colour, heart, petals=5, turn=0., seed=0):
    r = np.random.default_rng(seed)
    pad = int(size * 1.5)
    x0, x1, y0, y1 = max(0, int(cx) - pad), min(p.w, int(cx) + pad), max(0, int(cy) - pad), min(p.h, int(cy) + pad)
    y, x = np.mgrid[y0:y1, x0:x1].astype(float)
    part = Paper(x1 - x0, y1 - y0)
    d = np.hypot(x - cx - size * .10, y - cy - size * .16)
    for ring, (many, scale, tone) in enumerate(((petals, 1.0, .90), (petals, .74, 1.04))):
        for i in range(many):
            a = turn + (i + ring * .5) * 2 * np.pi / many + r.normal(0, .06)
            long, wide = size * scale * r.uniform(.94, 1.06), size * scale * .50
            along, across, ok = petal_field(x, y, cx, cy, a, long, wide)
            m = ok * step(1.03, .95, np.abs(across))
            m = ndimage.gaussian_filter(m.astype(float), .7)
            cup = (1 - across ** 2) * np.clip(along, 0, 1) * size * .20 + np.cos(across * 9) * size * .006 * (along > .15)
            bright, _ = light(ndimage.gaussian_filter(np.where(ok, cup, 0), 1.6), 1.4)
            shadow = ndimage.gaussian_filter(m, size * .05)
            part.shade(np.roll(shadow, (int(size * .03), int(size * .02)), (0, 1)) * .30)
            deep = np.clip(1 - along * 1.5, 0, 1)[..., None]
            base = np.array(colour) * tone
            part.put(np.clip((base * (1 - deep * .30) + base * np.array([.9, .5, .6]) * deep * .30) * (bright * 1.08)[..., None], 0, 1), m)
    c = np.hypot(x - cx, y - cy) / (size * .23)
    dome = np.sqrt(np.clip(1 - c ** 2, 0, 1)) * size * .16 + noise(c.shape, 1.6, seed + 40) * size * .008
    bright, glint = light(dome, 1.2, .2, 10)
    part.shade(.45 * np.exp(-np.clip(c - .9, 0, 9) * 3.4))
    part.put(np.array(heart) * bright[..., None] + glint[..., None], step(1.03, .93, c))
    a = np.zeros((p.h, p.w))
    rgb = np.zeros((p.h, p.w, 3))
    a[y0:y1, x0:x1] = part.a
    rgb[y0:y1, x0:x1] = part.rgb
    p.shade(.34 * np.roll(ndimage.gaussian_filter(a, size * .09), (int(size * .10), int(size * .05)), (0, 1)))
    p.put(rgb, a)


def leaf(p, cx, cy, angle, long, seed):
    x, y = np.mgrid[0:p.h, 0:p.w][::-1].astype(float)
    a, b, ok = petal_field(x, y, cx, cy, angle, long, long * .27)
    m = ndimage.gaussian_filter((ok * step(1.03, .94, np.abs(b))).astype(float), .8)
    vein = np.exp(-(b / .07) ** 2) * .5 + .22 * np.exp(-((((a * 7 - np.abs(b) * 1.6) % 1) - .5) / .11) ** 2)
    bright, glint = light(ndimage.gaussian_filter((1 - np.abs(b)) * long * .09 * ok, 1.4) - vein * 2.2, 1.2, .18, 12)
    tone = np.array([[.30, .52, .22], [.38, .60, .27], [.24, .46, .25]][seed % 3])
    p.shade(.25 * np.roll(ndimage.gaussian_filter(m, 7), (8, 4), (0, 1)))
    p.put(tone * bright[..., None] + glint[..., None] * .5, m)


def crown():
    w, h = 1400, 560
    p = Paper(w, h)
    r = np.random.default_rng(21)

    def spot(t):
        return 700 + t * 590, 190 + 205 * abs(t) ** 2.1

    x, y = np.mgrid[0:h, 0:w][::-1].astype(float)
    t = np.clip((x - 700) / 590, -1, 1)
    twig = np.abs(y - (190 + 205 * np.abs(t) ** 2.1) - 5 * np.sin(x / 23))
    p.put(np.array([.36, .25, .15]) * (1.1 - twig / 16)[..., None], step(10, 7, twig) * (np.abs(x - 700) < 600))
    for i, t in enumerate(np.linspace(-.99, .99, 26)):
        cx, cy = spot(t)
        lie = np.arctan2(205 * 2.1 * abs(t) ** 1.1 * np.sign(t), 590)
        leaf(p, cx, cy, lie + (-1.1 if i % 2 else 1.0) + (np.pi if t < 0 else 0) * (i % 3 == 0) + r.normal(0, .25), r.uniform(74, 108), i)
    tones = {"rose": ((.98, .55, .66), (.98, .80, .32)), "sun": ((1., .80, .35), (.62, .34, .14)), "lilac": ((.75, .64, .97), (.99, .85, .42)), "white": ((.99, .97, .96), (.98, .77, .27)), "peach": ((1., .69, .52), (.95, .80, .36))}
    # Small ones in the gaps, big ones on top.
    for i, t in enumerate((-.90, -.58, -.27, .14, .45, .74, .99)):
        cx, cy = spot(t)
        a, b = tones[("white", "sun", "rose", "peach", "white", "lilac", "sun")[i]]
        flower(p, cx, cy + r.uniform(-30, 26), 42, a, b, 5, r.uniform(0, 6), 60 + i)
    for i, (t, kind, size) in enumerate(((-.97, "rose", 70), (-.73, "lilac", 80), (.86, "peach", 74), (-.43, "peach", 92), (.60, "rose", 86), (.30, "sun", 94), (-.07, "white", 106))):
        cx, cy = spot(t)
        a, b = tones[kind]
        flower(p, cx, cy, size, a, b, 6 if kind in ("white", "sun") else 5, r.uniform(0, 6), 80 + i)
    p.save("flower_crown", 760)


def bow():
    w, h = 900, 700
    p = Paper(w, h)
    x, y = np.mgrid[0:h, 0:w][::-1].astype(float)
    pink = np.array([.93, .36, .53])

    def satin(m, height, seed):
        bright, glint = light(ndimage.gaussian_filter(height, 4) + noise((h, w), 1.6, seed) * .05, 1, .55, 13)
        p.shade(.30 * np.roll(ndimage.gaussian_filter(m, 14), (16, 8), (0, 1)))
        dots = np.zeros((h, w))
        for gx in range(-1, 14):
            for gy in range(-1, 12):
                cx, cy = gx * 78 + (gy % 2) * 39, gy * 68
                dots = np.maximum(dots, step(17, 14.5, np.hypot(x - cx - height * .10, y - cy)))
        tone = pink * (1 - dots)[..., None] + np.array([1., .95, .96]) * dots[..., None]
        p.put(tone * (bright * 1.04)[..., None] + (glint * .55)[..., None], ndimage.gaussian_filter(m, 1.0))

    for way in (-1, 1):
        # The ends that hang down.
        dx = (x - 450) * way
        t = np.clip((y - 330) / 330, 0, 1)
        mid, half = 24 + 128 * t ** .9, 30 + 46 * t
        end = 650 - 44 * np.clip(1 - np.abs(dx - mid) / half, 0, 1)
        m = step(1.5, -1.5, np.abs(dx - mid) - half) * (y > 320) * step(1.5, -1.5, y - end)
        satin(m.astype(float), (18 * np.sin((dx - mid) / half * 3.4 + t * 2.4)) * m, 30 + way)
    for way in (-1, 1):
        dx = (x - 450) * way / 372
        cy = 300 - 26 * np.clip(dx, 0, 1)
        half = 60 + 158 * np.sin(np.clip(dx, 0, 1) * np.pi * .60) ** 1.2
        half = half * np.sqrt(np.clip(1 - np.clip((dx - .84) / .16, 0, 1) ** 2, 0, 1))
        b = (y - cy) / np.maximum(half, 1)
        m = ((dx > .0) & (dx < 1) & (np.abs(b) < 1)).astype(float)
        full = np.sqrt(np.clip(1 - b ** 2, 0, 1)) * half * .62 * step(0, .6, dx)
        # Pleats run out from the knot.
        pleats = 17 * np.cos(b * 7.5) * np.clip(1 - dx * 1.15, 0, 1) + 7 * np.cos(b * 17 + 1) * np.clip(1 - dx * 1.8, 0, 1)
        satin(m, (full + pleats) * m, 32 + way)
        p.shade(.42 * np.exp(-((dx / .20) ** 2)) * (dx > 0) * m)
    m = (np.abs((x - 450) / 62) ** 3 + np.abs((y - 304) / 82) ** 3 < 1).astype(float)
    satin(m, np.sqrt(np.clip(1 - ((x - 450) / 62) ** 2, 0, 1)) * 40 + 5 * np.cos((x - 450) / 8), 40)
    p.save("bow", 460)


def party():
    w, h = 760, 1040
    p = Paper(w, h)
    x, y = np.mgrid[0:h, 0:w][::-1].astype(float)
    cx, top, low, wide = 380., 150., 900., 300.
    t = np.clip((y - top) / (low - top), 0, 1)
    half = wide * t + 5
    e = np.clip((x - cx) / half, -1, 1)
    sag = 54 * np.sqrt(np.clip(1 - ((x - cx) / wide) ** 2, 0, 1))
    m = step(1.5, -1.5, np.abs(x - cx) - half) * (y > top) * step(1.5, -1.5, y - low - sag)
    round_ = np.sqrt(np.clip(1 - e ** 2, 0, 1))
    u = np.arcsin(e) / np.pi
    turn = (t * 7.4 + u * 1.7) % 1
    stripe = step(0, .02, turn) * step(.5, .48, turn)
    colour = np.array([.95, .36, .55]) * stripe[..., None] + np.array([1., .80, .30]) * (1 - stripe)[..., None]
    # Foil: a bright band down the side the light comes from.
    foil = np.exp(-((e + .42) / .16) ** 2) * .34 + np.exp(-((e - .62) / .08) ** 2) * .10
    bright = .54 + .52 * np.clip(round_ * .75 - e * .42, 0, 1.1)
    grain = 1 + .035 * noise((h, w), 1.3, 50)
    p.put(colour * (bright * grain)[..., None] + foil[..., None] * np.array([1, .98, .92]), m)
    r = np.random.default_rng(51)
    for _ in range(26):
        k = r.uniform(.18, .94)
        q = r.uniform(-.86, .86)
        px, py, s = cx + q * (wide * k), top + k * (low - top), 9 + 6 * k
        d = np.hypot((x - px) / np.sqrt(1 - q * q), y - py)
        p.put(np.full((h, w, 3), np.array([1, .99, .97]) * (.74 + .28 * (1 - abs(q)))), step(s + 1.2, s - 1.2, d) * m)
    # Tinsel around the edge.
    n = 5200
    a = r.uniform(-1, 1, n)
    roots = np.stack([cx + a * wide, low + 54 * np.sqrt(1 - a ** 2) + r.normal(0, 9, n)], 1)
    way = np.stack([a * .5 + r.normal(0, .8, n), r.normal(0, .8, n)], 1)
    p.shade(.4 * np.exp(-np.clip((low + sag - y) / 34, 0, 9)) * m)
    hairs(p, roots, way, 38, (.36, .72, .98), 2.2, .5, .16, 52)
    pom(p, cx, 132, 92, (.45, .78, 1.), 53)
    p.save("party_hat", 420)


def snow(name, w, h, top, low, width):
    """Fresh snow: [top] and [low] say where it begins and ends above and below, for every x from 0 to 1."""
    p = Paper(w, h)
    x, y = grid(w, h)
    rough = noise((h, w), 26, 70) * .020 + noise((h, w), 9, 71) * .010 + noise((h, w), 3, 72) * .004
    a, b = top(x) + rough, low(x) + noise((h, w), 14, 73) * .020 + noise((h, w), 5, 74) * .012
    inside = np.minimum(y - a, b - y)
    m = step(-.004, .010, inside)
    # Round at the top, thinning out at the bottom where single flakes cling.
    thick = np.sqrt(np.clip(inside / .16, 0, 1)) * h * .16
    bright, glint = light(ndimage.gaussian_filter(thick, 6) + noise((h, w), 7, 75) * 2.4 + noise((h, w), 2, 76) * .55, 1, .16, 18)
    deep = np.clip((y - a) / np.maximum(b - a, .02), 0, 1)
    tone = np.array([1., 1., 1.]) * (1 - deep)[..., None] + np.array([.80, .88, .985]) * deep[..., None]
    sparkle = (np.random.default_rng(77).uniform(size=(h, w)) > .9985) * 1.0
    sparkle = ndimage.gaussian_filter(sparkle, 1.0) * 5
    p.put(np.clip(tone * np.clip(bright * .42 + .60, 0, 1.02)[..., None] + (glint + sparkle * .5)[..., None], 0, 1), m)
    r = np.random.default_rng(78)
    crumbs = np.zeros((h, w))
    for _ in range(170):
        u = r.uniform(.03, .97)
        i = min(w - 1, int(u * w))
        v = b[min(h - 1, int(np.clip(low(np.array(u)), 0, .99) * h)), i] + abs(r.normal(0, .035))
        s = r.uniform(2, 7)
        crumbs = np.maximum(crumbs, step(s, s * .3, np.hypot(x * w - u * w, (y - v) * h)) * r.uniform(.5, 1))
    p.put(np.full((h, w, 3), .97), crumbs * (a < b))
    p.save(name, width, crop=False)


def snow_cap():
    # On a head: thick on the crown, thin at the temples, its lower edge follows the hair.
    arch = lambda x: np.sqrt(np.clip(1 - np.clip(np.abs(x * 2 - 1) / .97, 0, 1) ** 2.4, 0, 1))
    snow("snow_cap", 1000, 560, lambda x: .93 - .87 * arch(x), lambda x: .985 - .45 * arch(x) + .03 * np.sin(x * 23), 520)


def snow_drift():
    # On a shoulder: from the neck out, falling to the right.
    hill = lambda x: np.clip(np.sin(np.clip(x, 0, 1) * np.pi), 0, 1) ** .55
    snow("snow_drift", 900, 420, lambda x: .52 + .34 * x ** 1.7 - .34 * hill(x), lambda x: .50 + .36 * x ** 1.7 + .10 * hill(x) + .02 * np.sin(x * 31), 460)


if __name__ == "__main__":
    import sys
    every = dict(beanie=beanie, santa=santa, shades=shades, crown=crown, bow=bow, party=party, cap=snow_cap, drift=snow_drift)
    for name in sys.argv[1:] or every:
        every[name]()
