"""Second scan: digits and symbols -> glyphs2.json (same conventions as extract.py)."""
import cv2, numpy as np, json
im = cv2.imread('scan2.jpg', cv2.IMREAD_GRAYSCALE)
X0, Y0 = 40, 90
crop = im[Y0:280, X0:2150].copy().astype(np.float32)
bw = cv2.imread('bw2.png', 0)
merge = cv2.dilate(bw, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (7, 21)))
n, lab, st, _ = cv2.connectedComponentsWithStats(merge, 8)
boxes = json.load(open('clusters2.json'))
bid = {boxes.index(list(map(int, st[i][:4]))): i for i in range(1, n) if list(map(int, st[i][:4])) in boxes}
CHARS = "0123456789&%+€@#*"
UP = 6
DIGIT_H = 690

def trace(k):
    mk = (lab == bid[k]).astype(np.uint8) * 255
    x, y, w, h = cv2.boundingRect(mk)
    pad = 5
    x0, y0, x1, y1 = max(x - pad, 0), max(y - pad, 0), min(x + w + pad, crop.shape[1]), min(y + h + pad, crop.shape[0])
    g = crop[y0:y1, x0:x1]; m_ = mk[y0:y1, x0:x1] > 0
    bg = np.percentile(g[~(bw[y0:y1, x0:x1] > 0)], 60); ink = np.percentile(g[m_], 4)
    d = np.clip((bg - g) / max(bg - ink, 1), 0, 1); d[~m_] = 0
    big = cv2.resize(d, None, fx=UP, fy=UP, interpolation=cv2.INTER_CUBIC)
    big = cv2.GaussianBlur(big, (0, 0), UP * 0.45)
    b = (big > 0.32).astype(np.uint8) * 255
    b = cv2.morphologyEx(b, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (UP + 3, UP + 3)))
    cs, hi = cv2.findContours(b, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    out = []
    for i, c in enumerate(cs):
        if abs(cv2.contourArea(c)) < (1.6 * UP) ** 2:
            continue
        c = cv2.approxPolyDP(c, UP * 0.2, True).reshape(-1, 2).astype(float)
        if len(c) >= 3:
            out.append({'hole': bool(hi[0][i][3] != -1), 'pts': (c / UP + [x0, y0]).tolist()})
    return out

raw = {ch: trace(k) for k, ch in enumerate(CHARS)}
def bb(ch):
    p = np.concatenate([np.array(c['pts']) for c in raw[ch]]); return p.min(0), p.max(0)
digits = "0123456789"
scale = DIGIT_H / np.median([bb(c)[1][1] - bb(c)[0][1] for c in digits])
base = np.median([bb(c)[1][1] for c in digits])     # common baseline for symbols placed by height
glyphs = {}
for ch in CHARS:
    lo, hi_ = bb(ch)
    gx = (lo[0] + hi_[0]) / 2
    if ch in digits + "&%€@#":
        gy = hi_[1]                                   # sits on its own bottom
        yoff = 0
    elif ch == '+':
        gy, yoff = (lo[1] + hi_[1]) / 2, 330          # centred on math axis
    else:  # '*': top at cap height
        gy, yoff = lo[1], 700
    cs = []
    for c in raw[ch]:
        p = (np.array(c['pts']) - [gx, gy]) * scale
        p[:, 1] = -p[:, 1] + yoff
        cs.append({'hole': c['hole'], 'pts': p.round(1).tolist()})
    glyphs[ch] = {'contours': cs, 'role': 'digit' if ch in digits else ''}
json.dump(glyphs, open('glyphs2.json', 'w'))
print('scale', round(scale, 2), {c: [round(v) for v in (bb(c)[1] - bb(c)[0]) * scale] for c in CHARS})
