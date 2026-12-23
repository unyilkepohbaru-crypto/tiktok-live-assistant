const { app, BrowserWindow, ipcMain } = require("electron");
const path = require("path");
const { io } = require("socket.io-client");

const SERVER_URL = "https://tiktok-live-assistant-production-ba932767.up.railway.app";
let win;
let socket;
let activeUsername = "";
let overlayLocked = false;

function setOverlayLocked(locked) {
  overlayLocked = !!locked;
  if (!win || win.isDestroyed()) return overlayLocked;
  win.setIgnoreMouseEvents(false);
  win.setMovable(!overlayLocked);
  win.setResizable(!overlayLocked);
  win.setAlwaysOnTop(true, "screen-saver");
  send("overlay-lock-state", { locked: overlayLocked });
  return overlayLocked;
}

function createWindow() {
  win = new BrowserWindow({
    width: 390, height: 560, minWidth: 300, minHeight: 390,
    frame: false, transparent: true, backgroundColor: "#00000000",
    resizable: true, alwaysOnTop: true, skipTaskbar: false,
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true, nodeIntegration: false, sandbox: true
    }
  });
  win.setAlwaysOnTop(true, "screen-saver");
  win.loadFile(path.join(__dirname, "index.html"));
  win.webContents.once("did-finish-load", followChromeLive);
  win.on("closed", () => { win = null; });
}
function send(channel, data) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, data);
}

// Overlay hanya menerima data visual dari sesi LIVE Chrome. Tidak ada proses TTS/audio di Windows.
function followChromeLive() {
  if (socket) { socket.disconnect(); socket = null; }
  socket = io(SERVER_URL, { transports: ["websocket", "polling"], reconnection: true, reconnectionAttempts: Infinity, timeout: 20000 });
  socket.on("connect", () => socket.emit("overlay-follow"));
  socket.on("overlay-live-start", data => {
    activeUsername = String(data?.username || "");
    if (activeUsername) socket.emit("listen-live", { handle: activeUsername });
  });
  socket.on("status", data => send("overlay-status", data));
  socket.on("live-event", data => send("overlay-event", data));
  socket.on("overlay-speech-queued", data => send("overlay-speech-queued", data));
  socket.on("overlay-speech-start", data => send("overlay-speech-start", data));
  socket.on("connect_error", err => send("overlay-status", { message: "Server belum tersambung: " + err.message, connected: false }));
  socket.on("disconnect", () => send("overlay-status", { message: "Koneksi server terputus.", connected: false }));
}

ipcMain.handle("overlay-toggle-lock", () => ({ locked: setOverlayLocked(!overlayLocked) }));
ipcMain.on("overlay-minimize", () => { if (win && !win.isDestroyed()) win.minimize(); });
ipcMain.on("overlay-close", () => { app.quit(); });
app.whenReady().then(createWindow);
app.on("window-all-closed", () => app.quit());
