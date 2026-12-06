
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
  }
};
