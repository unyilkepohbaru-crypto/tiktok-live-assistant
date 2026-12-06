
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

// Setiap pengguna memiliki koneksi TikTok sendiri
io.on("connection", (socket) => {
  let liveConnection = null;
  let activeHandle = null;
  let isConnecting = false;

  const greetedUsers = new Map();

  function sendStatus(state, message) {
    socket.emit("status", { state, message });
  }

  function stopConnection() {
    const oldConnection = liveConnection;

    liveConnection = null;
    activeHandle = null;
    isConnecting = false;
    greetedUsers.clear();

    if (oldConnection) {
      try {
        oldConnection.disconnect();
      } catch (error) {
        console.log("Disconnect:", error.message);
      }
    }
  }

  socket.emit("status", {
    state: "idle",
    message: "Siap dihubungkan."
  });

  socket.on("connect-live", async ({ handle } = {}) => {
    const username = String(handle || "")
      .trim()
      .replace(/^@/, "");

    if (!/^[A-Za-z0-9._]{2,24}$/.test(username)) {
      sendStatus("error", "Username TikTok tidak valid.");
      return;
    }

    if (isConnecting) {
      sendStatus("error", "Sedang menghubungkan. Tunggu sebentar.");
      return;
    }

    stopConnection();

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
      const previous = greetedUsers.get(id);

      if (previous && now - previous < 60000) return;

      greetedUsers.set(id, now);

      // Aktivitas hanya dikirim ke pemilik koneksi ini
      socket.emit("live-event", {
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

      socket.emit("live-event", {
        type: "comment",
        name,
        username: user.uniqueId || user.displayId || "",
        comment: event.comment || event.content || "",
        at: Date.now()
      });
    });

    connection.on("disconnected", () => {
      if (liveConnection !== connection) return;

      liveConnection = null;
      activeHandle = null;
      isConnecting = false;

      sendStatus("disconnected", "Koneksi LIVE terputus.");
    });

    try {
      await connection.connect();

      if (liveConnection !== connection) return;

      isConnecting = false;

      sendStatus(
        "connected",
        `Berhasil terhubung ke LIVE @${username}!`
      );
    } catch (error) {
      console.error("TikTok connection error:", error);

      if (liveConnection === connection) {
        stopConnection();
      }

      sendStatus(
        "error",
        `Gagal terhubung: ${error?.message || "Kesalahan tidak diketahui"}`
      );
    }
  });

  socket.on("disconnect-live", () => {
    stopConnection();
    sendStatus("idle", "Koneksi LIVE dihentikan.");
  });

  // Tutup koneksi TikTok ketika pengguna menutup website
  socket.on("disconnect", () => {
    stopConnection();
  });
});

httpServer.listen(PORT, "0.0.0.0", () => {
  console.log(`TikTok Live Assistant berjalan di port ${PORT}`);
});
