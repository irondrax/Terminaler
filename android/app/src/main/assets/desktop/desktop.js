// Grafischer Desktop des Servers auf dem Handy (noVNC). Die App steuert die Seite über window.D,
// Rückmeldungen und Bilddaten laufen über die Brücke window.Android durch die SSH-Verbindung.

import RFB, { KeyTable, keysyms } from './novnc.js';

const bridge = window.Android;
const $ = (id) => document.getElementById(id);
const stage = $('stage');

// ---------------------------------------------------------------------------
// Größe: Der Desktop bekommt genau so viele Pixel, wie das Handy an dieser Stelle hat (scharfes Bild).
// `units` legt fest, wie viel auf die kurze Seite passt: weniger = größere, fingerfreundlichere Darstellung.
// Cinnamon vergrößert Schrift, Symbole und Leisten entsprechend.
// ---------------------------------------------------------------------------

let units = 540;
const MAX_PIXELS = 1080;
const shortSide = Math.max(1, Math.min(screen.width, screen.height));
const density = Math.min(window.devicePixelRatio || 1, Math.max(1, MAX_PIXELS / shortSide));
const ratio = () => density * Math.min(1, shortSide / units);

let full = { w: 0, h: 0 }; // Fläche ohne Bildschirmtastatur
let rfb = null;
let channel = null;
let base = 1; // CSS-Pixel je Desktop-Pixel ohne Zoom
let zoom = 1;
let tx = 0;
let ty = 0;

function measure() {
  const w = window.innerWidth;
  const h = window.innerHeight;
  // Gleiche Breite, weniger Höhe: Die Tastatur ist offen. Der Desktop behält dann seine Größe.
  full = { w, h: w === full.w ? Math.max(full.h, h) : h };
}

const wanted = () => ({ w: Math.max(640, Math.round(full.w * density)), h: Math.max(480, Math.round(full.h * density)) });

function layout() {
  if (!rfb || !rfb._fbWidth) return;
  base = Math.min(full.w / rfb._fbWidth, full.h / rfb._fbHeight);
  rfb._display.scale = base;
  stage.style.width = `${rfb._fbWidth * base}px`;
  stage.style.height = `${rfb._fbHeight * base}px`;
  place();
}

/** Hält das Bild im sichtbaren Bereich: ohne Zoom mittig, sonst bis zum Rand verschiebbar. */
function place() {
  if (!rfb) return;
  const clamp = (pos, size, room) => (size <= room ? (room - size) / 2 : Math.min(0, Math.max(room - size, pos)));
  tx = clamp(tx, rfb._fbWidth * base * zoom, window.innerWidth);
  ty = clamp(ty, rfb._fbHeight * base * zoom, window.innerHeight);
  stage.style.transform = `translate(${tx}px, ${ty}px) scale(${zoom})`;
}

let lastPoint = null; // zuletzt angetippte Stelle im Desktop (CSS-Pixel ohne Zoom)

let resizeTimer = null;
window.addEventListener('resize', () => {
  const keyboard = window.innerWidth === full.w && window.innerHeight < full.h;
  measure();
  layout();
  if (keyboard && lastPoint) {
    // Tastatur geht auf: Die angetippte Stelle (z. B. ein Textfeld) soll sichtbar bleiben.
    const y = lastPoint.y * zoom + ty;
    if (y > window.innerHeight - 48) { ty -= y - window.innerHeight * 0.6; place(); }
  }
  clearTimeout(resizeTimer);
  resizeTimer = setTimeout(() => { if (rfb) rfb._requestRemoteResize(); }, 200);
});

// ---------------------------------------------------------------------------
// Verbindung
// ---------------------------------------------------------------------------

const toBase64 = (bytes) => {
  let s = '';
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(s);
};

/** Verhält sich für noVNC wie ein WebSocket, schickt die Daten aber über die App durch SSH. */
function makeChannel() {
  return {
    binaryType: 'arraybuffer',
    protocol: '',
    readyState: 'open',
    onopen: null,
    onmessage: null,
    onerror: null,
    onclose: null,
    send(data) { bridge.write(toBase64(data)); },
    close() { this.finish(); },
    finish() {
      if (this.readyState === 'closed') return;
      this.readyState = 'closed';
      // Wie bei einem echten WebSocket erst danach melden
      setTimeout(() => { if (this.onclose) this.onclose({ code: 1000, reason: '', wasClean: true }); }, 0);
    },
  };
}

function start() {
  stop();
  measure();
  zoom = 1;
  channel = makeChannel();
  const view = new RFB(stage, channel, { shared: true });
  rfb = view;
  // Interna von noVNC (Version fest eingestellt, wie in der Desktop-Version): eigene Größe und Skalierung
  view._screenSize = wanted;
  view._updateScale = layout;
  view.resizeSession = true;
  view.background = '#000';
  view.focusOnClick = false;
  view.qualityLevel = 7;
  view.compressionLevel = 2;
  view.addEventListener('connect', () => { layout(); bridge.state('connected'); });
  view.addEventListener('disconnect', () => {
    if (rfb !== view) return;
    rfb = null;
    channel = null;
    bridge.state('closed');
  });
  view.addEventListener('clipboard', (e) => bridge.clipboard(e.detail.text));
}

function stop() {
  const old = rfb;
  rfb = null;
  channel = null;
  if (old) old.disconnect();
  stage.replaceChildren();
}

// ---------------------------------------------------------------------------
// Finger-Bedienung
// ---------------------------------------------------------------------------

const LEFT = 1;
const RIGHT = 4;
const WHEEL_UP = 8;
const WHEEL_DOWN = 16;
const WHEEL_LEFT = 32;
const WHEEL_RIGHT = 64;
const MOVE = 10; // ab diesem Weg wird gezogen
const WOBBLE = 18; // so weit darf ein Finger beim Tippen und Halten wackeln, bevor es als Wischen gilt
const HOLD_MS = 350;
const REST_MS = 130; // so lange muss der Finger davor ruhen,
const CHECK_MS = 40;
const REST_WAY = 2.5; // höchstens so viel Bewegung zählt als Ruhe
const WHEEL_STEP = 28; // Wischweg je Mausrad-Raste
const MAX_ZOOM = 5;

const toDesktop = (p) => ({ x: (p.x - tx) / zoom, y: (p.y - ty) / zoom });

function mouse(p, buttons) {
  if (!rfb) return;
  const max = { x: rfb._fbWidth * base - 1, y: rfb._fbHeight * base - 1 };
  rfb._sendMouse(Math.min(max.x, Math.max(0, p.x)), Math.min(max.y, Math.max(0, p.y)), buttons);
}

function click(p, button) {
  mouse(p, 0);
  mouse(p, button);
  mouse(p, 0);
  lastPoint = p;
}

const ring = $('tap');
function showTap(p, cls) {
  ring.className = '';
  ring.style.left = `${p.x}px`;
  ring.style.top = `${p.y}px`;
  void ring.offsetWidth; // Animation neu starten
  ring.className = cls;
}

let swipeDrags = false; // Schalter „Ziehen“: Wischen zieht sofort, statt zu scrollen
let one = null;
let two = null;
let holdTimer = null;
let glide = null;
let lastTap = { t: 0, x: 0, y: 0, p: null };

const at = (t) => ({ x: t.clientX, y: t.clientY });

function wheel(g, dx, dy) {
  g.ax += dx;
  g.ay += dy;
  const tick = (button) => { mouse(g.p, button); mouse(g.p, 0); };
  while (Math.abs(g.ay) >= WHEEL_STEP) { tick(g.ay < 0 ? WHEEL_DOWN : WHEEL_UP); g.ay -= Math.sign(g.ay) * WHEEL_STEP; }
  while (Math.abs(g.ax) >= WHEEL_STEP) { tick(g.ax < 0 ? WHEEL_RIGHT : WHEEL_LEFT); g.ax -= Math.sign(g.ax) * WHEEL_STEP; }
}

/** Beendet eine angefangene Ein-Finger-Geste, ohne einen Klick auszulösen. */
function cancelOne() {
  clearTimeout(holdTimer);
  if (one && one.mode === 'drag') {
    // Zurück zum Anfang und dort loslassen, damit nichts verschoben wird.
    // Einen Pixel daneben: Genau auf dem Startpunkt ließe Cinnamon das Fenster, wo es gerade ist.
    const back = { x: one.p.x + base, y: one.p.y };
    mouse(back, LEFT);
    mouse(back, 0);
  }
  one = null;
  ring.className = '';
}

const touch = $('touch');
const listen = (type, fn) => touch.addEventListener(type, (e) => { e.preventDefault(); if (rfb) fn(e); }, { passive: false });

listen('touchstart', (e) => {
  cancelAnimationFrame(glide);
  if (e.touches.length === 2) {
    cancelOne();
    const [a, b] = [at(e.touches[0]), at(e.touches[1])];
    const mid = { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
    two = { d: Math.max(1, Math.hypot(a.x - b.x, a.y - b.y)), zoom, p: toDesktop(mid) };
    return;
  }
  if (e.touches.length !== 1) { cancelOne(); return; }
  const s = at(e.touches[0]);
  one = { ...s, x0: s.x, y0: s.y, p: toDesktop(s), mode: 'press', ax: 0, ay: 0, vx: 0, vy: 0, t: performance.now(), x1: s.x, y1: s.y, mx: s.x, my: s.y, far: false };
  one.trail = [{ t: one.t, mx: s.x, my: s.y }];
  let rested = false;
  const check = () => {
    if (!one || one.mode !== 'press') return;
    // Wer langsam wischt, hält nicht: Der Finger muss zuletzt geruht haben (Zittern ist gemittelt).
    const now = performance.now();
    const then = one.trail.filter((q) => now - q.t >= REST_MS).pop() || one.trail[0];
    const rests = Math.hypot(one.mx - then.mx, one.my - then.my) <= REST_WAY;
    // Zweimal nacheinander: Nach einem Ruckler kommen aufgestaute Bewegungen erst zwischen den beiden Prüfungen an.
    if (!rests || !rested) { rested = rests; holdTimer = setTimeout(check, CHECK_MS); return; }
    one.mode = 'hold';
    one.x0 = one.x1; // ab hier zählt der Weg bis zum Ziehen
    one.y0 = one.y1;
    bridge.haptic();
    showTap({ x: one.x1, y: one.y1 }, 'hold');
  };
  holdTimer = setTimeout(check, HOLD_MS - CHECK_MS);
});

listen('touchmove', (e) => {
  if (two && e.touches.length >= 2) {
    const [a, b] = [at(e.touches[0]), at(e.touches[1])];
    zoom = Math.min(MAX_ZOOM, Math.max(1, two.zoom * Math.hypot(a.x - b.x, a.y - b.y) / two.d));
    // Die Stelle zwischen den Fingern bleibt unter den Fingern
    tx = (a.x + b.x) / 2 - two.p.x * zoom;
    ty = (a.y + b.y) / 2 - two.p.y * zoom;
    place();
    return;
  }
  if (!one || e.touches.length !== 1) return;
  const s = at(e.touches[0]);
  const dx = s.x - one.x;
  const dy = s.y - one.y;
  one.x1 = s.x;
  one.y1 = s.y;
  if (one.mode === 'press') {
    const t = performance.now();
    const f = 1 - Math.exp((one.trail[one.trail.length - 1].t - t) / 75); // nach einer Lücke zählt die neue Stelle mehr
    one.mx += (s.x - one.mx) * f;
    one.my += (s.y - one.my) * f;
    one.trail.push({ t, mx: one.mx, my: one.my });
  }
  const way = Math.hypot(s.x - one.x0, s.y - one.y0);
  if (way > MOVE) one.far = true;
  if (one.mode === 'press' && !swipeDrags && way > WOBBLE) {
    clearTimeout(holdTimer);
    one.mode = 'scroll';
    mouse(one.p, 0);
  } else if ((one.mode === 'hold' || (one.mode === 'press' && swipeDrags)) && way > MOVE) {
    clearTimeout(holdTimer);
    one.mode = 'drag';
    ring.className = '';
    mouse(one.p, 0);
    mouse(one.p, LEFT);
  }
  if (one.mode === 'press' || one.mode === 'hold') return;
  const now = performance.now();
  const dt = Math.max(1, now - one.t);
  one.vx = 0.7 * (dx / dt) + 0.3 * one.vx;
  one.vy = 0.7 * (dy / dt) + 0.3 * one.vy;
  one.t = now;
  one.x = s.x;
  one.y = s.y;
  if (one.mode === 'scroll') wheel(one, dx, dy);
  else mouse(toDesktop(s), LEFT);
});

function end(e) {
  clearTimeout(holdTimer);
  if (two) {
    if (e.touches.length === 0) {
      two = null;
      if (zoom < 1.08) { zoom = 1; place(); }
    }
    return;
  }
  const g = one;
  one = null;
  if (!g) return;
  if (g.mode === 'press') {
    if (g.far) return; // kurz gewischt, nicht getippt
    // Zweites Tippen in der Nähe trifft genau dieselbe Stelle, sonst wird es kein Doppelklick.
    const now = performance.now();
    const again = lastTap.p && now - lastTap.t < 400 && Math.hypot(g.x0 - lastTap.x, g.y0 - lastTap.y) < 30;
    const p = again ? lastTap.p : g.p;
    lastTap = { t: now, x: g.x0, y: g.y0, p };
    showTap({ x: g.x0, y: g.y0 }, 'show');
    click(p, LEFT);
  } else if (g.mode === 'hold') {
    ring.className = '';
    click(g.p, RIGHT);
  } else if (g.mode === 'drag') {
    mouse(toDesktop(g), 0);
  } else if (performance.now() - g.t < 60 && Math.hypot(g.vx, g.vy) > 0.4) {
    // Ausrollen nach schnellem Wischen
    let last = performance.now();
    const step = (now) => {
      const dt = Math.min(40, now - last);
      last = now;
      const f = 0.996 ** dt;
      g.vx *= f;
      g.vy *= f;
      if (!rfb || Math.hypot(g.vx, g.vy) < 0.08) return;
      wheel(g, g.vx * dt, g.vy * dt);
      glide = requestAnimationFrame(step);
    };
    glide = requestAnimationFrame(step);
  }
}
listen('touchend', end);
listen('touchcancel', () => { cancelOne(); two = null; });

// ---------------------------------------------------------------------------
// Tastatur
// ---------------------------------------------------------------------------

const CONTROL = { '\u007f': KeyTable.XK_BackSpace, '\r': KeyTable.XK_Return, '\t': KeyTable.XK_Tab, '\u001b': KeyTable.XK_Escape };

function press(keysym, ctrl, alt) {
  if (!rfb || !keysym) return;
  if (ctrl) rfb.sendKey(KeyTable.XK_Control_L, 'ControlLeft', true);
  if (alt) rfb.sendKey(KeyTable.XK_Alt_L, 'AltLeft', true);
  rfb.sendKey(keysym, null);
  if (alt) rfb.sendKey(KeyTable.XK_Alt_L, 'AltLeft', false);
  if (ctrl) rfb.sendKey(KeyTable.XK_Control_L, 'ControlLeft', false);
}

// ---------------------------------------------------------------------------
// Schnittstelle für die App
// ---------------------------------------------------------------------------

window.D = {
  /** Fragt die App nach dem Desktop, sobald die Seite eine echte Größe hat. */
  open(newUnits) {
    units = newUnits;
    stop();
    const ask = () => {
      if (window.innerWidth < 40 || window.innerHeight < 40) { setTimeout(ask, 50); return; }
      full = { w: 0, h: 0 };
      measure();
      const s = wanted();
      bridge.open(s.w, s.h, ratio());
    };
    ask();
  },
  start,
  stop,
  /** Darstellung größer oder kleiner, ohne die Verbindung zu unterbrechen. */
  resize(newUnits) {
    units = newUnits;
    const s = wanted();
    bridge.rescale(s.w, s.h, ratio());
  },
  data(b64) {
    const bin = atob(b64);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    if (channel && channel.onmessage) channel.onmessage({ data: bytes.buffer });
    bridge.ack(bytes.length);
  },
  /** Der Server hat die Verbindung zum Desktop beendet. */
  closed() { if (channel) channel.finish(); },
  type(text, ctrl, alt) {
    for (const c of text) press(CONTROL[c] || keysyms.lookup(c.codePointAt(0)), ctrl, alt);
  },
  /** Wischen mit einem Finger: true = Ziehen (Fenster, Dateien, Text), false = Scrollen. */
  drag(on) { swipeDrags = on; },
  key(name, ctrl, alt) { press(KeyTable[`XK_${name}`], ctrl, alt); },
  /** Text vom Handy in den Desktop einfügen (Zwischenablage setzen, dann Strg+V). */
  paste(text) {
    if (!rfb) return;
    rfb.clipboardPasteFrom(text);
    setTimeout(() => press(keysyms.lookup(118), true, false), 120);
  },
};

bridge.ready();
