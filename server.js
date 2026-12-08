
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
  res.json({ status: "ok", app: "UNYIL ASISTEN" });
});

const io = new Server(httpServer, {
  cors: { origin: "*", methods: ["GET", "POST"] },
  transports: ["polling", "websocket"],
  pingInterval: 25000,
  pingTimeout: 20000
});

// Koneksi LIVE disimpan di server, bukan di halaman APK.
const liveSessions = new Map();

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
    if (typeof item === "string" && item.trim()) {
      return item.trim();
    }
  }

  return "";
}

function roomUsername(username) {
  return "live:" + username.toLowerCase();
}

function kirimStatus(session, message) {
  session.message = message;

  io.to(session.room).emit("status", {
    message
  });
}

function bersihkanRiwayat(map, batasUmur) {
  const sekarang = Date.now();

  for (const [key, waktu] of map) {
    if (sekarang - waktu > batasUmur) {
      map.delete(key);
    }
  }

  while (map.size > 3000) {
    map.delete(map.keys().next().value);
  }
}

function hentikanSession(session) {
  if (!session) return;

  session.generation++;

  if (session.connection) {
    try {
      session.connection.disconnect();
    } catch (error) {
      console.log("Disconnect:", error.message);
    }
  }

  if (liveSessions.get(session.key) === session) {
    liveSessions.delete(session.key);
  }

  kirimStatus(session, "TikTok LIVE diputuskan");
}

async function mulaiLive(username) {
  const key = username.toLowerCase();
  const room = roomUsername(username);

  const lama = liveSessions.get(key);

  if (lama) {
    return lama;
  }

  const session = {
    key,
    username,
    room,
    connection: null,
    connecting: true,
    connected: false,
    generation: 1,
    message: "Menghubungkan ke TikTok...",
    greetedUsers: new Map(),
    processedComments: new Map()
  };

  liveSessions.set(key, session);

  const myGeneration = session.generation;

  kirimStatus(
    session,
    "Menghubungkan ke TikTok @" + username + "..."
  );

  const connection = new TikTokLiveConnection(username, {
    processInitialData: false,
    fetchRoomInfoOnConnect: true,
    enableExtendedGiftInfo: false
  });

  session.connection = connection;

  connection.on(WebcastEvent.MEMBER, (event) => {
    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return;

    const user = event.user || {};
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || name;
    const now = Date.now();

    bersihkanRiwayat(session.greetedUsers, 86400000);

    if (session.greetedUsers.has(userId)) return;

    session.greetedUsers.set(userId, now);

    io.to(room).emit("live-event", {
      type: "join",
      name,
      username: userId,
      at: now
    });
  });

  connection.on(WebcastEvent.CHAT, (event) => {
    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return;

    const user = event.user || {};
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || name;
    const comment = ambilKomentar(event);

    if (!comment) return;

    bersihkanRiwayat(session.processedComments, 3600000);

    const commentId =
      event.msgId ||
      event.messageId ||
      event.common?.msgId;

    const commentKey = commentId
      ? "id:" + commentId
      : "text:" + userId + ":" + comment;

    if (session.processedComments.has(commentKey)) return;

    session.processedComments.set(commentKey, Date.now());

    io.to(room).emit("live-event", {
      type: "comment",
      name,
      username: userId,
      comment,
      text: comment,
      at: Date.now()
    });

    console.log("Komentar:", name, comment);
  });

  connection.on(WebcastEvent.GIFT, (event) => {
    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return;

    const user = event.user || {};

    io.to(room).emit("live-event", {
      type: "gift",
      name: user.nickname || user.uniqueId || "Teman",
      username: user.uniqueId || "Teman",
      giftName:
        event.giftDetails?.giftName ||
        event.giftName ||
        "Gift",
      repeatCount: event.repeatCount || event.giftCount || 1,
      at: Date.now()
    });
  });

  connection.on("error", (error) => {
    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return;

    console.log("TikTok error:", error);

    kirimStatus(
      session,
      "Kesalahan TikTok: " +
      (error?.message || "Tidak diketahui")
    );
  });

  try {
    await connection.connect();

    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return session;

    session.connecting = false;
    session.connected = true;

    kirimStatus(
      session,
      "Berhasil terhubung ke @" + username
    );

    console.log("LIVE terhubung:", username);

  } catch (error) {
    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return session;

    console.log("Koneksi TikTok gagal:", error);

    session.connecting = false;
    session.connected = false;

    kirimStatus(
      session,
      "Gagal terhubung: " +
      (error?.message || "Periksa username dan koneksi TikTok")
    );

    if (session.connection) {
      try {
        session.connection.disconnect();
      } catch (_) {}
    }

    liveSessions.delete(key);
  }

  return session;
}

io.on("connection", (socket) => {
  console.log("Aplikasi terhubung:", socket.id);

  socket.on("connect-live", async (data) => {
    const username = String(data?.handle || "")
      .trim()
      .replace(/^@/, "");

    if (!username) {
      socket.emit("status", {
        message: "Masukkan username TikTok terlebih dahulu"
      });
      return;
    }

    const key = username.toLowerCase();
    const room = roomUsername(username);

    // Bergabung ke ruang LIVE agar menerima komentar dan gift.
    socket.join(room);
    socket.data.liveKey = key;
    socket.data.liveUsername = username;

    let session = liveSessions.get(key);

    if (session) {
      socket.emit("status", {
        message: session.message
      });

      console.log(
        "Perangkat bergabung ke LIVE yang sudah berjalan:",
        username
      );

      return;
    }

    try {
      await mulaiLive(username);
    } catch (error) {
      console.log("Kesalahan mulai LIVE:", error);

      socket.emit("status", {
        message: "Gagal memulai LIVE: " +
          (error?.message || "Kesalahan tidak diketahui")
      });
    }
  });

  socket.on("disconnect-live", (data) => {
    const requested = String(
      data?.handle || socket.data.liveUsername || ""
    ).trim().replace(/^@/, "");

    if (!requested) {
      socket.emit("status", {
        message: "Username LIVE tidak ditemukan"
      });
      return;
    }

    const session = liveSessions.get(requested.toLowerCase());

    if (session) {
      hentikanSession(session);
    }
  });

  socket.on("disconnect", (reason) => {
    // PENTING:
    // Jangan hentikan koneksi TikTok ketika halaman APK terputus.
    console.log(
      "Perangkat terputus:",
      socket.id,
      reason,
      "- koneksi LIVE server tetap berjalan."
    );
  });
});

httpServer.listen(PORT, "0.0.0.0", () => {
  console.log("UNYIL ASISTEN berjalan di port " + PORT);
});
