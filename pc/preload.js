'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('notaServisDesktop', {
  isElectron: true,
  googleSignIn: (options) => ipcRenderer.invoke('google-oauth-signin', options),
  getAppVersion: () => ipcRenderer.invoke('get-app-version')
});
