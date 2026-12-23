'use strict';

// Sichere Brücke zwischen Oberfläche und Hauptprozess.
const { contextBridge, ipcRenderer } = require('electron');

function on(channel, cb) {
  const handler = (_e, payload) => cb(payload);
  ipcRenderer.on(channel, handler);
  return () => ipcRenderer.removeListener(channel, handler);
}

contextBridge.exposeInMainWorld('api', {
  appInfo: () => ipcRenderer.invoke('app:info'),

  window: {
    setTheme: (theme) => ipcRenderer.invoke('app:set-theme', theme),
  },

  servers: {
    list: () => ipcRenderer.invoke('servers:list'),
    save: (server) => ipcRenderer.invoke('servers:save', server),
    remove: (id) => ipcRenderer.invoke('servers:delete', id),
    forgetPassword: (id) => ipcRenderer.invoke('servers:forget-password', id),
    pickKey: () => ipcRenderer.invoke('dialog:pick-key'),
  },

  scan: {
    start: () => ipcRenderer.invoke('scan:start'),
    onProgress: (cb) => on('scan:progress', cb),
  },

  ssh: {
    connect: (args) => ipcRenderer.invoke('ssh:connect', args),
    write: (data) => ipcRenderer.send('ssh:write', data),
    resize: (cols, rows) => ipcRenderer.send('ssh:resize', { cols, rows }),
    ack: (bytes) => ipcRenderer.send('ssh:ack', bytes),
    disconnect: () => ipcRenderer.invoke('ssh:disconnect'),
    answerHostKey: (id, trust) => ipcRenderer.invoke('ssh:hostkey-answer', { id, trust }),
    onData: (cb) => on('ssh:data', cb),
    onClosed: (cb) => on('ssh:closed', cb),
    onHostKey: (cb) => on('ssh:hostkey', cb),
  },

  desktop: {
    open: (size) => ipcRenderer.invoke('desktop:open', size),
    rescale: (size) => ipcRenderer.send('desktop:rescale', size),
    attach: () => ipcRenderer.send('desktop:attach'),
    write: (data) => ipcRenderer.send('desktop:write', data),
    close: () => ipcRenderer.send('desktop:close'),
    onData: (cb) => on('desktop:data', cb),
    onClosed: (cb) => on('desktop:closed', cb),
  },

  history: {
    get: (serverId) => ipcRenderer.invoke('history:get', serverId),
    add: (serverId, cmd) => ipcRenderer.invoke('history:add', { serverId, cmd }),
    remove: (serverId, cmd) => ipcRenderer.invoke('history:remove', { serverId, cmd }),
    pin: (serverId, cmd) => ipcRenderer.invoke('history:pin', { serverId, cmd }),
    clear: (serverId) => ipcRenderer.invoke('history:clear', serverId),
  },

  settings: {
    get: () => ipcRenderer.invoke('settings:get'),
    set: (partial) => ipcRenderer.invoke('settings:set', partial),
  },

  clipboard: {
    read: () => ipcRenderer.invoke('clipboard:read'),
    write: (text) => ipcRenderer.invoke('clipboard:write', text),
  },

  update: {
    check: () => ipcRenderer.invoke('update:check'),
    download: () => ipcRenderer.invoke('update:download'),
    install: () => ipcRenderer.invoke('update:install'),
    status: () => ipcRenderer.invoke('update:status'),
    onStatus: (cb) => on('update:status', cb),
  },
});
