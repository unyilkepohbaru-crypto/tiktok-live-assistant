package com.unyil.asisten;

import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private TextToSpeech welcomeTts;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(OverlayPlugin.class);
        super.onCreate(savedInstanceState);

        // Sambutan diputar setiap kali aplikasi benar-benar dibuka,
        // bukan saat Activity dibuat ulang karena rotasi/perubahan konfigurasi.
        if (savedInstanceState == null) {
            welcomeTts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && welcomeTts != null) {
                    int languageResult = welcomeTts.setLanguage(new Locale("id", "ID"));
                    if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                        languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        welcomeTts.setLanguage(Locale.getDefault());
                    }
                    welcomeTts.setSpeechRate(0.95f);
                    welcomeTts.setPitch(1.0f);
                    welcomeTts.speak(
                        "Selamat datang di UNYIL ASISTEN",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "unyil-app-welcome"
                    );
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        if (welcomeTts != null) {
            welcomeTts.stop();
            welcomeTts.shutdown();
            welcomeTts = null;
        }
        super.onDestroy();
    }
}
