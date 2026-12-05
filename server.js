
import express from "express";
import http from "http";
import { Server } from "socket.io";
import { TikTokLiveConnection, WebcastEvent } from "tiktok-live-connector";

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

io.on("connection", (socket) => {
  socket.emit("status", {
    state: "idle",
    message: "Siap dihubungkan."
  });

  socket.on("connect-live", async ({ handle } = {}) => {
    const cleanHandle = String(handle || "")
      .trim()
      .replace(/^@/, "");

    if (!/^[A-Za-z0-9._]{2,24}$/.test(cleanHandle)) {
      socket.emit("status", {
        state: "error",
        message: "Username TikTok tidak valid."
      });
      return;
    }

    try {
      if (liveConnection) {
        try {
          await liveConnection.disconnect();
        } catch {}
        liveConnection = null;
      }

      activeHandle = cleanHandle;
      liveConnection = new TikTokLiveConnection(cleanHandle);

      liveConnection.on(WebcastEvent.MEMBER, (event) => {
        const user = event.user || {};

        io.emit("live-event", {
          type: "join",
          name:
            user.nickname ||
            user.displayId ||
            user.uniqueId ||
            "Teman baru",
          username: user.uniqueId || user.displayId || "",
          at: Date.now()
        });
      });

      liveConnection.on(WebcastEvent.CHAT, (event) => {
        const user = event.user || {};

        io.emit("live-event", {
          type: "comment",
          name:
            user.nickname ||
            user.displayId ||
            "Penonton",
          username: user.uniqueId || user.displayId || "",
          comment: event.comment || event.content || "",
          at: Date.now()
        });
      });

      liveConnection.on("disconnected", () => {
        io.emit("status", {
          state: "disconnected",
          message: "Koneksi LIVE terputus."
        });
      });

      await liveConnection.connect();

      io.emit("status", {
        state: "connected",
        message: `Terhubung ke LIVE @${cleanHandle}.`
      });

    } catch (error) {
      io.emit("status", {
        state: "error",
        message: `Gagal terhubung: ${
          error?.message || "Periksa username dan status LIVE."
        }`
      });

      if (liveConnection) {
        try {
          await liveConnection.disconnect();
        } catch {}
        liveConnection = null;
      }

      activeHandle = null;
    }
  });

  socket.on("disconnect-live", async () => {
    if (liveConnection) {
      try {
        await liveConnection.disconnect();
      } catch {}

      liveConnection = null;
    }

    activeHandle = null;

    io.emit("status", {
      state: "idle",
      message: "Koneksi dihentikan."
    });
  });
});

httpServer.listen(PORT, () => {
  console.log(
    `TikTok Live Assistant berjalan di port ${PORT}`
  );
});
