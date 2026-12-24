package com.unyil.asisten;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

import io.socket.client.IO;
import io.socket.client.Socket;

public class FloatingService extends Service {

    public static final String ACTION_SHOW_BUBBLE =
        "com.unyil.asisten.SHOW_BUBBLE";

    private static final String SERVER =
        "https://tiktok-live-assistant-production-ba932767.up.railway.app";

    private static final String DEFAULT_JOIN_TEXT =
        "Selamat bergabung kakak {nama}";

    private static final String DEFAULT_FOLLOW_TEXT =
        "Terima kasih {nama} sudah follow UNYIL ASISTEN!";

    private static final String DEFAULT_SHARE_TEXT =
        "Terima kasih {nama} sudah membagikan live ini!";

    private WindowManager wm;
    private View bubble, panel;
    private WindowManager.LayoutParams params;

    private ScrollView panelScroll;
    private SeekBar panelSizeBar;
    private TextView panelSizeLabel;
    private int panelSizePercent = 100;

    private TextView bubbleText, statusText;
    private EditText usernameInput;
    private EditText joinTextInput, giftTextInput;
    private EditText followTextInput, shareTextInput;

    private CheckBox joinEnabled, chatEnabled, chatName, giftEnabled;
    private CheckBox followEnabled, shareEnabled;
    private CheckBox zodiacAutoEnabled;
    private final Map<String, Long> zodiacCooldowns = new ConcurrentHashMap<>();

    private Spinner languageSpinner, voiceSpinner;
    private SeekBar speedBar, volumeBar;

    private final List<Voice> availableVoices = new ArrayList<>();

    private SharedPreferences prefs;
    private Socket socket;
    private TextToSpeech tts;

    private volatile boolean ttsReady = false;
    private boolean receiverRegistered = false;

    private volatile boolean connected = false;
    private boolean pendingConnect = false;

    private volatile long activeConnectedAt = 0;
    private volatile int speechGeneration = 0;

    private String currentHandle = "";
    private String currentMessage = "LIVE BELUM TERHUBUNG";
    private String selectedVoice = "";

    private JSONObject settings = new JSONObject();
    private int windowType;

    private final Handler handler =
        new Handler(Looper.getMainLooper());

    // GELEMBUNG KOMENTAR TRANSPARAN

    private TextView commentOverlay;
    private WindowManager.LayoutParams commentParams;

    private final Map<String, String> commentQueue =
        new ConcurrentHashMap<>();

    private volatile String activeCommentUtteranceId = "";

    // SOUND BOARD

    private LinearLayout soundListLayout;
    private TextView soundStatus;
    private SeekBar soundVolumeBar;

    private MediaPlayer soundPlayer;
    private MediaRecorder soundRecorder;

    private File soundFolder;
    private File recordingFile;

    private boolean pendingRecording = false;
    private boolean soundReceiverRegistered = false;

    private int soundVolume = 100;

    private int dp(int value) {
        return (int) (value * getResources()
            .getDisplayMetrics().density);
    }

    private int getScreenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int getScreenHeight() {
        return getResources().getDisplayMetrics().heightPixels;
    }

    private int getPanelWidth() {
        int wanted = dp(320 * panelSizePercent / 100);
        int maximum = getScreenWidth() - dp(16);
        return Math.max(dp(220), Math.min(wanted, maximum));
    }

    private int getPanelScrollHeight() {
        int wanted = dp(490 * panelSizePercent / 100);
        int maximum = getScreenHeight() - dp(190);
        return Math.max(dp(150), Math.min(wanted, maximum));
    }

    // PERBAIKAN UKURAN PANEL

    private void updatePanelGeometry() {
        if (panel == null || params == null) return;

        int scrollHeight = getPanelScrollHeight();
        int headerHeight = dp(165);

        if (panelScroll != null) {
            LinearLayout.LayoutParams lp =
                (LinearLayout.LayoutParams) panelScroll.getLayoutParams();

            lp.width = -1;
            lp.height = scrollHeight;
            panelScroll.setLayoutParams(lp);

            panelScroll.setFillViewport(true);
            panelScroll.setVerticalScrollBarEnabled(true);
        }

        params.width = getPanelWidth();
        params.height = scrollHeight + headerHeight;

        params.x = Math.max(
            0,
            Math.min(params.x, getScreenWidth() - params.width)
        );

        params.y = Math.max(
            dp(8),
            getScreenHeight() - params.height - dp(20)
        );

        try {
            wm.updateViewLayout(panel, params);
        } catch (Exception ignored) {}
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private GradientDrawable borderBackground(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF111827);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(2), color);
        return bg;
    }

    private void saveUsername(String username) {
        currentHandle = username == null
            ? ""
            : username.trim().replace("@", "");

        prefs.edit()
            .putString("username", currentHandle)
            .apply();
    }

    // MEMUAT PENGATURAN

    private void loadSettings() {
        try {
            String saved = prefs.getString("unyilSettings", "{}");
            settings = new JSONObject(saved);
        } catch (Exception e) {
            settings = new JSONObject();
        }

        panelSizePercent = prefs.getInt("panelSizePercent", 100);
        panelSizePercent = Math.max(70, Math.min(130, panelSizePercent));

        String oldText = settings.optString("joinText", "");

        if (oldText.isEmpty()
            || oldText.equals("Halo {nama}, selamat datang di live kami!")
            || oldText.equals("Halo {nama}, selamat datang!")) {
            try {
                settings.put("joinText", DEFAULT_JOIN_TEXT);
            } catch (Exception ignored) {}
        }

        if (settings.optString("followText", "").isEmpty()) {
            try {
                settings.put("followText", DEFAULT_FOLLOW_TEXT);
            } catch (Exception ignored) {}
        }

        if (settings.optString("shareText", "").isEmpty()) {
            try {
                settings.put("shareText", DEFAULT_SHARE_TEXT);
            } catch (Exception ignored) {}
        }

        currentHandle = prefs.getString("username", "");

        if (currentHandle.isEmpty()) {
            currentHandle = settings.optString("username", "");
        }

        selectedVoice = "";
        try { settings.put("voiceSelect", ""); } catch (Exception ignored) {}

        prefs.edit()
            .putString("unyilSettings", settings.toString())
            .apply();
    }

    // SIMPAN PENGATURAN

    private void saveSettings() {
        try {
            settings.put("username", currentHandle);

            settings.put("joinEnabled", joinEnabled.isChecked());
            settings.put("joinText", joinTextInput.getText().toString());

            settings.put("chatEnabled", chatEnabled.isChecked());
            settings.put("chatName", chatName.isChecked());

            settings.put("giftEnabled", giftEnabled.isChecked());
            settings.put("giftText", giftTextInput.getText().toString());

            settings.put("followEnabled", followEnabled.isChecked());
            settings.put("followText", followTextInput.getText().toString());

            settings.put("shareEnabled", shareEnabled.isChecked());
            settings.put("shareText", shareTextInput.getText().toString());
            settings.put("zodiacAutoEnabled", zodiacAutoEnabled.isChecked());

            String language = languageSpinner.getSelectedItem().toString();

            settings.put(
                "language",
                language.equals("English") ? "en-US" : "id-ID"
            );

            settings.put("voiceSelect", selectedVoice);
            settings.put("speed", 0.5 + speedBar.getProgress() * 0.1);
            settings.put("volume", volumeBar.getProgress() / 10.0);

            prefs.edit()
                .putString("unyilSettings", settings.toString())
                .putString("username", currentHandle)
                .apply();

            currentMessage = "PENGATURAN TERSIMPAN";
            updateStatus();

        } catch (Exception e) {
            currentMessage = "GAGAL MENYIMPAN PENGATURAN";
            updateStatus();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();

        prefs = getSharedPreferences("unyil_data", MODE_PRIVATE);
        loadSettings();

        soundFolder = new File(getFilesDir(), "soundboard");

        if (!soundFolder.exists()) {
            soundFolder.mkdirs();
        }

        windowType = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        createNotification();
        registerStatusReceiver();
        registerSoundReceiver();
        initializeTTS();

        // Mulai layanan foreground lebih dahulu, lalu tampilkan gelembung
        // setelah WindowManager siap menerima overlay.
        handler.postDelayed(() -> {
            if (bubble == null && panel == null) {
                showBubble();
            }
        }, 500);

        setupSocket();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_SHOW_BUBBLE.equals(intent.getAction())) {
            handler.postDelayed(() -> {
                if (bubble == null && panel == null) {
                    showBubble();
                }
            }, 700);
        }
        return START_STICKY;
    }

    // NOTIFIKASI

    private void createNotification() {
        String channelId = "unyil_overlay";

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel =
                new NotificationChannel(
                    channelId,
                    "Unyil Asisten",
                    NotificationManager.IMPORTANCE_LOW
                );

            getSystemService(NotificationManager.class)
                .createNotificationChannel(channel);
        }

        Notification.Builder builder =
            Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, channelId)
                : new Notification.Builder(this);

        Notification notification = builder
            .setContentTitle("UNYIL ASISTEN aktif")
            .setContentText("Gelembung dan koneksi LIVE berjalan")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(1, notification);
        }
    }

    // STATUS RECEIVER

    private void registerStatusReceiver() {
        IntentFilter filter =
            new IntentFilter(OverlayPlugin.ACTION_STATUS);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                statusReceiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED
            );
        } else {
            registerReceiver(statusReceiver, filter);
        }

        receiverRegistered = true;
    }

    private final BroadcastReceiver statusReceiver =
        new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                connected = intent.getBooleanExtra("connected", false);

                String message = intent.getStringExtra("message");
                String handle = intent.getStringExtra("handle");

                if (message != null) {
                    currentMessage = message;
                }

                if (handle != null && !handle.isEmpty()) {
                    saveUsername(handle);
                }

                if (!connected) {
                    activeConnectedAt = 0;
                    stopSpeech();
                }

                updateStatus();
            }
        };

    // TEXT TO SPEECH

    private void initializeTTS() {
        tts = new TextToSpeech(
            getApplicationContext(),
            result -> {
                if (result == TextToSpeech.SUCCESS) {
                    ttsReady = true;

                    tts.setOnUtteranceProgressListener(
                        new UtteranceProgressListener() {
                            @Override
                            public void onStart(String utteranceId) {
                                if (commentQueue.containsKey(utteranceId)) {
                                    handler.post(() ->
                                        showCommentOverlay(utteranceId)
                                    );
                                }
                            }

                            @Override
                            public void onDone(String utteranceId) {
                                finishCommentOverlay(utteranceId);
                            }

                            @Override
                            public void onError(String utteranceId) {
                                finishCommentOverlay(utteranceId);
                            }

                            @Override
                            public void onStop(
                                String utteranceId,
                                boolean interrupted
                            ) {
                                finishCommentOverlay(utteranceId);
                            }
                        }
                    );

                    handler.post(() -> {
                        loadAvailableVoices();
                        applyVoiceSettings();
                    });
                }
            }
        );
    }

    // TAMPILKAN KOMENTAR DI LAYAR

    private void showCommentOverlay(String utteranceId) {
        if (wm == null) return;

        String displayText = commentQueue.get(utteranceId);

        if (displayText == null || displayText.trim().isEmpty()) {
            return;
        }

        activeCommentUtteranceId = utteranceId;

        if (commentOverlay == null) {
            commentOverlay = new TextView(this);
            commentOverlay.setTextColor(Color.WHITE);
            commentOverlay.setTextSize(17);
            commentOverlay.setTypeface(null, 1);
            commentOverlay.setGravity(Gravity.CENTER);
            commentOverlay.setPadding(
                dp(14),
                dp(8),
                dp(14),
                dp(8)
            );

            commentOverlay.setShadowLayer(
                dp(5),
                1,
                2,
                Color.BLACK
            );

            commentOverlay.setMaxWidth(getScreenWidth() - dp(32));
            commentOverlay.setBackgroundColor(Color.TRANSPARENT);

            commentParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            );

            commentParams.gravity =
                Gravity.TOP | Gravity.CENTER_HORIZONTAL;

            commentParams.x = 0;
            commentParams.y = dp(150);
        }

        commentOverlay.setText(displayText);

        try {
            if (commentOverlay.getParent() == null) {
                wm.addView(commentOverlay, commentParams);
            } else {
                wm.updateViewLayout(commentOverlay, commentParams);
            }
        } catch (Exception e) {
            android.util.Log.e(
                "UNYIL_COMMENT",
                "Gagal menampilkan komentar",
                e
            );
        }
    }

    // HILANGKAN KOMENTAR DARI LAYAR

    private void removeCommentOverlay() {
        handler.post(() -> {
            activeCommentUtteranceId = "";

            if (commentOverlay != null) {
                try {
                    if (commentOverlay.getParent() != null) {
                        wm.removeView(commentOverlay);
                    }
                } catch (Exception ignored) {}

                commentOverlay = null;
                commentParams = null;
            }
        });
    }

    private void finishCommentOverlay(String utteranceId) {
        commentQueue.remove(utteranceId);

        handler.post(() -> {
            if (utteranceId.equals(activeCommentUtteranceId)) {
                removeCommentOverlay();
            }
        });
    }

    private void loadAvailableVoices() {
        if (tts == null || voiceSpinner == null) return;

        try {
            Set<Voice> voices = tts.getVoices();
            availableVoices.clear();

            List<String> names = new ArrayList<>();
            names.add("Otomatis");

            if (voices != null) {
                for (Voice voice : voices) {
                    if (!voice.isNetworkConnectionRequired()) {
                        availableVoices.add(voice);
                        names.add(voice.getName());
                    }
                }
            }

            ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_spinner_item,
                    names
                );

            adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
            );

            voiceSpinner.setAdapter(adapter);

            for (int i = 0; i < availableVoices.size(); i++) {
                if (availableVoices.get(i).getName().equals(selectedVoice)) {
                    voiceSpinner.setSelection(i + 1);
                    break;
                }
            }

        } catch (Exception ignored) {}
    }

    private void applyVoiceSettings() {
        if (!ttsReady || tts == null) return;

        String language = settings.optString("language", "id-ID");

        Locale locale = language.equals("en-US")
            ? Locale.US
            : new Locale("id", "ID");

        tts.setLanguage(locale);
        tts.setPitch(1.0f);

        double speed = settings.optDouble("speed", 1.0);
        tts.setSpeechRate((float) speed);

        if (!selectedVoice.isEmpty()) {
            for (Voice voice : availableVoices) {
                if (voice.getName().equals(selectedVoice)) {
                    try {
                        tts.setVoice(voice);
                    } catch (Exception ignored) {}
                    break;
                }
            }
        }
    }

    // RAMALAN ARTI NAMA PENGIRIM GIFT (disamakan dengan versi Chrome)
    private String ramalArtiNamaGift(String nama) {
        String name = nama == null ? "" : nama.trim();
        if (name.isEmpty()) return null;
        String key = name.toLowerCase(new java.util.Locale("id", "ID"));
        String makna = null;
        switch (key) {
            case "budi": makna = "pribadi yang berbudi baik, suka menolong, dan dapat dipercaya"; break;
            case "sinta": makna = "sosok penyayang, lembut hati, dan setia kepada orang yang dicintai"; break;
            case "agus": makna = "pribadi yang hangat, membawa semangat, dan mudah menjalin pertemanan"; break;
            case "joko": makna = "sosok sederhana, tekun, dan kuat menghadapi tantangan"; break;
            case "siti": makna = "pribadi yang sabar, teliti, dan memiliki kepedulian tinggi"; break;
            case "dewi": makna = "sosok anggun, percaya diri, dan mampu memberi inspirasi"; break;
            case "rina": makna = "pribadi ceria, ramah, dan pandai mencairkan suasana"; break;
            case "andi": makna = "pribadi berani, mandiri, dan senang mencari jalan keluar"; break;
            case "rizki": makna = "sosok optimis, penuh harapan, dan gigih mengejar cita-cita"; break;
            case "putri": makna = "pribadi lembut, kreatif, dan menghargai keharmonisan"; break;
            case "ayu": makna = "sosok ramah, tulus, dan mampu membuat orang nyaman"; break;
            case "dwi": makna = "pribadi seimbang, mudah bekerja sama, dan bijak mempertimbangkan pilihan"; break;
            case "eka": makna = "sosok mandiri, berpendirian, dan berani memulai hal baru"; break;
            case "wahyu": makna = "pribadi penuh rasa ingin tahu, berpikiran terbuka, dan suka berbagi ilmu"; break;
            case "nur": makna = "sosok menenangkan, tulus, dan senang memberi dukungan"; break;
            case "rahma": makna = "pribadi penuh empati, penyabar, dan perhatian kepada sesama"; break;
            case "arif": makna = "pribadi bijaksana, tenang, dan mempertimbangkan akibat sebelum bertindak"; break;
            case "dina": makna = "sosok ceria, cekatan, dan mudah membangun hubungan baik"; break;
            case "fajar": makna = "pribadi penuh semangat, berani mencoba, dan menyukai awal yang baru"; break;
            case "lina": makna = "sosok lembut, telaten, dan menghargai hal-hal kecil"; break;
        }
        String[] variasi = {
            "pribadi yang tekun, dapat diandalkan, dan pantang menyerah",
            "sosok ramah, mudah bergaul, dan senang menebarkan kebaikan",
            "pribadi kreatif, berani mencoba, dan penuh ide baru",
            "sosok penyabar, teliti, dan mampu menjaga kepercayaan",
            "pribadi mandiri, optimis, dan bersemangat meraih tujuan",
            "sosok penyayang, peduli, dan menghargai keluarga serta sahabat",
            "pribadi tenang, bijaksana, dan tidak mudah mengambil keputusan",
            "sosok ceria, percaya diri, dan mampu menyemangati orang sekitar",
            "pribadi pekerja keras, disiplin, dan menghargai proses",
            "sosok tulus, rendah hati, dan suka membantu tanpa pamrih"
        };
        if (makna == null) {
            int hash = 0;
            for (int i = 0; i < key.length(); i++) hash = hash * 31 + key.charAt(i);
            makna = variasi[(hash & 0x7fffffff) % variasi.length];
        }
        return "Ramalan arti nama " + name + ": " + makna + ". Ini gambaran makna nama untuk hiburan.";
    }

    // RAMALAN ZODIAK OTOMATIS DARI KOMENTAR TANGGAL LAHIR
    private String ramalKomentarTanggal(String comment, String name) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
            .compile("(?:^|[^0-9])([0-3]?[0-9])[/.- ]([01]?[0-9])[/.- ](19[0-9]{2}|20[0-9]{2})(?:$|[^0-9])")
            .matcher(comment == null ? "" : comment);
        if (!matcher.find()) return null;
        int day = Integer.parseInt(matcher.group(1));
        int month = Integer.parseInt(matcher.group(2));
        int year = Integer.parseInt(matcher.group(3));
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setLenient(false);
        try {
            calendar.set(year, month - 1, day);
            calendar.getTime();
        } catch (Exception invalidDate) {
            return null;
        }
        int date = month * 100 + day;
        String sign;
        if (date >= 321 && date <= 419) sign = "Aries";
        else if (date >= 420 && date <= 520) sign = "Taurus";
        else if (date >= 521 && date <= 620) sign = "Gemini";
        else if (date >= 621 && date <= 722) sign = "Cancer";
        else if (date >= 723 && date <= 822) sign = "Leo";
        else if (date >= 823 && date <= 922) sign = "Virgo";
        else if (date >= 923 && date <= 1022) sign = "Libra";
        else if (date >= 1023 && date <= 1121) sign = "Scorpio";
        else if (date >= 1122 && date <= 1221) sign = "Sagittarius";
        else if (date >= 1222 || date <= 119) sign = "Capricorn";
        else if (date >= 120 && date <= 218) sign = "Aquarius";
        else sign = "Pisces";
        String[] readings = {
            "Cinta: jaga komunikasi dan hargai perhatian kecil. Rezeki: peluang baik perlu disertai usaha dan pengelolaan uang yang teliti. Jodoh: jangan terburu-buru, kenali seseorang dengan baik. Karier: fokus menyelesaikan satu target penting.",
            "Cinta: kejujuran akan membuat hubungan lebih nyaman. Rezeki: atur pengeluaran dan pertimbangkan peluang sebelum mengambil keputusan. Jodoh: tetap terbuka, tetapi jangan memaksakan hubungan. Karier: keterampilan baru bisa membuka kesempatan.",
            "Cinta: luangkan waktu untuk orang yang berarti. Rezeki: konsistensi dan kerja keras lebih penting daripada langkah tergesa-gesa. Jodoh: pertemuan baik bisa dimulai dari pertemanan. Karier: susun prioritas agar pekerjaan lebih terarah.",
            "Cinta: dengarkan pasangan dan hindari salah paham. Rezeki: periksa kembali rencana keuangan. Jodoh: sabar memilih hubungan yang sehat. Karier: tunjukkan kemampuan lewat hasil kerja."
        };
        int seed = (day * 13 + month * 7 + java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH)) % readings.length;
        return "Ramalan otomatis untuk " + name + ". Zodiak " + sign + ". " + readings[seed] + " Ramalan ini hanya hiburan dan bukan kepastian masa depan.";
    }

    // SOCKET SERVER

    private void setupSocket() {
        try {
            if (socket != null) {
                socket.disconnect();
                socket.off();
                socket = null;
            }

            IO.Options options = new IO.Options();
            options.reconnection = true;
            options.reconnectionAttempts = Integer.MAX_VALUE;
            options.reconnectionDelay = 2000;
            options.timeout = 20000;

            socket = IO.socket(SERVER, options);

            socket.on(Socket.EVENT_CONNECT, args -> {
                currentMessage = "SERVER TERHUBUNG";
                updateStatus();

                if (pendingConnect) {
                    sendConnectLive();
                }
            });

            socket.on(Socket.EVENT_CONNECT_ERROR, args -> {
                connected = false;
                activeConnectedAt = 0;
                stopSpeech();

                currentMessage = "GAGAL TERHUBUNG KE SERVER";
                updateStatus();
            });

            socket.on(Socket.EVENT_DISCONNECT, args -> {
                connected = false;
                activeConnectedAt = 0;
                stopSpeech();

                currentMessage = "SERVER TERPUTUS";
                updateStatus();
            });

            socket.on("status", args -> {
                if (args.length == 0 ||
                    !(args[0] instanceof JSONObject)) return;

                JSONObject data = (JSONObject) args[0];

                String message = data.optString("message", "");
                boolean serverConnected =
                    data.optBoolean("connected", false);

                long newConnectedAt =
                    data.optLong("connectedAt", 0);

                if (serverConnected && newConnectedAt > 0) {
                    if (newConnectedAt != activeConnectedAt) {
                        stopSpeech();
                    }

                    activeConnectedAt = newConnectedAt;
                    connected = true;

                } else {
                    connected = false;
                    activeConnectedAt = 0;
                    stopSpeech();
                }

                currentMessage = message.isEmpty()
                    ? "STATUS LIVE BERUBAH"
                    : message;

                updateStatus();
            });

            socket.on("live-event", args -> {
                if (args.length == 0 ||
                    !(args[0] instanceof JSONObject)) return;

                JSONObject data = (JSONObject) args[0];

                long eventSession =
                    data.optLong("connectedAt", 0);

                if (!connected ||
                    activeConnectedAt == 0 ||
                    eventSession != activeConnectedAt) {
                    return;
                }

                String type = data.optString("type", "");

                String name = data.optString(
                    "name",
                    data.optString("username", "Teman")
                );

                if (type.equals("join")) {
                    if (settings.optBoolean("joinEnabled", false)) {
                        String text = settings.optString(
                            "joinText",
                            DEFAULT_JOIN_TEXT
                        );

                        speakLive(
                            text.replace("{nama}", name),
                            eventSession
                        );
                    }

                } else if (type.equals("comment") || type.equals("chat")) {
                    String comment = data.optString("comment", data.optString("text", data.optString("message", "")));
                    if (settings.optBoolean("zodiacAutoEnabled", true) && !comment.isEmpty()) {
                        String ramalan = ramalKomentarTanggal(comment, name);
                        if (ramalan != null) {
                            String key = name.toLowerCase(Locale.ROOT) + ":" + comment;
                            long now = System.currentTimeMillis();
                            Long last = zodiacCooldowns.get(key);
                            if (last == null || now - last >= 600000L) {
                                zodiacCooldowns.put(key, now);
                                speakLive(ramalan, eventSession);
                            }
                        }
                    }
                    if (settings.optBoolean("chatEnabled", false)) {
                        if (!comment.isEmpty()) {
                            boolean sayName =
                                settings.optBoolean("chatName", false);

                            speakCommentLive(
                                name,
                                comment,
                                sayName,
                                eventSession
                            );
                        }
                    }

                } else if (type.equals("gift")) {
                    if (settings.optBoolean("giftEnabled", false)) {
                        String gift = data.optString(
                            "giftName",
                            data.optString("gift", "gift")
                        );

                        int count = data.optInt("repeatCount", 1);

                        String text = settings.optString(
                            "giftText",
                            "Terima kasih {nama} sudah mengirim {gift}"
                        );

                        text = text.replace("{nama}", name);
                        text = text.replace("{gift}", gift);
                        text = text.replace("{jumlah}", String.valueOf(count));

                        speakLive(text, eventSession);
                    }

                    // Ramalan arti nama otomatis untuk pengirim Gift, seperti versi Chrome.
                    if (settings.optBoolean("giftNameMeaningEnabled", true)) {
                        String artiNama = ramalArtiNamaGift(name);
                        String key = "gift-name:" + name.toLowerCase(Locale.ROOT);
                        long now = System.currentTimeMillis();
                        Long last = zodiacCooldowns.get(key);
                        if (artiNama != null && (last == null || now - last >= 600000L)) {
                            zodiacCooldowns.put(key, now);
                            speakLive(artiNama, eventSession);
                        }
                    }

                } else if (type.equals("follow")) {
                    if (settings.optBoolean("followEnabled", false)) {
                        String text = settings.optString(
                            "followText",
                            DEFAULT_FOLLOW_TEXT
                        );

                        speakLive(text.replace("{nama}", name), eventSession);
                    }

                } else if (type.equals("share")) {
                    if (settings.optBoolean("shareEnabled", false)) {
                        String text = settings.optString(
                            "shareText",
                            DEFAULT_SHARE_TEXT
                        );

                        speakLive(text.replace("{nama}", name), eventSession);
                    }
                }
            });

            socket.connect();

        } catch (URISyntaxException e) {
            connected = false;
            activeConnectedAt = 0;
            stopSpeech();

            currentMessage = "ALAMAT SERVER TIDAK VALID";
            updateStatus();

        } catch (Exception e) {
            connected = false;
            activeConnectedAt = 0;
            stopSpeech();

            currentMessage = "GAGAL MEMBUKA KONEKSI";
            updateStatus();
        }
    }

    // KONEKSI LIVE

    private void connectLive() {
        if (usernameInput != null) {
            saveUsername(usernameInput.getText().toString());
        }

        if (currentHandle.isEmpty()) {
            currentMessage = "USERNAME BELUM DIISI";
            updateStatus();
            return;
        }

        connected = false;
        activeConnectedAt = 0;
        stopSpeech();

        pendingConnect = true;
        currentMessage = "MENGHUBUNGKAN KE SERVER...";
        updateStatus();

        if (socket == null) {
            setupSocket();
        } else if (socket.connected()) {
            sendConnectLive();
        } else {
            socket.connect();
        }
    }

    private void sendConnectLive() {
        if (socket == null || !socket.connected()) return;

        try {
            JSONObject data = new JSONObject();
            data.put("handle", currentHandle);

            socket.emit("connect-live", data);

            pendingConnect = false;
            currentMessage = "MEMINTA KONEKSI TIKTOK LIVE...";
            updateStatus();

        } catch (Exception e) {
            currentMessage = "GAGAL MENGIRIM PERINTAH";
            updateStatus();
        }
    }

    private void disconnectLive() {
        pendingConnect = false;

        connected = false;
        activeConnectedAt = 0;

        stopSpeech();

        currentMessage = "LIVE DIPUTUSKAN";
        updateStatus();

        if (socket != null && socket.connected()) {
            try {
                JSONObject data = new JSONObject();
                data.put("handle", currentHandle);
                socket.emit("disconnect-live", data);
            } catch (Exception ignored) {}
        }
    }

    // SISTEM SUARA TTS

    private void speak(String message) {
        putarSuara(message, false, 0, null);
    }

    private void speakLive(String message, long eventSession) {
        if (!connected ||
            activeConnectedAt == 0 ||
            eventSession != activeConnectedAt) {
            return;
        }

        putarSuara(message, true, eventSession, null);
    }

    // KHUSUS KOMENTAR LIVE

    private void speakCommentLive(
        String name,
        String comment,
        boolean sayName,
        long eventSession
    ) {
        if (!connected ||
            activeConnectedAt == 0 ||
            eventSession != activeConnectedAt) {
            return;
        }

        String spokenText = sayName
            ? name + " berkomentar: " + comment
            : comment;

        String overlayText = "@" + name + "\n" + comment;

        putarSuara(
            spokenText,
            true,
            eventSession,
            overlayText
        );
    }

    private void putarSuara(
        String message,
        boolean liveEvent,
        long eventSession
    ) {
        putarSuara(message, liveEvent, eventSession, null);
    }

    private void putarSuara(
        String message,
        boolean liveEvent,
        long eventSession,
        String overlayText
    ) {
        if (!ttsReady ||
            tts == null ||
            message == null ||
            message.trim().isEmpty()) {
            return;
        }

        final int generation = speechGeneration;

        final String utteranceId =
            "unyil_" + System.currentTimeMillis()
            + "_" + System.nanoTime();

        if (overlayText != null) {
            commentQueue.put(utteranceId, overlayText);
        }

        handler.post(() -> {
            if (generation != speechGeneration) {
                commentQueue.remove(utteranceId);
                return;
            }

            if (liveEvent &&
                (!connected ||
                 activeConnectedAt == 0 ||
                 eventSession != activeConnectedAt)) {
                commentQueue.remove(utteranceId);
                return;
            }

            try {
                applyVoiceSettings();

                float volume = (float) settings.optDouble("volume", 1.0);

                Bundle params = new Bundle();
                params.putFloat(
                    TextToSpeech.Engine.KEY_PARAM_VOLUME,
                    volume
                );

                int result = tts.speak(
                    message,
                    TextToSpeech.QUEUE_ADD,
                    params,
                    utteranceId
                );

                if (result == TextToSpeech.ERROR) {
                    commentQueue.remove(utteranceId);
                }

            } catch (Exception ignored) {
                commentQueue.remove(utteranceId);
            }
        });
    }

    private void stopSpeech() {
        speechGeneration++;

        commentQueue.clear();
        removeCommentOverlay();

        handler.post(() -> {
            if (tts != null) {
                try {
                    tts.stop();
                } catch (Exception ignored) {}
            }
        });
    }

    // STATUS GELEMBUNG

    private void updateStatus() {
        handler.post(() -> {
            int color = connected
                ? 0xFF20C878
                : 0xFFE34B4B;

            String state = currentMessage.toLowerCase(Locale.ROOT);

            if (state.contains("menghubungkan")) {
                color = 0xFFFFC34D;
            }

            if (bubble != null) {
                bubble.setBackground(borderBackground(color));
            }

            if (bubbleText != null) {
                String name = currentHandle.isEmpty()
                    ? "Username belum diisi"
                    : "@" + currentHandle;

                bubbleText.setText(
                    (connected ? "● LIVE TERHUBUNG" :
                        state.contains("menghubungkan")
                            ? "● MENGHUBUNGKAN"
                            : "● LIVE BELUM TERHUBUNG")
                    + "\n" + name
                );

                bubbleText.setTextColor(color);
            }

            if (statusText != null) {
                statusText.setText(
                    (connected ? "● LIVE TERHUBUNG" :
                        state.contains("menghubungkan")
                            ? "● MENGHUBUNGKAN"
                            : "● LIVE BELUM TERHUBUNG")
                    + "\n@" + currentHandle
                    + "\n" + currentMessage
                );

                statusText.setTextColor(color);
            }
        });
    }

    private WindowManager.LayoutParams createParams(
        int width,
        int height
    ) {
        WindowManager.LayoutParams p =
            new WindowManager.LayoutParams(
                width,
                height,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            );

        p.gravity = Gravity.TOP | Gravity.START;
        p.x = dp(15);
        p.y = dp(180);

        return p;
    }

    // LOGO

    private Bitmap loadUnyilLogo() {
        String[] paths = {
            "public/unyil_logo.png",
            "unyil_logo.png"
        };

        for (String path : paths) {
            try (InputStream stream = getAssets().open(path)) {
                Bitmap bitmap = BitmapFactory.decodeStream(stream);

                if (bitmap != null) {
                    return bitmap;
                }
            } catch (Exception ignored) {}
        }

        int logoId = getResources().getIdentifier(
            "unyil_logo",
            "drawable",
            getPackageName()
        );

        if (logoId != 0) {
            return BitmapFactory.decodeResource(this.getResources(), logoId);
        }

        return null;
    }

    // GELEMBUNG

    private void showBubble() {
        if (bubble != null) return;

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setPadding(dp(10), dp(7), dp(8), dp(7));
        // Satu latar membungkus logo, tulisan, dan tombol X.
        layout.setBackground(background(0xEE102A43, 32));
        layout.setClipToOutline(true);

        ImageView logo = new ImageView(this);
        Bitmap logoBitmap = loadUnyilLogo();

        if (logoBitmap != null) {
            logo.setImageBitmap(logoBitmap);
        } else {
            logo.setImageResource(android.R.drawable.sym_def_app_icon);
        }

        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setBackground(background(0xFF087FA8, 30));
        logo.setClipToOutline(true);

        layout.addView(
            logo,
            new LinearLayout.LayoutParams(dp(42), dp(42))
        );

        bubbleText = new TextView(this);
        bubbleText.setTextSize(12);
        bubbleText.setTypeface(null, 1);
        bubbleText.setPadding(dp(8), 0, 0, 0);

        layout.addView(
            bubbleText,
            new LinearLayout.LayoutParams(0, -2, 1)
        );

        // X hanya menyembunyikan gelembung; service dan LIVE tetap berjalan.
        Button closeBubble = makeButton("×", 0xFFB83232);
        closeBubble.setTextSize(18);
        closeBubble.setMinWidth(0);
        closeBubble.setMinHeight(0);
        closeBubble.setGravity(Gravity.CENTER);
        closeBubble.setPadding(0, 0, 0, 0);
        closeBubble.setBackground(background(0xFFB83232, 18));
        LinearLayout.LayoutParams closeParams =
            new LinearLayout.LayoutParams(dp(32), dp(32));
        closeParams.leftMargin = dp(6);
        layout.addView(closeBubble, closeParams);
        closeBubble.setOnClickListener(v -> removeBubble());

        bubble = layout;
        updateStatus();

        params = createParams(dp(235), dp(64));

        // Satu pengendali sentuhan dipakai oleh latar, logo, dan tulisan.
        // Dengan begitu area logo/tulisan juga membuka panel, bukan hanya ruang kosong.
        View.OnTouchListener bubbleTouchListener = new View.OnTouchListener() {
            int startX, startY;
            float touchX, touchY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        moved = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - touchX;
                        float dy = event.getRawY() - touchY;

                        if (Math.abs(dx) >= dp(8) || Math.abs(dy) >= dp(8)) {
                            moved = true;
                        }

                        if (moved && bubble != null) {
                            params.x = Math.max(0, Math.min(
                                startX + (int) dx,
                                getScreenWidth() - bubble.getWidth()
                            ));
                            params.y = Math.max(dp(8), Math.min(
                                startY + (int) dy,
                                getScreenHeight() - bubble.getHeight()
                            ));

                            try {
                                wm.updateViewLayout(bubble, params);
                            } catch (Exception ignored) {}
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!moved && bubble != null) {
                            v.performClick();
                            openBubblePanel();
                        }
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return true;
            }
        };

        layout.setClickable(true);
        layout.setOnTouchListener(bubbleTouchListener);

        // Anak view memakai listener yang sama agar sentuhan tidak tertelan.
        logo.setClickable(true);
        logo.setOnTouchListener(bubbleTouchListener);
        bubbleText.setClickable(true);
        bubbleText.setOnTouchListener(bubbleTouchListener);

        try {
            if (Build.VERSION.SDK_INT >= 23 &&
                !android.provider.Settings.canDrawOverlays(this)) {
                bubble = null;
                bubbleText = null;
                currentMessage = "IZIN TAMPIL DI ATAS APLIKASI BELUM DIIZINKAN";
                android.util.Log.e("UNYIL_OVERLAY", currentMessage);
                return;
            }

            wm.addView(bubble, params);
            android.util.Log.i("UNYIL_OVERLAY", "Gelembung berhasil ditampilkan");
        } catch (Exception e) {
            android.util.Log.e("UNYIL_OVERLAY", "Gagal menampilkan gelembung", e);
            bubble = null;
            bubbleText = null;
            currentMessage = "GELEMBUNG GAGAL TAMPIL: " + e.getClass().getSimpleName();
            handler.post(() -> Toast.makeText(
                getApplicationContext(),
                currentMessage,
                Toast.LENGTH_LONG
            ).show());
        }
    }

    private void openBubblePanel() {
        if (bubble == null) return;
        removeBubble();
        showPanel();
    }

    private void removeBubble() {
        if (bubble != null) {
            try {
                wm.removeView(bubble);
            } catch (Exception ignored) {}

            bubble = null;
            bubbleText = null;
        }
    }

    // KOMPONEN PANEL

    private TextView title(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xFF55DFFF);
        view.setTextSize(14);
        view.setTypeface(null, 1);
        view.setPadding(0, dp(12), 0, dp(4));
        return view;
    }

    private Button makeButton(String text, int color) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setBackground(background(color, 9));
        return button;
    }

    private CheckBox makeCheck(String text, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(text);
        box.setTextColor(Color.WHITE);
        box.setTextSize(13);
        box.setChecked(checked);
        return box;
    }

    private EditText makeEdit(String text, String hint) {
        EditText edit = new EditText(this);
        edit.setSingleLine(false);
        edit.setTextSize(14);
        edit.setTextColor(Color.BLACK);
        edit.setHintTextColor(0xFF777777);
        edit.setHint(hint);
        edit.setText(text);
        edit.setPadding(dp(10), dp(8), dp(10), dp(8));
        edit.setBackground(background(Color.WHITE, 8));
        return edit;
    }

    // SOUND BOARD RECEIVER

    private void registerSoundReceiver() {
        IntentFilter filter =
            new IntentFilter(SoundBoardActivity.ACTION_REFRESH);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                soundRefreshReceiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED
            );
        } else {
            registerReceiver(soundRefreshReceiver, filter);
        }

        soundReceiverRegistered = true;
    }

    private final BroadcastReceiver soundRefreshReceiver =
        new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                refreshSoundList();

                if (pendingRecording) {
                    if (checkSelfPermission(
                        android.Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED) {
                        pendingRecording = false;
                        startSoundRecording();
                    } else {
                        pendingRecording = false;
                        setSoundStatus("Izin mikrofon tidak diberikan.");
                    }
                }
            }
        };

    private void setSoundStatus(String message) {
        handler.post(() -> {
            if (soundStatus != null) {
                soundStatus.setText(message);
            }
        });
    }

    // SOUND BOARD HELPER

    private void openSoundHelper(
        String action,
        String name,
        String extension
    ) {
        try {
            Intent intent = new Intent(
                FloatingService.this,
                SoundBoardActivity.class
            );

            intent.putExtra("action", action);

            if (name != null) {
                intent.putExtra("name", name);
            }

            if (extension != null) {
                intent.putExtra("extension", extension);
            }

            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);

        } catch (Exception e) {
            setSoundStatus("Gagal membuka pemilih suara.");
        }
    }

    private void importSound() {
        openSoundHelper("pick", null, null);
    }

    // SOUND BOARD REKAM

    private void requestSoundRecording() {
        if (checkSelfPermission(
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED) {
            startSoundRecording();
        } else {
            pendingRecording = true;
            setSoundStatus("Menunggu izin mikrofon...");
            openSoundHelper("permission", null, null);
        }
    }

    private void startSoundRecording() {
        if (soundRecorder != null) {
            setSoundStatus("Rekaman sedang berjalan.");
            return;
        }

        try {
            if (soundFolder == null) {
                soundFolder = new File(getFilesDir(), "soundboard");
            }

            if (!soundFolder.exists()) {
                soundFolder.mkdirs();
            }

            String fileName =
                "Rekaman_" + System.currentTimeMillis() + ".m4a";

            recordingFile = new File(soundFolder, fileName);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                soundRecorder = new MediaRecorder(this);
            } else {
                soundRecorder = new MediaRecorder();
            }

            soundRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            soundRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            soundRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            soundRecorder.setOutputFile(recordingFile.getAbsolutePath());

            soundRecorder.prepare();
            soundRecorder.start();

            setSoundStatus("🔴 Sedang merekam: " + fileName);

            Toast.makeText(
                this,
                "Rekaman dimulai",
                Toast.LENGTH_SHORT
            ).show();

        } catch (Exception e) {
            releaseRecorder();

            if (recordingFile != null && recordingFile.exists()) {
                recordingFile.delete();
            }

            recordingFile = null;
            setSoundStatus("Gagal memulai rekaman.");
        }
    }

    private void stopSoundRecording() {
        if (soundRecorder == null) {
            setSoundStatus("Tidak ada rekaman yang berjalan.");
            return;
        }

        boolean saved = false;

        try {
            soundRecorder.stop();
            saved = true;
        } catch (Exception ignored) {}

        releaseRecorder();

        if (saved &&
            recordingFile != null &&
            recordingFile.exists() &&
            recordingFile.length() > 0) {

            setSoundStatus(
                "Rekaman tersimpan: " + recordingFile.getName()
            );

            Toast.makeText(
                this,
                "Rekaman berhasil disimpan",
                Toast.LENGTH_SHORT
            ).show();

        } else {
            if (recordingFile != null && recordingFile.exists()) {
                recordingFile.delete();
            }

            setSoundStatus("Rekaman gagal atau terlalu singkat.");
        }

        recordingFile = null;
        refreshSoundList();
    }

    private void releaseRecorder() {
        if (soundRecorder != null) {
            try {
                soundRecorder.reset();
            } catch (Exception ignored) {}

            try {
                soundRecorder.release();
            } catch (Exception ignored) {}

            soundRecorder = null;
        }
    }

    // SOUND BOARD PUTAR SUARA

    private void playSound(File file) {
        if (file == null || !file.exists()) {
            setSoundStatus("File suara tidak ditemukan.");
            return;
        }

        stopSoundPlayback();

        try {
            soundPlayer = new MediaPlayer();
            soundPlayer.setDataSource(file.getAbsolutePath());

            float volume = soundVolume / 100f;
            soundPlayer.setVolume(volume, volume);

            soundPlayer.setOnCompletionListener(player -> {
                stopSoundPlayback();
                setSoundStatus("Selesai memutar: " + file.getName());
            });

            soundPlayer.prepare();
            soundPlayer.start();

            setSoundStatus("▶ Memutar: " + file.getName());

        } catch (Exception e) {
            stopSoundPlayback();
            setSoundStatus("Gagal memutar file suara.");
        }
    }

    private void stopSoundPlayback() {
        if (soundPlayer != null) {
            try {
                if (soundPlayer.isPlaying()) {
                    soundPlayer.stop();
                }
            } catch (Exception ignored) {}

            try {
                soundPlayer.release();
            } catch (Exception ignored) {}

            soundPlayer = null;
        }
    }

    // SOUND BOARD DAFTAR FILE

    private void refreshSoundList() {
        if (soundListLayout == null) return;

        soundListLayout.removeAllViews();

        if (soundFolder == null) {
            soundFolder = new File(getFilesDir(), "soundboard");
        }

        if (!soundFolder.exists()) {
            soundFolder.mkdirs();
        }

        File[] files = soundFolder.listFiles();

        if (files == null || files.length == 0) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada suara. Tambahkan MP3 atau rekam suara.");
            empty.setTextColor(0xFFBBBBBB);
            empty.setTextSize(12);
            empty.setPadding(0, dp(10), 0, dp(10));

            soundListLayout.addView(empty);
            return;
        }

        Arrays.sort(files, (a, b) ->
            a.getName().compareToIgnoreCase(b.getName())
        );

        for (File file : files) {
            if (file.isFile()) {
                addSoundFileItem(file);
            }
        }
    }

    private void addSoundFileItem(File file) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(8), dp(8), dp(8), dp(8));
        item.setBackground(background(0xFF26354C, 10));

        LinearLayout.LayoutParams itemParams =
            new LinearLayout.LayoutParams(-1, -2);

        itemParams.setMargins(0, dp(4), 0, dp(6));

        TextView fileName = new TextView(this);
        fileName.setText("🎵 " + file.getName());
        fileName.setTextColor(Color.WHITE);
        fileName.setTextSize(13);
        fileName.setTypeface(null, 1);

        item.addView(fileName);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);

        Button play = makeButton("PUTAR", 0xFF16834A);
        Button rename = makeButton("NAMA", 0xFF46556B);
        Button replace = makeButton("GANTI", 0xFF087FA8);
        Button delete = makeButton("HAPUS", 0xFFB83232);

        Button[] controls = {play, rename, replace, delete};

        for (Button control : controls) {
            control.setTextSize(10);
            control.setMinWidth(0);
            control.setPadding(dp(2), 0, dp(2), 0);

            LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(0, dp(42), 1);

            buttonParams.setMargins(dp(2), dp(4), dp(2), 0);
            buttons.addView(control, buttonParams);
        }

        play.setOnClickListener(v -> playSound(file));
        rename.setOnClickListener(v -> renameSound(file));

        replace.setOnClickListener(v ->
            openSoundHelper("pick", file.getName(), fileExtension(file))
        );

        delete.setOnClickListener(v -> deleteSound(file));

        item.addView(buttons);
        soundListLayout.addView(item, itemParams);
    }

    // SOUND BOARD GANTI NAMA

    private void renameSound(File file) {
        EditText input = new EditText(this);

        String oldName = file.getName();
        String extension = fileExtension(file);
        String nameWithoutExtension = oldName;

        if (!extension.isEmpty()) {
            nameWithoutExtension =
                oldName.substring(0, oldName.length() - extension.length());
        }

        input.setText(nameWithoutExtension);
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);

        new AlertDialog.Builder(this)
            .setTitle("Ganti nama suara")
            .setMessage("Masukkan nama baru:")
            .setView(input)
            .setNegativeButton("BATAL", (dialog, which) -> dialog.dismiss())
            .setPositiveButton("SIMPAN", (dialog, which) -> {
                String newName = input.getText().toString().trim();

                newName = newName.replaceAll(
                    "[\\\\/:*?\"<>|]",
                    "_"
                );

                if (newName.isEmpty()) {
                    Toast.makeText(
                        this,
                        "Nama tidak boleh kosong",
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                File newFile = new File(soundFolder, newName + extension);

                if (newFile.exists()) {
                    Toast.makeText(
                        this,
                        "Nama file sudah digunakan",
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                if (file.renameTo(newFile)) {
                    setSoundStatus("Nama suara berhasil diubah.");
                    refreshSoundList();
                } else {
                    setSoundStatus("Gagal mengganti nama suara.");
                }
            })
            .show();
    }

    private String fileExtension(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf(".");
        if (dot < 0) return "";
        return name.substring(dot);
    }

    // SOUND BOARD HAPUS

    private void deleteSound(File file) {
        new AlertDialog.Builder(this)
            .setTitle("Hapus suara")
            .setMessage("Yakin ingin menghapus " + file.getName() + "?")
            .setNegativeButton("BATAL", (dialog, which) ->
                dialog.dismiss()
            )
            .setPositiveButton("HAPUS", (dialog, which) -> {
                if (file.exists() && file.delete()) {
                    setSoundStatus("File berhasil dihapus.");
                    refreshSoundList();
                } else {
                    setSoundStatus("Gagal menghapus file.");
                }
            })
            .show();
    }

    // SOUND BOARD TAMPILAN

    private void buildSoundBoard(LinearLayout content) {
        content.addView(title("🎵 SOUND BOARD UNYIL"));

        soundStatus = new TextView(this);
        soundStatus.setText(
            "Pilih MP3, rekam suara, lalu putar langsung dari gelembung."
        );
        soundStatus.setTextColor(0xFFFFFFFF);
        soundStatus.setTextSize(12);
        soundStatus.setPadding(0, dp(4), 0, dp(8));

        content.addView(soundStatus);

        LinearLayout firstRow = new LinearLayout(this);
        firstRow.setOrientation(LinearLayout.HORIZONTAL);

        Button importButton = makeButton("＋ MP3", 0xFF087FA8);
        Button recordButton = makeButton("● REKAM", 0xFFB83232);

        firstRow.addView(
            importButton,
            new LinearLayout.LayoutParams(0, dp(48), 1)
        );

        firstRow.addView(
            recordButton,
            new LinearLayout.LayoutParams(0, dp(48), 1)
        );

        content.addView(firstRow);

        importButton.setOnClickListener(v -> importSound());
        recordButton.setOnClickListener(v -> requestSoundRecording());

        LinearLayout secondRow = new LinearLayout(this);
        secondRow.setOrientation(LinearLayout.HORIZONTAL);

        Button stopButton = makeButton("■ STOP SUARA", 0xFF46556B);
        Button stopRecordButton = makeButton("SELESAI REKAM", 0xFF16834A);

        secondRow.addView(
            stopButton,
            new LinearLayout.LayoutParams(0, dp(46), 1)
        );

        secondRow.addView(
            stopRecordButton,
            new LinearLayout.LayoutParams(0, dp(46), 1)
        );

        content.addView(secondRow);

        stopButton.setOnClickListener(v -> {
            stopSoundPlayback();
            setSoundStatus("Pemutaran dihentikan.");
        });

        stopRecordButton.setOnClickListener(v -> stopSoundRecording());

        TextView volumeLabel = new TextView(this);
        volumeLabel.setText("Volume Sound Board");
        volumeLabel.setTextColor(Color.WHITE);
        volumeLabel.setTextSize(12);
        volumeLabel.setPadding(0, dp(8), 0, 0);

        content.addView(volumeLabel);

        soundVolumeBar = new SeekBar(this);
        soundVolumeBar.setMax(100);
        soundVolumeBar.setProgress(soundVolume);

        soundVolumeBar.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(
                    SeekBar seekBar,
                    int progress,
                    boolean fromUser
                ) {
                    soundVolume = progress;

                    if (soundPlayer != null) {
                        float volume = progress / 100f;
                        soundPlayer.setVolume(volume, volume);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {}
            }
        );

        content.addView(soundVolumeBar);

        TextView listTitle = new TextView(this);
        listTitle.setText("DAFTAR SUARA");
        listTitle.setTextColor(0xFF55DFFF);
        listTitle.setTextSize(13);
        listTitle.setTypeface(null, 1);
        listTitle.setPadding(0, dp(10), 0, dp(4));

        content.addView(listTitle);

        soundListLayout = new LinearLayout(this);
        soundListLayout.setOrientation(LinearLayout.VERTICAL);

        content.addView(soundListLayout);

        refreshSoundList();
    }

    // MEDIA PLAYER

    private void buildMediaPlayer(LinearLayout content) {
        content.addView(title("▶ MEDIA PLAYER"));

        TextView description = new TextView(this);
        description.setText(
            "Putar video dari galeri atau buka pemutar musik. " +
            "Video dapat menggunakan mode MENGAMBANG jika perangkat mendukung PiP."
        );
        description.setTextColor(Color.WHITE);
        description.setTextSize(12);
        description.setPadding(0, dp(5), 0, dp(8));

        content.addView(description);

        Button openMedia = makeButton(
            "BUKA MEDIA PLAYER",
            0xFF16834A
        );

        LinearLayout.LayoutParams buttonParams =
            new LinearLayout.LayoutParams(-1, dp(48));

        content.addView(openMedia, buttonParams);

        openMedia.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(
                    FloatingService.this,
                    YouTubeActivity.class
                );

                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);

            } catch (Exception e) {
                Toast.makeText(
                    this,
                    "Media Player gagal dibuka. Periksa YouTubeActivity.java.",
                    Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    // PENGATUR UKURAN PANEL

    private void updatePanelSizeLabel() {
        if (panelSizeLabel != null) {
            panelSizeLabel.setText(
                "Ukuran panel: " + panelSizePercent + "%"
            );
        }
    }

    private void setPanelSize(int size) {
        panelSizePercent = Math.max(70, Math.min(130, size));

        prefs.edit()
            .putInt("panelSizePercent", panelSizePercent)
            .apply();

        if (panelSizeBar != null) {
            int progress = panelSizePercent - 70;

            if (panelSizeBar.getProgress() != progress) {
                panelSizeBar.setProgress(progress);
            }
        }

        updatePanelSizeLabel();
        updatePanelGeometry();
    }

    private void buildPanelSizeControl(LinearLayout root) {
        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);
        sizeRow.setPadding(0, dp(3), 0, dp(3));

        TextView sizeTitle = new TextView(this);
        sizeTitle.setText("UKURAN PANEL");
        sizeTitle.setTextColor(Color.WHITE);
        sizeTitle.setTextSize(11);
        sizeTitle.setTypeface(null, 1);

        sizeRow.addView(
            sizeTitle,
            new LinearLayout.LayoutParams(0, dp(42), 1)
        );

        Button smaller = makeButton("−", 0xFF46556B);
        smaller.setTextSize(18);

        sizeRow.addView(
            smaller,
            new LinearLayout.LayoutParams(dp(42), dp(40))
        );

        panelSizeBar = new SeekBar(this);
        panelSizeBar.setMax(60);
        panelSizeBar.setProgress(panelSizePercent - 70);

        LinearLayout.LayoutParams barParams =
            new LinearLayout.LayoutParams(0, dp(42), 2);

        barParams.setMargins(dp(5), 0, dp(5), 0);
        sizeRow.addView(panelSizeBar, barParams);

        Button bigger = makeButton("+", 0xFF087FA8);
        bigger.setTextSize(18);

        sizeRow.addView(
            bigger,
            new LinearLayout.LayoutParams(dp(42), dp(40))
        );

        root.addView(sizeRow);

        panelSizeLabel = new TextView(this);
        panelSizeLabel.setTextColor(0xFF55DFFF);
        panelSizeLabel.setTextSize(11);
        panelSizeLabel.setGravity(Gravity.CENTER);
        panelSizeLabel.setPadding(0, 0, 0, dp(4));

        root.addView(panelSizeLabel);

        updatePanelSizeLabel();

        smaller.setOnClickListener(v ->
            setPanelSize(panelSizePercent - 5)
        );

        bigger.setOnClickListener(v ->
            setPanelSize(panelSizePercent + 5)
        );

        panelSizeBar.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(
                    SeekBar bar,
                    int progress,
                    boolean fromUser
                ) {
                    if (fromUser) {
                        setPanelSize(progress + 70);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {}

                @Override
                public void onStopTrackingTouch(SeekBar bar) {}
            }
        );
    }

    // PANEL PENGATURAN GELEMBUNG

    private void showPanel() {
        if (panel != null) return;

        loadSettings();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(10), dp(12), dp(12));
        root.setBackground(background(0xFF172238, 16));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView heading = new TextView(this);
        heading.setText("UNYIL ASISTEN");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(17);
        heading.setTypeface(null, 1);

        header.addView(
            heading,
            new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        Button minimize = makeButton("—", 0xFF46556B);

        header.addView(
            minimize,
            new LinearLayout.LayoutParams(dp(48), dp(44))
        );

        root.addView(header);

        buildPanelSizeControl(root);

        panelScroll = new ScrollView(this);
        panelScroll.setFillViewport(true);
        panelScroll.setVerticalScrollBarEnabled(true);

        ScrollView scroll = panelScroll;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        scroll.addView(content);

        content.addView(title("🔴 KONEKSI TIKTOK LIVE"));

        usernameInput = makeEdit(
            currentHandle,
            "Username TikTok tanpa @"
        );

        content.addView(usernameInput);

        statusText = new TextView(this);
        statusText.setTextSize(13);
        statusText.setPadding(0, dp(8), 0, dp(8));
        content.addView(statusText);
        updateStatus();

        Button connect = makeButton(
            "SAMBUNGKAN LIVE",
            0xFF16834A
        );

        content.addView(connect);

        connect.setOnClickListener(v -> {
            String handle = usernameInput.getText()
                .toString().trim().replace("@", "");

            if (handle.isEmpty()) {
                usernameInput.setError("Masukkan username TikTok");
                return;
            }

            saveUsername(handle);
            saveSettings();
            hideKeyboard();
            connectLive();
        });

        Button disconnect = makeButton(
            "PUTUSKAN LIVE",
            0xFFB83232
        );

        content.addView(disconnect);
        disconnect.setOnClickListener(v -> disconnectLive());

        content.addView(title("🔮 RAMALAN ZODIAK"));
        zodiacAutoEnabled = makeCheck(
            "Aktifkan ramalan otomatis dari tanggal lahir komentar",
            settings.optBoolean("zodiacAutoEnabled", true)
        );
        content.addView(zodiacAutoEnabled);
        TextView zodiacHint = new TextView(this);
        zodiacHint.setText("Penonton cukup komentar tanggal lahir, contoh 17-08-1995. Ramalan dibacakan otomatis. Centang = ON, tanpa centang = OFF.");
        zodiacHint.setTextColor(0xFFB7C5D8);
        zodiacHint.setTextSize(11);
        zodiacHint.setPadding(0, dp(2), 0, dp(8));
        content.addView(zodiacHint);


        content.addView(title("👋 UCAPAN ORANG MASUK"));

        joinEnabled = makeCheck(
            "Aktifkan ucapan orang masuk",
            settings.optBoolean("joinEnabled", false)
        );

        content.addView(joinEnabled);

        joinTextInput = makeEdit(
            settings.optString("joinText", DEFAULT_JOIN_TEXT),
            "Kalimat ucapan"
        );

        content.addView(joinTextInput);

        Button testJoin = makeButton(
            "TES UCAPAN MASUK",
            0xFF46556B
        );

        content.addView(testJoin);
        testJoin.setOnClickListener(v -> {
            saveSettings();
            speak(joinTextInput.getText().toString()
                .replace("{nama}", "Budi"));
        });

        content.addView(title("💬 PEMBACA KOMENTAR"));

        chatEnabled = makeCheck(
            "Aktifkan pembaca komentar",
            settings.optBoolean("chatEnabled", false)
        );

        content.addView(chatEnabled);

        chatName = makeCheck(
            "Sebut nama pengirim komentar",
            settings.optBoolean("chatName", false)
        );

        content.addView(chatName);

        Button testChat = makeButton(
            "TES SUARA KOMENTAR",
            0xFF46556B
        );

        content.addView(testChat);

        // PERBAIKAN TES KOMENTAR:
        // SUARA DAN GELEMBUNG KOMENTAR MUNCUL BERSAMAAN.

        testChat.setOnClickListener(v -> {
            saveSettings();

            String nama = "unyil_tes";
            String komentar = "Halo semuanya, apa kabar?";

            String suara = chatName.isChecked()
                ? "Budi berkomentar: " + komentar
                : komentar;

            String tampilan = "@" + nama + "\n" + komentar;

            putarSuara(suara, false, 0, tampilan);
        });

        content.addView(title("🎁 UCAPAN PENGIRIM GIFT"));

        giftEnabled = makeCheck(
            "Aktifkan ucapan gift otomatis",
            settings.optBoolean("giftEnabled", false)
        );

        content.addView(giftEnabled);

        giftTextInput = makeEdit(
            settings.optString(
                "giftText",
                "Terima kasih {nama} sudah mengirim {gift}. Semoga rezekinya lancar!"
            ),
            "Kalimat ucapan"
        );

        content.addView(giftTextInput);

        Button testGift = makeButton(
            "TES UCAPAN GIFT",
            0xFF46556B
        );

        content.addView(testGift);
        testGift.setOnClickListener(v -> {
            saveSettings();

            String text = giftTextInput.getText().toString()
                .replace("{nama}", "Teman")
                .replace("{gift}", "Mawar")
                .replace("{jumlah}", "1");

            speak(text);
        });

        content.addView(title("❤️ UCAPAN FOLLOW"));

        followEnabled = makeCheck(
            "Aktifkan suara Follow otomatis",
            settings.optBoolean("followEnabled", false)
        );

        content.addView(followEnabled);

        followTextInput = makeEdit(
            settings.optString("followText", DEFAULT_FOLLOW_TEXT),
            "Contoh: Terima kasih {nama} sudah follow!"
        );

        content.addView(followTextInput);

        Button testFollow = makeButton(
            "TES SUARA FOLLOW",
            0xFF46556B
        );

        content.addView(testFollow);
        testFollow.setOnClickListener(v -> {
            saveSettings();

            String text = followTextInput.getText().toString()
                .replace("{nama}", "Budi");

            speak(text);
        });

        content.addView(title("🔁 UCAPAN SHARE"));

        shareEnabled = makeCheck(
            "Aktifkan suara Share otomatis",
            settings.optBoolean("shareEnabled", false)
        );

        content.addView(shareEnabled);

        shareTextInput = makeEdit(
            settings.optString("shareText", DEFAULT_SHARE_TEXT),
            "Contoh: Terima kasih {nama} sudah share!"
        );

        content.addView(shareTextInput);

        Button testShare = makeButton(
            "TES SUARA SHARE",
            0xFF46556B
        );

        content.addView(testShare);
        testShare.setOnClickListener(v -> {
            saveSettings();

            String text = shareTextInput.getText().toString()
                .replace("{nama}", "Budi");

            speak(text);
        });

        content.addView(title("🔊 PENGATURAN SUARA"));

        TextView languageLabel = new TextView(this);
        languageLabel.setText("Bahasa");
        languageLabel.setTextColor(Color.WHITE);
        content.addView(languageLabel);

        languageSpinner = new Spinner(this);

        String[] languages = {
            "Bahasa Indonesia",
            "English"
        };

        ArrayAdapter<String> languageAdapter =
            new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                languages
            );

        languageAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        );

        languageSpinner.setAdapter(languageAdapter);

        languageSpinner.setSelection(
            settings.optString("language", "id-ID").equals("en-US")
                ? 1 : 0
        );

        content.addView(languageSpinner);

        TextView voiceLabel = new TextView(this);
        voiceLabel.setText("Pilihan suara Android");
        voiceLabel.setTextColor(Color.WHITE);
        content.addView(voiceLabel);

        voiceSpinner = new Spinner(this);
        content.addView(voiceSpinner);

        selectedVoice = settings.optString("voiceSelect", "");

        TextView speedLabel = new TextView(this);
        speedLabel.setText("Kecepatan suara");
        speedLabel.setTextColor(Color.WHITE);
        content.addView(speedLabel);

        speedBar = new SeekBar(this);
        speedBar.setMax(15);

        double speed = settings.optDouble("speed", 1.0);

        speedBar.setProgress(
            Math.max(0, Math.min(15, (int)Math.round((speed - 0.5) * 10)))
        );

        content.addView(speedBar);

        TextView volumeLabel = new TextView(this);
        volumeLabel.setText("Volume suara");
        volumeLabel.setTextColor(Color.WHITE);
        content.addView(volumeLabel);

        volumeBar = new SeekBar(this);
        volumeBar.setMax(10);
        volumeBar.setProgress(
            (int)Math.round(settings.optDouble("volume", 1.0) * 10)
        );

        content.addView(volumeBar);

        Button testVoice = makeButton(
            "TES SUARA",
            0xFF087FA8
        );

        content.addView(testVoice);
        testVoice.setOnClickListener(v -> {
            saveSettings();
            speak("Halo, ini suara Unyil Asisten. Tes suara berhasil.");
        });

        Button stopVoice = makeButton(
            "HENTIKAN SUARA",
            0xFFB83232
        );

        content.addView(stopVoice);
        stopVoice.setOnClickListener(v -> stopSpeech());


        Button save = makeButton(
            "SIMPAN SEMUA PENGATURAN",
            0xFF16834A
        );

        content.addView(save);
        save.setOnClickListener(v -> {
            saveUsername(usernameInput.getText().toString());
            saveSettings();
            hideKeyboard();
        });

        Button openApp = makeButton(
            "BUKA HALAMAN APK",
            0xFF46556B
        );

        content.addView(openApp);
        openApp.setOnClickListener(v -> openMainApp());

        int scrollHeight = getPanelScrollHeight();

        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);

        root.addView(
            scroll,
            new LinearLayout.LayoutParams(-1, scrollHeight)
        );

        panel = root;

        params = createParams(
            getPanelWidth(),
            scrollHeight + dp(165)
        );

        params.flags =
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;

        params.softInputMode =
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

        params.x = dp(8);

        params.y = Math.max(
            dp(8),
            getScreenHeight() - params.height - dp(20)
        );

        // TOMBOL PERKECIL PANEL

        minimize.setOnClickListener(v -> {
            if (usernameInput != null) {
                saveUsername(usernameInput.getText().toString());
                saveSettings();
            }

            removePanel();
            showBubble();
        });

        // GESER PANEL MELALUI BAGIAN JUDUL

        header.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY;
            float touchX, touchY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        params.x = startX +
                            (int)(event.getRawX() - touchX);

                        params.y = startY +
                            (int)(event.getRawY() - touchY);

                        params.x = Math.max(
                            0,
                            Math.min(
                                params.x,
                                getScreenWidth() - params.width
                            )
                        );

                        params.y = Math.max(
                            dp(8),
                            Math.min(
                                params.y,
                                getScreenHeight() - params.height
                            )
                        );

                        try {
                            wm.updateViewLayout(panel, params);
                        } catch (Exception ignored) {}

                        return true;
                }

                return true;
            }
        });

        wm.addView(panel, params);

        if (ttsReady) {
            loadAvailableVoices();
        }
    }

    // KEYBOARD DAN PANEL

    private void hideKeyboard() {
        try {
            if (usernameInput != null) {
                InputMethodManager imm =
                    (InputMethodManager)getSystemService(
                        INPUT_METHOD_SERVICE
                    );

                imm.hideSoftInputFromWindow(
                    usernameInput.getWindowToken(),
                    0
                );
            }
        } catch (Exception ignored) {}
    }

    private void removePanel() {
        if (panel != null) {
            if (panel.getParent() != null) {
                try {
                    wm.removeView(panel);
                } catch (Exception ignored) {}
            }

            panel = null;

            usernameInput = null;
            statusText = null;

            joinEnabled = null;
            chatEnabled = null;
            chatName = null;
            giftEnabled = null;
            followEnabled = null;
            shareEnabled = null;
            zodiacAutoEnabled = null;

            joinTextInput = null;
            giftTextInput = null;
            followTextInput = null;
            shareTextInput = null;

            languageSpinner = null;
            voiceSpinner = null;
            speedBar = null;
            volumeBar = null;

            soundListLayout = null;
            soundStatus = null;
            soundVolumeBar = null;

            panelScroll = null;
            panelSizeBar = null;
            panelSizeLabel = null;
        }
    }

    private void openMainApp() {
        Intent intent = getPackageManager()
            .getLaunchIntentForPackage(getPackageName());

        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
    }

    // SERVICE DIHENTIKAN

    @Override
    public void onDestroy() {
        connected = false;
        activeConnectedAt = 0;
        stopSpeech();

        commentQueue.clear();
        removeCommentOverlay();

        stopSoundPlayback();

        if (soundRecorder != null) {
            stopSoundRecording();
        }

        removePanel();
        removeBubble();

        if (socket != null) {
            socket.disconnect();
            socket.off();
            socket = null;
        }

        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }

        if (receiverRegistered) {
            try {
                unregisterReceiver(statusReceiver);
            } catch (Exception ignored) {}
        }

        if (soundReceiverRegistered) {
            try {
                unregisterReceiver(soundRefreshReceiver);
            } catch (Exception ignored) {}
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
