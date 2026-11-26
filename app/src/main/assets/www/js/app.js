import { store, uid, persist } from './store.js';
import { loadPhoto, whiten, autoMask, fullMask, composeCutout, makeCanvas } from './imaging.js';
import { MOTIONS, POSITIONS, SIZES, W, H } from './motions.js';
import { BACKGROUNDS } from './scenery.js';
import { drawScene, sceneDuration, timeline, FONT } from './render.js';
import { audio, MUSIC, startRecording, decode, envelope, playVoice } from './audio.js';
import { playMovie, saveVideo, canRecord } from './player.js';

// ---------- tiny DOM helper (text is always set as text, never as HTML) ----------
const $ = (s, r = document) => r.querySelector(s);
function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v == null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'style') el.style.cssText = v;
    else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (k === 'value') el.value = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const kid of kids.flat(3)) {
    if (kid == null || kid === false) continue;
    el.append(kid.nodeType ? kid : document.createTextNode(String(kid)));
  }
  return el;
}
const AR = (n) => String(n).replace(/\d/g, (d) => '٠١٢٣٤٥٦٧٨٩'[d]);

let toastTimer;
function toast(msg) {
  const t = $('#toast');
  t.textContent = msg;
  t.classList.add('on');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.remove('on'), 2600);
}

// ---------- state ----------
const S = { view: 'home', projects: [], chars: [], project: null, scene: 0, tab: 'actors', studio: null, studioReturn: 'home', pick: null };
const assets = { chars: new Map(), photos: new Map(), env: new Map() };
const voices = new Map();
const charUrls = new Map();
const overlays = [];

async function addCharToAssets(rec) {
  assets.chars.set(rec.id, await createImageBitmap(rec.blob));
  charUrls.set(rec.id, URL.createObjectURL(rec.blob));
}

let saveTimer = 0;
function save() {
  const p = S.project;
  if (!p) return;
  p.updatedAt = Date.now();
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => store.put('projects', p).catch(() => toast('ماقدرناش نحفظ')), 250);
}

const newScene = (from) => ({
  id: uid(), bg: from ? from.bg : 'garden', bgPhoto: from ? from.bgPhoto : null, duration: 5,
  caption: '', captionActor: 0, voice: null, voiceDur: 0,
  actors: from ? from.actors.map((a) => ({ ...a, motion: 'still' })) : [],
});
const newProject = (title) => ({ id: uid(), title, director: '', music: 'happy', scenes: [newScene()], createdAt: Date.now(), updatedAt: Date.now() });

// ---------- dialogs ----------
function openOverlay(el) {
  document.body.append(el);
  overlays.push(el);
}
function closeOverlay() {
  const el = overlays.pop();
  if (el) { el.dispatchEvent(new Event('closing')); el.remove(); }
}
function confirmBox(text, ok = 'أيوه', cancel = 'لأ') {
  return new Promise((resolve) => {
    const done = (v) => { closeOverlay(); resolve(v); };
    openOverlay(h('div', { class: 'overlay dialog', onclick: (e) => e.target === e.currentTarget && done(false) },
      h('div', { class: 'card box' }, h('p', {}, text),
        h('div', { class: 'row' },
          h('button', { class: 'btn primary grow', onclick: () => done(true) }, ok),
          h('button', { class: 'btn grow', onclick: () => done(false) }, cancel)))));
  });
}
function promptBox(title, value = '', placeholder = '') {
  return new Promise((resolve) => {
    const input = h('input', { class: 'field', value, placeholder, maxlength: 40 });
    const done = (v) => { closeOverlay(); resolve(v); };
    openOverlay(h('div', { class: 'overlay dialog' },
      h('div', { class: 'card box' }, h('p', {}, title), input,
        h('div', { class: 'row', style: 'margin-top:14px' },
          h('button', { class: 'btn primary grow', onclick: () => done(input.value.trim()) }, 'تمام'),
          h('button', { class: 'btn grow', onclick: () => done(null) }, 'إلغاء')))));
    setTimeout(() => input.focus(), 50);
  });
}

// ---------- sample content on first run ----------
function sampleCharacter() {
  const c = makeCanvas(420, 500), g = c.getContext('2d');
  g.lineCap = g.lineJoin = 'round'; g.lineWidth = 10; g.strokeStyle = '#222';
  g.beginPath(); g.moveTo(160, 390); g.lineTo(150, 478); g.lineTo(112, 484); g.moveTo(260, 390); g.lineTo(270, 478); g.lineTo(308, 484); g.stroke();
  g.beginPath(); g.moveTo(92, 270); g.quadraticCurveTo(40, 240, 34, 172); g.moveTo(328, 270); g.quadraticCurveTo(380, 240, 388, 172); g.stroke();
  g.fillStyle = '#ff8a3d';
  for (const [a, b, d] of [[130, 160, 95], [290, 160, 325]]) { g.beginPath(); g.moveTo(a, 170); g.lineTo(d, 70); g.lineTo(b, 150); g.closePath(); g.fill(); g.stroke(); }
  g.beginPath(); g.ellipse(210, 280, 130, 150, 0, 0, 7); g.fill(); g.stroke();
  g.fillStyle = '#ffd08a'; g.beginPath(); g.ellipse(210, 325, 70, 72, 0, 0, 7); g.fill();
  for (const x of [165, 255]) { g.fillStyle = '#fff'; g.beginPath(); g.arc(x, 225, 30, 0, 7); g.fill(); g.lineWidth = 7; g.stroke(); g.fillStyle = '#222'; g.beginPath(); g.arc(x + 6, 230, 12, 0, 7); g.fill(); }
  g.lineWidth = 9; g.beginPath(); g.arc(210, 268, 46, 0.18 * Math.PI, 0.82 * Math.PI); g.stroke();
  return c;
}

async function seedIfFirstRun() {
  let seeded = false;
  try { seeded = localStorage.getItem('seeded') === '1'; } catch (_) {}
  if (seeded) return;
  const c = sampleCharacter();
  const blob = await new Promise((r) => c.toBlob(r, 'image/png'));
  const ch = { id: uid(), name: 'كوكي', blob, width: c.width, height: c.height, createdAt: Date.now() };
  await store.put('characters', ch);
  const p = newProject('مغامرة كوكي');
  p.scenes[0] = { ...newScene(), caption: 'أهلاً! أنا كوكي', actors: [{ charId: ch.id, motion: 'enter', pos: 'center', size: 'm', flip: false }] };
  p.scenes.push({ ...newScene(), bg: 'desert', caption: 'يلا نزور الأهرامات!', actors: [{ charId: ch.id, motion: 'jump', pos: 'right', size: 'm', flip: false }] });
  p.scenes.push({ ...newScene(), bg: 'space', caption: 'ومن هنا على الفضاء', captionActor: -1, actors: [{ charId: ch.id, motion: 'fly', pos: 'center', size: 's', flip: false }] });
  await store.put('projects', p);
  try { localStorage.setItem('seeded', '1'); } catch (_) {}
}

// ---------- boot ----------
async function boot() {
  persist();
  try { await document.fonts.load(`800 40px ${FONT}`); } catch (_) {}
  await seedIfFirstRun();
  S.chars = (await store.all('characters')).sort((a, b) => a.createdAt - b.createdAt);
  await Promise.all(S.chars.map(addCharToAssets));
  S.projects = await store.all('projects');
  $('#camIn').addEventListener('change', onFile);
  $('#galIn').addEventListener('change', onFile);
  window.hekayatiBack = goBack;
  render();
}

function goBack() {
  if (overlays.length) { closeOverlay(); return true; }
  if (S.view === 'studio') { closeStudio(); return true; }
  if (S.view === 'film') { openHome(); return true; }
  return false;
}

function render() {
  cancelAnimationFrame(previewRaf);
  const app = $('#app');
  app.replaceChildren();
  if (S.view === 'home') app.append(viewHome());
  else if (S.view === 'film') app.append(viewFilm());
  else if (S.view === 'studio') app.append(viewStudio());
  window.scrollTo(0, 0);
}

// ---------- home ----------
async function openHome() {
  S.view = 'home';
  S.project = null;
  S.projects = await store.all('projects');
  render();
}

function sceneThumb(scene, w = 320) {
  const c = makeCanvas(w, (w * 9) / 16);
  const g = c.getContext('2d');
  g.scale(w / W, w / W);
  try { drawScene(g, scene, assets, 1.1); } catch (_) {}
  return c;
}

function viewHome() {
  const projects = [...S.projects].sort((a, b) => b.updatedAt - a.updatedAt);
  const art = makeCanvas(236, 236);
  const ag = art.getContext('2d');
  const sample = sampleCharacter();
  ag.drawImage(sample, 30, 8, 190, 226);
  art.className = 'hero-art';

  return h('div', { class: 'view' },
    h('div', { class: 'hero' },
      h('div', {}, h('h1', {}, 'حكايتي المتحركة'), h('p', {}, 'ارسم على ورقة، صوّرها، وخلّيها بطلة فيلم كرتون.')),
      art),
    h('button', { class: 'btn primary big', style: 'margin-top:16px', onclick: createFilm }, '＋ فيلم جديد'),
    projects.length
      ? h('div', { class: 'projects' }, projects.map((p) =>
        h('div', { class: 'card project', onclick: () => openFilm(p.id) },
          p.scenes[0] ? sceneThumb(p.scenes[0]) : makeCanvas(320, 180),
          h('div', { class: 'meta' }, h('b', {}, p.title || 'فيلمي'), h('span', {}, `${AR(p.scenes.length)} مشاهد`)),
          h('button', {
            class: 'icon-btn del', 'aria-label': 'امسح الفيلم',
            onclick: async (e) => {
              e.stopPropagation();
              if (await confirmBox(`نمسح «${p.title}»؟`, 'امسح', 'لأ')) {
                await store.del('projects', p.id);
                for (const s of p.scenes) { if (s.voice) store.del('media', s.voice); if (s.bgPhoto) store.del('media', s.bgPhoto); }
                openHome();
              }
            },
          }, '✕'))))
      : h('div', { class: 'card empty' }, h('b', {}, 'لسه مافيش أفلام'), 'دوس «فيلم جديد» وابدأ أول حكاية.'),
    h('div', { class: 'section-title' }, 'شخصياتي'),
    h('div', { class: 'shelf' },
      h('div', { class: 'card char add', onclick: () => openStudio('home') }, h('div', {}, h('span', {}, '＋'), h('div', {}, 'شخصية جديدة'))),
      S.chars.map((c) => h('div', { class: 'card char' },
        h('img', { src: charUrls.get(c.id), alt: '' }), h('b', {}, c.name),
        h('button', {
          class: 'icon-btn x', 'aria-label': 'امسح الشخصية',
          onclick: async () => {
            if (await confirmBox(`نمسح «${c.name}»؟ هتختفي من أي فيلم هي فيه.`, 'امسح', 'لأ')) {
              await store.del('characters', c.id);
              S.chars = S.chars.filter((x) => x.id !== c.id);
              assets.chars.delete(c.id);
              render();
            }
          },
        }, '✕')))));
}

async function createFilm() {
  const title = await promptBox('اسم الفيلم إيه؟', '', 'مثلاً: رحلة للفضاء');
  if (title === null) return;
  const p = newProject(title || 'فيلمي');
  await store.put('projects', p);
  S.projects.push(p);
  await openFilm(p.id);
}

// ---------- film editor ----------
async function openFilm(id) {
  const p = await store.get('projects', id);
  if (!p) return;
  S.project = p;
  S.scene = 0;
  S.tab = p.scenes[0].actors.length ? 'actors' : 'actors';
  S.view = 'film';
  await loadFilmMedia(p);
  render();
}

async function loadFilmMedia(p) {
  for (const s of p.scenes) {
    if (s.bgPhoto && !assets.photos.has(s.bgPhoto)) {
      const m = await store.get('media', s.bgPhoto);
      if (m) assets.photos.set(s.bgPhoto, await createImageBitmap(m.blob));
    }
    if (s.voice && !voices.has(s.voice)) {
      const m = await store.get('media', s.voice);
      if (m) {
        try {
          const buf = await decode(m.blob);
          voices.set(s.voice, buf);
          assets.env.set(s.id, envelope(buf));
        } catch (_) {}
      }
    } else if (s.voice && voices.has(s.voice)) {
      assets.env.set(s.id, envelope(voices.get(s.voice)));
    }
  }
}

let previewRaf = 0, previewStart = 0;
function startPreview(canvas) {
  const g = canvas.getContext('2d');
  previewStart = performance.now();
  const tick = () => {
    const p = S.project;
    if (!p || !canvas.isConnected || S.view !== 'film') return;
    const sc = p.scenes[S.scene];
    const t = ((performance.now() - previewStart) / 1000) % sceneDuration(sc);
    drawScene(g, sc, assets, t);
    previewRaf = requestAnimationFrame(tick);
  };
  cancelAnimationFrame(previewRaf);
  previewRaf = requestAnimationFrame(tick);
}

const film = {};

function viewFilm() {
  const p = S.project;
  const stage = makeCanvas(W, H);
  stage.className = 'stage';
  film.hint = h('div', { class: 'stage-hint' });
  film.strip = h('div', { class: 'scenes' });
  film.tabs = h('div', { class: 'tabs' });
  film.panel = h('div', { class: 'card panel' });
  film.title = h('h2', { onclick: renameFilm }, p.title || 'فيلمي');

  const v = h('div', { class: 'view' },
    h('div', { class: 'topbar' },
      h('button', { class: 'icon-btn', 'aria-label': 'رجوع', onclick: openHome }, '→'),
      film.title,
      h('button', { class: 'btn small', onclick: renameFilm }, 'غيّر الاسم')),
    h('div', { class: 'stage-wrap' }, stage, film.hint),
    film.strip, film.tabs, film.panel,
    h('div', { class: 'actions' },
      h('button', { class: 'btn blue', onclick: () => playFilm(false) }, '▶ شغّل الفيلم'),
      h('button', { class: 'btn primary', onclick: () => playFilm(true) }, 'احفظ فيديو')));
  refreshFilm(true);
  setTimeout(() => startPreview(stage), 0);
  return v;
}

function refreshFilm(all = true) {
  const p = S.project, sc = p.scenes[S.scene];
  film.hint.textContent = sc.actors.length ? '' : 'المشهد فاضي: ضيف شخصية من تحت';
  // scenes strip
  film.strip.replaceChildren(
    ...p.scenes.map((s, i) => h('button', { class: 'scene' + (i === S.scene ? ' on' : ''), onclick: () => { S.scene = i; previewStart = performance.now(); refreshFilm(); } },
      sceneThumb(s, 224), `مشهد ${AR(i + 1)}`)),
    h('button', { class: 'scene add', onclick: addScene }, h('div', {}, h('span', {}, '＋'), h('div', {}, 'مشهد جديد'))));
  if (!all) return;
  const tabs = [['actors', 'الشخصيات'], ['place', 'المكان'], ['words', 'الكلام'], ['voice', 'الصوت'], ['film', 'الفيلم']];
  film.tabs.replaceChildren(...tabs.map(([k, l]) => h('button', { class: 'tab' + (S.tab === k ? ' on' : ''), onclick: () => { S.tab = k; refreshFilm(); } }, l)));
  const panels = { actors: actorsPanel, place: placePanel, words: wordsPanel, voice: voicePanel, film: filmPanel };
  film.panel.replaceChildren(panels[S.tab](sc, p));
}

function changed(restart = false, panel = true) {
  save();
  if (restart) previewStart = performance.now();
  refreshFilm(panel);
}

function chips(list, current, onPick, swatch = false) {
  return h('div', { class: 'chips' }, list.map((it) =>
    h('button', { class: 'chip' + (it.key === current ? ' on' : ''), onclick: () => onPick(it.key) },
      swatch ? h('span', { class: 'sw', style: `background:${it.color}` }) : null, it.label)));
}

function actorsPanel(sc) {
  const box = h('div', {});
  if (!sc.actors.length) box.append(h('p', { class: 'hint', style: 'margin:0 0 6px' }, 'مين هيمثّل في المشهد ده؟'));
  sc.actors.forEach((a, i) => {
    const c = S.chars.find((x) => x.id === a.charId);
    box.append(h('div', { class: 'actor' },
      h('img', { src: charUrls.get(a.charId) || '', alt: '' }),
      h('div', {},
        h('div', { class: 'name' }, h('span', { class: 'grow' }, c ? c.name : 'شخصية ممسوحة'),
          h('button', { class: 'btn small', onclick: () => { a.flip = !a.flip; changed(); } }, 'اقلب'),
          h('button', { class: 'btn small', onclick: () => { sc.actors.splice(i, 1); if (sc.captionActor >= sc.actors.length) sc.captionActor = sc.actors.length - 1; changed(true); } }, 'شيل')),
        h('div', { class: 'mini' }, 'بيعمل إيه؟'), chips(MOTIONS, a.motion, (k) => { a.motion = k; changed(true); }),
        h('div', { class: 'mini' }, 'واقف فين؟'), chips(POSITIONS, a.pos, (k) => { a.pos = k; changed(true); }),
        h('div', { class: 'mini' }, 'حجمه'), chips(SIZES, a.size, (k) => { a.size = k; changed(); }))));
  });
  if (sc.actors.length < 3) box.append(h('button', { class: 'btn blue', style: 'margin-top:12px;width:100%', onclick: openLibrary }, '＋ ضيف شخصية'));
  else box.append(h('p', { class: 'hint' }, 'المشهد فيه ٣ شخصيات، ده الحد.'));
  return box;
}

function placePanel(sc) {
  return h('div', {},
    h('span', { class: 'label' }, 'المشهد بيحصل فين؟'),
    chips(BACKGROUNDS, sc.bg, (k) => {
      if (k === 'photo') { S.pick = 'bg'; $('#galIn').click(); return; }
      sc.bg = k; changed();
    }, true),
    h('p', { class: 'hint' }, '«صورتك» تخليك تستخدم أي صورة أو رسمة كخلفية.'));
}

function wordsPanel(sc) {
  const ta = h('textarea', { class: 'field', maxlength: 70, placeholder: 'اكتب الجملة اللي هتظهر في المشهد' });
  ta.value = sc.caption || '';
  ta.addEventListener('input', () => { sc.caption = ta.value; save(); refreshFilm(false); });
  const who = [...sc.actors.map((a, i) => ({ key: String(i), label: (S.chars.find((c) => c.id === a.charId) || {}).name || `شخصية ${AR(i + 1)}` })), { key: '-1', label: 'الراوي (فوق)' }];
  return h('div', {},
    h('span', { class: 'label' }, 'بيقول إيه؟'), ta,
    h('span', { class: 'label' }, 'مين اللي بيقول؟'),
    chips(who, String(sc.captionActor ?? 0), (k) => { sc.captionActor = Number(k); changed(); }));
}

let recCtl = null, recTimer = 0;
function voicePanel(sc) {
  const box = h('div', {});
  const btn = h('button', { class: 'rec-btn' + (recCtl ? ' on' : '') }, recCtl ? 'وقّف' : 'سجّل');
  const status = h('div', { class: 'hint' }, recCtl ? 'بنسجّل... اتكلم بصوت واضح' : 'دوس «سجّل» واحكي اللي بيحصل في المشهد');
  btn.onclick = async () => {
    if (!recCtl) {
      try {
        audio();
        recCtl = await startRecording();
        const t0 = Date.now();
        clearInterval(recTimer);
        recTimer = setInterval(() => { status.textContent = `بنسجّل... ${AR(Math.floor((Date.now() - t0) / 1000))} ثانية`; if (Date.now() - t0 > 30000) btn.click(); }, 300);
        btn.textContent = 'وقّف';
        btn.classList.add('on');
      } catch (_) {
        toast('محتاجين إذن الميكروفون عشان نسجّل');
      }
      return;
    }
    clearInterval(recTimer);
    const ctl = recCtl;
    recCtl = null;
    btn.disabled = true;
    try {
      const { blob } = await ctl.stop();
      const buf = await decode(blob);
      const id = uid();
      await store.put('media', { id, blob });
      if (sc.voice) store.del('media', sc.voice);
      sc.voice = id;
      sc.voiceDur = buf.duration;
      voices.set(id, buf);
      assets.env.set(sc.id, envelope(buf));
      const first = sc.actors[sc.captionActor >= 0 ? sc.captionActor : 0];
      if (first && first.motion === 'still') first.motion = 'talk';
      toast('الصوت اتسجّل');
    } catch (_) {
      toast('التسجيل ماظبطش، جرّب تاني');
    }
    changed(true);
  };
  box.append(h('div', { class: 'rec' }, btn, status));
  if (sc.voice && voices.has(sc.voice)) {
    box.append(h('div', { class: 'row', style: 'margin-top:8px' },
      h('button', { class: 'btn grow', onclick: async () => { const ac = audio(); await ac.resume(); playVoice(voices.get(sc.voice), ac.currentTime + 0.05); } }, '▶ اسمع'),
      h('button', { class: 'btn grow', onclick: () => { store.del('media', sc.voice); sc.voice = null; sc.voiceDur = 0; assets.env.delete(sc.id); changed(true); } }, 'امسح الصوت')),
    h('p', { class: 'hint' }, `طول الصوت ${AR(Math.round(sc.voiceDur))} ثانية. المشهد بيطوّل لوحده على قد الكلام، والشخصية اللي حركتها «يتكلم» بتتحرك مع الصوت.`));
  }
  box.append(h('span', { class: 'label', style: 'margin-top:18px' }, 'مدة المشهد'),
    chips([3, 5, 8, 12].map((n) => ({ key: n, label: `${AR(n)} ثواني` })), sc.duration, (k) => { sc.duration = k; changed(true); }));
  return box;
}

function filmPanel(sc, p) {
  const dir = h('input', { class: 'field', placeholder: 'اسمك (بيظهر في أول الفيلم)', maxlength: 30, value: p.director || '' });
  dir.addEventListener('input', () => { p.director = dir.value; save(); });
  const i = S.scene;
  const move = (d) => { const j = i + d; if (j < 0 || j >= p.scenes.length) return; [p.scenes[i], p.scenes[j]] = [p.scenes[j], p.scenes[i]]; S.scene = j; changed(true); };
  return h('div', {},
    h('span', { class: 'label' }, 'موسيقى الفيلم'),
    chips(MUSIC, p.music || 'none', (k) => { p.music = k; changed(); }),
    h('span', { class: 'label' }, 'إخراج'), dir,
    h('span', { class: 'label' }, `المشهد ${AR(i + 1)} من ${AR(p.scenes.length)}`),
    h('div', { class: 'chips' },
      h('button', { class: 'chip', onclick: () => move(-1), disabled: i === 0 }, 'قدّمه'),
      h('button', { class: 'chip', onclick: () => move(1), disabled: i === p.scenes.length - 1 }, 'أخّره'),
      h('button', { class: 'chip', onclick: () => { const c = JSON.parse(JSON.stringify(sc)); c.id = uid(); c.voice = null; c.voiceDur = 0; p.scenes.splice(i + 1, 0, c); S.scene = i + 1; changed(true); } }, 'كرّره'),
      h('button', {
        class: 'chip', disabled: p.scenes.length < 2,
        onclick: async () => {
          if (!(await confirmBox('نمسح المشهد ده؟', 'امسح', 'لأ'))) return;
          if (sc.voice) store.del('media', sc.voice);
          p.scenes.splice(i, 1);
          S.scene = Math.max(0, i - 1);
          changed(true);
        },
      }, 'امسحه')),
    h('p', { class: 'hint' }, `طول الفيلم كله تقريبًا ${AR(Math.round(timeline(p).total))} ثانية.`));
}

function addScene() {
  const p = S.project;
  p.scenes.push(newScene(p.scenes[p.scenes.length - 1]));
  S.scene = p.scenes.length - 1;
  S.tab = 'actors';
  changed(true);
  setTimeout(() => film.strip.scrollTo({ left: -film.strip.scrollWidth, behavior: 'smooth' }), 50);
}

async function renameFilm() {
  const t = await promptBox('اسم الفيلم', S.project.title);
  if (!t) return;
  S.project.title = t;
  film.title.textContent = t;
  save();
}

function addActor(charId) {
  const sc = S.project.scenes[S.scene];
  if (sc.actors.length >= 3) return;
  const used = sc.actors.map((a) => a.pos);
  if (sc.actors.length === 1 && used[0] === 'center') { sc.actors[0].pos = 'right'; used[0] = 'right'; }
  const pos = sc.actors.length === 0 ? 'center' : ['left', 'right', 'center'].find((x) => !used.includes(x)) || 'center';
  sc.actors.push({ charId, motion: sc.actors.length ? 'still' : 'jump', pos, size: 'm', flip: pos === 'left' && sc.actors.length > 0 });
  changed(true);
}

function openLibrary() {
  openOverlay(h('div', { class: 'overlay', onclick: (e) => e.target === e.currentTarget && closeOverlay() },
    h('div', { class: 'sheet' },
      h('h3', {}, 'اختار شخصية'),
      h('div', { class: 'grid' },
        h('div', { class: 'card char add', onclick: () => { closeOverlay(); openStudio('film'); } }, h('div', {}, h('span', {}, '＋'), h('div', {}, 'ارسم جديدة'))),
        S.chars.map((c) => h('div', { class: 'card char', onclick: () => { closeOverlay(); addActor(c.id); } },
          h('img', { src: charUrls.get(c.id), alt: '' }), h('b', {}, c.name)))))));
}

// ---------- character studio ----------
function openStudio(from) {
  S.studioReturn = from;
  S.studio = { src: null, white: null, auto: null, mask: null, removePaper: true, erase: false, brush: 0.045, undo: [], busy: false, name: '' };
  S.view = 'studio';
  render();
}

function closeStudio() {
  S.studio = null;
  if (S.studioReturn === 'film' && S.project) { S.view = 'film'; render(); } else openHome();
}

async function onFile(e) {
  const file = e.target.files && e.target.files[0];
  e.target.value = '';
  if (!file) return;
  if (S.pick === 'bg' && S.project) {
    try {
      const c = await loadPhoto(file, 1600);
      const blob = await new Promise((r) => c.toBlob(r, 'image/jpeg', 0.88));
      const id = uid();
      await store.put('media', { id, blob });
      assets.photos.set(id, await createImageBitmap(blob));
      const sc = S.project.scenes[S.scene];
      if (sc.bgPhoto) store.del('media', sc.bgPhoto);
      sc.bg = 'photo';
      sc.bgPhoto = id;
      changed();
    } catch (_) { toast('ماقدرناش نفتح الصورة'); }
    S.pick = null;
    return;
  }
  if (S.view !== 'studio') return;
  const st = S.studio;
  st.busy = true;
  render();
  await new Promise((r) => setTimeout(r, 60)); // let the spinner show
  try {
    st.src = await loadPhoto(file, 1000);
    st.white = whiten(st.src);
    st.auto = autoMask(st.white);
    st.mask = copyCanvas(st.auto);
  } catch (err) {
    st.src = null;
    toast('ماقدرناش نفتح الصورة. جرّب صورة تانية.');
  }
  st.busy = false;
  render();
}

function copyCanvas(c) {
  const n = makeCanvas(c.width, c.height);
  n.getContext('2d').drawImage(c, 0, 0);
  return n;
}

function viewStudio() {
  const st = S.studio;
  const top = h('div', { class: 'topbar' },
    h('button', { class: 'icon-btn', 'aria-label': 'رجوع', onclick: closeStudio }, '→'),
    h('h2', {}, 'شخصية جديدة'));
  if (!st.src) {
    return h('div', { class: 'view' }, top,
      h('div', { class: 'card tips' },
        h('b', {}, 'عشان الرسمة تطلع حلوة:'),
        h('ul', {}, h('li', {}, 'ارسم بقلم غامق أو لوّن بألوان قوية.'), h('li', {}, 'اقفل خط الشخصية من كل حتة.'), h('li', {}, 'صوّر في نور كويس، والورقة مفرودة.'))),
      h('div', { class: 'pick', style: 'position:relative' },
        h('button', { class: 'btn primary big', onclick: () => { S.pick = 'char'; $('#camIn').click(); } }, 'صوّر الرسمة'),
        h('button', { class: 'btn big', onclick: () => { S.pick = 'char'; $('#galIn').click(); } }, 'اختار من الصور'),
        st.busy ? h('div', { class: 'busy' }, h('div', { class: 'spinner' })) : null));
  }

  const view = makeCanvas(st.src.width, st.src.height);
  const layer = makeCanvas(st.src.width, st.src.height);
  const draw = () => {
    const base = st.removePaper ? st.white : st.src;
    const lg = layer.getContext('2d');
    lg.globalCompositeOperation = 'source-over';
    lg.clearRect(0, 0, layer.width, layer.height);
    lg.drawImage(base, 0, 0);
    lg.globalCompositeOperation = 'destination-in';
    lg.drawImage(st.mask, 0, 0);
    const vg = view.getContext('2d');
    vg.clearRect(0, 0, view.width, view.height);
    vg.globalAlpha = 0.22;
    vg.drawImage(base, 0, 0);
    vg.globalAlpha = 1;
    vg.drawImage(layer, 0, 0);
  };
  draw();

  let last = null;
  const toImage = (e) => {
    const r = view.getBoundingClientRect();
    return [((e.clientX - r.left) * view.width) / r.width, ((e.clientY - r.top) * view.height) / r.height];
  };
  const stroke = (a, b) => {
    const g = st.mask.getContext('2d');
    g.globalCompositeOperation = st.erase ? 'destination-out' : 'source-over';
    g.strokeStyle = '#fff';
    g.lineCap = g.lineJoin = 'round';
    g.lineWidth = st.brush * Math.max(view.width, view.height);
    g.beginPath();
    g.moveTo(a[0], a[1]);
    g.lineTo(b[0] + 0.01, b[1]);
    g.stroke();
    draw();
  };
  view.addEventListener('pointerdown', (e) => {
    view.setPointerCapture(e.pointerId);
    st.undo.push(copyCanvas(st.mask));
    if (st.undo.length > 8) st.undo.shift();
    undoBtn.disabled = false;
    last = toImage(e);
    stroke(last, last);
  });
  view.addEventListener('pointermove', (e) => { if (!last) return; const p = toImage(e); stroke(last, p); last = p; });
  const end = () => { last = null; };
  view.addEventListener('pointerup', end);
  view.addEventListener('pointercancel', end);

  const undoBtn = h('button', { class: 'btn small', disabled: !st.undo.length, onclick: () => { const m = st.undo.pop(); if (m) { st.mask = m; draw(); } undoBtn.disabled = !st.undo.length; } }, 'تراجع');
  const toolChips = () => h('div', { class: 'chips' },
    h('button', { class: 'chip' + (!st.erase ? ' on' : ''), onclick: () => { st.erase = false; render(); } }, 'فرشاة: زوّد'),
    h('button', { class: 'chip' + (st.erase ? ' on' : ''), onclick: () => { st.erase = true; render(); } }, 'فرشاة: امسح'));
  const size = h('input', { type: 'range', min: 0.01, max: 0.12, step: 0.005, value: st.brush, 'aria-label': 'حجم الفرشاة' });
  size.addEventListener('input', () => { st.brush = Number(size.value); });
  const name = h('input', { class: 'field', placeholder: 'اسم الشخصية', maxlength: 20, value: st.name });
  name.addEventListener('input', () => { st.name = name.value; });
  const paper = h('input', { type: 'checkbox' });
  paper.checked = st.removePaper;
  paper.addEventListener('change', () => {
    st.undo.push(copyCanvas(st.mask));
    st.removePaper = paper.checked;
    st.mask = paper.checked ? copyCanvas(st.auto) : fullMask(st.src.width, st.src.height);
    render();
  });

  return h('div', { class: 'view' }, top,
    h('div', { class: 'edit-area' }, view),
    h('p', { class: 'hint' }, 'الباهت هو اللي هيتشال. لو حاجة ناقصة أو زيادة، صلّحها بالفرشاة.'),
    h('div', { class: 'row', style: 'margin-top:10px;flex-wrap:wrap' }, toolChips(), undoBtn,
      h('button', { class: 'btn small', onclick: () => { st.undo.push(copyCanvas(st.mask)); st.mask = st.removePaper ? copyCanvas(st.auto) : fullMask(st.src.width, st.src.height); render(); } }, 'رجّع الأول')),
    h('span', { class: 'label' }, 'حجم الفرشاة'), size,
    h('label', { class: 'toggle' }, paper, 'شيل الورقة البيضا (اقفلها لو دي صورة لعبة أو حاجة حقيقية)'),
    h('span', { class: 'label' }, 'اسمها إيه؟'), name,
    h('div', { class: 'row', style: 'margin-top:16px' },
      h('button', { class: 'btn primary big', onclick: saveCharacter }, 'احفظ الشخصية')),
    h('button', { class: 'btn', style: 'margin-top:12px;width:100%', onclick: () => { st.src = null; render(); } }, 'صورة تانية'));
}

async function saveCharacter() {
  const st = S.studio;
  const base = st.removePaper ? st.white : st.src;
  const out = await composeCutout(base, st.mask);
  if (!out) { toast('مافيش حاجة باينة. لوّن الشخصية بفرشاة «زوّد».'); return; }
  const ch = { id: uid(), name: (st.name || '').trim() || 'بطل', blob: out.blob, width: out.width, height: out.height, createdAt: Date.now() };
  await store.put('characters', ch);
  await addCharToAssets(ch);
  S.chars.push(ch);
  const back = S.studioReturn;
  S.studio = null;
  if (back === 'film' && S.project) {
    S.view = 'film';
    render();
    addActor(ch.id);
  } else openHome();
  toast(`«${ch.name}» اتحفظت في شخصياتك`);
}

// ---------- play & export ----------
async function playFilm(record) {
  const p = S.project;
  if (!p.scenes.some((s) => s.actors.length)) { toast('ضيف شخصية في مشهد الأول'); return; }
  if (record && !canRecord(makeCanvas(2, 2))) { toast('الجهاز ده مش بيدعم حفظ الفيديو'); return; }
  cancelAnimationFrame(previewRaf);
  const canvas = makeCanvas(W, H);
  const bar = h('i', {});
  const msg = h('div', { class: 'msg' }, record ? 'بنسجّل الفيلم... خلّي الشاشة مفتوحة' : '');
  const buttons = h('div', { class: 'row' });
  const box = h('div', { class: 'player' }, canvas, h('div', { class: 'bar' }, bar), msg, buttons);
  let ctl = null;
  const stopBtn = h('button', { class: 'btn', onclick: () => { ctl && ctl.stop(); closeOverlay(); } }, record ? 'إلغاء' : 'إيقاف');
  buttons.append(stopBtn);
  box.addEventListener('closing', () => { ctl && ctl.stop(); if (S.view === 'film') { const st = $('.stage'); if (st) startPreview(st); } });
  openOverlay(box);

  ctl = await playMovie(canvas, p, assets, voices, {
    record,
    onProgress: (f) => { bar.style.width = `${(f * 100).toFixed(1)}%`; },
    onDone: async (res) => {
      if (!res) return;
      buttons.replaceChildren();
      if (!record) {
        msg.textContent = 'النهاية!';
        buttons.append(h('button', { class: 'btn primary', onclick: () => { closeOverlay(); playFilm(false); } }, 'شغّله تاني'), h('button', { class: 'btn', onclick: closeOverlay }, 'رجوع'));
        return;
      }
      msg.textContent = 'بنحفظ الفيديو في المعرض...';
      try {
        const r = await saveVideo(res.blob, res.ext);
        if (r.ok) {
          msg.textContent = 'الفيلم اتحفظ في معرض الصور';
          buttons.append(
            h('button', { class: 'btn primary', onclick: () => window.HekayatiNative.openVideo(r.uri) }, '▶ شغّله'),
            h('button', { class: 'btn', onclick: closeOverlay }, 'تمام'));
        } else if (r.browser) {
          const url = URL.createObjectURL(res.blob);
          canvas.replaceWith(h('video', { src: url, controls: true, playsinline: true }));
          msg.textContent = 'الفيلم جاهز';
          buttons.append(h('a', { class: 'btn primary', href: url, download: `hekayati.${res.ext}` }, 'نزّله'), h('button', { class: 'btn', onclick: closeOverlay }, 'تمام'));
        } else {
          msg.textContent = r.error || 'ماقدرناش نحفظ الفيديو';
          buttons.append(h('button', { class: 'btn', onclick: closeOverlay }, 'رجوع'));
        }
      } catch (err) {
        msg.textContent = 'ماقدرناش نحفظ الفيديو';
        buttons.append(h('button', { class: 'btn', onclick: closeOverlay }, 'رجوع'));
      }
    },
  });
}

boot();
