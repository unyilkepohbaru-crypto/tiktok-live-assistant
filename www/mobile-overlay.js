
import { registerPlugin, Capacitor } from '@capacitor/core';

const FloatingOverlay = registerPlugin('FloatingOverlay');

window.UnyilOverlay = {
  async aktifkan() {
    if (!Capacitor.isNativePlatform()) {
      alert('Fitur hanya tersedia di APK Android.');
      return;
    }

    try {
      await FloatingOverlay.show();
    } catch (e) {
      alert('Overlay gagal: ' + e.message);
    }
  },

  async hentikan() {
    try {
      await FloatingOverlay.hide();
    } catch (e) {
      alert('Gagal menghentikan overlay: ' + e.message);
    }
  },

  async updateStatus(connected, message, handle = '') {
    if (!Capacitor.isNativePlatform()) return;

    try {
      await FloatingOverlay.updateStatus({
        connected,
        message,
        handle
      });
    } catch (e) {
      console.error('Gagal update status overlay:', e);
    }
  }
};

// Username dari gelembung masuk ke APK
FloatingOverlay.addListener('connectRequested', (data) => {
  const handle = String(data?.handle || '')
    .trim()
    .replace(/^@/, '');

  if (!handle) {
    alert('Username dari gelembung masih kosong.');
    return;
  }

  const input = document.getElementById('username');

  if (input) {
    input.value = handle;

    // Simpan agar tidak perlu mengetik ulang
    if (typeof window.UnyilSaveSettings === 'function') {
      window.UnyilSaveSettings();
    }
  }

  if (typeof window.UnyilLiveConnect === 'function') {
    window.UnyilLiveConnect();
  }
});

// Perintah putuskan dari gelembung
FloatingOverlay.addListener('disconnectRequested', () => {
  if (typeof window.UnyilLiveDisconnect === 'function') {
    window.UnyilLiveDisconnect();
  }
});
