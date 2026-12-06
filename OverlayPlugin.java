
package com.unyil.asisten;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "FloatingOverlay")
public class OverlayPlugin extends Plugin {

    @PluginMethod
    public void show(PluginCall call) {
        if (!Settings.canDrawOverlays(getContext())) {
            Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getContext().getPackageName())
            );
            getActivity().startActivity(intent);
            call.reject("Izinkan tampil di atas aplikasi lain, lalu coba lagi.");
            return;
        }

        Intent service = new Intent(getContext(), FloatingService.class);
        getContext().startForegroundService(service);
        call.resolve();
    }

    @PluginMethod
    public void hide(PluginCall call) {
        Intent service = new Intent(getContext(), FloatingService.class);
        getContext().stopService(service);
        call.resolve();
    }
}
