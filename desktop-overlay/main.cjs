const { app, BrowserWindow, ipcMain } = require("electron");
const path = require("path");
const { io } = require("socket.io-client");

const SERVER_URL = "https://tiktok-live-assistant-production-ba932767.up.railway.app";
let win;
let socket;

function createWindow() {
  win = new BrowserWindow({
    width: 390,
    height: 520,
    minWidth: 300,
    minHeight: 360,
    frame: false,
    transparent: true,
    backgroundColor: "#00000000",
    resizable: true,
    alwaysOnTop: true,
    skipTaskbar: false,
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });
  win.setAlwaysOnTop(true, "screen-saver");
  win.loadFile(path.join(__dirname, "index.html"));
  win.on("closed", () => { win = null; });
}

function send(channel, data) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, data);
}

ipcMain.handle("overlay-connect", async (_event, handle) => {
  const username = String(handle || "").trim().replace(/^@/, "");
  if (!username) return { ok: false, message: "Masukkan username TikTok." };
  if (socket) socket.disconnect();
  socket = io(SERVER_URL, {
    transports: ["websocket", "polling"],
    reconnection: true,
    reconnectionAttempts: Infinity,
    timeout: 20000
  });
  socket.on("connect", () => socket.emit("listen-live", { handle: username }));
  socket.on("status", data => send("overlay-status", data));
  socket.on("live-event", data => send("overlay-event", data));
  socket.on("connect_error", err => send("overlay-status", {
    message: "Gagal tersambung ke server: " + err.message,
    connected: false
  }));
  return { ok: true, message: "Mencoba tersambung sebagai pendengar @" + username };
});

ipcMain.handle("overlay-disconnect", () => {
  if (socket) {
    socket.disconnect();
    socket = null;
  }
  send("overlay-status", { message: "Overlay terputus.", connected: false });
  return { ok: true };
});

ipcMain.on("overlay-minimize", () => { if (win) win.minimize(); });
ipcMain.on("overlay-close", () => { app.quit(); });

app.whenReady().then(createWindow);
app.on("window-all-closed", () => app.quit());
