import os, subprocess, sys, tempfile
from PIL import Image, ImageDraw, ImageFont

ORDER = ["cat_art","cat_tree","cat_historic","cat_curiosity","cat_fountain","cat_park","cat_notable",
         "marker_start","marker_destination","marker_position","marker_rail_stop",
         "turn_straight","turn_slight_left","turn_left","turn_sharp_left","turn_slight_right","turn_right","turn_sharp_right",
         "turn_uturn","turn_arrive","turn_stairs","turn_generic",
         "ui_plus","ui_close","ui_search","ui_recenter","ui_eye","ui_eye_off","ui_settings","ui_back",
         "ui_external_link","ui_info","ui_end","glyph_notification"]
THEMES = {"light": ("#FBF8EC", "#2236C4", "#86837A"), "dark": ("#14151A", "#8FA3FF", "#9C998F")}

def render(svg_path, color, px):
    txt = open(svg_path).read().replace('fill="#000"', f'fill="{color}"')
    with tempfile.TemporaryDirectory() as td:
        s, p = os.path.join(td, "a.svg"), os.path.join(td, "a.png")
        open(s, "w").write(txt)
        subprocess.run(["rsvg-convert", "-w", str(px), "-h", str(px), "-o", p, s], check=True)
        return Image.open(p).convert("RGBA")

def sheet(design, out, theme, cell=150, icon=96, cols=7):
    bg, pen, muted = THEMES[theme]
    rows = (len(ORDER) + cols - 1) // cols
    img = Image.new("RGB", (cols * cell, rows * cell + 10), bg)
    dr = ImageDraw.Draw(img)
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 12)
    except Exception:
        font = ImageFont.load_default()
    for i, name in enumerate(ORDER):
        x, y = (i % cols) * cell, (i // cols) * cell
        im = render(os.path.join(design, "glyphs", f"{name}.svg"), pen, icon)
        img.paste(im, (x + (cell - icon) // 2, y + 12), im)
        small = render(os.path.join(design, "glyphs", f"{name}.svg"), pen, 24)
        img.paste(small, (x + cell - 30, y + 6), small)
        dr.text((x + cell // 2, y + cell - 22), name, fill=muted, font=font, anchor="mm")
    img.save(out)

def icon_preview(design, out):
    fg = render(os.path.join(design, "app-icon", "foreground.svg"), "#2236C4", 432)
    base = Image.new("RGBA", (432 * 2 + 60, 432 + 40), "#E8E4D6")
    for k, (bgc, col) in enumerate((("#FBF8EC", "#2236C4"), ("#1C1D24", "#8FA3FF"))):
        tile = Image.new("RGBA", (432, 432), bgc)
        f = render(os.path.join(design, "app-icon", "monochrome.svg"), col, 432)
        tile.paste(f, (0, 0), f)
        mask = Image.new("L", (432, 432), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, 431, 431), fill=255)   # circular launcher mask
        base.paste(tile, (20 + k * (432 + 20), 20), mask)
    base.save(out)

if __name__ == "__main__":
    # usage: python3 preview.py <design_dir> <out_dir> [--app-icon]
    d, o = [a for a in sys.argv[1:] if a != "--app-icon"][:2]
    os.makedirs(o, exist_ok=True)
    sheet(d, os.path.join(o, "glyphs_light.png"), "light")
    sheet(d, os.path.join(o, "glyphs_dark.png"), "dark")
    if "--app-icon" in sys.argv[1:]:
        icon_preview(d, os.path.join(o, "app_icon.png"))
