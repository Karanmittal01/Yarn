"""Builds the Yarn ad (about 41 s): HyperFrames page with a Three.js scene, kinetic type and the real UI,
plus its audio mix and timed script.   python3 build.py   (needs vo/*.wav from tools/tts.py)"""
import json, math, os, shutil
import numpy as np, soundfile as sf

HERE = os.path.dirname(os.path.abspath(__file__))
SHOTS = "/home/user/promo/shots"
W, H = 1080, 1920
durs = json.load(open(os.path.join(HERE, "vo", "durations.json")))

# Beats (seconds)
HOOK, ORG, DOLLY, WIN1, WIN2, WIN3, END_, FIN = 0.0, 4.6, 12.0, 13.6, 20.0, 26.6, 33.4, 41.0
VO = [("a1", 0.6), ("a2", 5.3), ("a3", 9.1), ("a4", 14.3), ("a5", 20.6), ("a6", 27.3), ("a7", 34.6)]

for n in ["video_08_inbox", "video_09_tab_otp", "video_10_tab_all", "video_13_tab_offers", "promo_spam_tab"]:
    shutil.copy(os.path.join(SHOTS, n + ".png"), os.path.join(HERE, "shots", n + ".png"))

K_FULL = W / 411          # full-bleed scale (411-unit screen to frame)
FULL_TOP = -79 * K_FULL   # matches the 3D screen when it fills the frame
P = dict(left=60, top=600, w=960, h=1180)   # the UI panel, with room around it
KP = P["w"] / 411

def ring(x, y, w, h, off):
    return f"left:{x*KP-6:.1f}px;top:{(y-off)*KP-6:.1f}px;width:{w*KP+12:.1f}px;height:{h*KP+12:.1f}px"

HTML = f"""<!doctype html>
<html lang="en"><head><meta charset="UTF-8"/><meta name="viewport" content="width={W}, height={H}"/>
<script src="vendor/gsap.min.js"></script>
<script type="importmap">{{"imports":{{"three":"./vendor/three.module.js"}}}}</script>
<style>
@font-face{{font-family:GS;src:url(fonts/google_sans_medium.ttf);font-weight:500}}
@font-face{{font-family:GS;src:url(fonts/google_sans_semibold.ttf);font-weight:600}}
@font-face{{font-family:GS;src:url(fonts/google_sans_bold.ttf);font-weight:700}}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden;background:#040a22;font-family:GS,sans-serif}}
#root{{position:absolute;inset:0;overflow:hidden}}
.full{{position:absolute;left:0;top:0;width:{W}px;height:{H}px}}
#bg{{background:radial-gradient(120% 70% at 50% 35%,#123a86 0%,#081a4d 45%,#040a22 100%)}}
#gl{{position:absolute;left:0;top:0;width:{W}px;height:{H}px}}
.kt{{position:absolute;left:0;width:{W}px;text-align:center;color:#fff;font-weight:700;letter-spacing:-.02em;line-height:1.02;opacity:0;text-shadow:0 4px 18px rgba(2,8,30,.85),0 10px 60px rgba(2,8,30,.9)}}
.amber{{color:#ffb300}}
#ui{{position:absolute;left:0;top:0;width:{W}px;height:{H}px;overflow:hidden;opacity:0;border-radius:0;box-shadow:0 40px 120px rgba(0,0,0,.55);background:#fff}}
#ui img{{position:absolute;left:0;width:{W}px;opacity:0}}
.ring{{position:absolute;z-index:10;border:6px solid #ffb300;border-radius:26px;box-shadow:0 0 0 6px rgba(255,179,0,.22),0 0 36px rgba(255,179,0,.6);opacity:0}}
.tap{{position:absolute;z-index:11;width:96px;height:96px;opacity:0}}
.tap i{{position:absolute;left:20px;top:20px;width:56px;height:56px;border-radius:50%;background:rgba(255,255,255,.8);border:3px solid rgba(20,40,90,.55)}}
.tap b{{position:absolute;left:0;top:0;width:96px;height:96px;border-radius:50%;background:rgba(110,150,230,.5)}}
.toast{{position:absolute;z-index:12;left:0;right:0;margin:0 auto;width:max-content;background:#303134;color:#fff;font:500 36px GS;padding:22px 44px;border-radius:44px;opacity:0}}
.chip{{position:absolute;left:0;right:0;margin:0 auto;width:max-content;font:700 50px GS;padding:20px 44px;border-radius:60px;opacity:0;white-space:nowrap}}
#code{{background:rgba(255,255,255,.12);color:#c4daff;border:2px solid rgba(196,218,255,.35)}}
#name{{background:#fff;color:#0b3a8c;box-shadow:0 16px 50px rgba(0,0,0,.4)}}
#strike{{position:absolute;height:6px;background:#ff5a5a;border-radius:3px;opacity:0}}
#endc{{opacity:0;display:flex;flex-direction:column;align-items:center;justify-content:center}}
#endc img{{width:330px;height:330px;border-radius:78px;box-shadow:0 40px 100px rgba(0,0,0,.5)}}
#endc .n{{color:#fff;font:700 170px GS;margin-top:46px;letter-spacing:-.03em}}
#endc .t{{color:#fff;font:600 62px/1.15 GS;text-align:center;margin-top:14px}}
#endc .cta{{margin-top:80px;background:#fff;color:#0b3a8c;font:700 40px GS;padding:26px 50px;border-radius:60px}}
#endc .note{{color:#9cc8ff;font:500 36px GS;margin-top:34px}}
#flash{{background:#fff;opacity:0}}
</style></head><body>
<div id="root" data-composition-id="main" data-start="0" data-duration="{FIN}" data-width="{W}" data-height="{H}">
 <div id="bg" class="full clip" data-start="0" data-duration="{FIN}"></div>
 <canvas id="gl" class="clip" data-start="0" data-duration="{FIN}" width="{W}" height="{H}"></canvas>
 <div id="layer" class="full clip" data-start="0" data-duration="{FIN}">
  <div id="k1" class="kt" style="top:250px;font-size:112px">Your code<br>just landed.</div>
  <div id="k2" class="kt" style="top:1500px;font-size:96px">Somewhere<br><span class="amber">in here.</span></div>
  <div id="k3" class="kt" style="top:1560px;font-size:84px">Yarn sorts the chaos.</div>
  <div id="k4" class="kt" style="top:1440px;font-size:124px">Find what<br><span class="amber">matters.</span></div>
  <div id="ui">
   <img id="u08" src="shots/video_08_inbox.png" alt="">
   <img id="u09" src="shots/video_09_tab_otp.png" alt="">
   <img id="u10" src="shots/video_10_tab_all.png" alt="">
   <img id="u13" src="shots/video_13_tab_offers.png" alt="">
   <img id="usp" src="shots/promo_spam_tab.png" alt="">
   <div id="r1" class="ring" style="{ring(80, 177, 112, 30, 0)}"></div>
   <div id="t1" class="tap" style="left:{135*KP-48:.1f}px;top:{191*KP-48:.1f}px"><i></i><b></b></div>
   <div id="toast" class="toast" style="top:{P['h']-170}px">Code copied</div>
   <div id="r2" class="ring" style="{ring(8, 312, 395, 78, 140)}"></div>
   <div id="r3" class="ring" style="{ring(330, 82, 62, 36, 0)}"></div>
   <div id="r4" class="ring" style="{ring(200, 82, 74, 36, 0)}"></div>
   <div id="r5" class="ring" style="{ring(240, 82, 84, 36, 0)}"></div>
  </div>
  <div id="w1a" class="kt" style="top:190px;font-size:150px"><span class="amber">OTP?</span></div>
  <div id="w1b" class="kt" style="top:360px;font-size:110px">Right on top.</div>
  <div id="w2a" class="kt" style="top:150px;font-size:112px">Names. Logos.</div>
  <div id="code" class="chip" style="top:330px">VM-HDFCBK-S</div>
  <div id="strike" style="left:330px;top:368px;width:420px"></div>
  <div id="name" class="chip" style="top:440px">HDFC Bank</div>
  <div id="w3a" class="kt" style="top:220px;font-size:116px">Updates,<br><span class="amber">in view.</span></div>
  <div id="w3b" class="kt" style="top:220px;font-size:116px">Offers,<br><span class="amber">aside.</span></div>
  <div id="w3c" class="kt" style="top:220px;font-size:116px">Scams,<br><span class="amber">in Spam.</span></div>
  <div id="flash" class="full"></div>
  <div id="endc" class="full"><img src="icon.png" alt=""><div class="n">Yarn</div><div class="t">Find what matters<br>in your messages.</div>
   <div class="cta">Learn more: karanmittal01.github.io/Yarn</div><div class="note">For Android · now in closed testing</div></div>
 </div>
</div>
<script>
window.__timelines = window.__timelines || {{}};
const tl = gsap.timeline({{paused:true}});
window.__proxy = {{t:0}};
tl.to(window.__proxy,{{t:{FIN},duration:{FIN},ease:"none",onUpdate:()=>window.__render&&window.__render(window.__proxy.t)}},0);
const pop = (sel, at, out, from={{y:60,scale:0.9}}) => {{
  tl.fromTo(sel,{{opacity:0,...from}},{{opacity:1,y:0,x:0,scale:1,duration:0.45,ease:"back.out(1.7)"}},at);
  if (out) tl.to(sel,{{opacity:0,y:-40,duration:0.3,ease:"power2.in"}},out);
}};
// Hook
pop("#k1",0.4,4.3); pop("#k2",2.2,4.3);
// Organize
pop("#k3",5.2,8.7,{{y:-40,scale:1}});
tl.fromTo("#k4",{{opacity:0,scale:1.25,filter:"blur(12px)"}},{{opacity:1,scale:1,filter:"blur(0px)",duration:0.6,ease:"power3.out"}},9.0);
tl.to("#k4",{{opacity:0,scale:0.92,duration:0.35}},11.8);
// Into the real UI: full-bleed inbox matched to the 3D screen
tl.set("#ui",{{opacity:0}},0);
tl.set("#u08",{{opacity:1,top:{FULL_TOP:.1f}}},0);
tl.to("#ui",{{opacity:1,duration:0.35,ease:"power1.inOut"}},{DOLLY+1.25});
// tap OTPs chip, switch to the OTP tab
tl.set("#u09",{{top:{FULL_TOP:.1f}}},0);
tl.to("#u09",{{opacity:1,duration:0.25}},{WIN1+0.15});
// settle into the panel
tl.to("#ui",{{left:{P['left']},top:{P['top']},width:{P['w']},height:{P['h']},borderRadius:52,duration:0.9,ease:"power3.inOut"}},{WIN1+0.5});
tl.to("#ui img",{{width:{P['w']},top:0,duration:0.9,ease:"power3.inOut"}},{WIN1+0.5});
pop("#w1a",{WIN1+0.9},{WIN2-0.35}); pop("#w1b",{WIN1+1.5},{WIN2-0.35});
tl.fromTo("#r1",{{opacity:0,scale:1.15}},{{opacity:1,scale:1,duration:0.4,ease:"back.out(2)"}},{WIN1+2.0});
tl.fromTo("#t1",{{opacity:0}},{{opacity:1,duration:0.08}},{WIN1+3.3});
tl.fromTo("#t1 i",{{scale:1.5,opacity:0}},{{scale:1,opacity:1,duration:0.18}},{WIN1+3.3});
tl.fromTo("#t1 b",{{scale:0.3,opacity:0.7}},{{scale:2.2,opacity:0,duration:0.6}},{WIN1+3.48});
tl.to("#t1",{{opacity:0,duration:0.2}},{WIN1+3.95});
tl.fromTo("#toast",{{opacity:0,y:20}},{{opacity:1,y:0,duration:0.25}},{WIN1+3.6});
tl.to(["#toast","#r1"],{{opacity:0,duration:0.3}},{WIN2-0.4});
// Win 2: names and logos
tl.set("#u08",{{top:{-140*KP:.1f}}},{WIN2-0.3});
tl.set("#u08",{{zIndex:3}},{WIN2-0.3});
tl.fromTo("#u08",{{opacity:0}},{{opacity:1,duration:0.35}},{WIN2-0.3});
pop("#w2a",{WIN2+0.2},{WIN3-0.35});
tl.fromTo("#code",{{opacity:0,y:30}},{{opacity:1,y:0,duration:0.4}},{WIN2+0.9});
tl.fromTo("#strike",{{opacity:1,scaleX:0,transformOrigin:"0 50%"}},{{scaleX:1,duration:0.35,ease:"power2.out"}},{WIN2+2.0});
tl.to("#code",{{opacity:0.45,duration:0.3}},{WIN2+2.1});
tl.fromTo("#name",{{opacity:0,y:-30,scale:0.85}},{{opacity:1,y:0,scale:1,duration:0.5,ease:"back.out(2)"}},{WIN2+2.4});
tl.fromTo("#r2",{{opacity:0,scale:1.12}},{{opacity:1,scale:1,duration:0.45,ease:"back.out(2)"}},{WIN2+2.5});
tl.to("#ui",{{scale:1.06,transformOrigin:"50% 35%",duration:3.2,ease:"sine.inOut"}},{WIN2+0.3});
tl.to(["#code","#strike","#name","#r2"],{{opacity:0,duration:0.3}},{WIN3-0.4});
tl.to("#ui",{{scale:1,duration:0.5,ease:"power2.inOut"}},{WIN3-0.5});
// Win 3: updates in view, noise out of the way
tl.set(["#u10","#u13","#usp"],{{zIndex:4}},0);
tl.fromTo("#u10",{{opacity:0,x:120}},{{opacity:1,x:0,duration:0.4,ease:"power3.out"}},{WIN3-0.2});
pop("#w3a",{WIN3+0.2},{WIN3+2.3});
tl.fromTo("#r3",{{opacity:0}},{{opacity:1,duration:0.3}},{WIN3+0.5}); tl.to("#r3",{{opacity:0,duration:0.2}},{WIN3+2.3});
tl.set("#u13",{{zIndex:5}},0);
tl.fromTo("#u13",{{opacity:0,x:-120}},{{opacity:1,x:0,duration:0.4,ease:"power3.out"}},{WIN3+2.4});
pop("#w3b",{WIN3+2.5},{WIN3+4.4});
tl.fromTo("#r4",{{opacity:0}},{{opacity:1,duration:0.3}},{WIN3+2.8}); tl.to("#r4",{{opacity:0,duration:0.2}},{WIN3+4.4});
tl.set("#usp",{{zIndex:6}},0);
tl.fromTo("#usp",{{opacity:0,x:120}},{{opacity:1,x:0,duration:0.4,ease:"power3.out"}},{WIN3+4.5});
pop("#w3c",{WIN3+4.6},{END_-0.3});
tl.fromTo("#r5",{{opacity:0}},{{opacity:1,duration:0.3}},{WIN3+4.9});
// End card
tl.to("#ui",{{opacity:0,scale:0.9,y:80,duration:0.5,ease:"power2.in"}},{END_-0.3});
tl.fromTo("#endc",{{opacity:0}},{{opacity:1,duration:0.4}},{END_+0.1});
tl.fromTo("#endc img",{{scale:0.6,rotation:-10,opacity:0}},{{scale:1,rotation:0,opacity:1,duration:0.9,ease:"back.out(1.7)"}},{END_+0.2});
tl.fromTo("#endc .n",{{y:60,opacity:0}},{{y:0,opacity:1,duration:0.6,ease:"power3.out"}},{END_+0.55});
tl.fromTo("#endc .t",{{y:50,opacity:0}},{{y:0,opacity:1,duration:0.6,ease:"power3.out"}},{END_+0.8});
tl.fromTo("#endc .cta",{{y:40,opacity:0,scale:0.9}},{{y:0,opacity:1,scale:1,duration:0.6,ease:"back.out(1.6)"}},{END_+1.6});
tl.fromTo("#endc .note",{{opacity:0}},{{opacity:1,duration:0.6}},{END_+2.0});
tl.set({{}},{{}},{FIN});
window.__timelines["main"] = tl;
</script>
<script type="module" src="scene.js"></script>
</body></html>"""
open(os.path.join(HERE, "index.html"), "w").write(HTML)

# ---- Audio ------------------------------------------------------------------------------------------
SR = 48000; N = int((FIN + 0.3) * SR)
L = np.zeros(N, np.float32); R = np.zeros(N, np.float32)
rng = np.random.default_rng(11)

def place(sig, at, g=1.0, pan=0.0):
    i = int(at * SR); seg = sig[: max(0, N - i)] * g
    L[i:i + len(seg)] += seg * (1 - max(0, pan)); R[i:i + len(seg)] += seg * (1 + min(0, pan))

def vo(id_):
    a, sr = sf.read(os.path.join(HERE, "vo", id_ + ".wav"), dtype="float32")
    return np.interp(np.arange(int(len(a) * SR / sr)) / SR, np.arange(len(a)) / sr, a).astype(np.float32)

def lp_noise(d, lo=0.01, hi=0.3, shape=None):
    n = int(d * SR); x = rng.normal(0, 1, n).astype(np.float32); out = np.zeros(n, np.float32); acc = 0.0
    for i in range(n):
        p = i / n; a = lo + (hi - lo) * (shape(p) if shape else math.sin(math.pi * p))
        acc += a * (x[i] - acc); out[i] = acc
    return out

def env(n, a, r):
    t = np.arange(n) / SR; return np.minimum(1, t / a) * np.exp(-t / r)

def tick():
    n = int(0.06 * SR); t = np.arange(n) / SR
    return (np.sin(2 * np.pi * 2300 * t) * np.exp(-t * 90) * 0.5 + rng.normal(0, 1, n) * np.exp(-t * 220) * 0.25).astype(np.float32)

def chime():
    n = int(1.0 * SR); t = np.arange(n) / SR
    return sum(np.sin(2 * np.pi * f * t) * np.exp(-t * k) * g for f, k, g in [(1318.5, 5, .5), (1975.5, 6, .3), (2637, 8, .15)]).astype(np.float32)

def boom(d=1.6):
    n = int(d * SR); t = np.arange(n) / SR
    f = 70 * np.exp(-t * 1.5) + 38
    return (np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.005, 0.5)).astype(np.float32)

def riser(d):
    n = int(d * SR); t = np.arange(n) / SR
    tone = np.sin(2 * np.pi * np.cumsum(220 + 660 * (t / d) ** 2) / SR) * 0.25
    return ((lp_noise(d, 0.01, 0.35, lambda p: p ** 2) * 0.8 + tone) * (t / d) ** 2).astype(np.float32)

def chord(d, notes=(146.8, 220.0, 293.7, 370.0, 440.0)):
    n = int(d * SR); t = np.arange(n) / SR
    s = sum(np.sin(2 * np.pi * f * t) + 0.3 * np.sin(4 * np.pi * f * t) for f in notes) / len(notes)
    return (s * np.minimum(1, t / 0.04) * np.exp(-t / 1.6)).astype(np.float32)

def swish(d=0.45):
    return (lp_noise(d, 0.02, 0.5) * 0.9).astype(np.float32)

# clutter murmur under the hook: dense soft notification blips
for i in range(26):
    at = 0.15 + i * 0.16 + rng.uniform(0, 0.08)
    f = rng.choice([880, 988, 1175, 1319, 1480]); n = int(0.12 * SR); t = np.arange(n) / SR
    place((np.sin(2 * np.pi * f * t) * np.exp(-t * 30)).astype(np.float32), at, 0.018 + 0.012 * (i / 26), pan=rng.uniform(-0.7, 0.7))
place(lp_noise(4.6, 0.005, 0.05) * np.linspace(0.3, 1, int(4.6 * SR)), 0.0, 0.05)
place(boom(), ORG, 0.22)
place(lp_noise(1.4, 0.02, 0.4), ORG - 0.2, 0.08)
place(chime(), 7.0, 0.04)            # screen lights up
place(riser(DOLLY + 1.4 - 10.6), 10.6, 0.06)
place(swish(), DOLLY + 1.3, 0.12)
place(tick(), WIN1 + 0.05, 0.12)
place(swish(), WIN1 + 0.5, 0.08)
place(tick(), WIN1 + 3.48, 0.14); place(chime(), WIN1 + 3.6, 0.06)
place(swish(), WIN2 - 0.3, 0.08); place(tick(), WIN2 + 2.0, 0.08); place(chime(), WIN2 + 2.4, 0.04)
for k in (WIN3 - 0.2, WIN3 + 2.4, WIN3 + 4.5): place(swish(0.35), k, 0.08)
place(swish(0.6), END_ - 0.3, 0.1); place(chord(5.0), END_ + 0.2, 0.06); place(boom(1.2), END_ + 0.2, 0.12)
for id_, at in VO:
    place(vo(id_), at, 1.0)
m = max(float(np.abs(L).max()), float(np.abs(R).max()))
if m > 0.97: L *= 0.97 / m; R *= 0.97 / m
sf.write(os.path.join(HERE, "mix.wav"), np.stack([L, R], 1), SR, subtype="PCM_16")

lines = ["# Yarn Ad: timed narration script", "",
         f"Length 0:{FIN:04.1f}. Voice: Kokoro hf_alpha (female, Indian English), offline. Confident and upbeat, speed 1.05.", ""]
texts = {l["id"]: l["say"].replace("O T P", "OTP") for l in json.load(open(os.path.join(HERE, "lines.json")))}
sections = [(HOOK, "Hook: an OTP buried in message clutter (3D)", ["Your code / just landed.", "Somewhere / in here."]),
            (ORG, "Clutter organizes itself around a lit 3D phone", ["Yarn sorts the chaos.", "Find what / matters."]),
            (DOLLY, "Camera pushes into the phone, match cut to the real inbox", []),
            (WIN1, "Win 1: OTP tab, tap the code, Android's 'Code copied' toast", ["OTP?", "Right on top."]),
            (WIN2, "Win 2: business names and logos", ["Names. Logos.", "VM-HDFCBK-S (struck out) → HDFC Bank"]),
            (WIN3, "Win 3: All (updates) → Offers → Spam tabs", ["Updates, in view.", "Offers, aside.", "Scams, in Spam."]),
            (END_, "End card", ["Yarn", "Find what matters in your messages.", "Learn more: karanmittal01.github.io/Yarn", "For Android · now in closed testing"])]
vo_by_t = sorted(VO, key=lambda x: x[1])
for i, (t0, title, kt) in enumerate(sections):
    t1 = sections[i + 1][0] if i + 1 < len(sections) else FIN
    lines.append(f"## {t0:04.1f}–{t1:04.1f}s · {title}")
    for id_, at in vo_by_t:
        if t0 <= at < t1: lines.append(f"- **VO {at:04.1f}s** {texts[id_]}")
    if kt: lines.append("- On screen: " + " | ".join(kt))
    lines.append("")
open(os.path.join(HERE, "Yarn Ad - timed script.md"), "w").write("\n".join(lines))
print("ok", FIN)
