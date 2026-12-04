"""Extract handwritten glyph outlines from the scan -> glyphs.json (font units, y up, baseline 0)."""
import cv2, numpy as np, json, math

im = cv2.imread('scan.jpg', cv2.IMREAD_GRAYSCALE)
X0, Y0 = 90, 330
crop = im[Y0:1450, X0:1655].copy().astype(np.float32)
bw = cv2.imread('bw.png', 0)
merge = cv2.dilate(bw, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 13)))
n, lab, st, _ = cv2.connectedComponentsWithStats(merge, 8)
boxes = json.load(open('clusters.json'))
bid = {}
for i in range(1, n):
    b = list(map(int, st[i][:4]))
    if b in boxes:
        bid[boxes.index(b)] = i

UP = 8          # upscale factor
CAP = 700       # target cap height (units)

# char -> (cluster ids, row, role, options)
M = {}
def m(ch, ids, row, role='', **o): M[ch] = (ids if isinstance(ids, list) else [ids], row, role, o)
for ch, c, role in [('A',0,'cap'),('a',6,'x'),('B',2,'cap'),('b',11,'x'),('C',13,'cap'),('c',19,'x'),('D',15,'cap'),('d',16,'x'),
                    ('E',14,'cap'),('e',17,'x'),('F',7,''),('f',12,''),('G',10,'cap'),('g',18,''),('H',8,'cap'),('h',9,'x'),
                    ('I',4,'cap'),('i',5,'')]:
    m(ch, c, 1, role)
m('J', 1, 1, '', part='J'); m('j', 1, 1, '', part='j')
for ch, c, role in [('K',20,'cap'),('k',21,'x'),('L',22,'cap'),('l',28,'x'),('M',30,'cap'),('m',38,'x'),('N',27,'cap'),('n',34,'x'),
                    ('O',32,'cap'),('o',39,'x'),('P',29,'cap'),('p',36,''),('Q',33,''),('q',40,''),('R',31,'cap'),('r',35,'x'),
                    ('S',24,'cap'),('s',37,'x')]:
    m(ch, c, 2, role)
for ch, c, role in [('T',41,'cap'),('t',43,'x'),('U',42,'cap'),('u',50,'x'),('V',46,'cap'),('v',52,'x'),('W',47,'cap'),('w',51,'x'),
                    ('X',45,'cap'),('x',53,'x'),('Y',44,'cap'),('y',54,''),('Z',48,'cap'),('z',55,'x')]:
    m(ch, c, 3, role)
for ch, c, role in [('.',64,'base'),(';',65,''),(',',66,''),(':',62,'base'),('"',56,''),('„',[67,68],''),('?',58,'base'),
                    ('!',[57,70],'base'),('/',61,''),('-',69,''),('(',60,''),(')',63,''),("'",59,'')]:
    m(ch, c, 4, role, fill=ch in '.;,:"„?!\'')
for ch, c in [('`',76),('´',74),('^',73),('~',75),('¨',[78,79]),('˚',77)]:
    m(ch, c, 6, 'accent', fill=ch == '¨')
for ch, c, role in [('Æ',83,'cap'),('Đ',82,'cap'),('Ø',72,''),('Þ',80,'cap'),('Ç',81,'')]:
    m(ch, c, 6, role)
for ch, c, role in [('ß',86,''),('ẞ',84,'cap'),('æ',88,'x'),('ç',89,''),('ð',85,'x'),('ø',87,''),('þ',90,'')]:
    m(ch, c, 7, role)
M['i'][3]['fill'] = True; M['j'] = (M['j'][0], 1, '', {'part': 'j', 'fill': True})

def glyph_mask(ch):
    ids, row, role, o = M[ch]
    mk = np.zeros(lab.shape, np.uint8)
    for c in ids:
        mk[lab == bid[c]] = 255
    x, y, w, h = cv2.boundingRect(mk)
    if o.get('part'):
        sub = mk[y:y+h, x:x+w]
        yy, xx = np.mgrid[0:h, 0:w]
        isj = (xx >= 52) | (yy >= 75)
        sub[(isj if o['part'] == 'J' else ~isj)] = 0
    return mk

def darkness(mk):
    x, y, w, h = cv2.boundingRect(mk)
    pad = 4
    x0, y0 = max(x - pad, 0), max(y - pad, 0)
    x1, y1 = min(x + w + pad, crop.shape[1]), min(y + h + pad, crop.shape[0])
    g = crop[y0:y1, x0:x1]
    m_ = mk[y0:y1, x0:x1] > 0
    bg = np.percentile(g[~(bw[y0:y1, x0:x1] > 0)], 60)
    ink = np.percentile(g[m_], 4) if m_.any() else 0
    d = np.clip((bg - g) / max(bg - ink, 1), 0, 1)
    d[~m_] = 0
    return d, (x0, y0)

def trace(ch):
    mk = glyph_mask(ch)
    d, (ox, oy) = darkness(mk)
    if ch == 'F':   # trim the long free-floating top stroke and attach it to the stem
        h, w = d.shape
        yy, xx = np.mgrid[0:h, 0:w]
        d[(xx < 38) & (yy < 46)] = 0
        d[(xx > 84)] = 0
        d[(xx > 74) & (yy > 50)] = 0
        cv2.line(d, (42, 33), (42, 40), 0.9, 2)
    big = cv2.resize(d, None, fx=UP, fy=UP, interpolation=cv2.INTER_CUBIC)
    big = cv2.GaussianBlur(big, (0, 0), UP * 0.45)
    b = (big > 0.30).astype(np.uint8) * 255
    b = cv2.morphologyEx(b, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (UP + 3, UP + 3)))
    if M[ch][3].get('fill'):
        cs, hi = cv2.findContours(b, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_SIMPLE)
        for i, c in enumerate(cs):
            if hi[0][i][3] != -1 and cv2.contourArea(c) < (4.5 * UP) ** 2:
                cv2.drawContours(b, [c], -1, 255, -1)
    cs, hi = cv2.findContours(b, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    out = []
    for i, c in enumerate(cs):
        if abs(cv2.contourArea(c)) < (1.3 * UP) ** 2:
            continue
        c = cv2.approxPolyDP(c, UP * 0.18, True).reshape(-1, 2).astype(float)
        if len(c) < 3:
            continue
        pts = c / UP + [ox, oy]          # back to crop pixel coords (float)
        out.append({'hole': bool(hi[0][i][3] != -1), 'pts': pts.tolist()})
    return out, mk

raw = {ch: trace(ch) for ch in M}

# ---- per-row baseline (line fit) and scale ----
rows = {}
for ch, (ids, row, role, o) in M.items():
    rows.setdefault(row, []).append(ch)
def bounds(ch):
    pts = np.concatenate([np.array(c['pts']) for c in raw[ch][0]])
    return pts[:, 0].min(), pts[:, 1].min(), pts[:, 0].max(), pts[:, 1].max()
row_info = {}
for row, chars in rows.items():
    refs = [c for c in chars if M[c][2] in ('cap', 'x', 'base')]
    xs = [(bounds(c)[0] + bounds(c)[2]) / 2 for c in refs]
    ys = [bounds(c)[3] for c in refs]
    if len(refs) >= 3:
        mm, cc = np.polyfit(xs, ys, 1)
        # robust: refit without the worst outlier
        res = np.abs(np.array(ys) - (mm * np.array(xs) + cc))
        keep = res < max(np.median(res) * 3, 1.5)
        mm, cc = np.polyfit(np.array(xs)[keep], np.array(ys)[keep], 1)
    else:
        mm, cc = 0.0, float(np.median(ys))
    caps = [c for c in chars if M[c][2] == 'cap']
    capw = [bounds(c)[3] - bounds(c)[1] for c in caps]
    row_info[row] = {'m': mm, 'c': cc, 'cap': float(np.median(capw)) if capw else None}
ref_cap = float(np.median([row_info[r]['cap'] for r in (1, 2, 3)]))
row_info[4]['cap'] = ref_cap
for r in row_info:
    row_info[r]['scale'] = CAP / row_info[r]['cap']
print({r: {k: round(v, 3) for k, v in i.items()} for r, i in row_info.items()})

def own_base(ch):
    return bounds(ch)[3]
def interp_base(ch):
    row = M[ch][1]
    refs = sorted(((bounds(c)[0] + bounds(c)[2]) / 2, own_base(c)) for c in rows[row] if M[c][2] in ('cap', 'x', 'base'))
    gx = (bounds(ch)[0] + bounds(ch)[2]) / 2
    left = [r for r in refs if r[0] <= gx]
    right = [r for r in refs if r[0] > gx]
    if left and right:
        (xa, ya), (xb, yb) = left[-1], right[0]
        return ya + (yb - ya) * (gx - xa) / (xb - xa)
    return (left or right)[-1 if left else 0][1]

glyphs = {}
for ch, (contours, mk) in raw.items():
    ri = row_info[M[ch][1]]
    x0, _, x1, _ = bounds(ch)
    gx = (x0 + x1) / 2
    gy = own_base(ch) if M[ch][2] in ('cap', 'x', 'base') else interp_base(ch)
    cs = []
    for c in contours:
        p = (np.array(c['pts']) - [gx, gy]) * ri['scale']
        p[:, 1] = -p[:, 1]           # y up, baseline 0
        cs.append({'hole': c['hole'], 'pts': p.round(1).tolist()})
    glyphs[ch] = {'contours': cs, 'role': M[ch][2]}
json.dump(glyphs, open('glyphs.json', 'w'))
print(len(glyphs), 'glyphs')
