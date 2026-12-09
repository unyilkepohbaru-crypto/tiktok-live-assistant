
package com.unyil.asisten;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.FileOutputStream;

public class SoundBoardActivity extends Activity {

    private static final int PICK_AUDIO = 100;
    private static final int MIC_PERMISSION = 101;

    private LinearLayout listLayout;
    private TextView status;
    private SeekBar volumeBar;

    private MediaPlayer player;
    private MediaRecorder recorder;

    private File soundFolder;
    private File recordingFile;

    private String replaceName = null;
    private String replaceExtension = ".mp3";

    private int volume = 100;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        soundFolder = new File(getFilesDir(), "soundboard");
        if (!soundFolder.exists()) soundFolder.mkdirs();

        volume = getPreferences(0).getInt("volume", 100);

        buildScreen();
        refreshList();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 20, 20, 20);
        root.setBackgroundColor(0xFF172238);

        TextView heading = new TextView(this);
        heading.setText("🔊 UNYIL SOUND BOARD");
        heading.setTextColor(0xFFFFFFFF);
        heading.setTextSize(21);
        heading.setPadding(0, 0, 0, 18);
        root.addView(heading);

        Button add = button("PILIH MP3 DARI HP", 0xFF087FA8);
        root.addView(add);
        add.setOnClickListener(v -> chooseAudio(null, ".mp3"));

        Button record = button("🎙 MULAI REKAM SUARA", 0xFF16834A);
        root.addView(record);
        record.setOnClickListener(v -> startRecording());

        Button stopRecord = button("SELESAI REKAM", 0xFFB83232);
        root.addView(stopRecord);
        stopRecord.setOnClickListener(v -> stopRecording());

        Button stopPlay = button("⏹ STOP SUARA", 0xFFB83232);
        root.addView(stopPlay);
        stopPlay.setOnClickListener(v -> {
            stopPlayback();
            status.setText("Suara dihentikan");
        });

        TextView volumeTitle = new TextView(this);
        volumeTitle.setText("Volume semua suara");
        volumeTitle.setTextColor(0xFFFFFFFF);
        volumeTitle.setPadding(0, 18, 0, 0);
        root.addView(volumeTitle);

        volumeBar = new SeekBar(this);
        volumeBar.setMax(100);
        volumeBar.setProgress(volume);
        root.addView(volumeBar);

        volumeBar.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(
                    SeekBar bar, int value, boolean user
                ) {
                    volume = value;
                    getPreferences(0).edit()
                        .putInt("volume", volume).apply();

                    if (player != null) {
                        float level = volume / 100f;
                        player.setVolume(level, level);
                    }
                }

                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {}
            }
        );

        status = new TextView(this);
        status.setTextColor(0xFFFFD166);
        status.setPadding(0, 12, 0, 12);
        status.setText("Siap digunakan");
        root.addView(status);

        TextView listTitle = new TextView(this);
        listTitle.setText("DAFTAR SUARA");
        listTitle.setTextColor(0xFF55DFFF);
        listTitle.setTextSize(16);
        listTitle.setPadding(0, 15, 0, 10);
        root.addView(listTitle);

        listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);

        android.widget.ScrollView scroll =
            new android.widget.ScrollView(this);

        scroll.addView(listLayout);

        root.addView(
            scroll,
            new LinearLayout.LayoutParams(-1, 0, 1)
        );

        Button close = button("TUTUP SOUND BOARD", 0xFF46556B);
        root.addView(close);
        close.setOnClickListener(v -> finish());

        setContentView(root);
    }

    private Button button(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);

        android.graphics.drawable.GradientDrawable bg =
            new android.graphics.drawable.GradientDrawable();

        bg.setColor(color);
        bg.setCornerRadius(12);
        b.setBackground(bg);

        return b;
    }

    private void chooseAudio(String oldName, String oldExtension) {
        replaceName = oldName;
        replaceExtension = oldExtension;

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("audio/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        startActivityForResult(intent, PICK_AUDIO);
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
            data != null) {

            Uri uri = data.getData();

            if (uri != null) {
                importAudio(uri);
            }
        }
    }

    private void importAudio(Uri uri) {
        String name = replaceName;

        if (name == null) {
            name = "Suara_" + System.currentTimeMillis();
        }

        File destination = new File(
            soundFolder, name + replaceExtension
        );

        File temporary = new File(
            soundFolder, name + ".tmp"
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

            replaceName = null;
            replaceExtension = ".mp3";

            status.setText("Suara berhasil disimpan");
            refreshList();

        } catch (Exception e) {
            temporary.delete();
            status.setText("Gagal mengambil suara");

            Toast.makeText(
                this, e.getMessage(), Toast.LENGTH_LONG
            ).show();
        }
    }

    private void startRecording() {
        if (checkSelfPermission(
            android.Manifest.permission.RECORD_AUDIO
        ) != PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                new String[]{
                    android.Manifest.permission.RECORD_AUDIO
                },
                MIC_PERMISSION
            );
            return;
        }

        try {
            if (recorder != null) return;

            recordingFile = new File(
                soundFolder,
                "Rekaman_" + System.currentTimeMillis() + ".m4a"
            );

            if (Build.VERSION.SDK_INT >= 31) {
                recorder = new MediaRecorder(this);
            } else {
                recorder = new MediaRecorder();
            }

            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setOutputFile(recordingFile.getAbsolutePath());

            recorder.prepare();
            recorder.start();

            status.setText("🔴 Sedang merekam suara...");

        } catch (Exception e) {
            releaseRecorder();
            status.setText("Gagal memulai rekaman");

            Toast.makeText(
                this, e.getMessage(), Toast.LENGTH_LONG
            ).show();
        }
    }

    private void stopRecording() {
        if (recorder == null) {
            status.setText("Tidak ada rekaman aktif");
            return;
        }

        try {
            recorder.stop();

            status.setText("Rekaman berhasil disimpan");

            Toast.makeText(
                this, "Rekaman tersimpan", Toast.LENGTH_SHORT
            ).show();

        } catch (Exception e) {
            if (recordingFile != null) recordingFile.delete();
            status.setText("Rekaman gagal");
        }

        releaseRecorder();
        refreshList();
    }

    private void releaseRecorder() {
        if (recorder != null) {
            try { recorder.reset(); } catch (Exception ignored) {}
            try { recorder.release(); } catch (Exception ignored) {}
            recorder = null;
        }
    }

    private void play(File file) {
        stopPlayback();

        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());

            float level = volume / 100f;
            player.setVolume(level, level);

            player.setOnCompletionListener(mp -> {
                stopPlayback();
                if (status != null) {
                    status.setText("Pemutaran selesai");
                }
            });

            player.prepare();
            player.start();

            status.setText("Memutar: " + file.getName());

        } catch (Exception e) {
            stopPlayback();
            status.setText("Gagal memutar suara");
        }
    }

    private void stopPlayback() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
    }

    private void rename(File file) {
        EditText input = new EditText(this);

        input.setText(
            file.getName().substring(
                0, file.getName().lastIndexOf('.')
            )
        );

        new AlertDialog.Builder(this)
            .setTitle("Ganti nama suara")
            .setView(input)
            .setPositiveButton("SIMPAN", (dialog, which) -> {
                String name = input.getText().toString().trim();

                if (name.isEmpty()) return;

                name = name.replaceAll(
                    "[^a-zA-Z0-9_-]", "_"
                );

                File target = new File(
                    soundFolder, name + extension(file)
                );

                if (target.exists()) {
                    Toast.makeText(
                        this, "Nama sudah digunakan",
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                if (file.renameTo(target)) {
                    refreshList();
                    status.setText("Nama berhasil diganti");
                }
            })
            .setNegativeButton("BATAL", null)
            .show();
    }

    private String extension(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : ".m4a";
    }

    private void deleteSound(File file) {
        new AlertDialog.Builder(this)
            .setTitle("Hapus suara?")
            .setMessage(file.getName())
            .setPositiveButton("HAPUS", (dialog, which) -> {
                if (file.delete()) {
                    refreshList();
                    status.setText("Suara berhasil dihapus");
                }
            })
            .setNegativeButton("BATAL", null)
            .show();
    }

    private void refreshList() {
        if (listLayout == null) return;

        listLayout.removeAllViews();

        File[] files = soundFolder.listFiles();

        if (files == null || files.length == 0) {
            TextView empty = new TextView(this);
            empty.setText(
                "Belum ada suara. Pilih MP3 atau rekam suara."
            );
            empty.setTextColor(0xFFFFFFFF);
            listLayout.addView(empty);
            return;
        }

        for (File file : files) {
            if (!file.isFile() ||
                file.getName().endsWith(".tmp")) continue;

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, 8, 0, 12);

            TextView name = new TextView(this);
            name.setText("🔊 " + file.getName());
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(14);
            item.addView(name);

            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);

            Button play = button("PUTAR", 0xFF16834A);
            Button rename = button("NAMA", 0xFF46556B);
            Button replace = button("GANTI", 0xFF087FA8);
            Button delete = button("HAPUS", 0xFFB83232);

            buttons.addView(
                play, new LinearLayout.LayoutParams(0, -2, 1)
            );
            buttons.addView(
                rename, new LinearLayout.LayoutParams(0, -2, 1)
            );
            buttons.addView(
                replace, new LinearLayout.LayoutParams(0, -2, 1)
            );
            buttons.addView(
                delete, new LinearLayout.LayoutParams(0, -2, 1)
            );

            play.setOnClickListener(v -> play(file));
            rename.setOnClickListener(v -> rename(file));

            replace.setOnClickListener(v -> {
                chooseAudio(
                    file.getName().substring(
                        0, file.getName().lastIndexOf('.')
                    ),
                    extension(file)
                );
            });

            delete.setOnClickListener(v -> deleteSound(file));

            item.addView(buttons);
            listLayout.addView(item);

            View line = new View(this);
            line.setBackgroundColor(0xFF46556B);

            listLayout.addView(
                line, new LinearLayout.LayoutParams(-1, 1)
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] permissions,
        int[] grantResults
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        );

        if (requestCode == MIC_PERMISSION &&
            grantResults.length > 0 &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startRecording();

        } else if (requestCode == MIC_PERMISSION) {
            Toast.makeText(
                this, "Izin mikrofon diperlukan",
                Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    protected void onDestroy() {
        stopPlayback();

        if (recorder != null) {
            try {
                recorder.stop();
                if (recordingFile != null) recordingFile.delete();
            } catch (Exception ignored) {}

            releaseRecorder();
        }

        super.onDestroy();
    }
}
