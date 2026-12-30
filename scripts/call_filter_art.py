#!/usr/bin/env python3
"""Cuts Whity out of his own stickers for the call filters (what people wear is drawn by call_wardrobe.py). Run from the repository's root; needs Pillow, numpy and scipy.

What sits on a person must not look like a sticker: the painted white border goes, exactly as far as it reaches, and fine
fur grows over the cut so that it melts into hair and cloth. Everything is made at twice the stickers' size.
"""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage

SRC = "core/designsystem/src/main/res/drawable-nodpi/whity_%s.webp"
OUT = "core/calls/src/main/res/drawable-nodpi/fx_%s.webp"
UP = 2


def load(name):
    return Image.open(SRC % name).convert("RGBA")


def alone(img):
    """Only Whity: the hearts, ticks and words around are separate pieces once the soft shadow between them is ignored."""
    a = np.asarray(img).copy()
    solid = ndimage.binary_erosion(a[..., 3] > 235, iterations=3)
    label, n = ndimage.label(solid)
    big = np.argmax(ndimage.sum(solid, label, range(1, n + 1))) + 1
    keep = ndimage.binary_dilation(label == big, iterations=6)
    a[..., 3] = np.where(keep, a[..., 3], 0)
    return Image.fromarray(a)


def bare(img, reach=12, white=243, apart=2):
    """Without the painted border: from outside inwards, only through what is as white as paper.
    [apart]: how thick a link has to be to belong to Whity, and not to a heart beside him."""
    a = np.asarray(img.convert("RGBA"))
    big = img.resize((img.width * UP, img.height * UP), Image.LANCZOS)
    rgb = np.asarray(big)[..., :3].astype(float)
    alpha = np.asarray(big)[..., 3].astype(float) / 255
    paper = ndimage.gaussian_filter(a[..., :3].min(axis=2).astype(float), .6) >= white
    solid = a[..., 3] > 200
    outside = ~solid
    # The picture may end at its own edge: that is outside, too.
    depth = ndimage.distance_transform_edt(np.pad(solid, 1))[1:-1, 1:-1]
    border = ndimage.binary_propagation(outside | (depth <= 5), mask=outside | (depth <= 5) | (paper & (depth <= reach)))
    inner = ndimage.binary_opening(solid & ~border, iterations=apart)
    label, n = ndimage.label(inner)
    inner = ndimage.binary_fill_holes(label == np.argmax(ndimage.sum(inner, label, range(1, n + 1))) + 1)
    # Whole curves, no crumbs.
    inner = ndimage.gaussian_filter(ndimage.binary_erosion(inner).astype(float), 1.8) > .52
    soft = np.asarray(Image.fromarray((inner * 255).astype("uint8")).resize(big.size, Image.BICUBIC)).astype(float) / 255
    soft = np.clip((ndimage.gaussian_filter(soft, 1.1) - .30) / .45, 0, 1) * (alpha > .5)
    # Colours of the cut edge come from inside, so nothing of the border's white is left in half-clear pixels.
    sure = soft > .97
    near = ndimage.distance_transform_edt(~sure, return_distances=False, return_indices=True)
    rgb = np.where(sure[..., None], rgb, rgb[near[0], near[1]])
    sharp = np.clip(rgb + (rgb - ndimage.gaussian_filter(rgb, (1.4, 1.4, 0))) * .55, 0, 255)
    return sharp, soft


def fur(rgb, alpha, length=9, dense=1.0, where=None, lean=(0, 0), seed=3, only_white=True, opacity=.75):
    """Short hairs over the edge, in the colours just inside it. [where](x, y, nx, ny): how long there, 0 to 1. [lean]: which way they lie."""
    h, w = alpha.shape
    pad = int(length * 1.6) + 4
    rgb = np.pad(rgb, ((pad, pad), (pad, pad), (0, 0)), mode="edge")
    alpha = np.pad(alpha, pad)
    k = 3
    layer = Image.new("RGBA", (alpha.shape[1] * k, alpha.shape[0] * k), (0, 0, 0, 0))
    pen = ImageDraw.Draw(layer)
    solid = alpha > .5
    dist = ndimage.gaussian_filter(ndimage.distance_transform_edt(solid) - ndimage.distance_transform_edt(~solid), 2.2)
    gy, gx = np.gradient(-dist)
    ys, xs = np.nonzero(solid & (dist < 1.6))
    dice = np.random.default_rng(seed)
    order = dice.permutation(len(ys))[: int(len(ys) * dense)]
    for i in order:
        y, x = ys[i], xs[i]
        n = np.array([gx[y, x], gy[y, x]])
        n = n / (np.linalg.norm(n) + 1e-6)
        much = 1.0 if where is None else where((x - pad) / w, (y - pad) / h, n[0], n[1])
        if much <= .03:
            continue
        inside = (int(np.clip(y - n[1] * 5, 0, alpha.shape[0] - 1)), int(np.clip(x - n[0] * 5, 0, alpha.shape[1] - 1)))
        colour = rgb[inside] + dice.normal(0, 7)
        if only_white and (colour.min() < 150 or colour.max() - colour.min() > 62):
            continue
        d = n + np.array(lean) + dice.normal(0, .34, 2)
        d = d / (np.linalg.norm(d) + 1e-6)
        size = length * much * dice.uniform(.45, 1.25)
        bend = np.array([-d[1], d[0]]) * dice.normal(0, .22) * size
        start = np.array([x, y], float) - n * 2.5
        rows = 5
        points = [start + d * size * t / rows + bend * (t / rows) ** 2 for t in range(rows + 1)]
        c = tuple(int(v) for v in np.clip(colour, 0, 255))
        for t in range(rows):
            f = t / rows
            pen.line([tuple(points[t] * k), tuple(points[t + 1] * k)], fill=c + (int(255 * opacity * (1 - f) ** .8),), width=max(1, round(k * 1.15 * (1 - f * .7))))
    hair = np.asarray(layer.resize((alpha.shape[1], alpha.shape[0]), Image.BOX).convert("RGBA")).astype(float)
    ha = hair[..., 3] / 255
    out = ha + alpha * (1 - ha)
    mixed = (hair[..., :3] * ha[..., None] + rgb * (alpha * (1 - ha))[..., None]) / np.maximum(out, 1e-4)[..., None]
    # Only over the edge: inside, the photo is better than any drawn hair.
    keep = np.clip(1 - (dist - 1) / 3, 0, 1)[..., None]
    return np.where(alpha[..., None] > .97, rgb * (1 - keep * .5) + mixed * keep * .5, mixed), out


def picture(rgb, alpha):
    img = Image.fromarray(np.dstack([np.clip(rgb, 0, 255), np.clip(alpha, 0, 1) * 255]).astype("uint8"))
    return img.crop(img.getchannel("A").point(lambda v: 255 if v > 6 else 0).getbbox())


def cut(rgb, alpha, polygon, feather):
    """A part of Whity, ending softly along [polygon] (in parts of the picture's width and height)."""
    h, w = alpha.shape
    mask = Image.new("L", (w * 2, h * 2), 0)
    ImageDraw.Draw(mask).polygon([(x * w * 2, y * h * 2) for x, y in polygon], fill=255)
    m = np.asarray(mask.filter(ImageFilter.GaussianBlur(feather * 2)).resize((w, h), Image.BOX)).astype(float) / 255
    return alpha * m


def save(img, name, width):
    h = round(img.height * width / img.width)
    img.resize((width, h), Image.LANCZOS).save(OUT % name, "WEBP", quality=92, method=6)
    print(name, width, h, round(h / width, 3))


if __name__ == "__main__":
    # Lying and sitting: no hairs where it rests on something.
    def resting(x, y, nx, ny):
        return 0 if ny > .55 and y > .8 else 1

    for source, name, width in (("p07_04", "nap", 640), ("p06_07", "startled", 520), ("p07_06", "calm", 640), ("p07_07", "laugh", 520), ("p12_08", "fly", 640)):
        whole = alone(load(source))
        if name == "fly":
            # Without the drawn speed lines: he moves for real here.
            a = np.asarray(whole).copy()
            a[int(a.shape[0] * .60):, : int(a.shape[1] * .285), 3] = 0
            whole = Image.fromarray(a)
        rgb, alpha = bare(whole, apart=6 if name == "laugh" else 2)
        save(picture(*fur(rgb, alpha, 8, .8, resting)), name, width)
    lying = alone(load("p06_04"))
    rgb, alpha = bare(lying, apart=7)
    save(picture(*fur(rgb, alpha, 7, .7, resting)), "sleepy", 560)

    # To wear. The ears end in long hairs that lie over the person's own.
    rgb, alpha = bare(load("p07_06"))
    left = cut(rgb, alpha, [(-.02, -.02), (.30, .00), (.352, .20), (.322, .33), (.265, .41), (.20, .435), (.10, .44), (-.02, .25)], 2.2)
    right = cut(rgb, alpha, [(1.02, -.02), (.70, .00), (.648, .20), (.678, .33), (.735, .41), (.80, .435), (.90, .44), (1.02, .25)], 2.2)
    # Long where an ear meets the head, short around its rim.
    save(picture(*fur(rgb, left, 26, 1.0, lambda x, y, nx, ny: 1 if (ny > .25 and y > .24) or (nx > .35 and y > .10) else .30, lean=(.1, .7), only_white=False)), "ear_left", 360)
    save(picture(*fur(rgb, right, 26, 1.0, lambda x, y, nx, ny: 1 if (ny > .25 and y > .24) or (nx < -.35 and y > .10) else .30, lean=(-.1, .7), only_white=False)), "ear_right", 360)
    # The nose from the picture that looks straight ahead, with a little of the muzzle around it.
    rgb, alpha = bare(load("p06_07"))
    muzzle = cut(rgb, alpha, [(.425, .405), (.475, .375), (.545, .372), (.60, .40), (.625, .455), (.615, .515), (.565, .545), (.50, .552), (.44, .53), (.41, .47)], 5)
    save(picture(rgb, muzzle), "nose", 300)
    rgb, alpha = bare(load("p13_06"))
    piece = cut(rgb, alpha, [(.24, .60), (.42, .57), (.43, .70), (.36, .90), (.25, .90), (.21, .74)], 2)
    # Only what is pink: not the fur and lips around it.
    r, g = rgb[..., 0], rgb[..., 1]
    pink = ndimage.binary_opening((r - g > 38) & (r > 120) & (piece > .3), iterations=3)
    label, n = ndimage.label(pink)
    pink = ndimage.binary_fill_holes(label == np.argmax(ndimage.sum(pink, label, range(1, n + 1))) + 1)
    save(picture(rgb, piece * np.clip((ndimage.gaussian_filter(pink.astype(float), 1.6) - .25) / .5, 0, 1)), "tongue", 240)
