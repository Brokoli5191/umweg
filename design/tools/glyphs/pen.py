"""Pen pass: draws the clean stroke glyphs again as if by hand, with a fountain pen.

Input is a glyph's clean stroke source (the markup in glyph_defs.py, written to glyphs-src/).
Output is a high-resolution ink mask; outline_svg.py traces it into a fill-only SVG.

What the pass does (lengths in glyph units; at the size a glyph is drawn, 1 unit = 1 dp):
  * Geometry. The whole glyph sits on a slow, smooth warp field. Every open stroke is drawn run
    by run between its ends and corners: each end or corner lands a little off, each run gets a
    bow and a slow wobble that fade out towards its ends, and the pen turns each corner on a
    short curve. Circles get uneven. Nothing is jittered at high frequency.
  * The pen. An oval nib held at a fixed angle: a stroke along the nib's long axis is thinner
    than one across it (the owner's X: "/" heavy, "\\" light), and the oval print shapes the
    corners and the ends. Its size follows the pressure of a hand: a soft start or an inky one,
    a slow swell, a trend from heavy to light (or back) along the stroke, a lifted (tapering)
    end or a stopped one, and a little more ink where the pen turns a sharp corner.
  * Closed shapes are drawn as one stroke. A circle starts near the top, coming in from a
    little outside its line; its end runs on past the start and peels off inwards as the pen
    lifts. A shape with corners starts at one and overshoots it a little.
  * Joints. A stroke that ends on another stroke's line lifts the pen as it arrives (so its end
    does not bulge out on the far side) or, now and then, runs on across it.
  * Knockouts (white strokes in glyph_defs.py) end the strokes drawn before them short of the
    gap, with pen ends, instead of cutting them with a hard edge. The white shape is still
    painted afterwards as a safety net.
  * Calm. Where the clean glyph keeps a narrow white channel (the trunk of a tree, the flutes
    of a column, a dot inside a ring), the hand stays as steady as at intensity 1.0, so the
    channel stays open (Calm). A glyph can ask for the same at its arrowheads, which then stay
    open, pointed heads, along a line that crosses it out, and where the pen closes a ring
    (OVERRIDES).
  * Fit. If the hand strays out of the glyph's padding (the clean glyph's smallest margin), the
    glyph is drawn again a little smaller about its centre (or its map anchor).
  * Ink settles into the sharp inner corners where strokes overlap and fills tiny pockets.
How strongly the hand shows is one number, INTENSITY (hand_pen); 1.0 is the gentle first pass.
Everything random comes from a hash of the glyph's name (or of the glyph whose hand it shares,
SAME_HAND) and the stroke's geometry, so a rerun gives the same files, a knockout moves exactly
like the stroke it frees, and editing one stroke leaves the others as they were.
"""
import hashlib
import math
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field, replace

import cv2
import numpy as np


# ---------------------------------------------------------------- parameters

@dataclass(frozen=True)
class Pen:
    """The tunable numbers of the pen pass, calibrated against the owner's drawn X and +
    (reference/) and the hand font. docs/ASSETS.md explains them."""
    nib_angle: float = 15.0              # deg; long axis of the nib (x right, y down, clockwise)
    nib_angle_jitter: float = 4.0        # deg, per glyph
    nib_ratio: float = 0.74              # short / long axis = thinnest / thickest line
    nib_shape: float = 0.0               # 0: a round tip whose size follows the direction of
                                         # travel; 1: an oval nib held at nib_angle (its print
                                         # turns corners and ends strokes like a real nib)
    weight: float = 1.0                  # mean line width / the glyph's stroke-width
    # pressure along a stroke, as factors of the width
    soft_start: tuple = (0.50, 0.66)     # width a soft start begins with
    soft_len: float = 1.6                # length over which it reaches full width
    land_blob: tuple = (0.03, 0.08)      # extra width where an inky start lands
    land_len: float = 0.45
    lift_end: tuple = (0.50, 0.66)       # width a lifted end tapers to
    lift_len: float = 1.8
    stop_blob: tuple = (0.03, 0.07)      # extra width where a stopped end rests
    p_soft_start: float = 0.75           # share of strokes that start soft (the others land)
    p_lift_end: float = 0.6              # share of strokes that end lifted (the others stop)
    swell: float = 0.05                  # slow width variation along a stroke (+-)
    swell_wavelength: float = 14.0
    corner_ink: float = 0.08             # extra width at a sharp corner
    min_width: float = 0.55              # never thinner than this factor
    trend: float = 0.0                   # a stroke grows heavier or lighter along its length (+-)
    # geometry
    lean: float = 0.14                   # how far the free ends of a stroke move (radius)
    corner_lean: float = 0.10            # how far a corner moves (radius), also a pattern cell's
    bow: float = 0.010                   # bow of a straight run per unit of its length (sigma)
    bow_floor: float = 0.0               # ... and at least this much
    bow_max: float = 0.25
    wobble: float = 0.025                # slow wobble of a run
    wobble_wavelength: float = 7.0
    loop_wobble: float = 0.0022          # unevenness of a smooth loop per unit of perimeter
    loop_wobble_max: float = 0.14
    corner_round: tuple = (0.0, 0.0)     # radius of the curve the pen turns a corner with
    warp: float = 0.12                   # amplitude of the glyph-wide warp field
    warp_wavelength: float = 26.0
    # closing a loop
    overlap: tuple = (0.9, 1.5)          # how far a smooth loop runs on past its start
    overlap_offset: tuple = (0.35, 0.55)  # how far its end peels off inwards
    loop_lift_end: tuple = (0.45, 0.60)  # the end of a loop lifts off as it peels away
    lead_in: tuple = (0.0, 0.0)          # a loop starts this far outside its line and joins it
    corner_overshoot: tuple = (0.12, 0.30)  # how far a loop that starts at a corner runs past it
    # a stroke that ends on another one's line, clear of its ends (a T-joint), lifts the pen as
    # it arrives or runs on across the line by this much
    joint_overshoot: tuple = (0.12, 0.40)
    p_joint_overshoot: float = 0.6       # share that run on (never into a loop)
    # filled shapes
    dot_unround: float = 0.04            # elongation of dots (+-)
    dot_wobble: float = 0.015            # unevenness of a dot's outline, relative to its radius
    fill_wobble: float = 0.015           # the same for larger filled shapes
    # knockouts
    gap: float = 0.65                    # share of a knockout's margin kept as the gap: a pen
                                         # end stops before the gap, a hard cut ran into it
    # for single glyphs (OVERRIDES); the defaults change nothing
    head_calm: float = 1.0               # the hand's share at an arrowhead and at the end of its
                                         # shaft (as in Calm). Below 1 the head is also an open
                                         # one: its arms land and stop (blunt ends) and the shaft
                                         # lifts as it reaches the tip, so no ink pools there
    head_reach: float = 1.0              # how far along the shaft that reaches, in arm lengths
    cross_calm: float = 1.0              # the hand's share along a crossing line (a stroke that a
                                         # knockout frees, as the slash of ui_eye_off)
    ends: tuple = (None, None)           # start ("soft"/"land") and end ("lift"/"stop") of the
                                         # glyph's open strokes; None: by chance
    trend_sign: float = 0.0              # 1: every stroke heavy to light, -1: light to heavy;
                                         # 0: either way
    close_calm: float = 1.0              # the hand's share where the pen closes a smooth loop (as
                                         # in Calm): at its start, back to 1 over Calm.CLOSE units
                                         # either way


#: Per-glyph differences from Pen() (the glyph's pen at intensity 1.0); "share" is how much of
#: the intensity above 1.0 the glyph takes (default 1).
OVERRIDES = {
    # a white status-bar icon at 24 dp: a simple, even silhouette without thin ends, at every
    # intensity
    "glyph_notification": dict(nib_ratio=0.86, soft_start=(0.88, 0.92), lift_end=(0.86, 0.90),
                               swell=0.05, min_width=0.85, land_blob=(0.03, 0.05), share=0.0),
    # close parallel lines (the flutes of the column 0.6 apart, the small tree's trunk 0.4):
    # a steadier hand and a rounder, slightly finer nib keep the white between them open
    "cat_historic": dict(lean=0.08, bow=0.006, wobble=0.015, weight=0.94, nib_ratio=0.85),
    "cat_park": dict(lean=0.08, bow=0.006, wobble=0.015, weight=0.94, nib_ratio=0.85),
    # the progress rail's 16-unit dot stays a calm dot
    "marker_rail_stop": dict(dot_unround=0.03, dot_wobble=0.02, share=0.4),
    # ui_eye crossed out (SAME_HAND), with a calm slash that leaves the lids and the pupil
    "ui_eye_off": dict(cross_calm=0.25),
    # four small arrows at 24 dp: open, steady heads that keep apart, shafts that land firmly at
    # their tails and a rounder nib, so they do not run together into a four-pointed star
    "ui_recenter": dict(head_calm=0.0, ends=("land", None), nib_ratio=0.85),
    # the hooked head of a sharp turn: open and steady from the corner on, so it reads as a
    # direction rather than as a knot at the end of the wave
    "turn_sharp_left": dict(head_calm=0.0, head_reach=2.0, nib_ratio=0.85),
    "turn_sharp_right": dict(head_calm=0.0, head_reach=2.0, nib_ratio=0.85),
    # light at the foot, heavier towards the top, ending in a short, pointed lift: the top step
    # is the head of the stairs
    "turn_stairs": dict(ends=("soft", "lift"), trend_sign=-1.0, lift_len=0.8, lift_end=(0.35, 0.45)),
    # the start marker's ring closes calmly, its end running on over the start without peeling
    # off: the tick of a hand-closed O sat right beside the arrow's tip
    "marker_start": dict(close_calm=0.0, overlap_offset=(0.0, 0.0)),
    # at 28 dp on the map the fountain read as a CJK character: jets that end without a blob or a
    # hook, a lip without ticks at its corners, half the warp (the jets stay level either side of
    # the spout) and a rounder nib keep it a fountain
    "cat_fountain": dict(ends=(None, "stop"), stop_blob=(0.0, 0.0), corner_overshoot=(0.0, 0.0),
                         corner_ink=0.0, corner_lean=0.05, warp=0.06, nib_ratio=0.85),
}

#: Points that must not move (the map anchors marker_destination at the foot of its pole,
#: OverlayLayers.kt). Other glyphs keep their centre.
ANCHORS = {"marker_destination": (11.0, 26.8)}

#: Glyphs drawn by another glyph's hand: the strokes they share come out the same (ui_eye_off is
#: ui_eye, crossed out).
SAME_HAND = {"ui_eye_off": "ui_eye"}

STEP = 0.02          # flattening resolution of the source geometry
SAMPLE = 0.04        # sample spacing along a stroke
CORNER_DEG = 32.0    # a joint that turns more than this is a corner


#: How strongly the hand shows (1.0: the first, gentle version of the pass; 2.5: the glyphs as
#: shipped). hand_pen() scales the defaults above with it; outline_svg.py --intensity overrides
#: it for a run.
INTENSITY = 2.5


def hand_pen(intensity=1.0, base=Pen()):
    """The defaults with the hand turned up (or down): geometry scales with the intensity, the
    nib contrast with its 0.6th power, and what only a stronger hand adds (the oval nib, sharper
    and longer tapers, inkier blobs, a pressure trend, bows of at least some size, rounded
    corners, a loop's lead-in) with intensity - 1. hand_pen(1.0) is Pen()."""
    g, c, x = intensity, intensity ** 0.6, max(0.0, intensity - 1.0)
    sc = lambda pair, f: (pair[0] * f, pair[1] * f)
    return replace(
        base,
        nib_angle=base.nib_angle + min(15.0, 10.0 * x),
        nib_ratio=max(0.45, 1.0 - (1.0 - base.nib_ratio) * c),
        nib_shape=min(1.0, base.nib_shape + x / 0.8),
        soft_start=sc(base.soft_start, 1.0 - 0.25 * x),
        soft_len=base.soft_len * (1.0 + 0.4 * x),
        lift_end=sc(base.lift_end, 1.0 - 0.25 * x),
        lift_len=base.lift_len * (1.0 + 0.4 * x),
        land_blob=sc(base.land_blob, 1.0 + 0.8 * x),
        stop_blob=sc(base.stop_blob, 1.0 + 0.8 * x),
        swell=base.swell * (1.0 + x),
        swell_wavelength=base.swell_wavelength / (1.0 + 0.4 * x),
        min_width=max(0.3, base.min_width - 0.15 * x),
        weight=base.weight * (1.0 + 0.025 * x),      # the tapers take ink; the body gives it back
        trend=base.trend + 0.12 * x,
        lean=base.lean * g, corner_lean=base.corner_lean * g,
        bow=base.bow * g + 0.008 * x, bow_floor=base.bow_floor + 0.012 * x,
        bow_max=base.bow_max * g + 0.25 * x,
        wobble=base.wobble * g + 0.03 * x,
        loop_wobble=base.loop_wobble * g + 0.002 * x,
        loop_wobble_max=base.loop_wobble_max * g + 0.15 * x,
        warp=base.warp * g + 0.06 * x,
        corner_round=(base.corner_round[0] + 0.2 * x, base.corner_round[1] + 0.45 * x),
        overlap=sc(base.overlap, 1.0 + 0.3 * x),
        overlap_offset=sc(base.overlap_offset, 1.0 + 0.6 * x),
        lead_in=(base.lead_in[0] + 0.15 * x, base.lead_in[1] + 0.3 * x),
        corner_overshoot=sc(base.corner_overshoot, 1.0 + 0.5 * x),
        joint_overshoot=sc(base.joint_overshoot, 1.0 + 0.5 * x),
        dot_unround=base.dot_unround * (1.0 + 0.8 * x),
        dot_wobble=base.dot_wobble * (1.0 + x),
        fill_wobble=base.fill_wobble * (1.0 + x),
    )


def pen_for(name, intensity=None):
    """The pen a glyph is drawn with at an intensity (default INTENSITY): its OVERRIDES are the
    glyph's pen at 1.0, and it takes the share `share` (default 1) of the intensity above 1."""
    o = dict(OVERRIDES.get(name, {}))
    share = o.pop("share", 1.0)
    i = INTENSITY if intensity is None else intensity
    return hand_pen(1.0 + share * (i - 1.0), base=replace(Pen(), **o))


# ---------------------------------------------------------------- deterministic randomness

class Rng:
    """Keyed hash randomness: rng.u("stroke", 3, "bow") is the same number on every run and
    platform, and independent of every other key."""

    def __init__(self, seed):
        self.seed = seed

    def u(self, *key):
        h = hashlib.blake2b("\x1f".join([self.seed, *map(str, key)]).encode(), digest_size=8)
        return int.from_bytes(h.digest(), "big") / 2.0 ** 64

    def s(self, *key):
        return 2.0 * self.u(*key) - 1.0

    def n(self, *key):
        u1 = max(self.u(*key, "n1"), 1e-12)
        return math.sqrt(-2.0 * math.log(u1)) * math.cos(2.0 * math.pi * self.u(*key, "n2"))

    def between(self, lo_hi, *key):
        lo, hi = lo_hi
        return lo + (hi - lo) * self.u(*key)

    def disc(self, r, *key):
        a, rr = 2 * math.pi * self.u(*key, "a"), r * math.sqrt(self.u(*key, "r"))
        return np.array([rr * math.cos(a), rr * math.sin(a)])


def noise1(rng, s, wavelength, *key, octaves=3):
    """Smooth noise along arc length s, roughly within [-1, 1]."""
    out = np.zeros_like(s, dtype=float)
    total = 0.0
    for o in range(octaves):
        amp = 0.5 ** o
        out += amp * np.sin(2 * math.pi * s / (wavelength * 0.58 ** o) + 2 * math.pi * rng.u(*key, "ph", o))
        total += amp * amp
    return out / math.sqrt(total) * 0.9


def ease(x):
    """0 -> 1, steepest at 0 and flat at 1: a taper that keeps narrowing into its tip."""
    return np.sin(0.5 * np.pi * np.clip(x, 0, 1))


# ---------------------------------------------------------------- source geometry

@dataclass
class Sub:
    """One subpath, sampled about every SAMPLE units."""
    pts: np.ndarray            # (N, 2); a closed loop does not repeat its first point
    closed: bool
    corners: list = field(default_factory=list)   # sample indices of sharp corners
    smooth_loop: bool = False  # circle or ellipse: the hand may start it anywhere
    ends: tuple = (None, None)  # forced pen start / end where the stroke meets another one


@dataclass
class Mark:
    """One painting operation of the source, in order."""
    kind: str                  # "fill" or "stroke"
    ink: bool                  # False: a knockout (white)
    width: float               # stroke width
    subs: list
    key: str                   # geometry key: same geometry, same deformation
    clip: list = None          # [(key, [Sub])] of a clip path
    outlined: bool = False     # a fill whose outline is stroked as well
    band: float = 0.0          # knockout strokes: half-width of the gap they leave


_NUM = r"[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?"


def _line(p0, p1):
    n = max(1, int(math.ceil(np.linalg.norm(p1 - p0) / STEP)))
    return p0 + (p1 - p0) * np.linspace(0, 1, n + 1)[:, None]


def _cubic(p0, p1, p2, p3):
    hull = np.linalg.norm(p1 - p0) + np.linalg.norm(p2 - p1) + np.linalg.norm(p3 - p2)
    t = np.linspace(0, 1, max(8, int(math.ceil(hull / STEP))) + 1)[:, None]
    return (1 - t) ** 3 * p0 + 3 * (1 - t) ** 2 * t * p1 + 3 * (1 - t) * t * t * p2 + t ** 3 * p3


def _arc(p0, rx, ry, phi, large, sweep, p1):
    """SVG elliptical arc from endpoint parameters (SVG 1.1, appendix F.6.5)."""
    if rx == 0 or ry == 0 or np.allclose(p0, p1):
        return np.array([p0, p1])
    rx, ry = abs(rx), abs(ry)
    cp, sp = math.cos(math.radians(phi)), math.sin(math.radians(phi))
    dx, dy = (p0 - p1) / 2
    x1, y1 = cp * dx + sp * dy, -sp * dx + cp * dy
    lam = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry)
    if lam > 1:
        rx, ry = rx * math.sqrt(lam), ry * math.sqrt(lam)
    num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
    den = rx * rx * y1 * y1 + ry * ry * x1 * x1
    co = math.sqrt(max(0.0, num / den)) * (-1 if large == sweep else 1)
    cx1, cy1 = co * rx * y1 / ry, -co * ry * x1 / rx
    cx = cp * cx1 - sp * cy1 + (p0[0] + p1[0]) / 2
    cy = sp * cx1 + cp * cy1 + (p0[1] + p1[1]) / 2

    def angle(u, v):
        return math.atan2(u[0] * v[1] - u[1] * v[0], u[0] * v[0] + u[1] * v[1])
    u0 = ((x1 - cx1) / rx, (y1 - cy1) / ry)
    t1 = angle((1, 0), u0)
    dt = angle(u0, ((-x1 - cx1) / rx, (-y1 - cy1) / ry))
    if not sweep and dt > 0:
        dt -= 2 * math.pi
    elif sweep and dt < 0:
        dt += 2 * math.pi
    t = t1 + dt * np.linspace(0, 1, max(8, int(math.ceil(abs(dt) * max(rx, ry) / STEP))) + 1)
    pts = np.stack([cx + rx * np.cos(t) * cp - ry * np.sin(t) * sp,
                    cy + rx * np.cos(t) * sp + ry * np.sin(t) * cp], 1)
    pts[0], pts[-1] = p0, p1
    return pts


def path_segments(d):
    """A path's d as subpaths [(segments, closed)], each segment an (n, 2) point array."""
    tok = re.findall(r"[MmLlHhVvCcSsQqTtAaZz]|" + _NUM, d)
    i, cmd = 0, None
    cur, start, last_c = np.zeros(2), np.zeros(2), None
    subs, segs = [], []

    def num():
        nonlocal i
        i += 1
        return float(tok[i - 1])

    def pt(base):
        return base + np.array([num(), num()])

    def flush(closed):
        nonlocal segs
        if segs:
            subs.append((segs, closed))
        segs = []

    while i < len(tok):
        if tok[i].isalpha():
            cmd = tok[i]
            i += 1
            if cmd in "Zz":
                if not np.allclose(cur, start):
                    segs.append(_line(cur, start.copy()))
                cur, last_c = start.copy(), None
                flush(True)
                continue
        rel, c = cmd.islower(), cmd.upper()
        base = cur.copy() if rel else np.zeros(2)
        if c == "M":
            flush(False)
            cur = pt(base)
            start, last_c = cur.copy(), None
            cmd = "l" if rel else "L"
        elif c in "LHV":
            if c == "L":
                p = pt(base)
            elif c == "H":
                p = np.array([num() + base[0], cur[1]])
            else:
                p = np.array([cur[0], num() + base[1]])
            segs.append(_line(cur, p))
            cur, last_c = p, None
        elif c in "CS":
            p1 = pt(base) if c == "C" else (2 * cur - last_c if last_c is not None else cur.copy())
            p2, p3 = pt(base), pt(base)
            segs.append(_cubic(cur, p1, p2, p3))
            cur, last_c = p3, p2
        elif c in "QT":
            q = pt(base) if c == "Q" else (2 * cur - last_c if last_c is not None else cur.copy())
            p3 = pt(base)
            segs.append(_cubic(cur, cur + 2 / 3 * (q - cur), p3 + 2 / 3 * (q - p3), p3))
            cur, last_c = p3, q
        elif c == "A":
            rx, ry, phi, large, sweep = num(), num(), num(), num(), num()
            p = pt(base)
            segs.append(_arc(cur, rx, ry, phi, int(large), int(sweep), p))
            cur, last_c = p, None
        else:
            raise ValueError(f"unsupported path command {cmd}")
    flush(False)
    return subs


def _end_direction(seg, at_end):
    pts = seg[::-1] if at_end else seg
    for k in range(1, len(pts)):
        v = pts[k] - pts[0]
        n = np.linalg.norm(v)
        if n > 1e-4:
            return -v / n if at_end else v / n
    return None


def _sample(poly, step):
    seg = np.linalg.norm(np.diff(poly, axis=0), axis=1)
    cum = np.concatenate([[0], np.cumsum(seg)])
    t = np.linspace(0, cum[-1], max(2, int(math.ceil(cum[-1] / step))) + 1)
    return np.stack([np.interp(t, cum, poly[:, 0]), np.interp(t, cum, poly[:, 1])], 1)


def make_sub(segs, closed):
    """Join segments into one evenly sampled Sub. Sharp corners are kept exactly; a closed
    path with corners starts at one of them."""
    segs = [s for s in segs if len(s) >= 2 and np.linalg.norm(np.diff(s, axis=0), axis=1).sum() > 1e-6]
    if not segs:
        return None
    pairs = list(zip(segs[:-1], segs[1:])) + ([(segs[-1], segs[0])] if closed else [])
    corner = []
    for a, b in pairs:
        da, db = _end_direction(a, True), _end_direction(b, False)
        turn = 0.0 if da is None or db is None else math.degrees(math.acos(float(np.clip(da @ db, -1, 1))))
        corner.append(turn > CORNER_DEG)
    runs, cur = [], [segs[0]]
    for k in range(1, len(segs)):
        if corner[k - 1]:
            runs.append(cur)
            cur = []
        cur.append(segs[k])
    runs.append(cur)
    if closed and any(corner) and not corner[-1]:
        runs[0] = runs.pop() + runs[0]          # start the loop at a corner, not mid-curve
    pts, corners = None, []
    for run in runs:
        p = _sample(np.vstack([run[0]] + [s[1:] for s in run[1:]]), SAMPLE)
        if pts is None:
            pts = p
        else:
            corners.append(len(pts) - 1)
            pts = np.vstack([pts, p[1:]])
    if closed:
        if np.allclose(pts[0], pts[-1], atol=1e-6):
            pts = pts[:-1]
        if any(corner):
            corners = [0] + corners
    return Sub(pts, closed, corners)


def ellipse_sub(cx, cy, rx, ry):
    """Circle or ellipse, drawn counter-clockwise on screen (y down), as most right hands do."""
    n = max(24, int(math.ceil(2 * math.pi * max(rx, ry) / SAMPLE)))
    a = -2 * math.pi * np.arange(n) / n
    return Sub(np.stack([cx + rx * np.cos(a), cy + ry * np.sin(a)], 1), True, [], smooth_loop=True)


def rect_d(x, y, w, h, rx):
    if rx <= 0:
        return f"M {x} {y} L {x + w} {y} L {x + w} {y + h} L {x} {y + h} Z"
    rx = min(rx, w / 2, h / 2)
    a = f"A {rx} {rx} 0 0 1"
    return (f"M {x + rx} {y} L {x + w - rx} {y} {a} {x + w} {y + rx} L {x + w} {y + h - rx} {a} {x + w - rx} {y + h} "
            f"L {x + rx} {y + h} {a} {x} {y + h - rx} L {x} {y + rx} {a} {x + rx} {y} Z")


def element_geometry(el):
    """(subs, key) of a shape element."""
    tag = el.tag.split("}")[-1]
    f = lambda k: float(el.get(k, 0))
    if tag == "circle":
        return [ellipse_sub(f("cx"), f("cy"), f("r"), f("r"))], f"circle {el.get('cx')} {el.get('cy')} {el.get('r')}"
    if tag == "ellipse":
        return ([ellipse_sub(f("cx"), f("cy"), f("rx"), f("ry"))],
                f"ellipse {el.get('cx')} {el.get('cy')} {el.get('rx')} {el.get('ry')}")
    if tag == "path":
        d = el.get("d")
    elif tag == "rect":
        d = rect_d(f("x"), f("y"), f("width"), f("height"), f("rx"))
    else:
        raise ValueError(f"unsupported element <{tag}>")
    return [s for s in (make_sub(segs, closed) for segs, closed in path_segments(d)) if s is not None], d


def _paint(v):
    v = (v or "").strip().lower()
    if v in ("", "none"):
        return None
    if v in ("#000", "#000000", "black"):
        return True
    if v in ("#fff", "#ffffff", "white"):
        return False
    raise ValueError(f"glyph sources paint in black and white only, not {v}")


def parse_source(svg_text):
    """The marks of a clean source SVG (outline_svg.source_svg, glyphs-src/) in painting order."""
    root = ET.fromstring(svg_text)
    clips, marks = {}, []

    def walk(el, fill, stroke, width, clip):
        tag = el.tag.split("}")[-1]
        fill, stroke = el.get("fill", fill), el.get("stroke", stroke)
        width = float(el.get("stroke-width", width))
        if el.get("clip-path"):
            clip = clips[re.fullmatch(r"url\(#(.+)\)", el.get("clip-path").strip()).group(1)]
        if tag in ("svg", "g"):
            for ch in el:
                walk(ch, fill, stroke, width, clip)
        elif tag == "defs":
            for cp in el:
                if cp.tag.split("}")[-1] == "clipPath":
                    clips[cp.get("id")] = [element_geometry(ch)[::-1] for ch in cp]   # [(key, subs)]
        else:
            subs, key = element_geometry(el)
            f, s = _paint(fill), _paint(stroke)
            stroked = s is not None and width > 0
            if f is not None:
                marks.append(Mark("fill", f, 0.0, subs, key, clip, outlined=stroked))
            if stroked:
                marks.append(Mark("stroke", s, width, subs, key))

    walk(root, None, None, 0.0, None)
    return marks


# ---------------------------------------------------------------- the hand

def arclen(pts, closed=False):
    p = np.vstack([pts, pts[:1]]) if closed else pts
    return np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(p, axis=0), axis=1))])


def _ellip_e(k, n=4000):
    t = (np.arange(n) + 0.5) / n * (math.pi / 2)
    return float(np.mean(np.sqrt(1 - (k * np.sin(t)) ** 2)) * (math.pi / 2))


@dataclass
class Stroke:
    pts: np.ndarray
    sig: np.ndarray            # width factor per sample
    width: float


class Hand:
    """One glyph's hand: its warp field, nib angle and the per-stroke choices. `pen` is the
    pen at the intensity drawn, `steady` the same glyph's pen at 1.0; where the calm field
    (Calm) is below 1, the hand moves that share of the way back to the steady pen."""

    def __init__(self, name, vb, pen, steady=None, calm=None):
        self.name, self.vb, self.pen = name, vb, pen
        self.steady, self.calm = steady or pen, calm
        self.rng = r = Rng(SAME_HAND.get(name, name))
        self.nib = math.radians(pen.nib_angle + pen.nib_angle_jitter * r.s("nib"))
        self.nib0 = math.radians(self.steady.nib_angle + self.steady.nib_angle_jitter * r.s("nib"))
        waves = []
        for j, (lam, amp) in enumerate(((1.0, 1.0), (0.6, 0.55), (0.37, 0.3))):
            k = 2 * math.pi / (pen.warp_wavelength * lam)
            for axis in (0, 1):
                a = 2 * math.pi * r.u("warp", j, axis, "dir")
                waves.append((axis, k * math.cos(a), k * math.sin(a), 2 * math.pi * r.u("warp", j, axis, "ph"), amp))
        norm = math.sqrt(sum(w[4] ** 2 for w in waves) / 2)
        self.waves = [(ax, kx, ky, ph, amp / norm * pen.warp) for ax, kx, ky, ph, amp in waves]
        anchor = np.array([ANCHORS.get(name, (vb / 2, vb / 2))], float)
        self.w0 = self._field(anchor)[0]

    def _field(self, p):
        out = np.zeros_like(p)
        for ax, kx, ky, ph, amp in self.waves:
            out[:, ax] += amp * np.sin(kx * p[:, 0] + ky * p[:, 1] + ph)
        return out

    def warp(self, p):
        if self.steady.warp == self.pen.warp:
            return p + self._field(p) - self.w0
        m = self.mix("warp", self.calm_at(p)) / max(self.pen.warp, 1e-9)
        return p + m[:, None] * (self._field(p) - self.w0)

    def calm_at(self, pts):
        return np.ones(len(pts)) if self.calm is None else self.calm.at(pts)

    def mix(self, name, c):
        """A pen value at calm c (0: the steady pen's, 1: the pen's); c may be an array."""
        a, b = getattr(self.steady, name), getattr(self.pen, name)
        if isinstance(a, tuple):
            return tuple(x + c * (y - x) for x, y in zip(a, b))
        return a + c * (b - a)

    def deform(self, sub, key):
        """The sub as this hand draws it, then the glyph's warp. A smooth loop gets a little
        uneven; anything else is drawn run by run between its ends and corners (the knots):
        every knot lands a little off, every run gets a slight bow and a slow wobble."""
        pen, r = self.pen, self.rng
        pts = sub.pts
        n = len(pts)
        s = arclen(pts, sub.closed)
        L = s[-1]
        d = np.zeros_like(pts)
        c_pts = self.calm_at(pts)
        if sub.closed and not sub.corners:
            s = s[:-1]
            amp0 = min(self.steady.loop_wobble * L, self.steady.loop_wobble_max)
            amp = amp0 + c_pts * (min(pen.loop_wobble * L, pen.loop_wobble_max) - amp0)
            for k, w in ((2, 1.0), (3, 0.4)):
                for ax in (0, 1):
                    d[:, ax] += amp * w * np.cos(2 * math.pi * k * s / L + 2 * math.pi * r.u(key, "loop", k, ax))
            return replace(sub, pts=self.warp(pts + d))
        knots = sorted(set(sub.corners) | ({0} if not sub.closed else set()))
        if not sub.closed:
            knots = sorted(set(knots) | {n - 1})
        else:
            knots = knots + [n]                  # the run back to the first corner
        sk = [s[k] for k in knots]
        jit = {}
        for j, k in enumerate(knots):
            if sub.closed and k == n:
                jit[k] = jit[knots[0]]
                continue
            c = float(c_pts[k % n])
            if not sub.closed and k in (0, n - 1):
                radius = self.mix("lean", c)       # a free end
            else:                                  # a corner: limited by its runs
                runs = [sk[j] - sk[j - 1]] if j > 0 else []
                runs += [sk[j + 1] - sk[j]] if j + 1 < len(knots) else []
                radius = min(self.mix("corner_lean", c), 0.08 * min(runs))
            jit[k] = r.disc(radius, key, "knot", k)
        for j in range(len(knots) - 1):
            a, b = knots[j], knots[j + 1]
            idx = np.arange(a, b + 1) % n
            seg_s = s[a:b + 1] - s[a]
            ls = seg_s[-1]
            if ls < 1e-6:
                continue
            t = seg_s / ls
            p0, p1 = pts[a % n], pts[b % n]
            chord = p1 - p0
            cn = np.linalg.norm(chord)
            nrm = np.array([-chord[1], chord[0]]) / cn if cn > 1e-6 else np.zeros(2)
            z = r.n(key, "bow", a)
            c = c_pts[idx]
            bow0, bow = (math.copysign(min(q.bow_max, ls * (q.bow_floor + q.bow * abs(z))), z)
                         for q in (self.steady, pen))
            bow = bow0 + c * (bow - bow0)
            dd = (1 - t)[:, None] * jit[a] + t[:, None] * jit[b] + (bow * np.sin(np.pi * t))[:, None] * nrm
            amp = self.mix("wobble", c) * min(1.0, ls / 6.0)
            win = np.sin(np.pi * t) ** 0.8
            for ax in (0, 1):
                dd[:, ax] += amp * win * noise1(r, seg_s, pen.wobble_wavelength, key, "wob", a, ax, octaves=2)
            d[idx[:-1] if b == n else idx] = dd[:-1] if b == n else dd
        return replace(sub, pts=self.warp(pts + d))

    def deform_cell(self, sub):
        """A filled cell of a pattern (the squares of the checkered flag): its corners land a
        little off, by an amount keyed by where they are, so neighbouring cells still meet."""
        pts, n = sub.pts, len(sub.pts)
        if not sub.closed or not sub.corners:
            return replace(sub, pts=self.warp(pts))
        knots = list(sub.corners) + [n]
        jit = [self.rng.disc(self.pen.corner_lean, "cell", *np.round(pts[k % n], 1)) for k in knots]
        d = np.zeros_like(pts)
        for j in range(len(knots) - 1):
            a, b = knots[j], knots[j + 1]
            t = np.linspace(0, 1, b - a + 1)[:-1, None]
            d[np.arange(a, b) % n] = (1 - t) * jit[j] + t * jit[j + 1]
        return replace(sub, pts=self.warp(pts + d))

    def pressure(self, s, corners_s, key, start=None, end=None, soft=None, lift=None, lift_len=None,
                 pts=None):
        """Width factor along a stroke of arc lengths s (at points pts: the calm field there
        mixes the steady pen's pressure in)."""
        sig = self._pressure(self.pen, s, corners_s, key, start, end, soft, lift, lift_len)
        if self.steady is self.pen or pts is None:
            return sig
        sig0 = self._pressure(self.steady, s, corners_s, key, start, end, soft, lift, lift_len)
        return sig0 + self.calm_at(pts) * (sig - sig0)

    def _pressure(self, pen, s, corners_s, key, start=None, end=None, soft=None, lift=None, lift_len=None):
        r = self.rng
        L = s[-1]
        sig = 1 + pen.swell * noise1(r, s, pen.swell_wavelength, key, "swell", octaves=1)
        v = r.s(key, "trend")
        if pen.trend_sign:
            v = math.copysign(v, pen.trend_sign)
        sig *= 1 + pen.trend * math.copysign(0.5 + 0.5 * abs(v), v) * (1 - 2 * s / max(L, 1e-6))
        start = start or ("soft" if r.u(key, "start") < pen.p_soft_start else "land")
        end = end or ("lift" if r.u(key, "end") < pen.p_lift_end else "stop")
        if start == "soft":
            v0 = r.between(soft or pen.soft_start, key, "soft")
            sig *= v0 + (1 - v0) * ease(s / max(min(pen.soft_len, 0.35 * L), 1e-6))
        else:
            sig *= 1 + r.between(pen.land_blob, key, "land") * np.exp(-(s / max(min(pen.land_len, 0.3 * L), 1e-6)) ** 2)
        u = L - s
        if end == "lift":
            v1 = r.between(lift or pen.lift_end, key, "lift")
            sig *= v1 + (1 - v1) * ease(u / max(min(lift_len or pen.lift_len, 0.4 * L), 1e-6))
        else:
            sig *= 1 + r.between(pen.stop_blob, key, "stop") * np.exp(-(u / max(min(0.4, 0.3 * L), 1e-6)) ** 2)
        for sc in corners_s:
            sig *= 1 + pen.corner_ink * np.exp(-((s - sc) / 0.35) ** 2)
        return np.maximum(sig, pen.min_width)

    def nib_axes(self, width, pen=None):
        """Semi-axes (long, short) of the nib for a line of mean width `width`."""
        pen = pen or self.pen
        q = pen.nib_ratio
        a = width * pen.weight * math.pi / (4 * _ellip_e(math.sqrt(max(0.0, 1 - q * q))))
        return a, a * q

    def open_stroke(self, pts, corners, width, key, start=None, end=None, soft=None, lift=None):
        pts, corners = self.round_corners(pts, corners, key)
        s = arclen(pts)
        corners_s = [s[c] for c in corners if 0 < c < len(pts) - 1]
        return Stroke(pts, self.pressure(s, corners_s, key, start, end, soft, lift, pts=pts), width)

    def round_corners(self, pts, corners, key):
        """The pen does not turn on the spot: each inner corner of a polyline becomes a short
        curve (a quadratic Bezier from a little before the corner to a little after it), less
        so where the corner is acute. Returns the points and the indices of the corners."""
        n = len(pts)
        inner = sorted(c for c in corners if 0 < c < n - 1)
        if max(self.pen.corner_round[1], self.steady.corner_round[1]) <= 0 or not inner:
            return pts, inner
        calm = self.calm_at(pts[inner])
        s = arclen(pts)
        knots = [0] + inner + [n - 1]
        out, new, last = [], [], 0
        for j, c in enumerate(inner):
            din, dout = pts[c] - pts[max(c - 3, 0)], pts[min(c + 3, n - 1)] - pts[c]
            cosang = din @ dout / max(np.linalg.norm(din) * np.linalg.norm(dout), 1e-9)
            turn = math.degrees(math.acos(float(np.clip(cosang, -1, 1))))
            rad = self.rng.between(self.mix("corner_round", float(calm[j])), key, "round", j)
            rad *= float(np.clip((180 - turn) / 90, 0.3, 1.0))
            rad = min(rad, 0.3 * (s[c] - s[knots[j]]), 0.3 * (s[knots[j + 2]] - s[c]))
            done = sum(len(o) for o in out)
            if rad < 2 * SAMPLE:
                new.append(done + c - last)
                continue
            i0 = max(last, int(np.searchsorted(s, s[c] - rad)))
            i1 = min(n - 1, int(np.searchsorted(s, s[c] + rad)))
            m = max(3, int(math.ceil(2 * rad / SAMPLE)))
            t = np.linspace(0, 1, m)[:, None]
            out.append(pts[last:i0])
            new.append(done + (i0 - last) + m // 2)
            out.append((1 - t) ** 2 * pts[i0] + 2 * (1 - t) * t * pts[c] + t * t * pts[i1])
            last = i1 + 1
        out.append(pts[last:])
        return np.vstack([o for o in out if len(o)]), new

    def loop_stroke(self, sub, width, key):
        """A closed shape as one stroke. A smooth loop starts near the top, coming in from a
        little outside its line; its end crosses the start and peels off inwards while the pen
        lifts, leaving the small tick of a hand-closed O (as in the hand font). A shape that
        starts at a corner comes back to it and runs on a little, straight."""
        pen, r = self.pen, self.rng
        pts, n = sub.pts, len(sub.pts)
        i0 = loop_start(pts, r, key) if sub.smooth_loop else 0
        pts = np.roll(pts, -i0, axis=0)
        corners = sorted((k - i0) % n for k in sub.corners)
        loop = np.vstack([pts, pts[:1]])
        L = arclen(pts, True)[-1]
        c0 = float(self.calm_at(pts[:1])[0])          # calm where the pen starts and closes
        if corners and corners[0] == 0:
            d = loop[-1] - loop[-2]
            d /= max(np.linalg.norm(d), 1e-9)
            ov = r.between(self.mix("corner_overshoot", c0), key, "ovc")
            m = max(1, int(math.ceil(ov / SAMPLE)))
            full = np.vstack([loop, loop[-1] + d * (np.arange(1, m + 1) * ov / m)[:, None]])
            return self.open_stroke(full, corners[1:] + [n], width, key, start="soft", end="lift")
        ov = min(r.between(self.mix("overlap", c0), key, "ov"), 0.2 * L)
        m = int(math.ceil(ov / (L / n)))
        full = np.vstack([loop, pts[1:m + 1]])
        sf = arclen(full)
        t = np.gradient(full, axis=0)
        t /= np.maximum(np.linalg.norm(t, axis=1, keepdims=True), 1e-9)
        nrm = np.stack([-t[:, 1], t[:, 0]], 1)
        inward = 1.0 if nrm[0] @ (pts.mean(axis=0) - pts[0]) > 0 else -1.0
        clear = L / (2 * math.pi) - width / 2          # inner radius of the drawn ring
        off = r.between(self.mix("overlap_offset", c0), key, "ovoff") * min(1.0, clear / 2.0) * inward
        # the end runs over the start and peels off past it
        x = np.clip((sf - L) / ov, 0, 1)
        full = full + nrm * (off * x * x)[:, None]
        # and the start comes in from a little outside the line, so the two cross
        lead = r.between(self.mix("lead_in", c0), key, "lead") * min(1.0, clear / 2.0)
        x = np.clip(1 - sf / ov, 0, 1)
        full = full - nrm * (inward * lead * x * x)[:, None]
        sig = self.pressure(sf, [], key, start="land", end="lift", lift=pen.loop_lift_end, lift_len=ov, pts=full)
        return Stroke(full, sig, width)


def loop_start(pts, r, key):
    """Where the pen starts a smooth loop: near the top, between about 11 and 2 o'clock."""
    c = pts.mean(axis=0)
    want = math.radians(-90 + 55 * r.s(key, "startang"))
    ang = np.arctan2(pts[:, 1] - c[1], pts[:, 0] - c[0])
    return int(np.argmin(np.abs(np.angle(np.exp(1j * (ang - want))))))


# ---------------------------------------------------------------- rendering

_UNIT = np.stack([np.cos(np.linspace(0, 2 * np.pi, 48, endpoint=False)),
                  np.sin(np.linspace(0, 2 * np.pi, 48, endpoint=False))], 1)


def _ip(pts, ppu):
    return np.round(pts * ppu * 16).astype(np.int32)   # 4 bits of sub-pixel precision


def direction_factor(pts, nib, q, smooth=0.25):
    """Width factor of a fine nib by direction of travel: q along the nib's long axis, 1 across
    it; smoothed along the stroke so that a corner changes the width over a short way."""
    t = np.gradient(pts, axis=0)
    phi = np.arctan2(t[:, 1], t[:, 0]) - nib
    f = np.sqrt((q * np.cos(phi)) ** 2 + np.sin(phi) ** 2)
    n = int(round(smooth / SAMPLE))
    if n >= 1 and len(f) > 2 * n:
        k = np.exp(-0.5 * (np.arange(-2 * n, 2 * n + 1) / n) ** 2)
        k /= k.sum()
        f = np.convolve(np.pad(f, 2 * n, mode="edge"), k, "valid")
    return f


def _prints(st, hand, pen, nib):
    """The pen's print at each point of a stroke, (n, 48, 2) about the point: a round tip whose
    radius follows the direction of travel against the nib, an oval nib held at the nib's
    angle, or in between (Pen.nib_shape); its size follows pressure."""
    a, b = hand.nib_axes(st.width, pen)
    m = pen.nib_shape
    rad = a * st.sig * direction_factor(st.pts, nib, pen.nib_ratio) if m < 1 else 0.0
    if m <= 0:
        return rad[:, None, None] * _UNIT[None]
    long_ = ((1 - m) * rad + m * a * st.sig)[:, None, None]     # semi-axes of each print
    short = ((1 - m) * rad + m * b * st.sig)[:, None, None]
    u = np.array([math.cos(nib), math.sin(nib)])
    v = np.array([-u[1], u[0]])
    return long_ * (_UNIT[:, :1] * u)[None] + short * (_UNIT[:, 1:] * v)[None]


def draw_pen(canvas, st, hand, ppu, value=255):
    """Sweep the pen's print along the stroke (the union of hulls of consecutive prints); where
    the calm field is below 1 the print is that share of the way back to the steady pen's."""
    shape = _prints(st, hand, hand.pen, hand.nib)
    if hand.steady is not hand.pen:
        c = hand.calm_at(st.pts)[:, None, None]
        shape = _prints(st, hand, hand.steady, hand.nib0) * (1 - c) + shape * c
    prints = _ip(st.pts[:, None, :] + shape, ppu)
    if len(prints) == 1:
        cv2.fillConvexPoly(canvas, cv2.convexHull(prints[0]), value, cv2.LINE_8, 4)
    for i in range(len(prints) - 1):
        cv2.fillConvexPoly(canvas, cv2.convexHull(np.vstack([prints[i], prints[i + 1]])), value, cv2.LINE_8, 4)


def draw_band(canvas, sub, half, ppu, value):
    """A plain round-capped band of constant width (knockouts)."""
    pts = np.vstack([sub.pts, sub.pts[:1]]) if sub.closed else sub.pts
    for p in _ip(pts, ppu):
        cv2.circle(canvas, (int(p[0]), int(p[1])), int(round(half * ppu * 16)), value, -1, cv2.LINE_8, 4)
    cv2.polylines(canvas, [_ip(pts, ppu)], False, value, max(1, int(round(2 * half * ppu))), cv2.LINE_8, 4)


def fill_subs(canvas, subs, ppu, value):
    if subs:
        cv2.fillPoly(canvas, [_ip(s.pts, ppu) for s in subs], value, cv2.LINE_8, 4)


def blob(hand, sub, key, dot):
    """A filled shape, slightly uneven; a dot is also a little out of round."""
    r = hand.rng
    calm = float(hand.calm_at(sub.pts).min())
    c = sub.pts.mean(axis=0)
    v = sub.pts - c
    ang = np.arctan2(v[:, 1], v[:, 0])
    rel = hand.mix("dot_wobble" if dot else "fill_wobble", calm)
    f = np.ones(len(v))
    for k, w in ((2, 1.0), (3, 0.5)):
        f += rel * w * np.cos(k * ang + 2 * math.pi * r.u(key, "blob", k))
    out = v * f[:, None]
    if dot:
        a = 2 * math.pi * r.u(key, "elong")
        e = np.array([math.cos(a), math.sin(a)])
        out = out + (out @ e)[:, None] * e[None] * (hand.mix("dot_unround", calm) * r.s(key, "elongamt"))
    return replace(sub, pts=c + out)


@dataclass
class Path:
    """A stroke as the pen will draw it."""
    pts: np.ndarray
    corners: list
    closed: bool
    key: str
    sub: Sub = None
    start: str = None          # forced start ("soft") where a knockout cut the stroke
    end: str = None            # forced end ("lift")


def _split(path, keep, min_len):
    """The runs of kept samples of a path; None if nothing is cut."""
    if keep.all():
        return None
    n = len(path.pts)
    order = np.roll(np.arange(n), -int(np.argmin(keep))) if path.closed else np.arange(n)
    runs, cur = [], []
    for j in order:
        if keep[j]:
            cur.append(j)
        elif cur:
            runs.append(cur)
            cur = []
    if cur:
        runs.append(cur)
    cset, out = set(path.corners), []
    for k, run in enumerate(runs):
        pts = path.pts[run]
        if len(run) < 2 or arclen(pts)[-1] < min_len:
            continue
        cut_start = path.closed or run[0] != 0 or path.start is not None
        cut_end = path.closed or run[-1] != n - 1 or path.end is not None
        out.append(Path(pts, [i for i, j in enumerate(run) if j in cset], False, f"{path.key}/{k}",
                        start="soft" if cut_start else None, end="lift" if cut_end else None))
    return out


class Calm:
    """How much of the hand each place of a glyph takes, from 0 to 1. Where the clean glyph
    keeps a narrow white channel between two lines (the trunk of a tree, the flutes of a
    column), a stronger hand would close it, so there it stays its steady (1.0) self: the share
    rises from 0 beside a channel GAP[0] units wide to 1 beside one of GAP[1] or more. A channel
    is measured across each line (and ahead of its free ends), so lines that meet or cross do
    not count; nor does the white that widens away from a corner or a joint (by more than
    WEDGE per unit of length), nor a knockout, whose gap moves with the stroke it frees."""
    GAP = (0.8, 2.2)
    WEDGE = 0.5
    CLOSE = 6.0                  # where the pen closes a loop (Pen.close_calm), the calm fades
                                 # out over this many units either side of its start
    PPU = 20                     # resolution of the field

    def __init__(self, marks, shape, ppu, step=0.02, head=1.0, reach=1.0, cross=1.0, arrows=None,
                 close=1.0, rng=None):
        """`head`, `reach`, `cross` and `close` (Pen.head_calm, head_reach, cross_calm,
        close_calm) set the field along the glyph's arrowheads (with `arrows`, see _arrows), its
        crossing lines and where its smooth loops close (with the hand's `rng`)."""
        ink = _paint_clean([m for m in marks if m.ink], shape, ppu) > 127
        lo, hi = self.GAP
        spots = []               # (x, y, calm, half width) where the calm is below 1
        for m in marks:
            if not (m.ink and m.kind == "stroke"):
                continue
            hw = m.width / 2
            d = np.arange(hw - 0.06, hw + hi + 0.6, step)
            for sub in m.subs:
                pts = sub.pts[::2]
                t = np.gradient(np.vstack([pts[-1:], pts, pts[:1]]), axis=0)[1:-1] if sub.closed \
                    else np.gradient(pts, axis=0)
                t /= np.maximum(np.linalg.norm(t, axis=1, keepdims=True), 1e-9)
                nrm = np.stack([-t[:, 1], t[:, 0]], 1)
                sl = arclen(pts)
                gap = np.minimum(self._channel(self._gap(ink, pts, nrm, d, ppu, hi), sl, hi),
                                 self._channel(self._gap(ink, pts, -nrm, d, ppu, hi), sl, hi))
                if not sub.closed:
                    gap[0] = min(gap[0], self._gap(ink, pts[:1], -t[:1], d, ppu, hi)[0])
                    gap[-1] = min(gap[-1], self._gap(ink, pts[-1:], t[-1:], d, ppu, hi)[0])
                c = np.clip((gap - lo) / (hi - lo), 0, 1)
                spots += [(x, y, v, hw) for (x, y), v in zip(pts, c) if v < 1]
        for m in marks:          # dots and other filled shapes, measured outwards from their edge
            if not (m.ink and m.kind == "fill") or m.clip:
                continue
            d = np.arange(-0.06, hi + 0.6, step)
            for sub in m.subs:
                pts = sub.pts[::2]
                if len(pts) < 3:
                    continue
                t = np.gradient(np.vstack([pts[-1:], pts, pts[:1]]), axis=0)[1:-1]
                t /= np.maximum(np.linalg.norm(t, axis=1, keepdims=True), 1e-9)
                area = np.sum(pts[:, 0] * np.roll(pts[:, 1], -1) - np.roll(pts[:, 0], -1) * pts[:, 1])
                out = np.stack([t[:, 1], -t[:, 0]], 1) * (1.0 if area > 0 else -1.0)
                gap = self._channel(self._gap(ink, pts, out, d, ppu, hi), arclen(pts), hi)
                c = np.clip((gap - lo) / (hi - lo), 0, 1)
                spots += [(x, y, v, 0.0) for (x, y), v in zip(pts, c) if v < 1]
        for i, m in enumerate(marks if min(head, cross, close) < 1 else []):   # where a glyph asks
            if not (m.ink and m.kind == "stroke"):
                continue
            crossing = cross < 1 and any(not k.ink and k.kind == "stroke" and k.key == m.key for k in marks)
            for j, sub in enumerate(m.subs):
                if close < 1 and sub.smooth_loop:   # where the pen closes a ring, fading out over
                    s = arclen(sub.pts, True)         # CLOSE units either side of its start
                    d = np.abs(s[:-1] - s[loop_start(sub.pts, rng, f"{m.key}#{j}")])
                    v = close + (1 - close) * np.clip(np.minimum(d, s[-1] - d) / self.CLOSE, 0, 1)
                    spots += [(x, y, c, m.width / 2) for (x, y), c in zip(sub.pts[::2], v[::2]) if c < 1]
                pts = sub.pts[::2]
                if crossing:            # a line that a knockout frees: it crosses others out
                    spots += [(x, y, cross, m.width / 2) for x, y in pts]
                role = (arrows or {}).get((i, j))
                if role and head < 1:   # an arrowhead, and its shaft for `reach` arm lengths
                    near = np.linalg.norm(pts - role[1], axis=1) <= (np.inf if role[0] == "head" else reach * role[2])
                    spots += [(x, y, head, m.width / 2) for x, y in pts[near]]
        f = self.PPU
        field = np.ones((int(round(shape[0] / ppu * f)), int(round(shape[1] / ppu * f))), np.float32)
        for x, y, v, hw in sorted(spots, key=lambda q: -q[2]):     # the lowest calm on top
            cv2.circle(field, (int(round(x * f)), int(round(y * f))), int(round((hw + 0.4) * f)), float(v), -1)
        self.field = cv2.GaussianBlur(field, (0, 0), 0.5 * f)

    def _channel(self, gap, s, most, half=0.3, least=0.5):
        """The gaps along a line where a facing line runs alongside it for at least `least`
        units, and the white between them does not widen away (as it does from a corner)."""
        out = np.full(len(gap), most)
        hit = gap < most
        k = 0
        while k < len(gap):
            if not hit[k]:
                k += 1
                continue
            j = k
            while j + 1 < len(gap) and hit[j + 1]:
                j += 1
            if s[j] - s[k] >= least:
                for i in range(k, j + 1):
                    a = max(k, int(np.searchsorted(s, s[i] - half)))
                    b = min(j, int(np.searchsorted(s, s[i] + half)))
                    if b <= a or abs(gap[b] - gap[a]) <= self.WEDGE * (s[b] - s[a]):
                        out[i] = gap[i]
            k = j + 1
        return out

    @staticmethod
    def _gap(ink, pts, dirs, d, ppu, most):
        """Width of the white from each point's own ink, along its direction, to the next ink."""
        h, w = ink.shape
        q = np.round((pts[:, None, :] + dirs[:, None, :] * d[None, :, None]) * ppu).astype(int)
        inside = (q[..., 0] >= 0) & (q[..., 0] < w) & (q[..., 1] >= 0) & (q[..., 1] < h)
        v = np.zeros(inside.shape, bool)
        v[inside] = ink[q[..., 1][inside], q[..., 0][inside]]
        first_white = np.argmax(~v, 1)
        after = v & (np.arange(len(d))[None] > first_white[:, None])
        found = (~v).any(1) & after.any(1)
        return np.where(found, (np.argmax(after, 1) - first_white) * (d[1] - d[0]), most)

    def at(self, pts):
        f, (h, w) = self.PPU, self.field.shape
        x = np.clip(pts[:, 0] * f, 0, w - 1.001)
        y = np.clip(pts[:, 1] * f, 0, h - 1.001)
        x0, y0 = x.astype(int), y.astype(int)
        fx, fy = x - x0, y - y0
        F = self.field
        return ((F[y0, x0] * (1 - fx) + F[y0, x0 + 1] * fx) * (1 - fy)
                + (F[y0 + 1, x0] * (1 - fx) + F[y0 + 1, x0 + 1] * fx) * fy).astype(float)


def render(name, vb, body_svg, ppu=100, pen=None, intensity=None):
    """The hand-drawn ink mask (uint8, 255 = ink) of a clean source SVG, at an intensity
    (default INTENSITY) or with a given pen (then without the calm field)."""
    if pen is None:
        pen, steady = pen_for(name, intensity), pen_for(name, 1.0)
        steady = pen if steady == pen else steady
    else:
        steady = pen
    size = int(round(vb * ppu))
    shape = (size, size)
    marks = parse_source(body_svg)
    clean_box = _ink_box(_paint_clean(marks, shape, ppu), ppu)
    arrows = _arrows(marks) if pen.head_calm < 1 else {}
    _force_ends(marks, pen, arrows)
    calm = None if steady is pen else Calm(marks, shape, ppu, head=pen.head_calm, reach=pen.head_reach,
                                           cross=pen.cross_calm, arrows=arrows, close=pen.close_calm,
                                           rng=Rng(SAME_HAND.get(name, name)))
    hand = Hand(name, vb, pen, steady, calm)

    # 1. geometry, keyed by the source geometry (a knockout moves with the stroke it frees)
    for m in marks:
        if m.kind == "fill" and m.clip:
            m.subs = [hand.deform_cell(sub) for sub in m.subs]
        else:
            m.subs = [hand.deform(sub, f"{m.key}#{j}") for j, sub in enumerate(m.subs)]
        if m.clip:
            m.clip = [hand.deform(sub, f"{k}#{j}") for k, subs in m.clip for j, sub in enumerate(subs)]
    _joints(marks, hand)

    # 2. draw; if the hand strayed out of the glyph's padding, draw it again a little smaller
    #    (again if a blob or a swell still reaches out; never below 0.9 in all)
    canvas = _paint_hand(marks, hand, shape, ppu)
    a, total = np.array(ANCHORS.get(name, (vb / 2, vb / 2)), float), 1.0
    for _ in range(4):
        k = max(_fit(clean_box, _ink_box(canvas, ppu), hand, marks), 0.9 / total)
        if k >= 1.0:
            break
        total *= k
        for m in marks:
            for sub in m.subs + (m.clip or []):
                sub.pts = a + k * (sub.pts - a)
        canvas = _paint_hand(marks, hand, shape, ppu)
    return _ink(canvas, ppu)


def _ink(canvas, ppu, radius=0.06, pocket=0.06):
    """Ink settles into the sharp inner corners where strokes overlap (a closing, far smaller
    than any gap the glyph keeps) and fills the tiny pockets of white (below `pocket` square
    units; the smallest counter of a clean glyph has more than 2) that strokes close off."""
    r = max(1, int(round(radius * ppu)))
    k = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * r + 1, 2 * r + 1))
    out = cv2.morphologyEx(canvas, cv2.MORPH_CLOSE, k)
    n, lab, stats, _ = cv2.connectedComponentsWithStats((out <= 127).astype(np.uint8), connectivity=4)
    edge = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]])).tolist())
    tiny = [i for i in range(1, n) if i not in edge and stats[i, cv2.CC_STAT_AREA] < pocket * ppu * ppu]
    if tiny:
        out[np.isin(lab, tiny)] = 255
    return out


def render_clean(vb, body_svg, ppu=100):
    """The clean source's ink mask, drawn the plain way (for comparisons)."""
    size = int(round(vb * ppu))
    return _paint_clean(parse_source(body_svg), (size, size), ppu)


def topology(mask, ppu, min_area=0.03):
    """(ink parts, white counters) of a mask, ignoring specks below min_area square units."""
    least = min_area * ppu * ppu
    ink = (mask > 127).astype(np.uint8)
    n, _, stats, _ = cv2.connectedComponentsWithStats(ink, connectivity=8)
    parts = int(np.sum(stats[1:, cv2.CC_STAT_AREA] >= least))
    n, lab, stats, _ = cv2.connectedComponentsWithStats(1 - ink, connectivity=4)
    edge = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]])))
    holes = sum(1 for i in range(1, n) if i not in edge and stats[i, cv2.CC_STAT_AREA] >= least)
    return parts, holes


def _paint_hand(marks, hand, shape, ppu):
    pen = hand.pen
    # what the pen draws; a knockout ends the earlier strokes it crosses
    ops = []   # [mark, subs (fill) or [Path] (stroke)]
    for m in marks:
        if m.kind == "fill":
            subs = m.subs
            if m.ink and not m.outlined and not m.clip:
                dot = max(np.ptp(np.vstack([s.pts for s in subs]), axis=0)) < 7.0
                subs = [blob(hand, s, f"{m.key}#{j}", dot) for j, s in enumerate(subs)]
            ops.append([m, subs])
        else:
            ops.append([m, [Path(s.pts, s.corners, s.closed, f"{m.key}#{j}", s, *s.ends)
                            for j, s in enumerate(m.subs)]])
        if not m.ink:
            if m.kind == "stroke":
                # the gap around the stroke this knockout frees (drawn later, same geometry)
                freed = next((x for x in marks if x.ink and x.kind == "stroke" and x.key == m.key), None)
                w_ink = freed.width if freed else 0.0
                m.band = w_ink / 2 + pen.gap * (m.width - w_ink) / 2
            _knock_out(ops[:-1], m, hand, shape, ppu)

    # paint in order
    canvas = np.zeros(shape, np.uint8)
    for m, payload in ops:
        value = 255 if m.ink else 0
        if m.kind == "fill":
            _fill(canvas, payload, m.clip, ppu, value)
            continue
        for path in payload:
            if not m.ink:
                draw_band(canvas, path.sub, m.band, ppu, 0)
            elif path.closed:
                draw_pen(canvas, hand.loop_stroke(path.sub, m.width, path.key), hand, ppu)
            else:
                draw_pen(canvas, hand.open_stroke(path.pts, path.corners, m.width, path.key,
                                                  path.start, path.end), hand, ppu)
    return canvas


def _paint_clean(marks, shape, ppu):
    """The clean source as the importer saw it before: round-capped strokes of even width."""
    canvas = np.zeros(shape, np.uint8)
    for m in marks:
        value = 255 if m.ink else 0
        if m.kind == "fill":
            _fill(canvas, m.subs, [s for _, subs in m.clip for s in subs] if m.clip else None, ppu, value)
        else:
            for sub in m.subs:
                draw_band(canvas, sub, m.width / 2, ppu, value)
    return canvas


def _fill(canvas, subs, clip, ppu, value):
    if not clip:
        fill_subs(canvas, subs, ppu, value)
        return
    layer, inside = np.zeros_like(canvas), np.zeros_like(canvas)
    fill_subs(layer, subs, ppu, 255)
    fill_subs(inside, clip, ppu, 255)
    canvas[(layer > 0) & (inside > 0)] = value


def _ink_box(mask, ppu):
    ys, xs = np.nonzero(mask)
    return np.array([xs.min(), ys.min(), xs.max() + 1, ys.max() + 1], float) / ppu


def _fit(clean, drawn, hand, marks, tol=0.15):
    """Scale factor about the glyph's anchor that keeps the drawn ink inside the source's safe
    zone: the smallest padding of the clean glyph, less `tol`. Line widths do not scale, so
    only the part of the reach beyond the widest pen's radius is scaled away."""
    vb = hand.vb
    pad = min(clean[0], clean[1], vb - clean[2], vb - clean[3]) - tol
    box = (pad, pad, vb - pad, vb - pad)
    a = np.array(ANCHORS.get(hand.name, (vb / 2, vb / 2)), float)
    widths = [m.width for m in marks if m.kind == "stroke" and m.ink]
    e = hand.nib_axes(max(widths))[0] if widths else 0.0
    k = 1.0
    for i, sign in ((0, -1), (1, -1), (2, 1), (3, 1)):
        dh = sign * (drawn[i] - a[i % 2])
        dc = sign * (box[i] - a[i % 2])
        if dh > dc and dh - e > 1e-6:
            k = min(k, max(0.9, (dc - e) / (dh - e)))
    return k


def _knock_out(ops, ko, hand, shape, ppu):
    """Ends every earlier ink stroke where its pen would enter the knockout, with a lifted
    (tapering) end, so the gap looks left out rather than cut."""
    mask = np.zeros(shape, np.uint8)
    if ko.kind == "fill":
        fill_subs(mask, ko.subs, ppu, 255)
    else:
        for sub in ko.subs:
            draw_band(mask, sub, ko.band, ppu, 255)
    dist = cv2.distanceTransform((mask == 0).astype(np.uint8), cv2.DIST_L2, 5) / ppu
    h, w = shape
    for op in ops:
        m, payload = op
        if m.kind != "stroke" or not m.ink:
            continue
        # a tapered end reaches about this far beyond its centerline
        reach = hand.nib_axes(m.width)[0] * hand.pen.lift_end[1] + 0.03
        new = []
        for path in payload:
            ip = np.clip(np.round(path.pts * ppu).astype(int), 0, [w - 1, h - 1])
            res = _split(path, dist[ip[:, 1], ip[:, 0]] >= reach, 2.0 * m.width)   # no stubs
            new += [path] if res is None else res
        op[1] = new


def _arrows(marks, tol=0.05):
    """The arrows of a source, {(mark, sub): (role, tip, arm)}: an arrowhead ("head") is an open
    stroke with one corner, the tip, between its two arms; its shaft ("shaft") is the open stroke
    that ends on the tip. `arm` is the length of the longer arm."""
    subs = [((i, j), s) for i, m in enumerate(marks) if m.kind == "stroke" and m.ink
            for j, s in enumerate(m.subs) if not s.closed]
    out = {}
    for kh, h in subs:
        inner = [c for c in h.corners if 0 < c < len(h.pts) - 1]
        if len(inner) != 1:
            continue
        tip = h.pts[inner[0]]
        arm = max(np.linalg.norm(h.pts[0] - tip), np.linalg.norm(h.pts[-1] - tip))
        for ks, s in subs:
            if ks != kh and min(np.linalg.norm(s.pts[0] - tip), np.linalg.norm(s.pts[-1] - tip)) < tol:
                out[kh], out[ks] = ("head", tip, arm), ("shaft", tip, arm)
    return out


def _force_ends(marks, pen, arrows):
    """The starts and ends a glyph's pen forces on its open strokes: Pen.ends, and with
    head_calm below 1 open arrowheads (arms that land and stop, on a shaft that lifts at the
    tip). A joint (_joints) or a knockout can still end a stroke otherwise."""
    heads = pen.head_calm < 1
    if not (heads or any(pen.ends)):
        return
    for i, m in enumerate(marks):
        if m.kind != "stroke" or not m.ink:
            continue
        for j, sub in enumerate(m.subs):
            if sub.closed:
                continue
            role, want = arrows.get((i, j)), (None, None)
            if role and role[0] == "head":
                want = ("land", "stop")
            elif role:                  # the shaft lifts at the tip, whichever way it is drawn
                at_start = np.linalg.norm(sub.pts[0] - role[1]) < np.linalg.norm(sub.pts[-1] - role[1])
                want = ("soft", None) if at_start else (None, "lift")
            sub.ends = tuple(w or e for w, e in zip(want, pen.ends))


def _joints(marks, hand):
    """How an open stroke ends where it meets another one. Where it ends on another stroke's
    line (a T-joint), the hand lifts the pen as it arrives, so that the end does not bulge out
    on the far side, or runs on across the line a little. A stroke that meets another one at
    that stroke's end or corner (an arrow tip, a corner drawn in two strokes) keeps its own
    ends."""
    pen, r = hand.pen, hand.rng
    strokes = [m for m in marks if m.kind == "stroke" and m.ink]
    for m in strokes:
        for j, sub in enumerate(m.subs):
            if sub.closed:
                continue
            key = f"{m.key}#{j}"
            pts, ends = sub.pts, list(sub.ends)
            for end in (0, 1):
                p, q = (pts[0], pts[min(3, len(pts) - 1)]) if end == 0 else (pts[-1], pts[max(-4, -len(pts))])
                d = p - q
                d /= max(np.linalg.norm(d), 1e-9)
                kind = _joint_kind(p, d, sub, strokes, m.width)
                if kind is None:
                    continue
                ends[end] = "soft" if end == 0 else "lift"
                if kind != "cross" or r.u(key, "joint", end) >= pen.p_joint_overshoot:
                    continue
                ov = r.between(hand.mix("joint_overshoot", float(hand.calm_at(p[None])[0])), key, "jointlen", end)
                k = max(1, int(math.ceil(ov / SAMPLE)))
                ext = p + d * (np.arange(1, k + 1) * ov / k)[:, None]
                if end == 0:
                    pts = np.vstack([ext[::-1], pts])
                    sub.corners = [c + k for c in sub.corners]
                else:
                    pts = np.vstack([pts, ext])
            sub.pts, sub.ends = pts, tuple(ends)


def _joint_kind(p, d, own, strokes, width, tol=0.3):
    """None if the end at p (pointing along d) is free or meets another stroke at its end or
    corner; "cross" if it ends on another stroke's line clear of its ends and corners, at an
    angle, from outside any loop (a hand may run on across it); "onto" otherwise."""
    kinds = []
    for m in strokes:
        for sub in m.subs:
            if sub is own:
                continue
            dist = np.linalg.norm(sub.pts - p, axis=1)
            i = int(np.argmin(dist))
            if dist[i] > tol * width:
                continue
            s = arclen(sub.pts, sub.closed)
            L = s[-1]
            to_end = math.inf if sub.closed else min(s[i], L - s[i])
            to_corner = min([min(abs(s[i] - s[c]), L - abs(s[i] - s[c])) if sub.closed else abs(s[i] - s[c])
                             for c in sub.corners] or [math.inf])
            if min(to_end, to_corner) < 0.5 * width:
                return None
            t = np.gradient(sub.pts, axis=0)[i]
            t /= max(np.linalg.norm(t), 1e-9)
            across = abs(float(t @ d)) < math.cos(math.radians(35))
            clear = min(to_end, to_corner) >= 1.2 * width
            into = sub.closed and cv2.pointPolygonTest(sub.pts.astype(np.float32).reshape(-1, 1, 2),
                                                        tuple(map(float, p + 0.5 * d)), False) > 0
            kinds.append("cross" if across and clear and not into else "onto")
    if not kinds:
        return None
    return "onto" if "onto" in kinds else "cross"
