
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

function sendStatus(state, message) {
  io.emit("status", { state, message });
}

function getAvatar(user) {
  const picture = user?.profilePicture;
  if (typeof picture === "string") return picture;
  if (picture?.urlList?.length) return picture.urlList[0];
  if (user?.avatarThumb?.urlList?.length) {
    return user.avatarThumb.urlList[0];
  }
  return "";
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
        message: "Sedang mencoba menghubungkan."
      });
      return;
    }

    try {
      stopConnection();
      isConnecting = true;
      activeHandle = username;

      sendStatus("connecting", `Menghubungkan ke @${username}...`);

      liveConnection = new TikTokLiveConnection(username, {
        processInitialData: false,
        fetchRoomInfoOnConnect: true,
        enableExtendedGiftInfo: true
      });

      liveConnection.on(WebcastEvent.MEMBER, (event) => {
        const user = event.user || {};
        const name = user.nickname || user.displayId ||
          user.uniqueId || "Teman baru";

        io.emit("live-event", {
          type: "join",
          name,
          username: user.uniqueId || user.displayId || "",
          avatar: getAvatar(user),
          at: Date.now()
        });
      });

      liveConnection.on(WebcastEvent.CHAT, (event) => {
        const user = event.user || {};
        const name = user.nickname || user.displayId || "Penonton";

        io.emit("live-event", {
          type: "comment",
          name,
          username: user.uniqueId || user.displayId || "",
          comment: event.comment || event.content || "",
          at: Date.now()
        });
      });

      liveConnection.on(WebcastEvent.GIFT, (event) => {
        const user = event.user || {};
        const gift = event.giftDetails || {};
        const name = user.nickname || user.displayId ||
          user.uniqueId || "Penonton";

        io.emit("live-event", {
          type: "gift",
          name,
          username: user.uniqueId || user.displayId || "",
          avatar: getAvatar(user),
          giftName: gift.giftName || event.giftName || "Gift",
          repeatCount: event.repeatCount || 1,
          at: Date.now()
        });
      });

      liveConnection.on("disconnected", () => {
        sendStatus("disconnected", "Koneksi LIVE terputus.");
        liveConnection = null;
        activeHandle = null;
        isConnecting = false;
      });

      await liveConnection.connect();
      isConnecting = false;
      sendStatus("connected", `Berhasil terhubung ke LIVE @${username}!`);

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
    sendStatus("idle", "Koneksi LIVE dihentikan.");
  });
});

httpServer.listen(PORT, "0.0.0.0", () => {
  console.log(`TikTok Live Assistant berjalan di port ${PORT}`);
});
