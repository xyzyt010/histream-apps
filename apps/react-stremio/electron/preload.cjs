const { contextBridge } = require('electron');
contextBridge.exposeInMainWorld('histreamDesktop', { platform: process.platform, electron: true });
