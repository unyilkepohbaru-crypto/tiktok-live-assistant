
package com.unyil.asisten;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import android.speech.tts.TextToSpeech;

import android.media.MediaPlayer;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

public class FloatingService extends Service {

    private static final String CHANNEL_ID = "unyil_overlay";

    private static final String ACTION_CONNECT =
        "com.unyil.asisten.CONNECT_LIVE";

    private static final String ACTION_DISCONNECT =
        "com.unyil.asisten.DISCONNECT_LIVE";

    private static final String ACTION_STATUS =
        "com.unyil.asisten.LIVE_STATUS";

    private static final String ACTION_SETTINGS =
        "com.unyil.asisten.SETTINGS_CHANGED";

    private WindowManager windowManager;

    private LinearLayout panel;
    private LinearLayout content;
    private TextView bubble;
    private TextView liveStatus;
    private TextView youtubeStatus;

    private EditText usernameInput;
    private EditText youtubeUrlInput;

    private WebView youtubeWebView;

    private TextToSpeech tts;
    private boolean ttsReady = false;

    private MediaPlayer mediaPlayer;

    private boolean panelVisible = false;
    private boolean liveConnected = false;

    private String currentHandle = "";

    private final ArrayList<File> soundFiles =
        new ArrayList<>();

    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams panelParams;

    private BroadcastReceiver statusReceiver;

    @Override
    public void onCreate() {
        super.onCreate();

        windowManager =
            (WindowManager) getSystemService(WINDOW_SERVICE);

        if (Build.VERSION.SDK_INT >= 23 &&
            !Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }

        buatNotification();
        mulaiTTS();
        daftarkanReceiver();
        buatGelembung();
    }

    private int dp(float value) {
        return (int) (
            value * getResources()
                .getDisplayMetrics().density + 0.5f
        );
    }

    private void buatNotification() {
        NotificationManager manager =
            (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel =
                new NotificationChannel(
                    CHANNEL_ID,
                    "UNYIL ASISTEN",
                    NotificationManager.IMPORTANCE_LOW
                );

            manager.createNotificationChannel(channel);
        }

        Notification notification;

        if (Build.VERSION.SDK_INT >= 26) {
            notification = new Notification.Builder(
                this, CHANNEL_ID
            )
                .setContentTitle("UNYIL ASISTEN aktif")
                .setContentText("Gelembung UNYIL berjalan")
                .setSmallIcon(
                    android.R.drawable.ic_dialog_info
                )
                .build();
        } else {
            notification = new Notification.Builder(this)
                .setContentTitle("UNYIL ASISTEN aktif")
                .setContentText("Gelembung UNYIL berjalan")
                .setSmallIcon(
                    android.R.drawable.ic_dialog_info
                )
                .build();
        }

        startForeground(101, notification);
    }

    private TextView judul(String text) {
        TextView view = new TextView(this);

        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(17);
        view.setTypeface(null, 1);
        view.setPadding(0, dp(12), 0, dp(8));

        return view;
    }

    private TextView teks(String text) {
        TextView view = new TextView(this);

        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(12);
        view.setPadding(0, dp(5), 0, dp(5));

        return view;
    }

    private Button tombol(String text, int color) {
        Button button = new Button(this);

        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(12);

        button.setBackgroundTintList(
            android.content.res.ColorStateList.valueOf(color)
        );

        return button;
    }

    private EditText input(String hint) {
        EditText edit = new EditText(this);

        edit.setHint(hint);
        edit.setTextColor(Color.WHITE);
        edit.setHintTextColor(Color.LTGRAY);
        edit.setTextSize(13);
        edit.setSingleLine(true);

        return edit;
    }

    private LinearLayout.LayoutParams lebarPenuh(int height) {
        return new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            height
        );
    }

    private void buatGelembung() {
        bubble = new TextView(this);

        bubble.setText("U");
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(23);
        bubble.setTypeface(null, 1);
        bubble.setGravity(Gravity.CENTER);
        bubble.setBackgroundColor(0xFF087FA8);
        bubble.setPadding(
            dp(17), dp(12), dp(17), dp(12)
        );

        bubbleParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );

        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = dp(10);
        bubbleParams.y = dp(150);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            int startX;
            int startY;
            float touchX;
            float touchY;
            boolean moved;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                switch (event.getAction()) {

                    case MotionEvent.ACTION_DOWN:
                        startX = bubbleParams.x;
                        startY = bubbleParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        moved = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (
                            event.getRawX() - touchX
                        );

                        int dy = (int) (
                            event.getRawY() - touchY
                        );

                        if (Math.abs(dx) > dp(5) ||
                            Math.abs(dy) > dp(5)) {
                            moved = true;
                        }

                        bubbleParams.x = startX + dx;
                        bubbleParams.y = startY + dy;

                        windowManager.updateViewLayout(
                            bubble, bubbleParams
                        );

                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            tampilkanPanel();
                        }
                        return true;
                }

                return false;
            }
        });

        windowManager.addView(bubble, bubbleParams);
    }

    private void tampilkanPanel() {
        if (panelVisible) {
            tutupPanel();
            return;
        }

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(
            dp(12), dp(10), dp(12), dp(10)
        );
        panel.setBackgroundColor(0xFF17212B);

        TextView header = judul("UNYIL ASISTEN");

        panel.addView(header);

        Button closePanel = tombol(
            "TUTUP PANEL", 0xFFB83232
        );

        closePanel.setOnClickListener(v -> tutupPanel());

        panel.addView(closePanel);

        ScrollView scroll = new ScrollView(this);

        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        scroll.addView(content);

        panel.addView(
            scroll,
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1
            )
        );

        buildLive(content);
        buildYouTube(content);
        buildTTS(content);
        buildSoundBoard(content);

        panelParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            (int) (
                getResources().getDisplayMetrics().heightPixels
                * 0.88
            ),
            Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );

        panelParams.gravity = Gravity.CENTER;
        panelParams.width = (int) (
            getResources().getDisplayMetrics().widthPixels
            * 0.94
        );

        windowManager.addView(panel, panelParams);

        panelVisible = true;
    }

    // =========================
    // TIKTOK LIVE
    // =========================

    private void buildLive(LinearLayout content) {
        content.addView(judul("🔴 TIKTOK LIVE"));

        liveStatus = teks(
            liveConnected
                ? "Status: TERHUBUNG"
                : "Status: BELUM TERHUBUNG"
        );

        content.addView(liveStatus);

        usernameInput = input("Username TikTok tanpa @");

        currentHandle = getSharedPreferences(
            "unyil_data", MODE_PRIVATE
        ).getString("username", "");

        usernameInput.setText(currentHandle);

        content.addView(usernameInput);

        Button connect = tombol(
            "HUBUNGKAN LIVE", 0xFF087F45
        );

        Button disconnect = tombol(
            "PUTUSKAN LIVE", 0xFFB83232
        );

        content.addView(connect);
        content.addView(disconnect);

        connect.setOnClickListener(v -> {
            String handle = usernameInput.getText()
                .toString().trim().replace("@", "");

            if (handle.isEmpty()) {
                usernameInput.setError(
                    "Masukkan username TikTok"
                );
                return;
            }

            currentHandle = handle;

            getSharedPreferences(
                "unyil_data", MODE_PRIVATE
            ).edit()
                .putString("username", handle)
                .apply();

            Intent intent = new Intent(ACTION_CONNECT);
            intent.setPackage(getPackageName());
            intent.putExtra("handle", handle);

            sendBroadcast(intent);

            liveStatus.setText(
                "Status: Meminta koneksi LIVE..."
            );
        });

        disconnect.setOnClickListener(v -> {
            Intent intent = new Intent(ACTION_DISCONNECT);
            intent.setPackage(getPackageName());

            sendBroadcast(intent);

            liveConnected = false;

            liveStatus.setText(
                "Status: Memutuskan LIVE..."
            );
        });
    }

    private void daftarkanReceiver() {
        statusReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(
                Context context, Intent intent
            ) {
                String action = intent.getAction();

                if (ACTION_STATUS.equals(action)) {
                    liveConnected = intent.getBooleanExtra(
                        "connected", false
                    );

                    String message = intent.getStringExtra(
                        "message"
                    );

                    String handle = intent.getStringExtra(
                        "handle"
                    );

                    if (handle != null &&
                        !handle.isEmpty()) {
                        currentHandle = handle;
                    }

                    if (liveStatus != null) {
                        liveStatus.setText(
                            "Status: " +
                            (message == null
                                ? (liveConnected
                                    ? "TERHUBUNG"
                                    : "TERPUTUS")
                                : message)
                        );
                    }

                } else if (ACTION_SETTINGS.equals(action)) {
                    muatPengaturan();
                }
            }
        };

        IntentFilter filter = new IntentFilter();

        filter.addAction(ACTION_STATUS);
        filter.addAction(ACTION_SETTINGS);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                statusReceiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED
            );
        } else {
            registerReceiver(statusReceiver, filter);
        }
    }

    // =========================
    // YOUTUBE
    // =========================

    private void buildYouTube(LinearLayout content) {
        content.addView(judul("▶ YOUTUBE"));

        youtubeStatus = teks("YouTube siap dibuka.");
        content.addView(youtubeStatus);

        youtubeUrlInput = input(
            "Cari video atau tempel link YouTube"
        );

        content.addView(youtubeUrlInput);

        LinearLayout buttons = new LinearLayout(this);

        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button openButton = tombol(
            "BUKA", 0xFFB83232
        );

        Button homeButton = tombol(
            "BERANDA", 0xFF46556B
        );

        Button closeButton = tombol(
            "TUTUP", 0xFF087FA8
        );

        Button[] list = {
            openButton, homeButton, closeButton
        };

        for (Button button : list) {
            LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                    0, dp(44), 1
                );

            params.setMargins(
                dp(2), 0, dp(2), 0
            );

            buttons.addView(button, params);
        }

        content.addView(buttons);

        Button backButton = tombol(
            "◀ KEMBALI", 0xFF46556B
        );

        LinearLayout.LayoutParams backParams =
            lebarPenuh(dp(42));

        backParams.setMargins(
            0, dp(5), 0, dp(5)
        );

        content.addView(backButton, backParams);

        youtubeWebView = new WebView(this);

        WebSettings settings =
            youtubeWebView.getSettings();

        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(true);

        youtubeWebView.setVerticalScrollBarEnabled(true);
        youtubeWebView.setHorizontalScrollBarEnabled(false);
        youtubeWebView.setNestedScrollingEnabled(true);

        youtubeWebView.setOverScrollMode(
            View.OVER_SCROLL_IF_CONTENT_SCROLLS
        );

        youtubeWebView.setWebViewClient(
            new WebViewClient() {
                @Override
                public void onPageStarted(
                    WebView view,
                    String url,
                    android.graphics.Bitmap favicon
                ) {
                    youtubeStatus.setText(
                        "Memuat YouTube..."
                    );
                }

                @Override
                public void onPageFinished(
                    WebView view, String url
                ) {
                    youtubeStatus.setText(
                        "YouTube siap digunakan."
                    );
                }
            }
        );

        youtubeWebView.setWebChromeClient(
            new WebChromeClient()
        );

        // Agar sentuhan YouTube tidak direbut ScrollView.
        youtubeWebView.setOnTouchListener(
            (view, event) -> {
                ViewParent parent = view.getParent();

                if (parent != null) {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                        case MotionEvent.ACTION_MOVE:
                            parent.requestDisallowInterceptTouchEvent(
                                true
                            );
                            break;

                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            parent.requestDisallowInterceptTouchEvent(
                                false
                            );
                            break;
                    }
                }

                return false;
            }
        );

        LinearLayout.LayoutParams webParams =
            new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(400)
            );

        webParams.setMargins(
            0, dp(8), 0, dp(8)
        );

        content.addView(youtubeWebView, webParams);

        youtubeWebView.loadUrl(
            "https://m.youtube.com/"
        );

        openButton.setOnClickListener(v -> {
            String input = youtubeUrlInput.getText()
                .toString().trim();

            if (input.isEmpty()) {
                youtubeUrlInput.setError(
                    "Masukkan link atau kata pencarian"
                );
                return;
            }

            String url;

            if (input.startsWith("https://") ||
                input.startsWith("http://")) {

                Uri uri = Uri.parse(input);
                String host = uri.getHost();

                if (host == null ||
                    !(host.equalsIgnoreCase("youtube.com") ||
                      host.toLowerCase().endsWith(
                          ".youtube.com"
                      ) ||
                      host.equalsIgnoreCase("youtu.be"))) {

                    youtubeStatus.setText(
                        "Gunakan link YouTube yang valid."
                    );
                    return;
                }

                url = input;

            } else {
                url =
                    "https://m.youtube.com/results?search_query="
                    + Uri.encode(input);
            }

            youtubeStatus.setText(
                "Membuka YouTube..."
            );

            youtubeWebView.loadUrl(url);

            hideYouTubeKeyboard();
        });

        homeButton.setOnClickListener(v -> {
            youtubeWebView.loadUrl(
                "https://m.youtube.com/"
            );
        });

        backButton.setOnClickListener(v -> {
            if (youtubeWebView.canGoBack()) {
                youtubeWebView.goBack();
            } else {
                youtubeWebView.loadUrl(
                    "https://m.youtube.com/"
                );
            }
        });

        closeButton.setOnClickListener(v -> {
            youtubeWebView.stopLoading();
            youtubeWebView.loadUrl("about:blank");

            youtubeStatus.setText(
                "YouTube ditutup."
            );
        });
    }

    private void hideYouTubeKeyboard() {
        if (youtubeUrlInput == null) return;

        InputMethodManager imm =
            (InputMethodManager) getSystemService(
                INPUT_METHOD_SERVICE
            );

        if (imm != null) {
            imm.hideSoftInputFromWindow(
                youtubeUrlInput.getWindowToken(), 0
            );
        }

        youtubeUrlInput.clearFocus();
    }

    // =========================
    // TEXT TO SPEECH
    // =========================

    private void mulaiTTS() {
        tts = new TextToSpeech(
            getApplicationContext(),
            status -> {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true;

                    tts.setLanguage(
                        new Locale("id", "ID")
                    );
                }
            }
        );
    }

    private void buildTTS(LinearLayout content) {
        content.addView(judul("🔊 PENGATURAN TTS"));

        content.addView(teks(
            "Tes suara pembaca otomatis."
        ));

        TextView volumeLabel = teks(
            "Volume suara"
        );

        content.addView(volumeLabel);

        SeekBar volume = new SeekBar(this);
        volume.setMax(100);
        volume.setProgress(80);

        content.addView(volume);

        TextView speedLabel = teks(
            "Kecepatan suara"
        );

        content.addView(speedLabel);

        SeekBar speed = new SeekBar(this);
        speed.setMax(20);
        speed.setProgress(10);

        content.addView(speed);

        EditText testText = input(
            "Tulis kalimat untuk tes suara"
        );

        content.addView(testText);

        Button test = tombol(
            "TES SUARA", 0xFF087F45
        );

        content.addView(test);

        test.setOnClickListener(v -> {
            String text = testText.getText()
                .toString().trim();

            if (text.isEmpty()) {
                text = "Halo, selamat datang di UNYIL ASISTEN.";
            }

            if (!ttsReady || tts == null) {
                Toast.makeText(
                    this,
                    "Mesin suara belum siap",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }

            float vol = volume.getProgress() / 100f;
            float rate = 0.5f +
                (speed.getProgress() / 10f);

            tts.setSpeechRate(rate);

            android.os.Bundle params =
                new android.os.Bundle();

            params.putFloat(
                TextToSpeech.Engine.KEY_PARAM_VOLUME,
                vol
            );

            tts.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                params,
                "unyil_test"
            );
        });

        Button stop = tombol(
            "HENTIKAN SUARA", 0xFFB83232
        );

        content.addView(stop);

        stop.setOnClickListener(v -> {
            if (tts != null) {
                tts.stop();
            }
        });
    }

    private void muatPengaturan() {
        // Pengaturan aplikasi utama disimpan melalui
        // OverlayPlugin pada SharedPreferences unyil_data.
    }

    // =========================
    // SOUND BOARD
    // =========================

    private void buildSoundBoard(LinearLayout content) {
        content.addView(judul("🎵 SOUND BOARD"));

        content.addView(teks(
            "Letakkan file MP3 di folder soundboard."
        ));

        content.addView(teks(
            "Folder: Android/data/com.unyil.asisten/files/soundboard"
        ));

        Button refresh = tombol(
            "MUAT ULANG SOUND", 0xFF087FA8
        );

        content.addView(refresh);

        LinearLayout soundList = new LinearLayout(this);

        soundList.setOrientation(
            LinearLayout.VERTICAL
        );

        content.addView(soundList);

        refresh.setOnClickListener(v -> {
            tampilkanDaftarSound(soundList);
        });

        tampilkanDaftarSound(soundList);

        Button stop = tombol(
            "STOP SOUND", 0xFFB83232
        );

        content.addView(stop);

        stop.setOnClickListener(v -> hentikanSound());
    }

    private void tampilkanDaftarSound(
        LinearLayout soundList
    ) {
        soundList.removeAllViews();
        soundFiles.clear();

        File folder = new File(
            getExternalFilesDir(null),
            "soundboard"
        );

        if (!folder.exists()) {
            folder.mkdirs();
        }

        File[] files = folder.listFiles();

        if (files == null || files.length == 0) {
            soundList.addView(teks(
                "Belum ada file MP3. Masukkan file ke folder soundboard."
            ));
            return;
        }

        for (File file : files) {
            String name = file.getName().toLowerCase();

            if (!name.endsWith(".mp3") &&
                !name.endsWith(".wav") &&
                !name.endsWith(".ogg")) {
                continue;
            }

            soundFiles.add(file);

            Button play = tombol(
                "▶ " + file.getName(),
                0xFF46556B
            );

            soundList.addView(play);

            play.setOnClickListener(v -> mainkanSound(file));
        }
    }

    private void mainkanSound(File file) {
        try {
            hentikanSound();

            mediaPlayer = new MediaPlayer();

            mediaPlayer.setDataSource(
                file.getAbsolutePath()
            );

            mediaPlayer.setOnPreparedListener(
                MediaPlayer::start
            );

            mediaPlayer.setOnCompletionListener(
                player -> hentikanSound()
            );

            mediaPlayer.prepareAsync();

        } catch (Exception e) {
            Toast.makeText(
                this,
                "Gagal memutar sound: " + e.getMessage(),
                Toast.LENGTH_LONG
            ).show();
        }
    }

    private void hentikanSound() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }

                mediaPlayer.release();

            } catch (Exception ignored) {}

            mediaPlayer = null;
        }
    }

    // =========================
    // TUTUP DAN LIFECYCLE
    // =========================

    private void tutupPanel() {
        if (!panelVisible) return;

        if (youtubeWebView != null) {
            youtubeWebView.stopLoading();
            youtubeWebView.destroy();
            youtubeWebView = null;
        }

        if (panel != null) {
            windowManager.removeView(panel);
            panel = null;
        }

        panelVisible = false;
    }

    @Override
    public int onStartCommand(
        Intent intent, int flags, int startId
    ) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        tutupPanel();
        hentikanSound();

        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }

        if (statusReceiver != null) {
            try {
                unregisterReceiver(statusReceiver);
            } catch (Exception ignored) {}
        }

        if (bubble != null) {
            try {
                windowManager.removeView(bubble);
            } catch (Exception ignored) {}

            bubble = null;
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
