// One drawing engine for the live preview, the player and the exported video.
import { W, H, GROUND, motionByKey, positionX, sizeH, hash } from './motions.js';
import { drawBackground } from './scenery.js';

export const FONT = '"Baloo", "Noto Naskh Arabic", system-ui, sans-serif';
export const TITLE_SECONDS = 2.2;
export const END_SECONDS = 2.4;
const STRIPS = 28;

export function sceneDuration(scene) {
  if (scene.voice && scene.voiceDur && scene.fitVoice !== false) return Math.max(scene.duration, Math.ceil((scene.voiceDur + 0.6) * 2) / 2);
  return scene.duration;
}

/** Voice loudness 0..1 at time t, from the envelope computed when it was recorded. */
export function voiceLevel(env, t) {
  if (!env) return null;
  const i = Math.floor(t * 30);
  return i >= 0 && i < env.length ? env[i] : 0;
}

function drawActor(g, img, actor, t, dur, level) {
  const motion = motionByKey(actor.motion);
  const p = motion.fn(t, positionX(actor.pos), motion.key === 'talk' ? level : undefined, dur);
  let h = H * sizeH(actor.size);
  let w = (img.width * h) / img.height;
  if (w > W * 0.5) { w = W * 0.5; h = (img.height * w) / img.width; }

  // Tiny hand-drawn jitter, 8 times a second.
  const beat = Math.floor(t * 8) + (actor.seed || 0) * 13;
  const jx = (hash(beat) - 0.5) * 4, jr = (hash(beat + 9) - 0.5) * 0.02;

  // Shadow shrinks as the character goes up.
  const k = Math.max(0.35, 1 + p.y / 520);
  g.fillStyle = 'rgba(0,0,0,.18)';
  g.beginPath();
  g.ellipse(p.x, GROUND + 4, Math.max(4, w * 0.36 * k * Math.abs(p.sx)), 16 * k, 0, 0, 7);
  g.fill();

  const flip = p.flip * (actor.flip ? -1 : 1);
  g.save();
  g.translate(p.x + jx, GROUND + p.y);
  g.rotate(p.r + jr);
  g.scale(p.sx * flip, p.sy);
  const sh = img.height / STRIPS, dh = h / STRIPS;
  for (let i = 0; i < STRIPS; i++) {
    const f = 1 - (i + 0.5) / STRIPS;
    const dx = p.sway * f * f + (p.wave ? Math.sin(t * 9 + i * 0.6) * p.wave : 0);
    g.drawImage(img, 0, i * sh, img.width, sh + 0.6, -w / 2 + dx, -h + i * dh, w, dh + 1);
  }
  g.restore();
  return { x: p.x, top: GROUND + p.y - h * p.sy, w };
}

function wrapLines(g, text, maxWidth) {
  const words = text.split(/\s+/).filter(Boolean);
  const lines = [];
  let line = '';
  for (const word of words) {
    const test = line ? line + ' ' + word : word;
    if (g.measureText(test).width > maxWidth && line) { lines.push(line); line = word; } else line = test;
  }
  if (line) lines.push(line);
  return lines.slice(0, 3);
}

function roundRect(g, x, y, w, h, r) {
  g.beginPath();
  g.moveTo(x + r, y);
  g.arcTo(x + w, y, x + w, y + h, r);
  g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r);
  g.arcTo(x, y, x + w, y, r);
  g.closePath();
}

function drawBubble(g, text, anchor, t) {
  const size = 46;
  g.font = `800 ${size}px ${FONT}`;
  g.direction = 'rtl';
  g.textAlign = 'center';
  g.textBaseline = 'middle';
  const lines = wrapLines(g, text, 600);
  if (!lines.length) return;
  const tw = Math.max(...lines.map((l) => g.measureText(l).width));
  const bw = tw + 64, bh = lines.length * (size * 1.25) + 34;
  const pop = t < 0.35 ? 0.6 + 0.4 * Math.sin((t / 0.35) * Math.PI * 0.5) * 1.08 : 1;

  let bx, by, tail = null;
  if (anchor) {
    bx = Math.min(W - bw - 20, Math.max(20, anchor.x - bw / 2));
    by = Math.max(20, anchor.top - bh - 46);
    tail = { x: Math.min(bx + bw - 50, Math.max(bx + 50, anchor.x)), y: Math.min(anchor.top - 6, by + bh + 40) };
  } else {
    bx = W / 2 - bw / 2;
    by = 24;
  }
  g.save();
  g.translate(bx + bw / 2, by + bh / 2);
  g.scale(pop, pop);
  g.translate(-(bx + bw / 2), -(by + bh / 2));
  g.lineWidth = 6;
  g.strokeStyle = '#1b1b2f';
  g.fillStyle = '#fff';
  if (tail) {
    g.beginPath();
    g.moveTo(tail.x - 22, by + bh - 4);
    g.lineTo(tail.x, tail.y);
    g.lineTo(tail.x + 22, by + bh - 4);
    g.closePath();
    g.fill();
    g.stroke();
  }
  roundRect(g, bx, by, bw, bh, 34);
  g.fill();
  g.stroke();
  if (tail) { g.fillRect(tail.x - 18, by + bh - 10, 36, 8); }
  g.fillStyle = '#1b1b2f';
  lines.forEach((l, i) => g.fillText(l, bx + bw / 2, by + 17 + size * 0.62 + i * size * 1.25));
  g.restore();
}

/**
 * assets: { chars: Map(charId → image), photos: Map(mediaId → image), env: Map(sceneId → Float32Array) }
 */
export function drawScene(g, scene, assets, t) {
  const dur = sceneDuration(scene);
  drawBackground(g, scene.bg, t, scene.bgPhoto ? assets.photos.get(scene.bgPhoto) : null);
  const level = voiceLevel(assets.env.get(scene.id), t);
  const anchors = [];
  scene.actors.forEach((a, i) => {
    const img = assets.chars.get(a.charId);
    anchors[i] = img ? drawActor(g, img, { ...a, seed: i }, t, dur, level) : null;
  });
  if (scene.caption && scene.caption.trim()) {
    const who = scene.captionActor ?? 0;
    drawBubble(g, scene.caption.trim(), who >= 0 ? anchors[who] : null, t);
  }
}

function titleCard(g, title, sub, t) {
  g.fillStyle = '#ffd23f';
  g.fillRect(0, 0, W, H);
  // confetti dots
  for (let i = 0; i < 40; i++) {
    g.fillStyle = ['#ff5a36', '#3fa9f5', '#45c46b', '#ffffff'][i % 4];
    g.beginPath();
    g.arc(hash(i) * W, ((hash(i + 40) * H + t * 60 * (0.5 + hash(i + 80))) % H), 6 + hash(i + 7) * 6, 0, 7);
    g.fill();
  }
  const s = Math.min(1, 0.5 + t * 1.6) + (t < 0.5 ? 0 : 0.02 * Math.sin(t * 4));
  g.save();
  g.translate(W / 2, H / 2);
  g.scale(s, s);
  g.direction = 'rtl';
  g.textAlign = 'center';
  g.textBaseline = 'middle';
  g.fillStyle = '#1b1b2f';
  let size = 120;
  g.font = `800 ${size}px ${FONT}`;
  while (g.measureText(title).width > W - 140 && size > 50) { size -= 6; g.font = `800 ${size}px ${FONT}`; }
  g.fillText(title, 0, sub ? -24 : 0);
  if (sub) {
    g.font = `700 40px ${FONT}`;
    g.fillText(sub, 0, size * 0.55 + 10);
  }
  g.restore();
}

export function timeline(project) {
  const parts = [{ kind: 'title', dur: TITLE_SECONDS }];
  for (const s of project.scenes) parts.push({ kind: 'scene', scene: s, dur: sceneDuration(s) });
  parts.push({ kind: 'end', dur: END_SECONDS });
  let at = 0;
  for (const p of parts) { p.start = at; at += p.dur; }
  return { parts, total: at };
}

export function drawMovie(g, project, assets, tl, time) {
  const part = tl.parts.find((p) => time < p.start + p.dur) || tl.parts[tl.parts.length - 1];
  const t = time - part.start;
  if (part.kind === 'title') {
    titleCard(g, project.title || 'فيلمي', project.director ? `إخراج: ${project.director}` : '', t);
    fade(g, (t - (part.dur - 0.35)) / 0.35);
  } else if (part.kind === 'scene') {
    drawScene(g, part.scene, assets, t);
    fade(g, 1 - t / 0.35);
    fade(g, (t - (part.dur - 0.25)) / 0.25);
  } else {
    titleCard(g, 'النهاية', '', t);
    fade(g, 1 - t / 0.35);
  }
}

function fade(g, a) {
  a = Math.min(1, Math.max(0, a));
  if (!a) return;
  g.fillStyle = `rgba(0,0,0,${a})`;
  g.fillRect(0, 0, W, H);
}
