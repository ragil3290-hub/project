'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('notaServisDesktop', {
  isElectron: true,
  googleSignIn: (options) => ipcRenderer.invoke('google-oauth-signin', options),
  getAppVersion: () => ipcRenderer.invoke('get-app-version'),
  getUpdateMeta: () => ipcRenderer.invoke('get-update-meta'),
  applyOtaUpdate: (options) => ipcRenderer.invoke('apply-ota-update', options),
  reloadApp: () => ipcRenderer.invoke('reload-app'),
  onOtaProgress: (callback) => {
    if (typeof callback !== 'function') return () => {};
    const listener = (_event, payload) => callback(payload);
    ipcRenderer.on('ota-progress', listener);
    return () => ipcRenderer.removeListener('ota-progress', listener);
  }
});
