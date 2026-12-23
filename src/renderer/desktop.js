'use strict';

// Anzeige des Server-Desktops (noVNC). Die Bilddaten kommen durch die bestehende SSH-Verbindung.

window.createDesktopView = function createDesktopView({ api, target, onState }) {
  let rfb = null;
  let channel = null;
  let run = 0; // jeder Öffnen/Schließen-Vorgang bekommt eine Nummer; veraltete Antworten werden verworfen
  let lastClipboard = null;
  let ratio = 1; // Anzeige-Vergrößerung von Windows (1.25 = 125 %)

  /**
   * Größe des Desktops in echten Bildschirmpixeln. Die Fläche wird dabei genau auf das Pixelraster gelegt:
   * Bei 125 % liegt ein Rand von 11 px sonst auf 13,75 echten Pixeln, und das Bild würde verwischt.
   */
  function fit() {
    ratio = window.devicePixelRatio || 1;
    const r = target.parentElement.getBoundingClientRect();
    // Echte Rahmenbreite; clientLeft wäre gerundet (bei 150 % ist ein 1-px-Rahmen nur 0,67 px breit)
    const b = parseFloat(getComputedStyle(target.parentElement).borderLeftWidth) || 0;
    const snap = (from, length) => {
      const start = Math.ceil((from + b) * ratio - 0.01);
      const end = Math.floor((from + length - b) * ratio + 0.01);
      return { offset: start / ratio - from - b, pixels: Math.max(0, end - start) };
    };
    const x = snap(r.left, r.width);
    const y = snap(r.top, r.height);
    target.style.left = `${x.offset}px`;
    target.style.top = `${y.offset}px`;
    target.style.width = `${x.pixels / ratio}px`;
    target.style.height = `${y.pixels / ratio}px`;
    return { width: x.pixels, height: y.pixels, ratio };
  }

  // Fenstergröße geändert oder Fenster auf einen Monitor mit anderer Vergrößerung gezogen
  function refit() {
    if (!rfb) return;
    const before = ratio;
    const size = fit();
    rfb._updateScale();
    rfb._requestRemoteResize();
    if (size.ratio !== before) api.desktop.rescale(size);
  }
  new ResizeObserver(refit).observe(target.parentElement);
  window.addEventListener('resize', refit);
  // Zieht man das Fenster auf einen Monitor mit anderer Vergrößerung, bleibt die Fenstergröße gleich – kein 'resize'.
  (function watchRatio() {
    window.matchMedia(`(resolution: ${window.devicePixelRatio}dppx)`).addEventListener('change', () => {
      refit();
      watchRatio();
    }, { once: true });
  })();

  api.desktop.onData((data) => {
    if (channel && channel.onmessage) channel.onmessage({ data });
  });
  api.desktop.onClosed(() => {
    if (!channel || !channel.onclose) return;
    channel.readyState = 'closed';
    channel.onclose({ code: 1000, reason: '', wasClean: true });
  });

  /** Verhält sich für noVNC wie ein WebSocket, schickt die Daten aber über den Hauptprozess durch SSH. */
  function makeChannel() {
    return {
      binaryType: 'arraybuffer',
      protocol: '',
      readyState: 'open',
      onopen: null,
      onmessage: null,
      onerror: null,
      onclose: null,
      send(data) { api.desktop.write(data.slice()); },
      close() {
        if (this.readyState === 'closed') return;
        this.readyState = 'closed';
        api.desktop.close();
        // Wie bei einem echten WebSocket erst danach melden – noVNC wartet sonst vergeblich auf das Ende
        setTimeout(() => { if (this.onclose) this.onclose({ code: 1000, reason: '', wasClean: true }); }, 0);
      },
    };
  }

  // Text, der unter Windows kopiert wurde, auch im Desktop einfügbar machen
  async function pushClipboard() {
    if (!rfb) return;
    const text = await api.clipboard.read();
    if (!rfb || !text || text === lastClipboard) return;
    lastClipboard = text;
    rfb.clipboardPasteFrom(text);
  }
  window.addEventListener('focus', pushClipboard);

  async function open() {
    close();
    const mine = ++run;
    lastClipboard = null; // der Desktop kann neu gestartet sein und kennt den kopierten Text dann nicht mehr
    onState({ status: 'starting' });
    const size = fit();
    // Anzeige-Bibliothek erst laden, wenn sie gebraucht wird
    const [{ default: RFB }, result] = await Promise.all([
      import('../../node_modules/@novnc/novnc/core/rfb.js'),
      api.desktop.open(size),
    ]).catch((err) => [{}, { status: 'failed', detail: String(err.message || err) }]);
    if (mine !== run) return;
    if (result.status !== 'ready' && result.status !== 'started') {
      onState(result);
      return;
    }

    channel = makeChannel();
    const view = new RFB(target, channel, { shared: true });
    rfb = view;
    // noVNC rechnet nur in Windows-Einheiten und ließe das Bild bei 125/150 % aufziehen. Deshalb hier: volle
    // Pixelzahl anfordern und 1:1 anzeigen. Das nutzt Interna von noVNC, die Version ist darum fest eingestellt.
    view._screenSize = () => { const s = fit(); return { w: s.width, h: s.height }; };
    view._updateScale = () => { view._display.scale = 1 / ratio; };
    view._updateScale();
    view.resizeSession = true; // Desktop passt sich der Fenstergröße an
    view.scaleViewport = false;
    view.background = 'transparent';
    view.qualityLevel = 8; // im Heimnetz ist Bandbreite da: scharfes Bild, wenig Rechenaufwand
    view.compressionLevel = 1;
    view.addEventListener('connect', () => {
      if (mine !== run) return;
      onState({ status: 'connected' });
      view.focus();
      pushClipboard();
    });
    view.addEventListener('disconnect', () => {
      if (mine !== run) return;
      rfb = null;
      channel = null;
      onState({ status: 'closed' });
    });
    view.addEventListener('clipboard', (e) => {
      lastClipboard = e.detail.text;
      api.clipboard.write(e.detail.text);
    });
    api.desktop.attach(); // ab jetzt Daten schicken
  }

  /** Trennt nur die Anzeige; der Desktop läuft auf dem Server weiter. */
  function close() {
    run++;
    const old = rfb;
    rfb = null;
    if (old) old.disconnect();
    channel = null;
    target.replaceChildren();
  }

  return {
    open,
    close,
    focus: () => rfb && rfb.focus(),
    isOpen: () => !!rfb,
  };
};
