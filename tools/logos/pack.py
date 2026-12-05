"""Builds the brand pack Yarn downloads when it's opened (docs/brandpack, served by GitHub Pages):
pack.json (sender-ID prefixes with their brand, corrections for sender IDs a prefix matched wrongly,
and each logo's SHA-256) and the logo images.

    python tools/logos/pack.py

Run it after adding logos (brands.py, choices.py, build). The version only changes when the content does.
Publishing is a push of docs/brandpack to main: the Android workflow skips docs/**, so no app build or
release follows, and phones pick the pack up the next time Yarn is opened (the site caches for 10 minutes).
"""
import hashlib
import json
import os
import shutil
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, HERE)
from brands import NEW, ALIASES, FIXES, SPAM  # noqa: E402

ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "logos")
OUT = os.path.join(ROOT, "docs", "brandpack")
OUT_LOGOS = os.path.join(OUT, "logos")


def sha(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def main():
    brands = []
    for name, _domain, prefixes, *_ in NEW:
        brands += [[p, name] for p in dict.fromkeys(prefixes)]
    for name, prefixes in ALIASES:
        brands += [[p, name] for p in prefixes]
    # One entry per prefix, longest first (the app also sorts them).
    seen = {}
    for p, n in brands:
        seen.setdefault(p, n)
    brands = sorted(([p, n] for p, n in seen.items()), key=lambda e: (-len(e[0]), e[0]))
    logos = {f[:-5]: sha(os.path.join(ASSETS, f)) for f in sorted(os.listdir(ASSETS)) if f.endswith(".webp")}

    path = os.path.join(OUT, "pack.json")
    old = json.load(open(path)) if os.path.exists(path) else {}
    # Exact sender IDs that a prefix matched to the wrong business: the right name, or "" for none.
    fixes = {sid: name for sid, name in sorted(FIXES.items())}
    # Sender IDs reported as spam (never applied to a known brand by the app).
    spam = sorted(set(SPAM))
    content = {"format": 1, "brands": brands, "fixes": fixes, "spam": spam, "logos": logos}
    unchanged = {k: old.get(k) for k in content} == content
    version = old.get("version") if unchanged else int(time.strftime("%Y%m%d%H%M%S", time.gmtime()))
    pack = {"format": 1, "version": version, "brands": brands, "fixes": fixes, "spam": spam, "logos": logos}

    os.makedirs(OUT_LOGOS, exist_ok=True)
    copied = 0
    for key, digest in logos.items():
        dest = os.path.join(OUT_LOGOS, key + ".webp")
        if not os.path.exists(dest) or sha(dest) != digest:
            shutil.copyfile(os.path.join(ASSETS, key + ".webp"), dest)
            copied += 1
    for f in os.listdir(OUT_LOGOS):
        if f[:-5] not in logos:
            os.remove(os.path.join(OUT_LOGOS, f))
    with open(path, "w") as f:
        json.dump(pack, f, separators=(",", ":"), ensure_ascii=False)
    size = os.path.getsize(path)
    print(f"version {version} ({'unchanged' if unchanged else 'new'}); {len(brands)} prefixes, {len(fixes)} fixes, {len(spam)} spam, {len(logos)} logos "
          f"({copied} copied); pack.json {size // 1024} KB")


if __name__ == "__main__":
    main()
