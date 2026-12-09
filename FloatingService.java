
package com.unyil.asisten;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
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

import org.json.JSONObject;

import java.io.InputStream;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.socket.client.IO;
import io.socket.client.Socket;

public class FloatingService extends Service {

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

    private TextView bubbleText, statusText;
    private EditText usernameInput;
    private EditText joinTextInput, giftTextInput;
    private EditText followTextInput, shareTextInput;

    private CheckBox joinEnabled, chatEnabled, chatName, giftEnabled;
    private CheckBox followEnabled, shareEnabled;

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

    private int dp(int value) {
        return (int) (value * getResources()
            .getDisplayMetrics().density);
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

    // ==========================================
    // MEMUAT PENGATURAN
    // ==========================================

    private void loadSettings() {
        try {
            String saved = prefs.getString("unyilSettings", "{}");
            settings = new JSONObject(saved);
        } catch (Exception e) {
            settings = new JSONObject();
        }

        String oldText = settings.optString("joinText", "");

        if (
            oldText.isEmpty() ||
            oldText.equals("Halo {nama}, selamat datang di live kami!") ||
            oldText.equals("Halo {nama}, selamat datang!")
        ) {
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

        selectedVoice = settings.optString("voiceSelect", "");

        prefs.edit()
            .putString("unyilSettings", settings.toString())
            .apply();
    }

    // ==========================================
    // SIMPAN PENGATURAN
    // ==========================================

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

        windowType = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        createNotification();
        registerStatusReceiver();
        initializeTTS();

        showBubble();
        setupSocket();
    }

    // ==========================================
    // NOTIFIKASI
    // ==========================================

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

    // ==========================================
    // STATUS RECEIVER
    // ==========================================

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

    // ==========================================
    // TEXT TO SPEECH
    // ==========================================

    private void initializeTTS() {
        tts = new TextToSpeech(
            getApplicationContext(),
            result -> {
                if (result == TextToSpeech.SUCCESS) {
                    ttsReady = true;

                    handler.post(() -> {
                        loadAvailableVoices();
                        applyVoiceSettings();
                    });
                }
            }
        );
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
                if (availableVoices.get(i).getName()
                    .equals(selectedVoice)) {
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

    // ==========================================
    // SOCKET SERVER
    // ==========================================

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

            // STATUS SESI LIVE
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

            // EVENT KOMENTAR, GIFT, PENONTON, FOLLOW, SHARE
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

                } else if (
                    type.equals("comment") ||
                    type.equals("chat")
                ) {

                    if (settings.optBoolean("chatEnabled", false)) {
                        String comment = data.optString(
                            "comment",
                            data.optString("text", "")
                        );

                        if (!comment.isEmpty()) {
                            boolean sayName =
                                settings.optBoolean("chatName", false);

                            speakLive(
                                sayName
                                    ? name + " berkomentar: " + comment
                                    : comment,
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

                } else if (type.equals("follow")) {

                    if (settings.optBoolean("followEnabled", false)) {
                        String text = settings.optString(
                            "followText",
                            DEFAULT_FOLLOW_TEXT
                        );

                        text = text.replace("{nama}", name);

                        speakLive(text, eventSession);
                    }

                } else if (type.equals("share")) {

                    if (settings.optBoolean("shareEnabled", false)) {
                        String text = settings.optString(
                            "shareText",
                            DEFAULT_SHARE_TEXT
                        );

                        text = text.replace("{nama}", name);

                        speakLive(text, eventSession);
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

    // ==========================================
    // KONEKSI LIVE
    // ==========================================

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

    // ==========================================
    // SISTEM SUARA
    // ==========================================

    private void speak(String message) {
        putarSuara(message, false, 0);
    }

    private void speakLive(String message, long eventSession) {
        if (!connected ||
            activeConnectedAt == 0 ||
            eventSession != activeConnectedAt) {
            return;
        }

        putarSuara(message, true, eventSession);
    }

    private void putarSuara(
        String message,
        boolean liveEvent,
        long eventSession
    ) {
        if (!ttsReady ||
            tts == null ||
            message == null ||
            message.trim().isEmpty()) {
            return;
        }

        final int generation = speechGeneration;

        handler.post(() -> {
            if (generation != speechGeneration) return;

            if (liveEvent &&
                (!connected ||
                 activeConnectedAt == 0 ||
                 eventSession != activeConnectedAt)) {
                return;
            }

            try {
                applyVoiceSettings();

                float volume = (float) settings.optDouble(
                    "volume", 1.0
                );

                Bundle params = new Bundle();
                params.putFloat(
                    TextToSpeech.Engine.KEY_PARAM_VOLUME,
                    volume
                );

                tts.speak(
                    message,
                    TextToSpeech.QUEUE_ADD,
                    params,
                    "unyil_" + System.currentTimeMillis()
                );

            } catch (Exception ignored) {}
        });
    }

    private void stopSpeech() {
        speechGeneration++;

        handler.post(() -> {
            if (tts != null) {
                try {
                    tts.stop();
                } catch (Exception ignored) {}
            }
        });
    }

    // ==========================================
    // STATUS GELEMBUNG
    // ==========================================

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

    // ==========================================
    // LOGO
    // ==========================================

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
            return BitmapFactory.decodeResource(
                getResources(),
                logoId
            );
        }

        return null;
    }

    // ==========================================
    // GELEMBUNG
    // ==========================================

    private void showBubble() {
        if (bubble != null) return;

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setPadding(dp(12), dp(8), dp(12), dp(8));

        ImageView logo = new ImageView(this);

        Bitmap logoBitmap = loadUnyilLogo();

        if (logoBitmap != null) {
            logo.setImageBitmap(logoBitmap);
        } else {
            logo.setImageResource(
                android.R.drawable.sym_def_app_icon
            );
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

        bubble = layout;
        updateStatus();

        params = createParams(dp(235), dp(64));

        layout.setOnTouchListener(new View.OnTouchListener() {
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

                        wm.updateViewLayout(bubble, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (
                            Math.abs(event.getRawX() - touchX) < dp(8) &&
                            Math.abs(event.getRawY() - touchY) < dp(8)
                        ) {
                            removeBubble();
                            showPanel();
                        }
                        return true;
                }

                return true;
            }
        });

        wm.addView(bubble, params);
    }

    private void removeBubble() {
        if (bubble != null) {
            wm.removeView(bubble);
            bubble = null;
            bubbleText = null;
        }
    }

    // ==========================================
    // KOMPONEN PANEL
    // ==========================================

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

    // ==========================================
    // PANEL PENGATURAN GELEMBUNG
    // ==========================================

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

        ScrollView scroll = new ScrollView(this);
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

        // UCAPAN ORANG MASUK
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

        // PEMBACA KOMENTAR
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
        testChat.setOnClickListener(v -> {
            saveSettings();

            speak(
                chatName.isChecked()
                    ? "Budi berkomentar: Halo semuanya, apa kabar?"
                    : "Halo semuanya, apa kabar?"
            );
        });

        // UCAPAN GIFT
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

        // UCAPAN FOLLOW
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

        // UCAPAN SHARE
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

        // PENGATURAN SUARA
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

        // ==========================================
        // SOUND BOARD UNYIL
        // ==========================================

        content.addView(title("🎵 SOUND BOARD"));

        TextView soundBoardInfo = new TextView(this);
        soundBoardInfo.setText(
            "Pilih dan putar suara MP3 atau rekaman dari mikrofon."
        );
        soundBoardInfo.setTextColor(Color.WHITE);
        soundBoardInfo.setTextSize(12);
        soundBoardInfo.setPadding(0, dp(4), 0, dp(8));
        content.addView(soundBoardInfo);

        Button soundBoard = makeButton(
            "🔊 BUKA SOUND BOARD",
            0xFF087FA8
        );

        content.addView(soundBoard);

        soundBoard.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(
                    FloatingService.this,
                    SoundBoardActivity.class
                );

                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);

            } catch (Exception e) {
                currentMessage = "GAGAL MEMBUKA SOUND BOARD";
                updateStatus();
            }
        });

        // ==========================================
        // SIMPAN PENGATURAN
        // ==========================================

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

        root.addView(
            scroll,
            new LinearLayout.LayoutParams(
                -1,
                dp(490)
            )
        );

        panel = root;

        params = createParams(dp(320), -2);
        params.flags =
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;

        params.softInputMode =
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

        minimize.setOnClickListener(v -> {
            if (usernameInput != null) {
                saveUsername(usernameInput.getText().toString());
                saveSettings();
            }

            removePanel();
            showBubble();
        });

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

                        wm.updateViewLayout(panel, params);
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

    // ==========================================
    // KEYBOARD DAN PANEL
    // ==========================================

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
            wm.removeView(panel);
            panel = null;

            usernameInput = null;
            statusText = null;

            joinEnabled = null;
            chatEnabled = null;
            chatName = null;
            giftEnabled = null;
            followEnabled = null;
            shareEnabled = null;

            joinTextInput = null;
            giftTextInput = null;
            followTextInput = null;
            shareTextInput = null;

            languageSpinner = null;
            voiceSpinner = null;
            speedBar = null;
            volumeBar = null;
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

    // ==========================================
    // SERVICE DIHENTIKAN
    // ==========================================

    @Override
    public void onDestroy() {
        connected = false;
        activeConnectedAt = 0;
        stopSpeech();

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

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
