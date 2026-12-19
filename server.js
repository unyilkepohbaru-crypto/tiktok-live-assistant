
import express from "express";
import http from "http";
import { Server } from "socket.io";
import {
  TikTokLiveConnection,
  WebcastEvent,
  ControlEvent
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

const liveSessions = new Map();

// RIWAYAT KOMENTAR GLOBAL
const riwayatKomentar = new Map();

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
    message,
    connected: session.connected,
    connectedAt: session.connectedAt,
    at: Date.now()
  });
}

function bersihkanRiwayat(map, batasUmur) {
  const sekarang = Date.now();

  for (const [key, data] of map) {
    const waktu = typeof data === "number"
      ? data
      : data.waktu;

    const umur = typeof data === "number"
      ? batasUmur
      : data.batasUmur;

    if (sekarang - waktu > umur) {
      map.delete(key);
    }
  }

  while (map.size > 5000) {
    map.delete(map.keys().next().value);
  }
}

// CEGAH KOMENTAR LAMA DIBACA ULANG
function komentarSudahDiproses(username, event, userId, comment) {
  const sekarang = Date.now();

  bersihkanRiwayat(riwayatKomentar, 3600000);

  const commentId =
    event?.msgId ||
    event?.messageId ||
    event?.common?.msgId;

  let commentKey;
  let batasUmur;

  if (commentId) {
    commentKey =
      username.toLowerCase() + ":id:" + String(commentId);

    batasUmur = 3600000;
  } else {
    const teks = String(comment)
      .trim()
      .toLowerCase()
      .replace(/\s+/g, " ");

    commentKey =
      username.toLowerCase() +
      ":text:" +
      String(userId).toLowerCase() +
      ":" +
      teks;

    batasUmur = 30000;
  }

  const sebelumnya = riwayatKomentar.get(commentKey);

  if (sebelumnya) {
    const waktu = typeof sebelumnya === "number"
      ? sebelumnya
      : sebelumnya.waktu;

    if (sekarang - waktu < batasUmur) {
      console.log("Komentar duplikat diabaikan:", comment);
      return true;
    }
  }

  riwayatKomentar.set(commentKey, {
    waktu: sekarang,
    batasUmur
  });

  return false;
}

// CEK SESI AKTIF
function sesiAktif(session, key, generation) {
  return (
    liveSessions.get(key) === session &&
    session.generation === generation &&
    session.connected
  );
}

// Menandai LIVE terputus
function tandaiTerputus(session, alasan) {
  if (!session) return;
  if (liveSessions.get(session.key) !== session) return;

  session.generation++;
  session.connected = false;
  session.connecting = false;

  liveSessions.delete(session.key);

  console.log(
    "LIVE TERPUTUS:",
    session.username,
    alasan || "Koneksi TikTok terputus"
  );

  kirimStatus(
    session,
    "LIVE TERPUTUS: " +
    (alasan || "Koneksi TikTok terputus")
  );
}

function hentikanSession(session) {
  if (!session) return;

  session.generation++;
  session.connected = false;
  session.connecting = false;

  if (liveSessions.get(session.key) === session) {
    liveSessions.delete(session.key);
  }

  if (session.connection) {
    try {
      session.connection.disconnect();
    } catch (error) {
      console.log("Disconnect:", error.message);
    }
  }

  kirimStatus(session, "TikTok LIVE diputuskan");
}

async function mulaiLive(username, ownerSocketId) {
  const key = username.toLowerCase();
  const room = roomUsername(username);

  const session = {
    key,
    username,
    room,
    ownerSocketId,
    connection: null,
    connecting: true,
    connected: false,
    connectedAt: 0,
    generation: 1,
    message: "Menghubungkan ke TikTok...",
    greetedUsers: new Map()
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
    enableExtendedGiftInfo: true
  });

  session.connection = connection;

  connection.on(ControlEvent.STREAM_END, (event) => {
    console.log("TikTok LIVE selesai:", username, event);

    tandaiTerputus(
      session,
      "Siaran TikTok telah berakhir atau dihentikan"
    );
  });

  connection.on(ControlEvent.DISCONNECTED, (event) => {
    console.log("TikTok disconnected:", username, event);

    tandaiTerputus(
      session,
      "Koneksi TikTok terputus"
    );
  });

  // ======================================
  // ORANG MASUK
  // ======================================

  connection.on(WebcastEvent.MEMBER, (event) => {
    if (!sesiAktif(session, key, myGeneration)) return;

    const user = event.user || {};
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || name;

    bersihkanRiwayat(session.greetedUsers, 86400000);

    if (session.greetedUsers.has(userId)) return;

    session.greetedUsers.set(userId, Date.now());

    io.to(room).emit("live-event", {
      type: "join",
      name,
      username: userId,
      at: Date.now(),
      connectedAt: session.connectedAt
    });
  });

  // ======================================
  // KOMENTAR
  // ======================================

  connection.on(WebcastEvent.CHAT, (event) => {
    if (!sesiAktif(session, key, myGeneration)) return;

    const user = event.user || {};
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || name;
    const comment = ambilKomentar(event);

    if (!comment) return;

    if (
      komentarSudahDiproses(
        username,
        event,
        userId,
        comment
      )
    ) return;

    io.to(room).emit("live-event", {
      type: "comment",
      name,
      username: userId,
      comment,
      text: comment,
      at: Date.now(),
      connectedAt: session.connectedAt
    });

    console.log("Komentar baru:", name, comment);
  });

  // ======================================
  // GIFT
  // ======================================

  connection.on(WebcastEvent.GIFT, (event) => {
    if (!sesiAktif(session, key, myGeneration)) return;

    const user = event.user || {};
    const details = event.giftDetails || {};
    const giftName =
      event.extendedGiftInfo?.name ||
      event.extendedGiftInfo?.giftName ||
      details.giftName ||
      details.name ||
      event.giftName ||
      event.gift?.name ||
      event.gift?.giftName ||
      (event.giftId != null ? "Gift ID " + event.giftId : "Gift");

    console.log("GIFT EVENT:", JSON.stringify({
      giftName,
      giftId: details.giftId ?? event.giftId ?? details.id ?? null,
      giftType: details.giftType ?? event.giftType ?? null,
      keys: Object.keys(event || {})
    }));

    io.to(room).emit("live-event", {
      type: "gift",
      name: user.nickname || user.uniqueId || "Teman",
      username: user.uniqueId || "Teman",
      giftName,
      giftId:
        event.giftId ??
        event.extendedGiftInfo?.id ??
        details.giftId ??
        details.id ??
        null,
      giftType:
        event.giftType ??
        event.extendedGiftInfo?.giftType ??
        details.giftType ??
        null,
      repeatCount: event.repeatCount || event.giftCount || 1,
      at: Date.now(),
      connectedAt: session.connectedAt
    });
  });

  // ======================================
  // FOLLOW BARU
  // ======================================

  connection.on(WebcastEvent.FOLLOW, (event) => {
    if (!sesiAktif(session, key, myGeneration)) return;

    const user = event.user || {};
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || name;

    console.log("FOLLOW BARU:", name);

    io.to(room).emit("live-event", {
      type: "follow",
      name,
      username: userId,
      at: Date.now(),
      connectedAt: session.connectedAt
    });
  });

  // ======================================
  // SHARE LIVE
  // ======================================

  connection.on(WebcastEvent.SHARE, (event) => {
    if (!sesiAktif(session, key, myGeneration)) return;

    const user = event.user || {};
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || name;

    console.log("LIVE DIBAGIKAN:", name);

    io.to(room).emit("live-event", {
      type: "share",
      name,
      username: userId,
      at: Date.now(),
      connectedAt: session.connectedAt
    });
  });

  connection.on(ControlEvent.ERROR, (error) => {
    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) return;

    console.log("TikTok error:", error);
  });

  try {
    await connection.connect();

    if (
      liveSessions.get(key) !== session ||
      session.generation !== myGeneration
    ) {
      try {
        connection.disconnect();
      } catch (_) {}

      return session;
    }

    session.connecting = false;
    session.connected = true;
    session.connectedAt = Date.now();

    kirimStatus(
      session,
      "Berhasil terhubung ke @" + username
    );

    console.log(
      "LIVE terhubung dengan sesi baru:",
      username,
      session.connectedAt
    );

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

    try {
      connection.disconnect();
    } catch (_) {}

    liveSessions.delete(key);
  }

  return session;
}

// ======================================
// SOCKET.IO
// ======================================

io.on("connection", (socket) => {
  console.log("Aplikasi terhubung:", socket.id);

  socket.on("connect-live", async (data) => {
    const username = String(data?.handle || "")
      .trim()
      .replace(/^@/, "");

    if (!username) {
      socket.emit("status", {
        message: "Masukkan username TikTok terlebih dahulu",
        connected: false,
        connectedAt: 0
      });
      return;
    }

    const key = username.toLowerCase();
    const room = roomUsername(username);

    socket.join(room);
    socket.data.liveKey = key;
    socket.data.liveUsername = username;

    const oldSession = liveSessions.get(key);

    if (
      oldSession &&
      oldSession.ownerSocketId === socket.id
    ) {
      socket.emit("status", {
        message: oldSession.message,
        connected: oldSession.connected,
        connectedAt: oldSession.connectedAt,
        at: Date.now()
      });
      return;
    }

    if (oldSession) {
      console.log("Mengganti sesi LIVE lama:", username);
      hentikanSession(oldSession);
    }

    try {
      await mulaiLive(username, socket.id);
    } catch (error) {
      console.log("Kesalahan mulai LIVE:", error);

      socket.emit("status", {
        message: "Gagal memulai LIVE: " +
          (error?.message || "Kesalahan tidak diketahui"),
        connected: false,
        connectedAt: 0
      });
    }
  });

  socket.on("disconnect-live", (data) => {
    const requested = String(
      data?.handle || socket.data.liveUsername || ""
    ).trim().replace(/^@/, "");

    if (!requested) return;

    const session = liveSessions.get(requested.toLowerCase());

    if (session && session.ownerSocketId === socket.id) {
      hentikanSession(session);
    }
  });

  socket.on("disconnect", (reason) => {
    console.log(
      "Perangkat terputus:",
      socket.id,
      reason,
      "- sesi LIVE server tetap berjalan sampai diganti atau diputus."
    );
  });
});

httpServer.listen(PORT, "0.0.0.0", () => {
  console.log("UNYIL ASISTEN berjalan di port " + PORT);
});
