# Business logos

The app shows a logo beside messages from well-known Indian businesses. The logos ship inside the app
(`app/src/main/assets/logos/<key>.webp`, 144 px, about 2 KB each), so nothing is looked up online and no one
learns who messages you. A sender gets a logo only when its registered SMS sender ID matches a brand in
`SenderNames.kt`; the key is the brand name in lower case with only letters and digits ("HDFC Bank" -> `hdfcbank`).

These scripts rebuild them. They need Python 3 with Pillow and NumPy.

1. `brands.py`: every brand with its website and, for brands new to `SenderNames.kt`, its sender-ID prefixes.
2. `fetch.py`, `fetch_site.py`, `fetch_wiki.py`, `fetch_wiki2.py`, `fetch_commons.py`: download candidate icons
   (the website's icon, the Play Store app icon, the Wikipedia or Wikimedia Commons logo) into `raw/`.
3. `choices.py`: which candidate each brand uses (or none), and small crops for icons with banners.
4. `build.py`: fits each mark inside the circle on its own background colour and writes the WebP files.
5. `gen_kotlin.py`: turns the new prefixes in `brands.py` into `SenderNames.kt` entries and checks that no prefix
   steals another brand's sender IDs.

Look at every logo before shipping it: app icons often show a sub-brand ("YONO", "IRIS") or a "NEW" ribbon.

## Rolling out logos without an app release

Yarn also downloads a brand pack from its website each time it is opened (at most every 10 minutes): new
sender-ID prefixes with their brand, and logos it doesn't have or has differently (see
`app/.../data/brandpack/BrandPack.kt`). So a new logo reaches phones without a build:

1. Add it as usual (`brands.py`, `choices.py`, build the WebP into `app/src/main/assets/logos`).
2. `tools/logos/publish.sh "Logos: <names>"` rebuilds `docs/brandpack` (`pack.py`) and pushes only that folder
   to `main`. The Android workflow skips `docs/**`, so nothing is built or released; GitHub Pages serves it in
   about a minute, and phones pick it up the next time Yarn is opened.
3. The same logos ship inside the next release anyway, for phones that are offline.

Downloaded brands only name and show a logo for sender IDs that no built-in brand claims; they never count
towards spam trust or sorting. A logo is kept only if its SHA-256 matches `pack.json`.

## Logo requests from the app

The app's "Request a logo" posts the sender ID, the name Yarn shows, Yarn's version and (unless the user
switches it off) the business's latest message, digits and link paths hidden, to a Google Form. Its answers
are published as CSV (the link is kept out of the repository; anyone with it could read the requests).

1. `python3 tools/logos/requests.py <csv-url>` lists requests not handled yet, and whether Yarn already knows each
   sender ID.
2. For a new brand: add it to `brands.py`, then `python3 tools/logos/candidates.py <sheet.png> "Brand"` and look at
   the sheet; pick in `choices.py`; `python3 tools/logos/build_missing.py <preview>` and look at the preview;
   `python3 tools/logos/gen_kotlin.py`.
3. `tools/logos/publish.sh "Logos: <names>"` puts it on the website (phones get it when Yarn is next opened), then
   `python3 tools/logos/requests.py <csv-url> --done`.

## Corrections ("Wrong name or logo?")

People can report a sender that shows the wrong business (a prefix caught a look-alike ID). The report
arrives in the same form, with its Name answer starting `WRONG:`; `requests.py` lists it as
`[CORRECTION]`. To fix it for everyone without an app update, add the exact six-letter ID to `FIXES` in
`brands.py` with the right business (its logo must exist, built in or in the pack) or `""` for none, then
`publish.sh`. A fix beats every prefix and takes away the built-in brand's spam trust (Yarn 6300+).
Also correct `SenderNames.kt` (an exact entry, or a tighter prefix) so the next version gets it right.

## Spam list

Requests and corrections often come from spam (one-tap requests send everything without a logo). Give
those no logo; add their six-letter IDs to `SPAM` in `brands.py` instead. `publish.sh` puts the list in the
pack, and Yarn 6400+ files those senders under Spam (never a known brand or a contact).

## Spam reports

When someone taps *Report spam* on a business (letter sender IDs only), Yarn sends the form that sender ID
and nothing else, with the Name answer `SPAM`. `requests.py` lists these as `[SPAM-REPORT]`. Add unknown
IDs to `SPAM` after a look; never a known brand's ID (the app ignores the list for known brands anyway).

## Spam rules

`spam_rules.json` holds spam rules Yarn downloads with the pack: phrases (regular expressions, matched
case-insensitively at a word start), how many different ones must appear (`min`), whether the message needs
a link or number (`link`), a `weight` (at most 0.75) and the `reason` shown in the app. They only judge
senders Yarn doesn't know, never contacts, known brands, or transactional (-T) and government (-G)
notices. `"off": true` switches every rule off on every phone at the next refresh.

`pack.py` checks them and writes `core/intelligence/src/test/resources/pack-rules.tsv`; `publish.sh` then
runs the corpus tests with the rules on (every sensitivity, with and without DLT suffixes) and refuses to
publish if a real message would go to Spam. To try a rule first:

    python3 tools/logos/pack.py && ./gradlew -q :core:intelligence:test --tests 'app.yarn.intelligence.RemoteRules*' -i | grep "rule "

When the spam list or the rules change, phones quietly recheck their last 30 days of messages.
