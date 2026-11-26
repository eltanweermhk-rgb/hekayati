// Animated painted backgrounds, drawn on the 1280×720 stage.
import { W, H, GROUND as GY, hash } from './motions.js';

export const BACKGROUNDS = [
  { key: 'garden', label: 'جنينة', color: '#7ed46f' },
  { key: 'desert', label: 'الأهرامات', color: '#f2c46d' },
  { key: 'sea', label: 'بحر', color: '#2f9fe6' },
  { key: 'city', label: 'مدينة', color: '#9aa9c9' },
  { key: 'space', label: 'فضاء', color: '#26306b' },
  { key: 'night', label: 'ليل', color: '#16295a' },
  { key: 'party', label: 'حفلة', color: '#ffb3d1' },
  { key: 'photo', label: 'صورتك', color: '#cccccc' },
];

let seed = 7;
const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const STARS = Array.from({ length: 90 }, () => [rnd() * W, rnd() * H * 0.75, rnd() * 2.5 + 1, rnd() * 6]);
const CONF = Array.from({ length: 70 }, () => [rnd() * W, rnd() * H, rnd() * 6, ['#ff5a36', '#3fa9f5', '#ffd23f', '#45c46b', '#ff7bc0'][Math.floor(rnd() * 5)]]);
const FLOW = Array.from({ length: 26 }, () => [rnd() * W, GY + 10 + rnd() * (H - GY - 20), ['#ff5a36', '#fff', '#ff7bc0', '#ffd23f'][Math.floor(rnd() * 4)]]);
const BUILDINGS = Array.from({ length: 11 }, (_, i) => [i * 125 - 20 + rnd() * 30, 110 + rnd() * 180, 95 + rnd() * 30, ['#6c7fa8', '#7d8fb8', '#5d6f99', '#8a9bc2'][i % 4]]);

function grad(g, a, b, y0 = 0, y1 = H) { const gr = g.createLinearGradient(0, y0, 0, y1); gr.addColorStop(0, a); gr.addColorStop(1, b); return gr; }
function circle(g, x, y, r, c) { g.fillStyle = c; g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); }
function ellipse(g, x, y, rx, ry, c) { g.fillStyle = c; g.beginPath(); g.ellipse(x, y, rx, ry, 0, 0, 7); g.fill(); }
function cloud(g, x, y, s) { g.fillStyle = '#fff'; g.beginPath(); for (const [a, b, r] of [[0, 0, 40], [45, -20, 50], [95, 0, 40], [48, 12, 42]]) { g.moveTo(x + a * s + r * s, y + b * s); g.arc(x + a * s, y + b * s, r * s, 0, 7); } g.fill(); }
const drift = (base, v, t) => ((base + t * v) % (W + 300)) - 150;
function stars(g, t, a = 1) { for (const [x, y, r, p] of STARS) { g.globalAlpha = a * (0.45 + 0.55 * Math.abs(Math.sin(t * 1.5 + p))); circle(g, x, y, r, '#fff'); } g.globalAlpha = 1; }
function sun(g, x, y, t) {
  g.save(); g.translate(x, y); g.rotate(t * 0.4); g.strokeStyle = '#ffc21a'; g.lineWidth = 8; g.lineCap = 'round';
  for (let i = 0; i < 10; i++) { g.rotate(Math.PI / 5); g.beginPath(); g.moveTo(72, 0); g.lineTo(100, 0); g.stroke(); }
  g.restore(); circle(g, x, y, 58, '#ffd23f');
}

const painters = {
  garden(g, t) {
    g.fillStyle = grad(g, '#6fcaff', '#d8f3ff', 0, GY); g.fillRect(0, 0, W, H);
    sun(g, W * 0.86, 120, t);
    cloud(g, drift(0, 18, t), 110, 1); cloud(g, drift(520, 12, t), 70, 0.8); cloud(g, drift(900, 22, t), 190, 0.7);
    ellipse(g, W * 0.25, GY + 40, 520, 230, '#7ed46f'); ellipse(g, W * 0.85, GY + 60, 560, 250, '#5cbf55');
    g.fillStyle = '#45a845'; g.fillRect(0, GY - 6, W, H);
    for (const [x, y, c] of FLOW) { circle(g, x, y, 7, c); circle(g, x, y, 3, '#ffd23f'); }
  },
  desert(g, t) {
    g.fillStyle = grad(g, '#ffb56b', '#ffe3a6', 0, GY); g.fillRect(0, 0, W, H);
    circle(g, W * 0.18, 130, 64, '#fff1b8');
    cloud(g, drift(300, 10, t), 90, 0.6);
    const pyr = (x, base, s, c1, c2) => {
      g.fillStyle = c1; g.beginPath(); g.moveTo(x - s, base); g.lineTo(x, base - s * 0.95); g.lineTo(x + s * 0.35, base); g.fill();
      g.fillStyle = c2; g.beginPath(); g.moveTo(x + s * 0.35, base); g.lineTo(x, base - s * 0.95); g.lineTo(x + s, base); g.fill();
    };
    pyr(W * 0.72, GY + 4, 260, '#e9b65c', '#c98f3a'); pyr(W * 0.45, GY + 4, 170, '#e9b65c', '#c98f3a'); pyr(W * 0.92, GY + 4, 120, '#e9b65c', '#c98f3a');
    ellipse(g, W * 0.3, GY + 80, 700, 140, '#f2c46d'); g.fillStyle = '#eab95a'; g.fillRect(0, GY - 2, W, H);
    g.fillStyle = 'rgba(255,255,255,.35)';
    for (let i = 0; i < 6; i++) { const x = drift(i * 230, 40, t), y = GY + 20 + hash(i) * 70; g.fillRect(x, y, 40 + hash(i + 2) * 40, 3); }
  },
  sea(g, t) {
    g.fillStyle = grad(g, '#8fdcff', '#e6f8ff', 0, H * 0.42); g.fillRect(0, 0, W, H);
    circle(g, W * 0.15, 110, 55, '#ffd23f'); cloud(g, drift(700, 14, t), 90, 0.8);
    g.fillStyle = grad(g, '#2f9fe6', '#0f5fae', H * 0.42, GY); g.fillRect(0, H * 0.42, W, H);
    g.strokeStyle = 'rgba(255,255,255,.7)'; g.lineWidth = 5;
    for (let r = 0; r < 4; r++) { const y0 = H * 0.48 + r * 55; g.beginPath(); for (let x = 0; x <= W; x += 20) g.lineTo(x, y0 + Math.sin(x / 50 + t * 2 + r) * 7); g.stroke(); }
    g.fillStyle = 'rgba(255,255,255,.6)';
    for (let i = 0; i < 14; i++) { const x = hash(i) * W, y = GY - ((t * 60 + hash(i + 3) * 400) % (GY - H * 0.45)); g.beginPath(); g.arc(x + Math.sin(t * 2 + i) * 8, y, 5 + hash(i + 5) * 6, 0, 7); g.fill(); }
    g.fillStyle = '#f5d48a'; g.beginPath(); g.moveTo(0, GY - 14); for (let x = 0; x <= W; x += 40) g.lineTo(x, GY - 14 + Math.sin(x / 90) * 8); g.lineTo(W, H); g.lineTo(0, H); g.fill();
  },
  city(g, t) {
    g.fillStyle = grad(g, '#9fd8ff', '#e8f6ff', 0, GY); g.fillRect(0, 0, W, H);
    cloud(g, drift(100, 15, t), 80, 0.7); cloud(g, drift(700, 10, t), 130, 0.9);
    for (const [x, hgt, bw, c] of BUILDINGS) {
      const top = GY - 60 - hgt; g.fillStyle = c; g.fillRect(x, top, bw, hgt + 60);
      g.fillStyle = '#fff3b0';
      for (let wy = top + 18; wy < GY - 70; wy += 34) for (let wx = x + 14; wx < x + bw - 20; wx += 30) {
        if (hash(wx * 3 + wy) > 0.35) g.fillRect(wx, wy, 16, 20);
      }
    }
    g.fillStyle = '#5b5f6b'; g.fillRect(0, GY - 6, W, H);
    g.fillStyle = '#ffd23f'; for (let x = -((t * 120) % 160); x < W; x += 160) g.fillRect(x, GY + 40, 80, 8);
  },
  space(g, t) {
    g.fillStyle = grad(g, '#0b1030', '#26306b'); g.fillRect(0, 0, W, H); stars(g, t);
    circle(g, W * 0.2, 170, 70, '#ff9f45'); g.strokeStyle = '#ffd8a8'; g.lineWidth = 10; g.beginPath(); g.ellipse(W * 0.2, 170, 125, 26, -0.3, 0, 7); g.stroke();
    g.save(); g.translate(drift(200, 60, t), 110 + Math.sin(t) * 10); g.rotate(-0.3);
    g.fillStyle = '#fff'; g.fillRect(-30, -10, 60, 20); g.fillStyle = '#ff5a36'; g.beginPath(); g.moveTo(30, -10); g.lineTo(52, 0); g.lineTo(30, 10); g.fill();
    g.fillStyle = '#ffd23f'; g.beginPath(); g.moveTo(-30, -7); g.lineTo(-48 - Math.sin(t * 20) * 6, 0); g.lineTo(-30, 7); g.fill(); g.restore();
    ellipse(g, W / 2, H + 170, W * 0.75, 300, '#c9cbe0');
    for (const [x, y, r] of [[200, 660, 40], [760, 640, 28], [1080, 680, 46], [480, 700, 22]]) ellipse(g, x, y, r, r * 0.35, '#a9abc8');
  },
  night(g, t) {
    g.fillStyle = grad(g, '#0d1b3d', '#2d4f8a'); g.fillRect(0, 0, W, H); stars(g, t, 0.9);
    circle(g, W * 0.8, 130, 62, '#fff3b0'); circle(g, W * 0.8 + 28, 112, 56, '#16295a');
    ellipse(g, W * 0.3, GY + 50, 560, 220, '#1d5a3c'); g.fillStyle = '#164a31'; g.fillRect(0, GY - 6, W, H);
    for (let i = 0; i < 12; i++) { g.globalAlpha = 0.4 + 0.6 * Math.abs(Math.sin(t * 2 + i)); circle(g, hash(i) * W + Math.sin(t + i) * 30, GY - 60 - hash(i + 2) * 200 + Math.cos(t * 1.3 + i) * 20, 5, '#f6ff7a'); }
    g.globalAlpha = 1;
  },
  party(g, t) {
    g.fillStyle = grad(g, '#fff0f6', '#ffd6e8'); g.fillRect(0, 0, W, H);
    for (let r = 0; r < 2; r++) { const y0 = 40 + r * 70; for (let i = 0; i < 14; i++) { const x = i * W / 13 - 20 + r * 40; g.fillStyle = ['#ff5a36', '#3fa9f5', '#ffd23f', '#45c46b'][(i + r) % 4]; g.beginPath(); g.moveTo(x, y0); g.lineTo(x + 70, y0 + 8); g.lineTo(x + 32, y0 + 70); g.fill(); } }
    for (const [x, y, p, c] of CONF) { g.fillStyle = c; g.save(); g.translate(x + Math.sin(t * 2 + p) * 20, (y + t * 90) % H); g.rotate(t * 3 + p); g.fillRect(-6, -3, 12, 6); g.restore(); }
    g.fillStyle = '#f4b36b'; g.fillRect(0, GY - 6, W, H); g.strokeStyle = '#d98f45'; g.lineWidth = 3;
    for (let x = 0; x < W; x += 120) { g.beginPath(); g.moveTo(x, GY - 6); g.lineTo(x, H); g.stroke(); }
  },
};

/** photo: an image/canvas used when key === 'photo'. */
export function drawBackground(g, key, t, photo) {
  if (key === 'photo' && photo) {
    const s = Math.max(W / photo.width, H / photo.height) * (1 + 0.04 * Math.sin(t * 0.5));
    g.drawImage(photo, (W - photo.width * s) / 2, (H - photo.height * s) / 2, photo.width * s, photo.height * s);
    return;
  }
  (painters[key] || painters.garden)(g, t);
}
