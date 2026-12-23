const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("unyilOverlay", {
  connect: handle => ipcRenderer.invoke("overlay-connect", handle),
  disconnect: () => ipcRenderer.invoke("overlay-disconnect"),
  minimize: () => ipcRenderer.send("overlay-minimize"),
  toggleLock: () => ipcRenderer.invoke("overlay-toggle-lock"),
  onLockState: callback => ipcRenderer.on("overlay-lock-state", (_event, data) => callback(data)),
  close: () => ipcRenderer.send("overlay-close"),
  onStatus: callback => ipcRenderer.on("overlay-status", (_event, data) => callback(data)),
  onEvent: callback => ipcRenderer.on("overlay-event", (_event, data) => callback(data)),
  onSpeechQueued: callback => ipcRenderer.on("overlay-speech-queued", (_event, data) => callback(data)),
  onSpeechStart: callback => ipcRenderer.on("overlay-speech-start", (_event, data) => callback(data))
});
