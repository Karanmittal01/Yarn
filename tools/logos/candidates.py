"""Fetches logo candidates (website icon, Play Store icon, the site's own icons) for brands in brands.py and
draws a sheet to choose from: W, P and S for each, with the Play app's title to spot a wrong app.

    python3 tools/logos/candidates.py <sheet.png> "Brand name" ["Another brand" ...]
"""
import os, sys
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE); os.chdir(HERE)
import fetch, fetch_site  # noqa: E402
from brands import EXISTING, NEW  # noqa: E402


def main():
    out, names = sys.argv[1], sys.argv[2:]
    by = {e[0]: e for e in EXISTING + NEW}
    os.makedirs(fetch.RAW, exist_ok=True)
    cells = []
    for n in names:
        e = by[n]
        slug, meta = fetch.work((e[0], e[1]) + ((e[3],) if len(e) > 3 else ()))
        fetch_site.work((slug, e[1]))
        title = (meta.get("play") or {}).get("title", "") if isinstance(meta.get("play"), dict) else ""
        cells.append((slug, title))
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 14)
    sheet = Image.new("RGB", (3 * 150 + 20, len(cells) * 190), (235, 235, 235))
    d = ImageDraw.Draw(sheet)
    for i, (slug, title) in enumerate(cells):
        for j, kind in enumerate(("web", "play", "site")):
            p = os.path.join(fetch.RAW, f"{slug}.{kind}.png")
            if os.path.exists(p):
                im = Image.open(p).convert("RGBA"); im.thumbnail((128, 128))
                bg = Image.new("RGBA", (128, 128), (200, 200, 200, 255)); bg.alpha_composite(im, ((128 - im.width) // 2, (128 - im.height) // 2))
                sheet.paste(bg.convert("RGB"), (10 + j * 150, i * 190 + 8))
            d.text((10 + j * 150, i * 190 + 140), "WPS"[j], fill=(80, 80, 80), font=font)
        d.text((40, i * 190 + 140), f"{slug}   P: {title}"[:60], fill=(0, 0, 0), font=font)
    sheet.save(out)
    print(out)


if __name__ == "__main__":
    main()
