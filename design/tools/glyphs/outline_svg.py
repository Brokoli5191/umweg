"""Turn stroke-based glyph sources into fill-only, single-color SVGs (spec: design/glyphs/*.svg).
Method: render the source at high resolution with rsvg-convert, trace contours with OpenCV, simplify,
write one <path> with nonzero winding. Needs rsvg-convert, numpy, opencv-python.
Usage: python3 outline_svg.py <out_dir>"""
import os, subprocess, sys, tempfile
import cv2, numpy as np
import glyph_defs as g

PX_PER_UNIT = 100           # 24-unit glyph -> 2400 px
EPS_UNITS = 0.012           # max deviation of the simplified outline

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

def fill_svg(vb, d, color="#000"):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vb} {vb}" width="{vb}" height="{vb}">'
            f'<path fill="{color}" d="{d}"/></svg>\n')

def main(out):
    gl, src_dir = os.path.join(out, "glyphs"), os.path.join(out, "glyphs-src")
    icon = os.path.join(out, "app-icon")
    for p in (gl, src_dir, icon):
        os.makedirs(p, exist_ok=True)
    report = []
    for name, (vb, w, body) in sorted(g.G.items()):
        src = source_svg(vb, w, body)
        open(os.path.join(src_dir, f"{name}.svg"), "w").write(src + "\n")
        d, bb = trace(src, vb)
        open(os.path.join(gl, f"{name}.svg"), "w").write(fill_svg(vb, d))
        pad = min(bb[0], bb[1], vb - bb[2], vb - bb[3])
        report.append((name, vb, round(pad, 2), len(d)))
    # app icon: 108 canvas, safe zone 21..87
    icon_body = f'<path d="{g.APP_ICON}"/>'
    src = source_svg(108, 6.6, icon_body)
    open(os.path.join(src_dir, "app_icon.svg"), "w").write(src + "\n")
    d, bb = trace(src, 108, px_per_unit=24, eps_units=0.05)
    open(os.path.join(icon, "foreground.svg"), "w").write(fill_svg(108, d, g.PEN))
    open(os.path.join(icon, "monochrome.svg"), "w").write(fill_svg(108, d))
    open(os.path.join(icon, "background.txt"), "w").write("#FBF8EC\n")
    report.append(("app_icon", 108, "safe zone 21..87 -> bbox " + ", ".join(f"{v:.1f}" for v in bb), len(d)))
    for r in report:
        print(*r)

if __name__ == "__main__":
    main(sys.argv[1])
