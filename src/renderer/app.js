'use strict';

/* global Terminal, FitAddon, WebLinksAddon, WebglAddon, HistoryCapture, MouseEdit, Themes */

(() => {

const api = window.api;
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

const state = {
  servers: [],
  settings: { fontSize: 15, autoUpdate: true, showHistory: true, appTheme: 'nachtblau', terminalTheme: 'auto', historyWidth: 300 },
  info: { version: '', packaged: false, canEncrypt: true },
  current: null,        // aktuell verbundener/ausgewählter Server
  connected: false,
  connecting: false,
  history: [],
  updateStatus: { state: 'idle' },
  updateDismissed: false,
  manualUpdateCheck: false,
};

// ---------------------------------------------------------------------------
// Kleine Helfer
// ---------------------------------------------------------------------------

function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (v === undefined || v === null || v === false) continue;
    if (k === 'class') node.className = v;
    else if (k === 'html') node.innerHTML = v;
    else if (k.startsWith('on')) node.addEventListener(k.slice(2), v);
    else node.setAttribute(k, v === true ? '' : v);
  }
  for (const c of children.flat()) {
    if (c === null || c === undefined || c === false) continue;
    node.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return node;
}

const ICONS = {
  server: '<svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="7" rx="2"/><rect x="3" y="13" width="18" height="7" rx="2"/><path d="M7 7.5h.01M7 16.5h.01"/></svg>',
  edit: '<svg viewBox="0 0 24 24"><path d="M4 20h4L19 9l-4-4L4 16z"/><path d="m13.5 6.5 4 4"/></svg>',
  play: '<svg viewBox="0 0 24 24"><path d="m7 4 13 8-13 8z"/></svg>',
  star: '<svg viewBox="0 0 24 24"><path d="m12 3 2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9z"/></svg>',
  x: '<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg>',
  alert: '<svg viewBox="0 0 24 24"><path d="M12 3 2 20h20z"/><path d="M12 10v4M12 17h.01"/></svg>',
  plug: '<svg viewBox="0 0 24 24"><path d="M9 3v5M15 3v5"/><path d="M6 8h12v3a6 6 0 0 1-12 0z"/><path d="M12 17v4"/></svg>',
  check: '<svg viewBox="0 0 24 24"><path d="m5 12 5 5 9-10"/></svg>',
  shield: '<svg viewBox="0 0 24 24"><path d="M12 3 4 6v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V6z"/><path d="m9 12 2 2 4-4"/></svg>',
  key: '<svg viewBox="0 0 24 24"><circle cx="8" cy="15" r="4"/><path d="m11 12 9-9M17 6l3 3"/></svg>',
};

function toast(message, type = 'info', ms = 3500) {
  const t = el('div', { class: `toast ${type}` }, message);
  $('#toasts').append(t);
  requestAnimationFrame(() => t.classList.add('show'));
  setTimeout(() => {
    t.classList.remove('show');
    setTimeout(() => t.remove(), 300);
  }, ms);
}

function timeAgo(ts) {
  if (!ts) return '';
  const s = Math.round((Date.now() - ts) / 1000);
  if (s < 60) return 'gerade eben';
  const m = Math.round(s / 60);
  if (m < 60) return `vor ${m} Min.`;
  const h = Math.round(m / 60);
  if (h < 24) return `vor ${h} Std.`;
  const d = Math.round(h / 24);
  if (d === 1) return 'gestern';
  if (d < 30) return `vor ${d} Tagen`;
  return new Date(ts).toLocaleDateString('de-DE');
}

function confirmDialog(title, text, okLabel = 'OK') {
  const dlg = $('#dlg-confirm');
  $('#cf-title').textContent = title;
  $('#cf-text').textContent = text;
  $('#cf-ok').textContent = okLabel;
  return new Promise((resolve) => {
    const done = (v) => {
      $('#cf-ok').onclick = null;
      $('#cf-cancel').onclick = null;
      dlg.onclose = null;
      if (dlg.open) dlg.close();
      resolve(v);
    };
    $('#cf-ok').onclick = () => done(true);
    $('#cf-cancel').onclick = () => done(false);
    dlg.onclose = () => done(false);
    dlg.showModal();
  });
}

// Schließen-Knöpfe und Passwort-Anzeigen in allen Dialogen
document.addEventListener('click', (e) => {
  const close = e.target.closest('[data-close]');
  if (close) close.closest('dialog').close();
  const reveal = e.target.closest('[data-reveal]');
  if (reveal) {
    const input = reveal.parentElement.querySelector('input');
    input.type = input.type === 'password' ? 'text' : 'password';
    reveal.classList.toggle('on', input.type === 'text');
  }
  const copy = e.target.closest('.copyable');
  if (copy) {
    api.clipboard.write(copy.dataset.copy || copy.textContent);
    toast('In die Zwischenablage kopiert', 'success', 1800);
  }
});

// ---------------------------------------------------------------------------
// Ansichten
// ---------------------------------------------------------------------------

let desktopShown = false; // Desktop statt Terminal sichtbar?

function showView(name) {
  $('#view-home').hidden = name !== 'home';
  $('#view-session').hidden = name !== 'session';
  const inSession = name === 'session';
  $('#session-info').hidden = !inSession;
  $('#btn-back').hidden = !inSession;
  updateSessionButtons();
  if (inSession) requestAnimationFrame(fitTerminal);
}

function updateSessionButtons() {
  const inSession = !$('#view-session').hidden;
  $('#btn-desktop').hidden = !(inSession && state.connected);
  $('#btn-toggle-history').hidden = !inSession || desktopShown;
  $('#btn-disconnect').hidden = !(inSession && (state.connected || state.connecting));
  const dot = $('#status-dot');
  dot.className = 'status-dot ' + (state.connected ? 'on' : state.connecting ? 'busy' : 'off');
}

// ---------------------------------------------------------------------------
// Serverliste
// ---------------------------------------------------------------------------

/** Jeder Server bekommt eine eigene Farbe aus der Palette des Designs (der Reihe nach, wie hinzugefügt). */
function cardColorIndex(id) {
  const ordered = state.servers.slice().sort((x, y) => (x.createdAt || 0) - (y.createdAt || 0));
  const i = ordered.findIndex((x) => x.id === id);
  return (Math.max(0, i) % 5) + 1;
}

async function loadServers() {
  state.servers = await api.servers.list();
  renderServers();
}

function renderServers() {
  const grid = $('#server-grid');
  grid.innerHTML = '';
  const list = state.servers.slice().sort((a, b) => (b.lastUsed || 0) - (a.lastUsed || 0) || a.name.localeCompare(b.name));
  $('#empty-state').hidden = list.length > 0;
  grid.hidden = list.length === 0;
  $('#btn-add-server').hidden = list.length === 0;
  $('.home-head p').hidden = list.length === 0;

  for (const s of list) {
    const card = el('div', {
      class: 'server-card', tabindex: '0', role: 'button', title: `Mit ${s.name} verbinden`,
      style: `--card-color: var(--c${cardColorIndex(s.id)})`,
    },
      el('div', { class: 'sc-icon', html: ICONS.server }),
      el('div', { class: 'sc-body' },
        el('div', { class: 'sc-name' }, s.name),
        el('div', { class: 'sc-addr' }, `${s.username}@${s.host}${s.port && s.port !== 22 ? ':' + s.port : ''}`),
        el('div', { class: 'sc-meta' },
          s.lastUsed ? `Zuletzt verbunden ${timeAgo(s.lastUsed)}` : 'Noch nie verbunden',
          s.authType === 'key' ? el('span', { class: 'chip', html: ICONS.key + 'Schlüssel' }) :
            s.hasSavedPassword ? el('span', { class: 'chip', html: ICONS.shield + 'Passwort gespeichert' }) : null,
        ),
      ),
      el('div', { class: 'sc-actions' },
        el('button', {
          class: 'icon-btn', title: 'Bearbeiten', html: ICONS.edit,
          onclick: (e) => { e.stopPropagation(); openServerDialog(s); },
        }),
        el('button', { class: 'btn primary small sc-connect', html: ICONS.plug + 'Verbinden' }),
      ),
    );
    const go = () => connectTo(s);
    card.addEventListener('click', go);
    // Nur wenn die Karte selbst den Fokus hat – nicht, wenn Enter auf dem Stift-Knopf gedrückt wird
    card.addEventListener('keydown', (e) => { if (e.key === 'Enter' && e.target === card) go(); });
    grid.append(card);
  }
}

// ---------------------------------------------------------------------------
// Dialog: Server hinzufügen / bearbeiten
// ---------------------------------------------------------------------------

let editingServer = null;
let authType = 'password';

function setAuthType(type) {
  authType = type;
  $$('#auth-type button').forEach((b) => b.classList.toggle('active', b.dataset.value === type));
  $('#auth-key').hidden = type !== 'key';
  $('#auth-password').hidden = type === 'key';
}

$$('#auth-type button').forEach((b) => b.addEventListener('click', () => setAuthType(b.dataset.value)));

function openServerDialog(server = null) {
  editingServer = server;
  const form = $('#form-server');
  form.reset();
  $('#dlg-server-title').textContent = server ? 'Server bearbeiten' : 'Server hinzufügen';
  $('#btn-delete-server').hidden = !server;
  $('#server-error').hidden = true;
  $('#scan-box').hidden = true;
  form.displayName.value = server ? server.name : '';
  form.host.value = server ? server.host : '';
  form.username.value = server ? server.username : '';
  form.port.value = server ? server.port : 22;
  form.keyPath.value = server ? server.keyPath || '' : '';
  form.password.value = '';
  form.password.type = 'password';
  form.querySelector('[data-reveal]').classList.remove('on');
  form.password.placeholder = server && server.hasSavedPassword
    ? '•••••••• (gespeichert – leer lassen zum Behalten)'
    : 'Passwort des Benutzers';
  form.rememberPassword.checked = server ? (server.hasSavedPassword || !server.id) : true;
  if (!state.info.canEncrypt) {
    form.rememberPassword.checked = false;
    form.rememberPassword.disabled = true;
    $('#remember-hint').textContent = '(auf diesem System nicht verfügbar)';
  }
  setAuthType(server ? server.authType || 'password' : 'password');
  $('#advanced').open = !!(server && (server.authType === 'key' || (server.port && server.port !== 22)));
  $('#dlg-server').showModal();
  setTimeout(() => (server ? form.username : form.host).focus(), 30);
}

$('#btn-add-server').addEventListener('click', () => openServerDialog());
$('#btn-add-first').addEventListener('click', () => openServerDialog());

$('#btn-pick-key').addEventListener('click', async () => {
  const file = await api.servers.pickKey();
  if (file) $('#form-server').keyPath.value = file;
});

$('#btn-delete-server').addEventListener('click', async () => {
  if (!editingServer) return;
  const ok = await confirmDialog('Server löschen?',
    `„${editingServer.name}“ und der zugehörige Befehlsverlauf werden entfernt.`, 'Löschen');
  if (!ok) return;
  await api.servers.remove(editingServer.id);
  $('#dlg-server').close();
  toast('Server gelöscht');
  loadServers();
});

$('#form-server').addEventListener('submit', async (e) => {
  e.preventDefault();
  const form = e.target;
  const action = e.submitter ? e.submitter.value : 'save';
  const typedPassword = form.password.value;
  const remember = form.rememberPassword.checked;

  const input = {
    id: editingServer ? editingServer.id : undefined,
    name: form.displayName.value,
    host: form.host.value,
    username: form.username.value,
    port: form.port.value,
    authType,
    keyPath: form.keyPath.value,
  };
  if (authType === 'password') {
    if (typedPassword) {
      input.password = remember ? typedPassword : '';
      input.rememberPassword = remember;
    } else if (!remember) {
      input.password = ''; // gespeichertes Passwort entfernen
    }
  }

  const r = await api.servers.save(input);
  if (!r.ok) {
    const err = $('#server-error');
    err.textContent = r.error;
    err.hidden = false;
    return;
  }
  $('#dlg-server').close();
  await loadServers();
  if (action === 'connect') {
    const server = state.servers.find((s) => s.id === r.value.id) || r.value;
    connectTo(server, typedPassword && !remember ? { password: typedPassword } : {});
  } else {
    toast('Gespeichert', 'success', 1800);
  }
});

// --- Netzwerksuche ---

let scanning = false;
api.scan.onProgress(({ done, total }) => {
  if (!scanning) return;
  const pct = Math.round((done / total) * 100);
  $('#scan-status').innerHTML = '';
  $('#scan-status').append(
    el('div', { class: 'spinner tiny' }),
    el('span', {}, `Suche Server im Netzwerk … ${pct} %`),
  );
});

$('#btn-scan').addEventListener('click', async () => {
  if (scanning) return;
  scanning = true;
  const box = $('#scan-box');
  box.hidden = false;
  $('#scan-results').innerHTML = '';
  $('#scan-status').innerHTML = '';
  $('#scan-status').append(el('div', { class: 'spinner tiny' }), el('span', {}, 'Suche Server im Netzwerk …'));
  $('#btn-scan').disabled = true;
  const r = await api.scan.start();
  scanning = false;
  $('#btn-scan').disabled = false;
  const status = $('#scan-status');
  status.innerHTML = '';
  if (!r.ok) {
    status.textContent = 'Die Suche hat nicht geklappt: ' + r.error;
    return;
  }
  const results = r.results.filter((x) => !x.self);
  if (!results.length) {
    status.textContent = 'Kein Server gefunden. Ist der Server an und SSH installiert (sudo apt install openssh-server)?';
    return;
  }
  status.textContent = results.length === 1 ? '1 Server gefunden – zum Übernehmen anklicken:' : `${results.length} Server gefunden – zum Übernehmen anklicken:`;
  for (const res of results) {
    $('#scan-results').append(el('button', {
      type: 'button',
      class: 'scan-item',
      onclick: () => {
        const form = $('#form-server');
        form.host.value = res.ip;
        if (!form.displayName.value && res.name) form.displayName.value = res.name.replace(/\.(local|lan|fritz\.box|home|speedport\.ip)$/i, '');
        box.hidden = true;
        form.username.focus();
      },
    },
    el('span', { class: 'si-icon', html: ICONS.server }),
    el('span', { class: 'si-main' },
      el('strong', {}, res.name ? `${res.name}` : res.ip),
      el('small', {}, res.name ? `${res.ip} · ${res.description}` : res.description),
    )));
  }
});

// ---------------------------------------------------------------------------
// Terminal
// ---------------------------------------------------------------------------

const term = new Terminal({
  cursorBlink: true,
  cursorStyle: 'bar',
  fontFamily: '"Cascadia Mono", "Cascadia Code", Consolas, "Courier New", monospace',
  fontSize: 15,
  lineHeight: 1.15,
  scrollback: 10000,
  allowProposedApi: false,
  macOptionIsMeta: true,
  rightClickSelectsWord: false,
  theme: { ...Themes.resolveTerminal('nachtblau', 'auto') },
});
const fitAddon = new FitAddon.FitAddon();
term.loadAddon(fitAddon);
term.loadAddon(new WebLinksAddon.WebLinksAddon((ev, uri) => window.open(uri, '_blank')));
term.open($('#terminal'));

let remoteSize = '';
let remoteResizeTimer = null;

function fitTerminal() {
  if ($('#view-session').hidden || desktopShown) return;
  try {
    fitAddon.fit();
  } catch (_) { /* noch nicht sichtbar */ }
  if (!state.connected) return;
  // Beim Ziehen am Fensterrand nicht jede Zwischengröße an den Server schicken
  // (jede Größenänderung lässt Programme wie htop den ganzen Bildschirm neu zeichnen).
  const size = term.cols + 'x' + term.rows;
  if (size === remoteSize) return;
  clearTimeout(remoteResizeTimer);
  remoteResizeTimer = setTimeout(() => {
    remoteSize = term.cols + 'x' + term.rows;
    if (state.connected) api.ssh.resize(term.cols, term.rows);
  }, 80);
}

let fitQueued = false;
function scheduleFit() {
  if (fitQueued) return;
  fitQueued = true;
  requestAnimationFrame(() => {
    fitQueued = false;
    fitTerminal();
  });
}

new ResizeObserver(scheduleFit).observe($('#terminal-wrap'));

// GPU-Darstellung (WebGL), wenn die Grafikkarte das kann – sonst bleibt die normale Darstellung.
function enableGpuRenderer() {
  if (!state.info.gpu || state.gpuRenderer) return;
  const script = document.createElement('script');
  script.src = '../../node_modules/@xterm/addon-webgl/lib/addon-webgl.js';
  script.onload = () => {
    try {
      const webgl = new WebglAddon.WebglAddon();
      webgl.onContextLoss(() => {
        // Grafiktreiber neu gestartet o. Ä.: zurück zur normalen Darstellung
        webgl.dispose();
        state.gpuRenderer = null;
      });
      term.loadAddon(webgl);
      state.gpuRenderer = webgl;
    } catch (_) { /* WebGL nicht verfügbar – normale Darstellung bleibt */ }
  };
  document.head.append(script);
}

// Tastenkürzel: Strg+C kopiert, wenn etwas markiert ist; Strg+V fügt ein.
term.attachCustomKeyEventHandler((e) => {
  if (e.type !== 'keydown') return true;
  const key = e.key.toLowerCase();

  // Markierten Text in der Befehlszeile löschen/ersetzen/ausschneiden – wie in einem Texteditor
  if (term.hasSelection() && state.connected) {
    const plain = !e.ctrlKey && !e.altKey && !e.metaKey;
    const isDelete = plain && (e.key === 'Backspace' || e.key === 'Delete');
    // AltGr meldet Windows als Strg+Alt – damit getippte Zeichen (@, |, ~ …) zählen auch als Tippen
    const isTyping = (plain || e.getModifierState('AltGraph')) && e.key.length === 1;
    const isCut = e.ctrlKey && !e.altKey && !e.shiftKey && key === 'x';
    if (isDelete || isTyping || isCut) {
      const text = term.getSelection();
      if (deleteSelectionInInput()) {
        if (isCut) api.clipboard.write(text);
        return isTyping; // getipptes Zeichen danach normal einfügen
      }
    }
  }
  if (e.ctrlKey && !e.altKey && key === 'c' && term.hasSelection()) {
    api.clipboard.write(term.getSelection());
    term.clearSelection();
    return false;
  }
  if (e.ctrlKey && !e.altKey && (key === 'v')) {
    pasteIntoTerminal();
    e.preventDefault();
    return false;
  }
  if (e.ctrlKey && e.shiftKey && key === 'c') {
    if (term.hasSelection()) api.clipboard.write(term.getSelection());
    return false;
  }
  if (e.ctrlKey && (key === '+' || key === '=' || key === '-' || key === '0')) {
    changeFontSize(key === '-' ? -1 : key === '0' ? 0 : 1);
    return false;
  }
  return true;
});

// ---------------------------------------------------------------------------
// Maus in der Befehlszeile: Klick setzt den Cursor, Markierung lässt sich löschen
// ---------------------------------------------------------------------------

function selectionRange() {
  const pos = term.getSelectionPosition();
  if (!pos) return null;
  // xterm liefert die Spalten 0-basiert, das Ende ist exklusiv
  return { start: { x: pos.start.x, y: pos.start.y }, end: { x: pos.end.x, y: pos.end.y } };
}

function deleteSelectionInInput() {
  const seq = MouseEdit.deleteSelectionSequence(term.buffer.active, term.cols, selectionRange(), term.modes.applicationCursorKeysMode);
  if (!seq) return false;
  term.clearSelection();
  api.ssh.write(seq);
  return true;
}

/** Bildschirmposition -> Zeile/Spalte im Terminal-Puffer */
function cellFromMouse(e) {
  const screen = term.element && term.element.querySelector('.xterm-screen');
  if (!screen) return null;
  const rect = screen.getBoundingClientRect();
  const col = Math.floor(((e.clientX - rect.left) / rect.width) * term.cols);
  const row = Math.floor(((e.clientY - rect.top) / rect.height) * term.rows);
  if (col < 0 || row < 0 || col >= term.cols || row >= term.rows) return null;
  return { col, row: term.buffer.active.viewportY + row };
}

let mouseDownCell = null;
$('#terminal').addEventListener('mousedown', (e) => {
  mouseDownCell = e.button === 0 && e.detail === 1 && !e.shiftKey && !e.ctrlKey && !e.altKey ? cellFromMouse(e) : null;
});
$('#terminal').addEventListener('mouseup', (e) => {
  const down = mouseDownCell;
  mouseDownCell = null;
  if (!down || e.button !== 0 || !state.connected) return;
  if (term.modes.mouseTrackingMode !== 'none') return; // Programm (z. B. htop, mc) nutzt die Maus selbst
  const up = cellFromMouse(e);
  if (!up || up.col !== down.col || up.row !== down.row) return; // gezogen = markieren
  setTimeout(() => {
    if (term.hasSelection()) return;
    const seq = MouseEdit.clickSequence(term.buffer.active, term.cols, up.row, up.col, term.modes.applicationCursorKeysMode);
    if (seq) api.ssh.write(seq);
  }, 0);
});

async function pasteIntoTerminal() {
  if (!state.connected) return;
  const text = await api.clipboard.read();
  if (!text) return;
  if (term.hasSelection()) deleteSelectionInInput(); // markierten Text im Befehl ersetzen
  term.paste(text);
}

$('#terminal-wrap').addEventListener('wheel', (e) => {
  if (e.ctrlKey) {
    e.preventDefault();
    changeFontSize(e.deltaY < 0 ? 1 : -1);
  }
}, { passive: false });

function changeFontSize(delta) {
  const size = delta === 0 ? 15 : Math.min(24, Math.max(11, state.settings.fontSize + delta));
  applySettings({ fontSize: size });
}

// Eingaben im Terminal an den Server senden; beim Drücken von Enter den Befehl merken.
term.onData((data) => {
  if (!state.connected) return;
  if (data.includes('\r') && !data.startsWith('\x1b')) scheduleCapture();
  api.ssh.write(data);
});

// Der Befehl wird erst gelesen, wenn der Server die Eingabe vollständig zurückgeschickt hat
// (erster Zeilenumbruch nach Enter). So fehlt auch bei schnellem Tippen nichts.
// Die Zeile wird über einen Marker verfolgt: Ist der Rückblick voll, verschieben sich die Zeilennummern.
let pendingCapture = null;

function scheduleCapture() {
  const buf = term.buffer.active;
  if (buf.type === 'alternate') return; // z. B. in nano oder htop
  if (pendingCapture) finishCapture();
  const offset = HistoryCapture.logicalLineStart(buf) - (buf.baseY + buf.cursorY);
  pendingCapture = { marker: term.registerMarker(offset), timer: setTimeout(finishCapture, 1500) };
}

function cancelCapture() {
  const p = pendingCapture;
  pendingCapture = null;
  if (!p) return -1;
  clearTimeout(p.timer);
  const line = p.marker ? p.marker.line : -1; // -1: Zeile ist schon aus dem Rückblick gefallen
  if (p.marker) p.marker.dispose();
  return line;
}

function finishCapture() {
  const line = cancelCapture();
  if (line < 0) return;
  const cmd = HistoryCapture.extractCommand(HistoryCapture.logicalLineAt(term.buffer.normal, line));
  if (cmd) addToHistory(cmd);
}

term.onLineFeed(() => {
  if (pendingCapture) finishCapture();
});

let ackBytes = 0;
let ackTimer = null;
function sendAck() {
  ackTimer = null;
  if (ackBytes) api.ssh.ack(ackBytes);
  ackBytes = 0;
}

api.ssh.onData((data) => {
  const len = data.length;
  term.write(data, () => {
    // Dem Hauptprozess melden, dass die Daten angezeigt wurden (gebündelt)
    ackBytes += len;
    if (ackBytes >= 128 * 1024) sendAck();
    else if (!ackTimer) ackTimer = setTimeout(sendAck, 20);
  });
});

api.ssh.onClosed((reason) => {
  if (state.connecting) return; // gehört zu einer alten Verbindung
  const wasConnected = state.connected;
  state.connected = false;
  state.connecting = false;
  updateSessionButtons();
  if (!wasConnected) return;
  showDesktop(false);
  if (reason && reason.error) {
    showOverlay({ kind: 'error', title: reason.error.title, detail: reason.error.detail, actions: closedActions() });
  } else {
    showOverlay({ kind: 'info', title: 'Verbindung beendet', detail: 'Die Sitzung auf dem Server wurde geschlossen.', actions: closedActions() });
  }
});

function closedActions() {
  return [
    { label: 'Erneut verbinden', primary: true, onClick: () => connectTo(state.current) },
    { label: 'Zur Übersicht', onClick: goHome },
  ];
}

// Kontextmenü
const ctxMenu = $('#context-menu');
$('#terminal-wrap').addEventListener('contextmenu', (e) => {
  e.preventDefault();
  ctxMenu.hidden = false;
  const { innerWidth: w, innerHeight: h } = window;
  const rect = ctxMenu.getBoundingClientRect();
  ctxMenu.style.left = Math.min(e.clientX, w - rect.width - 8) + 'px';
  ctxMenu.style.top = Math.min(e.clientY, h - rect.height - 8) + 'px';
  ctxMenu.querySelector('[data-action="copy"]').disabled = !term.hasSelection();
  const canDelete = term.hasSelection() && state.connected &&
    !!MouseEdit.deleteSelectionSequence(term.buffer.active, term.cols, selectionRange(), false);
  ctxMenu.querySelector('[data-action="deleteSelection"]').hidden = !canDelete;
});
document.addEventListener('mousedown', (e) => {
  if (!ctxMenu.hidden && !ctxMenu.contains(e.target)) ctxMenu.hidden = true;
});
ctxMenu.addEventListener('click', (e) => {
  const action = e.target.closest('button') && e.target.closest('button').dataset.action;
  ctxMenu.hidden = true;
  if (action === 'copy' && term.hasSelection()) api.clipboard.write(term.getSelection());
  if (action === 'paste') pasteIntoTerminal();
  if (action === 'selectAll') term.selectAll();
  if (action === 'clear') term.clear();
  if (action === 'interrupt' && state.connected) api.ssh.write('\x03');
  if (action === 'deleteSelection') deleteSelectionInInput();
  term.focus();
});

// ---------------------------------------------------------------------------
// Verbindungsaufbau
// ---------------------------------------------------------------------------

function showOverlay({ kind = 'busy', title, detail = '', actions = [] }) {
  const ov = $('#overlay');
  ov.hidden = false;
  $('#overlay-spinner').hidden = kind !== 'busy';
  const icon = $('#overlay-icon');
  icon.hidden = kind === 'busy';
  icon.className = `overlay-icon ${kind}`;
  icon.innerHTML = kind === 'error' ? ICONS.alert : ICONS.plug;
  $('#overlay-title').textContent = title;
  const det = $('#overlay-detail');
  det.innerHTML = '';
  // Befehle in Fehlermeldungen (z. B. "sudo apt install …") hervorheben und kopierbar machen
  for (const line of String(detail).split('\n')) {
    if (/^(sudo |hostname )/.test(line)) {
      det.append(el('code', { class: 'copyable', 'data-copy': line, title: 'Klicken zum Kopieren' }, line));
    } else if (line) {
      det.append(el('span', {}, line), el('br'));
    }
  }
  const box = $('#overlay-actions');
  box.innerHTML = '';
  for (const a of actions) {
    box.append(el('button', { class: `btn ${a.primary ? 'primary' : 'secondary'}`, onclick: a.onClick }, a.label));
  }
}

function hideOverlay() {
  $('#overlay').hidden = true;
}

async function connectTo(server, extra = {}) {
  if (!server || state.connecting) return;
  showDesktop(false);
  state.current = server;
  state.connecting = true;
  state.connected = false;
  $('#session-name').textContent = server.name;
  $('#session-sub').textContent = `${server.username}@${server.host}`;
  showView('session');
  applyLayoutSettings();
  cancelCapture();
  term.reset();
  showOverlay({
    kind: 'busy',
    title: `Verbinde mit ${server.name} …`,
    detail: `${server.username}@${server.host}`,
    actions: [{ label: 'Abbrechen', onClick: cancelConnect }],
  });
  loadHistory();

  await new Promise((r) => requestAnimationFrame(r));
  fitTerminal();

  const r = await api.ssh.connect({ serverId: server.id, cols: term.cols, rows: term.rows, ...extra });
  if (!r.ok && $('#dlg-hostkey').open) $('#dlg-hostkey').close(); // Server hat beim Warten auf die Antwort aufgelegt
  if (r.aborted || !state.connecting || state.current !== server) return; // abgebrochen
  state.connecting = false;

  if (r.ok) {
    state.connected = true;
    remoteSize = term.cols + 'x' + term.rows; // mit dieser Größe wurde die Sitzung geöffnet
    enableGpuRenderer();
    updateSessionButtons();
    hideOverlay();
    fitTerminal();
    term.focus();
    if (extra.password && extra.rememberPassword) loadServers();
    return;
  }
  updateSessionButtons();

  if (r.needPassword || r.needPassphrase) {
    hideOverlay();
    const answer = await askPassword(server, { passphrase: !!r.needPassphrase, error: r.error });
    if (!answer) {
      goHome();
      return;
    }
    connectTo(server, r.needPassphrase
      ? { passphrase: answer.password }
      : { password: answer.password, rememberPassword: answer.remember });
    return;
  }

  const err = r.error || { title: 'Verbindung fehlgeschlagen', detail: '' };
  showOverlay({
    kind: 'error',
    title: err.title,
    detail: err.detail,
    actions: [
      { label: 'Erneut versuchen', primary: true, onClick: () => connectTo(server) },
      { label: 'Server bearbeiten', onClick: () => { goHome(); openServerDialog(server); } },
      { label: 'Zur Übersicht', onClick: goHome },
    ],
  });
}

function cancelConnect() {
  state.connecting = false;
  api.ssh.disconnect();
  if ($('#dlg-hostkey').open) $('#dlg-hostkey').close();
  goHome();
}

async function goHome() {
  showDesktop(false);
  if (state.connected || state.connecting) {
    state.connecting = false;
    state.connected = false;
    await api.ssh.disconnect();
  }
  hideOverlay();
  showView('home');
  loadServers();
}

$('#btn-back').addEventListener('click', async () => {
  if (state.connected) {
    const ok = await confirmDialog('Verbindung trennen?', 'Um zur Übersicht zu wechseln, wird die Verbindung zum Server getrennt.', 'Trennen');
    if (!ok) return;
  }
  goHome();
});

$('#btn-disconnect').addEventListener('click', () => {
  goHome();
  toast('Verbindung getrennt');
});

function askPassword(server, { passphrase = false, error = null } = {}) {
  const dlg = $('#dlg-password');
  const form = $('#form-password');
  form.reset();
  form.password.type = 'password';
  form.querySelector('[data-reveal]').classList.remove('on');
  $('#pw-title').textContent = passphrase ? 'Schlüssel-Passwort' : 'Passwort eingeben';
  $('#pw-label').textContent = passphrase ? 'Passwort der Schlüsseldatei' : 'Passwort';
  $('#pw-text').textContent = passphrase
    ? 'Die Schlüsseldatei ist mit einem Passwort geschützt.'
    : `Anmelden als ${server.username} auf ${server.name}.`;
  $('#pw-remember-row').hidden = passphrase || !state.info.canEncrypt;
  form.remember.checked = !passphrase && state.info.canEncrypt;
  const errEl = $('#pw-error');
  errEl.hidden = !error;
  if (error) errEl.textContent = error.detail ? `${error.title}: ${error.detail}` : error.title;

  return new Promise((resolve) => {
    let result = null;
    const onSubmit = (e) => {
      e.preventDefault();
      result = { password: form.password.value, remember: form.remember.checked };
      dlg.close();
    };
    const onCancel = () => dlg.close();
    form.addEventListener('submit', onSubmit);
    form.querySelector('[data-cancel]').addEventListener('click', onCancel);
    dlg.addEventListener('close', function handler() {
      dlg.removeEventListener('close', handler);
      form.removeEventListener('submit', onSubmit);
      form.querySelector('[data-cancel]').removeEventListener('click', onCancel);
      resolve(result);
    });
    dlg.showModal();
    setTimeout(() => form.password.focus(), 30);
  });
}

// Fingerabdruck des Servers bestätigen
api.ssh.onHostKey((req) => {
  const dlg = $('#dlg-hostkey');
  const changed = req.changed;
  $('#hk-title').textContent = changed ? 'Achtung: Server hat sich verändert' : 'Erste Verbindung zu diesem Server';
  const badge = $('#hk-badge');
  badge.className = `hk-badge ${changed ? 'danger' : 'info'}`;
  badge.innerHTML = changed ? ICONS.alert : ICONS.shield;
  $('#hk-text').textContent = changed
    ? `Der digitale Fingerabdruck von „${req.serverName}“ ist anders als beim letzten Mal. Das passiert, wenn der Server neu installiert wurde – kann aber auch bedeuten, dass sich jemand als dein Server ausgibt.`
    : `Terminaler kennt „${req.serverName}“ noch nicht. Zur Sicherheit merkt es sich den digitalen Fingerabdruck des Servers und warnt dich, falls er sich jemals ändert.`;
  $('#hk-fp').textContent = req.fingerprint;
  $('#hk-help').textContent = changed
    ? 'Verbinde nur, wenn du sicher bist, dass du den Server neu aufgesetzt hast.'
    : 'Im eigenen Heimnetz kannst du hier in der Regel einfach auf „Vertrauen“ klicken.';
  const trustBtn = $('#hk-trust');
  trustBtn.className = `btn ${changed ? 'danger' : 'primary'}`;
  trustBtn.textContent = changed ? 'Trotzdem verbinden' : 'Vertrauen & verbinden';

  let answered = false;
  const answer = (trust) => {
    if (answered) return;
    answered = true;
    api.ssh.answerHostKey(req.id, trust);
    if (dlg.open) dlg.close();
  };
  trustBtn.onclick = () => answer(true);
  $('#hk-cancel').onclick = () => answer(false);
  dlg.onclose = () => answer(false);
  dlg.showModal();
});

// ---------------------------------------------------------------------------
// Grafischer Desktop
// ---------------------------------------------------------------------------

const INSTALL_DESKTOP = 'sudo apt install -y tigervnc-standalone-server';

const desktopView = window.createDesktopView({
  api,
  target: $('#desktop-screen'),
  onState: renderDesktopState,
});

/** Wechselt zwischen Terminal und Desktop. Beides läuft im Hintergrund weiter. */
function showDesktop(on) {
  if (!on) desktopView.close();
  if (on === desktopShown) return;
  desktopShown = on;
  $('#desktop-wrap').hidden = !on;
  $('.session-main').hidden = on;
  const btn = $('#btn-desktop');
  btn.classList.toggle('active', on);
  btn.querySelector('span').textContent = on ? 'Terminal' : 'Desktop';
  btn.title = on ? 'Zurück zum Terminal (der Desktop läuft weiter)' : 'Grafischen Desktop des Servers anzeigen';
  applyLayoutSettings();
  updateSessionButtons();
  if (on) desktopView.open();
  else if (state.connected) term.focus();
}

$('#btn-desktop').addEventListener('click', () => showDesktop(!desktopShown));

function renderDesktopState({ status, detail }) {
  const toTerminal = { label: 'Zum Terminal', onClick: () => showDesktop(false) };
  const retry = (label) => ({ label, primary: true, onClick: () => desktopView.open() });
  const views = {
    starting: { busy: true, title: 'Desktop wird geöffnet …', text: 'Beim ersten Mal kann das einige Sekunden dauern.', actions: [toTerminal] },
    'missing-vnc': {
      title: 'Einmalige Einrichtung nötig',
      text: 'Auf dem Server fehlt das Programm TigerVNC, das den Desktop überträgt. Klicke auf „Installieren“, '
        + 'gib im Terminal dein Passwort ein (es bleibt beim Tippen unsichtbar) und warte, bis die Installation fertig ist. '
        + 'Klicke danach wieder auf „Desktop“.',
      actions: [{
        label: 'Installieren',
        primary: true,
        onClick: () => { showDesktop(false); sendToTerminal(INSTALL_DESKTOP, true); },
      }, toTerminal],
    },
    'missing-desktop': {
      title: 'Keine grafische Oberfläche gefunden',
      text: 'Auf dem Server ist weder Cinnamon noch MATE oder Xfce installiert.',
      actions: [toTerminal],
    },
    closed: {
      title: 'Desktop wurde geschlossen',
      text: 'Du hast dich im Desktop abgemeldet, oder er wurde auf dem Server beendet.',
      actions: [retry('Neu öffnen'), toTerminal],
    },
    failed: { title: 'Desktop konnte nicht geöffnet werden', text: detail || 'Unbekannter Fehler.', actions: [retry('Erneut versuchen'), toTerminal] },
  };
  const view = views[status];
  $('#desktop-overlay').hidden = !view;
  if (!view) return;
  $('#desktop-spinner').hidden = !view.busy;
  $('#desktop-title').textContent = view.title;
  $('#desktop-detail').textContent = view.text;
  $('#desktop-actions').replaceChildren(...view.actions.map((a) =>
    el('button', { class: `btn ${a.primary ? 'primary' : 'secondary'}`, onclick: a.onClick }, a.label)));
}

// ---------------------------------------------------------------------------
// Verlauf
// ---------------------------------------------------------------------------

async function loadHistory() {
  if (!state.current) return;
  state.history = await api.history.get(state.current.id);
  renderHistory();
}

async function addToHistory(cmd) {
  if (!state.current) return;
  state.history = await api.history.add(state.current.id, cmd);
  renderHistory();
}

const HISTORY_RENDER_LIMIT = 150;

function renderHistory() {
  const q = $('#history-search').value.trim().toLowerCase();
  const target = $('#history-list');
  const list = document.createDocumentFragment();
  const items = state.history.filter((h) => !q || h.cmd.toLowerCase().includes(q));
  $('#history-count').textContent = state.history.length;

  const pinned = items.filter((h) => h.pinned);
  const recent = items.filter((h) => !h.pinned);

  if (!items.length) {
    list.append(el('div', { class: 'history-empty' },
      q ? 'Keine passenden Befehle gefunden.'
        : 'Hier erscheinen alle Befehle, die du eingibst. So musst du nichts zweimal tippen.'));
  }
  if (pinned.length) {
    list.append(el('div', { class: 'history-section fav' }, '★ Favoriten'));
    pinned.forEach((h) => list.append(historyItem(h)));
  }
  if (recent.length) {
    list.append(el('div', { class: 'history-section' }, 'Zuletzt verwendet'));
    recent.slice(0, HISTORY_RENDER_LIMIT).forEach((h) => list.append(historyItem(h)));
    if (recent.length > HISTORY_RENDER_LIMIT) {
      list.append(el('div', { class: 'history-more' },
        `… und ${recent.length - HISTORY_RENDER_LIMIT} ältere Befehle. Nutze die Suche, um sie zu finden.`));
    }
  }
  target.replaceChildren(list);
}

function historyItem(h) {
  const item = el('div', { class: 'history-item' + (h.pinned ? ' pinned' : ''), title: h.cmd },
    el('div', { class: 'hi-main' },
      el('code', {}, h.cmd),
      el('small', {}, timeAgo(h.ts) + (h.count > 1 ? ` · ${h.count}×` : '')),
    ),
    el('div', { class: 'hi-actions' },
      el('button', {
        class: 'icon-btn tiny run', title: 'Sofort ausführen', html: ICONS.play,
        onclick: (e) => { e.stopPropagation(); sendToTerminal(h.cmd, true); },
      }),
      el('button', {
        class: 'icon-btn tiny pin' + (h.pinned ? ' on' : ''), title: h.pinned ? 'Aus Favoriten entfernen' : 'Als Favorit merken', html: ICONS.star,
        onclick: async (e) => {
          e.stopPropagation();
          state.history = await api.history.pin(state.current.id, h.cmd);
          renderHistory();
        },
      }),
      el('button', {
        class: 'icon-btn tiny del', title: 'Aus Verlauf entfernen', html: ICONS.x,
        onclick: async (e) => {
          e.stopPropagation();
          state.history = await api.history.remove(state.current.id, h.cmd);
          renderHistory();
        },
      }),
    ),
  );
  let clickTimer = null;
  item.addEventListener('click', () => {
    clearTimeout(clickTimer);
    clickTimer = setTimeout(() => sendToTerminal(h.cmd, false), 220);
  });
  item.addEventListener('dblclick', () => {
    clearTimeout(clickTimer);
    sendToTerminal(h.cmd, true);
  });
  return item;
}

let historySearchTimer = null;
$('#history-search').addEventListener('input', () => {
  clearTimeout(historySearchTimer);
  historySearchTimer = setTimeout(renderHistory, 60);
});

$('#btn-toggle-history').addEventListener('click', () => {
  applySettings({ showHistory: !state.settings.showHistory });
});

// ---------------------------------------------------------------------------
// Befehle aus dem Verlauf ins Terminal schreiben
// ---------------------------------------------------------------------------

function promptState() {
  const buf = term.buffer.active;
  const alt = buf.type === 'alternate';
  const line = HistoryCapture.currentLine(buf);
  return {
    alt,
    atPrompt: !alt && HistoryCapture.looksLikePrompt(line),
    hasTyped: !alt && !!HistoryCapture.extractCommand(line),
    passwordPrompt: HistoryCapture.looksLikePasswordPrompt(line),
  };
}

/**
 * Schreibt einen Befehl direkt ins Terminal.
 * execute = false: nur hineinschreiben (zum Anpassen, dann Enter drücken)
 * execute = true:  sofort ausführen
 */
function sendToTerminal(cmd, execute) {
  if (!state.connected) {
    toast('Nicht verbunden', 'error');
    return;
  }
  const st = promptState();
  if (st.alt) {
    toast('Im Terminal läuft gerade ein Programm. Bitte erst beenden.', 'error');
    term.focus();
    return;
  }
  const prefix = st.hasTyped ? '\x15' : ''; // halb getippte Zeile zuerst leeren
  if (execute) {
    if (pendingCapture) finishCapture();
    api.ssh.write(prefix + cmd + '\r');
    if (cmd.trim() && !st.passwordPrompt && (st.atPrompt || cmd.trim().length > 1)) addToHistory(cmd);
  } else {
    api.ssh.write(prefix + cmd);
  }
  term.focus();
}

// ---------------------------------------------------------------------------
// Verlauf: Breite per Trennleiste verstellen
// ---------------------------------------------------------------------------

const DEFAULT_HISTORY_WIDTH = 300;
const splitter = $('#history-splitter');

function clampHistoryWidth(w) {
  const max = Math.max(220, Math.min(900, window.innerWidth - 360));
  return Math.round(Math.min(max, Math.max(200, Number(w) || DEFAULT_HISTORY_WIDTH)));
}

function setHistoryWidth(w) {
  document.documentElement.style.setProperty('--history-width', clampHistoryWidth(w) + 'px');
}

splitter.addEventListener('pointerdown', (e) => {
  if (e.button !== 0) return;
  e.preventDefault();
  splitter.setPointerCapture(e.pointerId);
  splitter.classList.add('dragging');
  document.body.classList.add('resizing');
  const startX = e.clientX;
  const startW = $('#history-panel').getBoundingClientRect().width;
  const move = (ev) => setHistoryWidth(startW + (startX - ev.clientX));
  const up = () => {
    splitter.removeEventListener('pointermove', move);
    splitter.removeEventListener('pointerup', up);
    splitter.removeEventListener('pointercancel', up);
    splitter.classList.remove('dragging');
    document.body.classList.remove('resizing');
    applySettings({ historyWidth: Math.round($('#history-panel').getBoundingClientRect().width) });
  };
  splitter.addEventListener('pointermove', move);
  splitter.addEventListener('pointerup', up);
  splitter.addEventListener('pointercancel', up);
});

splitter.addEventListener('dblclick', () => applySettings({ historyWidth: DEFAULT_HISTORY_WIDTH }));
window.addEventListener('resize', () => setHistoryWidth(state.settings.historyWidth));

// ---------------------------------------------------------------------------
// Farbvarianten
// ---------------------------------------------------------------------------

function applyThemes() {
  const root = document.documentElement;
  const app = Themes.appTheme(state.settings.appTheme);
  for (const [k, v] of Object.entries(app.vars)) root.style.setProperty('--' + k, v);
  if (!app.vars.shadow) root.style.removeProperty('--shadow');
  root.style.setProperty('--glow-strength', app.glow || (app.dark ? '16%' : '22%'));
  root.style.colorScheme = app.dark ? 'dark' : 'light';

  const termColors = Themes.resolveTerminal(app.id, state.settings.terminalTheme);
  const termKey = app.id + '/' + Themes.terminalTheme(state.settings.terminalTheme).id;
  if (state.appliedTerminalTheme !== termKey) {
    term.options.theme = { ...termColors };
    state.appliedTerminalTheme = termKey;
  }
  const lightTerm = Themes.luminance(termColors.background) > 0.5;
  root.style.setProperty('--term-bg', termColors.background);
  root.style.setProperty('--term-scroll', lightTerm ? '#0000002a' : '#ffffff1c');
  root.style.setProperty('--term-scroll-hover', lightTerm ? '#00000047' : '#ffffff33');

  if (state.appliedAppTheme !== app.id) {
    state.appliedAppTheme = app.id;
    buildTerminalPicker();
    api.window.setTheme({ dark: app.dark, color: app.vars.bg, symbolColor: app.vars['text-muted'] });
  }
}

const CHECK_ICON = '<svg viewBox="0 0 24 24" class="tc-check"><path d="m5 12 5 5 9-10"/></svg>';

function themeCard(kind, id, name, preview) {
  return el('button', {
    type: 'button',
    class: 'theme-card',
    'data-kind': kind,
    'data-id': id,
    title: name,
    onclick: () => applySettings(kind === 'app' ? { appTheme: id } : { terminalTheme: id }),
  }, preview, el('span', { class: 'tc-label' }, el('span', {}, name), el('span', { html: CHECK_ICON })));
}

function appPreview(v, glow) {
  const line = (color, width) => el('span', { class: 'tp-line', style: `background:${color};width:${width}` });
  const grad = `linear-gradient(120deg,${v.accent},${v['accent-2']})`;
  const card = (color) => el('div', { class: 'tp-card', style: `background:${v['bg-elev']};border:1px solid ${v.border};box-shadow:inset 2px 0 0 ${color}` },
    el('span', { class: 'tp-ico', style: `background:${color}` }),
    el('span', { class: 'tp-line', style: `background:${v['text-muted']}` }),
    el('span', { class: 'tp-btn', style: `background:${grad}` }));
  const bg = glow === '0%' ? v.bg : `radial-gradient(120px 70px at 0% 0%, ${v['glow-2']}40, transparent 70%),` +
    `radial-gradient(120px 70px at 100% 100%, ${v['glow-1']}38, transparent 70%), ${v.bg}`;
  return el('div', { class: 'tp-app', style: `background:${bg}` },
    el('div', { class: 'tp-bar', style: `border-bottom:1px solid ${v.border}` },
      el('i', { style: `background:${v.c1}` }),
      el('i', { style: `background:${v.c2}` }),
      el('i', { style: `background:${v.c3}` })),
    el('div', { class: 'tp-body' },
      el('div', { class: 'tp-main' }, card(v.c1), card(v.c3)),
      el('div', { class: 'tp-side', style: `background:${v['bg-elev']};border:1px solid ${v.border}` },
        line(v['accent-3'], '45%'), line(v['text-muted'], '80%'), line(v['text-faint'], '60%'), line(v.accent, '50%'))));
}

function terminalPreview(t) {
  const c = (text, color, bold) => el(bold ? 'b' : 'span', { style: `color:${color}` }, text);
  const prompt = () => [c('mint@pc', t.brightGreen, true), ':', c('~', t.brightBlue, true), '$ '];
  return el('div', { class: 'tp-term', style: `background:${t.background};color:${t.foreground}` },
    ...prompt(), 'ls', '\n',
    c('Bilder', t.brightBlue, true), '  ', c('start.sh', t.brightGreen, true), '  ', c('fehler.log', t.red), '\n',
    ...prompt(), 'sudo apt update', '\n',
    c('3 Updates verfügbar', t.yellow), '\n',
    ...prompt(), el('span', { class: 'cur', style: `background:${t.cursor}` }));
}

function buildThemePickers() {
  const appGrid = $('#app-theme-grid');
  appGrid.innerHTML = '';
  for (const t of Themes.APP_THEMES) appGrid.append(themeCard('app', t.id, t.name, appPreview(t.vars, t.glow)));
  buildTerminalPicker();
}

/** Terminal-Vorschau neu aufbauen ("Passend zum Design" hängt vom App-Design ab). */
function buildTerminalPicker() {
  const termGrid = $('#term-theme-grid');
  termGrid.innerHTML = '';
  for (const t of Themes.TERMINAL_THEMES) {
    const colors = Themes.resolveTerminal(state.settings.appTheme, t.id);
    termGrid.append(themeCard('term', t.id, t.name, terminalPreview(colors)));
  }
  syncThemeCards();
}

function syncThemeCards() {
  const appId = Themes.appTheme(state.settings.appTheme).id;
  const termId = Themes.terminalTheme(state.settings.terminalTheme).id;
  $$('.theme-card').forEach((card) => {
    card.classList.toggle('active', card.dataset.id === (card.dataset.kind === 'app' ? appId : termId));
  });
}

// ---------------------------------------------------------------------------
// Einstellungen
// ---------------------------------------------------------------------------

async function applySettings(partial) {
  state.settings = await api.settings.set(partial);
  applyLayoutSettings();
  syncSettingsDialog();
}

function applyLayoutSettings() {
  const s = state.settings;
  applyThemes();
  if (term.options.fontSize !== s.fontSize) term.options.fontSize = s.fontSize;
  $('#history-panel').hidden = !s.showHistory || desktopShown;
  $('#history-splitter').hidden = !s.showHistory || desktopShown;
  setHistoryWidth(s.historyWidth);
  $('#btn-toggle-history').classList.toggle('active', !!s.showHistory);
  requestAnimationFrame(fitTerminal);
}

function syncSettingsDialog() {
  const s = state.settings;
  $('#set-font').value = s.fontSize;
  $('#set-font-value').textContent = s.fontSize;
  $('#set-history').checked = !!s.showHistory;
  syncThemeCards();
  $('#set-autoupdate').checked = !!s.autoUpdate;
}

$('#btn-settings').addEventListener('click', () => {
  syncSettingsDialog();
  $('#set-version').textContent = state.info.version;
  renderUpdateStatusInSettings();
  $('#dlg-settings').showModal();
});

$('#set-font').addEventListener('input', (e) => {
  $('#set-font-value').textContent = e.target.value;
  applySettings({ fontSize: Number(e.target.value) });
});
$('#set-history').addEventListener('change', (e) => applySettings({ showHistory: e.target.checked }));
$('#set-autoupdate').addEventListener('change', (e) => applySettings({ autoUpdate: e.target.checked }));

$('#set-clear-history').addEventListener('click', async () => {
  const ok = await confirmDialog('Verlauf löschen?', 'Alle gespeicherten Befehle aller Server werden gelöscht. Favoriten bleiben erhalten.', 'Löschen');
  if (!ok) return;
  await api.history.clear(null);
  await loadHistory();
  toast('Verlauf gelöscht', 'success');
});

// ---------------------------------------------------------------------------
// Updates
// ---------------------------------------------------------------------------

api.update.onStatus(handleUpdateStatus);

function handleUpdateStatus(st) {
  state.updateStatus = st;
  renderUpdateStatusInSettings();
  const banner = $('#update-banner');
  const action = $('#ub-action');
  const progress = $('#ub-progress');

  if (st.state === 'available' && !state.updateDismissed) {
    banner.hidden = false;
    banner.className = 'update-banner';
    $('#ub-title').textContent = `Version ${st.version} ist verfügbar`;
    $('#ub-detail').textContent = state.connected
      ? 'Beim Aktualisieren wird die Verbindung kurz getrennt.'
      : 'Das Update dauert nur einen Moment.';
    progress.hidden = true;
    action.hidden = false;
    action.disabled = false;
    action.textContent = 'Jetzt aktualisieren';
    action.onclick = () => api.update.download();
    $('#ub-dismiss').hidden = false;
  } else if (st.state === 'downloading') {
    banner.hidden = false;
    $('#ub-title').textContent = `Update wird geladen … ${st.percent || 0} %`;
    $('#ub-detail').textContent = '';
    progress.hidden = false;
    $('#ub-progress-bar').style.width = `${st.percent || 0}%`;
    action.hidden = true;
    $('#ub-dismiss').hidden = true;
  } else if (st.state === 'downloaded') {
    banner.hidden = false;
    $('#ub-title').textContent = `Version ${st.version} ist bereit`;
    $('#ub-detail').textContent = 'Terminaler startet zum Installieren kurz neu.';
    progress.hidden = true;
    action.hidden = false;
    action.textContent = 'Neu starten & installieren';
    action.onclick = () => {
      action.disabled = true;
      api.update.install();
    };
    $('#ub-dismiss').hidden = false;
  } else if (st.state === 'error' && banner.hidden === false) {
    $('#ub-title').textContent = 'Update fehlgeschlagen';
    $('#ub-detail').textContent = st.message || '';
    progress.hidden = true;
    action.hidden = false;
    action.textContent = 'Erneut versuchen';
    action.onclick = () => api.update.check();
    $('#ub-dismiss').hidden = false;
  } else if (st.state === 'none') {
    banner.hidden = true; // z. B. nach "Erneut versuchen": es gibt nichts zu aktualisieren
  }

  if (state.manualUpdateCheck) {
    if (st.state === 'none') {
      toast(`Du hast die neueste Version (${state.info.version}).`, 'success');
      state.manualUpdateCheck = false;
    } else if (st.state === 'error' || st.state === 'dev') {
      toast(st.message || 'Update-Suche fehlgeschlagen', 'error', 5000);
      state.manualUpdateCheck = false;
    } else if (st.state === 'available') {
      state.manualUpdateCheck = false;
    }
  }
}

function renderUpdateStatusInSettings() {
  const st = state.updateStatus;
  const elStatus = $('#set-update-status');
  const map = {
    idle: 'Updates kommen direkt von github.com/irondrax/Terminaler.',
    checking: 'Suche nach Updates …',
    none: 'Du hast die neueste Version.',
    available: `Version ${st.version} ist verfügbar.`,
    downloading: `Update wird geladen … ${st.percent || 0} %`,
    downloaded: `Version ${st.version} ist bereit zur Installation.`,
    error: st.message || 'Update-Suche fehlgeschlagen.',
    dev: st.message || 'Entwicklungsversion – keine Updates.',
  };
  elStatus.textContent = map[st.state] || map.idle;
  const btn = $('#set-check-update');
  btn.disabled = st.state === 'checking' || st.state === 'downloading';
  if (st.state === 'available') {
    btn.lastChild.textContent = ' Jetzt aktualisieren';
  } else if (st.state === 'downloaded') {
    btn.lastChild.textContent = ' Neu starten & installieren';
  } else {
    btn.lastChild.textContent = ' Nach Updates suchen';
  }
}

$('#set-check-update').addEventListener('click', () => {
  const st = state.updateStatus.state;
  state.updateDismissed = false;
  if (st === 'available') return api.update.download();
  if (st === 'downloaded') return api.update.install();
  state.manualUpdateCheck = true;
  api.update.check();
});

// Öffnet im normalen Browser (der Hauptprozess leitet https-Links dorthin weiter)
$('#set-github').addEventListener('click', () => window.open('https://github.com/irondrax/Terminaler', '_blank'));

$('#ub-dismiss').addEventListener('click', () => {
  state.updateDismissed = true;
  $('#update-banner').hidden = true;
});

// ---------------------------------------------------------------------------
// Start
// ---------------------------------------------------------------------------

(async function init() {
  const [info, settings] = await Promise.all([api.appInfo(), api.settings.get()]);
  state.info = info;
  if (info.e2e) window.__terminaler = { term }; // Zugriff für automatische Tests
  state.settings = settings;
  buildThemePickers();
  applyLayoutSettings();
  showView('home');
  await loadServers();
  handleUpdateStatus(await api.update.status());
  // Zeitangaben auf den Karten regelmäßig aktualisieren
  setInterval(() => {
    if (!$('#view-home').hidden) renderServers();
  }, 60000);
})();
})();
