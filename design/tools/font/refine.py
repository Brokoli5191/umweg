"""Umweg Hand 1.100: font/source/hand_v0.100.ttf (the font build.py made from the two scans) and
font/source/glyphs3.json (extract3.py, from the owner's photo) -> font/hand_regular.ttf.

    python3 refine.py [--out PATH] [--photo-digits]

Needs numpy, opencv-python, fontTools and skia-pathops. The same inputs give the same font.

1. Sizes. The scans were scaled row by row, so letters of one kind came out between 250 and 430
   units tall. Every letter is scaled (uniformly, around its foot) to one height per kind:
   x-height 335, ascender 530, cap height 700, descender -300, t 500; letters that floated above
   the baseline or sank below it are put on it. The stroke is brought to the font's median weight
   (2 x area / perimeter) by moving the outline along its normals, as FreeType's emboldening
   does, before the final fit, so the heights stay exact. Every dot gets one size. T's bar is
   shortened (0.100's T was 1071 units wide).
2. From the photo: ... (c) deg x << >> S $ < > [ ] | (the drawn < and > are turned so their arms
   lie symmetric, then given one width) and the marks macron, breve, caron, double acute, tilde,
   comma, ogonek and bar. Hyphen, dashes, = and _ are the drawn bar stroke (0.100's hyphen was
   twice as heavy as the letters); the backslash is the mirrored slash.
3. Accented letters: one rule for every mark. Marks above sit GAP above the letter, centred on
   the ink of its top quarter (so on the stem of L, h, d, between the arms of U, Y); i and j take
   them dotless. Capitals take the marks at 3/4 size (as the 0.100 accents did); dots keep their
   size. Comma below and cedilla hang from the bottom quarter, the ogonek from the right foot,
   the caron of d l t L is a comma beside the stem. A composed letter keeps the advance width of
   its base letter; marks may overhang. The Latin-1 letters are recomposed by the same rule;
   OE oe are O and E (o and e) written together, IJ ij are I and J (i and j).
4. Digits: 0.100's (scan 2) at the digit height, the widest narrowed. They are spaced like the
   letters (proportional), so "11" and "1887" set like words. The tabular forms (one advance
   width, each digit centred in it) are alternates uni0030.tnum ... uni0039.tnum, which the
   OpenType feature tnum swaps in (GSUB, scripts DFLT and latn). --photo-digits takes the
   photo's digits instead.
5. Clean-up before spacing: overlaps merged, specks dropped, sliver gaps filled. Metrics:
   ascent and descent cover every glyph, no line gap; OFL license records in the name table.
6. Kerning (GPOS kern, scripts DFLT and latn), measured on the outlines, for letter pairs and the
   punctuation next to letters (KERN_PUNCT: period, comma, colon, semicolon, the quotes, hyphen,
   dashes, parentheses, ? and !). Digits are not kerned, so both kinds of figures keep their
   widths. A pair's gap is the distance from the first glyph's right edge to the second's left
   edge, row by row where both have ink, no row counted more than 40 units wider than the
   narrowest, averaged with the x-height band weighted 1, the band up to the cap height 0.5, the
   rest 0.25. A letter's edge reaches 36 units up and down (a thin bar counts as a stroke); a
   punctuation mark counts as a block, flat at its extremes, over its rows and 120 units around
   them. The normal gap is the median of nn no oo HH HO (99). A gap more than 50 units wider than
   normal is closed, from 100 units on fully to the normal gap, linearly between; one more than 40
   units narrower is opened. Values are multiples of 5, rounded towards less kerning, between -150
   and +60; below 15 they are dropped. Class kerning: an accented letter follows its base letter
   (accented i and j the dotless letter they are drawn on); a letter without a decomposition (AE, D
   with bar, L with stroke, ...) joins its base letter on a side only where its outline there is
   the base letter's. The ink of a pair never comes closer than 50 units: a class value stops
   there, and a pair where a mark or a bar comes closer gets its own value (a glyph pair, which
   wins over the class pair), up to +60 where marks overhang into each other even without kerning.
   The written font is read back and every kerned pair checked against its outlines.
"""
import json, math, sys
from pathlib import Path
import cv2
import numpy as np
from fontTools.ttLib import TTFont
from fontTools.fontBuilder import FontBuilder
from fontTools.ttLib.tables._g_l_y_f import Glyph, GlyphCoordinates
from fontTools.ttLib.tables import ttProgram
from fontTools.ttLib.removeOverlaps import removeOverlaps
from fontTools.misc.timeTools import timestampFromString
from fontTools.otlLib.maxContextCalc import maxCtxFont
from fontTools.pens.ttGlyphPen import TTGlyphPen
import pathops

HERE = Path(__file__).resolve().parent
FONT_DIR = HERE.parent.parent / 'font'
SOURCE = FONT_DIR / 'source' / 'hand_v0.100.ttf'
PHOTO_GLYPHS = FONT_DIR / 'source' / 'glyphs3.json'
OUT = FONT_DIR / 'hand_regular.ttf'
VERSION = '1.100'
RELEASED = 'Sun Dec  6 00:00:00 2026'   # head created/modified: fixed, so a rebuild is byte-identical

UPM = 1000
CAP = 700          # cap height (as in build.py)
XH = 335           # x-height: median of a c e m n o r s u v w x z in 0.100 (251..433)
ASC = 530          # ascender: median of b d h k l in 0.100 (481..625)
DESC = -300        # descender of g j p q y
T_TOP = 500        # t: its crossbar lands just under the x-height
DIGIT_H = 690      # as in extract2.py
DIGIT_MAX_W = 470  # wider digits are narrowed to this, so the tabular advance stays near a capital's width
DOT = 100          # diameter of every dot (period, i, j, colon, dieresis, ...)
GAP = {'lc': 55, 'uc': 40}   # mark above the letter (from the 0.100 accents)
GAP_BELOW = 45     # comma below
MARK_UC = 0.75     # capitals take the marks at this size (0.100: 150 vs 200 units)


# ------------------------------------------------------------------ outlines
# A glyph is a list of contours (points Nx2, on-curve flags N), TrueType quadratic splines,
# outer contours clockwise, holes counter-clockwise.

def signed_area(p):
    return 0.5 * float(np.sum(p[:, 0] * np.roll(p[:, 1], -1) - np.roll(p[:, 0], -1) * p[:, 1]))


def flatten(p, on, steps=8):
    """Polyline through a TrueType contour."""
    seq = []
    n = len(p)
    for i in range(n):
        seq.append((p[i], bool(on[i])))
        if not on[i] and not on[(i + 1) % n]:
            seq.append(((p[i] + p[(i + 1) % n]) / 2, True))
    k = next((i for i, (_, o) in enumerate(seq) if o), None)
    if k is None:
        return p.copy()
    seq = seq[k:] + seq[:k]
    out, m, i = [], len(seq), 0
    ts = np.linspace(0, 1, steps, endpoint=False)[:, None]
    while i < m:
        a = seq[i][0]
        b, ob = seq[(i + 1) % m]
        if ob:
            out.append(a[None]); i += 1
        else:
            c = seq[(i + 2) % m][0]
            out.append((1 - ts) ** 2 * a + 2 * (1 - ts) * ts * b + ts ** 2 * c); i += 2
    return np.concatenate(out)


def polys(cs):
    return [flatten(p, on) for p, on in cs]


def bbox(cs):
    a = np.concatenate(polys(cs))
    return a[:, 0].min(), a[:, 1].min(), a[:, 0].max(), a[:, 1].max()


def weight(cs):
    """Stroke width: 2 x area / perimeter."""
    ps = polys(cs)
    area = abs(sum(signed_area(q) for q in ps))
    per = sum(float(np.sum(np.hypot(*(np.roll(q, -1, 0) - q).T))) for q in ps)
    return 2 * area / max(per, 1e-9)


def orient(p, on, hole):
    if (signed_area(p) > 0) != hole:
        return p[::-1].copy(), on[::-1].copy()
    return p, on


def from_polygons(items):
    """Traced polygons (extract*.py JSON) -> contours; corners sharper than 55 deg stay on-curve."""
    out = []
    for c in items:
        p = np.array(c['pts'], float)
        n = len(p)
        on = np.zeros(n, bool)
        for i in range(n):
            v1, v2 = p[i] - p[i - 1], p[(i + 1) % n] - p[i]
            l1, l2 = np.linalg.norm(v1), np.linalg.norm(v2)
            turn = 0 if l1 == 0 or l2 == 0 else math.degrees(math.acos(np.clip(np.dot(v1, v2) / (l1 * l2), -1, 1)))
            on[i] = turn > 55
        out.append(orient(p, on, c['hole']))
    return out


def tf(cs, a=1.0, b=0.0, c=0.0, d=1.0, dx=0.0, dy=0.0):
    """x' = a x + b y + dx, y' = c x + d y + dy."""
    out = []
    for p, on in cs:
        q = np.stack([a * p[:, 0] + b * p[:, 1] + dx, c * p[:, 0] + d * p[:, 1] + dy], 1)
        if a * d - b * c < 0:
            q, on = q[::-1], on[::-1]
        out.append((q, on.copy()))
    return out


def move(cs, dx=0.0, dy=0.0):
    return tf(cs, dx=dx, dy=dy)


def scale(cs, k, ox=0.0, oy=0.0, ky=None):
    ky = k if ky is None else ky
    return tf(cs, a=k, d=ky, dx=ox - k * ox, dy=oy - ky * oy)


def rotate(cs, deg, ox=0.0, oy=0.0):
    r = math.radians(deg)
    ca, sa = math.cos(r), math.sin(r)
    return tf(cs, a=ca, b=-sa, c=sa, d=ca, dx=ox - ca * ox + sa * oy, dy=oy - sa * ox - ca * oy)


def embolden(cs, s, sy=None):
    """Move every outline point by s units along the outline's normal (outwards for s > 0).

    FreeType's FT_Outline_EmboldenXY for TrueType orientation: the shift follows the bisector of
    the two neighbouring edges and is limited where an edge is shorter than the shift. With sy,
    s acts horizontally only and sy vertically."""
    sx, sy = s, (s if sy is None else sy)
    if abs(sx) < 1e-6 and abs(sy) < 1e-6:
        return [(p.copy(), on.copy()) for p, on in cs]
    out = []
    for p, on in cs:
        keep = np.hypot(*(p - np.roll(p, 1, 0)).T) > 1e-6
        p, on = p[keep], on[keep]
        if len(p) < 3:
            continue
        vin = p - np.roll(p, 1, 0)
        vout = np.roll(p, -1, 0) - p
        uin = vin / np.hypot(*vin.T)[:, None]
        uout = vout / np.hypot(*vout.T)[:, None]
        l = np.minimum(np.hypot(*vin.T), np.hypot(*vout.T))
        d = np.sum(uin * uout, 1)
        shift = np.stack([-(uin[:, 1] + uout[:, 1]), uin[:, 0] + uout[:, 0]], 1)
        q = uin[:, 0] * uout[:, 1] - uin[:, 1] * uout[:, 0]
        dd = np.where(d + 1 == 0, 1, d + 1)
        qq = np.where(q == 0, 1, q)
        moved = np.empty_like(p)
        for axis, st in ((0, sx), (1, sy)):
            f = np.where(st * q <= l * dd, st / dd, l / qq)
            moved[:, axis] = p[:, axis] + np.where(d > -0.9375, shift[:, axis] * f, 0)
        out.append((moved, on))
    return out


def set_weight(cs, target, passes=3):
    """Bring the stroke width to target units."""
    w0 = weight(cs)
    s = (target - w0) / 2
    for _ in range(passes):
        w = weight(embolden(cs, s))
        s += (target - w) / 2
    return embolden(cs, s)


def raster(cs, res=4.0):
    """Coverage image of a glyph at res units per pixel: (image, x0, y_top)."""
    x0, y0, x1, y1 = bbox(cs)
    x0, y0, x1, y1 = x0 - 8, y0 - 8, x1 + 8, y1 + 8
    w, h = int((x1 - x0) / res) + 2, int((y1 - y0) / res) + 2
    img = np.zeros((h, w), np.uint8)
    for q in polys(cs):
        pts = np.round(np.stack([(q[:, 0] - x0) / res, (y1 - q[:, 1]) / res], 1) * 16).astype(np.int32)
        m = np.zeros_like(img)
        cv2.fillPoly(m, [pts], 1, lineType=cv2.LINE_8, shift=4)
        img ^= m
    return img, x0, y1


def ink_span(cs, ylo, yhi, res=4.0):
    """x extent of the ink between heights ylo and yhi."""
    img, x0, ytop = raster(cs, res)
    r0, r1 = int((ytop - yhi) / res), int((ytop - ylo) / res) + 1
    cols = np.nonzero(img[max(r0, 0):max(r1, 1)].any(0))[0]
    if len(cols) == 0:
        return None
    return x0 + cols[0] * res, x0 + (cols[-1] + 1) * res


def split_dots(cs, max_size=200):
    """(contours that are dots, the rest). A dot: a small, roundish outer contour."""
    dots, rest = [], []
    for p, on in cs:
        x0, y0, x1, y1 = bbox([(p, on)])
        w, h = x1 - x0, y1 - y0
        is_hole = signed_area(p) > 0
        (dots if not is_hole and max(w, h) < max_size and max(w, h) / max(min(w, h), 1) < 1.8 else rest).append((p, on))
    return dots, rest


def dot_sized(dot, size=DOT):
    """A dot scaled around its centre to the common dot size."""
    x0, y0, x1, y1 = bbox(dot)
    k = size / max(x1 - x0, y1 - y0)
    return scale(dot, k, (x0 + x1) / 2, (y0 + y1) / 2)


def place(cs, x=None, y=None, anchor=('c', 'b')):
    """Move so that the bbox point named by anchor ('l'/'c'/'r', 'b'/'m'/'t') lands on (x, y)."""
    x0, y0, x1, y1 = bbox(cs)
    ax = {'l': x0, 'c': (x0 + x1) / 2, 'r': x1}[anchor[0]]
    ay = {'b': y0, 'm': (y0 + y1) / 2, 't': y1}[anchor[1]]
    return move(cs, 0 if x is None else x - ax, 0 if y is None else y - ay)


def stretch_x(cs, length, keep=None):
    """Make a mostly horizontal shape `length` wide, keeping its two ends (keep units each) as drawn."""
    x0, y0, x1, y1 = bbox(cs)
    keep = (y1 - y0) if keep is None else keep
    a, b = x0 + keep, x1 - keep
    if b <= a:
        return cs
    new_mid = length - 2 * keep
    k = new_mid / (b - a)
    out = []
    for p, on in cs:
        x = p[:, 0]
        nx = np.where(x < a, x, np.where(x > b, x - (b - a) + new_mid, a + (x - a) * k))
        out.append((np.stack([nx, p[:, 1]], 1), on.copy()))
    return out


def squeeze_x(cs, keep, width, cap=40):
    """Make a glyph `width` wide by compressing it horizontally, except in the zone keep = (xa, xb)
    and in the end caps (cap units at each side), which stay as drawn. Shortens a bar, keeps the stem."""
    x0, y0, x1, y1 = bbox(cs)
    a0, a1, b0, b1 = x0 + cap, keep[0], keep[1], x1 - cap
    room = max(a1 - a0, 0) + max(b1 - b0, 0)
    excess = (x1 - x0) - width
    if excess <= 0 or room <= excess:
        return cs
    k = (room - excess) / room
    xs = [x0 - 1, a0, a1, b0, b1, x1 + 1]
    ys = [x0 - 1, a0]
    ys.append(ys[-1] + (a1 - a0) * k)
    ys.append(ys[-1] + (b0 - a1))
    ys.append(ys[-1] + (b1 - b0) * k)
    ys.append(ys[-1] + (x1 + 1 - b1))
    return [(np.stack([np.interp(p[:, 0], xs, ys), p[:, 1]], 1), on.copy()) for p, on in cs]


def narrowed(cs, width):
    """At most `width` wide: scaled horizontally, the vertical strokes brought back to their weight."""
    x0, y0, x1, y1 = bbox(cs)
    if x1 - x0 <= width:
        return cs
    k = width / (x1 - x0)
    return embolden(scale(cs, k, (x0 + x1) / 2, 0, ky=1.0), (1 - k) * STROKE / 2, 0)


def stem_zone(cs, lo, hi, res=4.0):
    """x extent of the most solid vertical stroke between heights lo and hi."""
    img, gx0, ytop = raster(cs, res)
    r0, r1 = int((ytop - hi) / res), int((ytop - lo) / res)
    fill = img[r0:r1].mean(0)
    cols = np.nonzero(fill > 0.6)[0]
    runs = np.split(cols, np.nonzero(np.diff(cols) > 1)[0] + 1)
    run = max(runs, key=lambda r: fill[r].sum())
    return gx0 + run[0] * res, gx0 + (run[-1] + 1) * res


# ------------------------------------------------------------------ sources

def load_font(path):
    font = TTFont(path)
    glyf, cmap = font['glyf'], font.getBestCmap()
    by_name = {}
    for name in font.getGlyphOrder():
        g = glyf[name]
        if g.numberOfContours <= 0:
            continue
        coords, ends, flags = g.getCoordinates(glyf)
        a = np.array(coords, float)
        s, cs = 0, []
        for e in ends:
            cs.append((a[s:e + 1].copy(), np.array([f & 1 for f in flags[s:e + 1]], bool)))
            s = e + 1
        by_name[name] = cs
    chars = {}
    for u, name in sorted(cmap.items()):
        if name in by_name:
            chars.setdefault(chr(u), by_name[name])
    return chars, by_name


OLD, OLD_NAMES = load_font(SOURCE)
PHOTO = {k: from_polygons(v['contours']) for k, v in json.loads(PHOTO_GLYPHS.read_text()).items()}


def old(ch):
    return [(p.copy(), on.copy()) for p, on in OLD[ch]]


STROKE = float(np.median([weight(OLD[c]) for c in 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghklmnopqrstuvwxyz']))


# ------------------------------------------------------------------ 1. sizes

def sized(cs, target, bottom=None, top=None, desc=None, weight_to=None):
    """Scale uniformly around the foot so the glyph spans bottom..top -> 0..target, at STROKE weight.

    bottom/top: the glyph's own baseline and top (default: its bounding box). desc: then bring
    the part below the baseline to this depth, by scaling it vertically (it acts on stems and
    tails). The weight is set before the final scaling, so the extremes stay exact."""
    weight_to = STROKE if weight_to is None else weight_to
    x0, y0, x1, y1 = bbox(cs)
    bottom = y0 if bottom is None else bottom
    top = y1 if top is None else top
    k = target / (top - bottom)
    cs = set_weight(cs, weight_to / k)
    nx0, ny0, nx1, ny1 = bbox(cs)
    bottom += ny0 - y0 if bottom == y0 or bottom < y0 + 1 else -(ny1 - y1)
    top += ny1 - y1
    k = target / (top - bottom)
    cs = scale(move(cs, dy=-bottom), k, (nx0 + nx1) / 2, 0)
    if desc is not None:
        lo = bbox(cs)[1]
        if lo < -1:
            s = desc / lo
            cs = [(np.stack([p[:, 0], np.where(p[:, 1] < 0, p[:, 1] * s, p[:, 1])], 1), on) for p, on in cs]
    return cs


# (bottom, top) of the letter body in 0.100 where it is not the bounding box
BODY = {
    'g': (-40, None),     # the bowl hangs 40 units below the baseline
    'q': (-130, None),    # the whole q sank 130 units (its bowl is below the baseline)
    'Q': (-80, None),     # Q sank 80 units
}
# kind -> (target height, baseline is the glyph's bottom?, descender depth)
KINDS = {
    'cap': (CAP, True, None), 'xh': (XH, True, None), 'asc': (ASC, True, None),
    'desc': (XH, False, DESC), 't': (T_TOP, True, None), 'f': (ASC, False, None),
    'ß': (ASC, False, None), 'þ': (ASC, False, DESC),
}
SIZE = {}
for c in 'ABCDEFGHIJKLMNOPQRSTUVWXYZÆÞẞĐ':
    SIZE[c] = 'cap'
for c in 'acemnorsuvwxzæ':
    SIZE[c] = 'xh'
for c in 'bdhklð':
    SIZE[c] = 'asc'
for c in 'gpqy':
    SIZE[c] = 'desc'
SIZE.update({'t': 't', 'f': 'f', 'ß': 'ß', 'þ': 'þ'})


def normalized(ch, cs=None):
    """A letter of 0.100 at the common size and stroke weight."""
    cs = old(ch) if cs is None else cs
    target, own_bottom, desc = KINDS[SIZE[ch]]
    bottom, top = BODY.get(ch, (None, None))
    if bottom is None and not own_bottom:
        bottom = 0.0
    return sized(cs, target, bottom, top, desc)


def dotless_i():
    """The stem of i (0.100's i floated 83 units above the baseline)."""
    dots, stem = split_dots(old('i'))
    return sized(stem, XH)


def dotless_j():
    dots, stem = split_dots(old('j'))
    return sized(stem, XH, 0.0, None, DESC)


def lowercase_dotted(stem, dot):
    """i, j: the dot centred over the top of the stem, its top at the ascender."""
    sx = ink_span(stem, XH - 60, XH + 1)
    return stem + place(dot, (sx[0] + sx[1]) / 2, ASC, ('c', 't'))


# ------------------------------------------------------------------ writing

def tt_glyph(cs):
    coords, flags, ends = [], [], []
    for p, on in cs:
        for (x, y), o in zip(p, on):
            coords.append((int(round(x)), int(round(y))))
            flags.append(1 if o else 0)
        ends.append(len(coords) - 1)
    g = Glyph()
    g.numberOfContours = len(ends)
    g.coordinates = GlyphCoordinates(coords)
    g.flags = bytearray(flags)
    g.endPtsOfContours = ends
    g.program = ttProgram.Program()
    g.program.fromBytecode(b"")
    return g


def empty_glyph():
    g = Glyph()
    g.numberOfContours = 0
    return g


def side(ch):
    """Side bearings of build.py."""
    if ch.isalpha() and ch.islower():
        return 34
    if ch.isalpha():
        return 44
    return 40


def write_font(glyphs, cmap, path, names=None, features=None):
    """glyphs: name -> (contours, advance or None, lsb or None); None = from the bbox and side().
    features: OpenType feature code (feaLib syntax) for GSUB and GPOS."""
    order = ['.notdef', 'space'] + sorted(n for n in glyphs if n not in ('.notdef', 'space'))
    glyf, hmtx = {}, {}
    nd = [(np.array([[60, 0], [60, 700], [440, 700], [440, 0]], float), np.ones(4, bool)),
          (np.array([[110, 50], [390, 50], [390, 650], [110, 650]], float), np.ones(4, bool))]
    glyf['.notdef'] = tt_glyph(nd)
    hmtx['.notdef'] = (500, 60)
    glyf['space'] = empty_glyph()
    hmtx['space'] = (270, 0)
    ymax, ymin = 0, 0
    for name in order[2:]:
        cs, adv, lsb = glyphs[name]
        if not cs:
            glyf[name] = empty_glyph()
            hmtx[name] = (int(adv or 0), 0)
            continue
        x0, y0, x1, y1 = bbox(cs)
        glyf[name] = tt_glyph(cs)
        hmtx[name] = (int(round(adv)), 0)
        ymax, ymin = max(ymax, y1), min(ymin, y0)
    fb = FontBuilder(UPM, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyf)
    for name in order:
        g = fb.font['glyf'][name]
        g.recalcBounds(fb.font['glyf'])
        hmtx[name] = (hmtx[name][0], getattr(g, 'xMin', 0) if g.numberOfContours else 0)
    fb.setupHorizontalMetrics(hmtx)
    asc, desc = int(math.ceil(ymax + 10)), int(math.floor(ymin - 10))
    fb.setupHorizontalHeader(ascent=asc, descent=desc, lineGap=0)
    nm = {'familyName': 'Umweg Hand', 'styleName': 'Regular',
          'uniqueFontIdentifier': f'UmwegHand-Regular-{VERSION}', 'fullName': 'Umweg Hand Regular',
          'psName': 'UmwegHand-Regular', 'version': f'Version {VERSION}', 'designer': 'Brokoli5191',
          'copyright': '(c) 2026 Brokoli5191',
          'licenseDescription': 'This Font Software is licensed under the SIL Open Font License, Version 1.1. '
                                'This license is available with a FAQ at: https://openfontlicense.org',
          'licenseInfoURL': 'https://openfontlicense.org'}
    nm.update(names or {})
    fb.setupNameTable(nm)
    # underline and strikeout one stroke thick (0.100 had 0, which Skia takes as a valid thickness)
    fb.setupOS2(sTypoAscender=asc, sTypoDescender=desc, sTypoLineGap=0, usWinAscent=asc, usWinDescent=-desc,
                sxHeight=XH, sCapHeight=CAP, usWeightClass=400, fsType=0, achVendID='UMWG',
                yStrikeoutSize=round(STROKE), yStrikeoutPosition=190, fsSelection=0x40 | 0x80, version=4)
    fb.font['OS/2'].recalcCodePageRanges(fb.font)
    fb.setupPost(underlinePosition=-110, underlineThickness=round(STROKE))
    if features:
        fb.addOpenTypeFeatures(features)
        fb.font['OS/2'].usMaxContext = maxCtxFont(fb.font)
    removeOverlaps(fb.font)
    despeck(fb.font)
    fb.font['head'].fontRevision = float(VERSION)
    fb.font['head'].created = fb.font['head'].modified = timestampFromString(RELEASED)
    fb.save(str(path))
    return asc, desc


SPECK = 600       # contours below this many units^2 are dropped: scan specks, slivers cut off by thinning
                  # (a dot or a comma is over 7000)
HOLE = 4000       # a hole below this that is also narrower than half a stroke on average is a
                  # gap between two passes of the pen (p's stem) and is filled; the smallest
                  # counter, e's eye, is 14000; the knots of the 9 (about 25 units wide) stay


def kept(p, on):
    """A contour worth keeping: not a speck, not a sliver gap (outer contours have negative area)."""
    q = flatten(p, on)
    a = signed_area(q)
    if a < 0:
        return -a >= SPECK
    per = float(np.sum(np.hypot(*(np.roll(q, -1, 0) - q).T)))
    return a >= HOLE or 2 * a / per >= STROKE / 2


def despeck(font):
    """Drop specks and pinholes from every glyph (after overlap removal); keep lsb = xMin."""
    glyf, hmtx = font['glyf'], font['hmtx']
    for name in font.getGlyphOrder():
        g = glyf[name]
        if g.numberOfContours <= 0:
            continue
        coords, ends, flags = g.getCoordinates(glyf)
        a, s, keep = np.array(coords, float), 0, []
        for e in ends:
            p, on = a[s:e + 1], np.array([f & 1 for f in flags[s:e + 1]], bool)
            if kept(p, on):
                keep.append((p, on))
            s = e + 1
        if len(keep) < len(ends):
            glyf[name] = tt_glyph(keep)
            glyf[name].recalcBounds(glyf)
        hmtx[name] = (hmtx[name][0], glyf[name].xMin)


def clean(cs):
    """Overlapping contours merged (the simplify call of fontTools' removeOverlaps), then specks
    dropped and pinholes filled. Runs before spacing, so a dropped speck cannot shift a glyph."""
    if not cs:
        return cs
    path = pathops.Path()
    tt_glyph(cs).draw(path.getPen(), None)
    path = pathops.simplify(path, clockwise=path.clockwise)
    pen = TTGlyphPen(None)
    path.draw(pen)
    g = pen.glyph()
    if g.numberOfContours <= 0:
        return []
    a, s, out = np.array(g.coordinates, float), 0, []
    for e in g.endPtsOfContours:
        p, on = a[s:e + 1], np.array([f & 1 for f in g.flags[s:e + 1]], bool)
        if kept(p, on):
            out.append((p, on))
        s = e + 1
    return out


# ------------------------------------------------------------------ 2. marks

MARK_STROKE = 0.9 * STROKE    # marks are short strokes; 2A/P reads them about 10 % light


def centred(cs):
    """Centred on x = 0, bottom on y = 0."""
    x0, y0, x1, y1 = bbox(cs)
    return move(cs, -(x0 + x1) / 2, -y0)


def mark_sized(cs, w=None, h=None, weight_to=MARK_STROKE):
    """A mark scaled to width w or height h, at the marks' stroke weight, centred, bottom 0."""
    x0, y0, x1, y1 = bbox(cs)
    k = w / (x1 - x0) if w else h / (y1 - y0)
    return centred(set_weight(scale(set_weight(cs, weight_to / k), k), weight_to))


def cut_below(cs, y_cut):
    """The part of a glyph below y_cut (a polygon clip; used to take the cedilla off the drawn c)."""
    out = []
    for q in polys(cs):
        res = []
        n = len(q)
        for i in range(n):
            a, b = q[i], q[(i + 1) % n]
            ina, inb = a[1] < y_cut, b[1] < y_cut
            if ina:
                res.append(a)
            if ina != inb:
                t = (y_cut - a[1]) / (b[1] - a[1])
                res.append(a + t * (b - a))
        if len(res) >= 3:
            res = np.array(res)
            # thin the dense polyline back to a spline: keep every 3rd point, corners on-curve
            keep = res[::3]
            out.append(from_polygons([{'pts': keep.tolist(), 'hole': signed_area(keep) > 0}])[0])
    return out


def dot_mark():
    """The dot of the dieresis (0.100's dieresis dots, at the common dot size)."""
    dots, _ = split_dots(old('¨'))
    return centred(dot_sized([dots[0]]))


def build_marks():
    m = {}
    m['acute'] = mark_sized(old('´'), h=200)          # the 0.100 marks at their lowercase size
    m['grave'] = mark_sized(old('`'), h=200)
    m['circumflex'] = mark_sized(old('^'), h=200)
    m['ring'] = mark_sized(old('˚'), h=200)
    m['tilde'] = mark_sized(PHOTO['tilde'], w=320)     # drawn for this font (photo, row 4)
    m['macron'] = mark_sized(PHOTO['macron'], w=250)
    m['breve'] = mark_sized(PHOTO['breve'], w=250)
    m['caron'] = mark_sized(PHOTO['caron'], h=200)
    m['dblacute'] = mark_sized(PHOTO['dblacute'], h=200)
    m['comma'] = mark_sized(PHOTO['comma'], h=210)     # comma below, and beside d l t L
    m['ogonek'] = mark_sized(PHOTO['ogonek'], h=210)
    m['bar'] = mark_sized(PHOTO['bar'], w=250)
    dot = dot_mark()
    m['dot'] = dot
    m['dieresis'] = None                               # two dots, spaced per case (compose)
    # the cedilla: cut off the drawn c (below the baseline), as drawn
    c = old('ç')
    ced = cut_below(c, -12)
    m['cedilla'] = set_weight(ced, MARK_STROKE)
    return m


MARKS = build_marks()
ABOVE = {'grave', 'acute', 'circumflex', 'tilde', 'macron', 'breve', 'dot', 'dieresis', 'ring',
         'dblacute', 'caron', 'turnedcomma'}
COMBINING = {'̀': 'grave', '́': 'acute', '̂': 'circumflex', '̃': 'tilde',
             '̄': 'macron', '̆': 'breve', '̇': 'dot', '̈': 'dieresis',
             '̊': 'ring', '̋': 'dblacute', '̌': 'caron', '̦': 'commabelow',
             '̧': 'cedilla', '̨': 'ogonek'}
DIERESIS_SPACING = {'lc': 170, 'uc': 220}   # centre to centre (0.100: 320, wider than an o)


def above(base, mark, case):
    """A mark above `base`: GAP over its top, centred on the ink of its top quarter."""
    x0, y0, x1, y1 = bbox(base)
    band = ink_span(base, y1 - max(0.25 * y1, 60), y1 + 1)
    cx = (band[0] + band[1]) / 2
    y = y1 + GAP[case]
    if mark == 'dieresis':
        half = DIERESIS_SPACING[case] / 2
        return place(MARKS['dot'], cx - half, y) + place(MARKS['dot'], cx + half, y)
    if mark == 'dot':
        return place(MARKS['dot'], cx, y)
    if mark == 'turnedcomma':
        m = rotate(MARKS['comma'], 180)
        m = scale(m, 0.85)
        return place(m, cx, y)
    m = MARKS[mark]
    if case == 'uc':
        m = set_weight(scale(set_weight(m, MARK_STROKE / MARK_UC), MARK_UC), MARK_STROKE)
    return place(m, cx, y)


def foot(base, res=4.0):
    """The right foot: centre and bottom of the lowest ink in the right 35 % of the letter
    (A's right leg ends above the baseline, u's stem on it, e's and U's curves at their bottom)."""
    img, gx0, ytop = raster(base, res)
    x0, y0, x1, y1 = bbox(base)
    c0 = int((x1 - 0.35 * (x1 - x0) - gx0) / res)
    low = np.full(img.shape[1], -1)
    for c in range(c0, img.shape[1]):
        rows = np.nonzero(img[:, c])[0]
        if len(rows):
            low[c] = rows[-1]
    deepest = low.max()
    cols = np.nonzero(low >= deepest - 10 / res)[0]
    return gx0 + (cols[0] + cols[-1] + 1) / 2 * res, ytop - (deepest + 1) * res


def below(base, mark):
    x0, y0, x1, y1 = bbox(base)
    h = max(y1, 1)
    if mark == 'commabelow':
        band = ink_span(base, 0, 0.25 * h)
        return place(MARKS['comma'], (band[0] + band[1]) / 2, -GAP_BELOW, ('c', 't'))
    if mark == 'cedilla':
        band = ink_span(base, 0, 0.2 * h)
        m = MARKS['cedilla']
        mb = bbox(m)
        # the drawn cedilla's top joins the letter; its top centre goes under the bottom's centre
        top = ink_span(m, mb[3] - 30, mb[3] + 1)
        return move(m, (band[0] + band[1]) / 2 - (top[0] + top[1]) / 2, STROKE * 0.6 - mb[3])
    if mark == 'ogonek':
        fx, fy = foot(base)
        m = MARKS['ogonek']
        mb = bbox(m)
        top = ink_span(m, mb[3] - 30, mb[3] + 1)          # the ogonek hangs from its top end
        return move(m, fx - (top[0] + top[1]) / 2, fy + STROKE * 0.6 - mb[3])
    raise KeyError(mark)


def beside(base, case):
    """The comma as a caron beside the ascender: d l t L."""
    x0, y0, x1, y1 = bbox(base)
    band = ink_span(base, y1 - 0.2 * y1, y1 + 1)
    if y1 < ASC - 1:                 # t: smaller and higher, clear of the crossbar
        return place(scale(MARKS['comma'], 0.7), band[1] + 30, y1 + 40, ('l', 't'))
    return place(scale(MARKS['comma'], 0.9), band[1] + 35, y1 + 5, ('l', 't'))


# ------------------------------------------------------------------ 3. letters

T_WIDTH = 640      # 0.100's T was 1071 units wide (912 at cap height); the median capital is 486


def letters():
    """Base letters: 0.100's, sized; i and j rebuilt from stem and dot; T's bar shortened."""
    L = {ch: normalized(ch) for ch in SIZE}
    sx = stem_zone(L['T'], 80, 500)
    L['T'] = squeeze_x(L['T'], (sx[0] - 30, sx[1] + 30), T_WIDTH)
    L['ı'] = dotless_i()
    L['ȷ'] = dotless_j()
    dot = dot_sized(split_dots(old('i'))[0])
    L['i'] = lowercase_dotted(L['ı'], dot)
    L['j'] = lowercase_dotted(L['ȷ'], dot)
    return L


BASE = letters()
COMMA_BELOW = set('ĢģĶķĻļŅņŖŗȘșȚț')   # Latvian/Romanian: the cedilla is drawn as a comma (ģ: turned, above)
CARON_BESIDE = set('ďľťĽ')
SKIP = set('ĸŉŊŋſ')                    # not covered (see docs/SPEC.md)


def decompose(ch):
    import unicodedata
    d = unicodedata.decomposition(ch).split()
    if not d or d[0].startswith('<'):
        return None
    base, marks = chr(int(d[0], 16)), [COMBINING[chr(int(x, 16))] for x in d[1:]]
    if len(base) == 1 and unicodedata.decomposition(base) and not unicodedata.decomposition(base).startswith('<'):
        inner = decompose(base)
        base, marks = inner[0], inner[1] + marks
    return base, marks


def compose(ch):
    """An accented letter by the rule; returns (contours, base char)."""
    base_ch, marks = decompose(ch)
    case = 'uc' if base_ch.isupper() else 'lc'
    if base_ch in 'ij' and any(m in ABOVE for m in marks):
        base_ch = {'i': 'ı', 'j': 'ȷ'}[base_ch]
    base = BASE[base_ch]
    cs = list(base)
    for m in marks:
        if ch in CARON_BESIDE and m == 'caron':
            cs += beside(base, case)
        elif ch in COMMA_BELOW and m in ('cedilla', 'commabelow'):
            cs += (above(base, 'turnedcomma', case) if base_ch == 'g' else below(base, 'commabelow'))
        elif m in ABOVE:
            cs += above(base, m, case)
        else:
            cs += below(base, m)
    return cs, base_ch


def stroked(ch):
    """Letters with a bar: Ł ł đ Ħ ħ Ŧ ŧ (Đ is drawn)."""
    base_ch = {'Ł': 'L', 'ł': 'l', 'đ': 'd', 'Ħ': 'H', 'ħ': 'h', 'Ŧ': 'T', 'ŧ': 't'}[ch]
    base = BASE[base_ch]
    x0, y0, x1, y1 = bbox(base)
    bar = MARKS['bar']

    def stem_x(lo, hi):                      # centre of the leftmost/rightmost stem at these heights
        img, gx0, ytop = raster(base)
        r0, r1 = int((ytop - hi) / 4), int((ytop - lo) / 4)
        cols = np.nonzero(img[r0:r1].mean(0) > 0.6)[0]
        if len(cols) == 0:
            return (x0 + x1) / 2
        runs = np.split(cols, np.nonzero(np.diff(cols) > 1)[0] + 1)
        run = runs[-1] if base_ch == 'd' else runs[0]
        return gx0 + (run[0] + run[-1] + 1) / 2 * 4

    if ch in 'Łł':
        h = CAP if ch == 'Ł' else ASC
        cy = 0.42 * h
        cx = stem_x(cy - 60, cy + 60)
        b = stretch_x(bar, 300 if ch == 'Ł' else 250)
        b = rotate(centred(b), 35)
        return base + place(b, cx, cy, ('c', 'm'))
    if ch in 'đħ':
        cy = XH + 0.55 * (ASC - XH)
        cx = stem_x(cy - 40, cy + 40)
        return base + place(stretch_x(bar, 230), cx, cy, ('c', 'm'))
    if ch == 'Ħ':
        return base + place(stretch_x(bar, x1 - x0 + 120), (x0 + x1) / 2, 0.74 * CAP, ('c', 'm'))
    if ch == 'Ŧ':
        cx = stem_x(250, 400)
        return base + place(stretch_x(bar, 300), cx, 0.45 * CAP, ('c', 'm'))
    if ch == 'ŧ':
        cx = stem_x(100, 250)
        return base + place(stretch_x(bar, 210), cx, 0.5 * XH, ('c', 'm'))
    raise KeyError(ch)


def oe(ch):
    """Œ œ: O and E (o and e) written together, the E's back running one stroke into the O."""
    o, e = ('O', 'E') if ch == 'Œ' else ('o', 'e')
    ob, eb = bbox(BASE[o]), bbox(BASE[e])
    return BASE[o] + move(BASE[e], ob[2] - eb[0] - STROKE)


def with_middle_dot(ch):
    """L-dot l-dot: the middle dot beside the stem, at half the cap height or half the x-height."""
    base_ch = {'Ŀ': 'L', 'ŀ': 'l'}[ch]
    base = BASE[base_ch]
    cy = 0.5 * CAP if ch == 'Ŀ' else MID_DOT_Y
    band = ink_span(base, cy - 60, cy + 60)
    return base + place(period(), band[1] + 45, cy, ('l', 'm'))


# ------------------------------------------------------------------ 4. symbols, punctuation, digits

MATH = 330        # centre of the 0.100 plus sign: + x < > = ~ and the minus sign
DASH_Y = 190      # centre of hyphen and dashes
HYPHEN, EN_DASH, EM_DASH = 200, 460, 920   # ink lengths; the hyphen about 0.4 en dash
MID_DOT_Y = XH / 2   # the middle dot (a separator in the app's strings) at half the x-height


def photo(name, h=None, w=None, bottom=None, top=None, mid=None, cs=None):
    """A glyph from the photo at its final size and the font's weight."""
    cs = PHOTO[name] if cs is None else cs
    x0, y0, x1, y1 = bbox(cs)
    k = h / (y1 - y0) if h else w / (x1 - x0)
    cs = scale(set_weight(cs, STROKE / k), k)
    x0, y0, x1, y1 = bbox(cs)
    y = bottom if bottom is not None else (top - (y1 - y0) if top is not None else mid - (y1 - y0) / 2)
    return move(cs, -x0, y - y0)


def symmetric(cs, opening):
    """Turn an angle bracket about its tip so its two arms lie symmetric to the horizontal
    (the drawn < had a flat lower arm and read like an angle sign). opening: +1 for <, -1 for >."""
    pts = np.concatenate(polys(cs))
    v = pts[np.argmin(pts[:, 0] * opening)]
    rel = pts - v
    th = np.arctan2(rel[:, 1], rel[:, 0] * opening)
    dist = np.hypot(*rel.T)
    far = dist > 0.5 * dist.max()                 # the arms, away from the tip's noisy angles
    mid = (th[far].max() + th[far].min()) / 2
    up = int(np.argmax(np.where(far & (th > mid), dist, -1)))
    dn = int(np.argmax(np.where(far & (th <= mid), dist, -1)))
    bis = rel[up] / dist[up] + rel[dn] / dist[dn]
    ang = math.degrees(math.atan2(bis[1], bis[0]))
    return rotate(cs, (0 if opening > 0 else 180) - ang, v[0], v[1])


def period():
    return place(dot_sized(old('.')), DOT / 2, 0)


def punctuation():
    P = {}
    dot = period()
    P['.'] = dot
    lo, hi = place(dot, 0, 0), place(dot, 0, XH, ('c', 't'))
    P[':'] = lo + hi
    semi_comma = [c for c in old(';') if bbox([c])[1] < 0]
    sb = bbox(semi_comma)
    cb = bbox(old(','))
    P[';'] = hi + move(semi_comma, -(sb[0] + sb[2]) / 2, cb[3] - sb[3])
    P[','] = old(',')
    # ! and ? : the dot on the baseline, the whole as tall as a capital
    for ch, gap in (('!', 90), ('?', 100)):
        dots, rest = split_dots(old(ch), 160)
        rb = bbox(rest)
        k = (CAP - DOT - gap) / (rb[3] - rb[1])
        body_ = scale(rest, k, 0, rb[1])
        body_ = move(body_, 0, DOT + gap - bbox(body_)[1])
        foot = ink_span(body_, DOT + gap, DOT + gap + 40)
        P[ch] = body_ + place(dot, (foot[0] + foot[1]) / 2, 0)
    for src, ch in (('!', '¡'), ('?', '¿')):
        g = scale(rotate(P[src], 180), 0.75)
        P[ch] = place(g, None, XH, ('c', 't'))
    # quotes: tops at the cap height
    for ch in "'‘’\"":
        P[ch] = place(old(ch), None, CAP, ('c', 't'))
    P['„'] = old('„')
    P['‚'] = old(',')
    # parentheses and brackets: one extent
    for ch in '()':
        P[ch] = sized(old(ch), 960, None, None)
        P[ch] = move(P[ch], 0, -230)
    # hyphen and dashes: 0.100's hyphen was 536 units long (a capital's width) and twice as heavy
    # as the letters (75 units); thinning it broke its ends, so the photo's bar stroke is used
    hy = place(stretch_x(MARKS['bar'], HYPHEN), 0, DASH_Y, ('l', 'm'))
    P['-'] = hy
    P['–'] = stretch_x(hy, EN_DASH)
    P['—'] = stretch_x(hy, EM_DASH)
    P['/'] = old('/')
    P['·'] = place(dot, 0, MID_DOT_Y, ('c', 'm'))
    P['…'] = place(dot, 0, 0) + place(dot, 190, 0) + place(dot, 380, 0)
    for ch in '#%&€':
        P[ch] = sized(old(ch), CAP)
    for ch in '@*+':
        P[ch] = old(ch)
    # spacing accents, from the marks
    P['`'] = place(MARKS['grave'], 0, XH + GAP['lc'])
    P['´'] = place(MARKS['acute'], 0, XH + GAP['lc'])
    P['¨'] = place(MARKS['dot'], -85, XH + GAP['lc']) + place(MARKS['dot'], 85, XH + GAP['lc'])
    P['˚'] = place(MARKS['ring'], 0, XH + GAP['lc'])
    P['^'] = place(MARKS['circumflex'], 0, 580)
    P['~'] = place(MARKS['tilde'], 0, MATH, ('c', 'm'))
    # optional: = _ \ from strokes the font has
    plus = bbox(old('+'))
    eq = stretch_x(hy, plus[2] - plus[0])
    P['='] = place(eq, 0, MATH + 70, ('l', 'm')) + place(eq, 0, MATH - 70, ('l', 'm'))
    P['−'] = place(eq, 0, MATH, ('l', 'm'))    # minus: as wide as +, on its centre, so -5 and +5 line up
    P['_'] = place(stretch_x(hy, 520), 0, -110, ('l', 't'))
    P['\\'] = tf(old('/'), a=-1)
    return P


def symbols():
    S = {}
    S['©'] = photo('©', h=720, bottom=-10)
    S['°'] = photo('°', h=220, top=CAP)
    S['×'] = photo('×', h=340, mid=MATH)
    S['«'] = photo('«', h=280, mid=180)
    S['»'] = photo('»', h=280, mid=180)
    S['§'] = photo('§', h=820, bottom=-110)
    S['$'] = photo('$', h=880, bottom=-90)
    # < >: symmetric, then one width for the pair (the drawn > opened narrower than <)
    lt = photo('<', h=360, mid=MATH, cs=symmetric(PHOTO['<'], 1))
    gt = photo('>', h=360, mid=MATH, cs=symmetric(PHOTO['>'], -1))
    w = (bbox(lt)[2] - bbox(lt)[0] + bbox(gt)[2] - bbox(gt)[0]) / 2
    for ch, cs in (('<', lt), ('>', gt)):
        x0, y0, x1, y1 = bbox(cs)
        S[ch] = set_weight(scale(cs, w / (x1 - x0), x0, MATH, ky=1.0), STROKE)
    S['['] = photo('[', h=960, bottom=-230)
    S[']'] = photo(']', h=960, bottom=-230)
    S['|'] = photo('|', h=1000, bottom=-250)
    return S


def digits(source='scan'):
    """0.100's digits (scan 2), or with source='photo' the ones in the photo (see README)."""
    if source == 'photo':
        D = {d: photo(d, h=DIGIT_H, bottom=0) for d in '0123456789'}
    else:
        D = {d: sized(old(d), DIGIT_H) for d in '0123456789'}
    return {d: narrowed(cs, DIGIT_MAX_W) for d, cs in D.items()}


# ------------------------------------------------------------------ 5. assembly

def latin_ext_a():
    out = []
    for u in list(range(0x0100, 0x0180)) + list(range(0x0218, 0x021C)):
        ch = chr(u)
        if ch not in SKIP:
            out.append(ch)
    return out


LATIN1_COMPOSED = [chr(u) for u in range(0xC0, 0x100) if chr(u) not in 'ÆÇÐ×Þßæçð÷þøØ']


def build(digit_source='scan'):
    """char -> (contours placed in the glyph box, advance width), and digit -> its tabular form."""
    G = {}

    def put(ch, cs, lsb=None, rsb=None):
        cs = clean(cs)
        lsb = side(ch) if lsb is None else lsb
        rsb = side(ch) if rsb is None else rsb
        x0, y0, x1, y1 = bbox(cs)
        G[ch] = (move(cs, lsb - x0), x1 - x0 + lsb + rsb)

    for ch, cs in BASE.items():
        put(ch, cs)
    # composed letters keep their base letter's place and advance
    for ch in LATIN1_COMPOSED + ['Ç', 'ç'] + latin_ext_a():
        if ch in G or ch in 'ıȷ':
            continue
        if ch in 'ŁłđĦħŦŧ':
            cs, base_ch = stroked(ch), {'Ł': 'L', 'ł': 'l', 'đ': 'd', 'Ħ': 'H', 'ħ': 'h', 'Ŧ': 'T', 'ŧ': 't'}[ch]
        elif ch in 'Ŀŀ':
            cs, base_ch = with_middle_dot(ch), {'Ŀ': 'L', 'ŀ': 'l'}[ch]
        elif ch in 'Ĳĳ':
            continue
        elif ch in 'Œœ':
            put(ch, oe(ch))
            continue
        else:
            cs, base_ch = compose(ch)
        bx0 = bbox(BASE[base_ch])[0]
        dx = side(base_ch) - bx0
        adv = G[base_ch][1]
        cs = clean(move(cs, dx))
        right = bbox(cs)[2]
        if ch in CARON_BESIDE or ch in 'Ŀŀ':
            adv = max(adv, right + side(base_ch))
        G[ch] = (cs, adv)
    # IJ: the two letters, as typed; ij: the j's stem as far from the i as two i's stems are,
    # its hook running under the i
    ca, aa = G['I']
    cb, ab = G['J']
    G['Ĳ'] = (clean(ca + move(cb, aa)), aa + ab)
    ci, ai = G['i']
    cj, aj = G['j']
    si, sj = ink_span(ci, 0, XH), ink_span(cj, 0, XH)
    lig = clean(ci + move(cj, si[1] + 2 * side('i') - sj[0]))
    G['ĳ'] = (lig, bbox(lig)[2] + side('i'))
    G['Ð'] = G['Đ']
    # Ø ø: the sized O, o with the font's slash
    for ch, o, lo, hi in (('Ø', 'O', -60, CAP + 50), ('ø', 'o', -50, XH + 60)):
        slash = sized(old('/'), hi - lo)
        ob = bbox(BASE[o])
        cs = BASE[o] + place(slash, (ob[0] + ob[2]) / 2, (lo + hi) / 2, ('c', 'm'))
        put(ch, cs)
    for ch, cs in punctuation().items():
        put(ch, cs)
    for ch, cs in symbols().items():
        put(ch, cs)
    # digits: spaced like the letters (put() without a second clean-up); the tabular forms, one
    # advance with each digit centred in it, are the alternates behind the feature tnum
    D = {d: clean(cs) for d, cs in digits(digit_source).items()}
    widest = max(bbox(cs)[2] - bbox(cs)[0] for cs in D.values())
    tab = round(widest + 2 * side('0'))
    tnum = {}
    for d, cs in D.items():
        x0, y0, x1, y1 = bbox(cs)
        G[d] = (move(cs, side(d) - x0), x1 - x0 + 2 * side(d))
        tnum[d] = (move(cs, (tab - (x1 - x0)) / 2 - x0), tab)
    return G, tnum


def glyph_name(ch):
    return 'uni%04X' % ord(ch)


def tnum_features(digits):
    """GSUB in feaLib syntax: the feature tnum swaps each digit for its tabular form."""
    plain = ' '.join(glyph_name(d) for d in digits)
    tabular = ' '.join(glyph_name(d) + '.tnum' for d in digits)
    return f'feature tnum {{\n    sub [{plain}] by [{tabular}];\n}} tnum;\n'


# ------------------------------------------------------------------ 6. kerning
# Each glyph is cut into rows KERN_RES units high; per row, the left and the right edge of its ink.

KERN_PUNCT = ".,:;'\"‘’‚„-–—()?!"   # “ ” are the glyph of "
# letters without a decomposition that may share a base letter's class: (left side, right side)
KERN_LIKE = {'Æ': 'AE', 'æ': 'ae', 'Œ': 'OE', 'œ': 'oe', 'Ĳ': 'IJ', 'ĳ': 'ij', 'Ø': 'OO', 'ø': 'oo',
             'Ł': 'LL', 'ł': 'll', 'Ŀ': 'LL', 'ŀ': 'll', 'Đ': 'DD', 'đ': 'dd', 'Ħ': 'HH', 'ħ': 'hh',
             'Ŧ': 'TT', 'ŧ': 'tt', 'ı': 'ii', 'ȷ': 'jj'}
KERN_RES = 4.0
KERN_TOP, KERN_BOTTOM = 940.0, -340.0     # the rows cover every glyph
KERN_GROW = 36           # a letter's edge also counts this far above and below it: a thin bar counts as a stroke
KERN_GROW_PUNCT = 120    # the rows this far above and below a punctuation mark count: the letter's ink beside it
KERN_DEPTH = 40          # no row counts more than this wider than the pair's narrowest row
KERN_NORMAL = ('nn', 'no', 'oo', 'HH', 'HO')   # the normal gap is the median of these pairs
KERN_TOL, KERN_WIDE = 50, 100   # wider than normal by up to TOL: no kern; by WIDE or more: closed to normal
KERN_TIGHT = 40          # narrower than normal by more than this: opened to normal
KERN_MIN_DIST = 50       # the ink of a kerned pair never comes closer than this
KERN_LIMITS = (-150, 60)
KERN_STEP, KERN_SMALLEST = 5, 15   # values are multiples of STEP; smaller than SMALLEST are dropped


def kern_rows(res):
    n = int((KERN_TOP - KERN_BOTTOM) / res)
    return KERN_TOP - (np.arange(n) + 0.5) * res     # the height of each row's centre


def kern_profile(cs, res=KERN_RES):
    """(left, right): the left and right edge of the ink in each row, nan where a row is empty.
    Filled by the nonzero rule, as a rasteriser fills the outline."""
    n = len(kern_rows(res))
    left, right = np.full(n, np.nan), np.full(n, np.nan)
    if not cs:
        return left, right
    bx0, by0, bx1, by1 = bbox(cs)
    assert KERN_BOTTOM < by0 and by1 < KERN_TOP
    x0 = math.floor(bx0) - 2 * res
    w = int((bx1 - x0) / res) + 3
    wind = np.zeros((n, w), np.int32)
    for q in polys(cs):
        pts = np.stack([(q[:, 0] - x0) / res - 0.5, (KERN_TOP - q[:, 1]) / res - 0.5], 1)
        m = np.zeros((n, w), np.uint8)
        cv2.fillPoly(m, [np.round(pts * 16).astype(np.int32)], 1, lineType=cv2.LINE_8, shift=4)
        wind += m.astype(np.int32) * (1 if signed_area(q) > 0 else -1)
    ink = wind != 0
    has = ink.any(1)
    left[has] = x0 + ink[has].argmax(1) * res
    right[has] = x0 + (w - ink[has][:, ::-1].argmax(1)) * res
    return left, right


def kern_grown(edge, reach, res, fn):
    """The edge seen from beside: in each row the furthest edge (fn = np.fmax for a right edge,
    np.fmin for a left one) within reach above or below."""
    out = edge.copy()
    for d in range(1, int(reach / res) + 1):
        for sh in (np.r_[edge[d:], [np.nan] * d], np.r_[[np.nan] * d, edge[:-d]]):
            out = fn(out, sh)
    return out


def kern_dilated(right, radius, res):
    """The right edge grown by a disk of the radius: in each row the furthest x within the radius
    of the ink. Rows are res high, so a row d rows away may be (d - 1) * res away."""
    r = np.where(np.isnan(right), -np.inf, right)
    out = r.copy()
    for d in range(1, int(radius / res) + 2):
        dx = math.sqrt(max(radius ** 2 - ((d - 1) * res) ** 2, 0.0))
        for sh in (np.r_[r[d:], [-np.inf] * d], np.r_[[-np.inf] * d, r[:-d]]):
            out = np.maximum(out, sh + dx)
    return np.maximum(out, r + radius)


def kern_closest(dil_a, adv_a, left_b):
    """The smallest kern (most negative) that keeps the second glyph's ink outside dil_a."""
    v = dil_a - left_b
    v = v[np.isfinite(v)]
    return float(v.max() - adv_a) if len(v) else -math.inf


def kern_round(k):
    return KERN_STEP * math.ceil(k / KERN_STEP - 1e-9)    # towards less kerning or more room


def kerning(G, chars):
    """Kerning for the pairs letter-letter, letter-punctuation and punctuation-letter of chars.
    Returns (class pairs {(first key, second key): value}, exceptions {(first, second): value},
    first classes {key: members}, second classes {key: members}, the normal gap)."""
    res = KERN_RES
    rows = kern_rows(res)
    weight_row = np.where((rows >= 0) & (rows <= XH), 1.0, np.where((rows > XH) & (rows <= CAP), 0.5, 0.25))
    punct = [c for c in chars if c in KERN_PUNCT]
    letters = [c for c in chars if c.isalpha()]
    adv = {c: round(G[c][1]) for c in chars}
    prof = {c: kern_profile(G[c][0]) for c in chars}
    dil = {c: kern_dilated(prof[c][1], KERN_MIN_DIST + res, res) for c in chars}
    # what the gap is measured on: the rows (a letter's ink; a punctuation mark's ink and
    # KERN_GROW_PUNCT around it) and the edges there (a letter's grown by KERN_GROW; a mark counts
    # as a block, flat at its extremes, so a comma's slant or a parenthesis's hollow does not count)
    seen = {}
    for c in chars:
        left, right = prof[c]
        if c in punct:
            mask = ~np.isnan(kern_grown(left, KERN_GROW_PUNCT, res, np.fmin))
            seen[c] = (mask, np.where(mask, np.nanmin(left), np.nan), np.where(mask, np.nanmax(right), np.nan))
        else:
            seen[c] = (~np.isnan(left), kern_grown(left, KERN_GROW, res, np.fmin), kern_grown(right, KERN_GROW, res, np.fmax))

    def gap(a, b):
        m = seen[a][0] & seen[b][0]
        g = adv[a] + seen[b][1][m] - seen[a][2][m]
        ok = np.isfinite(g)
        if not ok.any():
            return None
        g, w = g[ok], weight_row[m][ok]
        g = np.minimum(g, g.min() + KERN_DEPTH)
        return float((g * w).sum() / w.sum())

    def closest(a, b):
        return kern_closest(dil[a], adv[a], prof[b][0])

    # classes: a letter follows its base letter; one without a decomposition joins a base letter
    # on a side only where its outline on that side is the base letter's
    def same_side(c, base, side_):
        if side_ == 0:
            e1, e2 = prof[c][0], prof[base][0]
        else:
            e1, e2 = adv[c] - prof[c][1], adv[base] - prof[base][1]
        both = ~np.isnan(e1) & ~np.isnan(e2)
        return both.any() and float(np.abs(e1[both] - e2[both]).max()) <= 2 * res

    first, second = {}, {}       # key -> members; first: the glyph's right side, second: its left side
    for c in letters:
        d = decompose(c)
        base = d[0] if d else c
        if d and base in 'ij' and any(m in ABOVE for m in d[1]):
            base = {'i': 'ı', 'j': 'ȷ'}[base]          # drawn on the dotless letter (compose)
        lkey = rkey = base
        if base in KERN_LIKE:
            lb, rb = KERN_LIKE[base]
            lkey = lb if same_side(base, lb, 0) else base
            rkey = rb if same_side(base, rb, 1) else base
        second.setdefault(lkey, []).append(c)
        first.setdefault(rkey, []).append(c)
    for c in punct:
        first[c], second[c] = [c], [c]
    assert all(k in v for k, v in first.items()) and all(k in v for k, v in second.items())

    normal = float(np.median([gap(a, b) for a, b in KERN_NORMAL]))
    pairs, exceptions = {}, {}
    for ka in sorted(first, key=ord):
        for kb in sorted(second, key=ord):
            if ka in punct and kb in punct:
                continue
            g = gap(ka, kb)
            k = 0
            if g is not None:
                excess = g - normal
                if excess > KERN_TOL:
                    k = -min(excess, (excess - KERN_TOL) * KERN_WIDE / (KERN_WIDE - KERN_TOL))
                elif excess < -KERN_TIGHT:
                    k = -excess
                k = kern_round(min(max(k, KERN_LIMITS[0]), KERN_LIMITS[1]))
                if abs(k) < KERN_SMALLEST:
                    k = 0
            need = closest(ka, kb)
            if need > k:                     # never closer than KERN_MIN_DIST
                k = min(kern_round(need), KERN_LIMITS[1])
            if k:
                pairs[(ka, kb)] = k
            # the members: where one's ink comes closer (a mark, a bar), the pair gets its own value
            for a in first[ka]:
                for b in second[kb]:
                    if (a, b) == (ka, kb):
                        continue
                    need = closest(a, b)
                    if need > k:
                        exceptions[(a, b)] = min(kern_round(need), KERN_LIMITS[1])
    return pairs, exceptions, first, second, normal


def kern_features(pairs, exceptions, first, second):
    """GPOS in feaLib syntax: the feature kern, class pairs and their exceptions (glyph pairs,
    which feaLib puts first, so they win)."""
    def name(side_, key):
        return f'@kern{side_}_{glyph_name(key)}'

    out = []
    for side_, classes, used in ((1, first, {a for a, b in pairs}), (2, second, {b for a, b in pairs})):
        for key in sorted(used, key=ord):
            out.append(f"{name(side_, key)} = [{' '.join(glyph_name(c) for c in sorted(classes[key], key=ord))}];")
    out.append('\nfeature kern {')
    for (a, b), v in sorted(exceptions.items(), key=lambda p: (ord(p[0][0]), ord(p[0][1]))):
        out.append(f'    pos {glyph_name(a)} {glyph_name(b)} {v};')
    for (a, b), v in sorted(pairs.items(), key=lambda p: (ord(p[0][0]), ord(p[0][1]))):
        out.append(f'    pos {name(1, a)} {name(2, b)} {v};')
    out.append('} kern;\n')
    return '\n'.join(out)


def kern_check(path, chars):
    """Reads the font file back and checks every pair of chars that is kerned, as a shaper applies
    the GPOS, against the outlines in the file (after overlap removal) at half the row height:
    the two glyphs' ink is at least KERN_MIN_DIST apart, unless the pair is opened as far as
    KERN_LIMITS allows. Returns {(first, second): (value, closest allowed value)} of the kerned
    pairs and the set of opened pairs that stay closer."""
    font = TTFont(str(path))
    name = {c: font.getBestCmap()[ord(c)] for c in chars}
    glyf, hmtx = font['glyf'], font['hmtx']
    res = KERN_RES / 2

    def outline(gn):
        g = glyf[gn]
        if g.numberOfContours <= 0:
            return []
        coords, ends, flags = g.getCoordinates(glyf)
        cs, start = [], 0
        for e in ends:
            cs.append((np.array(coords[start:e + 1], float), np.array([f & 1 for f in flags[start:e + 1]], bool)))
            start = e + 1
        return cs

    prof = {c: kern_profile(outline(name[c]), res) for c in chars}
    dil = {c: kern_dilated(prof[c][1], KERN_MIN_DIST, res) for c in chars}
    gpos = font['GPOS'].table
    lookups = sorted({i for fr in gpos.FeatureList.FeatureRecord if fr.FeatureTag == 'kern'
                      for i in fr.Feature.LookupListIndex})
    subtables = []
    for i in lookups:
        for st in gpos.LookupList.Lookup[i].SubTable:
            st = st.ExtSubTable if gpos.LookupList.Lookup[i].LookupType == 9 else st
            cov = {g: n for n, g in enumerate(st.Coverage.glyphs)}
            if st.Format == 1:
                sets = {g: {r.SecondGlyph: getattr(r.Value1, 'XAdvance', 0) or 0 for r in st.PairSet[n].PairValueRecord}
                        for g, n in cov.items()}
                subtables.append((1, cov, sets))
            else:
                subtables.append((2, cov, st))

    def value(a, b):          # the first subtable that applies decides (OpenType lookup rules)
        for fmt, cov, st in subtables:
            if a not in cov:
                continue
            if fmt == 1:
                if b in st[a]:
                    return st[a][b]
                continue
            rec = st.Class1Record[st.ClassDef1.classDefs.get(a, 0)].Class2Record[st.ClassDef2.classDefs.get(b, 0)]
            return getattr(rec.Value1, 'XAdvance', 0) or 0
        return 0

    kerned, closer = {}, set()
    for a in chars:
        for b in chars:
            if a in KERN_PUNCT and b in KERN_PUNCT:
                continue
            v = value(name[a], name[b])
            need = kern_closest(dil[a], hmtx[name[a]][0], prof[b][0])
            if v:
                kerned[(a, b)] = (v, need)
            if need > v:
                assert v == KERN_LIMITS[1], f'kerning {a}{b} {v}: ink closer than {KERN_MIN_DIST} (needs {need:.0f})'
                closer.add((a, b))
    return kerned, closer


def main():
    out = Path(sys.argv[sys.argv.index('--out') + 1]) if '--out' in sys.argv else OUT
    digit_source = 'photo' if '--photo-digits' in sys.argv else 'scan'
    G, tnum = build(digit_source)
    glyphs, cmap = {}, {0x20: 'space', 0xA0: 'space'}
    shared = {'Ð': 'Đ', '“': '"', '”': '"', '‐': '-', '‑': '-'}   # same glyph, several code points
    for ch, (cs, adv) in G.items():
        if ch in shared:
            continue
        glyphs[glyph_name(ch)] = (cs, adv, None)
    for d, (cs, adv) in tnum.items():
        glyphs[glyph_name(d) + '.tnum'] = (cs, adv, None)
    for ch in list(G) + ['“', '”', '‐', '‑']:
        cmap[ord(ch)] = glyph_name(shared.get(ch, ch))
    chars = [ch for ch in G if ch not in shared and (ch.isalpha() or ch in KERN_PUNCT)]
    pairs, exceptions, first, second, normal = kerning(G, chars)
    # both features for the default script (a run of digits is script Common) and for Latin
    fea = ('languagesystem DFLT dflt;\nlanguagesystem latn dflt;\n\n' +
           kern_features(pairs, exceptions, first, second) + '\n' + tnum_features(sorted(tnum)))
    asc, desc = write_font(glyphs, cmap, out, features=fea)
    kerned, closer = kern_check(out, chars)
    values = sorted(set(pairs.values()) | set(exceptions.values()))
    print(f'{out.name}: {len(glyphs) + 2} glyphs, {len(cmap)} code points, ascent {asc}, descent {desc}, '
          f'stroke {STROKE:.1f}; digits ' + ' '.join(f'{d}:{round(G[d][1])}' for d in sorted(tnum)) +
          f', tabular (tnum) {round(tnum["0"][1])}')
    print(f'kern: normal gap {normal:.0f}; {len(pairs)} class pairs of '
          f'{len({a for a, b in pairs})} x {len({b for a, b in pairs})} classes, {len(exceptions)} glyph pairs; '
          f'values {values[0]}..{values[-1]}; {len(kerned)} glyph pairs kerned in all, ink at least '
          f'{KERN_MIN_DIST} apart' + (f' except {len(closer)} opened by {KERN_LIMITS[1]}' if closer else ''))


if __name__ == '__main__':
    main()
