'use strict';
// نقل لمنطق تطبيق أندرويد (BoardState وBoardView وPrayerCalc) إلى المتصفح، والبيانات في data.js
const [FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA] = [0, 1, 2, 3, 4, 5];
const PRAYERS = [FAJR, DHUHR, ASR, MAGHRIB, ISHA];
const NAMES = ['الفجر', 'الشروق', 'الظهر', 'العصر', 'المغرب', 'العشاء'];
const DAYS = ['الأحد', 'الإثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'];
const MONTHS = ['جانفي', 'فيفري', 'مارس', 'أفريل', 'ماي', 'جوان', 'جويلية', 'أوت', 'سبتمبر', 'أكتوبر', 'نوفمبر', 'ديسمبر'];
const HIJRI = ['محرم', 'صفر', 'ربيع الأول', 'ربيع الآخر', 'جمادى الأولى', 'جمادى الآخرة', 'رجب', 'شعبان', 'رمضان', 'شوال', 'ذو القعدة', 'ذو الحجة'];
const SIGNATURE = 'بن شطة أسامة مهدي';
const GOLD_LIGHT = '#fae6ac';
const $ = id => document.getElementById(id);
const pad = n => String(n).padStart(2, '0');

// ---------- الإعدادات ----------
const DEFAULTS = { wilaya: 16, mosque: '', palette: 'EMERALD', pattern: 'KHATAM', iqama: [20, 0, 15, 15, 5, 10], adjust: [0, 0, 0, 0, 0, 0],
  hijri: -1, dua: 10, adhkar: 5, photos: true, sound: true, voice: 9, adhanOn: [true, true, true, true, true, true], configured: false };
const store = {
  get(k) { try { return JSON.parse(localStorage.getItem(k)); } catch { return null; } },
  set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch { /* التخزين ممتلئ أو ممنوع */ } },
};
const prefs = Object.assign({}, DEFAULTS, store.get('prefs'));
const save = () => store.set('prefs', prefs);
const wilaya = () => { const [id, name, lat, lon] = DATA.wilayas.find(w => w[0] === prefs.wilaya) || DATA.wilayas[15]; return { id, name, lat, lon }; };

// ---------- المواقيت ----------
const rad = Math.PI / 180, sinD = x => Math.sin(x * rad), cosD = x => Math.cos(x * rad), norm = (x, m) => ((x % m) + m) % m;
function sun(jd) {
  const d = jd - 2451545, g = norm(357.529 + .98560028 * d, 360), q = norm(280.459 + .98564736 * d, 360);
  const l = q + 1.915 * sinD(g) + .02 * sinD(2 * g), e = 23.439 - .00000036 * d;
  const ra = norm(Math.atan2(cosD(e) * sinD(l), cosD(l)) / rad / 15, 24);
  let eqt = q / 15 - ra;
  if (eqt > 12) eqt -= 24; if (eqt < -12) eqt += 24;
  return [Math.asin(sinD(e) * sinD(l)) / rad, eqt];
}
function calc(lat, lon, y, m, d) {
  const jd0 = Date.UTC(y, m - 1, d) / 864e5 + 2440587.5;
  const solve = (t, sign, altitude) => {
    for (let i = 0; i < 3; i++) {
      const [dec, eqt] = sun(jd0 + (t - 1) / 24), noon = 13 - lon / 15 - eqt;
      const c = (sinD(altitude(dec)) - sinD(lat) * sinD(dec)) / (cosD(lat) * cosD(dec));
      t = sign ? noon + sign * Math.acos(Math.min(1, Math.max(-1, c))) / rad / 15 : noon;
    }
    return Math.round(t * 60);
  };
  return [solve(6, -1, () => -18), solve(7, -1, () => -.833), solve(13, 0, () => 0),
    solve(16, 1, dec => Math.atan(1 / (1 + Math.tan(Math.abs(lat - dec) * rad))) / rad), solve(18, 1, () => -.833) + 3, solve(19, 1, () => -17)];
}
const monthKey = (w, y, m) => `cal_${w}_${y}_${m}`;
/** [t] تاريخ حقوله بتوقيت الجزائر في دوال UTC. */
const cache = {};
function day(t) {
  const w = wilaya(), y = t.getUTCFullYear(), m = t.getUTCMonth() + 1, d = t.getUTCDate(), k = monthKey(w.id, y, m);
  if (!(k in cache)) cache[k] = store.get(k);
  const saved = cache[k]?.[d - 1];
  return { times: (saved || calc(w.lat, w.lon, y, m, d)).map((v, i) => v + prefs.adjust[i]), online: !!saved };
}
const algeria = now => new Date(now + 36e5);
let nextSync = 0;
async function sync(now) {
  if (now < nextSync) return;
  nextSync = Infinity;
  let ok = true;
  const w = wilaya(), t = algeria(now);
  for (const add of [0, 1]) {
    const c = new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth() + add, 1)), y = c.getUTCFullYear(), m = c.getUTCMonth() + 1, k = monthKey(w.id, y, m);
    if (store.get(k)) continue;
    try {
      const r = await fetch(`https://api.aladhan.com/v1/calendar/${y}/${m}?latitude=${w.lat}&longitude=${w.lon}&method=19&timezonestring=Africa/Algiers`);
      const data = (await r.json()).data;
      if (data.length !== new Date(Date.UTC(y, m, 0)).getUTCDate()) throw Error('ناقص');
      const month = data.map((x, i) => {
        const v = ['Fajr', 'Sunrise', 'Dhuhr', 'Asr', 'Sunset', 'Isha'].map((n, j) => { const [h, q] = x.timings[n].slice(0, 5).split(':').map(Number); return h * 60 + q + (j === MAGHRIB ? 3 : 0); });
        const local = calc(w.lat, w.lon, y, m, i + 1);
        if (!v.every((a, j) => Math.abs(a - local[j]) <= 10)) throw Error('مواقيت بعيدة');
        return v;
      });
      store.set(k, month); cache[k] = month;
    } catch { ok = false; }
  }
  if (prefs.sound) ok = await ensureAdhan() && ok;
  if (nextSync === Infinity) nextSync = Date.now() + (ok ? 6 * 36e5 : 3e5);
}

// ---------- حالة اللوحة ----------
const hm = m => `${pad(Math.floor(m / 60) % 24)}:${pad(m % 60)}`;
const hms = s => `${pad(Math.floor(s / 3600))}:${pad(Math.floor(s / 60) % 60)}:${pad(s % 60)}`;
const hijriFormat = new Intl.DateTimeFormat('en-u-ca-islamic-umalqura-nu-latn', { timeZone: 'UTC', day: 'numeric', month: 'numeric', year: 'numeric' });
function hijriDate(t) {
  const p = Object.fromEntries(hijriFormat.formatToParts(new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth(), t.getUTCDate() + prefs.hijri, 12))).map(x => [x.type, x.value]));
  return `${p.day} ${HIJRI[p.month - 1]} ${parseInt(p.year)}`;
}
function stateAt(now, playing) {
  const t = algeria(now), sec = t.getUTCHours() * 3600 + t.getUTCMinutes() * 60 + t.getUTCSeconds(), dow = t.getUTCDay(), friday = dow === 5;
  const plus = n => new Date(t.getTime() + n * 864e5);
  const today = day(t), T = today.times;
  let phase = 'WAITING', active = PRAYERS.find(p => T[p] * 60 > sec) ?? FAJR;
  let title = friday && active === DHUHR ? 'الجمعة بعد' : `أذان ${NAMES[active]} بعد`;
  const nextAt = T[active] * 60 > sec ? T[active] * 60 : 86400 + day(plus(1)).times[FAJR] * 60;
  let value = hms(nextAt - sec), iqamaLeft = 0, dua = null, adhanFor = '';
  const last = PRAYERS.findLast ? PRAYERS.findLast(p => T[p] * 60 <= sec) : [...PRAYERS].reverse().find(p => T[p] * 60 <= sec);
  const jumua = friday && last === DHUHR;
  if (last !== undefined) {
    const since = sec - T[last] * 60, wait = prefs.iqama[last] * 60, prayed = Math.max(wait, 60) + (prefs.adhkar > 0 ? prefs.adhkar * 60 : 120);
    const name = jumua ? 'الجمعة' : NAMES[last];
    if (since < 360) adhanFor = name;
    if (since < 60) { phase = 'ADHAN'; title = 'حان الآن وقت أذان'; value = name; }
    else if (jumua) { /* خطبة الجمعة: لا عدّ للإقامة */ }
    else if (since < wait) { phase = 'IQAMA'; title = `إقامة صلاة ${NAMES[last]} بعد`; iqamaLeft = (wait - since) / wait; value = `${pad(Math.floor((wait - since) / 60))}:${pad((wait - since) % 60)}`; }
    else if (since < prayed) { phase = 'PRAYING'; title = 'أقيمت الصلاة'; value = NAMES[last]; }
    else if (prefs.adhkar > 0 && since < prayed + DATA.afterPrayer.length * 60) { phase = 'ADHKAR'; dua = DATA.afterPrayer[Math.floor((since - prayed) / 60)]; }
    if (phase !== 'WAITING' && phase !== 'ADHKAR') active = last;
  }
  const every = prefs.dua * 60;
  if (every > 0 && phase === 'WAITING' && sec % every < 60 && nextAt - sec > 120)
    dua = DATA.duas[(Math.floor(now / 864e5) * 7 + Math.floor(sec / every)) % DATA.duas.length];
  return { title: prefs.mosque || `مواقيت الصلاة - ولاية ${wilaya().name}`, weekday: DAYS[dow], hijri: hijriDate(t),
    gregorian: `${t.getUTCDate()} ${MONTHS[t.getUTCMonth()]} ${t.getUTCFullYear()}`, clock: hms(sec), times: T,
    jumuaTime: day(plus((5 - dow + 7) % 7)).times[DHUHR], phase, active, isJumua: friday && active === DHUHR, panelTitle: title, panelValue: value,
    status: phase === 'IQAMA' || phase === 'PRAYING' ? 'الرجاء إغلاق الهاتف' : `ولاية ${wilaya().name}  •  ${today.online ? 'مواقيت محدّثة من الإنترنت' : 'حساب محلي دون إنترنت'}`,
    iqamaLeft, dua, scene: prefs.photos && (playing || phase === 'ADHAN'), adhanFor, lastPrayer: last,
    adhanAt: last === undefined ? 0 : Math.floor(now / 1000) - (sec - T[last] * 60), since: last === undefined ? Infinity : sec - T[last] * 60 };
}

// ---------- الرسم ----------
const canvas = $('board'), ctx = canvas.getContext('2d');
let th, pattern, bg = null, sky = null, frame = null;
function applyTheme() {
  const [, , c, light] = DATA.palettes.find(p => p[0] === prefs.palette) || DATA.palettes[0];
  const [center, middle, edge, accent, title, activeTop, activeBottom, ink] = c;
  const dark = (t, a) => alpha(mix(edge, middle, t), a);
  th = { center, middle, edge, accent, title, activeTop, activeBottom, ink, light,
    text: light ? '#221e16' : '#ffffff', soft: light ? '#46361c' : '#fff8e2', status: light ? mix(title, '#5c4a2c', .6) : mix(middle, '#ffffff', .76),
    glass: light ? 'rgba(255,252,243,.8)' : dark(.22, 190), panel: light ? 'rgba(255,252,243,.93)' : dark(.18, 228),
    mihrabTop: light ? 'rgba(255,253,246,.94)' : dark(.55, 235), mihrabBottom: light ? 'rgba(250,240,215,.92)' : alpha(edge, 225) };
  pattern = DATA.patterns.some(p => p[0] === prefs.pattern) ? prefs.pattern : 'KHATAM';
  frame = pattern === 'ALGERIAN' ? tileFrame(ctx) : null;
  bg = sky = null;
}
const FACE = { cairo: 'Cairo', kufi: 'Kufi', naskh: 'Naskh' };
function label(value, x, y, size, color, maxW, face = 'cairo') {
  const t = face === 'kufi' ? value.replaceAll(' ', '\u00A0 ') : value;
  ctx.font = `${size}px ${FACE[face]}`;
  const w = ctx.measureText(t).width;
  if (w > maxW) { size *= maxW / w; ctx.font = `${size}px ${FACE[face]}`; }
  ctx.fillStyle = color; ctx.textAlign = 'center'; ctx.direction = 'rtl';
  ctx.fillText(t, x, y + size * (face === 'kufi' ? .27 : .34));
  return Math.min(w, maxW);
}
const stroke = (p, w, color = th.accent) => { ctx.lineWidth = w; ctx.strokeStyle = color; p ? ctx.stroke(p) : ctx.stroke(); };
const fill = (p, color) => { ctx.fillStyle = color; ctx.fill(p); };
const line = (x1, y1, x2, y2, w) => { ctx.beginPath(); ctx.moveTo(x1, y1); ctx.lineTo(x2, y2); stroke(null, w); };
function khatam(x, y, r, color = th.accent) { const p = new Path2D(); star(p, x, y, r); circle(p, x, y, r * .36); ctx.fillStyle = color; ctx.fill(p, 'evenodd'); }
function divider(x, y, half) { line(x - half, y, x - 26, y, 2); line(x + 26, y, x + half, y, 2); khatam(x, y, 13); }
function box(l, t, r, b, q) {
  const p = new Path2D();
  p.moveTo(l + q, t); p.arcTo(r, t, r, b, q); p.arcTo(r, b, l, b, q); p.arcTo(l, b, l, t, q); p.arcTo(l, t, r, t, q); p.closePath();
  return p;
}
function tiled(p) { if (frame) { stroke(p, 46); stroke(p, 40, frame); } }
function glass(l, t, r, b) { const p = box(l, t, r, b, 36); fill(p, th.glass); stroke(p, 3); }
function gradient(x0, y0, x1, y1, stops) { const g = ctx.createLinearGradient(x0, y0, x1, y1); stops.forEach(([o, c]) => g.addColorStop(o, c)); return g; }
function veil(t, b, side, w) {
  const c = th.light ? th.middle : th.edge;
  ctx.fillStyle = gradient(0, t, 0, b, [[0, alpha(c, 0)], [.22, alpha(c, 228)], [.78, alpha(c, 228)], [1, alpha(c, 0)]]);
  ctx.fillRect(-side, t, w + 2 * side, b - t);
}
function mihrab(l, t, r, b, rise) {
  const p = arch(l, t, r, b, rise, 36);
  tiled(p); fill(p, gradient(0, t, 0, b, [[0, th.mihrabTop], [1, th.mihrabBottom]])); stroke(p, 5);
  stroke(arch(l + 16, t + 20, r - 16, b - 16, rise - 6, 26), 1.8); khatam((l + r) / 2, t + 62, 19);
}
function header(title, x, y, size, maxW) {
  const half = label(title, x, y, size, th.title, maxW, 'kufi') / 2 + 60;
  for (const s of [-1, 1]) {
    khatam(x + s * half, y, 20);
    if (half + 140 > x) continue;
    line(x + s * (half + 34), y, x + s * (half + 104), y, 3); khatam(x + s * (half + 122), y, 9);
  }
}
function gear(x, y, r, color = th.accent) {
  ctx.lineCap = 'round';
  for (let i = 0; i < 8; i++) { const a = i * PI / 4; ctx.beginPath(); ctx.moveTo(x + Math.cos(a) * r * .6, y + Math.sin(a) * r * .6); ctx.lineTo(x + Math.cos(a) * r, y + Math.sin(a) * r); stroke(null, r * .42, color); }
  ctx.beginPath(); ctx.arc(x, y, r * .58, 0, 2 * PI); stroke(null, r * .42, color);
}
const prayerName = (s, p) => p === DHUHR && s.isJumua ? 'الجمعة' : NAMES[p];
const iqamaText = (s, p) => p === DHUHR && s.isJumua ? 'خطبة وصلاة الجمعة' : `الإقامة بعد ${prefs.iqama[p]} د`;

/** أكبر خط يتسع له المكان، مع تقسيم النص إلى أسطر. */
function paragraph(text, cx, top, bottom, w) {
  const words = text.split(' ');
  let size = 104, lines;
  for (;; size -= 4) {
    ctx.font = `${size}px Naskh`; ctx.direction = 'rtl'; lines = ['']; let wide = false;
    for (const word of words) {
      const next = lines.at(-1) ? `${lines.at(-1)} ${word}` : word;
      if (ctx.measureText(next).width <= w) lines[lines.length - 1] = next;
      else { if (ctx.measureText(word).width > w) wide = true; lines.push(word); }
    }
    if (size <= 30 || (!wide && lines.length * size * 1.62 <= bottom - top)) break;
  }
  const step = size * 1.62; let y = (top + bottom) / 2 - step * (lines.length - 1) / 2;
  ctx.fillStyle = th.soft; ctx.textAlign = 'center';
  for (const l of lines) { ctx.fillText(l, cx, y + size * .3); y += step; }
}
function focusPanel(s, l, t, r, b) {
  const cx = (l + r) / 2, wide = r - l > 1200, p = box(l, t, r, b, 40);
  tiled(p); fill(p, th.panel); stroke(p, 4); stroke(box(l + 14, t + 14, r - 14, b - 14, 30), 1.5);
  for (const x of [l + 62, r - 62]) for (const y of [t + 62, b - 62]) khatam(x, y, 24);
  if (s.phase === 'IQAMA') {
    const q = wide ? 205 : 215, cy = wide ? (t + b) / 2 : t + 400;
    ctx.lineCap = 'round';
    ctx.beginPath(); ctx.arc(cx, cy, q, 0, 2 * PI); stroke(null, 20, alpha(th.accent, 60));
    ctx.beginPath(); ctx.arc(cx, cy, q, -PI / 2, -PI / 2 + 2 * PI * s.iqamaLeft); stroke(null, 20, s.iqamaLeft * prefs.iqama[s.active] <= 1 ? '#ff6848' : th.accent);
    label(s.panelValue, cx, cy, 128, th.text, 340);
    if (wide) {
      const right = (cx + q + r) / 2, left = (l + cx - q) / 2;
      label('الإقامة بعد', right, cy - 60, 84, th.title, 540, 'kufi'); label(`صلاة ${NAMES[s.active]}`, right, cy + 60, 72, th.text, 540, 'kufi');
      label('الساعة الآن', left, cy - 60, 52, th.title, 540, 'kufi'); label(s.clock, left, cy + 50, 104, th.text, 540);
    } else { label(s.panelTitle, cx, t + 95, 60, th.title, 780, 'kufi'); label(s.clock, l + 140, b - 130, 44, th.soft, 200); }
    return;
  }
  const side = wide && s.dua;
  label(s.clock, side ? l + 245 : cx, b - 62, 56, th.soft, 500);
  if (s.dua) {
    label(s.phase === 'ADHKAR' ? 'أذكار بعد الصلاة' : 'دعاء', cx, t + 66, 54, th.title, 600, 'kufi'); divider(cx, t + 118, 170);
    paragraph(s.dua[0], cx, t + 130, side ? b - 95 : b - 165, r - l - (side ? 130 : 190));
    label(s.dua[1], cx, side ? b - 60 : b - 135, 36, th.accent, 700);
  } else { label(s.panelTitle, cx, t + 110, 66, th.title, 800, 'kufi'); label(s.panelValue, cx, (t + b) / 2 + 10, 170, th.text, 900, 'kufi'); }
}
const focused = s => s.phase !== 'WAITING' || s.dua;
function landscape(s) {
  gear(72, 72, 26); header(s.title, 960, 74, 66, 1300);
  if (focused(s)) focusPanel(s, 60, 150, 1860, 640);
  else {
    mihrab(560, 136, 1360, 640, 200);
    label(s.weekday, 960, 262, 58, th.title, 420, 'kufi'); label(s.clock, 960, 400, 158, th.text, 700); divider(960, 505, 300);
    label(s.hijri, 1155, 572, 48, th.soft, 360); label(s.gregorian, 765, 572, 48, th.soft, 360);
    glass(60, 236, 520, 580); label(s.panelTitle, 290, 318, 50, th.title, 400, 'kufi'); divider(290, 384, 150); label(s.panelValue, 290, 480, 100, th.text, 420);
    glass(1400, 236, 1860, 580);
    label('الشروق', 1745, 330, 52, th.title, 190, 'kufi'); label(hm(s.times[SUNRISE]), 1530, 330, 74, th.text, 220); divider(1630, 408, 150);
    label('الجمعة', 1745, 486, 52, th.title, 190, 'kufi'); label(hm(s.jumuaTime), 1530, 486, 74, th.text, 220);
  }
  PRAYERS.forEach((p, i) => {
    const r = 1860 - i * 364, l = r - 344, t = 664, cx = (l + r) / 2, on = p === s.active, path = arch(l, t, r, 1000, 96, 26);
    fill(path, on ? gradient(0, t, 0, 1000, [[0, th.activeTop], [1, th.activeBottom]]) : th.glass); stroke(path, 3, on ? th.soft : th.accent);
    khatam(cx, t + 48, 13, on ? th.ink : th.accent);
    label(prayerName(s, p), cx, t + 108, 60, on ? th.ink : th.title, 290, 'kufi'); label(hm(s.times[p]), cx, t + 203, 112, on ? th.ink : th.text, 310);
    label(iqamaText(s, p), cx, t + 296, 34, on ? th.ink : th.status, 300);
  });
  label(s.status, 960, 1042, 32, th.status, 1000); label(SIGNATURE, 230, 1042, 34, th.accent, 340, 'kufi');
}
function portrait(s) {
  gear(72, 72, 28); header(s.title, 540, 150, 56, 760);
  if (focused(s)) focusPanel(s, 40, 225, 1040, 905);
  else {
    mihrab(100, 220, 980, 700, 200);
    label(s.weekday, 540, 340, 56, th.title, 420, 'kufi'); label(s.clock, 540, 470, 164, th.text, 760); divider(540, 570, 320);
    label(s.hijri, 755, 634, 46, th.soft, 390); label(s.gregorian, 325, 634, 46, th.soft, 390);
    glass(40, 724, 1040, 905); label(s.panelTitle, 790, 814, 50, th.title, 420, 'kufi'); label(s.panelValue, 310, 814, 104, th.text, 480);
  }
  PRAYERS.forEach((p, i) => {
    const t = 930 + i * 152, on = p === s.active, path = box(40, t, 1040, t + 138, 34);
    fill(path, on ? gradient(1040, 0, 40, 0, [[0, th.activeTop], [1, th.activeBottom]]) : th.glass); stroke(path, 3, on ? th.soft : th.accent);
    khatam(975, t + 69, 20, on ? th.ink : th.accent);
    label(prayerName(s, p), 815, t + 69, 62, on ? th.ink : th.title, 230, 'kufi'); label(hm(s.times[p]), 500, t + 69, 100, on ? th.ink : th.text, 340);
    label(iqamaText(s, p), 180, t + 69, 33, on ? th.ink : th.status, 240);
  });
  label('الشروق', 935, 1735, 46, th.title, 200, 'kufi'); label(hm(s.times[SUNRISE]), 735, 1735, 58, th.text, 200);
  label('الجمعة', 395, 1735, 46, th.title, 200, 'kufi'); label(hm(s.jumuaTime), 195, 1735, 58, th.text, 200);
  label(s.status, 540, 1810, 32, th.status, 1000); label(SIGNATURE, 540, 1872, 36, th.accent, 500, 'kufi');
}

// صور الأذان: تقريب بطيء وتلاشٍ
const show = { current: null, previous: null, index: -1, loading: false };
function loadPhoto() {
  if (show.loading || !DATA.photos.length) return;
  show.loading = true;
  show.index = show.index < 0 ? Math.floor(Math.random() * DATA.photos.length) : (show.index + 1) % DATA.photos.length;
  const info = DATA.photos[show.index], img = new Image();
  img.src = `${info[0]}.webp`;
  img.decode().then(() => { show.previous = show.current; show.current = { info, img, since: performance.now() }; }, () => {}).finally(() => { show.loading = false; });
}
function photoBackground(w, h) {
  const now = performance.now(), c = show.current;
  // قباب ومآذن مرسومة، تظهر ما لم توجد صورة
  if (!c) ctx.drawImage(sky ||= background(w, h, th, 'SKYLINE'), 0, 0, w, h);
  if (!c || now - c.since >= 14e3) loadPhoto();
  const fade = c ? Math.min(1, (now - c.since) / 1500) : 0;
  const draw = (p, a) => {
    const k = Math.max(w / p.img.width, h / p.img.height) * (1 + .08 * (now - p.since) / 14e3), iw = p.img.width * k, ih = p.img.height * k;
    ctx.globalAlpha = a; ctx.drawImage(p.img, Math.min(0, Math.max(w - iw, w / 2 - p.info[3] * iw)), (h - ih) / 2, iw, ih); ctx.globalAlpha = 1;
  };
  if (fade >= 1) show.previous = null;
  if (show.previous) draw(show.previous, 1);
  if (!c) return;
  draw(c, fade);
  ctx.fillStyle = gradient(0, 0, 0, h, [[0, 'rgba(0,0,0,.67)'], [.2, 'rgba(0,0,0,.08)'], [.5, 'rgba(0,0,0,.08)'], [.8, 'rgba(0,0,0,.84)'], [1, 'rgba(0,0,0,.84)']]);
  ctx.fillRect(0, 0, w, h);
}
function adhanScene(s, w) {
  const wide = w > 1200, photo = show.current?.info, title = photo ? GOLD_LIGHT : th.title, plain = photo ? '#fff' : th.text, cx = w / 2, y = wide ? 750 : 1400;
  label(s.title, cx, wide ? 74 : 235, wide ? 60 : 54, title, wide ? 1300 : 860, 'kufi');
  label(s.adhanFor ? `حان الآن وقت أذان ${s.adhanFor}` : 'الأذان', cx, y, wide ? 104 : 80, title, w - 120, 'kufi');
  divider(cx, y + 92, wide ? 330 : 280); label(s.clock, cx, y + 180, wide ? 108 : 100, plain, 700);
  if (s.phase === 'IQAMA') label(`الإقامة بعد ${s.panelValue}`, wide ? 1560 : cx, wide ? y + 180 : y + 275, 54, title, 560, 'kufi');
  label(SIGNATURE, wide ? 230 : cx, wide ? 1042 : 1872, 34, title, 340, 'kufi');
  if (!photo) return;
  label(photo[1], wide ? 1650 : cx, wide ? 1022 : 1230, 34, title, wide ? 440 : 800, 'kufi'); label(photo[2], wide ? 1650 : cx, wide ? 1056 : 1272, 20, plain, wide ? 440 : 800);
}
function draw(s) {
  const w = canvas.width, h = canvas.height;
  if (!w || !h) return;
  const tall = h > w, dw = tall ? 1080 : 1920, dh = tall ? 1920 : 1080, k = Math.min(w / dw, h / dh), dx = (w - dw * k) / 2, dy = (h - dh * k) / 2;
  bg ||= background(w, h, th, pattern);
  ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.drawImage(bg, 0, 0, w, h);
  if (s.scene) photoBackground(w, h); else show.current = show.previous = null;
  ctx.setTransform(k, 0, 0, k, dx, dy); ctx.lineJoin = 'round';
  if (s.scene) adhanScene(s, dw);
  else {
    if (frame) { const side = dx / k + 1; tall ? (veil(45, 215, side, dw), veil(1690, 1920, side, dw)) : (veil(0, 148, side, dw), veil(1000, 1084, side, dw)); }
    tall ? portrait(s) : landscape(s);
  }
  const r = canvas.clientWidth / w, b = $('open').style;
  b.left = `${dx * r}px`; b.top = `${dy * r}px`; b.width = b.height = `${Math.max(48, 150 * k * r)}px`;
}

// ---------- الأذان ----------
const SILENCE = 'data:audio/wav;base64,UklGRiQAAABXQVZFZm10IBAAAAABAAEAQB8AAIA+AAACABAAZGF0YQAAAAA=';
const audio = new Audio(); audio.preload = 'auto';
let unlocked = false, playing = false, lastAdhan = store.get('lastAdhan') || 0, beeper = null;
const voice = () => DATA.voices[prefs.voice] || DATA.voices[9];
const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
/** ينزّل تسجيلًا ويتحقق من بصمته ثم يحفظه. */
async function adhanFile([url, sha]) {
  const c = await caches.open('adhan'), key = `/adhan/${sha}`;
  const saved = await c.match(key);
  if (saved) return saved.blob();
  const bytes = await (await fetch(encodeURI(url))).arrayBuffer();
  if (hex(await crypto.subtle.digest('SHA-256', bytes)) !== sha) throw Error('ملف مختلف');
  await c.put(key, new Response(bytes, { headers: { 'content-type': 'audio/mpeg' } }));
  return new Blob([bytes], { type: 'audio/mpeg' });
}
async function ensureAdhan() {
  const files = [voice()[1], voice()[2]];
  try {
    for (const f of files) await adhanFile(f);
    const c = await caches.open('adhan'), keep = files.map(f => f[1]);
    for (const r of await c.keys()) if (!keep.some(k => r.url.endsWith(k))) await c.delete(r);
    return true;
  } catch { return false; }
}
function stopAdhan() { playing = false; audio.pause(); tick(); }
async function playAdhan(prayer) {
  playing = true;
  try {
    const blob = await adhanFile(voice()[prayer === FAJR ? 2 : 1]);
    if (!playing) return;
    if (audio.src.startsWith('blob:')) URL.revokeObjectURL(audio.src);
    audio.src = URL.createObjectURL(blob);
    await audio.play();
  } catch (e) { playing = false; if (e.name === 'NotAllowedError') unlocked = false; else beep(); }
  tick();
}
audio.addEventListener('ended', () => { if (playing) stopAdhan(); });
function beep() {
  if (!beeper) return;
  const o = beeper.createOscillator(), g = beeper.createGain(), t = beeper.currentTime;
  o.frequency.value = 880; o.connect(g).connect(beeper.destination); g.gain.value = 0;
  for (let i = 0; i < 4; i++) { g.gain.setValueAtTime(.5, t + i * .6); g.gain.setValueAtTime(0, t + i * .6 + .35); }
  o.start(t); o.stop(t + 2.4);
}
/** لا يسمح المتصفح بالصوت إلا بعد لمسة من المستخدم في كل مرة يُفتح فيها التطبيق. */
function unlock() {
  keepAwake();
  if (unlocked || playing) return;
  unlocked = true;
  const C = window.AudioContext || window.webkitAudioContext;
  beeper ||= C ? new C() : null; beeper?.resume();
  audio.src = SILENCE; audio.play().catch(e => { if (e.name === 'NotAllowedError') unlocked = false; });
}
addEventListener('pointerup', unlock); addEventListener('keyup', unlock);

let lock = null;
async function keepAwake() {
  if (document.visibilityState !== 'visible' || (lock && !lock.released)) return;
  try { lock = await navigator.wakeLock?.request('screen'); } catch { /* وضع توفير الطاقة */ }
}

// ---------- الحلقة ----------
let lastPhase = null, timer = 0;
function tick() {
  clearTimeout(timer);
  const now = Date.now(); let s = stateAt(now, playing);
  // مهلة قصيرة إن استيقظ التطبيق بعد دخول الوقت بقليل
  if (prefs.configured && prefs.sound && unlocked && s.since < 60 && prefs.adhanOn[s.lastPrayer] && lastAdhan !== s.adhanAt && !$('settings').open) {
    lastAdhan = s.adhanAt; store.set('lastAdhan', lastAdhan); playAdhan(s.lastPrayer); s = stateAt(now, playing);
  }
  if (lastPhase === 'IQAMA' && s.phase === 'PRAYING' && prefs.sound && prefs.adhanOn[s.active] && !playing) beep();
  lastPhase = s.phase;
  // الأزرار أسفل الشاشة فوق سطر الحالة
  const button = playing || (!unlocked && prefs.sound && prefs.configured);
  if (button) s.status = '';
  draw(s);
  $('stop').hidden = !playing; $('unlock').hidden = playing || !button;
  canvas.setAttribute('aria-label', `${s.title}، ${s.clock}، ${s.dua ? s.dua[0] : `${s.panelTitle} ${s.panelValue}`}`);
  sync(now);
  timer = setTimeout(tick, s.scene && DATA.photos.length ? 40 : 1000 - Date.now() % 1000);
}
function resize() {
  const r = Math.min(devicePixelRatio || 1, 2);
  canvas.width = Math.round(innerWidth * r); canvas.height = Math.round(innerHeight * r); bg = sky = null; tick();
}

// ---------- شاشة الإعدادات ----------
let mosques = null;
const el = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids); return e; };
async function openSettings() {
  const f = $('form'), add = (...x) => f.append(...x); f.replaceChildren();
  const section = t => add(el('h2', { textContent: t }));
  const row = (t, input) => add(el('label', {}, el('span', { textContent: t }), input));
  const number = (t, min, max, get, set) => { const i = el('input', { type: 'number', min, max, value: get(), inputMode: 'numeric' }); i.onchange = () => { const v = Math.min(max, Math.max(min, parseInt(i.value) || 0)); i.value = v; set(v); save(); }; row(t, i); };
  const check = (t, get, set) => { const i = el('input', { type: 'checkbox', checked: get() }); i.onchange = () => { set(i.checked); save(); }; row(t, i); };
  const select = (t, items, value, set) => { const i = el('select', { className: 'wide', ariaLabel: t }); for (const [v, n] of items) i.append(el('option', { value: v, textContent: n, selected: String(v) === String(value) })); i.onchange = () => { set(i.value); save(); }; add(i); return i; };
  add(el('h1', { textContent: 'الإعدادات' }));
  section('الولاية');
  select('الولاية', DATA.wilayas.map(w => [w[0], w[0] <= 58 ? `${pad(w[0])} - ${w[1]}` : w[1]]), prefs.wilaya, v => { prefs.wilaya = +v; listMosques(); });
  section('اسم المسجد');
  const name = el('input', { type: 'text', value: prefs.mosque, maxLength: 80, placeholder: 'اكتب اسم مسجدك أو اختره من القائمة', ariaLabel: 'اسم المسجد' });
  const list = el('datalist', { id: 'mosques' }); name.setAttribute('list', 'mosques'); name.oninput = () => { prefs.mosque = name.value.trim(); save(); }; add(name, list);
  async function listMosques() {
    try { mosques ||= (await (await fetch('mosques.txt')).text()).split('\n').filter(l => /^\d/.test(l)).map(l => l.split('|')); } catch { return; }
    list.replaceChildren(...mosques.filter(m => +m[0] === prefs.wilaya).map(m => el('option', { value: m[2] ? `${m[1]} - ${m[2]}` : m[1] })));
  }
  listMosques();
  section('الألوان'); select('الألوان', DATA.palettes, prefs.palette, v => { prefs.palette = v; applyTheme(); });
  section('الزخرفة والخلفية'); select('الزخرفة', DATA.patterns, prefs.pattern, v => { prefs.pattern = v; applyTheme(); });
  check('مشهد القباب والمآذن أثناء الأذان', () => prefs.photos, v => { prefs.photos = v; });
  section('الأذان');
  add(el('p', { textContent: 'يُسمع الأذان ما دام التطبيق مفتوحًا والشاشة مضاءة فقط. المس اللوحة مرة بعد كل فتح لتفعيل الصوت، وتأكد أن وضع الصامت غير مفعّل.' }));
  check('صوت الأذان', () => prefs.sound, v => { prefs.sound = v; });
  const note = el('p'), showNote = () => { note.textContent = `أذان الفجر: ${voice()[3]}`; };
  select('المؤذن', DATA.voices.map((v, i) => [i, v[0]]), prefs.voice, v => { stopAdhan(); prefs.voice = +v; showNote(); }); showNote(); add(note);
  PRAYERS.forEach(p => check(`أذان ${NAMES[p]}`, () => prefs.adhanOn[p], v => { prefs.adhanOn[p] = v; }));
  const test = el('button', { type: 'button', textContent: 'تجربة الأذان' });
  test.onclick = () => { unlocked = true; d.close(); playAdhan(DHUHR); }; add(test);
  section('مدة انتظار الإقامة (بالدقائق)'); PRAYERS.forEach(p => number(NAMES[p], 0, 60, () => prefs.iqama[p], v => { prefs.iqama[p] = v; }));
  section('تعديل المواقيت لمطابقة رزنامة مسجدك (بالدقائق)'); NAMES.forEach((n, p) => number(n, -30, 30, () => prefs.adjust[p], v => { prefs.adjust[p] = v; }));
  section('خيارات أخرى');
  number('تعديل التاريخ الهجري (بالأيام)', -3, 3, () => prefs.hijri, v => { prefs.hijri = v; });
  number('دعاء كل (دقيقة)، و0 للإيقاف', 0, 60, () => prefs.dua, v => { prefs.dua = v; });
  number('أذكار الصلاة بعد الإقامة بـ (دقيقة)، و0 للإيقاف', 0, 30, () => prefs.adhkar, v => { prefs.adhkar = v; });
  section('المصادر');
  add(el('p', { textContent: `الإصدار ${DATA.version}. المواقيت من AlAdhan بطريقة الجزائر، وقائمة المساجد من © مساهمي OpenStreetMap وOverture Maps.` }));
  add(el('p', {}, 'الشيفرة ورخص الخطوط: ', el('a', { href: 'https://github.com/benchettaoussama-cmyk/mawaqit-masjid-dz', textContent: 'صفحة المشروع', target: '_blank', rel: 'noopener' })));
  add(el('button', { className: 'main', textContent: 'حفظ وعرض اللوحة' }));
  const d = $('settings'); d.showModal(); d.scrollTop = 0;
}
$('settings').addEventListener('close', () => { prefs.configured = true; save(); nextSync = 0; tick(); });
$('open').onclick = openSettings; $('stop').onclick = stopAdhan; $('unlock').onclick = unlock;

addEventListener('resize', resize);
document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') { keepAwake(); tick(); } });
applyTheme(); resize();
Promise.all(['Cairo', 'Kufi', 'Naskh'].map(f => document.fonts.load(`40px ${f}`, 'أذان 12'))).then(tick);
if (!prefs.configured) openSettings();
navigator.serviceWorker?.register('sw.js');
