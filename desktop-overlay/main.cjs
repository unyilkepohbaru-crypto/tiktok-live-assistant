const { app, BrowserWindow, ipcMain, globalShortcut } = require("electron");
const path = require("path");
const { spawn } = require("child_process");
const { io } = require("socket.io-client");

const SERVER_URL = "https://tiktok-live-assistant-production-ba932767.up.railway.app";
let win;
let socket;
let activeUsername = "";
let speechProcess = null;
let overlayLocked = false;

function setOverlayLocked(locked) {
  overlayLocked = !!locked;
  if (!win || win.isDestroyed()) return overlayLocked;
  win.setIgnoreMouseEvents(overlayLocked, { forward: true });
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
  win.on("closed", () => { win = null; });
}
function send(channel, data) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, data);
}

// Koneksi LIVE langsung dari overlay; Chrome tidak diperlukan.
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
    message: "Koneksi server terputus.", connected: false
  }));
  return { ok: true, message: "Menghubungkan LIVE @" + username + " dari UNYIL OVERLAY…" };
});

ipcMain.handle("overlay-disconnect", () => {
  if (socket) { socket.disconnect(); socket = null; }
  activeUsername = "";
  send("overlay-status", { message: "Koneksi overlay diputus.", connected: false });
  return { ok: true };
});

ipcMain.handle("overlay-speak", async (_event, options = {}) => {
  const text = String(options.text || "").trim();
  if (!text) return { ok: false };
  if (speechProcess) { try { speechProcess.kill(); } catch {} speechProcess = null; }
  const text64 = Buffer.from(text, "utf8").toString("base64");
  const language = String(options.language || "id-ID").slice(0, 12).replace(/[^a-zA-Z0-9-]/g, "");
  const volume = Math.max(0, Math.min(100, Number(options.volume ?? 80)));
  const rate = Math.max(-10, Math.min(10, Math.round((Number(options.rate ?? 0.92) - 1) * 10)));
  const script = [
    "Add-Type -AssemblyName System.Speech",
    "$bytes = [Convert]::FromBase64String('" + text64 + "')",
    "$text = [Text.Encoding]::UTF8.GetString($bytes)",
    "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer",
    "$s.Volume = " + volume,
    "$s.Rate = " + rate,
    "$lang = '" + language + "'",
    "$voice = $s.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -like ($lang.Split('-')[0] + '*') } | Select-Object -First 1",
    "if ($voice) { $s.SelectVoice($voice.VoiceInfo.Name) }",
    "$s.Speak($text)",
    "$s.Dispose()"
  ].join("; ");
  const encoded = Buffer.from(script, "utf16le").toString("base64");
  return await new Promise(resolve => {
    const child = spawn("powershell.exe", ["-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded], { windowsHide: true });
    speechProcess = child;
    let errorText = "";
    child.stderr.on("data", chunk => { errorText += chunk.toString(); });
    child.on("error", error => { if (speechProcess === child) speechProcess = null; resolve({ ok: false, error: error.message }); });
    child.on("close", code => { if (speechProcess === child) speechProcess = null; resolve({ ok: code === 0, error: code === 0 ? "" : errorText.slice(0, 500) }); });
  });
});
ipcMain.on("overlay-stop-speech", () => {
  if (speechProcess) { try { speechProcess.kill(); } catch {} speechProcess = null; }
});

ipcMain.handle("overlay-toggle-lock", () => ({ locked: setOverlayLocked(!overlayLocked) }));
ipcMain.on("overlay-minimize", () => { if (win && !overlayLocked) win.minimize(); });
ipcMain.on("overlay-close", () => { app.quit(); });
app.whenReady().then(() => {
  createWindow();
  globalShortcut.register("CommandOrControl+Shift+L", () => setOverlayLocked(!overlayLocked));
});
app.on("will-quit", () => globalShortcut.unregisterAll());
app.on("window-all-closed", () => app.quit());
