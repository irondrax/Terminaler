'use strict';

// SSH-Verbindung (eine Shell-Sitzung) auf Basis von ssh2.
// Diese Datei hat keine Abhängigkeit zu Electron, damit sie auch ohne GUI getestet werden kann.

const net = require('net');
const crypto = require('crypto');
const { Client } = require('ssh2');

/** Fingerabdruck im gleichen Format wie OpenSSH (SHA256:...). */
function fingerprint(keyBuffer) {
  const b64 = crypto.createHash('sha256').update(keyBuffer).digest('base64').replace(/=+$/, '');
  return `SHA256:${b64}`;
}

/** Wandelt technische Fehler in verständliche deutsche Hinweise um. */
function friendlyError(err, ctx = {}) {
  const code = err && (err.code || err.level);
  const msg = String((err && err.message) || err || '');
  const where = ctx.host ? `${ctx.host}${ctx.port && ctx.port !== 22 ? ':' + ctx.port : ''}` : 'den Server';

  if (code === 'ECONNREFUSED') {
    return {
      title: 'Server lehnt die Verbindung ab',
      detail: `Der Rechner ${where} ist erreichbar, aber dort läuft kein SSH-Dienst.\n` +
        'Öffne auf dem Linux-Mint-Server ein Terminal und gib ein:\n' +
        'sudo apt install openssh-server',
    };
  }
  if (code === 'ETIMEDOUT' || code === 'EHOSTUNREACH' || code === 'ENETUNREACH' || code === 'TIMEOUT') {
    return {
      title: 'Server nicht erreichbar',
      detail: `Unter ${where} antwortet niemand.\n` +
        'Prüfe, ob der Server eingeschaltet ist, ob die Adresse stimmt und ob beide Geräte im selben Netzwerk sind.',
    };
  }
  if (code === 'ENOTFOUND' || code === 'EAI_AGAIN') {
    return {
      title: 'Adresse unbekannt',
      detail: `Den Namen „${ctx.host}“ kennt das Netzwerk nicht. Versuche es mit der IP-Adresse (z. B. 192.168.178.20).\n` +
        'Die IP-Adresse findest du auf dem Server mit dem Befehl: hostname -I',
    };
  }
  if (code === 'client-authentication' || /authentication methods failed/i.test(msg)) {
    return {
      title: 'Anmeldung fehlgeschlagen',
      detail: 'Benutzername oder Passwort sind falsch. Achte auf Groß- und Kleinschreibung.',
    };
  }
  if (code === 'HOSTKEY_REJECTED') {
    return { title: 'Verbindung abgebrochen', detail: 'Der Server wurde nicht als vertrauenswürdig bestätigt.' };
  }
  if (/privateKey|parse|passphrase/i.test(msg)) {
    return {
      title: 'Schlüsseldatei kann nicht gelesen werden',
      detail: 'Die Schlüsseldatei ist ungültig oder das Schlüssel-Passwort ist falsch.',
    };
  }
  if (code === 'ABORTED') {
    return { title: 'Abgebrochen', detail: '' };
  }
  if (/keepalive timeout/i.test(msg)) {
    return {
      title: 'Verbindung verloren',
      detail: 'Der Server antwortet nicht mehr. Prüfe, ob dein WLAN verbunden und der Server eingeschaltet ist.\n' +
        'Ein geöffneter Desktop läuft auf dem Server weiter.',
    };
  }
  if (/timed out while waiting for handshake/i.test(msg)) {
    return { title: 'Server antwortet nicht', detail: 'Der Server ist erreichbar, hat die Anmeldung aber nicht rechtzeitig beantwortet.' };
  }
  if (code === 'ECONNRESET') {
    return { title: 'Verbindung unterbrochen', detail: 'Die Verbindung zum Server wurde unerwartet getrennt.' };
  }
  return { title: 'Verbindung fehlgeschlagen', detail: msg || 'Unbekannter Fehler.' };
}

/** Prüft schnell, ob der Port überhaupt erreichbar ist (verständlichere Fehler, kurzer Timeout). */
function probePort(host, port, timeoutMs = 8000) {
  return new Promise((resolve, reject) => {
    const sock = net.connect({ host, port });
    const done = (err) => {
      sock.removeAllListeners();
      sock.destroy();
      if (err) reject(err); else resolve();
    };
    sock.setTimeout(timeoutMs, () => {
      const e = new Error('timeout');
      e.code = 'TIMEOUT';
      done(e);
    });
    sock.once('connect', () => done());
    sock.once('error', (e) => done(e));
  });
}

class SshSession {
  /**
   * @param {object} opts
   * @param {(info:{fingerprint:string, keyType:string}) => Promise<boolean>} opts.verifyHostKey
   * @param {(data:Buffer) => void} opts.onData
   * @param {(reason:{expected:boolean, error?:object}) => void} opts.onClose
   */
  constructor({ verifyHostKey, onData, onClose }) {
    this.verifyHostKey = verifyHostKey;
    this.onData = onData;
    this.onClose = onClose;
    this.client = null;
    this.stream = null;
    this.closedByUser = false;
    this.closed = false;
  }

  /**
   * Baut die Verbindung auf und öffnet eine Shell.
   * @returns {Promise<void>}
   */
  async connect({ host, port = 22, username, password, privateKey, passphrase, cols = 100, rows = 30 }) {
    const ctx = { host, port };
    try {
      await probePort(host, port);
    } catch (err) {
      throw Object.assign(new Error('probe'), { friendly: friendlyError(err, ctx) });
    }
    if (this.closedByUser) {
      throw Object.assign(new Error('Abgebrochen'), { code: 'ABORTED', friendly: friendlyError({ code: 'ABORTED' }, ctx) });
    }

    return new Promise((resolveOnce, rejectOnce) => {
      const client = new Client();
      this.client = client;
      let ready = false; // angemeldet
      let open = false; // Shell geöffnet, Verbindung steht
      let settled = false;
      let hostKeyRejected = false;
      const resolve = () => {
        if (settled) return;
        settled = true;
        open = true;
        resolveOnce();
      };
      const reject = (err) => {
        if (settled) return;
        settled = true;
        rejectOnce(err);
      };

      client.on('keyboard-interactive', (_name, _instr, _lang, prompts, finish) => {
        // Linux Mint fragt das Passwort oft über "keyboard-interactive" ab.
        finish(prompts.map(() => password || ''));
      });

      client.on('ready', () => {
        ready = true;
        // Tastendrücke sofort senden statt sie zu sammeln (Nagle-Algorithmus aus) – spart ~40 ms pro Taste.
        client.setNoDelay(true);
        client.shell({ term: 'xterm-256color', cols, rows }, (err, stream) => {
          if (err) {
            client.end();
            reject(Object.assign(err, { friendly: friendlyError(err, ctx) }));
            return;
          }
          this.stream = stream;
          stream.on('data', (d) => this.onData(d));
          stream.stderr.on('data', (d) => this.onData(d));
          stream.on('close', () => {
            this._finish({ expected: true });
            client.end();
          });
          resolve();
        });
      });

      client.on('error', (err) => {
        if (!open) {
          if (hostKeyRejected) err.code = 'HOSTKEY_REJECTED';
          reject(Object.assign(err, { friendly: friendlyError(err, ctx) }));
        } else {
          this._finish({ expected: false, error: friendlyError(err, ctx) });
        }
      });

      client.on('close', () => {
        if (open) {
          this._finish({ expected: this.closedByUser });
        } else {
          const err = new Error(this.closedByUser ? 'Abgebrochen' : 'Verbindung geschlossen');
          err.code = this.closedByUser ? 'ABORTED' : 'ECONNRESET';
          if (hostKeyRejected) err.code = 'HOSTKEY_REJECTED';
          reject(Object.assign(err, { friendly: friendlyError(err, ctx) }));
        }
      });

      const cfg = {
        host,
        port,
        username,
        tryKeyboard: true,
        // Großzügig, weil der Benutzer beim ersten Verbinden den Fingerabdruck bestätigen muss.
        readyTimeout: 180000,
        // Abgerissene Verbindung (WLAN weg, Server aus) nach gut 30 s bemerken
        keepaliveInterval: 8000,
        keepaliveCountMax: 3,
        hostVerifier: (key, verify) => {
          const keyType = readKeyType(key);
          Promise.resolve(this.verifyHostKey({ fingerprint: fingerprint(key), keyType }))
            .then((ok) => {
              if (!ok) hostKeyRejected = true;
              verify(!!ok);
            })
            .catch(() => {
              hostKeyRejected = true;
              verify(false);
            });
        },
      };
      if (privateKey) {
        cfg.privateKey = privateKey;
        if (passphrase) cfg.passphrase = passphrase;
      }
      if (password) cfg.password = password;

      try {
        client.connect(cfg);
      } catch (err) {
        reject(Object.assign(err, { friendly: friendlyError(err, ctx) }));
      }
    });
  }

  write(data) {
    if (this.stream && !this.closed) this.stream.write(data);
  }

  /** Führt einen Befehl neben der Shell aus (eigener Kanal) und liefert dessen Ausgabe. */
  run(command, input = '', timeoutMs = 60000) {
    return new Promise((resolve, reject) => {
      if (!this.client || this.closed) { reject(new Error('Nicht verbunden')); return; }
      this.client.exec(command, (err, stream) => {
        if (err) { reject(err); return; }
        const out = [];
        const timer = setTimeout(() => {
          stream.close();
          reject(new Error('Der Server antwortet nicht.'));
        }, timeoutMs);
        stream.on('data', (d) => out.push(d));
        stream.stderr.resume();
        stream.on('close', () => {
          clearTimeout(timer);
          resolve(Buffer.concat(out).toString('utf8'));
        });
        stream.end(input);
      });
    });
  }

  /** Verbindet sich durch SSH mit einem Unix-Socket auf dem Server. */
  openSocket(socketPath) {
    return new Promise((resolve, reject) => {
      if (!this.client || this.closed) { reject(new Error('Nicht verbunden')); return; }
      this.client.openssh_forwardOutStreamLocal(socketPath, (err, stream) => (err ? reject(err) : resolve(stream)));
    });
  }

  /** Server-Ausgabe kurz anhalten/fortsetzen (Gegendruck, wenn die Anzeige nicht hinterherkommt). */
  pause() {
    if (this.stream && !this.closed) this.stream.pause();
  }

  resume() {
    if (this.stream && !this.closed) this.stream.resume();
  }

  resize(cols, rows) {
    if (this.stream && !this.closed && cols > 0 && rows > 0) {
      this.stream.setWindow(rows, cols, 0, 0);
    }
  }

  disconnect() {
    this.closedByUser = true;
    try {
      if (this.stream) this.stream.end();
    } catch (_) { /* egal */ }
    try {
      if (this.client) this.client.end();
    } catch (_) { /* egal */ }
    this._finish({ expected: true });
  }

  _finish(reason) {
    if (this.closed) return;
    this.closed = true;
    try { this.onClose(reason); } catch (_) { /* egal */ }
  }
}

/** Liest den Schlüsseltyp (z. B. ssh-ed25519) aus dem SSH-Wire-Format. */
function readKeyType(key) {
  try {
    const len = key.readUInt32BE(0);
    return key.slice(4, 4 + len).toString('ascii');
  } catch (_) {
    return 'unbekannt';
  }
}

module.exports = { SshSession, fingerprint, friendlyError, probePort };
