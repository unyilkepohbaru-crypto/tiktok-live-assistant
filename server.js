import express from "express";
import http from "http";
import { Server } from "socket.io";
import {
  TikTokLiveConnection,
  WebcastEvent
} from "tiktok-live-connector";

const app = express();
const httpServer = http.createServer(app);
const PORT = process.env.PORT || 3000;

app.use(express.json({ limit: "10kb" }));
app.use(express.static("public"));

app.get("/", (_req, res) => {
  res.sendFile(process.cwd() + "/public/index.html");
});

app.get("/health", (_req, res) => {
  res.json({ status: "ok", app: "UNYIL ASISTEN", activation: "disabled" });
});

// SOCKET.IO TANPA TOKEN AKTIVASI
const io = new Server(httpServer, {
  cors: {
    origin: "*",
    methods: ["GET", "POST"]
  },
  transports: ["polling", "websocket"],
  pingInterval: 25000,
  pingTimeout: 20000
});

// MEMBACA KOMENTAR
function ambilKomentar(event) {
  const kemungkinan = [
    event?.comment,
    event?.text,
    event?.message,
    event?.content,
    event?.displayText,
    event?.userMessage,
    event?.common?.text,
    event?.data?.comment,
    event?.data?.text
  ];

  for (const item of kemungkinan) {
    if (typeof item === "string" && item.trim()) return item.trim();
  }
  return "";
}

// KONEKSI PENGGUNA
io.on("connection", (socket) => {
  console.log("Aplikasi terhubung:", socket.id);

  let liveConnection = null;
  let isConnecting = false;
  const greetedUsers = new Map();

  function sendStatus(message) {
    socket.emit("status", { message });
  }

  function stopLive() {
    if (liveConnection) {
      try {
        liveConnection.disconnect();
      } catch (error) {
        console.log("Disconnect:", error.message);
      }
    }
    liveConnection = null;
    isConnecting = false;
  }

  socket.on("connect-live", async (data) => {
    const username = String(data?.handle || "").trim().replace(/^@/, "");

    if (!username) {
      sendStatus("Masukkan username TikTok terlebih dahulu");
      return;
    }

    if (isConnecting) {
      sendStatus("Sedang menghubungkan...");
      return;
    }

    stopLive();
    greetedUsers.clear();
    isConnecting = true;
    sendStatus("Menghubungkan ke TikTok @" + username + "...");

    const connection = new TikTokLiveConnection(username, {
      processInitialData: false,
      fetchRoomInfoOnConnect: true,
      enableExtendedGiftInfo: false
    });

    liveConnection = connection;

    connection.on(WebcastEvent.MEMBER, (event) => {
      if (liveConnection !== connection) return;

      const user = event.user || {};
      const name = user.nickname || user.uniqueId || "Teman";
      const userId = user.uniqueId || name;
      const now = Date.now();

      if (now - (greetedUsers.get(userId) || 0) < 60000) return;
      greetedUsers.set(userId, now);

      socket.emit("live-event", {
        type: "join",
        name,
        username: userId,
        at: now
      });
    });

    connection.on(WebcastEvent.CHAT, (event) => {
      if (liveConnection !== connection) return;

      const user = event.user || {};
      const name = user.nickname || user.uniqueId || "Teman";
      const comment = ambilKomentar(event);

      console.log("EVENT KOMENTAR:", JSON.stringify(event));
      console.log("NAMA:", name);
      console.log("ISI KOMENTAR:", comment);

      if (!comment) return;

      socket.emit("live-event", {
        type: "comment",
        name,
        username: user.uniqueId || "Teman",
        comment,
        text: comment,
        at: Date.now()
      });
      console.log("Komentar dikirim:", comment);
    });

    connection.on(WebcastEvent.GIFT, (event) => {
      if (liveConnection !== connection) return;

      const user = event.user || {};
      socket.emit("live-event", {
        type: "gift",
        name: user.nickname || user.uniqueId || "Teman",
        username: user.uniqueId || "Teman",
        giftName: event.giftDetails?.giftName || event.giftName || "Gift",
        repeatCount: event.repeatCount || event.giftCount || 1,
        at: Date.now()
      });
    });

    connection.on("error", (error) => {
      if (liveConnection !== connection) return;
      console.log("TikTok error:", error);
      sendStatus("Kesalahan TikTok: " + (error?.message || "Tidak diketahui"));
    });

    try {
      await connection.connect();
      if (liveConnection !== connection) return;

      isConnecting = false;
      sendStatus("Berhasil terhubung ke @" + username);
      console.log("Berhasil terhubung ke @" + username);
    } catch (error) {
      if (liveConnection !== connection) return;

      console.log("Koneksi TikTok gagal:", error);
      stopLive();
      sendStatus("Gagal terhubung: " + (error?.message || "Periksa username dan koneksi TikTok"));
    }
  });

  socket.on("disconnect-live", () => {
    stopLive();
    sendStatus("TikTok LIVE diputuskan");
  });

  socket.on("disconnect", (reason) => {
    stopLive();
    console.log("Pengguna terputus:", socket.id, reason);
  });
});

httpServer.listen(PORT, "0.0.0.0", () => {
  console.log("UNYIL ASISTEN berjalan di port " + PORT);
});
