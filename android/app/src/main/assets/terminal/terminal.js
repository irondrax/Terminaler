'use strict';

/* global Terminal, FitAddon, HistoryCapture, Themes */

// Terminal von Terminaler Mobile. Die App steuert es über window.T,
// Rückmeldungen gehen über die Brücke window.Android an die App.

(() => {
  const bridge = window.Android || {
    send() {}, sendBinary() {}, ack() {}, resize() {}, ready() {}, tap() {}, longPress() {}, command() {}, promptState() {}, fontSize() {},
  };

  const MIN_FONT = 8;
  const MAX_FONT = 26;

  let fontSize = 13;
  let term = null;
  let fit = null;
  let replaying = 0;

  function start() {
    term = new Terminal({
      fontFamily: '"JetBrains Mono", monospace',
      fontSize,
      lineHeight: 1.12,
      scrollback: 5000,
      cursorBlink: false,
      cursorStyle: 'block',
      cursorInactiveStyle: 'block',
      allowProposedApi: true,
      theme: Themes.resolveTerminal('nachtblau', 'auto'),
    });
    fit = new FitAddon.FitAddon();
    term.loadAddon(fit);
    term.open(document.getElementById('terminal'));

    // Eingaben kommen über die Befehlszeile der App – die Bildschirmtastatur soll hier nie aufgehen.
    if (term.textarea) {
      term.textarea.setAttribute('inputmode', 'none');
      term.textarea.readOnly = true;
      term.textarea.addEventListener('focus', () => term.textarea.blur());
    }

    // Antworten des Terminals (z. B. auf Abfragen der Cursorposition) gehen an den Server.
    // Beim Nachzeichnen alter Ausgabe wurden die Abfragen schon beantwortet: nicht noch einmal senden.
    term.onData((data) => { if (!replaying) bridge.send(data); });
    term.onBinary((data) => { if (!replaying) bridge.sendBinary(btoa(data)); });
    term.onResize(({ cols, rows }) => bridge.resize(cols, rows));

    new ResizeObserver(() => scheduleFit()).observe(document.getElementById('terminal'));
    setupTouch();
    doFit();
    showCursor();
    bridge.ready(term.cols, term.rows);
  }

  /** xterm.js zeigt den Cursor erst nach dem ersten Fokus – einmal kurz fokussieren (die Tastatur bleibt zu). */
  function showCursor() {
    try {
      term.focus();
      term.blur();
    } catch (_) { /* egal */ }
  }

  // ---------------------------------------------------------------------------
  // Größe
  // ---------------------------------------------------------------------------

  let fitTimer = null;
  function scheduleFit() {
    clearTimeout(fitTimer);
    fitTimer = setTimeout(doFit, 60);
  }

  function doFit() {
    if (!term) return;
    // Solange das Terminal noch keine echte Höhe hat (z. B. beim Aufbau der Ansicht), nicht verkleinern.
    if (document.getElementById('terminal').clientHeight < 40) return;
    const atBottom = term.buffer.active.viewportY >= term.buffer.active.baseY;
    try { fit.fit(); } catch (_) { /* egal */ }
    if (atBottom) term.scrollToBottom();
  }

  function setFontSize(size, notify) {
    const s = Math.max(MIN_FONT, Math.min(MAX_FONT, Math.round(size)));
    if (s === fontSize) return;
    fontSize = s;
    if (!term) return;
    term.options.fontSize = s;
    scheduleFit();
    if (notify) bridge.fontSize(s);
  }

  function cellHeight() {
    const el = document.getElementById('terminal');
    return Math.max(8, el.clientHeight / Math.max(1, term.rows));
  }

  // ---------------------------------------------------------------------------
  // Touch: Wischen = scrollen, Tippen = Tastatur, langes Drücken = Text kopieren, zwei Finger = Schriftgröße
  // ---------------------------------------------------------------------------

  function setupTouch() {
    const el = document.body;
    let touch = null;
    let pinch = null;
    let longTimer = null;
    let momentum = null;

    const stopMomentum = () => {
      if (momentum) cancelAnimationFrame(momentum);
      momentum = null;
    };

    const dist = (e) => Math.hypot(
      e.touches[0].clientX - e.touches[1].clientX,
      e.touches[0].clientY - e.touches[1].clientY,
    );

    el.addEventListener('touchstart', (e) => {
      e.preventDefault();
      e.stopPropagation();
      stopMomentum();
      clearTimeout(longTimer);
      if (e.touches.length >= 2) {
        touch = null;
        pinch = { d0: dist(e), size0: fontSize };
        return;
      }
      const t = e.touches[0];
      touch = { x0: t.clientX, y0: t.clientY, y: t.clientY, t0: Date.now(), last: Date.now(), moved: false, long: false, acc: 0, v: 0 };
      longTimer = setTimeout(() => {
        if (touch && !touch.moved) {
          touch.long = true;
          bridge.longPress();
        }
      }, 550);
    }, { capture: true, passive: false });

    el.addEventListener('touchmove', (e) => {
      e.preventDefault();
      e.stopPropagation();
      if (pinch && e.touches.length >= 2) {
        setFontSize(pinch.size0 * (dist(e) / pinch.d0), false);
        return;
      }
      if (!touch) return;
      const t = e.touches[0];
      if (!touch.moved && Math.hypot(t.clientX - touch.x0, t.clientY - touch.y0) > 10) {
        touch.moved = true;
        clearTimeout(longTimer);
      }
      if (!touch.moved) return;
      const dy = t.clientY - touch.y;
      const now = Date.now();
      const dt = Math.max(1, now - touch.last);
      touch.v = 0.8 * (dy / dt) + 0.2 * touch.v;
      touch.last = now;
      touch.y = t.clientY;
      touch.acc += dy;
      const h = cellHeight();
      const lines = Math.trunc(touch.acc / h);
      if (lines !== 0) {
        touch.acc -= lines * h;
        scrollBy(-lines);
      }
    }, { capture: true, passive: false });

    const end = (e) => {
      e.preventDefault();
      e.stopPropagation();
      clearTimeout(longTimer);
      if (pinch) {
        if (e.touches.length === 0) {
          pinch = null;
          bridge.fontSize(fontSize);
        }
        return;
      }
      if (!touch) return;
      const tc = touch;
      touch = null;
      if (!tc.moved && !tc.long && Date.now() - tc.t0 < 450) {
        bridge.tap();
        return;
      }
      // Ausrollen nach schnellem Wischen (nur im normalen Terminal, nicht in Programmen wie nano)
      if (tc.moved && Math.abs(tc.v) > 0.3 && term.buffer.active.type !== 'alternate') {
        let v = tc.v * 16; // Pixel pro Bild
        let acc = 0;
        const h = cellHeight();
        const step = () => {
          v *= 0.94;
          acc += v;
          const lines = Math.trunc(acc / h);
          if (lines !== 0) {
            acc -= lines * h;
            scrollBy(-lines);
          }
          momentum = Math.abs(v) > 0.5 ? requestAnimationFrame(step) : null;
        };
        momentum = requestAnimationFrame(step);
      }
    };
    el.addEventListener('touchend', end, { capture: true, passive: false });
    // Vom System abgebrochen (z. B. Zurück-Geste): kein Tippen, die Tastatur soll nicht aufgehen.
    el.addEventListener('touchcancel', (e) => { touch = null; end(e); }, { capture: true, passive: false });
  }

  /** Positive Zahl = nach unten. In Programmen wie less oder nano werden Pfeiltasten gesendet. */
  function scrollBy(lines) {
    if (term.buffer.active.type === 'alternate') {
      const app = term.modes.applicationCursorKeysMode;
      const key = lines < 0 ? (app ? '\x1bOA' : '\x1b[A') : (app ? '\x1bOB' : '\x1b[B');
      bridge.send(key.repeat(Math.min(Math.abs(lines), 5)));
    } else {
      term.scrollLines(lines);
    }
  }

  // ---------------------------------------------------------------------------
  // Zustand der Eingabezeile (Prompt, Passwortabfrage, Vollbildprogramm)
  // ---------------------------------------------------------------------------

  let lastState = '';
  let stateQueued = false;

  function queueState() {
    if (stateQueued) return;
    stateQueued = true;
    requestAnimationFrame(() => {
      stateQueued = false;
      pushState();
    });
  }

  function pushState() {
    const buf = term.buffer.active;
    const alt = buf.type === 'alternate';
    const line = HistoryCapture.currentLine(buf);
    const s = JSON.stringify({
      alt,
      atPrompt: !alt && HistoryCapture.looksLikePrompt(line),
      typed: !alt && !!HistoryCapture.extractCommand(line),
      password: !alt && HistoryCapture.looksLikePasswordPrompt(line),
      // Abfrage für einen anderen Rechner oder Dienst: dort gehört das Server-Passwort nicht hin.
      foreign: /@|:\/\//.test(line),
      app: !!term.modes.applicationCursorKeysMode,
    });
    if (s !== lastState) {
      lastState = s;
      bridge.promptState(s);
    }
  }

  // ---------------------------------------------------------------------------
  // Befehl für den Verlauf erkennen (wie in der Desktop-Version)
  // Der Befehl wird erst gelesen, wenn der Server die Eingabe vollständig zurückgeschickt hat.
  // ---------------------------------------------------------------------------

  let pendingCapture = null;

  /**
   * text = null: den Befehl nach Enter aus der Prompt-Zeile lesen.
   * Sonst: text merken, sobald er als Echo in genau dieser Zeile erscheint.
   */
  function scheduleCapture(text) {
    const buf = term.buffer.active;
    if (buf.type === 'alternate') return;
    if (pendingCapture) finishCapture();
    // Ein Marker wandert mit, wenn alte Zeilen aus dem vollen Puffer fallen – eine feste Zeilennummer nicht.
    const marker = term.registerMarker(HistoryCapture.logicalLineStart(buf) - (buf.baseY + buf.cursorY));
    if (!marker) return;
    pendingCapture = { marker, text, before: HistoryCapture.currentLine(buf).trimEnd(), timer: setTimeout(finishCapture, text ? 3000 : 1500) };
  }

  function dropCapture() {
    if (!pendingCapture) return null;
    const p = pendingCapture;
    pendingCapture = null;
    clearTimeout(p.timer);
    p.line = p.marker.line >= 0 ? HistoryCapture.logicalLineAt(term.buffer.normal, p.marker.line) : '';
    p.marker.dispose();
    return p;
  }

  function isEcho(p, line) {
    return line.startsWith(p.before) && line.slice(p.before.length).trim() === p.text;
  }

  function finishCapture() {
    const p = dropCapture();
    if (!p) return;
    if (p.text) {
      if (isEcho(p, p.line)) bridge.command(p.text);
      return;
    }
    const cmd = HistoryCapture.extractCommand(p.line);
    if (cmd) bridge.command(cmd);
  }

  function afterWrite() {
    queueState();
    if (!pendingCapture) return;
    const buf = term.buffer.active;
    if (buf.type === 'alternate' || HistoryCapture.logicalLineStart(buf) !== pendingCapture.marker.line) finishCapture();
  }

  // ---------------------------------------------------------------------------
  // Schnittstelle für die App
  // ---------------------------------------------------------------------------

  function decode(b64) {
    const bin = atob(b64);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  }

  window.T = {
    write(b64) {
      if (!term) return;
      const data = decode(b64);
      // Rückmeldung nach der Verarbeitung: Die App bremst den Server, wenn das Terminal nicht nachkommt.
      term.write(data, () => { bridge.ack(data.length); afterWrite(); });
    },
    /** Bereits gezeigte Ausgabe nachzeichnen, ohne dass alte Abfragen erneut beantwortet werden. */
    replay(b64) {
      if (!term) return;
      replaying++;
      term.write(decode(b64), () => { replaying--; afterWrite(); });
    },
    reset() {
      if (!term) return;
      dropCapture();
      term.reset();
      showCursor();
      lastState = '';
      queueState();
    },
    setTheme(appId, termId) {
      const t = Themes.resolveTerminal(appId, termId);
      document.documentElement.style.setProperty('--term-bg', t.background);
      if (term) term.options.theme = t;
    },
    setFontSize(size) {
      setFontSize(size, false);
    },
    /** Vor dem Senden von Enter aufrufen: merkt sich den Befehl, sobald der Server ihn bestätigt hat. */
    captureEnter() {
      if (term) scheduleCapture(null);
    },
    /**
     * Vor dem Senden eines Befehls aus der Befehlszeile aufrufen. Er kommt nur in den Verlauf, wenn ein
     * Shell-Prompt zu sehen ist oder der Server ihn sichtbar zurückschickt – verdeckte Eingaben also nie.
     */
    captureText(text) {
      if (!term || !text.trim()) return;
      const buf = term.buffer.active;
      if (buf.type !== 'alternate' && HistoryCapture.looksLikePrompt(HistoryCapture.currentLine(buf))) bridge.command(text);
      else if (text.trim().length > 1) scheduleCapture(text.trim());
    },
    scrollToBottom() {
      if (term) term.scrollToBottom();
    },
    /** Gebündelt: Beim Ein-/Ausblenden der Tastatur ändert sich die Größe in vielen kleinen Schritten. */
    fit() {
      scheduleFit();
    },
    /** Text des Terminals (für "Text kopieren"). */
    text(maxLines) {
      if (!term) return '';
      const buf = term.buffer.active;
      const from = Math.max(0, buf.length - (maxLines || 2000));
      const lines = [];
      for (let y = from; y < buf.length; y++) {
        const line = buf.getLine(y);
        if (!line) continue;
        const text = line.translateToString(true);
        if (line.isWrapped && lines.length) lines[lines.length - 1] += text;
        else lines.push(text);
      }
      while (lines.length && !lines[lines.length - 1].trim()) lines.pop();
      return lines.join('\n');
    },
  };

  const params = new URLSearchParams(location.search);
  fontSize = Math.max(MIN_FONT, Math.min(MAX_FONT, parseInt(params.get('fontSize'), 10) || 13));
  const appTheme = params.get('appTheme') || 'nachtblau';
  const termTheme = params.get('termTheme') || 'auto';

  const fontsReady = document.fonts && document.fonts.load
    ? Promise.all([
      document.fonts.load(`${fontSize}px "JetBrains Mono"`),
      document.fonts.load(`bold ${fontSize}px "JetBrains Mono"`),
    ]).catch(() => {})
    : Promise.resolve();

  fontsReady.then(() => {
    start();
    window.T.setTheme(appTheme, termTheme);
  });
})();
