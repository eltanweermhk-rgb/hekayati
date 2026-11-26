// Plays the whole film with sound, and optionally records it as a video.
import { timeline, drawMovie } from './render.js';
import { audio, startMusic, duck, playVoice, recordingTrack } from './audio.js';

const VIDEO_TYPES = [
  'video/mp4;codecs=avc1.42E01E,mp4a.40.2',
  'video/webm;codecs=vp9,opus',
  'video/webm;codecs=vp8,opus',
  'video/webm',
];

export function canRecord(canvas) {
  return !!(window.MediaRecorder && canvas.captureStream);
}

/**
 * opts: { record, onProgress(0..1), onDone({blob, ext} | null) }
 * Returns { stop() }.
 */
export async function playMovie(canvas, project, assets, voices, opts = {}) {
  const g = canvas.getContext('2d');
  const tl = timeline(project);
  const ac = audio();
  await ac.resume();
  const t0 = ac.currentTime + 0.25;

  const sources = [];
  const stopMusic = project.music && project.music !== 'none' ? startMusic(project.music, t0) : () => {};
  for (const p of tl.parts) {
    if (p.kind !== 'scene' || !p.scene.voice) continue;
    const buf = voices.get(p.scene.voice);
    if (!buf) continue;
    const at = t0 + p.start + 0.3;
    sources.push(playVoice(buf, at));
    duck(at, at + buf.duration);
  }

  let recorder = null, chunks = [], mime = '';
  if (opts.record) {
    const stream = canvas.captureStream(30);
    const tracks = [...stream.getVideoTracks(), ...recordingTrack()];
    mime = VIDEO_TYPES.find((t) => MediaRecorder.isTypeSupported(t)) || '';
    recorder = new MediaRecorder(new MediaStream(tracks), mime ? { mimeType: mime, videoBitsPerSecond: 5_000_000 } : undefined);
    recorder.ondataavailable = (e) => { if (e.data.size) chunks.push(e.data); };
    recorder.start(500);
  }

  let stopped = false, raf = 0;
  const finish = (completed) => {
    if (stopped) return;
    stopped = true;
    cancelAnimationFrame(raf);
    stopMusic();
    sources.forEach((s) => { try { s.stop(); } catch (_) {} });
    if (recorder) {
      recorder.onstop = () => {
        const type = recorder.mimeType || mime || 'video/webm';
        opts.onDone && opts.onDone(completed ? { blob: new Blob(chunks, { type }), ext: type.includes('mp4') ? 'mp4' : 'webm' } : null);
      };
      setTimeout(() => recorder.state !== 'inactive' && recorder.stop(), 200);
    } else {
      opts.onDone && opts.onDone(completed ? {} : null);
    }
  };

  const frame = () => {
    if (stopped) return;
    const time = Math.max(0, ac.currentTime - t0);
    drawMovie(g, project, assets, tl, Math.min(time, tl.total - 0.001));
    opts.onProgress && opts.onProgress(Math.min(1, time / tl.total));
    if (time >= tl.total) finish(true);
    else raf = requestAnimationFrame(frame);
  };
  raf = requestAnimationFrame(frame);
  return { stop: () => finish(false), total: tl.total };
}

/** Hands the video to the Android app (gallery), in chunks over the JS bridge. */
export async function saveVideo(blob, ext) {
  const native = window.HekayatiNative;
  if (!native) return { ok: false, browser: true };
  const token = native.beginVideo(ext);
  const buf = new Uint8Array(await blob.arrayBuffer());
  const CHUNK = 512 * 1024;
  for (let i = 0; i < buf.length; i += CHUNK) {
    const part = buf.subarray(i, i + CHUNK);
    let bin = '';
    for (let j = 0; j < part.length; j += 0x8000) bin += String.fromCharCode.apply(null, part.subarray(j, j + 0x8000));
    native.appendVideo(token, btoa(bin));
    if (i % (CHUNK * 8) === 0) await new Promise((r) => setTimeout(r, 0));
  }
  return JSON.parse(native.finishVideo(token));
}
