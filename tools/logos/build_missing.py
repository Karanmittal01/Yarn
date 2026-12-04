"""Builds the logos picked in choices.py that the app doesn't have yet, and a preview sheet of them as the app clips
them (look at it before publishing).

    python3 tools/logos/build_missing.py <preview-path-prefix>
"""
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE); os.chdir(HERE)
from process import fit, RAW
from choices import C, TUNE
from PIL import Image, ImageDraw, ImageFont
ASSETS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "logos")
todo = [s for s in C if C[s] and not os.path.exists(f"{ASSETS}/{s}.webp")]
built = []
for s in todo:
    r = fit(os.path.join(RAW, f"{s}.{C[s]}.png"), **TUNE.get(s, {}))
    if not r:
        print("could not fit", s); continue
    img = r[0]
    img.save(f"{ASSETS}/{s}.webp", "WEBP", quality=86, method=6)
    built.append((s, img))
print(len(built), "built")
font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 12)
COLS, CW, CH, D = 12, 150, 150, 104
per = COLS * 6
for page in range((len(built) + per - 1) // per):
    chunk = built[page * per:(page + 1) * per]
    sheet = Image.new("RGB", (COLS * CW, ((len(chunk) + COLS - 1) // COLS) * CH), (245, 245, 245))
    d = ImageDraw.Draw(sheet)
    for i, (s, img) in enumerate(chunk):
        x, y = (i % COLS) * CW, (i // COLS) * CH
        m = Image.new("L", (D, D), 0); ImageDraw.Draw(m).ellipse((0, 0, D - 1, D - 1), fill=255)
        sheet.paste(img.convert("RGB").resize((D, D)), (x + (CW - D) // 2, y + 8), m)
        d.text((x + 6, y + 120), s[:22], fill=(0, 0, 0), font=font)
    sheet.save(f"{sys.argv[1]}_{page + 1}.png"); print(f"{sys.argv[1]}_{page + 1}.png")
