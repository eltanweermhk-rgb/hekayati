// How a character moves. Every motion returns a pose for time t (seconds).
// x = feet position on the 1280-wide stage, y = lift (negative is up),
// r = rotation (radians), sx/sy = squash & stretch, sway = top shifts sideways
// while the feet stay, wave = jelly wobble, flip = face the other way.

export const W = 1280, H = 720, GROUND = H * 0.86;

const pose = (o) => Object.assign({ x: W / 2, y: 0, r: 0, sx: 1, sy: 1, sway: 0, wave: 0, flip: 1 }, o);
const breathe = (t) => 1 + 0.018 * Math.sin(t * 2.2);

export const MOTIONS = [
  { key: 'still', label: 'واقف', fn: (t, x) => pose({ x, sy: breathe(t), sway: Math.sin(t * 1.1) * 4 }) },
  { key: 'jump', label: 'نط', fn: (t, x) => {
      const p = (t * 1.3) % 1, lift = 4 * p * (1 - p), land = p < 0.1 || p > 0.9;
      return pose({ x, y: -lift * 230, sx: land ? 1.14 : 0.95, sy: land ? 0.84 : 1.06 });
  } },
  { key: 'walk', label: 'مشي', fn: (t, x) => {
      const ph = t * 0.55, dir = Math.cos(ph) >= 0 ? 1 : -1;
      return pose({ x: x + W * 0.2 * Math.sin(ph), y: -Math.abs(Math.sin(t * 7)) * 20, r: Math.sin(t * 7) * 0.07, flip: dir, sway: Math.sin(t * 7) * 6 });
  } },
  { key: 'run', label: 'يجري', fn: (t) => {
      const k = (t * 0.32) % 1;
      return pose({ x: -W * 0.18 + W * 1.36 * k, y: -Math.abs(Math.sin(t * 12)) * 30, r: 0.12 + Math.sin(t * 12) * 0.05, sway: 18, sx: 1.04, sy: 0.97 });
  } },
  { key: 'fly', label: 'طيران', fn: (t, x) => pose({
      x: x + W * 0.24 * Math.sin(t * 0.9), y: -190 - 70 * Math.sin(t * 1.8),
      r: Math.cos(t * 0.9) * 0.16, flip: Math.cos(t * 0.9) < 0 ? -1 : 1,
  }) },
  { key: 'dance', label: 'رقص', fn: (t, x) => pose({ x, y: -Math.abs(Math.sin(t * 5)) * 22, sway: Math.sin(t * 5) * 70, sy: 1 + 0.05 * Math.sin(t * 10) }) },
  { key: 'wave', label: 'يسلّم', fn: (t, x) => pose({ x, sway: Math.sin(t * 7) * 26, r: Math.sin(t * 3.5) * 0.04, sy: breathe(t) }) },
  { key: 'talk', label: 'يتكلم', fn: (t, x, level) => {
      const l = level == null ? (0.5 + 0.5 * Math.sin(t * 13)) * (Math.sin(t * 1.7) > -0.3 ? 1 : 0.1) : level;
      return pose({ x, y: -l * 14, sy: 1 + l * 0.1, sx: 1 - l * 0.03, sway: Math.sin(t * 3) * 8 });
  } },
  { key: 'jelly', label: 'جيلي', fn: (t, x) => pose({ x, wave: 16, sx: 1 + 0.08 * Math.sin(t * 6), sy: 1 - 0.08 * Math.sin(t * 6) }) },
  { key: 'spin', label: 'لف', fn: (t, x) => pose({ x, y: -40 - 30 * Math.abs(Math.sin(t * 2)), sx: Math.cos(t * 4) }) },
  { key: 'grow', label: 'يكبر', fn: (t, x) => {
      const e = t < 1.6 ? 1 - Math.exp(-t * 4) * Math.cos(t * 10) : 1 + 0.04 * Math.sin(t * 4);
      const s = Math.max(0.05, e);
      return pose({ x, sx: s, sy: s });
  } },
  { key: 'enter', label: 'يدخل', fn: (t, x) => {
      const from = x < W / 2 ? -W * 0.25 : W * 1.25;
      if (t < 1.3) {
        const k = 1 - Math.pow(1 - t / 1.3, 3);
        return pose({ x: from + (x - from) * k, y: -Math.abs(Math.sin(t * 9)) * 26, r: Math.sin(t * 9) * 0.06, flip: from < x ? 1 : -1 });
      }
      return pose({ x, sy: breathe(t), flip: from < x ? 1 : -1 });
  } },
  { key: 'shake', label: 'خايف', fn: (t, x) => pose({ x: x + Math.sin(t * 60) * 5, sx: 0.96, sy: 0.94 + 0.02 * Math.sin(t * 30) }) },
];

export const motionByKey = (k) => MOTIONS.find((m) => m.key === k) || MOTIONS[0];

export const POSITIONS = [
  { key: 'right', label: 'يمين', x: W * 0.74 },
  { key: 'center', label: 'نص', x: W * 0.5 },
  { key: 'left', label: 'شمال', x: W * 0.26 },
];
export const positionX = (k) => (POSITIONS.find((p) => p.key === k) || POSITIONS[1]).x;

export const SIZES = [
  { key: 's', label: 'صغير', h: 0.34 },
  { key: 'm', label: 'وسط', h: 0.48 },
  { key: 'l', label: 'كبير', h: 0.64 },
];
export const sizeH = (k) => (SIZES.find((s) => s.key === k) || SIZES[1]).h;

export const hash = (n) => { const s = Math.sin(n * 127.1) * 43758.5; return s - Math.floor(s); };
