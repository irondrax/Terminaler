'use strict';

// Anzeige des Server-Desktops (noVNC). Die Bilddaten kommen durch die bestehende SSH-Verbindung.

window.createDesktopView = function createDesktopView({ api, target, onState }) {
  let rfb = null;
  let channel = null;
  let run = 0; // jeder Öffnen/Schließen-Vorgang bekommt eine Nummer; veraltete Antworten werden verworfen
  let lastClipboard = null;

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
    onState({ status: 'starting' });
    const rect = target.getBoundingClientRect();
    // Anzeige-Bibliothek erst laden, wenn sie gebraucht wird
    const [{ default: RFB }, result] = await Promise.all([
      import('../../node_modules/@novnc/novnc/core/rfb.js'),
      api.desktop.open(rect.width, rect.height),
    ]).catch((err) => [{}, { status: 'failed', detail: String(err.message || err) }]);
    if (mine !== run) return;
    if (result.status !== 'ready' && result.status !== 'started') {
      onState(result);
      return;
    }

    channel = makeChannel();
    const view = new RFB(target, channel, { shared: true });
    rfb = view;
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
