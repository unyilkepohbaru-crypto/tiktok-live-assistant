
package com.unyil.asisten;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class FloatingService extends Service {

    private WindowManager windowManager;
    private View bubble;
    private View panel;
    private WindowManager.LayoutParams params;

    private int jenis;

    @Override
    public void onCreate() {
        super.onCreate();
        buatNotifikasi();

        windowManager =
            (WindowManager) getSystemService(WINDOW_SERVICE);

        jenis = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        tampilkanBubble();
    }

    private void buatNotifikasi() {
        String channelId = "unyil_overlay";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                channelId,
                "Unyil Asisten",
                NotificationManager.IMPORTANCE_LOW
            );

            NotificationManager manager =
                getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, channelId);
        } else {
            builder = new Notification.Builder(this);
        }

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

    private int dp(int nilai) {
        return (int) (nilai *
            getResources().getDisplayMetrics().density);
    }

    private GradientDrawable bentuk(int warna, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(warna);
        bg.setCornerRadius(dp(radius));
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

    private void tampilkanBubble() {
        if (bubble != null) return;

        TextView tombol = new TextView(this);
        tombol.setText("U");
        tombol.setTextColor(Color.WHITE);
        tombol.setTextSize(24);
        tombol.setGravity(Gravity.CENTER);
        tombol.setBackground(bentuk(0xFF202A44, 40));

        bubble = tombol;
        params = buatParams(dp(65), dp(65));

        tombol.setOnTouchListener(new View.OnTouchListener() {
            int awalX, awalY;
            float sentuhX, sentuhY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        awalX = params.x;
                        awalY = params.y;
                        sentuhX = e.getRawX();
                        sentuhY = e.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        params.x = awalX +
                            (int)(e.getRawX() - sentuhX);
                        params.y = awalY +
                            (int)(e.getRawY() - sentuhY);

                        windowManager.updateViewLayout(bubble, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                        float dx = e.getRawX() - sentuhX;
                        float dy = e.getRawY() - sentuhY;

                        if (Math.abs(dx) < 10 && Math.abs(dy) < 10) {
                            hapusBubble();
                            tampilkanPanel();
                        }
                        return true;
                }
                return true;
            }
        });

        windowManager.addView(bubble, params);
    }

    private void hapusBubble() {
        if (bubble != null) {
            windowManager.removeView(bubble);
            bubble = null;
        }
    }

    private void tampilkanPanel() {
        if (panel != null) return;

        LinearLayout utama = new LinearLayout(this);
        utama.setOrientation(LinearLayout.VERTICAL);
        utama.setPadding(dp(12), dp(10), dp(12), dp(12));
        utama.setBackground(bentuk(0xFF172238, 16));

        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);

        TextView judul = new TextView(this);
        judul.setText("UNYIL ASISTEN");
        judul.setTextColor(Color.WHITE);
        judul.setTextSize(16);
        judul.setTypeface(null, 1);

        kepala.addView(judul,
            new LinearLayout.LayoutParams(0, dp(42), 1));

        Button kecil = new Button(this);
        kecil.setText("—");
        kecil.setTextSize(18);
        kepala.addView(kecil,
            new LinearLayout.LayoutParams(dp(48), dp(42)));

        Button tutup = new Button(this);
        tutup.setText("X");
        kepala.addView(tutup,
            new LinearLayout.LayoutParams(dp(48), dp(42)));

        utama.addView(kepala);

        TextView status = new TextView(this);
        status.setText("● UNYIL ASISTEN AKTIF");
        status.setTextColor(0xFF65E6A5);
        status.setTextSize(13);
        status.setPadding(0, dp(12), 0, dp(8));
        utama.addView(status);

        TextView komentar = new TextView(this);
        komentar.setText(
            "Panel komentar TikTok LIVE\n\n" +
            "Komentar akan ditampilkan setelah dihubungkan."
        );
        komentar.setTextColor(Color.WHITE);
        komentar.setTextSize(13);
        komentar.setPadding(dp(10), dp(12), dp(10), dp(12));
        komentar.setBackground(bentuk(0xFF263650, 10));
        utama.addView(komentar,
            new LinearLayout.LayoutParams(
                -1, dp(115)
            ));

        Button suara = new Button(this);
        suara.setText("SUARA: ON");
        utama.addView(suara,
            new LinearLayout.LayoutParams(-1, dp(45)));

        final boolean[] suaraAktif = {true};

        suara.setOnClickListener(v -> {
            suaraAktif[0] = !suaraAktif[0];
            suara.setText(
                suaraAktif[0] ? "SUARA: ON" : "SUARA: OFF"
            );
        });

        panel = utama;
        params = buatParams(dp(290), WindowManager.LayoutParams.WRAP_CONTENT);

        kepala.setOnTouchListener(new View.OnTouchListener() {
            int awalX, awalY;
            float sentuhX, sentuhY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        awalX = params.x;
                        awalY = params.y;
                        sentuhX = e.getRawX();
                        sentuhY = e.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        params.x = awalX +
                            (int)(e.getRawX() - sentuhX);
                        params.y = awalY +
                            (int)(e.getRawY() - sentuhY);

                        windowManager.updateViewLayout(panel, params);
                        return true;
                }
                return true;
            }
        });

        kecil.setOnClickListener(v -> {
            hapusPanel();
            tampilkanBubble();
        });

        tutup.setOnClickListener(v -> stopSelf());

        windowManager.addView(panel, params);
    }

    private void hapusPanel() {
        if (panel != null) {
            windowManager.removeView(panel);
            panel = null;
        }
    }

    @Override
    public void onDestroy() {
        hapusPanel();
        hapusBubble();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
