"""Build UmwegHand-Regular.ttf from glyphs.json."""
import json, math
import numpy as np
from fontTools.fontBuilder import FontBuilder
from fontTools.ttLib.tables._g_l_y_f import Glyph, GlyphCoordinates
from fontTools.ttLib.tables import ttProgram

G = json.load(open('glyphs.json'))
G.update(json.load(open('glyphs2.json')))
UPM = 1000

def _raw(ch):
    return [(np.array(c['pts'], float), c['hole']) for c in G[ch]['contours']]

DOTTED = set('.:;?!ij¨')
DESC_LIMIT = -400

def _clean(ch):
    cs = _raw(ch)
    out = []
    for p, h in cs:
        size = (p.max(0) - p.min(0))
        if h and (size.max() < 45 or (ch in DOTTED and size.max() < 140)):   # pinholes; ring-shaped dots get filled
            continue
        if ch.isalpha() and ch not in 'ij' and not h and size.max() < 100:   # stray specks
            continue
        if ch in DOTTED and not h and size.max() < 260 and size.max() / max(size.min(), 1) < 1.7:
            c = (p.max(0) + p.min(0)) / 2               # ballpoint dots were drawn as rings: smaller, filled
            p = (p - c) * 0.62 + c
        elif ch == '!' and size.max() >= 260:
            c = (p.max(0) + p.min(0)) / 2
            p = (p - c) * [0.62, 1] + c
        out.append((p, h))
    if ch in ('0', '1'):                                # drawn noticeably taller than the other digits
        k = 720 / max(p[:, 1].max() for p, _ in out)
        out = [(p * k, h) for p, h in out]
    lo = min(p[:, 1].min() for p, _ in out)
    if ch.isalpha() and lo < DESC_LIMIT:                # long descenders (q, g): compress below the baseline
        k = DESC_LIMIT / lo
        out = [(np.stack([p[:, 0], np.where(p[:, 1] < 0, p[:, 1] * k, p[:, 1])], 1), h) for p, h in out]
    return out

_cache = {}
def contours_of(ch):
    if ch not in _cache:
        _cache[ch] = _clean(ch)
    return [(p.copy(), h) for p, h in _cache[ch]]

def bbox(cs):
    allp = np.concatenate([p for p, _ in cs])
    return allp[:, 0].min(), allp[:, 1].min(), allp[:, 0].max(), allp[:, 1].max()

def transform(cs, sx=1, sy=1, rot=0, dx=0, dy=0):
    ca, sa = math.cos(rot), math.sin(rot)
    out = []
    for p, h in cs:
        q = p * [sx, sy]
        q = np.stack([q[:, 0] * ca - q[:, 1] * sa, q[:, 0] * sa + q[:, 1] * ca], 1) + [dx, dy]
        out.append((q, h))
    return out

# ---------- outline -> TrueType glyph (smooth quadratic, sharp corners kept on-curve) ----------
def tt_glyph(cs):
    coords, flags, ends = [], [], []
    for p, hole in cs:
        p = p.copy()
        area = 0.5 * np.sum(p[:, 0] * np.roll(p[:, 1], -1) - np.roll(p[:, 0], -1) * p[:, 1])
        if (area > 0) != hole:       # TrueType: outer clockwise (negative area), holes counter-clockwise
            p = p[::-1]
        n = len(p)
        for i in range(n):
            a, b, c = p[i - 1], p[i], p[(i + 1) % n]
            v1, v2 = b - a, c - b
            l1, l2 = np.linalg.norm(v1), np.linalg.norm(v2)
            turn = 0 if l1 == 0 or l2 == 0 else math.degrees(math.acos(np.clip(np.dot(v1, v2) / (l1 * l2), -1, 1)))
            coords.append((int(round(b[0])), int(round(b[1]))))
            flags.append(1 if turn > 55 else 0)
        ends.append(len(coords) - 1)
    g = Glyph()
    g.numberOfContours = len(ends)
    g.coordinates = GlyphCoordinates(coords)
    g.flags = bytearray(flags)
    g.endPtsOfContours = ends
    g.program = ttProgram.Program(); g.program.fromBytecode(b"")
    return g

def empty_glyph():
    g = Glyph(); g.numberOfContours = 0; return g

# ---------- metrics ----------
LOWER = set('abcdefghijklmnopqrstuvwxyzßæçðøþ')
def side(ch):
    if ch in LOWER: return 34
    if ch.isalpha(): return 44
    return 50 if ch.isdigit() else 40

xh = bbox(contours_of('x'))[3]
cap = 700
outlines = {}      # name -> (contours, lsb, rsb)
cmap = {}

def put(name, cs, uni=None, lsb=46, rsb=46):
    outlines[name] = (cs, lsb, rsb)
    if uni is not None:
        for u in (uni if isinstance(uni, (list, tuple)) else [uni]):
            cmap[u] = name

def gname(ch):
    return f"uni{ord(ch):04X}"

ACC = {'`': 'grave', '´': 'acute', '^': 'circumflex', '~': 'tilde', '¨': 'dieresis', '˚': 'ring'}

for ch in G:
    if G[ch]['role'] == 'accent':
        continue
    put(gname(ch), contours_of(ch), ord(ch), side(ch), side(ch))

# Đ also serves as Ð; lowercase-only quirks
cmap[0x00D0] = gname('Đ')

# dotless i: drop the dot contour(s) of i
i_cs = contours_of('i')
dotless = [(p, h) for p, h in i_cs if p[:, 1].min() < xh * 0.55]
put('dotlessi', dotless, 0x0131, side('i'), side('i'))

# accents normalised: centred on x=0, bottom on y=0
acc = {}
for ch, nm in ACC.items():
    cs = contours_of(ch)
    x0, y0, x1, y1 = bbox(cs)
    acc[nm] = transform(cs, dx=-(x0 + x1) / 2, dy=-y0)

def place_accent(nm, base_cs, max_h, gap):
    x0, y0, x1, y1 = bbox(base_cs)
    ab = bbox(acc[nm])
    scale = min(1.0, max_h / max(ab[3] - ab[1], 1))
    return transform(acc[nm], sx=scale, sy=scale, dx=(x0 + x1) / 2, dy=y1 + gap)

COMPOSE = {
    'grave': 'ÀÈÌÒÙàèìòù', 'acute': 'ÁÉÍÓÚÝáéíóúý', 'circumflex': 'ÂÊÎÔÛâêîôû',
    'tilde': 'ÃÑÕãñõ', 'dieresis': 'ÄËÏÖÜäëïöüÿ', 'ring': 'Åå',
}
BASE = {'À':'A','Á':'A','Â':'A','Ã':'A','Ä':'A','Å':'A','È':'E','É':'E','Ê':'E','Ë':'E','Ì':'I','Í':'I','Î':'I','Ï':'I',
        'Ñ':'N','Ò':'O','Ó':'O','Ô':'O','Õ':'O','Ö':'O','Ù':'U','Ú':'U','Û':'U','Ü':'U','Ý':'Y'}
for acc_name, chars in COMPOSE.items():
    for c in chars:
        if c.isupper():
            base = contours_of(BASE[c]); sc, gap = 150, 40
        else:
            b = unicodedata_base = {'à':'a','á':'a','â':'a','ã':'a','ä':'a','å':'a','è':'e','é':'e','ê':'e','ë':'e',
                 'ì':None,'í':None,'î':None,'ï':None,'ñ':'n','ò':'o','ó':'o','ô':'o','õ':'o','ö':'o',
                 'ù':'u','ú':'u','û':'u','ü':'u','ý':'y','ÿ':'y'}[c]
            base = dotless if b is None else contours_of(b)
            sc, gap = 200, 55
        cs = base + place_accent(acc_name, base, sc, gap)
        put(gname(c), cs, ord(c), side(c.lower()), side(c.lower()))

# spacing accents (standalone characters)
for ch, nm, y in (('`', 'grave', xh + 60), ('´', 'acute', xh + 60), ('^', 'circumflex', cap - 120),
                  ('¨', 'dieresis', xh + 60), ('˚', 'ring', xh + 60)):
    ab = bbox(acc[nm]); k = min(1.0, 200 / (ab[3] - ab[1]))
    put(gname(ch), transform(acc[nm], sx=k, sy=k, dy=y), ord(ch), 50, 50)
tb = bbox(acc['tilde'])
put(gname('~'), transform(acc['tilde'], dy=xh * 0.5 - (tb[3] - tb[1]) / 2), ord('~'), 50, 50)
put('acute.cap', [], None)  # placeholder removed below
del outlines['acute.cap']

# derived punctuation
put('quotedblleft', contours_of('"'), [0x201C, 0x201D], 46, 46)
cmap[0x0022] = 'quotedblleft'
del outlines[gname('"')]
put('quoteright', contours_of("'"), [0x2019], 46, 46)
ab = bbox(contours_of("'"))
put('quoteleft', transform(contours_of("'"), rot=math.pi, dx=ab[0] + ab[2], dy=ab[1] + ab[3]), 0x2018, 46, 46)
put('quotesinglbase', contours_of(','), 0x201A, 46, 46)
hb = bbox(contours_of('-'))
for name, uni, f in (('endash', 0x2013, 1.6), ('emdash', 0x2014, 2.6)):
    put(name, transform(contours_of('-'), sx=f, dx=-hb[0] * (f - 1)), uni, 46, 46)
for src, name, uni in (('!', 'exclamdown', 0x00A1), ('?', 'questiondown', 0x00BF)):
    b = bbox(contours_of(src))
    h = b[3] - b[1]
    put(name, transform(transform(contours_of(src), sx=0.75, sy=0.75), rot=math.pi), uni, 46, 46)
    # re-anchor: top of rotated glyph at x-height
    cs = outlines[name][0]
    rb = bbox(cs)
    outlines[name] = (transform(cs, dy=xh - rb[3]), 46, 46)
pb = bbox(contours_of('.'))
put('periodcentered', transform(contours_of('.'), dy=xh * 0.45 - (pb[1] + pb[3]) / 2), 0x00B7, 46, 46)

# ---------- assemble ----------
order = ['.notdef', 'space'] + sorted(outlines)
glyf, hmtx = {}, {}
nd = [(np.array([[60, 0], [60, 700], [440, 700], [440, 0]], float), False),
      (np.array([[110, 50], [390, 50], [390, 650], [110, 650]], float), True)]
glyf['.notdef'] = tt_glyph(nd); hmtx['.notdef'] = (500, 60)
glyf['space'] = empty_glyph(); hmtx['space'] = (270, 0)
cmap[0x20] = 'space'; cmap[0xA0] = 'space'
ymax, ymin = 0, 0
for name in sorted(outlines):
    cs, lsb, rsb = outlines[name]
    x0, y0, x1, y1 = bbox(cs)
    cs = transform(cs, dx=lsb - x0)
    glyf[name] = tt_glyph(cs)
    adv = int(round(x1 - x0 + lsb + rsb))
    hmtx[name] = (adv, int(round(lsb)))
    ymax, ymin = max(ymax, y1), min(ymin, y0)

asc, desc = int(math.ceil(ymax + 15)), int(math.floor(ymin - 15))
print('extremes', round(ymax), round(ymin))
fb = FontBuilder(UPM, isTTF=True)
fb.setupGlyphOrder(order)
fb.setupCharacterMap(cmap)
fb.setupGlyf(glyf)
for name in order:
    glyf_g = fb.font['glyf'][name]
    glyf_g.recalcBounds(fb.font['glyf'])
    hmtx[name] = (hmtx[name][0], getattr(glyf_g, 'xMin', 0) if glyf_g.numberOfContours else 0)
fb.setupHorizontalMetrics(hmtx)
fb.setupHorizontalHeader(ascent=asc, descent=desc, lineGap=0)
fb.setupNameTable({'familyName': 'Umweg Hand', 'styleName': 'Regular', 'uniqueFontIdentifier': 'UmwegHand-Regular-0.1',
                   'fullName': 'Umweg Hand Regular', 'psName': 'UmwegHand-Regular', 'version': 'Version 0.100',
                   'designer': 'Brokoli5191', 'copyright': '(c) 2026 Brokoli5191'})
fb.setupOS2(sTypoAscender=asc, sTypoDescender=desc, sTypoLineGap=0, usWinAscent=asc, usWinDescent=-desc,
            sxHeight=int(round(xh)), sCapHeight=cap, usWeightClass=400, fsType=0, achVendID='UMWG',
            fsSelection=0x40)
fb.setupPost()
fb.setupDummyDSIG = None
fb.save('UmwegHand-Regular.ttf')
print('glyphs', len(order), 'cmap', len(cmap), 'asc', asc, 'desc', desc, 'xh', round(xh))
