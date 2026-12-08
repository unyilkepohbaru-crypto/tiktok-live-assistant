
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

  async updateStatus(connected, message) {
    if (!Capacitor.isNativePlatform()) return;

    try {
      await FloatingOverlay.updateStatus({
        connected: connected,
        message: message
      });
    } catch (e) {
      console.error('Gagal update status overlay:', e);
    }
  }
};

// Tombol Sambungkan dari panel melayang
FloatingOverlay.addListener('connectRequested', () => {
  if (typeof window.UnyilLiveConnect === 'function') {
    window.UnyilLiveConnect();
  }
});

// Tombol Putuskan dari panel melayang
FloatingOverlay.addListener('disconnectRequested', () => {
  if (typeof window.UnyilLiveDisconnect === 'function') {
    window.UnyilLiveDisconnect();
  }
});
