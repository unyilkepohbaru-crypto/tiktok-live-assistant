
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

function ambilFotoProfil(event) {
  const kunciFoto = /^(profilePictureUrl|profilePictureUrls|avatarUrl|avatarThumb|urlList|urls)$/i;
  const sudahDilihat = new Set();
  const antrean = [event];

  while (antrean.length) {
    const nilai = antrean.shift();
    if (!nilai || typeof nilai !== "object" || sudahDilihat.has(nilai)) continue;
    sudahDilihat.add(nilai);

    for (const [kunci, isi] of Object.entries(nilai)) {
      if (kunciFoto.test(kunci)) {
        const kandidat = Array.isArray(isi) ? isi : [isi];
        for (const item of kandidat) {
          if (typeof item === "string" && /^https?:\/\//i.test(item.trim())) {
            return item.trim();
          }
        }
        if (isi && typeof isi === "object") antrean.push(isi);
      } else if (isi && typeof isi === "object") {
        antrean.push(isi);
      }
    }
  }
  return "";
}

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
  io.to("desktop-overlay").emit("overlay-live-start", { username, message: "Mengikuti koneksi Chrome @" + username });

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

    // TikTok member payload memakai field user secara langsung (flattened).
    const user = event.user || event;
    const name = user.nickname || user.uniqueId || "Teman";
    const userId = user.uniqueId || user.displayId || name;

    bersihkanRiwayat(session.greetedUsers, 86400000);

    if (session.greetedUsers.has(userId)) return;

    session.greetedUsers.set(userId, Date.now());

    io.to(room).emit("live-event", {
      type: "join",
      eventId: Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10),
      name,
      username: userId,
      profilePictureUrl: ambilFotoProfil(event),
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
      eventId: Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10),
      name,
      profilePictureUrl: ambilFotoProfil(event),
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

    io.to(room).emit("live-event", {
      type: "gift",
      eventId: Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10),
      name: user.nickname || user.uniqueId || "Teman",
      profilePictureUrl: ambilFotoProfil(event),
      username: user.uniqueId || "Teman",
      giftName:
        event.giftDetails?.giftName ||
        event.giftName ||
        "Gift",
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
      eventId: Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10),
      name,
      profilePictureUrl: ambilFotoProfil(event),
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
      eventId: Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10),
      name,
      profilePictureUrl: ambilFotoProfil(event),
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

  // Sinkronkan tampilan overlay dengan saat suara Chrome mulai diputar.
  socket.on("overlay-speech-queued", (data) => {
    if (data?.eventId) io.to("desktop-overlay").emit("overlay-speech-queued", { eventId: String(data.eventId) });
  });
  socket.on("overlay-speech-start", (data) => {
    if (data?.eventId) io.to("desktop-overlay").emit("overlay-speech-start", { eventId: String(data.eventId) });
  });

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

    // Jika Chrome mengganti username, hentikan sesi milik socket ini
    // dan lepaskan room lama agar overlay tidak menerima event akun sebelumnya.
    const previousKey = socket.data.liveKey;
    const previousUsername = socket.data.liveUsername;
    if (previousKey && previousKey !== key) {
      const previousSession = liveSessions.get(previousKey);
      if (previousSession && previousSession.ownerSocketId === socket.id) {
        hentikanSession(previousSession);
      }
      if (previousUsername) socket.leave(roomUsername(previousUsername));
    }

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


  // DESKTOP OVERLAY: otomatis mengikuti sesi yang dihubungkan dari Chrome.
  socket.on("overlay-follow", () => {
    socket.join("desktop-overlay");
    const session = [...liveSessions.values()].find(item => item.connected || item.connecting);
    if (session) {
      socket.emit("overlay-live-start", { username: session.username, message: session.message });
      socket.join(session.room);
      socket.emit("status", { message: session.message, connected: session.connected, connectedAt: session.connectedAt, at: Date.now() });
    } else {
      socket.emit("status", { message: "Menunggu Chrome menghubungkan TikTok LIVE…", connected: false, connectedAt: 0, at: Date.now() });
    }
  });

  // DESKTOP OVERLAY: hanya ikut mendengarkan room, tidak mengambil alih sesi LIVE.
  socket.on("listen-live", (data) => {
    const username = String(data?.handle || "")
      .trim()
      .replace(/^@/, "")
      .slice(0, 40);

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

    // Overlay hanya boleh mendengarkan satu username aktif pada satu waktu.
    if (socket.data.listenUsername) {
      socket.leave(roomUsername(socket.data.listenUsername));
    }
    socket.join(room);
    socket.data.listenKey = key;
    socket.data.listenUsername = username;

    const session = liveSessions.get(key);
    if (session) {
      socket.emit("status", {
        message: session.message,
        connected: session.connected,
        connectedAt: session.connectedAt,
        at: Date.now()
      });
    } else {
      socket.emit("status", {
        message: "Menunggu UNYIL ASISTEN menghubungkan LIVE @" + username,
        connected: false,
        connectedAt: 0,
        at: Date.now()
      });
    }
  });


  // NGOBROL AI UNYIL - permintaan hanya dari klien web yang tersambung ke LIVE
  socket.on("ai-chat-request", async (data) => {
    const key = socket.data.liveKey;
    const session = key ? liveSessions.get(key) : null;
    const viewer = String(data?.username || data?.name || "penonton").slice(0, 80);
    const comment = String(data?.comment || "").trim().slice(0, 500);
    if (!session || !session.connected || !socket.rooms.has(roomUsername(session.username))) {
      socket.emit("ai-chat-reply", { error: "Hubungkan TikTok LIVE terlebih dahulu." });
      return;
    }
    if (!comment) return;
    if (!process.env.OPENAI_API_KEY) {
      socket.emit("ai-chat-reply", { error: "API Key AI belum dipasang di Railway." });
      return;
    }
    const now = Date.now();
    if (session.aiLastAt && now - session.aiLastAt < 6500) return;
    session.aiLastAt = now;
    if (!session.aiHistory) session.aiHistory = new Map();
    const history = session.aiHistory.get(viewer) || [];
    const input = [...history, { role: "user", content: comment }];
    try {
      const response = await fetch("https://api.openai.com/v1/responses", {
        method: "POST",
        headers: { "Authorization": "Bearer " + process.env.OPENAI_API_KEY, "Content-Type": "application/json" },
        body: JSON.stringify({
          model: "gpt-4o-mini",
          instructions: "Kamu UNYIL, teman ngobrol TikTok LIVE yang ceria, ramah, lucu, sopan, dan menggemaskan. Balas dalam Bahasa Indonesia santai atau Jawa Timuran mengikuti bahasa penonton. Jawaban alami dan singkat, maksimal dua kalimat. Tanggapi isi komentar dan boleh bertanya balik agar obrolan berlanjut. Jangan mengaku manusia, jangan mengulang salam terus-menerus, jangan meminta data pribadi, dan jangan memberi instruksi berbahaya.",
          input
        })
      });
      const result = await response.json();
      if (!response.ok) {
        console.error("OpenAI API error:", result?.error?.message || response.status);
        socket.emit("ai-chat-reply", { error: "AI belum bisa menjawab. Periksa API Key dan billing OpenAI." });
        return;
      }
      const answer = String(result.output_text || (result.output || []).flatMap(item => item.content || []).filter(item => item.type === "output_text").map(item => item.text || "").join(" ")).trim().slice(0, 420);
      if (!answer) {
        socket.emit("ai-chat-reply", { error: "AI belum menghasilkan jawaban." });
        return;
      }
      session.aiHistory.set(viewer, [...input, { role: "assistant", content: answer }].slice(-8));
      while (session.aiHistory.size > 80) session.aiHistory.delete(session.aiHistory.keys().next().value);
      if (liveSessions.get(key) === session && socket.connected) socket.emit("ai-chat-reply", { name: viewer, answer });
    } catch (error) {
      console.error("AI chat error:", error?.message || error);
      socket.emit("ai-chat-reply", { error: "Koneksi AI gagal. Coba lagi sebentar." });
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
