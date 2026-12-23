const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("unyilOverlay", {
  connect: handle => ipcRenderer.invoke("overlay-connect", handle),
  disconnect: () => ipcRenderer.invoke("overlay-disconnect"),
  speak: options => ipcRenderer.invoke("overlay-speak", options),
  stopSpeech: () => ipcRenderer.send("overlay-stop-speech"),
  minimize: () => ipcRenderer.send("overlay-minimize"),
  close: () => ipcRenderer.send("overlay-close"),
  onStatus: callback => ipcRenderer.on("overlay-status", (_event, data) => callback(data)),
  onEvent: callback => ipcRenderer.on("overlay-event", (_event, data) => callback(data))
});
