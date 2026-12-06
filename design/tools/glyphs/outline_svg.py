"""Turn the glyph sources into fill-only, single-color SVGs (spec: design/glyphs/*.svg).
Glyphs: glyph_defs.py holds the clean stroke drawings (written to glyphs-src/). pen.py draws each one
again by hand, with a fine pen, at 100 px per unit; the ink is traced with OpenCV, smoothed, simplified
and written as one <path> with nonzero winding.
App icon (only with --app-icon): rendered with rsvg-convert and traced as it always was; it is not redrawn.
--intensity X draws with the hand at X instead of pen.INTENSITY (to compare variants; 1.0 = the gentle first pass).
Needs numpy, opencv-python (and rsvg-convert for --app-icon).
Usage: python3 outline_svg.py <design_dir> [--app-icon] [--intensity X]"""
import os, subprocess, sys, tempfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))   # glyph_defs, pen (also under python3 -I)
import cv2, numpy as np
import glyph_defs as g
import pen

PX_PER_UNIT = 100           # 24-unit glyph -> 2400 px
EPS_UNITS = 0.012           # max deviation of the simplified outline
SMOOTH_PX = 1.5             # Gaussian smoothing of a traced glyph contour (px): no pixel stairs
MIN_AREA = 0.03             # traced glyph contours smaller than this (square units) are specks

def source_svg(vb, w, body, color="#000"):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vb} {vb}" width="{vb}" height="{vb}">'
            f'<g fill="none" stroke="{color}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round">'
            f'{body}</g></svg>')

def trace(svg_text, vb, px_per_unit=PX_PER_UNIT, eps_units=EPS_UNITS):
    size = int(vb * px_per_unit)
    with tempfile.TemporaryDirectory() as td:
        src, png = os.path.join(td, "s.svg"), os.path.join(td, "s.png")
        open(src, "w").write(svg_text)
        subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), "-b", "white", "-o", png, src], check=True)
        img = cv2.imread(png, cv2.IMREAD_GRAYSCALE)
    ink = (img < 128).astype(np.uint8) * 255
    contours, hier = cv2.findContours(ink, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    eps = eps_units * px_per_unit
    parts, bbox = [], [1e9, 1e9, -1e9, -1e9]
    for i, c in enumerate(contours):
        is_hole = hier[0][i][3] != -1
        c = cv2.approxPolyDP(c, eps, True).reshape(-1, 2).astype(float)
        if len(c) < 3:
            continue
        c = (c + 0.5) / px_per_unit
        area = 0.5 * np.sum(c[:, 0] * np.roll(c[:, 1], -1) - np.roll(c[:, 0], -1) * c[:, 1])
        if (area < 0) != is_hole:      # outer: positive (clockwise on screen), hole: negative
            c = c[::-1]
        if not is_hole:
            bbox = [min(bbox[0], c[:, 0].min()), min(bbox[1], c[:, 1].min()),
                    max(bbox[2], c[:, 0].max()), max(bbox[3], c[:, 1].max())]
        parts.append("M" + " ".join(f"{g.fmt(x)} {g.fmt(y)}" for x, y in c) + "Z")
    return "".join(parts), bbox

def smooth_contour(c, sigma):
    """Circular Gaussian smoothing of a closed pixel contour (n, 2)."""
    r = int(3 * sigma)
    if sigma <= 0 or len(c) < 2 * r + 2:
        return c
    k = np.exp(-0.5 * (np.arange(-r, r + 1) / sigma) ** 2)
    k /= k.sum()
    ext = np.concatenate([c[-r:], c, c[:r]])
    return np.stack([np.convolve(ext[:, 0], k, "valid"), np.convolve(ext[:, 1], k, "valid")], 1)

def trace_ink(mask, px_per_unit=PX_PER_UNIT, eps_units=EPS_UNITS, smooth_px=SMOOTH_PX, min_area=MIN_AREA):
    """Outline of an ink mask (pen.render) as path data, like trace() but with smoothed contours."""
    contours, hier = cv2.findContours((mask > 127).astype(np.uint8), cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    parts, bbox = [], [1e9, 1e9, -1e9, -1e9]
    for i, c in enumerate(contours):
        is_hole = hier[0][i][3] != -1
        c = smooth_contour(c.reshape(-1, 2).astype(float), smooth_px).astype(np.float32)
        c = cv2.approxPolyDP(c.reshape(-1, 1, 2), eps_units * px_per_unit, True).reshape(-1, 2).astype(float)
        if len(c) < 3:
            continue
        c = (c + 0.5) / px_per_unit
        area = 0.5 * np.sum(c[:, 0] * np.roll(c[:, 1], -1) - np.roll(c[:, 0], -1) * c[:, 1])
        if abs(area) < min_area:
            continue
        if (area < 0) != is_hole:      # outer: positive (clockwise on screen), hole: negative
            c = c[::-1]
        if not is_hole:
            bbox = [min(bbox[0], c[:, 0].min()), min(bbox[1], c[:, 1].min()),
                    max(bbox[2], c[:, 0].max()), max(bbox[3], c[:, 1].max())]
        parts.append("M" + " ".join(f"{g.fmt(x)} {g.fmt(y)}" for x, y in c) + "Z")
    return "".join(parts), bbox

def fill_svg(vb, d, color="#000"):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vb} {vb}" width="{vb}" height="{vb}">'
            f'<path fill="{color}" d="{d}"/></svg>\n')

def main(out, app_icon=False, intensity=None):
    gl, src_dir = os.path.join(out, "glyphs"), os.path.join(out, "glyphs-src")
    for p in (gl, src_dir):
        os.makedirs(p, exist_ok=True)
    report = []
    for name, (vb, w, body) in sorted(g.G.items()):
        src = source_svg(vb, w, body)
        open(os.path.join(src_dir, f"{name}.svg"), "w").write(src + "\n")
        ink = pen.render(name, vb, src, PX_PER_UNIT, intensity=intensity)
        d, bb = trace_ink(ink)
        open(os.path.join(gl, f"{name}.svg"), "w").write(fill_svg(vb, d))
        pad = min(bb[0], bb[1], vb - bb[2], vb - bb[3])
        clean, drawn = pen.topology(pen.render_clean(vb, src, PX_PER_UNIT), PX_PER_UNIT), pen.topology(ink, PX_PER_UNIT)
        note = "" if clean == drawn else f"  CHECK: parts/counters {clean} in the source, {drawn} drawn"
        report.append((name, vb, round(pad, 2), len(d), note))
    if app_icon:
        # app icon: 108 canvas, safe zone 21..87
        icon = os.path.join(out, "app-icon")
        os.makedirs(icon, exist_ok=True)
        icon_body = f'<path d="{g.APP_ICON}"/>'
        src = source_svg(108, 6.6, icon_body)
        open(os.path.join(src_dir, "app_icon.svg"), "w").write(src + "\n")
        d, bb = trace(src, 108, px_per_unit=24, eps_units=0.05)
        open(os.path.join(icon, "foreground.svg"), "w").write(fill_svg(108, d, g.PEN))
        open(os.path.join(icon, "monochrome.svg"), "w").write(fill_svg(108, d))
        open(os.path.join(icon, "background.txt"), "w").write("#FBF8EC\n")
        report.append(("app_icon", 108, "safe zone 21..87 -> bbox " + ", ".join(f"{v:.1f}" for v in bb), len(d), ""))
    for r in report:
        print(*r)

if __name__ == "__main__":
    args, intensity = sys.argv[1:], None
    if "--intensity" in args:
        i = args.index("--intensity")
        intensity = float(args[i + 1])
        del args[i:i + 2]
    main([a for a in args if a != "--app-icon"][0], app_icon="--app-icon" in args, intensity=intensity)
