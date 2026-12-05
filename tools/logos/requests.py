"""Logo requests from the Yarn app (a Google Form whose answers are published as CSV): lists the ones not
handled yet, and says for each whether Yarn already knows its sender ID.

Three kinds arrive: requests for a missing logo; corrections ("Wrong name or logo?" in the app), whose
Name answer starts with "WRONG:" and says what Yarn showed and, if the user knew, who it really is; and
spam reports (Name answer "SPAM", sender ID only), sent when someone reports a business as spam.
A correction is fixed for everyone with an entry in FIXES (brands.py); a spam report, once checked (a
known brand's offers aren't spam for everyone), by adding the ID to SPAM. Both are published in the pack.

    python3 tools/logos/requests.py <published-csv-url>             # list new requests
    python3 tools/logos/requests.py <published-csv-url> --done      # mark everything listed as handled

The CSV link isn't kept in the repository (anyone with it could read the requests); pass it in.
Handled requests are remembered in requests_done.txt (timestamp and sender ID only).
"""
import csv, io, os, re, sys, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from brands import FIXES, SPAM  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
DONE = os.path.join(HERE, "requests_done.txt")
KOTLIN = os.path.join(HERE, "..", "..", "core", "intelligence", "src", "main", "kotlin", "app", "yarn", "intelligence", "SenderNames.kt")


def known_prefixes():
    return dict(re.findall(r'Brand\("([A-Z0-9]+)", "([^"]+)"', open(KOTLIN).read()))


def brand_for(token, prefixes):
    hits = [(p, n) for p, n in prefixes.items() if token.startswith(p)]
    return max(hits, key=lambda h: len(h[0]))[1] if hits else None


def main():
    url = sys.argv[1]
    rows = list(csv.DictReader(io.StringIO(urllib.request.urlopen(url, timeout=30).read().decode("utf-8"))))
    done = set(open(DONE).read().split("\n")) if os.path.exists(DONE) else set()
    prefixes = known_prefixes()
    new = [r for r in rows if f"{r['Timestamp']}|{r['Sender ID']}" not in done and r["Sender ID"] != "TESTID"]
    for r in new:
        sid = r["Sender ID"].strip().upper()
        parts = [p for p in sid.split("-") if p]
        token = parts[1] if len(parts) >= 2 else (parts[0] if parts else "")
        brand = brand_for(token, prefixes)
        kind = "CORRECTION" if r["Name"].startswith("WRONG:") else "SPAM-REPORT" if r["Name"] == "SPAM" else "request"
        fix = f"  fix={FIXES[token]!r}" if token in FIXES else ""
        fix += "  SPAM-LISTED" if token in SPAM else ""
        print(f"{r['Timestamp']}  [{kind}]  {sid}  name={r['Name']!r}  version={r['Yarn Version']}  known={brand or '-'}{fix}")
        if r["Message"]:
            print(f"    message: {r['Message']}")
    fixes = sum(1 for r in new if r["Name"].startswith("WRONG:"))
    spam = sum(1 for r in new if r["Name"] == "SPAM")
    print(f"{len(new)} new request(s): {fixes} correction(s), {spam} spam report(s)")
    if "--done" in sys.argv:
        with open(DONE, "a") as f:
            for r in rows:
                key = f"{r['Timestamp']}|{r['Sender ID']}"
                if key not in done:
                    f.write(key + "\n")
        print("marked as handled")


if __name__ == "__main__":
    main()
