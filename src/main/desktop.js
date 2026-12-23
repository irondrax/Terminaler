'use strict';

// Grafischer Desktop des Servers: startet ihn über SSH und leitet das Bild durch die SSH-Verbindung.

const fs = require('fs');
const path = require('path');

const STATUSES = ['ready', 'started', 'missing-vnc', 'missing-desktop', 'failed', 'stopped'];

/** Größe für den Server: ganze, sinnvolle Pixelwerte. */
function normalizeSize(width, height) {
  const clamp = (v, min, max, fallback) => {
    const n = Math.round(Number(v));
    return Number.isFinite(n) ? Math.min(max, Math.max(min, n)) : fallback;
  };
  return `${clamp(width, 640, 7680, 1280)}x${clamp(height, 480, 4320, 800)}`;
}

/** Liest die Ergebniszeile des Startskripts ("TERMINALER <status> <text>"); andere Ausgaben werden ignoriert. */
function parseResult(output) {
  const line = String(output || '').split(/\r?\n/).filter((l) => l.startsWith('TERMINALER ')).pop();
  const m = line && line.match(/^TERMINALER (\S+) ?(.*)$/);
  if (!m || !STATUSES.includes(m[1])) return { status: 'failed', detail: '' };
  const detail = m[2].trim();
  if ((m[1] === 'ready' || m[1] === 'started') && !detail.startsWith('/')) return { status: 'failed', detail: '' };
  return { status: m[1], detail };
}

/**
 * Startet den Desktop (oder findet den laufenden) und öffnet die Verbindung dorthin.
 * @returns {Promise<{status:string, detail:string, stream?:import('stream').Duplex}>}
 */
async function openDesktop(session, width, height) {
  const script = fs.readFileSync(path.join(__dirname, 'desktop-start.sh'), 'utf8');
  const result = parseResult(await session.run(`sh -s start ${normalizeSize(width, height)}`, script));
  if (result.status !== 'ready' && result.status !== 'started') return result;
  try {
    return { ...result, stream: await session.openSocket(result.detail) };
  } catch (err) {
    return { status: 'failed', detail: `Der Server erlaubt die Weiterleitung nicht (${err.message}).` };
  }
}

module.exports = { openDesktop, parseResult, normalizeSize };
