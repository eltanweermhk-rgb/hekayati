// Photo of a drawing → white paper → cut-out character. Pure JS, works offline.

export function makeCanvas(w, h) {
  const c = document.createElement('canvas');
  c.width = Math.max(1, Math.round(w));
  c.height = Math.max(1, Math.round(h));
  return c;
}

/** Decodes a photo (EXIF rotation applied) into a canvas no bigger than maxSide. */
export async function loadPhoto(file, maxSide = 1000) {
  let src;
  try {
    src = await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch (_) {
    src = await new Promise((res, rej) => {
      const im = new Image();
      im.onload = () => res(im);
      im.onerror = rej;
      im.src = URL.createObjectURL(file);
    });
  }
  const w = src.width, h = src.height;
  const k = Math.min(1, maxSide / Math.max(w, h));
  const c = makeCanvas(w * k, h * k);
  const g = c.getContext('2d');
  g.imageSmoothingQuality = 'high';
  g.drawImage(src, 0, 0, c.width, c.height);
  if (src.close) src.close();
  return c;
}

// ---------- small image-processing helpers on single-channel arrays ----------

function maxFilter(src, w, h, r) {
  const tmp = new Uint8Array(w * h), out = new Uint8Array(w * h);
  for (let y = 0; y < h; y++) {
    const row = y * w;
    for (let x = 0; x < w; x++) {
      let m = 0;
      const a = Math.max(0, x - r), b = Math.min(w - 1, x + r);
      for (let i = a; i <= b; i++) { const v = src[row + i]; if (v > m) m = v; }
      tmp[row + x] = m;
    }
  }
  for (let x = 0; x < w; x++) {
    for (let y = 0; y < h; y++) {
      let m = 0;
      const a = Math.max(0, y - r), b = Math.min(h - 1, y + r);
      for (let i = a; i <= b; i++) { const v = tmp[i * w + x]; if (v > m) m = v; }
      out[y * w + x] = m;
    }
  }
  return out;
}

function minFilter(src, w, h, r) {
  const tmp = new Uint8Array(w * h), out = new Uint8Array(w * h);
  for (let y = 0; y < h; y++) {
    const row = y * w;
    for (let x = 0; x < w; x++) {
      let m = 255;
      const a = Math.max(0, x - r), b = Math.min(w - 1, x + r);
      for (let i = a; i <= b; i++) { const v = src[row + i]; if (v < m) m = v; }
      tmp[row + x] = m;
    }
  }
  for (let x = 0; x < w; x++) {
    for (let y = 0; y < h; y++) {
      let m = 255;
      const a = Math.max(0, y - r), b = Math.min(h - 1, y + r);
      for (let i = a; i <= b; i++) { const v = tmp[i * w + x]; if (v < m) m = v; }
      out[y * w + x] = m;
    }
  }
  return out;
}

function boxBlur(src, w, h, r) {
  const tmp = new Float32Array(w * h), out = new Float32Array(w * h);
  for (let y = 0; y < h; y++) {
    const row = y * w;
    for (let x = 0; x < w; x++) {
      let s = 0, n = 0;
      for (let i = Math.max(0, x - r); i <= Math.min(w - 1, x + r); i++) { s += src[row + i]; n++; }
      tmp[row + x] = s / n;
    }
  }
  for (let x = 0; x < w; x++) {
    for (let y = 0; y < h; y++) {
      let s = 0, n = 0;
      for (let i = Math.max(0, y - r); i <= Math.min(h - 1, y + r); i++) { s += tmp[i * w + x]; n++; }
      out[y * w + x] = s / n;
    }
  }
  return out;
}

const clamp255 = (v) => (v < 0 ? 0 : v > 255 ? 255 : v);

// ---------- step 1: white paper, strong colours ----------

/**
 * Divides by an estimate of the empty paper (a wide max-filter removes the
 * drawing, then it is smoothed). Shadows, yellow light and even a plain table
 * around the sheet turn white. The window is wide so big coloured fills survive.
 */
export function whiten(canvas) {
  const w = canvas.width, h = canvas.height;
  const g = canvas.getContext('2d', { willReadFrequently: true });
  const img = g.getImageData(0, 0, w, h);
  const d = img.data;

  const F = 4;
  const sw = Math.ceil(w / F), sh = Math.ceil(h / F);
  const r = Math.max(3, Math.floor(Math.max(sw, sh) / 16));
  const paper = [];
  for (let c = 0; c < 3; c++) {
    const small = new Uint8Array(sw * sh);
    for (let y = 0; y < sh; y++) {
      for (let x = 0; x < sw; x++) {
        let s = 0, n = 0;
        for (let yy = y * F; yy < Math.min(h, y * F + F); yy++) {
          for (let xx = x * F; xx < Math.min(w, x * F + F); xx++) { s += d[(yy * w + xx) * 4 + c]; n++; }
        }
        small[y * sw + x] = s / n;
      }
    }
    let p = maxFilter(small, sw, sh, r);
    let b = boxBlur(p, sw, sh, Math.max(1, r >> 1));
    b = boxBlur(b, sw, sh, Math.max(1, r >> 1));
    paper.push(b);
  }

  const out = g.createImageData(w, h);
  const o = out.data;
  for (let y = 0; y < h; y++) {
    const fy = Math.min(sh - 1.001, Math.max(0, y / F - 0.5));
    const y0 = Math.floor(fy), ty = fy - y0;
    for (let x = 0; x < w; x++) {
      const fx = Math.min(sw - 1.001, Math.max(0, x / F - 0.5));
      const x0 = Math.floor(fx), tx = fx - x0;
      const i = (y * w + x) * 4;
      const i00 = y0 * sw + x0, i01 = i00 + 1, i10 = i00 + sw, i11 = i10 + 1;
      const v = [0, 0, 0];
      for (let c = 0; c < 3; c++) {
        const P = paper[c];
        const pv = (P[i00] * (1 - tx) + P[i01] * tx) * (1 - ty) + (P[i10] * (1 - tx) + P[i11] * tx) * ty;
        v[c] = clamp255((d[i + c] * 255) / Math.max(pv, 1)) * 1.15 - 30;
      }
      const gray = (v[0] + v[1] + v[2]) / 3;
      o[i] = clamp255(gray + (v[0] - gray) * 1.3);
      o[i + 1] = clamp255(gray + (v[1] - gray) * 1.3);
      o[i + 2] = clamp255(gray + (v[2] - gray) * 1.3);
      o[i + 3] = 255;
    }
  }
  const res = makeCanvas(w, h);
  res.getContext('2d').putImageData(out, 0, 0);
  return res;
}

// ---------- step 2: find the character ----------

/**
 * Returns a canvas whose alpha is the character: lines + coloured areas,
 * gaps closed, and everything enclosed by the outline filled in.
 */
export function autoMask(canvas) {
  const w = canvas.width, h = canvas.height, N = w * h;
  const d = canvas.getContext('2d', { willReadFrequently: true }).getImageData(0, 0, w, h).data;
  const gray = new Uint8Array(N);
  const fg = new Uint8Array(N);
  for (let p = 0, i = 0; p < N; p++, i += 4) {
    const r = d[i], g = d[i + 1], b = d[i + 2];
    gray[p] = (r * 299 + g * 587 + b * 114) / 1000;
    const mx = Math.max(r, g, b), mn = Math.min(r, g, b);
    const sat = mx ? ((mx - mn) * 255) / mx : 0;
    if (sat > 50 || gray[p] < 120) fg[p] = 1;
  }

  // Adaptive threshold (mean of a block) for pencil lines, via an integral image.
  const short = Math.min(w, h);
  const block = Math.max(15, Math.floor(short / 30) | 1);
  const half = block >> 1;
  const integral = new Float64Array((w + 1) * (h + 1));
  for (let y = 0; y < h; y++) {
    let rowSum = 0;
    for (let x = 0; x < w; x++) {
      rowSum += gray[y * w + x];
      integral[(y + 1) * (w + 1) + x + 1] = integral[y * (w + 1) + x + 1] + rowSum;
    }
  }
  for (let y = 0; y < h; y++) {
    const y0 = Math.max(0, y - half), y1 = Math.min(h - 1, y + half);
    for (let x = 0; x < w; x++) {
      const x0 = Math.max(0, x - half), x1 = Math.min(w - 1, x + half);
      const sum = integral[(y1 + 1) * (w + 1) + x1 + 1] - integral[y0 * (w + 1) + x1 + 1] - integral[(y1 + 1) * (w + 1) + x0] + integral[y0 * (w + 1) + x0];
      const mean = sum / ((x1 - x0 + 1) * (y1 - y0 + 1));
      if (gray[y * w + x] <= mean - 15) fg[y * w + x] = 1;
    }
  }

  // Remove specks, then close small gaps in the outline.
  let m = fg.map((v) => v * 255);
  m = maxFilter(minFilter(m, w, h, 1), w, h, 1);
  const cr = Math.max(2, (Math.max(5, Math.floor(short / 150) | 1) - 1) >> 1);
  m = minFilter(maxFilter(m, w, h, cr), w, h, cr);

  // Flood the outside from the border (4-connected) through empty pixels.
  const outside = new Uint8Array(N);
  const stack = new Int32Array(N);
  let sp = 0;
  const seed = (p) => { if (!outside[p] && m[p] === 0) { outside[p] = 1; stack[sp++] = p; } };
  for (let x = 0; x < w; x++) { seed(x); seed((h - 1) * w + x); }
  for (let y = 0; y < h; y++) { seed(y * w); seed(y * w + w - 1); }
  while (sp > 0) {
    const p = stack[--sp];
    const x = p % w;
    if (x > 0) seed(p - 1);
    if (x < w - 1) seed(p + 1);
    if (p >= w) seed(p - w);
    if (p < N - w) seed(p + w);
  }

  // Connected pieces of "not outside"; keep the big ones.
  const label = new Int32Array(N);
  const areas = [0];
  let next = 1;
  for (let s = 0; s < N; s++) {
    if (outside[s] || label[s]) continue;
    let area = 0;
    sp = 0;
    stack[sp++] = s;
    label[s] = next;
    while (sp > 0) {
      const p = stack[--sp];
      area++;
      const x = p % w, y = (p / w) | 0;
      for (let dy = -1; dy <= 1; dy++) {
        const yy = y + dy;
        if (yy < 0 || yy >= h) continue;
        for (let dx = -1; dx <= 1; dx++) {
          const xx = x + dx;
          if (xx < 0 || xx >= w) continue;
          const q = yy * w + xx;
          if (!outside[q] && !label[q]) { label[q] = next; stack[sp++] = q; }
        }
      }
    }
    areas.push(area);
    next++;
  }
  let maxArea = 0;
  for (const a of areas) if (a > maxArea) maxArea = a;
  const keep = areas.map((a) => a >= maxArea * 0.15 && a >= N * 0.0005);
  const alpha = new Uint8Array(N);
  const nothing = maxArea < N * 0.01;
  for (let p = 0; p < N; p++) alpha[p] = nothing || (label[p] && keep[label[p]]) ? 255 : 0;
  const soft = boxBlur(alpha, w, h, 1);

  const mask = makeCanvas(w, h);
  const mg = mask.getContext('2d');
  const md = mg.createImageData(w, h);
  for (let p = 0, i = 0; p < N; p++, i += 4) {
    md.data[i] = md.data[i + 1] = md.data[i + 2] = 255;
    md.data[i + 3] = soft[p];
  }
  mg.putImageData(md, 0, 0);
  return mask;
}

/** A fully opaque mask (used when the child turns off "remove the paper"). */
export function fullMask(w, h) {
  const c = makeCanvas(w, h);
  const g = c.getContext('2d');
  g.fillStyle = '#fff';
  g.fillRect(0, 0, w, h);
  return c;
}

// ---------- step 3: final transparent picture ----------

/** Applies the mask, crops tightly and returns a PNG blob (or null if empty). */
export async function composeCutout(image, mask, maxSide = 800) {
  const w = image.width, h = image.height;
  const a = mask.getContext('2d', { willReadFrequently: true }).getImageData(0, 0, w, h).data;
  let x0 = w, y0 = h, x1 = -1, y1 = -1;
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      if (a[(y * w + x) * 4 + 3] > 24) {
        if (x < x0) x0 = x;
        if (x > x1) x1 = x;
        if (y < y0) y0 = y;
        if (y > y1) y1 = y;
      }
    }
  }
  if (x1 < 0) return null;
  const pad = 6;
  x0 = Math.max(0, x0 - pad); y0 = Math.max(0, y0 - pad);
  x1 = Math.min(w - 1, x1 + pad); y1 = Math.min(h - 1, y1 + pad);
  const cw = x1 - x0 + 1, ch = y1 - y0 + 1;
  const k = Math.min(1, maxSide / Math.max(cw, ch));
  const out = makeCanvas(cw * k, ch * k);
  const g = out.getContext('2d');
  g.imageSmoothingQuality = 'high';
  g.drawImage(image, x0, y0, cw, ch, 0, 0, out.width, out.height);
  g.globalCompositeOperation = 'destination-in';
  g.drawImage(mask, x0, y0, cw, ch, 0, 0, out.width, out.height);
  const blob = await new Promise((res) => out.toBlob(res, 'image/png'));
  return { blob, width: out.width, height: out.height };
}
