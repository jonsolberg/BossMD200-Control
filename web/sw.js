/* MD-200 Control (web) - keeps a copy of the editor so it works offline. A newer version is always fetched first when there is a
   connection. Copyright (C) 2026 Jon Solberg. GPL v3 or later, see LICENSE. */
const CACHE = 'md-200-control';   // jonsolberg.github.io is shared by all the editors, so each has its own name
const FILES = ['./', 'manifest.webmanifest', 'img/icon.png', 'img/panel.woff2', 'img/pedal_bar_lit.webp', 'img/pedal_button.webp', 'img/pedal_button_down.webp', 'img/pedal_cap.webp', 'img/pedal_knob.webp', 'img/pedal_knob_small.webp', 'img/pedal_led_green.webp', 'img/pedal_led_red.webp', 'img/pedal_panel.webp', 'img/icon-192.png', 'img/icon-512.png'];
self.addEventListener('install', e => { self.skipWaiting(); e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES))); });
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== location.origin) return;
  e.respondWith((async () => {
    const cache = await caches.open(CACHE);
    try {
      const r = await fetch(e.request, { cache: 'no-cache', signal: AbortSignal.timeout(5000) });
      if (r.ok) await cache.put(e.request, r.clone());
      return r;
    } catch (x) { return await cache.match(e.request, { ignoreSearch: true }) || Response.error(); }
  })());
});
