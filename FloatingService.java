
package com.unyil.asisten;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

public class FloatingService extends Service {

    private WindowManager windowManager;
    private ImageView bubble;
    private WindowManager.LayoutParams params;

    @Override
    public void onCreate() {
        super.onCreate();
        buatNotifikasi();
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
            .setContentText("Gelembung mengambang sedang berjalan")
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

    private void tampilkanBubble() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        bubble = new ImageView(this);
        bubble.setImageResource(getApplicationInfo().icon);
        bubble.setScaleType(ImageView.ScaleType.CENTER_CROP);

        GradientDrawable bentuk = new GradientDrawable();
        bentuk.setShape(GradientDrawable.OVAL);
        bentuk.setColor(0xFF202A44);

        bubble.setBackground(bentuk);
        bubble.setClipToOutline(true);

        int jenis = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
            65,
            65,
            jenis,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 20;
        params.y = 200;

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int awalX, awalY;
            private float awalSentuhX, awalSentuhY;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        awalX = params.x;
                        awalY = params.y;
                        awalSentuhX = event.getRawX();
                        awalSentuhY = event.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        params.x = awalX +
                            (int)(event.getRawX() - awalSentuhX);
                        params.y = awalY +
                            (int)(event.getRawY() - awalSentuhY);

                        windowManager.updateViewLayout(bubble, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                        float dx = event.getRawX() - awalSentuhX;
                        float dy = event.getRawY() - awalSentuhY;

                        if (Math.abs(dx) < 10 && Math.abs(dy) < 10) {
                            Intent intent = getPackageManager()
                                .getLaunchIntentForPackage(getPackageName());

                            if (intent != null) {
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(intent);
                            }
                        }
                        return true;
                }
                return true;
            }
        });

        windowManager.addView(bubble, params);
    }

    @Override
    public void onDestroy() {
        if (bubble != null && windowManager != null) {
            windowManager.removeView(bubble);
            bubble = null;
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
