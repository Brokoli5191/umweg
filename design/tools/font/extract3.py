"""Third source: the owner's photo font/source/scan3.jpg (digits, symbols, accent marks) -> font/source/glyphs3.json.

Same conventions as extract.py (font units, y up, baseline 0). The photo needs more care than
the two scans: squared paper, hand shadows, characters only 25-60 px tall, and a pen about twice
as heavy relative to the letters. Steps per character:

1. divide by a heavily blurred copy of the photo: removes the shadows and the paper tint;
2. darkness map; the grey grid lines are measured around the character (median darkness of each
   pixel row and column, ink excluded) and subtracted, stray specks are dropped;
3. faint strokes are lifted to full darkness (divided by the local maximum), so a stroke that
   ran light stays connected;
4. upscale 8x, blur, threshold: a smooth outline at sub-pixel precision;
5. bring the stroke to the font's weight: the outline is offset inwards (or outwards) until the
   stroke width (2 x area / perimeter) is STROKE font units at the glyph's final size; then the
   outline is traced like the scans.

Each character has a target size in font units and a placement; the scale is per character, from
its own ink box, so the photo's slight perspective does not matter. Dots (the ellipsis) are not
thinned.
Run:  python3 extract3.py [--debug DIR]
"""
import json, sys
from pathlib import Path
import cv2
import numpy as np

HERE = Path(__file__).resolve().parent
SOURCE = HERE.parent.parent / 'font' / 'source'
PHOTO = SOURCE / 'scan3.jpg'
OUT = SOURCE / 'glyphs3.json'

UP = 8            # upscale factor
STROKE = 37       # target stroke width in font units: median 2 x area / perimeter of the scanned letters
PAPER = 0.98      # normalized intensity of paper (1.0 = paper; grid lines 0.81..0.90)
INK = 0.40        # normalized intensity of full ink

# name -> photo box (x0, y0, x1, y1), size, placement, options
#   size:  ('h', units) ink height, ('w', units) ink width
#   place: ('base', y) bottom at y; ('top', y) top at y; ('mid', y) centre at y
#   options: 'dots' = keep the blobs as they are (no stroke weight change);
#            'bridge' = close short breaks in a vertical stroke (the pen skipped near the foot of |)
C = {
    # row 1: digits, all the same height (used only by refine.py --photo-digits: at the photo's
    # resolution the loops of 8 and 9 fill in)
    '1': ((160, 548, 187, 592), ('h', 690), ('base', 0)),
    '2': ((202, 547, 237, 596), ('h', 690), ('base', 0)),
    '3': ((246, 549, 276, 588), ('h', 690), ('base', 0)),
    '4': ((292, 551, 320, 592), ('h', 690), ('base', 0)),
    '5': ((333, 552, 366, 583), ('h', 690), ('base', 0)),
    '6': ((374, 550, 404, 588), ('h', 690), ('base', 0)),
    '7': ((421, 551, 457, 590), ('h', 690), ('base', 0)),
    '8': ((457, 548, 494, 590), ('h', 690), ('base', 0)),
    '9': ((499, 551, 529, 588), ('h', 690), ('base', 0)),
    '0': ((544, 550, 577, 591), ('h', 690), ('base', 0)),
    # row 2: symbols
    '…': ((154, 735, 199, 754), ('w', 560), ('base', 0), 'dots'),   # traced, unused: refine.py sets three periods
    '©': ((222, 709, 288, 766), ('h', 720), ('base', -10)),
    '°': ((332, 706, 365, 733), ('h', 230), ('top', 700)),
    '×': ((411, 715, 447, 755), ('h', 330), ('mid', 300)),
    '«': ((497, 718, 533, 756), ('h', 300), ('mid', 200)),
    '»': ((543, 722, 575, 759), ('h', 300), ('mid', 200)),
    '§': ((620, 708, 660, 769), ('h', 820), ('base', -110)),
    '$': ((708, 701, 738, 771), ('h', 900), ('base', -100)),
    '<': ((796, 720, 827, 751), ('h', 400), ('mid', 300)),
    '>': ((876, 723, 909, 750), ('h', 400), ('mid', 300)),
    '[': ((966, 710, 1000, 771), ('h', 900), ('base', -180)),
    ']': ((1048, 710, 1093, 769), ('h', 900), ('base', -180)),
    '|': ((1151, 711, 1168, 766), ('h', 1000), ('base', -230), 'bridge'),
    # rows 3 and 4: accent marks drawn alone (the examples beside them show the placement);
    # refine.py scales and places them
    'macron': ((365, 855, 405, 869), ('w', 260), ('base', 0)),
    'breve': ((497, 847, 534, 870), ('w', 250), ('base', 0)),
    'ogonek': ((673, 874, 700, 903), ('h', 230), ('base', 0)),
    'caron': ((435, 1004, 475, 1040), ('w', 250), ('base', 0)),
    'comma': ((588, 991, 609, 1029), ('h', 230), ('base', 0)),
    'bar': ((703, 1020, 744, 1035), ('w', 250), ('base', 0)),
    'tilde': ((836, 977, 878, 1002), ('w', 300), ('base', 0)),
    'dblacute': ((962, 976, 997, 1013), ('h', 200), ('base', 0)),
    'dot': ((906, 845, 929, 870), ('h', 110), ('base', 0), 'dots'),   # traced, unused: the dieresis dot is rounder
}
MARGIN = 24       # px around a box used to measure the grid lines


def normalized(gray):
    """Paper = 1.0: divide by a large median of the photo (shadows, tint)."""
    small = cv2.resize(gray, None, fx=0.25, fy=0.25, interpolation=cv2.INTER_AREA)
    bg = cv2.medianBlur(small, 31).astype(np.float32)
    bg = cv2.resize(bg, (gray.shape[1], gray.shape[0]), interpolation=cv2.INTER_CUBIC)
    return np.clip(gray.astype(np.float32) / np.maximum(bg, 1), 0, 1.2)


def darkness(n, box):
    """Darkness (0 paper .. 1 ink) of the box, grid lines subtracted, limited to the character's ink."""
    x0, y0, x1, y1 = box
    X0, Y0 = x0 - MARGIN, y0 - MARGIN
    d0 = np.clip((PAPER - n[Y0:y1 + MARGIN, X0:x1 + MARGIN]) / (PAPER - INK), 0, 1)
    light = d0 < 0.5
    rows = np.array([np.median(r[m]) if m.sum() > 10 else 0 for r, m in zip(d0, light)])
    cols = np.array([np.median(c[m]) if m.sum() > 10 else 0 for c, m in zip(d0.T, light.T)])
    grid = np.maximum(rows[:, None], cols[None, :])
    d = np.clip(d0 - 1.3 * grid - 0.05, 0, 1)
    d = d[MARGIN:-MARGIN, MARGIN:-MARGIN]
    # the character's ink: components of the thresholded darkness, specks dropped
    num, lab, st, _ = cv2.connectedComponentsWithStats((d > 0.3).astype(np.uint8), 8)
    keep = np.zeros(d.shape, np.uint8)
    for i in range(1, num):
        if st[i][4] >= 12:
            keep[lab == i] = 1
    keep = cv2.dilate(keep, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5)))
    d = d * keep
    # lift faint strokes: divide by the local maximum (strokes are 3-6 px wide)
    local = cv2.dilate(d, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (9, 9)))
    return np.clip(d / np.clip(local, 0.55, 1), 0, 1)


def weight(b):
    """Stroke width in px of a binary image: 2 x area / perimeter."""
    cs, _ = cv2.findContours(b.astype(np.uint8), cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    per = sum(cv2.arcLength(c, True) for c in cs)
    return 2 * float(b.sum()) / max(per, 1)


def offset(b, delta):
    """Move the outline of binary b by delta px (positive: inwards), then smooth it."""
    if abs(delta) < 0.5:
        return b
    if delta > 0:
        b = (cv2.distanceTransform(b, cv2.DIST_L2, 5) > delta).astype(np.uint8)
    else:
        b = ((b > 0) | (cv2.distanceTransform(1 - b, cv2.DIST_L2, 5) <= -delta)).astype(np.uint8)
    return (cv2.GaussianBlur(b.astype(np.float32), (0, 0), UP * 0.3) > 0.5).astype(np.uint8)


def trace(n, name, debug=None):
    box, size, place, *opts = C[name]
    d = np.pad(darkness(n, box), 4)
    big = cv2.resize(d, None, fx=UP, fy=UP, interpolation=cv2.INTER_CUBIC)
    big = cv2.GaussianBlur(big, (0, 0), UP * 0.45)
    b = (big > 0.40).astype(np.uint8)
    b = cv2.morphologyEx(b, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (UP + 3, UP + 3)))
    if 'bridge' in opts:
        b = cv2.morphologyEx(b, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_RECT, (3, 5 * UP)))
    ys, xs = np.nonzero(b)
    ink_w, ink_h = xs.max() - xs.min() + 1, ys.max() - ys.min() + 1
    kind, units = size
    upx = units / (ink_h if kind == 'h' else ink_w)        # font units per hi-res px
    w_px = weight(b)
    goal = STROKE / upx
    delta = 0.0
    if 'dots' not in opts:            # 2A/P reads a ragged outline thin: correct it from the result
        delta = (w_px - goal) / 2
        for _ in range(3):
            delta += (weight(offset(b, delta)) - goal) / 2
    b = offset(b, delta)
    cs, hi = cv2.findContours(b * 255, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    out = []
    for i, c in enumerate(cs):
        if abs(cv2.contourArea(c)) < (1.2 * UP) ** 2:
            continue
        c = cv2.approxPolyDP(c, UP * 0.16, True).reshape(-1, 2).astype(float)
        if len(c) >= 3:
            out.append({'hole': bool(hi[0][i][3] != -1), 'pts': c})
    allp = np.concatenate([c['pts'] for c in out])
    lo, hi_ = allp.min(0), allp.max(0)
    where, yv = place
    gy = {'base': hi_[1], 'top': lo[1], 'mid': (lo[1] + hi_[1]) / 2}[where]
    gx = (lo[0] + hi_[0]) / 2
    contours = []
    for c in out:
        p = (c['pts'] - [gx, gy]) * upx
        p[:, 1] = yv - p[:, 1]
        contours.append({'hole': c['hole'], 'pts': p.round(1).tolist()})
    info = {'ink_px': f"{ink_w / UP:.0f}x{ink_h / UP:.0f}", 'stroke_px': round(w_px / UP, 1),
            'units_per_px': round(upx * UP, 1), 'offset_units': round(delta * upx, 1),
            'stroke_units': round(weight(b) * upx, 1)}
    if debug:
        vis = cv2.cvtColor((255 - big * 255).clip(0, 255).astype(np.uint8), cv2.COLOR_GRAY2BGR)
        for c in out:
            cv2.polylines(vis, [c['pts'].astype(np.int32)], True, (0, 0, 255), 2)
        cv2.imwrite(str(Path(debug) / f"x3_{name if len(name) > 1 else '%04X' % ord(name)}.png"), vis)
    return contours, info


def main():
    debug = sys.argv[sys.argv.index('--debug') + 1] if '--debug' in sys.argv else None
    n = normalized(cv2.imread(str(PHOTO), cv2.IMREAD_GRAYSCALE))
    glyphs = {}
    for name in C:
        contours, info = trace(n, name, debug)
        role = 'digit' if name.isdigit() else ('mark' if len(name) > 1 else 'symbol')
        glyphs[name] = {'contours': contours, 'role': role}
        print(name, info)
    OUT.write_text(json.dumps(glyphs))
    print(len(glyphs), 'glyphs ->', OUT.name)


if __name__ == '__main__':
    main()
