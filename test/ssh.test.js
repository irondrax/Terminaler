'use strict';
// Echter Verbindungstest gegen einen kleinen lokalen SSH-Server (aus der ssh2-Bibliothek).
const test = require('node:test');
const assert = require('node:assert');
const { Server, utils } = require('ssh2');
const { SshSession } = require('../src/main/ssh');

/** ssh2 erzeugt selten einen ungültigen Schlüssel ("Malformed OpenSSH private key") – dann neu erzeugen. */
function newHostKey() {
  for (;;) {
    const key = utils.generateKeyPairSync('ed25519').private;
    if (!(utils.parseKey(key) instanceof Error)) return key;
  }
}

function startServer() {
  const hostKey = newHostKey();
  const server = new Server({ hostKeys: [hostKey] }, (client) => {
    client.on('authentication', (ctx) => {
      if (ctx.method === 'password' && ctx.username === 'matthias' && ctx.password === 'richtig') return ctx.accept();
      if (ctx.method === 'keyboard-interactive') {
        return ctx.prompt([{ prompt: 'Password: ', echo: false }], (answers) => {
          if (ctx.username === 'matthias' && answers[0] === 'richtig') ctx.accept(); else ctx.reject();
        });
      }
      ctx.reject(['password', 'keyboard-interactive']);
    });
    client.on('ready', () => {
      client.on('session', (accept) => {
        const session = accept();
        let size = null;
        session.on('pty', (acc, _rej, info) => { size = info; acc && acc(); });
        session.on('window-change', (acc, _rej, info) => { size = info; acc && acc(); });
        session.on('shell', (acc) => {
          const stream = acc();
          stream.write('matthias@mint:~$ ');
          stream.on('data', (d) => {
            const s = d.toString();
            if (s === 'size\r') stream.write(`\r\n${size.cols}x${size.rows}\r\nmatthias@mint:~$ `);
            else if (s === 'exit\r') { stream.exit(0); stream.end(); }
            else stream.write(`\r\nDu hast "${s.trim()}" eingegeben\r\nmatthias@mint:~$ `);
          });
        });
      });
    });
    client.on('error', () => {});
  });
  return new Promise((resolve) => server.listen(0, '127.0.0.1', () => resolve(server)));
}

function waitFor(fn, ms = 3000) {
  return new Promise((resolve, reject) => {
    const start = Date.now();
    const t = setInterval(() => {
      if (fn()) { clearInterval(t); resolve(); } else if (Date.now() - start > ms) { clearInterval(t); reject(new Error('timeout')); }
    }, 20);
  });
}

test('Verbinden, Fingerabdruck prüfen, Befehle senden, Größe ändern, trennen', async () => {
  const server = await startServer();
  const port = server.address().port;
  let out = '';
  let closed = null;
  let seenFp = null;
  const s = new SshSession({
    verifyHostKey: async ({ fingerprint, keyType }) => { seenFp = fingerprint; assert.strictEqual(keyType, 'ssh-ed25519'); return true; },
    onData: (d) => { out += d.toString(); },
    onClose: (r) => { closed = r; },
  });
  await s.connect({ host: '127.0.0.1', port, username: 'matthias', password: 'richtig', cols: 90, rows: 25 });
  assert.match(seenFp, /^SHA256:[A-Za-z0-9+/]{43}$/);
  await waitFor(() => out.includes('matthias@mint:~$'));
  s.write('ls -la\r');
  await waitFor(() => out.includes('Du hast "ls -la" eingegeben'));
  s.write('size\r');
  await waitFor(() => out.includes('90x25'));
  s.resize(120, 40);
  await new Promise((r) => setTimeout(r, 100));
  s.write('size\r');
  await waitFor(() => out.includes('120x40'));
  s.write('exit\r');
  await waitFor(() => closed !== null);
  assert.strictEqual(closed.expected, true);
  server.close();
});

test('Falsches Passwort ergibt verständliche Meldung', async () => {
  const server = await startServer();
  const s = new SshSession({ verifyHostKey: async () => true, onData: () => {}, onClose: () => {} });
  await assert.rejects(
    s.connect({ host: '127.0.0.1', port: server.address().port, username: 'matthias', password: 'falsch' }),
    (err) => err.friendly && err.friendly.title === 'Anmeldung fehlgeschlagen',
  );
  server.close();
});

test('Abgelehnter Fingerabdruck bricht ab', async () => {
  const server = await startServer();
  const s = new SshSession({ verifyHostKey: async () => false, onData: () => {}, onClose: () => {} });
  await assert.rejects(
    s.connect({ host: '127.0.0.1', port: server.address().port, username: 'matthias', password: 'richtig' }),
    (err) => err.friendly && err.friendly.title === 'Verbindung abgebrochen',
  );
  server.close();
});

test('Kein SSH-Dienst: Hinweis auf openssh-server', async () => {
  const net = require('net');
  const srv = net.createServer();
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const port = srv.address().port;
  await new Promise((r) => srv.close(r));
  const s = new SshSession({ verifyHostKey: async () => true, onData: () => {}, onClose: () => {} });
  await assert.rejects(
    s.connect({ host: '127.0.0.1', port, username: 'x', password: 'y' }),
    (err) => /openssh-server/.test(err.friendly.detail),
  );
});

test('Verbindungsabbruch zwischen Anmeldung und Shell ergibt eine Fehlermeldung', async () => {
  const hostKey = newHostKey();
  const server = new Server({ hostKeys: [hostKey] }, (client) => {
    client.on('authentication', (ctx) => ctx.accept());
    client.on('ready', () => {
      client.on('session', (accept) => {
        accept();
        // Shell-Anfrage nie beantworten, stattdessen die Verbindung kappen
        setTimeout(() => client.end(), 50);
      });
    });
    client.on('error', () => {});
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const s = new SshSession({ verifyHostKey: async () => true, onData: () => {}, onClose: () => {} });
  const result = await Promise.race([
    s.connect({ host: '127.0.0.1', port: server.address().port, username: 'x', password: 'y' }).then(() => 'verbunden', (e) => e),
    new Promise((r) => setTimeout(() => r('hängt'), 5000)),
  ]);
  assert.notStrictEqual(result, 'hängt');
  assert.ok(result instanceof Error && result.friendly, 'verständliche Fehlermeldung');
  server.close();
});

test('Verbindungsverlust und Zeitüberschreitung werden verständlich gemeldet', () => {
  const { friendlyError } = require('../src/main/ssh');
  assert.strictEqual(friendlyError(new Error('Keepalive timeout')).title, 'Verbindung verloren');
  assert.strictEqual(friendlyError(new Error('Timed out while waiting for handshake')).title, 'Server antwortet nicht');
});
