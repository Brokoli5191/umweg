"""Glyph source definitions for Umweg. Strokes are authored here; outline_svg.py turns them into fill-only SVGs.
Coordinates are in the glyph's own viewBox (24, 32 or 108). White elements are knockouts (gaps)."""
import math

PEN = "#2236C4"

def fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s

def pt(p):
    return f"{fmt(p[0])} {fmt(p[1])}"

def cubic_path(segs):
    d = f"M {pt(segs[0][0])}"
    for p0, c1, c2, p3 in segs:
        d += f" C {pt(c1)} {pt(c2)} {pt(p3)}"
    return d

def arrowhead(tip, direction, arm=4.0, angle=40):
    dx, dy = direction
    n = math.hypot(dx, dy); dx, dy = dx / n, dy / n
    out = []
    for s in (1, -1):
        a = math.radians(180 + s * angle)
        rx = dx * math.cos(a) - dy * math.sin(a)
        ry = dx * math.sin(a) + dy * math.cos(a)
        out.append((tip[0] + rx * arm, tip[1] + ry * arm))
    return f"M {pt(out[0])} L {pt(tip)} L {pt(out[1])}"

def stem_arrow(segs, mirror=False, size=24, arm=4.0):
    if mirror:
        segs = [tuple((size - x, y) for x, y in seg) for seg in segs]
    p3, c2 = segs[-1][3], segs[-1][2]
    direction = (p3[0] - c2[0], p3[1] - c2[1])
    return f'<path d="{cubic_path(segs)}"/><path d="{arrowhead(p3, direction, arm)}"/>'

def mirror_path(segs, size=24):
    return [tuple((size - x, y) for x, y in seg) for seg in segs]

# lower wave shared by all turn arrows (24 grid)
WAVE = ((12, 21), (9.7, 19.5), (9.6, 17.2), (12, 15.5))

def tree_path(cx, top, crown_bottom, half_w, trunk_bottom, trunk_hw=1.5, flare=2.0):
    """Cloud-crown tree as one open stroke (trunk-left -> crown -> trunk-right)."""
    def m(u, v):
        return (cx + u * half_w, top + v * (crown_bottom - top))
    # crown lobes, normalized: u in [-1,1], v in [0,1] (0 = control-point top)
    L = [(-0.5, 1.0), (-0.85, 1.0, -1.0, 0.786, -0.85, 0.607), (-0.95, 0.357, -0.65, 0.143, -0.35, 0.214),
         (-0.25, 0.0, 0.25, 0.0, 0.35, 0.214), (0.65, 0.143, 0.95, 0.357, 0.85, 0.607),
         (1.0, 0.786, 0.85, 1.0, 0.5, 1.0)]
    tl, tr = cx - trunk_hw, cx + trunk_hw
    cb = crown_bottom
    d = f"M {pt((tl - flare, trunk_bottom))} Q {pt((tl, trunk_bottom - 0.5))} {pt((tl, trunk_bottom - 2.2))}"
    d += f" L {pt((tl, cb + 0.9))} Q {pt((tl, cb))} {pt((tl - 1.0, cb))} L {pt(m(*L[0]))}"
    for seg in L[1:]:
        d += f" C {pt(m(seg[0], seg[1]))} {pt(m(seg[2], seg[3]))} {pt(m(seg[4], seg[5]))}"
    d += f" L {pt((tr + 1.0, cb))} Q {pt((tr, cb))} {pt((tr, cb + 0.9))} L {pt((tr, trunk_bottom - 2.2))}"
    d += f" Q {pt((tr, trunk_bottom - 0.5))} {pt((tr + flare, trunk_bottom))}"
    return d

def nav_arrow(cx, top, h, w):
    """Rounded navigation arrow pointing up, outline."""
    b = top + h
    notch = top + h * 0.8
    hw = w / 2
    return (f"M {pt((cx, top))} C {pt((cx + hw*0.35, top + h*0.28))} {pt((cx + hw*0.7, top + h*0.6))} {pt((cx + hw*0.95, b - h*0.06))}"
            f" C {pt((cx + hw*1.02, b + h*0.02))} {pt((cx + hw*0.88, b + h*0.05))} {pt((cx + hw*0.78, b))}"
            f" L {pt((cx, notch))} L {pt((cx - hw*0.78, b))}"
            f" C {pt((cx - hw*0.88, b + h*0.05))} {pt((cx - hw*1.02, b + h*0.02))} {pt((cx - hw*0.95, b - h*0.06))}"
            f" C {pt((cx - hw*0.7, top + h*0.6))} {pt((cx - hw*0.35, top + h*0.28))} {pt((cx, top))} Z")

def gear(cx, cy, r_out, r_in, teeth=6, tooth_frac=0.42):
    pts = []
    step = 2 * math.pi / teeth
    for i in range(teeth):
        a0 = i * step - math.pi / 2
        half = step * tooth_frac / 2
        # tooth slightly narrower at the tip
        for a, r in ((a0 - half, r_in), (a0 - half * 0.72, r_out), (a0 + half * 0.72, r_out), (a0 + half, r_in)):
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    d = f"M {pt(pts[0])}"
    for i in range(1, len(pts)):
        if i % 4 == 0:  # arc along inner circle between teeth
            d += f" A {fmt(r_in)} {fmt(r_in)} 0 0 1 {pt(pts[i])}"
        else:
            d += f" L {pt(pts[i])}"
    d += f" A {fmt(r_in)} {fmt(r_in)} 0 0 1 {pt(pts[0])} Z"
    return d

def spiral(cx, cy, r0, r1, turns, start_angle, ccw=True, n=120):
    pts = []
    for i in range(n + 1):
        t = i / n
        a = start_angle + (-1 if ccw else 1) * t * turns * 2 * math.pi
        r = r0 + (r1 - r0) * t
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts

def polyline(pts):
    return "M " + " L ".join(pt(p) for p in pts)

def ui_spiral_glyph(size, cx, cy, r0, r1, turns, tail):
    pts = spiral(cx, cy, r0, r1, turns, start_angle=math.radians(-20))
    end, prev = pts[-1], pts[-2]
    d = polyline(pts)
    d += f" C {pt(tail[0])} {pt(tail[1])} {pt(tail[2])}"
    return d

G = {}   # name -> (viewbox, stroke width, inner markup)

def add(name, vb, w, body):
    G[name] = (vb, w, body)

KO = 'stroke="#fff"'   # knockout helper attr
W32, W24 = 2.2, 2.0

# ---------- categories (32) ----------
palette = ("M 14 11.5 C 20 11.5 25 14.5 25 18.5 C 25 21 23.2 22 21.5 21.6 C 19.8 21.2 18.6 22.3 19 24 "
           "C 19.4 26 17.5 27.5 14 27.5 C 7.9 27.5 3 24 3 19.5 C 3 15 7.9 11.5 14 11.5 Z")
add("cat_art", 32, W32, f'''
<path d="{palette}"/>
<g fill="#000" stroke="none"><circle cx="7.6" cy="19.6" r="1.55"/><circle cx="10.4" cy="15.6" r="1.55"/>
<circle cx="15" cy="15.1" r="1.55"/><circle cx="9.2" cy="23.8" r="1.55"/></g>
<path d="M 20.2 15.8 L 28.6 5.4" {KO} stroke-width="{W32+2.6}"/>
<path d="M 20.2 15.8 L 28.6 5.4"/>
<path d="M 20.9 14.9 C 19.3 15.4 16.8 17.3 15.9 20.2 C 18.8 19.6 20.6 17.9 21.4 16.2 Z" fill="#000" stroke-width="1.4"/>
''')

add("cat_tree", 32, W32, f'<path d="{tree_path(16, 3.6, 18, 10, 28.6)}"/>')

add("cat_historic", 32, W32, '''
<path d="M 6.5 5.5 L 25.5 5.5"/>
<circle cx="9.8" cy="9.4" r="2.3"/><circle cx="22.2" cy="9.4" r="2.3"/>
<g fill="#000" stroke="none"><circle cx="9.8" cy="9.4" r="0.8"/><circle cx="22.2" cy="9.4" r="0.8"/></g>
<path d="M 9.8 11.7 L 22.2 11.7"/>
<path d="M 11.6 11.7 L 11.6 24.4 M 20.4 11.7 L 20.4 24.4"/>
<path d="M 14.6 14.4 L 14.6 21.8 M 17.4 14.4 L 17.4 21.8"/>
<path d="M 9.6 24.4 L 22.4 24.4"/>
<path d="M 5.5 28 L 26.5 28"/>
''')

add("cat_curiosity", 32, W32, f'''
<ellipse cx="18.4" cy="16.4" rx="10" ry="9"/>
<circle cx="13.2" cy="13.8" r="4.1" fill="#fff" {KO} stroke-width="{W32+2.6}"/>
<path d="M 10.3 16.7 L 4.4 22.6" {KO} stroke-width="{W32+2.6}"/>
<circle cx="13.2" cy="13.8" r="4.1"/>
<path d="M 10.3 16.7 L 4.4 22.6"/>
<g fill="#000" stroke="none"><circle cx="13.6" cy="13.6" r="1.35"/><circle cx="22.4" cy="13.6" r="1.35"/></g>
<path d="M 15.6 20.6 C 17.6 22.9 21 22.9 23.2 20.2"/>
''')

add("cat_fountain", 32, W32, '''
<path d="M 4.8 16 L 27.2 16 C 27.2 21.2 22.4 23.4 16 23.4 C 9.6 23.4 4.8 21.2 4.8 16 Z"/>
<path d="M 14.4 23.4 L 14.4 25.4 Q 14.4 28.2 11 28.2 L 21 28.2 Q 17.6 28.2 17.6 25.4 L 17.6 23.4"/>
<path d="M 16 13.2 L 16 4.6"/>
<path d="M 16 7.4 C 12.4 5 8.6 7.2 8.6 11.8"/>
<path d="M 16 7.4 C 19.6 5 23.4 7.2 23.4 11.8"/>
''')

add("cat_park", 32, W32, f'''
<path d="{tree_path(9.6, 8.2, 19.4, 6.2, 28.2, trunk_hw=1.3, flare=1.6)}"/>
<path d="M 20.4 13.2 L 27.8 13.2 M 20.4 16.8 L 27.8 16.8"/>
<path d="M 18.9 20.8 L 28.9 20.8"/>
<path d="M 20.4 13.2 L 20.4 27.6 M 27.8 13.2 L 27.8 27.6"/>
''')

def star(cx, cy, R, r, n=5):
    pts = []
    for i in range(2 * n):
        a = -math.pi / 2 + i * math.pi / n
        rr = R if i % 2 == 0 else r
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    return "M " + " L ".join(pt(p) for p in pts) + " Z"

rays = ""
for i in range(5):
    a = -math.pi / 2 + math.pi / 5 + i * 2 * math.pi / 5
    p1 = (16 + 10.5 * math.cos(a), 16.6 + 10.5 * math.sin(a))
    p2 = (16 + 12.4 * math.cos(a), 16.6 + 12.4 * math.sin(a))
    rays += f" M {pt(p1)} L {pt(p2)}"
add("cat_notable", 32, W32, f'<path d="{star(16, 16.6, 8.6, 3.9)}"/><path d="{rays.strip()}"/>')

# ---------- markers ----------
add("marker_position", 32, W32, f'<path d="{nav_arrow(16, 4.5, 21.5, 19)}"/>')
add("marker_start", 32, W32, f'<circle cx="16" cy="16" r="12.6"/><path d="{nav_arrow(16, 9.6, 11.6, 10.6)}"/>')

flag = ("M 11 5.2 C 14.8 3.6 18.2 6.6 22 5.2 C 23.2 4.8 24.2 4.6 25.4 4.8 L 25.4 15 "
        "C 24.2 14.8 23.2 15 22 15.4 C 18.2 16.8 14.8 13.8 11 15.4 Z")
cells = ""
cw, ch = 14.4 / 4, 11.6 / 3
for row in range(3):
    for col in range(4):
        if (row + col) % 2 == 0:
            cells += f'<rect x="{fmt(11 + col*cw)}" y="{fmt(3.6 + row*ch)}" width="{fmt(cw)}" height="{fmt(ch)}"/>'
add("marker_destination", 32, W32, f'''
<defs><clipPath id="f"><path d="{flag}"/></clipPath></defs>
<g clip-path="url(#f)" fill="#000" stroke="none">{cells}</g>
<path d="{flag}"/>
<path d="M 11 5.2 L 11 24.6"/>
<circle cx="11" cy="26.8" r="2.2"/>
''')

add("marker_rail_stop", 16, 0, '<circle cx="8" cy="8" r="3.6" fill="#000" stroke="none"/>')

# ---------- maneuvers (24) ----------
add("turn_straight", 24, W24, stem_arrow([WAVE,
    ((12, 15.5), (14.4, 13.8), (14.4, 11.2), (12, 9.5)),
    ((12, 9.5), (10.6, 8.5), (12, 6), (12, 3.6))]))

SL = [WAVE, ((12, 15.5), (14.4, 13.8), (14.2, 10.6), (11.2, 8.4)), ((11.2, 8.4), (9.7, 7.3), (8.4, 6), (7, 4.2))]
LT = [WAVE, ((12, 15.5), (14.4, 13.7), (14.2, 10.4), (11.6, 8.8)), ((11.6, 8.8), (9.8, 7.7), (7.6, 8.1), (4.2, 8.1))]
SH = [WAVE, ((12, 15.5), (14.4, 13.8), (14.4, 11.2), (12, 9.5)), ((12, 9.5), (12, 8.6), (12, 7.6), (12, 6.6)), ((12, 6.6), (10.4, 8.2), (8.6, 10), (6.6, 12))]
for nm, segs in (("slight_left", SL), ("left", LT), ("sharp_left", SH)):
    add(f"turn_{nm}", 24, W24, stem_arrow(segs))
    add(f"turn_{nm.replace('left', 'right')}", 24, W24, stem_arrow(segs, mirror=True))

add("turn_uturn", 24, W24, stem_arrow([
    ((16, 21), (14, 19.4), (14, 17.6), (16, 15.6)),
    ((16, 15.6), (17.4, 14.2), (16, 12.2), (16, 10.2)),
    ((16, 10.2), (16, 4.8), (8, 4.8), (8, 10.2)),
    ((8, 10.2), (8, 12), (8, 13.6), (8, 15.6))]))

add("turn_arrive", 24, W24, '''
<circle cx="12" cy="12" r="9.2"/>
<path d="M 9.6 17 L 9.6 7.2"/>
<path d="M 9.6 7.2 C 11.4 6.4 13 7.8 14.8 7.2 C 15.4 7 15.9 6.9 16.4 7 L 16.4 11.6 C 15.9 11.5 15.4 11.6 14.8 11.8 C 13 12.4 11.4 11 9.6 11.8 Z" fill="#000" stroke-width="1.4"/>
''')
add("turn_stairs", 24, W24, '<path d="M 3.5 19.5 L 8 19.5 L 8 15 L 12.5 15 L 12.5 10.5 L 17 10.5 L 17 6 L 20.5 6"/>')
add("turn_generic", 24, W24, '<circle cx="12" cy="12" r="8.6"/><circle cx="12" cy="12" r="2.2" fill="#000" stroke="none"/>')

# ---------- UI (24) ----------
add("ui_plus", 24, W24, '<path d="M 12 5 L 12 19 M 5 12 L 19 12"/>')
add("ui_close", 24, W24, '<path d="M 6.2 6.2 L 17.8 17.8 M 17.8 6.2 L 6.2 17.8"/>')
add("ui_search", 24, W24, '<circle cx="10.6" cy="10.6" r="6.3"/><path d="M 15.3 15.3 L 19.8 19.8"/>')
rc = ""
for tip, d in (((9.2, 12), (1, 0)), ((14.8, 12), (-1, 0)), ((12, 9.2), (0, 1)), ((12, 14.8), (0, -1))):
    start = (tip[0] - d[0] * 6, tip[1] - d[1] * 6)
    rc += f'<path d="M {pt(start)} L {pt(tip)}"/><path d="{arrowhead(tip, d, arm=2.6, angle=45)}"/>'
add("ui_recenter", 24, W24, rc)

eye = ("M 3 13.6 C 5.9 8.7 18.1 8.7 21 13.6 C 18.1 18.5 5.9 18.5 3 13.6 Z")
lashes = "M 12 7 L 12 4.6 M 7.4 7.8 L 6.2 5.6 M 16.6 7.8 L 17.8 5.6"
add("ui_eye", 24, W24, f'<path d="{eye}"/><circle cx="12" cy="13.6" r="2.6"/><path d="{lashes}"/>')
add("ui_eye_off", 24, W24, f'''<path d="{eye}"/><circle cx="12" cy="13.6" r="2.6"/><path d="{lashes}"/>
<path d="M 4 20.6 L 20 4.6" {KO} stroke-width="{W24+2.8}"/><path d="M 4 20.6 L 20 4.6"/>''')
add("ui_settings", 24, W24, f'<path d="{gear(12, 12, 9.2, 6.6, teeth=6, tooth_frac=0.44)}"/><circle cx="12" cy="12" r="2.6"/>')
add("ui_back", 24, W24, '<path d="M 15 5 L 8 12 L 15 19"/>')
add("ui_external_link", 24, W24, '''
<path d="M 10.5 4.6 L 7 4.6 Q 4.6 4.6 4.6 7 L 4.6 17 Q 4.6 19.4 7 19.4 L 17 19.4 Q 19.4 19.4 19.4 17 L 19.4 13.5"/>
<path d="M 11 13 L 19.4 4.6 M 13.8 4.6 L 19.4 4.6 L 19.4 10.2"/>''')
add("ui_info", 24, W24, '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="7.9" r="1.35" fill="#000" stroke="none"/><path d="M 12 11.4 L 12 16.6"/>')
add("ui_end", 24, W24, '<circle cx="12" cy="12" r="9"/><rect x="9" y="9" width="6" height="6" rx="1.3" fill="#000" stroke="none"/>')

# ---------- brand spiral ----------
def brand_spiral(cx, cy, r_in, r_out, turns, tail, w_scale=1.0):
    """Spiral from the centre outwards, ending at the bottom while moving right; tail sweeps out to the right."""
    start = math.radians(90 + turns * 360)          # decreasing angle -> ends at 90 deg (bottom)
    pts = spiral(cx, cy, r_in, r_out, turns, start_angle=start, ccw=True, n=200)
    end = pts[-1]
    c1 = (end[0] + tail[0], end[1])                 # leave horizontally (tangent at bottom)
    return polyline(pts) + f" C {pt(c1)} {pt(tail[1])} {pt(tail[2])}"

add("glyph_notification", 24, W24, f'<path d="{brand_spiral(10.2, 10.6, 1.4, 7.6, 1.5, (3.2, (18.4, 18.4), (20.8, 15.6)))}"/>')

APP_ICON = brand_spiral(47, 50.5, 4.5, 25, 1.5, (12, (77.5, 74.5), (83.4, 64.5)))
