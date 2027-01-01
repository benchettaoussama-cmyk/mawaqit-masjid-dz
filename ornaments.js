'use strict';
// نقل لرسوم Ornaments.kt إلى Canvas المتصفح
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
const alpha = (h, a) => `rgba(${rgb(h).join(',')},${a / 255})`;
const mix = (a, b, t) => '#' + rgb(a).map((v, i) => Math.trunc(v + (rgb(b)[i] - v) * t).toString(16).padStart(2, '0')).join('');
const PI = Math.PI;

function star(p, x, y, r, points = 8, inner = .765) {
  for (let i = 0; i < points * 2; i++) {
    const d = i % 2 ? r * inner : r, a = i * PI / points;
    p[i ? 'lineTo' : 'moveTo'](x + d * Math.cos(a), y + d * Math.sin(a));
  }
  p.closePath();
}
function circle(p, x, y, r) { p.moveTo(x + r, y); p.arc(x, y, r, 0, 2 * PI); p.closePath(); }
function arch(l, t, r, b, rise, corner) {
  const p = new Path2D(), cx = (l + r) / 2, w = (r - l) / 2;
  p.moveTo(l + corner, b); p.quadraticCurveTo(l, b, l, b - corner); p.lineTo(l, t + rise);
  p.bezierCurveTo(l, t + rise * .42, cx - w * .42, t + rise * .34, cx, t);
  p.bezierCurveTo(cx + w * .42, t + rise * .34, r, t + rise * .42, r, t + rise);
  p.lineTo(r, b - corner); p.quadraticCurveTo(r, b, r - corner, b); p.closePath();
  return p;
}
function leaf(p, x, y, len, angle) {
  const c = Math.cos(angle) * len, s = Math.sin(angle) * len;
  p.moveTo(x, y); p.quadraticCurveTo(x + c * .5 - s * .38, y + s * .5 + c * .38, x + c, y + s);
  p.quadraticCurveTo(x + c * .5 + s * .38, y + s * .5 - c * .38, x, y);
}
function grid(w, h, r, f) {
  for (let i = 0; i <= Math.ceil(w / r / 2); i++) for (let j = 0; j <= Math.ceil(h / r / 2); j++) f(i * 2 * r, j * 2 * r, i, j);
}

const LINES = {
  KHATAM: (a, b, w, h, u) => grid(w, h, 62 * u, (x, y) => { star(a, x, y, 62 * u); star(b, x, y, 31 * u); }),
  ZELLIGE: (a, b, w, h, u) => { const r = 105 * u; grid(w, h, r, (x, y) => {
    star(a, x, y, r, 12, .62); star(b, x, y, r * .62, 12, .72); star(b, x, y, r * .3, 6, .58);
    star(a, x + r, y + r, r * .46, 8, .6); star(b, x + r, y + r, r * .2); }); },
  GIRIH: (a, b, w, h, u) => {
    const r = 74 * u, dx = r * 1.7320508, dy = r * 1.5;
    for (let j = 0; j <= Math.ceil(h / dy); j++) for (let i = 0; i <= Math.ceil(w / dx); i++) {
      const x = i * dx + (j % 2 ? dx / 2 : 0), y = j * dy;
      for (let k = 0; k < 6; k++) {
        const t0 = PI / 6 + k * PI / 3, t1 = t0 + PI / 3, m = t0 + PI / 6, m2 = m + 2 * PI / 3, e = dx / 2;
        a.moveTo(x + r * Math.cos(t0), y + r * Math.sin(t0)); a.lineTo(x + r * Math.cos(t1), y + r * Math.sin(t1));
        b.moveTo(x + e * Math.cos(m), y + e * Math.sin(m)); b.lineTo(x + e * Math.cos(m2), y + e * Math.sin(m2));
      }
    }
  },
  MUQARNAS: (a, b, w, h, u) => {
    const r = 66 * u;
    for (let j = 0; j <= Math.ceil(h / r) + 1; j++) for (let i = -1; i <= Math.ceil(w / r / 2); i++) {
      const x = i * 2 * r + (j % 2 ? r : 0), y = j * r;
      for (const [p, k] of [[a, 1], [b, .68], [b, .36]]) {
        p.moveTo(x - r * k, y);
        p.bezierCurveTo(x - r * k, y - r * .62 * k, x - r * .35 * k, y - r * .82 * k, x, y - r * 1.25 * k);
        p.bezierCurveTo(x + r * .35 * k, y - r * .82 * k, x + r * k, y - r * .62 * k, x + r * k, y);
      }
    }
  },
  ARABESQUE: (a, b, w, h, u) => { const r = 92 * u; grid(w, h, r, (x, y0, i) => {
    const y = y0 + (i % 2 ? r : 0), s = i % 2 ? -1 : 1;
    a.moveTo(x, y - r); a.bezierCurveTo(x + r * .9 * s, y - r * .5, x - r * .9 * s, y + r * .5, x, y + r);
    for (const d of [1, -1]) {
      const ox = x + r * .36 * s * d, oy = y - r * .42 * d, q = s * d;
      a.moveTo(ox, oy);
      a.bezierCurveTo(ox + r * .75 * q, oy - r * .1 * d, ox + r * .8 * q, oy + r * .75 * d, ox + r * .25 * q, oy + r * .7 * d);
      a.bezierCurveTo(ox - r * .06 * q, oy + r * .66 * d, ox + r * .02 * q, oy + r * .26 * d, ox + r * .3 * q, oy + r * .36 * d);
      leaf(b, ox + r * .62 * q, oy + r * .1 * d, r * .42, q > 0 ? -.7 : PI + .7);
      leaf(b, ox + r * .3 * q, oy + r * .72 * d, r * .36, q > 0 ? 2.2 : PI - 2.2);
    }
    for (let k = 0; k < 5; k++) leaf(b, x, y - r, r * .26, -PI / 2 + k * 2 * PI / 5); }); },
  DOME: (a, b, w, h) => {
    const x = w / 2, y = h * .36, n = 32;
    let r = Math.min(w, h) * .09;
    star(a, x, y, r, 16, .72);
    for (let ring = 0; r < Math.max(w, h) * .8; ring++) {
      const next = r * 1.34;
      for (let i = 0; i < n; i++) {
        const t0 = (i + ring % 2 * .5) * 2 * PI / n, t1 = t0 + 2 * PI / n, m = (t0 + t1) / 2;
        const at = (d, t) => [x + d * Math.cos(t), y + d * Math.sin(t)];
        for (const [p, k] of [[a, 1], [b, .6]]) {
          const s0 = m + (t0 - m) * k, s1 = m + (t1 - m) * k, tip = r + (next - r) * 1.15 * k, mid = r + (tip - r) * .75;
          p.moveTo(...at(r, s0)); p.quadraticCurveTo(...at(mid, s0), ...at(tip, m)); p.quadraticCurveTo(...at(mid, s1), ...at(r, s1));
        }
      }
      r = next;
    }
  },
  MASHRABIYA: (a, b, w, h, u) => { const r = 46 * u; grid(w, h, r, (x, y) => {
    circle(a, x, y, r * .42); circle(b, x, y, r * .22); circle(b, x + r, y + r, r * .3);
    for (const [dx, dy] of [[1, 0], [0, 1]]) {
      const s = [x + dx * r * .42, y + dy * r * .42], e = [x + dx * r * 1.58, y + dy * r * 1.58];
      a.moveTo(...s); a.quadraticCurveTo(x + dx * r + dy * r * .24, y + dy * r + dx * r * .24, ...e);
      a.quadraticCurveTo(x + dx * r - dy * r * .24, y + dy * r - dx * r * .24, ...s);
    } }); },
  LANTERNS: (a, b, w, h, u) => grid(w, h, 80 * u, (x, y) => { star(b, x, y, 80 * u); star(b, x, y, 40 * u); }),
  SKYLINE: () => {},
};

const TILE = { cream: '#f6eeda', cobalt: '#1c4a96', green: '#18744e', ochre: '#da9428', turquoise: '#2698a2', aubergine: '#2c2234' };
function algerian(c, w, h, r) {
  const t = TILE, stars = [t.cobalt, t.green, t.cobalt, t.turquoise], hearts = [t.ochre, t.cream, t.ochre, t.cream];
  const shape = (color, f) => { c.fillStyle = color; c.beginPath(); f(c); c.fill(); };
  const rhomb = (x, y, d) => p => { p.moveTo(x, y - d); p.lineTo(x + d, y); p.lineTo(x, y + d); p.lineTo(x - d, y); p.closePath(); };
  c.fillStyle = t.cream; c.fillRect(0, 0, w, h);
  grid(w, h, r, (x, y, i, j) => {
    const k = (i + 2 * (j % 2)) % 4, cx = x + r, cy = y + r;
    shape(stars[k], p => star(p, x, y, r * .95)); shape(t.cream, p => star(p, x, y, r * .62));
    shape(k % 2 ? t.ochre : t.aubergine, p => star(p, x, y, r * .55)); shape(hearts[k], p => star(p, x, y, r * .3, 8, .5));
    shape((i + j) % 2 ? t.turquoise : t.green, rhomb(cx, cy, r * .36)); shape(t.cream, p => star(p, cx, cy, r * .36 * .42));
    for (let a = 0; a < 4; a++) shape(t.ochre, rhomb(cx + Math.cos(a * PI / 2) * r * .56, cy + Math.sin(a * PI / 2) * r * .56, r * .13));
  });
}
/** بلاطة إطار المحراب للزخرفة الجزائرية. */
function tileFrame(ctx) {
  const c = document.createElement('canvas'); c.width = c.height = 288;
  algerian(c.getContext('2d'), 288, 288, 36);
  const p = ctx.createPattern(c, 'repeat'); p.setTransform(new DOMMatrix().scale(1 / 3));
  return p;
}

function domePath(p, x, base, r) {
  p.moveTo(x - r, base);
  p.bezierCurveTo(x - r * 1.25, base - r * .75, x - r * .45, base - r * 1.05, x, base - r * 1.5);
  p.bezierCurveTo(x + r * .45, base - r * 1.05, x + r * 1.25, base - r * .75, x + r, base); p.closePath();
}
function glow(c, x, y, r, color, a) {
  const g = c.createRadialGradient(x, y, 0, x, y, r);
  g.addColorStop(0, alpha(color, a)); g.addColorStop(1, alpha(color, 0));
  c.fillStyle = g; c.beginPath(); c.arc(x, y, r, 0, 2 * PI); c.fill();
}
function skyline(c, w, h, u, th) {
  let seed = 7; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
  for (let i = 0; i < 130; i++) {
    c.fillStyle = alpha(th.accent, 50 + rnd() * 120); c.beginPath();
    c.arc(rnd() * w, rnd() * h * .62, (1 + rnd() * 2.2) * u, 0, 2 * PI); c.fill();
  }
  const mx = w * (w > h ? .9 : .84), my = h * (w > h ? .115 : .06), r = 52 * u;
  glow(c, mx, my, 190 * u, th.accent, 90);
  c.fillStyle = alpha(th.title, 235); c.beginPath();
  // الهلال: قوس خارجي ثم قوس الدائرة المقتطعة
  const ox = r * .42, oy = -r * .12, r2 = r * .82, d = Math.hypot(ox, oy), base = Math.atan2(oy, ox);
  const a1 = Math.acos((r * r + d * d - r2 * r2) / (2 * r * d)), a2 = Math.acos((r2 * r2 + d * d - r * r) / (2 * r2 * d));
  c.arc(mx, my, r, base + a1, base - a1 + 2 * PI);
  c.arc(mx + ox, my + oy, r2, base + PI + a2, base + PI - a2, true);
  c.closePath(); c.fill();
  const minaret = (p, x, top, mw) => {
    const mh = h - top;
    p.rect(x - mw / 2, top + mh * .3, mw, mh * .7); p.rect(x - mw * .6, top + mh * .28, mw * 1.2, mh * .03);
    p.rect(x - mw * .28, top + mh * .14, mw * .56, mh * .16); p.rect(x - mw * .03, top, mw * .06, mh * .1);
    domePath(p, x, top + mh * .145, mw * .33);
  };
  const layer = (color, f) => { const p = new Path2D(); p.rect(0, h * .97, w, h * .03); f(p); c.fillStyle = color; c.fill(p); };
  layer(SKY_BACK(th), p => {
    for (const [x, q] of [[.2, 150], [.36, 110], [.64, 110], [.8, 150]]) { p.rect(w * x - q * u, h * .62, 2 * q * u, h * .38); domePath(p, w * x, h * .625, q * u); }
    for (const [x, t] of [[.12, .2], [.28, .26], [.72, .26], [.88, .24]]) minaret(p, w * x, h * t, 62 * u);
  });
  layer(SKY_FRONT(th), p => {
    p.rect(w * .5 - 330 * u, h * .6, 660 * u, h * .4); domePath(p, w * .5, h * .605, 290 * u);
    for (const x of [.035, .965]) minaret(p, w * x, h * .14, 84 * u);
  });
}
const SKY_BACK = th => alpha(mix(th.light ? th.accent : th.edge, th.accent, th.light ? 0 : .34), th.light ? 60 : 235);
const SKY_FRONT = th => alpha(mix(th.light ? th.accent : th.edge, th.accent, th.light ? 0 : .2), th.light ? 85 : 255);

function lanterns(c, w, h, u, th) {
  const wide = w > h;
  const spots = wide ? [[.085, .06], [.15, .02], [.29, .15], [.71, .15], [.85, .02], [.915, .06], [.972, .24]] : [[.05, .2], [.17, .03], [.83, .03], [.95, .2]];
  for (const [fx, fy] of spots) {
    const x = w * fx, y = h * fy, r = (wide ? 40 : 36) * u;
    glow(c, x, y + r * 2.1, r * 3.6, th.accent, 90);
    const body = new Path2D();
    [[-.55, .95], [.55, .95], [1, 1.9], [.55, 3.1], [-.55, 3.1], [-1, 1.9]].forEach(([dx, dy], i) => body[i ? 'lineTo' : 'moveTo'](x + r * dx, y + r * dy));
    body.closePath();
    c.fillStyle = alpha(th.accent, 80); c.fill(body);
    c.fillStyle = alpha(th.accent, 220);
    const solid = new Path2D(); domePath(solid, x, y + r * .95, r * .55); solid.rect(x - r * .62, y + r * 3.1, r * 1.24, r * .25); star(solid, x, y + r * 1.95, r * .42);
    c.fill(solid);
    c.strokeStyle = alpha(th.accent, 220); c.lineWidth = 3 * u; c.stroke(body);
    c.beginPath(); c.moveTo(x, 0); c.lineTo(x, y + r * .2); c.moveTo(x - r, y + r * 1.9); c.lineTo(x + r, y + r * 1.9); c.stroke();
  }
}

function medallion(c, pattern, x, y, r, u) {
  const p = new Path2D(); circle(p, x, y, r * 1.06); circle(p, x, y, r * .19);
  if (pattern === 'ARABESQUE') {
    for (const [n, d, len] of [[16, .58, .46], [12, .34, .3], [8, .19, .2]]) for (let i = 0; i < n; i++) {
      const t = i * 2 * PI / n; leaf(p, x + r * d * Math.cos(t), y + r * d * Math.sin(t), r * len, t);
    }
  } else if (pattern === 'MUQARNAS') {
    for (const [n, d] of [[24, 1], [18, .74], [12, .5]]) for (let i = 0; i < n; i++) {
      const t0 = i * 2 * PI / n, t1 = t0 + 2 * PI / n, m = (t0 + t1) / 2, at = (k, t) => [x + r * d * k * Math.cos(t), y + r * d * k * Math.sin(t)];
      p.moveTo(...at(.8, t0)); p.quadraticCurveTo(...at(.98, t0), ...at(1.02, m)); p.quadraticCurveTo(...at(.98, t1), ...at(.8, t1));
    }
  } else {
    const n = { ZELLIGE: 24, GIRIH: 12 }[pattern] || 16;
    star(p, x, y, r, n, .8); star(p, x, y, r * .8, n, .72); star(p, x, y, r * .575, n, .66); star(p, x, y, r * .38, n / 2);
    for (let i = 0; i < n; i++) {
      const a = i * 2 * PI / n; p.moveTo(x + r * .19 * Math.cos(a), y + r * .19 * Math.sin(a)); p.lineTo(x + r * Math.cos(a), y + r * Math.sin(a));
    }
  }
  c.lineWidth = 2.4 * u; c.stroke(p);
}

function background(w, h, th, pattern) {
  const k = Math.min(1, 1920 / Math.max(w, h));
  const cv = document.createElement('canvas'); w = cv.width = Math.round(w * k); h = cv.height = Math.round(h * k);
  const c = cv.getContext('2d'), u = Math.min(w, h) / 1080, big = Math.max(w, h);
  const radial = (r, stops) => { const g = c.createRadialGradient(w / 2, h * .36, 0, w / 2, h * .36, r); stops.forEach(([o, s]) => g.addColorStop(o, s)); c.fillStyle = g; c.fillRect(0, 0, w, h); };
  radial(big * .62, [[0, th.center], [.38, th.middle], [1, th.edge]]);
  if (pattern === 'ALGERIAN') {
    algerian(c, w, h, 58 * u);
    radial(big * .6, [[0, alpha(th.middle, 225)], [1, alpha(th.light ? th.middle : th.edge, th.light ? 150 : 120)]]);
    return cv;
  }
  const a = new Path2D(), b = new Path2D(), boost = th.light ? 1.9 : 1;
  LINES[pattern](a, b, w, h, u);
  c.lineJoin = 'round';
  c.lineWidth = 1.8 * u; c.strokeStyle = alpha(th.accent, 40 * boost); c.stroke(a);
  c.lineWidth = 1.2 * u; c.strokeStyle = alpha(th.accent, 28 * boost); c.stroke(b);
  if (pattern === 'SKYLINE') skyline(c, w, h, u, th);
  else if (pattern === 'LANTERNS') lanterns(c, w, h, u, th);
  else if (pattern !== 'DOME') { c.strokeStyle = alpha(th.accent, 66 * boost); for (const x of [0, w]) medallion(c, pattern, x, h * .36, 330 * u, u); }
  if (!th.light) {
    const g = c.createLinearGradient(0, h * .6, 0, h); g.addColorStop(0, alpha(th.edge, 0)); g.addColorStop(1, alpha(th.edge, 200));
    c.fillStyle = g; c.fillRect(0, h * .6, w, h * .4);
  }
  return cv;
}
