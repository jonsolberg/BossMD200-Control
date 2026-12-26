#!/usr/bin/env python3
"""Renders the pedal artwork shared by the app and the web editor, and the app icon.

    pip install numpy opencv-python-headless cairocffi fonttools brotli
    python3 tools/render_pedal.py path/to/roboto-condensed-latin-700-normal.woff2

Everything is measured in panel units: the pedal is 600 wide and 790 high.
MD-200 Control – Copyright (C) 2026 Jon Solberg – GPL v3 or later, see LICENSE.
"""
import ctypes, math, os, shutil, sys, tempfile
import cairocffi as cairo, cv2, numpy as np
from fontTools import ttLib, subset

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
WEB, RES = os.path.join(ROOT, 'web/img'), os.path.join(ROOT, 'app/src/main/res')
K = 2.4                       # pixels per unit in the finished images
INK = (0.075, 0.115, 0.145)
rng = np.random.default_rng(200)


# ---------------------------------------------------------------- helpers
def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)

def grid(units, ss=3):
    n = int(round(units * K)) * ss
    v = ((np.arange(n) + .5) / n - .5) * units
    x, y = np.meshgrid(v, v)
    return x.astype(np.float32), y.astype(np.float32), ss

def finish(rgb, a, ss):
    """premultiplied downsampling, back to straight 8-bit BGRA"""
    p = np.dstack([rgb * a[..., None], a]).astype(np.float32)
    h, w = a.shape
    p = cv2.resize(p, (w // ss, h // ss), interpolation=cv2.INTER_AREA)
    al = p[..., 3:]
    out = np.where(al > 1e-4, p[..., :3] / np.maximum(al, 1e-4), 0)
    return (np.clip(np.dstack([out[..., ::-1], al]), 0, 1) * 255 + .5).astype(np.uint8)

def over(rgb, a, src, sa):
    """paints src with coverage sa on (rgb, a), straight alpha"""
    na = sa + a * (1 - sa)
    src = np.asarray(src, np.float32)
    rgb = (src * sa[..., None] + rgb * (a * (1 - sa))[..., None]) / np.maximum(na, 1e-5)[..., None]
    return rgb, na

def edge(d, aa=.16):          # 1 inside a signed distance
    return np.clip(.5 - d / aa, 0, 1)

def soft(d, w):
    return 1 - smooth(-w, w, d)

def over8(dst, src, cx, cy):  # composite BGRA uint8 src centred on dst (BGR), pixels
    h, w = src.shape[:2]; x, y = int(round(cx - w / 2)), int(round(cy - h / 2))
    x0, y0, x1, y1 = max(x, 0), max(y, 0), min(x + w, dst.shape[1]), min(y + h, dst.shape[0])
    s = src[y0 - y:y1 - y, x0 - x:x1 - x].astype(np.float32); d = dst[y0:y1, x0:x1]
    a = s[..., 3:] / 255
    d[...] = (s[..., :3] * a + d * (1 - a) + .5).astype(np.uint8)


# ---------------------------------------------------------------- knobs
TEETH, FRAMES = 48, 5          # a strip of FRAMES pictures turns the skirt by one tooth

def knob(r, flange, phase=0):
    """The parts that don't turn: foot, light and shade; the skirt is turned by phase teeth. r = outer radius. The camera sits a little below the axis, so the cap is shifted up over the skirt."""
    x, y, ss = grid(r * 2.9)
    rgb, a = np.zeros(x.shape + (3,), np.float32), np.zeros_like(x)
    # shadow, falling down
    sh = soft(np.hypot(x, (y - r * .20) * .94) - r * .98, r * .30) * .55
    rgb, a = over(rgb, a, (0.02, 0.07, 0.11), sh)
    ang = np.arctan2(y, x)
    if flange:                # polished foot
        d = np.hypot(x, y) - r
        refl = .10 + .62 * np.exp(-((ang + 1.57) / .75) ** 2) + .55 * np.exp(-((ang - 1.05) / .10) ** 2) + .55 * np.exp(-((ang - 2.10) / .10) ** 2)
        rim = np.exp(-((np.hypot(x, y) - r * .955) / (r * .028)) ** 2)
        rgb, a = over(rgb, a, (np.array([.07, .075, .085]) + (rim * refl)[..., None] * np.array([1, .98, .96])), edge(d))
    sr = r * (.88 if flange else 1.)
    cy = -r * (.045 if flange else .03)
    # knurled skirt: rings from the foot up to the cap
    steps = 26
    cap_r, cap_y = sr * (.84 if flange else .86), cy - r * (.055 if flange else .10)
    for i in range(steps + 1):
        t = i / steps
        rr, yy = sr + (cap_r * 1.05 - sr) * t, cy + (cap_y - cy) * t
        dx, dy = x, y - yy
        an = np.arctan2(dy, dx); dist = np.hypot(dx, dy)
        teeth = .5 + .5 * np.cos(an * TEETH - phase * 2 * math.pi)
        side = np.clip(np.sin(an), 0, 1)                    # lower edge catches the light
        glint = np.exp(-((an - 1.12) / .16) ** 2) + np.exp(-((an - 2.02) / .16) ** 2)
        v = .035 + teeth * (.07 + .24 * side * (.35 + .65 * t)) + teeth * glint * .30 + .10 * np.exp(-((an + 1.57) / .6) ** 2) * (1 - t)
        rgb, a = over(rgb, a, np.repeat(v[..., None], 3, 2) * np.array([1, 1.0, 1.05]), edge(dist - rr))
    # turned steel cap
    dx, dy = x, y - cap_y
    dist, an = np.hypot(dx, dy), np.arctan2(dy, dx)
    rgb, a = over(rgb, a, (.03, .03, .035), edge(dist - cap_r * 1.035))
    wrap = lambda c, w: sum(np.exp(-((an - c + k * 2 * math.pi) / w) ** 2) for k in (-1, 0, 1))
    v = .335 + .50 * (wrap(-.05, .55) + wrap(math.pi - .05, .55)) + .17 * (wrap(.95, .22) + wrap(-2.2, .22)) + .06 * wrap(-1.0, .2) - .10 * wrap(-1.72, .16) - .08 * wrap(1.45, .2)
    v = v + .03 * (1 - dist / cap_r)
    bevel = np.exp(-((dist - cap_r * .972) / (cap_r * .018)) ** 2)
    v = v * (1 - .35 * bevel) + bevel * (.34 - .30 * np.sin(an))
    rgb, a = over(rgb, a, np.clip(v, 0, 1)[..., None] * np.array([1.02, .985, .97]), edge(dist - cap_r))
    return finish(np.clip(rgb, 0, 1).astype(np.float32), a.astype(np.float32), ss), cap_r / r, cap_y / r


def strip(r, flange):
    return np.hstack([knob(r, flange, f / FRAMES)[0] for f in range(FRAMES)])

def cap(r):
    """The turned face with its dot, pointing right, laid over the knob and rotated: brush marks as dark and light veils."""
    x, y, ss = grid(r * 2)
    d, t = np.hypot(x, y) / r, (np.arctan2(y, x) / (2 * math.pi)) % 1
    n = 1440; noise = np.zeros(n, np.float32)
    for sig, amt in ((2, .42), (9, .55), (34, .75)):
        q = cv2.GaussianBlur(np.tile(rng.normal(size=n), 3)[None].astype(np.float32), (0, 0), sig)[0][n:2 * n]; noise += q / q.std() * amt
    v = np.interp(t * n, np.arange(n + 1), np.append(noise, noise[0])) * .105 * smooth(0, .22, d) + np.interp(d * 230, np.arange(400), rng.normal(size=400)) * .02
    rgb, a = np.repeat((v > 0).astype(np.float32)[..., None], 3, 2), np.clip(np.abs(v) * np.where(v > 0, .85, 1.25), 0, .6) * edge((d - .965) * r)
    q = np.hypot(x - r * .76, y)
    rgb, a = over(rgb, a, (.05, .05, .055), edge(q - r * .165) * .62)
    rgb, a = over(rgb, a, (.97, .965, .95), edge(q - r * .135))
    return finish(rgb.astype(np.float32), a.astype(np.float32), ss)


# ---------------------------------------------------------------- footswitch
def foot(r):
    """Iridium Control's chrome switch, for the icon; the app and the web editor draw it themselves."""
    x, y, ss = grid(r * 2.9)
    rgb, a = np.zeros(x.shape + (3,), np.float32), np.zeros_like(x)
    d, t = np.hypot(x, y), (np.arctan2(y, x) / (2 * math.pi)) % 1
    grey = lambda *v: np.repeat(np.interp(t, np.linspace(0, 1, len(v)), np.array(v) / 255)[..., None], 3, 2)
    rgb, a = over(rgb, a, (0, 0, 0), soft(np.hypot(x - r * .04, y - r * .08) - r * .98, r * .04) * .5)
    rgb, a = over(rgb, a, grey(242, 143, 224, 110, 242), edge(d - r * .96))
    rgb, a = over(rgb, a, (.11, .114, .125), edge(d - r * .78))
    rgb, a = over(rgb, a, grey(194, 247, 128, 237, 194), edge(d - r * .70))
    cap = .992 - .32 * np.clip(np.hypot(x + r * .15, y + r * .15) / (r * .6), 0, 1)
    rgb, a = over(rgb, a, np.repeat(cap[..., None], 3, 2), edge(d - r * .52))
    return finish(np.clip(rgb, 0, 1).astype(np.float32), a.astype(np.float32), ss)


# ---------------------------------------------------------------- the print
def font_file(woff):
    """Subset for the names that change on screen: woff2 for the web, ttf for Android."""
    f = ttLib.TTFont(woff); s = subset.Subsetter(); s.populate(text='ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 .:/-%&()+'); s.subset(f)
    f.flavor = None; os.makedirs(RES + '/font', exist_ok=True); ttf = RES + '/font/panel.ttf'; f.save(ttf)
    f.flavor = 'woff2'; os.makedirs(WEB, exist_ok=True); f.save(WEB + '/panel.woff2')
    fc = ctypes.CDLL('libfontconfig.so.1'); fc.FcConfigAppFontAddFile(None, os.path.abspath(ttf).encode())
    return ttLib.TTFont(ttf)['name'].getDebugName(1)

MODES = [('CHORUS', 0, -72, 0), ('CE-1|CHORUS', 36, -59, 1), ('FLANGER', 56, -30, 1), ('PHASER', 61, 0, 1), ('VINTAGE|PHASER', 56, 29, 1), ('CLASSIC VIBE', 35, 57, 1),
         ('VIBRATO', 0, 74, 0), ('TREMOLO', -35, 57, -1), ('ROTARY', -56, 30, -1), ('AUTO|WAH', -61, 0, -1), ('SLICER', -56, -30, -1), ('OVERTONE', -35, -57, -1)]
DIAL = (120, 274)
LARGE = [(263, 122), (390, 122), (516, 122)]
SMALL = [(285, 272), (401, 272), (517, 272)]
FEET = [(107, 694), (494, 694)]
LEDS = [164 + 27 * i for i in range(5)], [427 + 27 * i for i in range(5)]
LED_Y, BTN = 406, [(97, 406), (360, 406)]

def print_layer(W, H, family):
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); c = cairo.Context(s); c.scale(W / 600, W / 600)
    c.set_source_rgb(*INK); c.select_font_face(family, cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
    def text(t, x, y, size, side=0):
        c.set_font_size(size); ls = t.split('|')
        for i, l in enumerate(ls):
            e = c.text_extents(l); xx = x - (e[0] + e[2] / 2 if side == 0 else 0 if side > 0 else e[0] + e[2])
            c.move_to(xx, y + size * .355 + (i - (len(ls) - 1) / 2) * size * 1.0); c.show_text(l)
    def dot(x, y, r): c.new_path(); c.arc(x, y, r, 0, 7); c.fill()
    for t, (x, _) in zip(('RATE', 'DEPTH', 'E. LEVEL'), LARGE): text(t, x, 47, 23)
    for x, y in LARGE[1:]: dot(x - 30, y + 58, 3.4); dot(x + 30, y + 58, 3.4)
    for x, y in SMALL: dot(x - 27, y + 47, 2.9); dot(x + 27, y + 47, 2.9)
    c.rectangle(250, 203, 110, 1.6); c.rectangle(442, 203, 110, 1.6); c.fill(); text('PARAM', 401, 203, 20)
    for t, x, y, side in MODES: text(t, DIAL[0] + x, DIAL[1] + y, 15, side)
    for i in range(12): a = math.radians(-90 + 30 * i); dot(DIAL[0] + 53 * math.cos(a), DIAL[1] + 53 * math.sin(a), 2.5)
    text('TAP DIVISION', 97, 377, 17); text('MEMORY', 360, 377, 17); text('(STORE: HOLD)', 360, 432, 12); text('(ON PEDAL)', 97, 432, 12)
    text('TRI', LEDS[0][4], 381, 15)
    for t, x in zip(('MAN', '1', '2', '3', '4'), LEDS[1]): text(t, x, 381, 16 if t == 'MAN' else 18)
    # note values
    c.set_line_width(1.5)
    for i, x in enumerate(LEDS[0][:4]):
        c.new_path(); c.save(); c.translate(x - (2.6 if i else 0), 387); c.rotate(-.35); c.scale(4.6, 3.2); c.arc(0, 0, 1, 0, 2 * math.pi); c.restore()
        c.stroke() if i < 2 else c.fill()
        if i: c.move_to(x + 1.7, 386); c.line_to(x + 1.7, 370); c.stroke()
        if i == 3: c.move_to(x + 1.7, 370); c.curve_to(x + 2.5, 375, x + 8, 376, x + 5.5, 382); c.stroke()
    for x0, x1 in ((LEDS[0][0] - 16, LEDS[0][3] + 12), (LEDS[0][3] + 15, LEDS[0][4] + 16)):
        c.move_to(x0, 412); c.line_to(x0, 419); c.line_to(x1, 419); c.line_to(x1, 412); c.stroke()
    text('MODULATION', 300, 462, 21)
    text('ON/OFF', 107, 588, 33); text('MEMORY/|TAP', 494, 573, 33)
    s.flush()
    return np.ndarray((H, W, 4), np.uint8, buffer=bytes(s.get_data()), strides=(H and s.get_stride(), 4, 1)).copy()


# ---------------------------------------------------------------- the enclosure
def rrect(x, y, cx, cy, w, h, r):
    qx, qy = np.abs(x - cx) - w / 2 + r, np.abs(y - cy) - h / 2 + r
    return np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r

def panel(family):
    W, H = int(600 * K), int(790 * K)
    x, y = np.meshgrid((np.arange(W, dtype=np.float32) + .5) / K, (np.arange(H, dtype=np.float32) + .5) / K)
    top, slope = np.array([.350, .625, .770], np.float32), np.array([.275, .535, .670], np.float32)
    t = smooth(484, 500, y)[..., None]
    light = (1.07 - .13 * y / 490 + .05 * (1 - np.abs(x - 330) / 330))[..., None] * (1 - t) + (.90 + .16 * smooth(495, 640, y) - .05 * smooth(680, 790, y))[..., None] * t
    img = (top * (1 - t) + slope * t) * light
    img *= (1 + .10 * np.exp(-((y - 484) / 5) ** 2) - .15 * np.exp(-((y - 499) / 7) ** 2))[..., None]       # the bend
    # metallic flakes, at two sizes
    for sig, amt in ((.7, .062), (1.15, .030)):
        n = cv2.GaussianBlur(rng.normal(size=(H, W)).astype(np.float32), (0, 0), sig); n /= n.std()
        img *= (1 + amt * np.clip(n, -2.2, 3.2))[..., None]
    # rounded edges of the casting
    e = -rrect(x, y, 300, 395, 600, 790, 16)
    img *= (1 + .42 * np.exp(-((e - 2.6) / 1.5) ** 2) * (smooth(40, 0, y) + .35) - .45 * np.exp(-(e / 1.8) ** 2) - .30 * smooth(9, 0, e) * smooth(760, 786, y))[..., None]
    def paint(mask, col): img[:] = img * (1 - mask[..., None]) + np.asarray(col, np.float32) * mask[..., None]
    # display window: recess, then smoked glass with a faint reflection
    d = rrect(x, y, 121, 122, 146, 88, 4)
    paint(np.exp(-(np.maximum(d, 0) / 1.6) ** 2) * .55 * (y < 122), (.05, .14, .2)); paint(np.exp(-(np.maximum(d, 0) / 1.3) ** 2) * .5 * (y >= 122), (.72, .88, .96))
    glass = .035 + .05 * smooth(130, 80, y + (x - 121) * .35)
    paint(edge(d, .5), np.dstack([glass * 1.25, glass * .92, glass * .95])); paint(np.exp(-((d + 2.6) / 1.2) ** 2) * .5, (0, 0, 0))
    # LED holes and button wells
    for cx in LEDS[0] + LEDS[1]:
        q = np.hypot(x - cx, y - LED_Y); paint(np.exp(-((q - 7.6) / 1.1) ** 2) * np.clip((y - LED_Y) / 8, 0, 1) * .6, (.75, .9, .97))
        paint(edge(q - 7.0, .5), (.055, .075, .09)); paint(np.exp(-((np.hypot(x - cx + 1.6, y - LED_Y + 1.8)) / 1.5) ** 2) * .28, (.6, .7, .75))
    # light bars, unlit
    for cx in (107, 494):
        d = rrect(x, y, cx, 618, 120, 14, 1.5); paint(np.exp(-(np.maximum(d, 0) / 1.2) ** 2) * .45, (.04, .1, .15))
        paint(edge(d, .5), np.dstack([.36 - .10 * (y - 611) / 14, np.full_like(y, .085), .14 + 0 * y]))
    img = np.clip(img, 0, 1)
    p = print_layer(W, H, family).astype(np.float32) / 255; pa = p[..., 3:] * .94       # premultiplied BGRA
    img = img[..., ::-1] * (1 - pa) + p[..., :3] * .94
    return (np.clip(img, 0, 1) * 255 + .5).astype(np.uint8)

def push(down):
    x, y, ss = grid(76)
    rgb, a = np.zeros(x.shape + (3,), np.float32), np.zeros_like(x)
    rgb, a = over(rgb, a, (.02, .07, .11), soft(rrect(x, y, 0, 3, 50, 29, 5), 4) * .5)
    rgb, a = over(rgb, a, (.03, .035, .04), edge(rrect(x, y, 0, 0, 50, 28, 4.5)))
    k = 1.2 if down else 0
    d = rrect(x, y, 0, k * .4, 44 - k, 22 - k, 3.2)
    v = (.15 if not down else .10) - .06 * smooth(-10, 10, y) + .22 * np.exp(-((d + 1.3) / .8) ** 2) * smooth(2, -10, y) + .03 * np.exp(-((x + 8) / 14) ** 2)
    rgb, a = over(rgb, a, v[..., None] * np.array([.95, 1, 1.06]), edge(d))
    return finish(np.clip(rgb, 0, 1).astype(np.float32), a.astype(np.float32), ss)

def glow(size, core, r, kind):
    """lit LED or light bar, with its spill on the paint"""
    w, h = size; W, H = int(w * K), int(h * K)
    x, y = np.meshgrid((np.arange(W, dtype=np.float32) + .5) / K - w / 2, (np.arange(H, dtype=np.float32) + .5) / K - h / 2)
    if kind == 'led': d = np.hypot(x, y) - r; mid = np.exp(-(np.hypot(x, y) / (r * .7)) ** 2) * .55
    else: d = rrect(x, y, 0, 0, 120, 14, 1.5); mid = (np.exp(-(x / 34) ** 2) * .30 + .10) * np.exp(-(y / 6) ** 2)
    a = np.maximum(edge(d, .6), np.exp(-(np.maximum(d, 0) / (r * .75)) ** 1.1) * .42)
    a *= np.clip(np.minimum(w / 2 - np.abs(x), h / 2 - np.abs(y)) / 4, 0, 1)
    rgb = np.asarray(core, np.float32) * (1 - mid[..., None]) + mid[..., None]
    return finish(rgb, a, 1)

def save(name, img, q=88):
    os.makedirs(WEB, exist_ok=True); os.makedirs(RES + '/drawable-nodpi', exist_ok=True)
    for f in (f'{WEB}/{name}.webp', f'{RES}/drawable-nodpi/{name}.webp'): cv2.imwrite(f, img, [cv2.IMWRITE_WEBP_QUALITY, q])


# ---------------------------------------------------------------- app icon: the pedal, simplified for small sizes
def icon(parts):
    N = 1296; u = N / 108                                       # 108 dp, 3x the largest density
    x, y = np.meshgrid((np.arange(N, dtype=np.float32) + .5) / u, (np.arange(N, dtype=np.float32) + .5) / u)
    w, h, cx, cy = 45, 55, 54, 54; x0, y0 = cx - w / 2, cy - h / 2
    d = rrect(x, y, cx, cy, w, h, 4.6)
    rgb, a = np.zeros((N, N, 3), np.float32), np.zeros((N, N), np.float32)
    rgb, a = over(rgb, a, (.16, .12, .04), soft(rrect(x, y, cx, cy + 2, w, h, 5), 3) * .38)
    v = 1.10 - .16 * (y - y0) / h; bend = y0 + h * .60
    base = np.where((y < bend)[..., None], np.array([.36, .655, .81]), np.array([.285, .575, .73])) * v[..., None]
    base = base * (1 - .16 * np.exp(-((y - bend - .5) / .5) ** 2) + .16 * np.exp(-((y - bend + .4) / .35) ** 2))[..., None]
    base = base * (1 + .30 * np.exp(-((d + .55) / .35) ** 2) * smooth(cy, y0, y) - .30 * np.exp(-((d) / .35) ** 2))[..., None]
    rgb, a = over(rgb, a, np.clip(base, 0, 1), edge(d, .12))
    def rr(px, py, pw, ph, r, col): nonlocal rgb, a; rgb, a = over(rgb, a, col, edge(rrect(x, y, px, py, pw, ph, r), .1))
    rr(x0 + 9.2, y0 + 8, 12.2, 8.4, .9, (.07, .03, .035))
    img = (np.dstack([rgb[..., ::-1], a]) * 255 + .5).astype(np.uint8)
    def put(src, px, py, size, turn=None):
        if turn is not None: src = cv2.warpAffine(src, cv2.getRotationMatrix2D((src.shape[1] / 2 - .5, src.shape[0] / 2 - .5), -turn, 1), src.shape[1::-1], flags=cv2.INTER_CUBIC)
        s = cv2.resize(src, (int(size * u),) * 2, interpolation=cv2.INTER_AREA).astype(np.float32); hh = s.shape[0]
        X, Y = int(px * u - hh / 2), int(py * u - hh / 2); q = img[Y:Y + hh, X:X + hh].astype(np.float32); sa = s[..., 3:] / 255
        q[..., :3] = s[..., :3] * sa + q[..., :3] * (1 - sa); img[Y:Y + hh, X:X + hh] = q
    big, foot_up, face = parts
    for px, py, r, ang in ((22.6, 8, 4.4, -120), (36.6, 8, 4.4, -60), (10, 22.6, 6.2, -90), (25.2, 23, 3.7, -140), (36.8, 23, 3.7, -40)):
        px += 0 if py > 9 else 1
        put(big, x0 + px, y0 + py, r * 2.9); put(face, x0 + px, y0 + py - r * .1, r * 2 * .739, ang)
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, N, N); c = cairo.Context(s); c.scale(u, u); c.set_source_rgb(1, .20, .13); c.set_line_width(.95); c.set_line_cap(cairo.LINE_CAP_ROUND)
    SEG = {'2': 'abged', '0': 'abcdef'}
    for i, ch in enumerate('200'):
        ox, oy, sw, sh = x0 + 4.6 + i * 3.5, y0 + 5.6, 2.1, 4.8; P = dict(a=(0, 0, 1, 0), b=(1, 0, 1, .5), c=(1, .5, 1, 1), d=(0, 1, 1, 1), e=(0, .5, 0, 1), f=(0, 0, 0, .5), g=(0, .5, 1, .5))
        for g in SEG[ch]: p = P[g]; c.move_to(ox + p[0] * sw, oy + p[1] * sh); c.line_to(ox + p[2] * sw, oy + p[3] * sh); c.stroke()
    c.set_source_rgb(1, .13, .30)
    for px in (9.6, w - 9.6): c.rectangle(x0 + px - 5.2, y0 + 37.2, 10.4, 1.9); c.fill()
    s.flush(); o = np.ndarray((N, N, 4), np.uint8, buffer=bytes(s.get_data())).astype(np.float32); oa = o[..., 3:] / 255
    img[..., :3] = (o[..., :3] + img[..., :3] * (1 - oa)).astype(np.uint8)
    for px in (9.6, w - 9.6): put(foot_up, x0 + px, y0 + 46.4, 4.8 * 2.9)
    os.makedirs(RES + '/mipmap-xxxhdpi', exist_ok=True)
    p = img.astype(np.float32); p[..., :3] *= p[..., 3:] / 255; p = cv2.resize(p, (432, 432), interpolation=cv2.INTER_AREA); al = np.maximum(p[..., 3:], 1e-3); p[..., :3] = p[..., :3] / al * 255
    fg = np.clip(p + .5, 0, 255).astype(np.uint8); cv2.imwrite(RES + '/mipmap-xxxhdpi/ic_launcher_foreground.webp', fg, [cv2.IMWRITE_WEBP_QUALITY, 95])
    # web icon: the same on the same cream ground, cut like a launcher icon
    M = 256; yy, xx = np.mgrid[0:M, 0:M].astype(np.float32) / M * 72 + 18
    t = np.hypot(xx - 40, yy - 28) / 100
    bg = np.dstack([np.interp(t, (0, .6, 1), [c[i] for c in ((0xDA, 0xEC, 0xF4), (0xB2, 0xCF, 0xDC), (0x83, 0xA9, 0xB9))]) for i in range(3)])
    crop = cv2.resize(fg[72:360, 72:360], (M, M), interpolation=cv2.INTER_AREA).astype(np.float32); ca = crop[..., 3:] / 255
    out = crop[..., :3] * ca + bg * (1 - ca); m = edge(rrect(xx, yy, 54, 54, 72, 72, 16), .3) * 255
    cv2.imwrite(WEB + '/icon.png', np.dstack([out, m]).astype(np.uint8))


if __name__ == '__main__':
    fam = font_file(sys.argv[1])
    big, cr, cy = knob(49, True); small, sr, sy = knob(39, False); mode, mr, my = knob(47, True)
    print('cap centre / radius:', [round(v, 3) for v in (cy, cr, sy, sr, my, mr)])
    save('pedal_panel', panel(fam), 78)
    for n, i in (('pedal_knob', strip(49, True)), ('pedal_knob_small', strip(39, False)), ('pedal_cap', cap(49 * .739)), 
                 ('pedal_button', push(False)), ('pedal_button_down', push(True)), ('pedal_led_red', glow((34, 34), (1, .10, .28), 5.6, 'led')),
                 ('pedal_led_green', glow((34, 34), (.10, .95, .50), 5.6, 'led')), ('pedal_bar_lit', glow((160, 54), (1, .09, .29), 9, 'bar'))): save(n, i)
    icon((big, foot(44), cap(49 * .739)))
