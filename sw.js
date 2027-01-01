// يحفظ التطبيق للعمل دون إنترنت. المواقيت والأذان يحفظهما app.js بنفسه.
const CACHE = 'mawaqit-4bab38581b1a';
const FILES = ["./", "amiri_bold.ttf", "app.js", "cairo_bold.ttf", "data.js", "icon-180.png", "icon-512.png", "index.html", "manifest.webmanifest", "mosques.txt", "ornaments.js", "reem_kufi.ttf", "style.css"];
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES.map(f => new Request(f, { cache: 'reload' })))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(
    keys.filter(k => k.startsWith('mawaqit-') && k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== location.origin) return;
  e.respondWith(caches.open(CACHE).then(c => c.match(e.request, { ignoreSearch: true })).then(r => r || fetch(e.request)));
});
