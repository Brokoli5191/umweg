from PIL import Image, ImageDraw, ImageFont
f = 'UmwegHand-Regular.ttf'
lines = [(64, "ABCDEFGHIJKLMNOPQRSTUVWXYZ"), (64, "abcdefghijklmnopqrstuvwxyz"),
         (64, "ÄÖÜ äöüß ẞ ÀÉÎÕÅ àéîõå ÆØÇÞÐ æøçþð"), (64, ".,:;!?¡¿ \"„“” ‚‘’' / - – — ( ) ·"), (64, "0123456789 & % + € @ # *"),
         (72, "umweg. du gehst gerade vorbei an"), (72, "Wohin? Angekommen. Schön war's."),
         (40, "Kunst im öffentlichen Raum – Brunnen, Bäume & historische Gebäude, 2,4 km · 38 min · +12 min"),
         (28, "loswandern · wie sehr darf's ein Umweg sein? · Straße · Sehenswürdigkeit")]
W = 1700
H = sum(int(s * 1.9) for s, _ in lines) + 60
for theme, bg, fg in (("light", "#FBF8EC", "#17171A"), ("dark", "#14151A", "#ECE8DA")):
    img = Image.new("RGB", (W, H), bg); d = ImageDraw.Draw(img)
    y = 30
    for size, t in lines:
        font = ImageFont.truetype(f, size)
        asc, desc = font.getmetrics()
        d.line((30, y + asc, W - 30, y + asc), fill="#c9c4b4" if theme == "light" else "#33343c")
        d.text((30, y), t, font=font, fill=fg)
        y += int(size * 1.9)
    img.save(f"specimen_{theme}.png")
