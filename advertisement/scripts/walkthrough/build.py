"""Builds the Yarn walkthrough: timeline, HyperFrames page (index.html), subtitles and the audio mix.

    python3 build.py          # needs vo/*.wav from tools/tts.py (lines.json)
Then render with HyperFrames and mux with FFmpeg (see render.sh).
"""
import html, json, math, os, re, shutil, sys
import numpy as np, soundfile as sf

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import scenes  # noqa: E402

SHOTS = "/home/user/promo/shots"
W, H, FPS = 1080, 1920, 30
SW = 640; SH = round(SW * 2673 / 1233); K = SW / 411
BZ = 16; PW, PH = SW + 2 * BZ, SH + 2 * BZ
PX, PY = (W - PW) // 2, 262
SX, SY = PX + BZ, PY + BZ
LEAD, TAIL, MIN_SCENE = 0.5, 1.1, 4.4
CHAPTER_CARD = 2.6
INTRO_LEN_PAD, OUTRO_PAD = 1.6, 3.2

durs = json.load(open(os.path.join(HERE, "vo", "durations.json")))


def page(x, y):
    return SX + x * K, SY + y * K


def chunks(text, limit=82):
    """Subtitle pieces of at most ~2 lines, split at sentence then comma boundaries."""
    out = []
    for sent in re.split(r"(?<=[.!?])\s+", text.strip()):
        if len(sent) <= limit:
            out.append(sent); continue
        parts, cur = re.split(r"(?<=,)\s+", sent), ""
        for p in parts:
            if cur and len(cur) + 1 + len(p) > limit:
                out.append(cur); cur = p
            else:
                cur = (cur + " " + p).strip()
        if cur: out.append(cur)
    # merge very short neighbours
    merged = []
    for c in out:
        if merged and len(merged[-1]) + 1 + len(c) <= limit and (len(c) < 28 or len(merged[-1]) < 28):
            merged[-1] += " " + c
        else:
            merged.append(c)
    return merged


# ---- Timeline -------------------------------------------------------------------------------------
T = []  # events
t = 0.0
intro_len = durs["intro"] + 0.8 + INTRO_LEN_PAD
T.append(dict(kind="intro", t0=0.0, t1=intro_len, vo="intro", vo_at=0.8, sub=scenes.INTRO["sub"]))
t = intro_len
n = 0
for ci, (title, items) in enumerate(scenes.CHAPTERS):
    T.append(dict(kind="chapter", t0=t, t1=t + CHAPTER_CARD, num=ci + 1, title=title))
    t += CHAPTER_CARD
    for s in items:
        n += 1
        vid = f"s{n:02d}"
        d = max(MIN_SCENE, LEAD + durs[vid] + TAIL)
        T.append(dict(kind="scene", t0=t, t1=t + d, vo=vid, vo_at=t + LEAD, chapter=ci + 1, chapter_title=title, **{**s, "sub": s.get("sub", s["say"])}))
        t += d
outro_len = durs["outro"] + 0.6 + OUTRO_PAD
T.append(dict(kind="outro", t0=t, t1=t + outro_len, vo="outro", vo_at=t + 0.6, sub=scenes.OUTRO["sub"]))
END = t + outro_len
T[0]["vo_at"] = 0.8

# ---- HTML -----------------------------------------------------------------------------------------
os.makedirs(os.path.join(HERE, "shots"), exist_ok=True)
imgs = []
for e in T:
    if e["kind"] == "scene" and e["img"] not in imgs:
        imgs.append(e["img"])
        shutil.copy(os.path.join(SHOTS, e["img"] + ".png"), os.path.join(HERE, "shots", e["img"] + ".png"))

els, js = [], []
add = js.append
esc = html.escape

# Screens: each image once; scenes toggle opacity.
img_id = {name: f"img{i}" for i, name in enumerate(imgs)}
screen_html = "".join(f'<img id="{img_id[n]}" class="scr" src="shots/{n}.png" alt="">' for n in imgs)

# Per-scene overlays inside the screen (highlights, taps, toasts) and above it (labels).
overlay, labels, subs, kickers = [], [], [], []
scene_list = [e for e in T if e["kind"] == "scene"]
for i, e in enumerate(scene_list):
    t0, t1 = e["t0"], e["t1"]
    iid = img_id[e["img"]]
    prev = scene_list[i - 1] if i else None
    cont = prev is not None and abs(prev["t1"] - t0) < 1e-6  # no chapter card in between
    # screen image in/out
    if cont and prev["img"] != e["img"]:
        add(f'tl.set("#{img_id[prev["img"]]}",{{zIndex:1}},{t0:.3f});')
        add(f'tl.fromTo("#{iid}",{{opacity:0,zIndex:2}},{{opacity:1,duration:0.35,ease:"power1.inOut"}},{t0:.3f});')
        add(f'tl.set("#{img_id[prev["img"]]}",{{opacity:0}},{t0 + 0.36:.3f});')
    elif not cont:
        add(f'tl.set(".scr",{{opacity:0,zIndex:1}},{t0 - 0.01:.3f});')
        add(f'tl.set("#{iid}",{{opacity:1,zIndex:2}},{t0 - 0.01:.3f});')
    # zoom
    z = e.get("zoom")
    if z:
        cx, cy, s = z
        X, Y = page(cx, cy)
        tx_, ty_ = 540, 960
        Px, Py = X + (tx_ - X) * 0.75, Y + (ty_ - Y) * 0.75
        tx, ty = Px - s * X, Py - s * Y
        zin = 0.35
        add(f'tl.to("#cam",{{scale:{s:.3f},x:{tx:.1f},y:{ty:.1f},duration:1.2,ease:"power2.inOut"}},{t0 + zin:.3f});')
        add(f'tl.to("#cam",{{scale:{s*1.025:.3f},x:{tx - (s*1.025 - s) * X:.1f},y:{ty - (s*1.025 - s) * Y:.1f},duration:{max(0.5, t1 - t0 - zin - 1.9):.2f},ease:"none"}},{t0 + zin + 1.2:.3f});')
        add(f'tl.to("#cam",{{scale:1,x:0,y:0,duration:0.6,ease:"power2.inOut"}},{t1 - 0.6:.3f});')
    # highlight
    hl = e.get("hl")
    if hl:
        x, y, w, h = hl
        hid = f"hl{i}"
        overlay.append(f'<div id="{hid}" class="hl" style="left:{x*K-4:.1f}px;top:{y*K-4:.1f}px;width:{w*K+8:.1f}px;height:{h*K+8:.1f}px"></div>')
        add(f'tl.fromTo("#{hid}",{{opacity:0,scale:1.12}},{{opacity:1,scale:1,duration:0.45,ease:"back.out(2)"}},{t0 + (1.2 if z else 0.6):.3f});')
        add(f'tl.to("#{hid}",{{opacity:0,duration:0.3}},{t1 - 0.45:.3f});')
    # taps
    taps = []
    for j, (x, y, when) in enumerate(e.get("taps", [])):
        tt = t1 - 0.75 if when == "end" else t0 + when
        taps.append(tt)
        tid = f"tap{i}_{j}"
        overlay.append(f'<div id="{tid}" class="tap" style="left:{x*K-40:.1f}px;top:{y*K-40:.1f}px"><i></i><b></b></div>')
        add(f'tl.fromTo("#{tid}",{{opacity:0}},{{opacity:1,duration:0.08}},{tt - 0.18:.3f});')
        add(f'tl.fromTo("#{tid} i",{{scale:1.5,opacity:0}},{{scale:1,opacity:1,duration:0.18,ease:"power2.out"}},{tt - 0.18:.3f});')
        add(f'tl.fromTo("#{tid} b",{{scale:0.3,opacity:0.7}},{{scale:2.2,opacity:0,duration:0.6,ease:"power2.out"}},{tt:.3f});')
        add(f'tl.to("#{tid}",{{opacity:0,duration:0.2}},{tt + 0.45:.3f});')
    e["tap_times"] = taps
    # toast (Android's own "Code copied" toast)
    if e.get("toast"):
        text, at = e["toast"]
        oid = f"toast{i}"
        overlay.append(f'<div id="{oid}" class="toast">{esc(text)}</div>')
        add(f'tl.fromTo("#{oid}",{{opacity:0,y:16}},{{opacity:1,y:0,duration:0.25}},{t0 + at:.3f});')
        add(f'tl.to("#{oid}",{{opacity:0,duration:0.3}},{min(t1 - 0.3, t0 + at + 2.2):.3f});')
        e["toast_time"] = t0 + at
    # label (callout above the phone)
    lid = f"lab{i}"
    labels.append(f'<div id="{lid}" class="label">{esc(e["label"])}</div>')
    add(f'tl.fromTo("#{lid}",{{opacity:0,y:24}},{{opacity:1,y:0,duration:0.5,ease:"power3.out"}},{t0 + 0.1:.3f});')
    add(f'tl.to("#{lid}",{{opacity:0,y:-12,duration:0.3,ease:"power1.in"}},{t1 - 0.32:.3f});')
    # chip (sender code -> name)
    if e.get("chip"):
        cid = f"chip{i}"
        labels.append(f'<div id="{cid}" class="codechip">{esc(e["chip"])}</div>')
        add(f'tl.fromTo("#{cid}",{{opacity:0,scale:0.9}},{{opacity:1,scale:1,duration:0.4,ease:"back.out(2)"}},{t0 + 2.0:.3f});')
        add(f'tl.to("#{cid}",{{opacity:0,duration:0.3}},{t1 - 0.4:.3f});')

# kicker per chapter + chapter cards
for e in T:
    if e["kind"] == "chapter":
        c = e["num"]
        cid = f"chap{c}"
        kid = f"kick{c}"
        els.append(f'<div id="{cid}" class="chapter"><div class="cnum">{c:02d}</div><div class="ctitle">{esc(e["title"])}</div></div>')
        kickers.append(f'<div id="{kid}" class="kicker">{c:02d} · {esc(e["title"])}</div>')
        t0, t1 = e["t0"], e["t1"]
        add(f'tl.to("#phonewrap",{{opacity:0.18,scale:0.94,duration:0.45,ease:"power2.inOut"}},{t0:.3f});')
        add(f'tl.fromTo("#{cid}",{{opacity:0}},{{opacity:1,duration:0.35}},{t0 + 0.1:.3f});')
        add(f'tl.fromTo("#{cid} .cnum",{{y:60,opacity:0}},{{y:0,opacity:1,duration:0.6,ease:"power3.out"}},{t0 + 0.1:.3f});')
        add(f'tl.fromTo("#{cid} .ctitle",{{y:50,opacity:0}},{{y:0,opacity:1,duration:0.6,ease:"power3.out"}},{t0 + 0.25:.3f});')
        add(f'tl.to("#{cid}",{{opacity:0,y:-30,duration:0.4,ease:"power2.in"}},{t1 - 0.4:.3f});')
        add(f'tl.to("#phonewrap",{{opacity:1,scale:1,duration:0.5,ease:"power2.out"}},{t1 - 0.3:.3f});')
        # kicker visible until next chapter starts
        nxt = [x for x in T if x["kind"] in ("chapter", "outro") and x["t0"] > t0][0]["t0"]
        add(f'tl.fromTo("#{kid}",{{opacity:0,x:-20}},{{opacity:1,x:0,duration:0.5}},{t1:.3f});')
        add(f'tl.to("#{kid}",{{opacity:0,duration:0.3}},{nxt - 0.05:.3f});')

# subtitles
subs_meta = []
for e in T:
    if "vo" not in e: continue
    start = e["vo_at"]; length = durs[e["vo"]]
    pieces = chunks(e["sub"])
    total = sum(len(p) for p in pieces)
    tcur = start
    for p in pieces:
        d = length * len(p) / total
        sid = f"sub{len(subs_meta)}"
        subs.append(f'<div id="{sid}" class="sub"><span>{esc(p)}</span></div>')
        a, b = tcur - 0.05, tcur + d + (0.35 if p is pieces[-1] else 0.0)
        add(f'tl.fromTo("#{sid}",{{opacity:0}},{{opacity:1,duration:0.12}},{a:.3f});')
        add(f'tl.to("#{sid}",{{opacity:0,duration:0.12}},{b:.3f});')
        subs_meta.append(dict(start=a, end=b + 0.12, text=p))
        tcur += d

# intro & outro
intro, outro = T[0], T[-1]
add(f'tl.set("#phonewrap",{{opacity:0}},0);')
add('tl.fromTo("#intro .icon",{scale:0.6,opacity:0,rotation:-8},{scale:1,opacity:1,rotation:0,duration:0.9,ease:"back.out(1.8)"},0.2);')
add('tl.fromTo("#intro .name",{y:40,opacity:0},{y:0,opacity:1,duration:0.7,ease:"power3.out"},0.55);')
add('tl.fromTo("#intro .what",{y:30,opacity:0},{y:0,opacity:1,duration:0.7,ease:"power3.out"},0.8);')
add(f'tl.to("#intro",{{opacity:0,y:-40,duration:0.5,ease:"power2.in"}},{intro["t1"] - 0.5:.3f});')
add(f'tl.set("#phonewrap",{{opacity:0.18,scale:0.94}},{intro["t1"]:.3f});')
add(f'tl.to("#phonewrap",{{opacity:0,duration:0.5}},{outro["t0"]:.3f});')
add(f'tl.fromTo("#outro",{{opacity:0}},{{opacity:1,duration:0.6}},{outro["t0"] + 0.2:.3f});')
add(f'tl.fromTo("#outro .icon",{{scale:0.7,opacity:0}},{{scale:1,opacity:1,duration:0.9,ease:"back.out(1.6)"}},{outro["t0"] + 0.3:.3f});')
add(f'tl.fromTo("#outro .name",{{y:40,opacity:0}},{{y:0,opacity:1,duration:0.7,ease:"power3.out"}},{outro["t0"] + 0.6:.3f});')
add(f'tl.fromTo("#outro .tag",{{y:30,opacity:0}},{{y:0,opacity:1,duration:0.7,ease:"power3.out"}},{outro["t0"] + 0.9:.3f});')
add(f'tl.fromTo("#outro .note",{{opacity:0}},{{opacity:1,duration:0.7}},{outro["t0"] + 1.6:.3f});')
# drifting glows across the whole film
add(f'tl.fromTo("#g1",{{x:-120,y:-80}},{{x:160,y:220,duration:{END:.2f},ease:"sine.inOut"}},0);')
add(f'tl.fromTo("#g2",{{x:140,y:120}},{{x:-160,y:-200,duration:{END:.2f},ease:"sine.inOut"}},0);')

CSS = f"""
@font-face{{font-family:GS;src:url(fonts/google_sans_regular.ttf);font-weight:400}}
@font-face{{font-family:GS;src:url(fonts/google_sans_medium.ttf);font-weight:500}}
@font-face{{font-family:GS;src:url(fonts/google_sans_semibold.ttf);font-weight:600}}
@font-face{{font-family:GS;src:url(fonts/google_sans_bold.ttf);font-weight:700}}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden;background:#061031;font-family:GS,sans-serif}}
#root{{position:absolute;inset:0;overflow:hidden}}
.full{{position:absolute;left:0;top:0;width:{W}px;height:{H}px}}
#bg{{background:linear-gradient(180deg,#071a49 0%,#071a49 12%,#0d3f8f 38%,#0a2c72 62%,#050c28 88%,#050c28 100%)}}
.glow{{position:absolute;width:1100px;height:1100px;border-radius:50%;filter:blur(140px);opacity:.30}}
#g1{{left:-300px;top:-250px;background:#46befe}} #g2{{left:380px;top:1050px;background:#7d5aff;opacity:.3}}
#phonewrap{{transform-origin:540px 960px}}
#cam{{transform-origin:0 0}}
#phone{{position:absolute;left:{PX}px;top:{PY}px;width:{PW}px;height:{PH}px;border-radius:74px;background:#0e1016;
  box-shadow:0 40px 90px rgba(0,6,30,.6),inset 0 0 0 2px #4a5060}}
#screen{{position:absolute;left:{BZ}px;top:{BZ}px;width:{SW}px;height:{SH}px;border-radius:58px;overflow:hidden;background:#fff}}
.scr{{position:absolute;left:0;top:0;width:{SW}px;height:{SH}px;object-fit:cover;object-position:top;opacity:0}}
.hl{{position:absolute;border-radius:22px;border:5px solid #ffb300;box-shadow:0 0 0 4px rgba(255,179,0,.25),0 0 28px rgba(255,179,0,.55);opacity:0;z-index:5}}
.tap{{position:absolute;width:80px;height:80px;opacity:0;z-index:6}}
.tap i{{position:absolute;left:16px;top:16px;width:48px;height:48px;border-radius:50%;background:rgba(255,255,255,.75);border:3px solid rgba(20,40,90,.55)}}
.tap b{{position:absolute;left:0;top:0;width:80px;height:80px;border-radius:50%;background:rgba(110,150,230,.45)}}
.toast{{position:absolute;left:0;right:0;margin:0 auto;width:max-content;bottom:150px;background:#303134;color:#fff;font:500 30px GS;padding:20px 38px;border-radius:40px;opacity:0;z-index:7;white-space:nowrap}}
#scrimTop{{height:262px;background:linear-gradient(#071a49 0%,#071a49 82%,rgba(7,26,73,0) 100%);z-index:20}}
#scrimBot{{top:1684px;height:236px;background:linear-gradient(rgba(5,12,40,0) 0%,#050c28 14%,#050c28 100%);z-index:20}}
.kicker{{position:absolute;left:64px;top:58px;color:#9cc8ff;font:600 32px GS;letter-spacing:.06em;text-transform:uppercase;opacity:0;z-index:30}}
.label{{position:absolute;left:64px;right:64px;top:106px;color:#fff;font:700 60px/1.08 GS;letter-spacing:-.01em;opacity:0;z-index:30}}
.codechip{{position:absolute;left:0;right:0;margin:0 auto;width:max-content;top:1500px;background:#fff;color:#0b3a8c;font:700 40px GS;padding:20px 40px;border-radius:44px;box-shadow:0 14px 40px rgba(0,0,0,.35);opacity:0;z-index:25;white-space:nowrap}}
.sub{{position:absolute;left:40px;right:40px;top:1712px;height:180px;display:flex;align-items:center;justify-content:center;text-align:center;opacity:0;z-index:30}}
.sub span{{color:#fff;font:500 40px/1.3 GS;text-shadow:0 2px 8px rgba(0,0,0,.6)}}
.chapter{{position:absolute;left:0;top:0;width:{W}px;height:{H}px;display:flex;flex-direction:column;align-items:center;justify-content:center;opacity:0;z-index:40}}
.cnum{{color:#ffb300;font:700 150px GS;line-height:1}}
.ctitle{{color:#fff;font:700 84px/1.1 GS;text-align:center;padding:0 60px;margin-top:20px}}
.card{{position:absolute;left:0;top:0;width:{W}px;height:{H}px;display:flex;flex-direction:column;align-items:center;justify-content:center;z-index:40}}
.card .icon{{width:300px;height:300px;border-radius:70px;box-shadow:0 30px 80px rgba(0,0,0,.45)}}
.card .name{{color:#fff;font:700 150px GS;margin-top:50px;letter-spacing:-.02em}}
.card .what{{color:#c4daff;font:500 54px GS;margin-top:10px}}
.card .tag{{color:#fff;font:600 56px/1.2 GS;margin-top:20px;text-align:center;padding:0 80px}}
.card .note{{color:#9cc8ff;font:500 36px GS;margin-top:60px}}
#intro{{top:-120px}} #outro{{opacity:0;top:-120px}}
"""

BODY = f"""
<div id="root" data-composition-id="main" data-start="0" data-duration="{END:.3f}" data-width="{W}" data-height="{H}">
 <div id="bg" class="full clip" data-start="0" data-duration="{END:.3f}"><div id="g1" class="glow"></div><div id="g2" class="glow"></div></div>
 <div id="phonewrap" class="full clip" data-start="0" data-duration="{END:.3f}">
  <div id="cam" class="full"><div id="phone"><div id="screen">{screen_html}{''.join(overlay)}</div></div></div>
 </div>
 <div id="scrimTop" class="full clip" data-start="0" data-duration="{END:.3f}"></div>
 <div id="scrimBot" class="full clip" data-start="0" data-duration="{END:.3f}"></div>
 <div id="texts" class="full clip" data-start="0" data-duration="{END:.3f}" style="z-index:30">{''.join(kickers)}{''.join(labels)}{''.join(subs)}{''.join(els)}
  <div id="intro" class="card"><img class="icon" src="icon.png" alt=""><div class="name">Yarn</div><div class="what">A walkthrough</div></div>
  <div id="outro" class="card"><img class="icon" src="icon.png" alt=""><div class="name">Yarn</div><div class="tag">Find what matters<br>in your messages.</div><div class="note">Android · now in closed testing</div></div>
 </div>
</div>
"""

DOC = f"""<!doctype html>
<html lang="en"><head><meta charset="UTF-8"/><meta name="viewport" content="width={W}, height={H}"/>
<script src="vendor/gsap.min.js"></script><style>{CSS}</style></head><body>{BODY}
<script>
window.__timelines = window.__timelines || {{}};
const tl = gsap.timeline({{paused:true}});
{chr(10).join(js)}
tl.set({{}},{{}},{END:.3f});
window.__timelines["main"] = tl;
</script></body></html>"""
open(os.path.join(HERE, "index.html"), "w").write(DOC)

# ---- Audio: narration + subtle sound design (no music: none was provided) -----------------------
SR = 48000
N = int((END + 0.5) * SR)
mix = np.zeros(N, dtype=np.float32)
rng = np.random.default_rng(3)


def place(sig, at, gain=1.0):
    i = int(at * SR)
    if i >= N: return
    seg = sig[: N - i] * gain
    mix[i:i + len(seg)] += seg


def load(id_):
    a, sr = sf.read(os.path.join(HERE, "vo", id_ + ".wav"), dtype="float32")
    if sr != SR:
        x = np.arange(len(a)) / sr
        a = np.interp(np.arange(int(len(a) * SR / sr)) / SR, x, a).astype(np.float32)
    return a


def tick():
    n = int(0.06 * SR); t_ = np.arange(n) / SR
    s = np.sin(2 * np.pi * 2300 * t_) * np.exp(-t_ * 90) * 0.5 + rng.normal(0, 1, n) * np.exp(-t_ * 220) * 0.25
    return s.astype(np.float32)


def whoosh(d=0.9):
    n = int(d * SR); t_ = np.arange(n) / SR
    noise = rng.normal(0, 1, n).astype(np.float32)
    # simple low-pass by cumulative averaging with a sweeping window
    out = np.zeros(n, dtype=np.float32); acc = 0.0
    for i in range(n):
        a = 0.02 + 0.25 * math.sin(math.pi * i / n)
        acc += a * (noise[i] - acc); out[i] = acc
    env = np.sin(np.pi * t_ / d) ** 2
    return (out * env * 0.9).astype(np.float32)


def chime():
    n = int(0.9 * SR); t_ = np.arange(n) / SR
    s = sum(np.sin(2 * np.pi * f * t_) * np.exp(-t_ * dk) * g for f, dk, g in [(1318.5, 5, 0.5), (1975.5, 6, 0.3), (2637, 8, 0.15)])
    s[: int(0.004 * SR)] *= np.linspace(0, 1, int(0.004 * SR))
    return s.astype(np.float32)


def pad_swell(d):
    n = int(d * SR); t_ = np.arange(n) / SR
    s = sum(np.sin(2 * np.pi * f * t_) for f in (146.8, 220.0, 293.7, 370.0)) / 4
    env = np.minimum(1, t_ / 1.2) * np.minimum(1, (d - t_) / 1.5)
    return (s * env * 0.5).astype(np.float32)


TICK, WHOOSH, CHIME = tick(), whoosh(), chime()
VO_GAIN = 1.0
for e in T:
    if "vo" in e:
        place(load(e["vo"]), e["vo_at"], VO_GAIN)
    if e["kind"] == "chapter":
        place(WHOOSH, e["t0"] - 0.1, 0.05)
    for tt in e.get("tap_times", []):
        place(TICK, tt, 0.12)
    if e.get("toast_time"):
        place(CHIME, e["toast_time"], 0.05)
place(pad_swell(intro["t1"]), 0.0, 0.035)
place(pad_swell(outro["t1"] - outro["t0"]), outro["t0"], 0.035)
peak = float(np.max(np.abs(mix)))
if peak > 0.97: mix *= 0.97 / peak
sf.write(os.path.join(HERE, "mix.wav"), np.stack([mix, mix], 1), SR, subtype="PCM_16")

# ---- Timed script ---------------------------------------------------------------------------------
def tc(x):
    return f"{int(x // 60)}:{x % 60:05.2f}"


lines = ["# Yarn Walkthrough: timed narration script", "",
         f"Length {tc(END)}. Voice: Kokoro hf_alpha (female, Indian English), offline. Warm and clear, speed 0.95.", ""]
for e in T:
    if e["kind"] == "intro":
        lines += ["## Intro (title card)", f"- **{tc(e['vo_at'])}** {e['sub']}", ""]
    elif e["kind"] == "chapter":
        lines += [f"## {e['num']:02d}. {e['title']}  _(card at {tc(e['t0'])})_", ""]
    elif e["kind"] == "scene":
        lines += [f"- **{tc(e['vo_at'])}** · screen `{e['img']}` · callout “{e['label']}”  ", f"  {e['sub']}"]
    elif e["kind"] == "outro":
        lines += ["", "## End card", f"- **{tc(e['vo_at'])}** {e['sub']}  ", "  On screen: Yarn icon, “Find what matters in your messages.”, “Android · now in closed testing”."]
open(os.path.join(HERE, "Yarn Walkthrough - timed script.md"), "w").write("\n".join(lines) + "\n")
json.dump(dict(end=END, events=[{k: v for k, v in e.items() if k in ("kind", "t0", "t1", "img", "label", "vo", "vo_at")} for e in T], subs=subs_meta),
          open(os.path.join(HERE, "timeline.json"), "w"), indent=1)
print(f"END {END:.2f}s  scenes {len(scene_list)}  images {len(imgs)}  subs {len(subs_meta)}")
