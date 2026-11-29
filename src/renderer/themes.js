'use strict';

// Farbvarianten für die App-Oberfläche und für das Terminal.
// Jedes App-Design bringt mehrere Akzentfarben mit (Verläufe, bunte Server-Karten, Leuchten im Hintergrund)
// und ein passendes Terminal-Farbschema.

(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.Themes = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  const APP_THEMES = [
    {
      id: 'nachtblau',
      name: 'Nachtblau',
      dark: true,
      vars: {
        bg: '#0d1020', 'bg-elev': '#151a30', 'bg-elev-2': '#1c2240', 'bg-hover': '#252c4f',
        border: '#262d4d', 'border-strong': '#363f69',
        text: '#e8ebfa', 'text-muted': '#9aa2c4', 'text-faint': '#6f779c',
        accent: '#6c8cff', 'accent-hover': '#93abff', 'accent-soft': '#6c8cff26',
        'accent-2': '#b36bff', 'accent-3': '#ffb86b', 'on-accent': '#ffffff',
        success: '#4fd6a0', warning: '#ffc46b', danger: '#ff6b8b', 'danger-soft': '#ff6b8b1f',
        backdrop: '#05061099', 'glow-1': '#6c8cff', 'glow-2': '#b36bff',
        c1: '#6c8cff', c2: '#b36bff', c3: '#ff7eb6', c4: '#4fd6c4', c5: '#ffb86b',
      },
      terminal: {
        background: '#0a0c19', foreground: '#dfe3f7', cursor: '#93abff', cursorAccent: '#0a0c19', selectionBackground: '#3b4a8a99',
        black: '#1c2140', red: '#ff6b8b', green: '#5fe0a8', yellow: '#ffcf7a', blue: '#7c98ff', magenta: '#c88bff', cyan: '#5ed8e8', white: '#dfe3f7',
        brightBlack: '#5d6590', brightRed: '#ff94ab', brightGreen: '#8cefc4', brightYellow: '#ffe0a3', brightBlue: '#a6b8ff', brightMagenta: '#dcb3ff', brightCyan: '#8fe7f1', brightWhite: '#ffffff',
      },
    },
    {
      id: 'polarlicht',
      name: 'Polarlicht',
      dark: true,
      vars: {
        bg: '#08151a', 'bg-elev': '#0f1f26', 'bg-elev-2': '#142a32', 'bg-hover': '#1a353e',
        border: '#1b333c', 'border-strong': '#284852',
        text: '#e3f5f3', 'text-muted': '#91b5b2', 'text-faint': '#628583',
        accent: '#34d6b0', 'accent-hover': '#62e4c5', 'accent-soft': '#34d6b026',
        'accent-2': '#7b6cff', 'accent-3': '#c6f26b', 'on-accent': '#04221b',
        success: '#34d6b0', warning: '#f2cc6b', danger: '#ff7088', 'danger-soft': '#ff70881f',
        backdrop: '#020a0d99', 'glow-1': '#34d6b0', 'glow-2': '#7b6cff',
        c1: '#34d6b0', c2: '#7b6cff', c3: '#4fb6ff', c4: '#4cb86a', c5: '#ff8fb1',
      },
      terminal: {
        background: '#061015', foreground: '#d9f1ee', cursor: '#62e4c5', cursorAccent: '#061015', selectionBackground: '#2a6b6299',
        black: '#132a31', red: '#ff7088', green: '#4ee6b4', yellow: '#e8e27a', blue: '#5fb8ff', magenta: '#a990ff', cyan: '#4fe0e0', white: '#d9f1ee',
        brightBlack: '#4f7a7c', brightRed: '#ff98aa', brightGreen: '#86f0cc', brightYellow: '#f2eda3', brightBlue: '#8fceff', brightMagenta: '#c4b6ff', brightCyan: '#8aeded', brightWhite: '#ffffff',
      },
    },
    {
      id: 'amoled',
      name: 'Schwarz (AMOLED)',
      dark: true,
      glow: '0%', // reines Schwarz, kein Leuchten im Hintergrund
      vars: {
        bg: '#000000', 'bg-elev': '#0a0a0c', 'bg-elev-2': '#121216', 'bg-hover': '#1a1a20',
        border: '#1c1c23', 'border-strong': '#2b2b35',
        text: '#f2f2f5', 'text-muted': '#a3a3ae', 'text-faint': '#70707c',
        accent: '#7c8cff', 'accent-hover': '#a0acff', 'accent-soft': '#7c8cff24',
        'accent-2': '#ff5fa2', 'accent-3': '#ffc861', 'on-accent': '#ffffff',
        success: '#3ddc84', warning: '#ffc861', danger: '#ff4d6d', 'danger-soft': '#ff4d6d1f',
        backdrop: '#000000b3', 'glow-1': '#7c8cff', 'glow-2': '#ff5fa2',
        c1: '#7c8cff', c2: '#ff5fa2', c3: '#2ee6d6', c4: '#ff9f43', c5: '#b36bff',
      },
      terminal: null, // wird unten auf das AMOLED-Terminal gesetzt
    },
    {
      id: 'tag',
      name: 'Tag (hell)',
      dark: false,
      vars: {
        bg: '#f5f3fb', 'bg-elev': '#ffffff', 'bg-elev-2': '#f0edf8', 'bg-hover': '#e8e4f4',
        border: '#e2ddef', 'border-strong': '#cdc6e0',
        text: '#1d1b2e', 'text-muted': '#5b5873', 'text-faint': '#77748f',
        accent: '#5b5bf0', 'accent-hover': '#4343d6', 'accent-soft': '#5b5bf01c',
        'accent-2': '#e0569b', 'accent-3': '#e8851c', 'on-accent': '#ffffff',
        success: '#1d9b62', warning: '#b7770c', danger: '#d93454', 'danger-soft': '#d9345417',
        backdrop: '#1d1b2e59', 'glow-1': '#7b7bff', 'glow-2': '#ff7eb6',
        c1: '#5b5bf0', c2: '#e0569b', c3: '#e8851c', c4: '#13a3a3', c5: '#8b5cf6',
        shadow: '0 10px 40px #1d1b2e26, 0 2px 8px #1d1b2e14',
      },
      terminal: {
        background: '#fcfbff', foreground: '#24223a', cursor: '#5b5bf0', cursorAccent: '#fcfbff', selectionBackground: '#5b5bf033',
        black: '#24223a', red: '#c8304f', green: '#1f7a3c', yellow: '#8f6400', blue: '#3a4fd6', magenta: '#a2389b', cyan: '#0f7f8f', white: '#8a88a0',
        brightBlack: '#6b6985', brightRed: '#d9475f', brightGreen: '#237a30', brightYellow: '#a87600', brightBlue: '#4a5fe6', brightMagenta: '#b44aad', brightCyan: '#138f9f', brightWhite: '#3a3850',
      },
    },
  ];

  // 'auto' übernimmt die Terminal-Farben des gewählten App-Designs.
  const TERMINAL_THEMES = [
    { id: 'auto', name: 'Passend zum Design', theme: null },
    {
      id: 'amoled',
      name: 'AMOLED',
      theme: {
        background: '#000000', foreground: '#e8e8e8', cursor: '#ffffff', cursorAccent: '#000000', selectionBackground: '#ffffff33',
        black: '#000000', red: '#ff4d6d', green: '#3ddc84', yellow: '#ffd23f', blue: '#4d9bff', magenta: '#d66bff', cyan: '#2ee6d6', white: '#e8e8e8',
        brightBlack: '#6b6b6b', brightRed: '#ff7a91', brightGreen: '#6ff0a6', brightYellow: '#ffe173', brightBlue: '#7fb8ff', brightMagenta: '#e599ff', brightCyan: '#6ff2e6', brightWhite: '#ffffff',
      },
    },
    {
      id: 'klassisch',
      name: 'Klassisch',
      theme: {
        background: '#0c0c0c', foreground: '#cccccc', cursor: '#ffffff', cursorAccent: '#0c0c0c', selectionBackground: '#ffffff40',
        black: '#0c0c0c', red: '#c50f1f', green: '#13a10e', yellow: '#c19c00', blue: '#0037da', magenta: '#881798', cyan: '#3a96dd', white: '#cccccc',
        brightBlack: '#767676', brightRed: '#e74856', brightGreen: '#16c60c', brightYellow: '#f9f1a5', brightBlue: '#3b78ff', brightMagenta: '#b4009e', brightCyan: '#61d6d6', brightWhite: '#f2f2f2',
      },
    },
    {
      id: 'neon',
      name: 'Neon',
      theme: {
        background: '#0b0014', foreground: '#f4f0ff', cursor: '#ff2bd6', cursorAccent: '#0b0014', selectionBackground: '#ff2bd655',
        black: '#1a0b2e', red: '#ff2e63', green: '#00ff9c', yellow: '#ffe600', blue: '#00b3ff', magenta: '#ff2bd6', cyan: '#00fff0', white: '#e8e2ff',
        brightBlack: '#7a5aa6', brightRed: '#ff5c8a', brightGreen: '#5cffbf', brightYellow: '#fff35c', brightBlue: '#4dcfff', brightMagenta: '#ff6be6', brightCyan: '#6bfff7', brightWhite: '#ffffff',
      },
    },
    {
      id: 'retro',
      name: 'Retro-Grün',
      theme: {
        background: '#07110a', foreground: '#3cff7a', cursor: '#3cff7a', cursorAccent: '#07110a', selectionBackground: '#3cff7a40',
        black: '#07110a', red: '#9cff6a', green: '#3cff7a', yellow: '#c8ff6a', blue: '#2fd48a', magenta: '#6affb0', cyan: '#5cffc8', white: '#3cff7a',
        brightBlack: '#1f7a3e', brightRed: '#b8ff8f', brightGreen: '#8dffb0', brightYellow: '#dcff9a', brightBlue: '#5cf0aa', brightMagenta: '#9affcc', brightCyan: '#9affe0', brightWhite: '#c8ffd8',
      },
    },
  ];

  // Das AMOLED-App-Design nutzt das AMOLED-Terminal
  APP_THEMES.find((t) => t.id === 'amoled').terminal = TERMINAL_THEMES.find((t) => t.id === 'amoled').theme;

  function appTheme(id) {
    return APP_THEMES.find((t) => t.id === id) || APP_THEMES[0];
  }

  function terminalTheme(id) {
    return TERMINAL_THEMES.find((t) => t.id === id) || TERMINAL_THEMES[0];
  }

  /** Die tatsächlich verwendeten Terminal-Farben für eine Kombination aus App-Design und Terminal-Auswahl. */
  function resolveTerminal(appId, termId) {
    const t = terminalTheme(termId);
    return t.theme || appTheme(appId).terminal;
  }

  /** Relative Helligkeit nach WCAG (0 = schwarz, 1 = weiß). */
  function luminance(hex) {
    const h = hex.replace('#', '').slice(0, 6);
    const [r, g, b] = [0, 2, 4].map((i) => {
      const c = parseInt(h.slice(i, i + 2), 16) / 255;
      return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
    });
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  }

  return { APP_THEMES, TERMINAL_THEMES, appTheme, terminalTheme, resolveTerminal, luminance };
});
