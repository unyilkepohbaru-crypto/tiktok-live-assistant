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
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.content.res.ColorStateList;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FloatingService extends Service {

    private WindowManager wm;
    private View bubble, panel;
    private WindowManager.LayoutParams params;

    private TextView statusText;
    private TextView bubbleStatusText;
    private EditText usernameInput;
    private ImageView bubbleLogo;

    private boolean connected = false;
    private int jenis;

    private String currentHandle = "";
    private String currentMessage = "LIVE BELUM TERHUBUNG";

    private SharedPreferences penyimpanan;

    private void simpanUsername(String username) {
        currentHandle = username == null ? "" : username.trim().replace("@", "");

        penyimpanan.edit()
            .putString("username", currentHandle)
            .apply();
    }

    private String ambilUsername() {
        return penyimpanan.getString("username", "");
    }

    private final BroadcastReceiver statusReceiver =
        new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {

                connected = intent.getBooleanExtra("connected", false);

                String message = intent.getStringExtra("message");
                String handle = intent.getStringExtra("handle");

                if (message != null && !message.isEmpty()) {
                    currentMessage = message;
                }

                if (handle != null && !handle.trim().isEmpty()) {
                    simpanUsername(handle);
                }

                if (currentHandle.isEmpty() && message != null) {
                    Matcher matcher = Pattern
                        .compile("@([a-zA-Z0-9._]+)")
                        .matcher(message);

                    if (matcher.find()) {
                        simpanUsername(matcher.group(1));
                    }
                }

                perbaruiBubble();
                perbaruiStatus();
            }
        };

    @Override
    public void onCreate() {
        super.onCreate();

        penyimpanan = getSharedPreferences(
            "unyil_data",
            MODE_PRIVATE
        );

        currentHandle = ambilUsername();

        buatNotifikasi();

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        jenis = Build.VERSION.SDK_INT >= 26
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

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

        tampilkanBubble();
    }

    private void buatNotifikasi() {
        String id = "unyil_overlay";

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel =
                new NotificationChannel(
                    id,
                    "Unyil Asisten",
                    NotificationManager.IMPORTANCE_LOW
                );

            getSystemService(NotificationManager.class)
                .createNotificationChannel(channel);
        }

        Notification.Builder builder =
            Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, id)
                : new Notification.Builder(this);

        Notification notification = builder
            .setContentTitle("Unyil Asisten aktif")
            .setContentText("Panel melayang sedang berjalan")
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

    private int dp(int n) {
        return (int) (
            n * getResources().getDisplayMetrics().density
        );
    }

    private GradientDrawable bentuk(int warna, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(warna);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private GradientDrawable bentukStatus(int warna) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF111827);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(2), warna);
        return bg;
    }

    private WindowManager.LayoutParams buatParams(
        int lebar, int tinggi
    ) {
        WindowManager.LayoutParams p =
            new WindowManager.LayoutParams(
                lebar,
                tinggi,
                jenis,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            );

        p.gravity = Gravity.TOP | Gravity.START;
        p.x = 20;
        p.y = 200;

        return p;
    }

    private void kirimPerintah(String action, String handle) {
        Intent intent = new Intent(action);
        intent.setPackage(getPackageName());

        if (handle != null) {
            intent.putExtra("handle", handle);
        }

        sendBroadcast(intent);
    }

    private void perbaruiBubble() {
        if (bubbleStatusText == null) return;

        int warna = connected
            ? 0xFF65E6A5
            : 0xFFFF7777;

        String nama = currentHandle.isEmpty()
            ? "Username belum diisi"
            : "@" + currentHandle;

        bubbleStatusText.setText(
            (connected
                ? "● LIVE TERHUBUNG"
                : "● LIVE BELUM TERHUBUNG")
            + "\n" + nama
        );

        bubbleStatusText.setTextColor(warna);

        if (bubble != null) {
            bubble.setBackground(bentukStatus(warna));
        }
    }

    private void tampilkanBubble() {
        if (bubble != null) return;

        LinearLayout wadah = new LinearLayout(this);
        wadah.setOrientation(LinearLayout.HORIZONTAL);
        wadah.setGravity(Gravity.CENTER_VERTICAL);
        wadah.setPadding(dp(10), dp(6), dp(10), dp(6));

        bubbleLogo = new ImageView(this);
        bubbleLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bubbleLogo.setPadding(dp(2), dp(2), dp(2), dp(2));

        int logoId = getResources().getIdentifier(
            "unyil_logo",
            "drawable",
            getPackageName()
        );

        if (logoId != 0) {
            bubbleLogo.setImageResource(logoId);
        } else {
            bubbleLogo.setImageResource(getApplicationInfo().icon);
        }

        wadah.addView(
            bubbleLogo,
            new LinearLayout.LayoutParams(dp(44), dp(44))
        );

        bubbleStatusText = new TextView(this);
        bubbleStatusText.setTextSize(12);
        bubbleStatusText.setTypeface(null, 1);
        bubbleStatusText.setGravity(Gravity.CENTER);
        bubbleStatusText.setSingleLine(false);
        bubbleStatusText.setMaxLines(2);
        bubbleStatusText.setEllipsize(TextUtils.TruncateAt.END);

        LinearLayout.LayoutParams teksParams =
            new LinearLayout.LayoutParams(0, -1, 1);

        teksParams.leftMargin = dp(5);

        wadah.addView(bubbleStatusText, teksParams);

        bubble = wadah;
        perbaruiBubble();

        params = buatParams(dp(260), dp(68));

        wadah.setOnTouchListener(
            new View.OnTouchListener() {

                int x, y;
                float sx, sy;

                @Override
                public boolean onTouch(View v, MotionEvent e) {

                    switch (e.getAction()) {

                        case MotionEvent.ACTION_DOWN:
                            x = params.x;
                            y = params.y;
                            sx = e.getRawX();
                            sy = e.getRawY();
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            params.x = x + (int)(e.getRawX() - sx);
                            params.y = y + (int)(e.getRawY() - sy);
                            wm.updateViewLayout(bubble, params);
                            return true;

                        case MotionEvent.ACTION_UP:
                            if (
                                Math.abs(e.getRawX() - sx) < 10 &&
                                Math.abs(e.getRawY() - sy) < 10
                            ) {
                                hapusBubble();
                                tampilkanPanel();
                            }
                            return true;
                    }

                    return true;
                }
            }
        );

        wm.addView(bubble, params);
    }

    private void hapusBubble() {
        if (bubble != null) {
            wm.removeView(bubble);
            bubble = null;
            bubbleStatusText = null;
            bubbleLogo = null;
        }
    }

    private void tampilkanPanel() {
        if (panel != null) return;

        LinearLayout utama = new LinearLayout(this);
        utama.setOrientation(LinearLayout.VERTICAL);
        utama.setPadding(dp(12), dp(10), dp(12), dp(12));
        utama.setBackground(bentuk(0xFF172238, 16));

        LinearLayout kepala = new LinearLayout(this);
        kepala.setGravity(Gravity.CENTER_VERTICAL);

        TextView judul = new TextView(this);
        judul.setText("UNYIL ASISTEN");
        judul.setTextColor(Color.WHITE);
        judul.setTextSize(16);
        judul.setTypeface(null, 1);

        kepala.addView(
            judul,
            new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        Button kecil = new Button(this);
        kecil.setText("—");
        kepala.addView(
            kecil,
            new LinearLayout.LayoutParams(dp(45), dp(45))
        );

        Button tutup = new Button(this);
        tutup.setText("X");
        kepala.addView(
            tutup,
            new LinearLayout.LayoutParams(dp(45), dp(45))
        );

        utama.addView(kepala);

        TextView label = new TextView(this);
        label.setText("USERNAME TIKTOK");
        label.setTextColor(0xFF55DFFF);
        label.setTextSize(13);
        label.setPadding(0, dp(10), 0, dp(4));
        utama.addView(label);

        usernameInput = new EditText(this);
        usernameInput.setSingleLine(true);
        usernameInput.setTextColor(Color.BLACK);
        usernameInput.setHintTextColor(0xFF777777);
        usernameInput.setHint("Masukkan username tanpa @");
        usernameInput.setText(currentHandle);
        usernameInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        usernameInput.setBackground(bentuk(0xFFFFFFFF, 8));

        utama.addView(
            usernameInput,
            new LinearLayout.LayoutParams(-1, dp(48))
        );

        statusText = new TextView(this);
        statusText.setTextSize(14);
        statusText.setPadding(0, dp(12), 0, dp(12));
        utama.addView(statusText);
        perbaruiStatus();

        Button sambung = new Button(this);
        sambung.setText("SAMBUNGKAN LIVE");
        sambung.setBackgroundColor(0xFF16834A);
        utama.addView(sambung);

        sambung.setOnClickListener(v -> {

            String handle = usernameInput.getText()
                .toString().trim().replace("@", "");

            if (handle.isEmpty()) {
                usernameInput.setError("Username harus diisi");
                return;
            }

            simpanUsername(handle);
            connected = false;

            perbaruiBubble();
            perbaruiStatus();

            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(usernameInput.getWindowToken(), 0);

            kirimPerintah(
                OverlayPlugin.ACTION_CONNECT,
                currentHandle
            );
        });

        Button putus = new Button(this);
        putus.setText("PUTUSKAN LIVE");
        putus.setBackgroundColor(0xFFB83232);
        utama.addView(putus);

        putus.setOnClickListener(v -> {
            connected = false;
            perbaruiBubble();
            perbaruiStatus();

            kirimPerintah(
                OverlayPlugin.ACTION_DISCONNECT,
                null
            );
        });

        Button suara = new Button(this);
        suara.setText("BUKA PENGATURAN SUARA");
        utama.addView(suara);
        suara.setOnClickListener(v -> bukaAplikasi());

        panel = utama;

        params = buatParams(
            dp(290),
            WindowManager.LayoutParams.WRAP_CONTENT
        );

        params.flags =
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;

        params.softInputMode =
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN;

        kepala.setOnTouchListener(
            new View.OnTouchListener() {

                int x, y;
                float sx, sy;

                @Override
                public boolean onTouch(View v, MotionEvent e) {

                    switch (e.getAction()) {

                        case MotionEvent.ACTION_DOWN:
                            x = params.x;
                            y = params.y;
                            sx = e.getRawX();
                            sy = e.getRawY();
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            params.x = x + (int)(e.getRawX() - sx);
                            params.y = y + (int)(e.getRawY() - sy);
                            wm.updateViewLayout(panel, params);
                            return true;
                    }

                    return true;
                }
            }
        );

        kecil.setOnClickListener(v -> {

            if (usernameInput != null) {
                String handle = usernameInput.getText()
                    .toString().trim().replace("@", "");

                if (!handle.isEmpty()) {
                    simpanUsername(handle);
                }
            }

            hapusPanel();
            tampilkanBubble();
        });

        tutup.setOnClickListener(v -> stopSelf());

        wm.addView(panel, params);
    }

    private void perbaruiStatus() {
        if (statusText == null) return;

        String nama = currentHandle.isEmpty()
            ? "Username belum diisi"
            : "@" + currentHandle;

        statusText.setText(
            (connected
                ? "● LIVE TERHUBUNG\n"
                : "● LIVE BELUM TERHUBUNG\n")
            + nama
        );

        statusText.setTextColor(
            connected ? 0xFF65E6A5 : 0xFFFF7777
        );
    }

    private void hapusPanel() {
        if (panel != null) {
            wm.removeView(panel);
            panel = null;
            statusText = null;
            usernameInput = null;
        }
    }

    private void bukaAplikasi() {
        Intent intent = getPackageManager()
            .getLaunchIntentForPackage(getPackageName());

        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
    }

    @Override
    public void onDestroy() {
        hapusPanel();
        hapusBubble();

        try {
            unregisterReceiver(statusReceiver);
        } catch (Exception ignored) {}

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

