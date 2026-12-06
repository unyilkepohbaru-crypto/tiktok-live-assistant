
import express from "express";
import http from "http";
import { Server } from "socket.io";
import {
  TikTokLiveConnection,
  WebcastEvent
} from "tiktok-live-connector";

const app = express();
const httpServer = http.createServer(app);
const io = new Server(httpServer);

const PORT = process.env.PORT || 3000;

app.use(express.static("public"));

app.get("/", (_req, res) => {
  res.sendFile(process.cwd() + "/public/index.html");
});

app.get("/health", (_req, res) => {
  res.json({ ok: true });
});

let liveConnection = null;
let activeHandle = null;
let isConnecting = false;

const greetedUsers = new Map();

function sendStatus(state, message) {
  io.emit("status", { state, message });
}

function stopConnection() {
  if (liveConnection) {
    try {
      liveConnection.disconnect();
    } catch (error) {
      console.log("Disconnect:", error.message);
    }
  }

  liveConnection = null;
  activeHandle = null;
  isConnecting = false;
}

io.on("connection", (socket) => {
  socket.emit("status", {
    state: liveConnection ? "connected" : "idle",
    message: liveConnection
      ? `Terhubung ke LIVE @${activeHandle}`
      : "Siap dihubungkan."
  });

  socket.on("connect-live", async ({ handle } = {}) => {
    const username = String(handle || "")
      .trim()
      .replace(/^@/, "");

    if (!/^[A-Za-z0-9._]{2,24}$/.test(username)) {
      socket.emit("status", {
        state: "error",
        message: "Username TikTok tidak valid."
      });
      return;
    }

    if (isConnecting) {
      socket.emit("status", {
        state: "error",
        message: "Sedang mencoba menghubungkan. Tunggu sebentar."
      });
      return;
    }

    try {
      stopConnection();
      greetedUsers.clear();

      isConnecting = true;
      activeHandle = username;

      sendStatus("connecting", `Menghubungkan ke @${username}...`);

      const connection = new TikTokLiveConnection(username, {
        processInitialData: false,
        fetchRoomInfoOnConnect: true,
        enableExtendedGiftInfo: false
      });

      liveConnection = connection;

      connection.on(WebcastEvent.MEMBER, (event) => {
        if (liveConnection !== connection) return;

        const user = event.user || {};

        const name =
          user.nickname ||
          user.displayId ||
          user.uniqueId ||
          "Teman baru";

        const id =
          user.uniqueId ||
          user.displayId ||
          name;

        const now = Date.now();
        const lastGreeted = greetedUsers.get(id);

        if (lastGreeted && now - lastGreeted < 60000) {
          return;
        }

        greetedUsers.set(id, now);

        io.emit("live-event", {
          type: "join",
          name,
          username: id,
          at: now
        });
      });

      connection.on(WebcastEvent.CHAT, (event) => {
        if (liveConnection !== connection) return;

        const user = event.user || {};

        const name =
          user.nickname ||
          user.displayId ||
          "Penonton";

        io.emit("live-event", {
          type: "comment",
          name,
          username: user.uniqueId || user.displayId || "",
          comment: event.comment || event.content || "",
          at: Date.now()
        });
      });

      connection.on("disconnected", () => {
        if (liveConnection !== connection) return;

        stopConnection();
        sendStatus("disconnected", "Koneksi LIVE terputus.");
      });

      await connection.connect();

      if (liveConnection !== connection) return;

      isConnecting = false;

      sendStatus(
        "connected",
        `Berhasil terhubung ke LIVE @${username}!`
      );

    } catch (error) {
      console.error("TikTok connection error:", error);

      stopConnection();

      sendStatus(
        "error",
        `Gagal terhubung: ${error?.message || "Kesalahan tidak diketahui"}`
      );
    }
  });

  socket.on("disconnect-live", () => {
    stopConnection();
    greetedUsers.clear();
    sendStatus("idle", "Koneksi LIVE dihentikan.");
  });
});

httpServer.listen(PORT, "0.0.0.0", () => {
  console.log(`TikTok Live Assistant berjalan di port ${PORT}`);
});
