const { app, BrowserWindow, ipcMain } = require("electron");
const path = require("path");
const { io } = require("socket.io-client");

const SERVER_URL = "https://tiktok-live-assistant-production-ba932767.up.railway.app";
let win;
let socket;
let activeUsername = "";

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
  win.on("closed", () => { win = null; });
}
function send(channel, data) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, data);
}

// Overlay kini menjadi koneksi utama LIVE. Chrome tidak perlu dibuka.
ipcMain.handle("overlay-connect", async (_event, handle) => {
  const username = String(handle || "").trim().replace(/^@/, "").slice(0, 40);
  if (!username) return { ok: false, message: "Masukkan username akun TikTok yang sedang LIVE." };
  if (socket) { socket.disconnect(); socket = null; }
  activeUsername = username;
  socket = io(SERVER_URL, {
    transports: ["websocket", "polling"],
    reconnection: true, reconnectionAttempts: Infinity, timeout: 20000
  });
  socket.on("connect", () => {
    send("overlay-status", { message: "Memulai koneksi LIVE @" + activeUsername + "…", connected: false });
    socket.emit("connect-live", { handle: activeUsername });
  });
  socket.on("status", data => send("overlay-status", data));
  socket.on("live-event", data => send("overlay-event", data));
  socket.on("connect_error", err => send("overlay-status", {
    message: "Gagal tersambung ke server: " + err.message, connected: false
  }));
  socket.on("disconnect", () => send("overlay-status", {
    message: "Koneksi server terputus. Mencoba menyambung kembali…", connected: false
  }));
  return { ok: true, message: "Menghubungkan LIVE @" + username + " dari UNYIL OVERLAY…" };
});

ipcMain.handle("overlay-disconnect", () => {
  if (socket) { socket.disconnect(); socket = null; }
  activeUsername = "";
  send("overlay-status", { message: "Koneksi overlay diputus.", connected: false });
  return { ok: true };
});
ipcMain.on("overlay-minimize", () => { if (win) win.minimize(); });
ipcMain.on("overlay-close", () => { app.quit(); });
app.whenReady().then(createWindow);
app.on("window-all-closed", () => app.quit());
