
package com.unyil.asisten;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.JSObject;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONObject;

@CapacitorPlugin(name = "FloatingOverlay")
public class OverlayPlugin extends Plugin {

    public static final String ACTION_CONNECT =
        "com.unyil.asisten.CONNECT_LIVE";

    public static final String ACTION_DISCONNECT =
        "com.unyil.asisten.DISCONNECT_LIVE";

    public static final String ACTION_STATUS =
        "com.unyil.asisten.LIVE_STATUS";

    public static final String ACTION_SETTINGS =
        "com.unyil.asisten.SETTINGS_CHANGED";

    private BroadcastReceiver receiver;

    private SharedPreferences prefs() {
        return getContext().getSharedPreferences(
            "unyil_data",
            Context.MODE_PRIVATE
        );
    }

    @Override
    public void load() {
        super.load();

        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();

                if (ACTION_CONNECT.equals(action)) {
                    JSObject data = new JSObject();
                    String handle = intent.getStringExtra("handle");
                    data.put("handle", handle == null ? "" : handle);

                    getActivity().runOnUiThread(() ->
                        notifyListeners("connectRequested", data)
                    );

                } else if (ACTION_DISCONNECT.equals(action)) {
                    getActivity().runOnUiThread(() ->
                        notifyListeners(
                            "disconnectRequested",
                            new JSObject()
                        )
                    );

                } else if (ACTION_STATUS.equals(action)) {
                    JSObject data = new JSObject();

                    data.put("connected",
                        intent.getBooleanExtra("connected", false));

                    data.put("message",
                        intent.getStringExtra("message"));

                    data.put("handle",
                        intent.getStringExtra("handle"));

                    getActivity().runOnUiThread(() ->
                        notifyListeners("statusChanged", data)
                    );

                } else if (ACTION_SETTINGS.equals(action)) {
                    getActivity().runOnUiThread(() ->
                        notifyListeners(
                            "settingsChanged",
                            new JSObject()
                        )
                    );
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_CONNECT);
        filter.addAction(ACTION_DISCONNECT);
        filter.addAction(ACTION_STATUS);
        filter.addAction(ACTION_SETTINGS);

        if (Build.VERSION.SDK_INT >= 33) {
            getContext().registerReceiver(
                receiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED
            );
        } else {
            getContext().registerReceiver(receiver, filter);
        }
    }

    @PluginMethod
    public void show(PluginCall call) {
        if (!Settings.canDrawOverlays(getContext())) {
            Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getContext().getPackageName())
            );

            getActivity().startActivity(intent);
            call.reject("Izinkan tampil di atas aplikasi lain.");
            return;
        }

        try {
            Intent service = new Intent(
                getContext(),
                FloatingService.class
            );
            service.setAction(FloatingService.ACTION_SHOW_BUBBLE);

            if (Build.VERSION.SDK_INT >= 26) {
                getContext().startForegroundService(service);
            } else {
                getContext().startService(service);
            }

            call.resolve();

        } catch (Exception e) {
            call.reject(
                "Gagal menjalankan overlay: " + e.getMessage()
            );
        }
    }

    @PluginMethod
    public void hide(PluginCall call) {
        try {
            Intent service = new Intent(
                getContext(),
                FloatingService.class
            );

            getContext().stopService(service);
            call.resolve();

        } catch (Exception e) {
            call.reject(
                "Gagal menghentikan overlay: " + e.getMessage()
            );
        }
    }

    @PluginMethod
    public void updateStatus(PluginCall call) {
        try {
            String handle = call.getString("handle", "");

            if (handle == null || handle.trim().isEmpty()) {
                handle = prefs().getString("username", "");
            } else {
                handle = handle.trim().replace("@", "");
                prefs().edit()
                    .putString("username", handle)
                    .apply();
            }

            Intent intent = new Intent(ACTION_STATUS);
            intent.setPackage(getContext().getPackageName());

            intent.putExtra(
                "connected",
                call.getBoolean("connected", false)
            );

            intent.putExtra(
                "message",
                call.getString("message", "Belum terhubung")
            );

            intent.putExtra("handle", handle);

            getContext().sendBroadcast(intent);
            call.resolve();

        } catch (Exception e) {
            call.reject(
                "Gagal memperbarui status: " + e.getMessage()
            );
        }
    }

    @PluginMethod
    public void saveSettings(PluginCall call) {
        try {
            JSObject settings = call.getObject("settings");

            if (settings == null) {
                call.reject("Pengaturan kosong.");
                return;
            }

            String username = settings.getString("username", "");

            if (username != null && !username.trim().isEmpty()) {
                settings.put(
                    "username",
                    username.trim().replace("@", "")
                );

                prefs().edit()
                    .putString(
                        "username",
                        username.trim().replace("@", "")
                    )
                    .apply();
            }

            prefs().edit()
                .putString("unyilSettings", settings.toString())
                .apply();

            Intent intent = new Intent(ACTION_SETTINGS);
            intent.setPackage(getContext().getPackageName());
            getContext().sendBroadcast(intent);

            call.resolve();

        } catch (Exception e) {
            call.reject(
                "Gagal menyimpan pengaturan: " + e.getMessage()
            );
        }
    }

    @PluginMethod
    public void getSettings(PluginCall call) {
        try {
            String json = prefs().getString(
                "unyilSettings",
                "{}"
            );

            JSObject result = new JSObject();
            result.put("settings", new JSObject(json));
            result.put(
                "username",
                prefs().getString("username", "")
            );

            call.resolve(result);

        } catch (Exception e) {
            call.reject(
                "Gagal mengambil pengaturan: " + e.getMessage()
            );
        }
    }

    @Override
    protected void handleOnDestroy() {
        if (receiver != null) {
            try {
                getContext().unregisterReceiver(receiver);
            } catch (Exception ignored) {}
        }

        super.handleOnDestroy();
    }
}
