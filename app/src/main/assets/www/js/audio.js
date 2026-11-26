// Music, voice recording and the audio mix that goes into the video.
let ac = null, master, musicGain, voiceGain, dest;

export function audio() {
  if (!ac) {
    ac = new (window.AudioContext || window.webkitAudioContext)();
    master = ac.createGain();
    master.gain.value = 0.9;
    master.connect(ac.destination);
    if (ac.createMediaStreamDestination) { dest = ac.createMediaStreamDestination(); master.connect(dest); }
    musicGain = ac.createGain();
    musicGain.gain.value = 0.22;
    musicGain.connect(master);
    voiceGain = ac.createGain();
    voiceGain.gain.value = 1.0;
    voiceGain.connect(master);
  }
  return ac;
}

export const recordingTrack = () => (dest ? dest.stream.getAudioTracks() : []);

// ---------- music ----------

export const MUSIC = [
  { key: 'none', label: 'بدون' },
  { key: 'happy', label: 'مرحة' },
  { key: 'adventure', label: 'مغامرة' },
  { key: 'calm', label: 'هادية' },
];

const SONGS = {
  happy: {
    step: 0.24, wave: 'triangle', root: 523.25,
    mel: [0, 4, 7, 9, 7, 4, 2, 4, 0, 2, 4, 7, 9, 12, 9, 7, 5, 9, 12, 9, 7, 4, 2, 0, 2, 4, 2, 0, -3, 0, 2, 0],
    bass: [0, 5, 7, 0], bassEvery: 4, drum: 8,
  },
  adventure: {
    step: 0.18, wave: 'square', root: 440,
    mel: [0, 3, 7, 3, 10, 7, 3, 7, 5, 8, 12, 8, 5, 3, 2, 3, 0, 3, 7, 10, 12, 10, 7, 3, 2, 5, 8, 5, 2, -2, 0, 0],
    bass: [0, -4, -2, 0], bassEvery: 2, drum: 4,
  },
  calm: {
    step: 0.42, wave: 'sine', root: 392,
    mel: [0, 4, 7, 12, 7, 4, -3, 0, 4, 9, 4, 0, -7, -3, 0, 5, 0, -3, -5, -1, 2, 7, 2, -1],
    bass: [0, -3, -7, -5], bassEvery: 6, drum: 0,
  },
};

let noiseBuf = null;
function noise() {
  if (!noiseBuf) {
    noiseBuf = ac.createBuffer(1, ac.sampleRate * 0.2, ac.sampleRate);
    const d = noiseBuf.getChannelData(0);
    for (let i = 0; i < d.length; i++) d[i] = (Math.random() * 2 - 1) * (1 - i / d.length);
  }
  return noiseBuf;
}

function tone(freq, at, dur, type, vol) {
  const o = ac.createOscillator(), g = ac.createGain();
  o.type = type;
  o.frequency.value = freq;
  g.gain.setValueAtTime(0, at);
  g.gain.linearRampToValueAtTime(vol, at + 0.02);
  g.gain.exponentialRampToValueAtTime(0.001, at + dur);
  o.connect(g);
  g.connect(musicGain);
  o.start(at);
  o.stop(at + dur + 0.05);
}

function drum(at) {
  const s = ac.createBufferSource(), g = ac.createGain(), f = ac.createBiquadFilter();
  s.buffer = noise();
  f.type = 'lowpass';
  f.frequency.value = 900;
  g.gain.value = 0.5;
  s.connect(f); f.connect(g); g.connect(musicGain);
  s.start(at);
}

/** Starts looping music at audio time `at`. Returns a stop function. */
export function startMusic(key, at) {
  const song = SONGS[key];
  if (!song) return () => {};
  musicGain.gain.cancelScheduledValues(ac.currentTime);
  musicGain.gain.setValueAtTime(0.22, ac.currentTime);
  let next = Math.max(at, ac.currentTime + 0.05), step = 0;
  const vol = song.wave === 'square' ? 0.22 : 0.5;
  const timer = setInterval(() => {
    while (next < ac.currentTime + 0.3) {
      tone(song.root * 2 ** (song.mel[step % song.mel.length] / 12), next, song.step * 0.95, song.wave, vol);
      if (step % song.bassEvery === 0) {
        const b = song.bass[Math.floor(step / (song.bassEvery * 4)) % song.bass.length];
        tone((song.root / 4) * 2 ** (b / 12), next, song.step * song.bassEvery * 0.9, 'sine', 0.7);
      }
      if (song.drum && step % song.drum === 0) drum(next);
      next += song.step;
      step++;
    }
  }, 50);
  return () => clearInterval(timer);
}

/** Lowers the music while someone is talking. */
export function duck(from, to) {
  const g = musicGain.gain;
  g.setTargetAtTime(0.07, from, 0.08);
  g.setTargetAtTime(0.22, to, 0.25);
}

// ---------- voice ----------

export async function startRecording() {
  const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
  const types = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg'];
  const mimeType = types.find((t) => window.MediaRecorder && MediaRecorder.isTypeSupported(t));
  const rec = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
  const parts = [];
  rec.ondataavailable = (e) => { if (e.data.size) parts.push(e.data); };
  const started = performance.now();
  rec.start();
  return {
    stop: () => new Promise((resolve) => {
      rec.onstop = () => {
        stream.getTracks().forEach((t) => t.stop());
        resolve({ blob: new Blob(parts, { type: rec.mimeType || 'audio/webm' }), seconds: (performance.now() - started) / 1000 });
      };
      rec.stop();
    }),
  };
}

export async function decode(blob) {
  audio();
  const buf = await blob.arrayBuffer();
  return await ac.decodeAudioData(buf);
}

/** Loudness per video frame (1/30 s), 0..1, so a character can "talk" with the voice. */
export function envelope(buffer) {
  const d = buffer.getChannelData(0);
  const step = Math.floor(buffer.sampleRate / 30);
  const n = Math.ceil(d.length / step);
  const env = new Float32Array(n);
  let max = 1e-6;
  for (let i = 0; i < n; i++) {
    let s = 0;
    const a = i * step, b = Math.min(d.length, a + step);
    for (let j = a; j < b; j++) s += d[j] * d[j];
    env[i] = Math.sqrt(s / Math.max(1, b - a));
    if (env[i] > max) max = env[i];
  }
  for (let i = 0; i < n; i++) env[i] = Math.min(1, Math.sqrt(env[i] / max) * 1.1);
  return env;
}

export function playVoice(buffer, at) {
  const s = ac.createBufferSource();
  s.buffer = buffer;
  s.connect(voiceGain);
  s.start(at);
  return s;
}
