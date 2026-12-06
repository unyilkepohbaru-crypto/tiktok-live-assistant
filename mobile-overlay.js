
const Overlay = {
  async aktifkan() {
    if (!window.Capacitor?.isNativePlatform?.()) {
      alert("Fitur hanya tersedia di APK Android.");
      return;
    }

    try {
      await window.Capacitor.Plugins.FloatingOverlay.show();
    } catch (e) {
      alert("Overlay gagal: " + e.message);
    }
  },

  async hentikan() {
    try {
      await window.Capacitor.Plugins.FloatingOverlay.hide();
    } catch (e) {
      console.error(e);
    }
  }
};

window.UnyilOverlay = Overlay;
