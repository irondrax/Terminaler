'use strict';

// Sucht im lokalen Netzwerk nach Geräten, auf denen ein SSH-Dienst (Port 22) läuft.

const os = require('os');
const net = require('net');
const dns = require('dns').promises;

function localSubnets() {
  const result = [];
  const seen = new Set();
  for (const [ifName, addrs] of Object.entries(os.networkInterfaces())) {
    for (const a of addrs || []) {
      if (a.family !== 'IPv4' && a.family !== 4) continue;
      if (a.internal) continue;
      if (a.address.startsWith('169.254.')) continue; // keine echte Netzwerkadresse
      // Virtuelle Adapter (WSL, Hyper-V, VirtualBox, VPN) überspringen wir, wenn möglich.
      if (/vEthernet|VirtualBox|VMware|WSL|Hyper-V/i.test(ifName)) continue;
      const prefix = a.address.split('.').slice(0, 3).join('.');
      if (seen.has(prefix)) continue;
      seen.add(prefix);
      result.push({ prefix, self: a.address });
    }
  }
  return result;
}

function probe(ip, port, timeoutMs) {
  return new Promise((resolve) => {
    const sock = net.connect({ host: ip, port });
    let banner = '';
    let connected = false;
    const finish = () => {
      sock.removeAllListeners();
      sock.destroy();
      resolve(connected ? { ip, banner: banner.split(/\r?\n/)[0].trim() } : null);
    };
    sock.setTimeout(timeoutMs, finish);
    sock.once('connect', () => {
      connected = true;
      // Kurz auf die SSH-Begrüßung warten (z. B. "SSH-2.0-OpenSSH_9.6p1 Ubuntu-3ubuntu13").
      sock.setTimeout(1200, finish);
    });
    sock.on('data', (d) => {
      banner += d.toString('latin1');
      if (banner.includes('\n')) finish();
    });
    sock.once('error', finish);
  });
}

async function reverseName(ip) {
  try {
    const names = await Promise.race([
      dns.reverse(ip),
      new Promise((_, rej) => setTimeout(() => rej(new Error('timeout')), 1500)),
    ]);
    return (names && names[0]) || '';
  } catch (_) {
    return '';
  }
}

function describe(banner) {
  if (!banner.startsWith('SSH-')) return 'Unbekanntes Gerät';
  if (/ubuntu|debian|mint/i.test(banner)) return 'Linux (Ubuntu/Mint/Debian)';
  if (/raspbian/i.test(banner)) return 'Raspberry Pi';
  if (/openssh/i.test(banner)) return 'Linux/Unix (OpenSSH)';
  if (/dropbear/i.test(banner)) return 'Router/Kleingerät';
  return 'SSH-Gerät';
}

/**
 * @param {{port?:number, onProgress?:(done:number,total:number)=>void}} opts
 * @returns {Promise<Array<{ip:string, name:string, banner:string, description:string, self:boolean}>>}
 */
async function scanNetwork({ port = 22, onProgress } = {}) {
  const subnets = localSubnets();
  const targets = [];
  for (const { prefix, self } of subnets) {
    for (let i = 1; i <= 254; i++) targets.push({ ip: `${prefix}.${i}`, self: `${prefix}.${i}` === self });
  }
  const found = [];
  let index = 0;
  let done = 0;
  const workers = Array.from({ length: Math.min(96, targets.length) }, async () => {
    while (index < targets.length) {
      const t = targets[index++];
      const r = await probe(t.ip, port, 700);
      done++;
      if (onProgress && done % 8 === 0) onProgress(done, targets.length);
      if (r && r.banner.startsWith('SSH-')) found.push({ ...r, self: t.self });
    }
  });
  await Promise.all(workers);
  if (onProgress) onProgress(targets.length, targets.length);

  const withNames = await Promise.all(found.map(async (f) => ({
    ip: f.ip,
    banner: f.banner,
    self: f.self,
    name: await reverseName(f.ip),
    description: describe(f.banner),
  })));
  withNames.sort((a, b) => ipNum(a.ip) - ipNum(b.ip));
  return withNames;
}

function ipNum(ip) {
  return ip.split('.').reduce((n, p) => n * 256 + Number(p), 0);
}

module.exports = { scanNetwork, localSubnets };
