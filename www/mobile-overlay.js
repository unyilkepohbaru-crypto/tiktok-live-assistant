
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
      console.error('Overlay gagal:', e);
      throw e;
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
  },

  async simpanPengaturan(settings) {
    if (!Capacitor.isNativePlatform()) return;

    try {
      await FloatingOverlay.saveSettings({ settings });
    } catch (e) {
      console.error('Gagal menyimpan pengaturan Android:', e);
    }
  },

  async ambilPengaturan() {
    if (!Capacitor.isNativePlatform()) return null;

    try {
      const result = await FloatingOverlay.getSettings();
      return result?.settings || null;
    } catch (e) {
      console.error('Gagal mengambil pengaturan Android:', e);
      return null;
    }
  }
};

// Sinkronkan pengaturan Android dengan halaman APK
window.addEventListener('load', async () => {
  if (!Capacitor.isNativePlatform()) return;

  const settings = await window.UnyilOverlay.ambilPengaturan();

  if (settings) {
    try {
      const lama = JSON.parse(
        localStorage.getItem('unyilSettings') || '{}'
      );

      localStorage.setItem(
        'unyilSettings',
        JSON.stringify({ ...lama, ...settings })
      );

      if (typeof window.UnyilLoadSettings === 'function') {
        window.UnyilLoadSettings();
      }
    } catch (e) {
      console.error(e);
    }
  }
});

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
