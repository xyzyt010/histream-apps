const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('simplexDesktop', {
  platform: process.platform,
  electron: true,
  request: (opts) => ipcRenderer.invoke('simplex-http', opts),
});
