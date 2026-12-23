'use strict';

// Einfache JSON-Datenablage (Server, Verlauf, bekannte Server-Fingerabdrücke, Einstellungen).
// Passwörter werden über die übergebene Verschlüsselung (unter Windows: DPAPI via safeStorage) geschützt.

const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const MAX_HISTORY = 500;

const DEFAULTS = () => ({
  version: 1,
  servers: [],
  history: {},
  knownHosts: {},
  settings: {
    fontSize: 15,
    autoUpdate: true,
    showHistory: true,
    historyWidth: 300,
    appTheme: 'nachtblau',
    terminalTheme: 'auto',
  },
});

class Store {
  /**
   * @param {string} filePath
   * @param {{available:()=>boolean, encrypt:(s:string)=>string, decrypt:(s:string)=>string}} cipher
   */
  /**
   * @param {object} [options]
   * @param {number} [options.saveDelay=0] Millisekunden, um mehrere Änderungen zu einem Schreibvorgang zu bündeln.
   *   0 = sofort und synchron speichern. Bei > 0 wird im Hintergrund geschrieben, ohne die App zu blockieren.
   */
  constructor(filePath, cipher, { saveDelay = 0 } = {}) {
    this.filePath = filePath;
    this.cipher = cipher;
    this.saveDelay = saveDelay;
    this.dirty = false;
    this.timer = null;
    this.writing = null;
    this.generation = 0; // steigt bei jedem sofortigen Speichern (flushSync)
    this.data = this._load();
  }

  _load() {
    try {
      const raw = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
      const def = DEFAULTS();
      return {
        ...def,
        ...raw,
        settings: Object.fromEntries(Object.keys(def.settings).map((k) => [k, (raw.settings || {})[k] ?? def.settings[k]])),
        history: raw.history || {},
        knownHosts: raw.knownHosts || {},
        servers: Array.isArray(raw.servers) ? raw.servers : [],
      };
    } catch (err) {
      if (err && err.code !== 'ENOENT') {
        // Datei vorhanden, aber unlesbar: sichern statt beim nächsten Speichern zu überschreiben
        try {
          fs.renameSync(this.filePath, `${this.filePath}.defekt-${Date.now()}`);
        } catch (_) { /* nichts zu sichern */ }
      }
      return DEFAULTS();
    }
  }

  _save() {
    if (!this.saveDelay) {
      this.dirty = true;
      this.flushSync();
      return;
    }
    this.dirty = true;
    if (!this.timer) this.timer = setTimeout(() => this._flushAsync(), this.saveDelay);
  }

  async _flushAsync() {
    this.timer = null;
    if (this.writing) {
      // Ein Schreibvorgang läuft noch – danach erneut speichern.
      await this.writing;
      if (this.dirty && !this.timer) this.timer = setTimeout(() => this._flushAsync(), 0);
      return;
    }
    if (!this.dirty) return;
    this.dirty = false;
    const json = JSON.stringify(this.data);
    const tmp = this.filePath + '.tmp';
    const generation = this.generation;
    this.writing = (async () => {
      try {
        await fs.promises.mkdir(path.dirname(this.filePath), { recursive: true });
        await fs.promises.writeFile(tmp, json, 'utf8');
        // Wurde inzwischen sofort gespeichert (z. B. beim Beenden), sind diese Daten veraltet.
        if (generation !== this.generation) {
          await fs.promises.unlink(tmp).catch(() => {});
          return;
        }
        // Synchron, damit zwischen Prüfung und Umbenennen nichts dazwischenkommen kann
        fs.renameSync(tmp, this.filePath);
      } catch (_) {
        this.dirty = true; // beim nächsten Mal erneut versuchen
      }
    })();
    await this.writing;
    this.writing = null;
  }

  /** Alles sofort speichern (z. B. beim Beenden der App). */
  flushSync() {
    if (this.timer) {
      clearTimeout(this.timer);
      this.timer = null;
    }
    // Auch speichern, wenn gerade ein Hintergrund-Vorgang läuft: Beim Beenden würde er nicht mehr fertig.
    if (!this.dirty && !this.writing) return;
    this.dirty = false;
    this.generation++;
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    const tmp = this.filePath + '.sync.tmp';
    fs.writeFileSync(tmp, JSON.stringify(this.data), 'utf8');
    fs.renameSync(tmp, this.filePath);
  }

  // ---------- Server ----------

  /** Serverliste ohne Geheimnisse (für die Oberfläche). */
  listServers() {
    return this.data.servers.map((s) => this._publicServer(s));
  }

  _publicServer(s) {
    const { secret, ...rest } = s;
    return { ...rest, hasSavedPassword: !!secret };
  }

  getServer(id) {
    return this.data.servers.find((s) => s.id === id) || null;
  }

  /**
   * Speichert/aktualisiert einen Server.
   * input.password: undefined = unverändert lassen, '' = gespeichertes Passwort löschen, sonst neu speichern.
   */
  saveServer(input) {
    const clean = {
      name: String(input.name || '').trim(),
      host: String(input.host || '').trim(),
      port: Math.min(65535, Math.max(1, parseInt(input.port, 10) || 22)),
      username: String(input.username || '').trim(),
      authType: input.authType === 'key' ? 'key' : 'password',
      keyPath: input.authType === 'key' ? String(input.keyPath || '') : '',
    };
    if (!clean.host) throw new Error('Bitte gib die Adresse des Servers ein.');
    if (!clean.username) throw new Error('Bitte gib deinen Benutzernamen ein.');
    if (clean.authType === 'key' && !clean.keyPath) throw new Error('Bitte wähle eine Schlüsseldatei aus.');
    if (!clean.name) clean.name = clean.host;

    let server = input.id ? this.getServer(input.id) : null;
    if (!server) {
      server = { id: crypto.randomUUID(), createdAt: Date.now() };
      this.data.servers.push(server);
    }
    Object.assign(server, clean);

    if (input.password !== undefined) {
      if (input.password && input.rememberPassword !== false) {
        this.setServerSecret(server.id, input.password, false);
      } else {
        delete server.secret;
      }
    }
    this._save();
    return this._publicServer(server);
  }

  setServerSecret(id, password, save = true) {
    const server = this.getServer(id);
    if (!server) return;
    if (!password) {
      delete server.secret;
    } else if (this.cipher.available()) {
      server.secret = this.cipher.encrypt(password);
    } else {
      // Ohne sichere Verschlüsselung speichern wir lieber gar nichts.
      delete server.secret;
    }
    if (save) this._save();
  }

  getServerSecret(id) {
    const server = this.getServer(id);
    if (!server || !server.secret) return null;
    try {
      return this.cipher.decrypt(server.secret);
    } catch (_) {
      return null;
    }
  }

  deleteServer(id) {
    this.data.servers = this.data.servers.filter((s) => s.id !== id);
    delete this.data.history[id];
    this._save();
  }

  touchServer(id) {
    const server = this.getServer(id);
    if (server) {
      server.lastUsed = Date.now();
      this._save();
    }
  }

  // ---------- Verlauf ----------

  getHistory(serverId) {
    return (this.data.history[serverId] || []).slice();
  }

  addHistory(serverId, cmd) {
    const text = String(cmd || '').replace(/[\r\n]+/g, ' ').trim();
    if (!text || text.length > 2000) return this.getHistory(serverId);
    const list = this.data.history[serverId] || [];
    const existing = list.find((h) => h.cmd === text);
    const filtered = list.filter((h) => h.cmd !== text);
    filtered.unshift({
      cmd: text,
      ts: Date.now(),
      count: ((existing && existing.count) || 0) + 1,
      pinned: !!(existing && existing.pinned),
    });
    // Angeheftete Befehle werden nie automatisch entfernt.
    while (filtered.length > MAX_HISTORY) {
      const idx = findLastIndex(filtered, (h) => !h.pinned);
      if (idx < 0) break;
      filtered.splice(idx, 1);
    }
    this.data.history[serverId] = filtered;
    this._save();
    return filtered.slice();
  }

  removeHistory(serverId, cmd) {
    const list = this.data.history[serverId] || [];
    this.data.history[serverId] = list.filter((h) => h.cmd !== cmd);
    this._save();
    return this.getHistory(serverId);
  }

  togglePin(serverId, cmd) {
    const list = this.data.history[serverId] || [];
    const item = list.find((h) => h.cmd === cmd);
    if (item) item.pinned = !item.pinned;
    this._save();
    return this.getHistory(serverId);
  }

  clearHistory(serverId) {
    if (serverId) {
      const list = this.data.history[serverId] || [];
      this.data.history[serverId] = list.filter((h) => h.pinned);
    } else {
      for (const id of Object.keys(this.data.history)) {
        this.data.history[id] = this.data.history[id].filter((h) => h.pinned);
      }
    }
    this._save();
  }

  // ---------- Bekannte Server (Fingerabdrücke) ----------

  getKnownHost(host, port) {
    return this.data.knownHosts[`${host}:${port}`] || null;
  }

  setKnownHost(host, port, fingerprint, keyType) {
    this.data.knownHosts[`${host}:${port}`] = { fingerprint, keyType, addedAt: Date.now() };
    this._save();
  }

  // ---------- Einstellungen ----------

  getSettings() {
    return { ...this.data.settings };
  }

  setSettings(partial) {
    const allowed = Object.keys(DEFAULTS().settings);
    for (const [k, v] of Object.entries(partial || {})) {
      if (allowed.includes(k)) this.data.settings[k] = v;
    }
    const st = this.data.settings;
    if (typeof st.historyWidth !== 'number') st.historyWidth = 300;
    st.historyWidth = Math.min(1200, Math.max(180, Math.round(st.historyWidth)));
    if (typeof st.appTheme !== 'string') st.appTheme = 'nachtblau';
    if (typeof st.terminalTheme !== 'string') st.terminalTheme = 'auto';
    if (typeof this.data.settings.fontSize !== 'number') this.data.settings.fontSize = 15;
    this.data.settings.fontSize = Math.min(28, Math.max(10, this.data.settings.fontSize));
    this._save();
    return this.getSettings();
  }
}

function findLastIndex(arr, fn) {
  for (let i = arr.length - 1; i >= 0; i--) if (fn(arr[i])) return i;
  return -1;
}

module.exports = { Store, MAX_HISTORY };
