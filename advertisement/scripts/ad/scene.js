// Yarn ad, 3D part: message clutter that organizes itself around a lit phone showing the real Yarn inbox.
// Everything is a pure function of time t (seconds), driven by the HyperFrames/GSAP timeline.
import * as THREE from 'three';
import { RoundedBoxGeometry } from './vendor/addons/RoundedBoxGeometry.js';

const W = 1080, H = 1920;
const ORG = 4.6, DOLLY = 12.0, END3D = 13.7;
const canvas = document.getElementById('gl');
const r = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, preserveDrawingBuffer: true });
r.setPixelRatio(1); r.setSize(W, H, false); r.setClearColor(0x000000, 0);
r.toneMapping = THREE.ACESFilmicToneMapping; r.outputColorSpace = THREE.SRGBColorSpace;
const scene = new THREE.Scene();
scene.fog = new THREE.Fog(0x061538, 11, 24);
const cam = new THREE.PerspectiveCamera(35, W / H, 0.1, 100);

// Light: soft fill, a warm key from upper right, cool and violet rims.
scene.add(new THREE.HemisphereLight(0x9cc8ff, 0x0a0f2a, 0.7));
const key = new THREE.DirectionalLight(0xfff3e0, 2.6); key.position.set(4, 6, 7); scene.add(key);
const rimL = new THREE.PointLight(0x46beff, 60, 20); rimL.position.set(-4, 2, -2); scene.add(rimL);
const rimR = new THREE.PointLight(0x8a5cff, 50, 20); rimR.position.set(4, -2, -1.5); scene.add(rimR);

// Seeded random (deterministic).
let seed = 7; const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
const lerp = (a, b, x) => a + (b - a) * x;
const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
const ease = (x) => { x = clamp(x); return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2; };
const easeOut = (x) => 1 - Math.pow(1 - clamp(x), 3);

// ---- Message cards (made-up senders and texts) -----------------------------------------------------
const CATS = {
  otp:    { color: '#ffb300', label: 'OTP' },
  money:  { color: '#2fb36d', label: 'Money' },
  update: { color: '#3d8bfd', label: 'Update' },
  offer:  { color: '#9b6bff', label: 'Offer' },
  person: { color: '#ff6b9a', label: 'Personal' },
  spam:   { color: '#ff4d4d', label: 'Spam' },
};
const MSGS = [
  ['offer', 'ShopKart', 'MEGA SALE! Flat 70% off. Ends tonight!'],
  ['update', 'FoodDash', 'Your order is on the way. Arriving in 12 min'],
  ['money', 'CityBank', 'Rs 1,250 debited from A/c XX4410'],
  ['spam', 'VK-PRIZES', 'You WON Rs 50,000! Claim now: bit.ly/...'],
  ['person', 'Priya', 'Are we still on for dinner tonight?'],
  ['offer', 'StyleHub', 'Your cart misses you. Extra 10% off'],
  ['update', 'RailGo', 'PNR confirmed. Coach B2, Berth 34'],
  ['money', 'PayQuick', 'Paid Rs 349 for prepaid recharge'],
  ['spam', '+91 81234 56789', 'Parcel on hold. Pay Rs 25 to release'],
  ['offer', 'MoviePass', 'Weekend offer: 2 tickets for 1'],
  ['update', 'FlyNow', 'Web check-in is open for 6X 2134'],
  ['money', 'CardOne', 'Bill of Rs 8,420 due on 15 Jan'],
  ['offer', 'TeleOne', 'Double data pack. Recharge now'],
  ['spam', 'VM-KYCUPD', 'KYC expires today. Update: kyc-...'],
  ['person', 'Rahul', 'Reached home. Call you in 10'],
  ['update', 'ParcelX', 'Shipment out for delivery today'],
  ['offer', 'GroceryGo', 'Fresh fruits at 50% off. Order now'],
  ['money', 'CityBank', 'Rs 45,000 credited. Avl bal Rs 61,240'],
  ['spam', 'VK-LOANPR', 'Pre-approved loan in 5 minutes!'],
  ['offer', 'BeautyBox', 'Pink Friday: up to 40% off'],
  ['update', 'CabNow', 'Your ride is arriving in 3 min'],
  ['person', 'Mom', 'Call me when you are free'],
  ['offer', 'ShopKart', 'Last chance! Prices drop at midnight'],
  ['money', 'PayQuick', 'Cashback of Rs 25 credited'],
  ['update', 'PowerCo', 'Bill generated for Dec. Due 20 Jan'],
  ['offer', 'GymFit', 'New year plan at Rs 999/month'],
  ['spam', 'AX-RMGAME', 'Congratulations! Cash prize waiting'],
  ['offer', 'FoodDash', '60% off your next 3 orders'],
  ['update', 'StayEasy', 'Booking confirmed for 12-14 Dec'],
  ['money', 'CardOne', 'Rs 1,299 spent at an online store'],
  ['offer', 'TeleOne', 'Get 2 months of music free'],
  ['person', 'Asha', 'Sending the photos now'],
  ['offer', 'StyleHub', 'End of season: 50-80% off'],
  ['update', 'ParcelX', 'Delivered. Rate your experience'],
  ['spam', '+91 70123 45678', 'Power cut tonight. Call officer now'],
  ['offer', 'GroceryGo', 'Rs 150 off above Rs 999'],
];
const HERO = ['otp', 'Login code', '731942 is your login code. Do not share it.'];

function cardTexture(cat, sender, body, hero) {
  const c = document.createElement('canvas'); c.width = 640; c.height = 230;
  const g = c.getContext('2d');
  const rr = (x, y, w, h, rad) => { g.beginPath(); g.moveTo(x + rad, y); g.arcTo(x + w, y, x + w, y + h, rad); g.arcTo(x + w, y + h, x, y + h, rad); g.arcTo(x, y + h, x, y, rad); g.arcTo(x, y, x + w, y, rad); g.closePath(); };
  rr(4, 4, 632, 222, 40); g.fillStyle = hero ? '#fffaf0' : '#f6f8fc'; g.fill();
  if (hero) { g.lineWidth = 8; g.strokeStyle = '#ffb300'; g.stroke(); }
  const col = CATS[cat].color;
  g.fillStyle = col; g.beginPath(); g.arc(70, 78, 34, 0, Math.PI * 2); g.fill();
  g.fillStyle = '#fff'; g.font = '700 34px GS, sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle';
  g.fillText(sender[0] === '+' ? '#' : sender[0], 70, 80);
  g.textAlign = 'left'; g.fillStyle = '#121826'; g.font = '700 36px GS, sans-serif'; g.fillText(sender, 124, 64);
  g.fillStyle = '#4a5368'; g.font = '500 30px GS, sans-serif';
  // two lines of body
  const words = body.split(' '); let line = '', y = 130; const lines = [];
  for (const w of words) { const t = line ? line + ' ' + w : w; if (g.measureText(t).width > 470) { lines.push(line); line = w; } else line = t; }
  lines.push(line);
  lines.slice(0, 2).forEach((ln, i) => {
    if (hero && i === 0) { g.fillStyle = '#121826'; g.font = '700 32px GS, sans-serif'; }
    else { g.fillStyle = '#4a5368'; g.font = '500 30px GS, sans-serif'; }
    g.fillText(ln, 124, y + i * 44);
  });
  const tex = new THREE.CanvasTexture(c); tex.colorSpace = THREE.SRGBColorSpace; tex.anisotropy = 8;
  tex.userData.redraw = () => { const t2 = cardTexture(cat, sender, body, hero); tex.image = t2.image; tex.needsUpdate = true; };
  return tex;
}
let fontsDrawn = false;

const cardGeo = new THREE.PlaneGeometry(1.6, 1.6 * 230 / 640);
const cards = [];
function addCard(m, hero) {
  const mat = new THREE.MeshStandardMaterial({ map: cardTexture(m[0], m[1], m[2], hero), roughness: 0.55, metalness: 0.0, transparent: true, side: THREE.DoubleSide });
  const mesh = new THREE.Mesh(cardGeo, mat); scene.add(mesh);
  const card = { mesh, cat: m[0], hero };
  // clutter position: a dense wall in front of the camera
  card.p0 = new THREE.Vector3(lerp(-3.2, 3.2, rnd()), lerp(-6.2, 6.2, rnd()), lerp(-5, 2.2, rnd()));
  card.r0 = new THREE.Euler(lerp(-0.5, 0.5, rnd()), lerp(-0.7, 0.7, rnd()), lerp(-0.6, 0.6, rnd()));
  card.drift = new THREE.Vector3(lerp(-0.25, 0.25, rnd()), lerp(-0.2, 0.2, rnd()), lerp(-0.1, 0.1, rnd()));
  card.delay = rnd() * 1.4;
  cards.push(card); return card;
}
MSGS.concat(MSGS.slice(0, 18).map(m => [m[0], m[1], m[2]])).forEach(m => addCard(m, false));
const hero = addCard(HERO, true);
hero.p0.set(0.55, -0.35, 1.6); hero.r0.set(0.1, -0.25, 0.12); hero.delay = 0;

// Targets: each kind of message forms its own ring around the phone; spam sinks away.
const rings = { otp: 2.9, money: 1.5, update: 0.1, offer: -1.3, person: -2.6 };
const byCat = {};
cards.forEach(c => { if (!c.hero) (byCat[c.cat] = byCat[c.cat] || []).push(c); });
Object.entries(byCat).forEach(([cat, list]) => list.forEach((c, i) => {
  c.ang = Math.PI * (0.08 + 0.84 * (i + 0.5) / list.length);  // an arc behind and beside the phone
  c.ringY = rings[cat] ?? 0; c.rad = cat === 'offer' ? 3.3 : 2.9;
}));

// ---- The phone --------------------------------------------------------------------------------------
const phone = new THREE.Group(); scene.add(phone);
const PHW = 2.06, SCW = 1.92, SCH = SCW * 2673 / 1233;
const body = new THREE.Mesh(new RoundedBoxGeometry(PHW, SCH + 0.16, 0.2, 10, 0.26),
  new THREE.MeshPhysicalMaterial({ color: 0x10131a, metalness: 0.8, roughness: 0.28, clearcoat: 1, clearcoatRoughness: 0.15 }));
phone.add(body);
const scrImg = document.getElementById('u08');
const tex = new THREE.Texture(scrImg); let texReady = false;
tex.colorSpace = THREE.SRGBColorSpace; tex.anisotropy = 16;
const scrMat = new THREE.MeshBasicMaterial({ map: tex, color: 0x000000, toneMapped: false });
const scr = new THREE.Mesh(new THREE.PlaneGeometry(SCW, SCH), scrMat); scr.position.z = 0.102; phone.add(scr);
// rounded screen corners via an alpha map
{
  const c = document.createElement('canvas'); c.width = 256; c.height = Math.round(256 * SCH / SCW);
  const g = c.getContext('2d'); g.fillStyle = '#000'; g.fillRect(0, 0, c.width, c.height); g.fillStyle = '#fff';
  const rad = 26, w = c.width, h = c.height; g.beginPath(); g.moveTo(rad, 0); g.arcTo(w, 0, w, h, rad); g.arcTo(w, h, 0, h, rad); g.arcTo(0, h, 0, 0, rad); g.arcTo(0, 0, w, 0, rad); g.fill();
  scrMat.alphaMap = new THREE.CanvasTexture(c); scrMat.transparent = true;
}
// a faint glass sheen
const sheen = new THREE.Mesh(new THREE.PlaneGeometry(SCW, SCH), new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.0 }));
sheen.position.z = 0.104; phone.add(sheen);

const v = new THREE.Vector3(), q = new THREE.Quaternion(), e = new THREE.Euler();

window.__render = (t) => {
  if (!texReady && scrImg.complete && scrImg.naturalWidth) { tex.needsUpdate = true; texReady = true; }
  if (!fontsDrawn && document.fonts.check('700 36px GS') && document.fonts.check('500 30px GS')) {
    cards.forEach(c => c.mesh.material.map.userData.redraw()); fontsDrawn = true;
  }
  // camera: slow drift in the hook, wide during the organize, then a push into the screen
  const camZ0 = 9.5, camWide = 11.2, camFill = 5.6;
  let cz = lerp(camZ0, camWide, ease((t - ORG) / 2.5));
  let cy = lerp(0.35, 0.2, ease((t - ORG) / 2.5));
  let cx = 0.15 * Math.sin(t * 0.4);
  const d = ease((t - DOLLY) / (END3D - DOLLY));
  cz = lerp(cz, camFill - 0.4, d); cy = lerp(cy, 0, d); cx = lerp(cx, 0, d);
  cam.position.set(cx, cy, cz); cam.lookAt(lerp(0, 0, d), lerp(0.1, 0, d), 0);

  // phone rises from below as the clutter starts to organize
  const rise = easeOut((t - ORG) / 2.0);
  phone.position.set(0, lerp(-9, -0.05, rise), 0);
  phone.rotation.y = lerp(lerp(-0.55, 0.22, ease((t - ORG) / 7)), 0, d);
  phone.rotation.x = lerp(0.12, 0, d);
  phone.visible = t > ORG - 0.1;
  const on = ease((t - (ORG + 2.2)) / 0.8);
  scrMat.color.setScalar(lerp(0.06, 1.0, on));
  sheen.material.opacity = 0.08 * on * (1 - d);
  rimL.intensity = lerp(25, 60, on); rimR.intensity = lerp(20, 50, on);

  for (const c of cards) {
    const m = c.mesh;
    // hook: float and drift
    v.copy(c.p0).addScaledVector(c.drift, t);
    e.set(c.r0.x + 0.05 * Math.sin(t + c.delay * 5), c.r0.y, c.r0.z);
    let k = ease((t - ORG - 0.2 - c.delay * 0.6) / 2.6);
    let tx, ty, tz, ry;
    if (c.hero) {
      tx = -1.25; ty = 3.55; tz = 1.6; ry = 0.18;
    } else if (c.cat === 'spam') {
      const a = c.ang + t * 0.1; tx = Math.cos(a) * 3.4; ty = -8.5; tz = Math.sin(a) * 2.5 - 3; ry = 0;
    } else {
      const a = c.ang + 0.12 * Math.sin((t - ORG) * 0.5 + c.ringY);
      tx = Math.cos(a) * c.rad * 1.05; tz = -Math.sin(a) * c.rad * 0.9 + 0.2; ty = c.ringY + 0.1 * Math.sin(a * 3);
      ry = -a + Math.PI / 2;
    }
    const pos = new THREE.Vector3(tx, ty, tz);
    v.lerp(pos, k);
    // during the push-in, everything flies outward past the camera edge
    if (d > 0) { v.x *= 1 + d * 1.6; v.y *= 1 + d * 1.2; v.z += d * 2.0; }
    m.position.copy(v);
    // cards turn to face their ring direction (billboard-ish in the ring)
    m.rotation.set(lerp(e.x, 0, k), lerp(e.y, c.hero ? ry : Math.atan2(cam.position.x - v.x, cam.position.z - v.z) * 0.6, k), lerp(e.z, 0, k));
    const s = c.hero ? lerp(1.0, 1.35, k) * (1 + 0.04 * Math.sin(t * 3) * (t > 2.8 && t < ORG ? 1 : 0)) : 1;
    m.scale.setScalar(s);
    let op = 1;
    if (c.cat === 'spam') { op = 1 - ease((t - ORG - 1.0) / 2.0); m.material.color.setRGB(1, lerp(1, 0.55, k), lerp(1, 0.55, k)); }
    
    // in the hook the OTP glows a little warmer from 2.8 s: "somewhere in here"
    if (c.hero) { const g = clamp((t - 2.6) / 0.6); m.material.emissive = m.material.emissive || new THREE.Color(); m.material.emissive.setRGB(0.25 * g, 0.16 * g, 0.0); }
    op *= 1 - ease((t - DOLLY - 0.5) / 0.9);
    m.material.opacity = op; m.visible = op > 0.01;
  }
  r.render(scene, cam);
  canvas.style.opacity = t > END3D + 0.2 ? 0 : 1;
};
window.__render(window.__proxy ? window.__proxy.t : 0);
