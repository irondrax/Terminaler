'use strict';

// Farbvarianten für die App-Oberfläche und für das Terminal.

(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.Themes = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  const APP_THEMES = [
    {
      id: 'mitternacht',
      name: 'Mitternacht',
      dark: true,
      vars: {
        bg: '#0f1117', 'bg-elev': '#161922', 'bg-elev-2': '#1c2030', 'bg-hover': '#232839',
        border: '#262b3b', 'border-strong': '#343a4f',
        text: '#e6e9f2', 'text-muted': '#8f97ab', 'text-faint': '#646c82',
        accent: '#6d8dff', 'accent-hover': '#8aa3ff', 'accent-soft': '#6d8dff22', 'accent-2': '#b06dff', 'on-accent': '#ffffff',
        success: '#4fd18b', warning: '#f5c35a', danger: '#ff6b7a', 'danger-soft': '#ff6b7a1f',
        backdrop: '#05070bb3',
      },
    },
    {
      id: 'graphit',
      name: 'Graphit',
      dark: true,
      vars: {
        bg: '#121212', 'bg-elev': '#1a1a1a', 'bg-elev-2': '#222222', 'bg-hover': '#2a2a2a',
        border: '#2b2b2b', 'border-strong': '#3a3a3a',
        text: '#ececec', 'text-muted': '#a3a3a3', 'text-faint': '#6f6f6f',
        accent: '#ff8a3d', 'accent-hover': '#ffa366', 'accent-soft': '#ff8a3d22', 'accent-2': '#ff5f6d', 'on-accent': '#1d1007',
        success: '#5fd38d', warning: '#f5c35a', danger: '#ff6b6b', 'danger-soft': '#ff6b6b1f',
        backdrop: '#000000b3',
      },
    },
    {
      id: 'ozean',
      name: 'Ozean',
      dark: true,
      vars: {
        bg: '#0b1418', 'bg-elev': '#101e24', 'bg-elev-2': '#15282f', 'bg-hover': '#1b3239',
        border: '#1d3138', 'border-strong': '#29444d',
        text: '#e2f1f4', 'text-muted': '#8eaab2', 'text-faint': '#5f7c84',
        accent: '#2ec4b6', 'accent-hover': '#5ad6cb', 'accent-soft': '#2ec4b622', 'accent-2': '#3a86ff', 'on-accent': '#03201d',
        success: '#4fd18b', warning: '#f5c35a', danger: '#ff6b7a', 'danger-soft': '#ff6b7a1f',
        backdrop: '#020a0db3',
      },
    },
    {
      id: 'wald',
      name: 'Wald',
      dark: true,
      vars: {
        bg: '#0f1410', 'bg-elev': '#151c16', 'bg-elev-2': '#1b241c', 'bg-hover': '#223024',
        border: '#243026', 'border-strong': '#314033',
        text: '#e5efe6', 'text-muted': '#94a896', 'text-faint': '#66796a',
        accent: '#5bd47c', 'accent-hover': '#7ee39a', 'accent-soft': '#5bd47c22', 'accent-2': '#c6e26b', 'on-accent': '#07200e',
        success: '#5bd47c', warning: '#e8c45a', danger: '#ff7a6b', 'danger-soft': '#ff7a6b1f',
        backdrop: '#040805b3',
      },
    },
    {
      id: 'aubergine',
      name: 'Aubergine',
      dark: true,
      vars: {
        bg: '#150f1c', 'bg-elev': '#1c1426', 'bg-elev-2': '#241a31', 'bg-hover': '#2d213d',
        border: '#2e2240', 'border-strong': '#3d2e54',
        text: '#efe7f7', 'text-muted': '#a596b8', 'text-faint': '#76688a',
        accent: '#c77dff', 'accent-hover': '#d89dff', 'accent-soft': '#c77dff22', 'accent-2': '#ff6fb5', 'on-accent': '#1f0a2e',
        success: '#5fd39a', warning: '#f5c35a', danger: '#ff6b8a', 'danger-soft': '#ff6b8a1f',
        backdrop: '#0a050eb3',
      },
    },
    {
      id: 'hell',
      name: 'Hell',
      dark: false,
      vars: {
        bg: '#f4f5f9', 'bg-elev': '#ffffff', 'bg-elev-2': '#eef0f5', 'bg-hover': '#e5e8f0',
        border: '#dde1ea', 'border-strong': '#c6ccd9',
        text: '#1b2030', 'text-muted': '#596276', 'text-faint': '#7a8296',
        accent: '#3d63f0', 'accent-hover': '#2c4fd2', 'accent-soft': '#3d63f01c', 'accent-2': '#8b5cf6', 'on-accent': '#ffffff',
        success: '#1d9b5a', warning: '#b97c0c', danger: '#d9334a', 'danger-soft': '#d9334a17',
        backdrop: '#1b203059',
        shadow: '0 10px 40px #1b20302e, 0 2px 8px #1b20301a',
      },
    },
  ];

  const TERMINAL_THEMES = [
    {
      id: 'standard',
      name: 'Standard',
      theme: {
        background: '#0b0d12', foreground: '#d8dde8', cursor: '#7aa2ff', cursorAccent: '#0b0d12', selectionBackground: '#3a4a7a99',
        black: '#1b1f2a', red: '#ff6b7a', green: '#7ee2a8', yellow: '#f5d17a', blue: '#7aa2ff', magenta: '#c49bff', cyan: '#6fd6e8', white: '#d8dde8',
        brightBlack: '#5b6378', brightRed: '#ff8f9b', brightGreen: '#a2f0c3', brightYellow: '#ffe3a1', brightBlue: '#a3bfff', brightMagenta: '#dcc2ff', brightCyan: '#9be6f2', brightWhite: '#ffffff',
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
      id: 'nordlicht',
      name: 'Nordlicht',
      theme: {
        background: '#242933', foreground: '#d8dee9', cursor: '#88c0d0', cursorAccent: '#242933', selectionBackground: '#4c566a99',
        black: '#3b4252', red: '#bf616a', green: '#a3be8c', yellow: '#ebcb8b', blue: '#81a1c1', magenta: '#b48ead', cyan: '#88c0d0', white: '#e5e9f0',
        brightBlack: '#616e88', brightRed: '#d08770', brightGreen: '#b5d19c', brightYellow: '#f2d9a6', brightBlue: '#9cb6d4', brightMagenta: '#c8a4c2', brightCyan: '#8fbcbb', brightWhite: '#eceff4',
      },
    },
    {
      id: 'daemmerung',
      name: 'Dämmerung',
      theme: {
        background: '#1a1423', foreground: '#f1e4f3', cursor: '#ff9bd2', cursorAccent: '#1a1423', selectionBackground: '#6b3f7a88',
        black: '#2a2035', red: '#ff5c8a', green: '#9be38f', yellow: '#ffc66d', blue: '#7fa8ff', magenta: '#e48cff', cyan: '#6be0e0', white: '#f1e4f3',
        brightBlack: '#7a6a8a', brightRed: '#ff86a8', brightGreen: '#b8f0ae', brightYellow: '#ffd898', brightBlue: '#a5c1ff', brightMagenta: '#efb0ff', brightCyan: '#9cecec', brightWhite: '#ffffff',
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
    {
      id: 'bernstein',
      name: 'Bernstein',
      theme: {
        background: '#140d02', foreground: '#ffb000', cursor: '#ffb000', cursorAccent: '#140d02', selectionBackground: '#ffb00040',
        black: '#140d02', red: '#ff7a1a', green: '#ffc23d', yellow: '#ffd060', blue: '#e89a10', magenta: '#ff9a4d', cyan: '#ffc870', white: '#ffb000',
        brightBlack: '#7a5408', brightRed: '#ff9a4d', brightGreen: '#ffd37a', brightYellow: '#ffe09a', brightBlue: '#ffbf4d', brightMagenta: '#ffb880', brightCyan: '#ffdb9e', brightWhite: '#ffe6b8',
      },
    },
    {
      id: 'papier',
      name: 'Papier (hell)',
      theme: {
        background: '#fbfaf6', foreground: '#2b2b2b', cursor: '#3d63f0', cursorAccent: '#fbfaf6', selectionBackground: '#3d63f033',
        black: '#2b2b2b', red: '#c4314b', green: '#1f7a2c', yellow: '#9a6a00', blue: '#2457c5', magenta: '#8a3fb3', cyan: '#127e8a', white: '#8a8a8a',
        brightBlack: '#6b6b6b', brightRed: '#d9475f', brightGreen: '#237a30', brightYellow: '#b07d00', brightBlue: '#3468d8', brightMagenta: '#9c52c4', brightCyan: '#1a929f', brightWhite: '#444444',
      },
    },
  ];

  function appTheme(id) {
    return APP_THEMES.find((t) => t.id === id) || APP_THEMES[0];
  }

  function terminalTheme(id) {
    return TERMINAL_THEMES.find((t) => t.id === id) || TERMINAL_THEMES[0];
  }

  /** Grobe Helligkeit einer Farbe (0 = schwarz, 1 = weiß). */
  function luminance(hex) {
    const h = hex.replace('#', '').slice(0, 6);
    const [r, g, b] = [0, 2, 4].map((i) => {
      const c = parseInt(h.slice(i, i + 2), 16) / 255;
      return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4; // WCAG
    });
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  }

  return { APP_THEMES, TERMINAL_THEMES, appTheme, terminalTheme, luminance };
});
