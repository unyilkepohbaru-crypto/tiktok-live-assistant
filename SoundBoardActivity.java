
package com.unyil.asisten;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.FileOutputStream;

public class SoundBoardActivity extends Activity {

    public static final String ACTION_REFRESH =
        "com.unyil.asisten.SOUNDBOARD_REFRESH";

    private static final int PICK_AUDIO = 100;
    private static final int MIC_PERMISSION = 101;

    private File soundFolder;
    private String replaceName;
    private String replaceExtension;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        soundFolder = new File(getFilesDir(), "soundboard");
        if (!soundFolder.exists()) soundFolder.mkdirs();

        String action = getIntent().getStringExtra("action");

        if ("pick".equals(action)) {
            replaceName = getIntent().getStringExtra("name");
            replaceExtension = getIntent().getStringExtra(
                "extension"
            );

            if (replaceExtension == null) {
                replaceExtension = ".mp3";
            }

            chooseAudio();

        } else if ("permission".equals(action)) {
            requestMicrophone();

        } else {
            finish();
        }
    }

    private void chooseAudio() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("audio/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        try {
            startActivityForResult(intent, PICK_AUDIO);
        } catch (Exception e) {
            Toast.makeText(
                this,
                "Tidak bisa membuka pemilih audio",
                Toast.LENGTH_LONG
            ).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(
        int requestCode,
        int resultCode,
        Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PICK_AUDIO &&
            resultCode == RESULT_OK &&
            data != null &&
            data.getData() != null) {

            importAudio(data.getData());
        }

        finish();
    }

    private void importAudio(Uri uri) {
        String name = replaceName;

        if (name == null || name.trim().isEmpty()) {
            name = "Suara_" + System.currentTimeMillis();
        }

        String ext = replaceExtension == null
            ? ".mp3"
            : replaceExtension;

        File destination = new File(
            soundFolder,
            name + ext
        );

        File temporary = new File(
            soundFolder,
            name + ".tmp"
        );

        try (
            InputStream input =
                getContentResolver().openInputStream(uri);
            FileOutputStream output =
                new FileOutputStream(temporary)
        ) {
            if (input == null) {
                throw new Exception("File tidak terbaca");
            }

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            output.flush();

            if (destination.exists() && !destination.delete()) {
                throw new Exception("Gagal mengganti file lama");
            }

            if (!temporary.renameTo(destination)) {
                throw new Exception("Gagal menyimpan file");
            }

            sendRefresh();
            Toast.makeText(
                this,
                "Suara berhasil disimpan",
                Toast.LENGTH_SHORT
            ).show();

        } catch (Exception e) {
            temporary.delete();

            Toast.makeText(
                this,
                "Gagal menyimpan audio: " + e.getMessage(),
                Toast.LENGTH_LONG
            ).show();
        }
    }

    private void requestMicrophone() {
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(
                android.Manifest.permission.RECORD_AUDIO
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                new String[]{
                    android.Manifest.permission.RECORD_AUDIO
                },
                MIC_PERMISSION
            );

        } else {
            sendRefresh();
            finish();
        }
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] permissions,
        int[] grantResults
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        );

        if (requestCode == MIC_PERMISSION) {
            if (grantResults.length > 0 &&
                grantResults[0] ==
                android.content.pm.PackageManager.PERMISSION_GRANTED) {

                sendRefresh();

            } else {
                Toast.makeText(
                    this,
                    "Izin mikrofon belum diberikan",
                    Toast.LENGTH_LONG
                ).show();
            }

            finish();
        }
    }

    private void sendRefresh() {
        Intent intent = new Intent(ACTION_REFRESH);
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    }
}
