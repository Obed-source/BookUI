"""Templates 3 and 4 from their art (tools/art/template-N.webp): python tools/make_themes.py
Writes spread.png (768x452, double page) and book.png (512x512, normal book) and copies the arrows and text field of template-1."""
import pathlib, shutil
import numpy as np
from PIL import Image, ImageDraw
R = pathlib.Path(__file__).resolve().parents[1]
GUI = 'assets/minecraft/textures/gui'


def cut_checker(im):
    """The art came with the 'transparent' checkerboard painted in: out from the edges up to the black outline."""
    a = np.asarray(im.convert('RGB')).astype(int)
    lum = a.mean(2)
    m = Image.fromarray(((lum > 120) & (np.ptp(a, 2) < 14)).astype(np.uint8) * 255).convert('L')
    for p in [(0, 0), (im.width - 1, 0), (0, im.height - 1), (im.width - 1, im.height - 1), (im.width // 2, 0), (im.width // 2, im.height - 1)]:
        if m.getpixel(p) == 255: ImageDraw.floodfill(m, p, 128)
    out = np.asarray(m) == 128
    near = out.copy()
    for _ in range(4):
        n = near.copy(); n[1:] |= near[:-1]; n[:-1] |= near[1:]; n[:, 1:] |= near[:, :-1]; n[:, :-1] |= near[:, 1:]; near = n
    rgba = np.dstack([a, np.full(lum.shape, 255)]).astype(np.uint8)
    rgba[out] = 0
    halo = near & ~out & (np.ptp(a, 2) < 40)          # the soft edge between the outline and the background
    rgba[halo, :3] = 0
    rgba[halo, 3] = np.clip(255 - lum[halo] * 255 / 245, 0, 255)
    return Image.fromarray(rgba, 'RGBA')


def warp(im, xs, ys, size):
    """Piecewise resize: columns xs [(from, to)...] and rows ys go to those places, straight in between."""
    pre = np.asarray(im).astype(np.float32)
    pre[..., :3] *= pre[..., 3:] / 255
    def axis(arr, pts, n):
        out = np.zeros((n, *arr.shape[1:]), np.float32)
        c = np.cumsum(np.concatenate([np.zeros((1, *arr.shape[1:]), np.float32), arr]).astype(np.float64), 0)
        src, dst = zip(*pts)
        edge = np.interp(np.arange(n + 1), dst, src)
        def at(v):
            i = np.minimum(np.floor(v).astype(int), len(arr) - 1); f = (v - i).reshape(-1, *[1] * (arr.ndim - 1))
            return c[i] * (1 - f) + c[i + 1] * f
        w = np.maximum(np.diff(edge), 1e-9).reshape(-1, *[1] * (arr.ndim - 1))
        out[:] = (at(edge[1:]) - at(edge[:-1])) / w
        k = (np.arange(n) >= dst[0]) & (np.arange(n) < dst[-1])
        out[~k] = 0
        return out
    v = axis(pre, ys, size[1])
    v = axis(v.transpose(1, 0, 2), xs, size[0]).transpose(1, 0, 2)
    al = v[..., 3:]
    v[..., :3] = np.where(al > 0, v[..., :3] * 255 / np.maximum(al, 1e-6), 0)
    v[..., 3] = np.where(v[..., 3] > 235, 255, np.where(v[..., 3] < 20, 0, v[..., 3]))
    v[v[..., 3] == 0] = 0
    return Image.fromarray(np.clip(np.round(v), 0, 255).astype(np.uint8), 'RGBA')


def single(im, x0, border, right):
    """One page for the normal book: the right page of the art, with its outer border mirrored on the left."""
    a = np.asarray(im)
    left = a[:, right - border:right][:, ::-1].astype(np.float32)
    body = a[:, x0:right].astype(np.float32)
    b = 40
    t = np.linspace(0, 1, b)[None, :, None]
    # blend over b columns so the paper has no seam
    mix = a[:, right - border - b:right - border][:, ::-1] * (1 - t) + body[:, :b] * t
    return Image.fromarray(np.concatenate([left, mix, body[:, b:]], 1).round().astype(np.uint8), 'RGBA')


def behind(spread, corner=0):
    """The cover seen behind the notch and the corners at the top (its own bottom edge, upside down): the client draws a
    white outline round x 12-372, y 0-226 after a click, and only an opaque cover hides it."""
    h = 60
    under = Image.new('RGBA', spread.size)
    under.paste(spread.crop((0, spread.height - h, spread.width, spread.height)).transpose(Image.Transpose.FLIP_TOP_BOTTOM), (0, 0))
    if corner:                                            # the old corners of the cover, now under a whole one
        spread = spread.copy()
        spread.paste((0, 0, 0, 0), (0, 0, corner, 48))
        spread.paste((0, 0, 0, 0), (spread.width - corner, 0, spread.width, 48))
    under.alpha_composite(spread)
    a = np.asarray(under).copy()
    ring = np.zeros(a.shape[:2], bool)
    ring[:2, 24:744] = ring[-2:, 24:744] = ring[:, 24:26] = ring[:, 742:744] = True
    a[ring & (a[..., 3] > 0), 3] = 255
    return Image.fromarray(a, 'RGBA')


def save(n, spread, book):
    d = R / f'themes/template-{n}'
    for p, im in ((d / 'assets/bookui/textures/gui/spread.png', spread), (d / GUI / 'book.png', book)):
        p.parent.mkdir(parents=True, exist_ok=True)
        im.save(p, optimize=True)
    shutil.copytree(R / 'themes/template-1' / GUI / 'sprites', d / GUI / 'sprites', dirs_exist_ok=True)
    (d / 'THEME.md').write_text(f'# template-{n}\nMade by tools/make_themes.py from tools/art/template-{n}.webp\n', encoding='utf-8')


# --- 3: red leather with a ribbon
im = cut_checker(Image.open(R / 'tools/art/template-3.webp'))
book = single(im, 1052, 160, 1588)
rib = im.crop((320, 817, 380, 925))
im.paste((0, 0, 0, 0), (0, 891, 760, im.height))        # the ribbon hung out of the book: it goes up 39 px, tail included
im.alpha_composite(rib, (320, 778))
spread = warp(im, [(82, 0), (1589, 768)], [(23, 0), (57, 16), (787, 410), (889, 452)], (768, 452))
spread = behind(spread, 21)
w = book.width
book = warp(book, [(0, 186 - w * .243), (w, 186 + w * .243)], [(23, 2), (57, 15), (787, 347), (892, 384)], (512, 512))
save(3, spread, book)

# --- 4: brown leather with gold corners
im = Image.open(R / 'tools/art/template-4.webp').convert('RGBA')
a = np.asarray(im).copy(); a[..., 3] = np.where(a[..., 3] > 235, 255, a[..., 3]); im = Image.fromarray(a, 'RGBA')
book = single(im, 1604 - 548, 160, 1604)
spread = warp(im, [(54, 0), (1605, 768)], [(38, 0), (898, 452)], (768, 452))
spread = behind(spread)
w = book.width
book = warp(book, [(0, 186 - w * .2175), (w, 186 + w * .2175)], [(37, 2), (47, 6), (833, 350), (900, 380)], (512, 512))
save(4, spread, book)
