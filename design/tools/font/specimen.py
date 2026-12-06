"""Specimens of font/hand_regular.ttf -> font/specimen_light.png, font/specimen_dark.png.

Run:  python3 specimen.py [FONT] [OUTDIR]   (needs Pillow)
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

FONT_DIR = Path(__file__).resolve().parent.parent.parent / 'font'
f = sys.argv[1] if len(sys.argv) > 1 else str(FONT_DIR / 'hand_regular.ttf')
out = Path(sys.argv[2]) if len(sys.argv) > 2 else FONT_DIR
lines = [(64, "ABCDEFGHIJKLMNOPQRSTUVWXYZ"), (64, "abcdefghijklmnopqrstuvwxyz"),
         (64, "ÄÖÜ äöüß ẞ ÀÉÎÕÅ àéîõå ÆØÇÞÐ æøçþð Œœ"),
         (52, "ĀĄĆČĎĐĘĚĞĢĦĪĮİĲĶĹĽĿŁŃŅŇŐŔŘŚŞŠȘȚŤŦŮŰŲŴŶŹŻŽ"),
         (52, "āąćčďđęěğģħīįıĳķĺľŀłńņňőŕřśşšșțťŧůűųŵŷźżž ȷ"),
         (64, ".,:;!?¡¿ \"„“” ‚‘’' / \\ | ( ) [ ] < > · … - – — _"),
         (64, "0123456789 & % + − = × € $ § © ° « » @ # *"),
         (72, "umweg. du gehst gerade vorbei an"), (72, "Wohin? Angekommen. Schön war's."),
         (40, "Kunst im öffentlichen Raum – Brunnen, Bäume & historische Gebäude, 2,4 km · 38 min · +12 min"),
         (40, "Dvořák-Park · Petőfi Sándor · Łódź · Kraków · Ștefan cel Mare · Žižkov · Ĳsselmeer"),
         (40, "tabular: 1 111 m · 8 888 m · 12:05 · 10:10 · 4 567 m"),
         (28, "loswandern · wie sehr darf's ein Umweg sein? · Straße · Sehenswürdigkeit")]
W = 1800
H = sum(int(s * 1.9) for s, _ in lines) + 60
for theme, bg, fg in (("light", "#FBF8EC", "#17171A"), ("dark", "#14151A", "#ECE8DA")):
    img = Image.new("RGB", (W, H), bg); d = ImageDraw.Draw(img)
    y = 30
    for size, t in lines:
        font = ImageFont.truetype(f, size)
        asc, desc = font.getmetrics()
        d.line((30, y + asc, W - 30, y + asc), fill="#c9c4b4" if theme == "light" else "#33343c")
        d.text((30, y), t, font=font, fill=fg)
        assert d.textlength(t, font=font) < W - 60, f"line too long for the specimen: {t}"
        y += int(size * 1.9)
    img.save(out / f"specimen_{theme}.png")
