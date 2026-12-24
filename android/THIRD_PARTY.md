# Verwendete Fremdsoftware (Terminaler Mobile)

| Komponente | Zweck | Lizenz |
| --- | --- | --- |
| [xterm.js](https://xtermjs.org) 6.0 und `@xterm/addon-fit` 0.11 | Terminal-Darstellung (`app/src/main/assets/terminal/vendor/`) | MIT (`LICENSE-xterm.txt`) |
| [noVNC](https://github.com/novnc/noVNC/tree/v1.7.0) 1.7.0 (enthält pako, MIT/Zlib) | Anzeige des grafischen Desktops (`app/src/main/assets/desktop/novnc.js`) | MPL 2.0 (`LICENSE-novnc.txt`); Quellcode unverändert unter dem Link |
| [JetBrains Mono](https://www.jetbrains.com/lp/mono/) (Variante NL) | Schrift im Terminal und für Befehle | SIL Open Font License 1.1 (`assets/terminal/fonts/OFL.txt`) |
| [JSch](https://github.com/mwiede/jsch) (Fork von mwiede) | SSH-Verbindung | BSD-Lizenz |
| [Bouncy Castle](https://www.bouncycastle.org) | Ed25519/Curve25519 für SSH | MIT-ähnliche Bouncy-Castle-Lizenz |
| AndroidX, Jetpack Compose, Kotlin, kotlinx | App-Grundlage | Apache 2.0 |

Nur für Tests: Apache MINA SSHD, Robolectric, Roborazzi (Apache 2.0 bzw. MIT).

`novnc.js` ist mit esbuild aus `core/rfb.js`, `core/input/keysym.js` und `core/input/keysymdef.js` zusammengefasst:

```bash
npm install @novnc/novnc@1.7.0 esbuild
cat > entry.js <<'JS'
export { default } from './node_modules/@novnc/novnc/core/rfb.js';
export { default as KeyTable } from './node_modules/@novnc/novnc/core/input/keysym.js';
export { default as keysyms } from './node_modules/@novnc/novnc/core/input/keysymdef.js';
JS
npx esbuild entry.js --bundle --format=esm --target=es2022 --minify-whitespace --legal-comments=inline --outfile=novnc.js
```
