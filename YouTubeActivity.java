
package com.unyil.asisten;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;
import android.media.MediaPlayer;
import android.widget.Toast;

public class YouTubeActivity extends Activity {

    public static final String EXTRA_URL = "youtube_url";

    private static final int PILIH_VIDEO = 201;
    private static final int PILIH_MUSIK = 202;

    private VideoView videoView;
    private MediaPlayer mediaPlayer;

    private TextView statusVideo;
    private TextView statusMusik;

    private Uri videoUri;
    private Uri musikUri;

    private Button tombolVideo;
    private Button tombolMusik;
    private Button tombolPiP;

    private boolean sedangPiP = false;
    private boolean videoSiap = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buatTampilan();
    }

    private int dp(float nilai) {
        return (int) (nilai * getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    private void buatTampilan() {

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(12, 18, 30));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(8), dp(10), dp(8));

        scroll.addView(root);

        TextView judul = new TextView(this);
        judul.setText("UNYIL ASISTEN - MEDIA PLAYER");
        judul.setTextColor(Color.WHITE);
        judul.setTextSize(17);
        judul.setGravity(Gravity.CENTER);
        judul.setPadding(5, dp(8), 5, dp(8));
        root.addView(judul);

        tombolVideo = buatTombol("PILIH VIDEO DARI GALERI");
        root.addView(tombolVideo);

        statusVideo = buatStatus("Belum ada video dipilih");
        root.addView(statusVideo);

        videoView = new VideoView(this);
        videoView.setBackgroundColor(Color.BLACK);

        LinearLayout.LayoutParams videoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(220)
                );

        videoParams.setMargins(0, dp(5), 0, dp(5));
        root.addView(videoView, videoParams);

        MediaController controller = new MediaController(this);
        videoView.setMediaController(controller);
        controller.setAnchorView(videoView);

        videoView.setOnPreparedListener(mp -> {
            videoSiap = true;
            mp.setLooping(false);

            statusVideo.setText("Video siap diputar");

            videoView.start();
            statusVideo.setText("Video sedang diputar");
        });

        videoView.setOnCompletionListener(mp -> {
            statusVideo.setText("Video selesai");
        });

        videoView.setOnErrorListener((mp, what, extra) -> {
            videoSiap = false;
            statusVideo.setText("Video gagal diputar. Coba video lain.");

            Toast.makeText(
                    this,
                    "Format video tidak didukung atau video tidak bisa dibuka",
                    Toast.LENGTH_LONG
            ).show();

            return true;
        });

        LinearLayout kontrolVideo = new LinearLayout(this);
        kontrolVideo.setOrientation(LinearLayout.HORIZONTAL);

        Button putarVideo = buatTombol("PUTAR");
        Button jedaVideo = buatTombol("JEDA");
        Button stopVideo = buatTombol("STOP");

        kontrolVideo.addView(putarVideo,
                new LinearLayout.LayoutParams(0, dp(45), 1));

        kontrolVideo.addView(jedaVideo,
                new LinearLayout.LayoutParams(0, dp(45), 1));

        kontrolVideo.addView(stopVideo,
                new LinearLayout.LayoutParams(0, dp(45), 1));

        root.addView(kontrolVideo);

        tombolVideo.setOnClickListener(v -> pilihVideo());

        putarVideo.setOnClickListener(v -> {
            if (videoUri == null) {
                pilihVideo();
            } else if (videoSiap) {
                videoView.start();
                statusVideo.setText("Video sedang diputar");
            } else {
                videoView.setVideoURI(videoUri);
                statusVideo.setText("Menyiapkan video...");
            }
        });

        jedaVideo.setOnClickListener(v -> {
            if (videoView != null && videoView.isPlaying()) {
                videoView.pause();
                statusVideo.setText("Video dijeda");
            }
        });

        stopVideo.setOnClickListener(v -> {
            if (videoUri != null) {
                videoView.stopPlayback();
                videoSiap = false;
                videoView.setVideoURI(videoUri);
                statusVideo.setText("Video dihentikan");
            }
        });

        TextView garis = new TextView(this);
        garis.setText("━━━━━━━━━━━━━━━━━━━━");
        garis.setTextColor(Color.GRAY);
        garis.setGravity(Gravity.CENTER);
        garis.setPadding(0, dp(7), 0, dp(7));
        root.addView(garis);

        tombolMusik = buatTombol("PILIH MUSIK / MP3");
        root.addView(tombolMusik);

        statusMusik = buatStatus("Belum ada musik dipilih");
        root.addView(statusMusik);

        LinearLayout kontrolMusik = new LinearLayout(this);
        kontrolMusik.setOrientation(LinearLayout.HORIZONTAL);

        Button putarMusik = buatTombol("PUTAR");
        Button jedaMusik = buatTombol("JEDA");
        Button stopMusik = buatTombol("STOP");

        kontrolMusik.addView(putarMusik,
                new LinearLayout.LayoutParams(0, dp(45), 1));

        kontrolMusik.addView(jedaMusik,
                new LinearLayout.LayoutParams(0, dp(45), 1));

        kontrolMusik.addView(stopMusik,
                new LinearLayout.LayoutParams(0, dp(45), 1));

        root.addView(kontrolMusik);

        tombolMusik.setOnClickListener(v -> pilihMusik());

        putarMusik.setOnClickListener(v -> {
            if (musikUri == null) {
                pilihMusik();
            } else {
                putarAudio();
            }
        });

        jedaMusik.setOnClickListener(v -> {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                statusMusik.setText("Musik dijeda");
            }
        });

        stopMusik.setOnClickListener(v -> {
            hentikanMusik();
            statusMusik.setText("Musik dihentikan");
        });

        tombolPiP = buatTombol("MENGAMBANG SAAT BUKA TIKTOK");
        tombolPiP.setBackgroundColor(Color.rgb(0, 125, 170));
        root.addView(tombolPiP);

        tombolPiP.setOnClickListener(v -> masukPiP());

        Button tutup = buatTombol("TUTUP MEDIA PLAYER");
        tutup.setBackgroundColor(Color.rgb(170, 40, 40));
        root.addView(tutup);

        tutup.setOnClickListener(v -> finish());

        setContentView(scroll);
    }

    private Button buatTombol(String tulisan) {
        Button button = new Button(this);
        button.setText(tulisan);
        button.setTextColor(Color.WHITE);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setBackgroundColor(Color.rgb(28, 75, 115));

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(43)
                );

        params.setMargins(2, 2, 2, 2);
        button.setLayoutParams(params);

        return button;
    }

    private TextView buatStatus(String tulisan) {
        TextView text = new TextView(this);
        text.setText(tulisan);
        text.setTextColor(Color.WHITE);
        text.setTextSize(12);
        text.setPadding(5, dp(5), 5, dp(5));
        return text;
    }

    // PILIH VIDEO LANGSUNG DARI GALERI
    private void pilihVideo() {
        try {
            Intent intent = new Intent(
                    Intent.ACTION_PICK,
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            );

            intent.setType("video/*");

            startActivityForResult(intent, PILIH_VIDEO);

        } catch (Exception e) {
            try {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("video/*");
                intent.addCategory(Intent.CATEGORY_OPENABLE);

                startActivityForResult(intent, PILIH_VIDEO);

            } catch (Exception ex) {
                Toast.makeText(
                        this,
                        "Galeri video tidak ditemukan",
                        Toast.LENGTH_LONG
                ).show();
            }
        }
    }

    // PILIH MUSIK
    private void pilihMusik() {
        try {
            Intent intent = new Intent(
                    Intent.ACTION_PICK,
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            );

            intent.setType("audio/*");

            startActivityForResult(intent, PILIH_MUSIK);

        } catch (Exception e) {
            try {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("audio/*");
                intent.addCategory(Intent.CATEGORY_OPENABLE);

                startActivityForResult(intent, PILIH_MUSIK);

            } catch (Exception ex) {
                Toast.makeText(
                        this,
                        "Pemilih musik tidak ditemukan",
                        Toast.LENGTH_LONG
                ).show();
            }
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK ||
                data == null ||
                data.getData() == null) {
            return;
        }

        Uri uri = data.getData();

        if (requestCode == PILIH_VIDEO) {

            videoUri = uri;
            videoSiap = false;

            try {
                videoView.stopPlayback();
            } catch (Exception ignored) {
            }

            videoView.setVideoURI(videoUri);

            statusVideo.setText("Menyiapkan video...");

            Toast.makeText(
                    this,
                    "Video dipilih",
                    Toast.LENGTH_SHORT
            ).show();
        }

        if (requestCode == PILIH_MUSIK) {
            musikUri = uri;
            statusMusik.setText("Musik dipilih");
            putarAudio();
        }
    }

    private void putarAudio() {
        if (musikUri == null) {
            return;
        }

        try {
            hentikanMusik();

            mediaPlayer = new MediaPlayer();

            mediaPlayer.setDataSource(this, musikUri);

            mediaPlayer.setOnPreparedListener(mp -> {
                mp.start();
                statusMusik.setText("Musik sedang diputar");
            });

            mediaPlayer.setOnCompletionListener(mp -> {
                statusMusik.setText("Musik selesai");
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                statusMusik.setText("Gagal memutar musik");
                return true;
            });

            mediaPlayer.prepareAsync();

        } catch (Exception e) {
            statusMusik.setText("Tidak dapat memutar musik");

            Toast.makeText(
                    this,
                    "Gagal membuka musik",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void hentikanMusik() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }

            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }

            mediaPlayer = null;
        }
    }

    private void masukPiP() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(
                    this,
                    "Mengambang membutuhkan Android 8 atau lebih baru",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        if (videoUri == null || !videoSiap) {
            Toast.makeText(
                    this,
                    "Pilih dan putar video terlebih dahulu",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        try {
            PictureInPictureParams params =
                    new PictureInPictureParams.Builder()
                            .setAspectRatio(new Rational(16, 9))
                            .build();

            setPictureInPictureParams(params);
            enterPictureInPictureMode(params);

        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Mode mengambang gagal dibuka",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (videoUri != null &&
                    videoView != null &&
                    videoView.isPlaying()) {
                masukPiP();
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(
            boolean isInPictureInPictureMode,
            Configuration newConfig) {

        super.onPictureInPictureModeChanged(
                isInPictureInPictureMode,
                newConfig
        );

        sedangPiP = isInPictureInPictureMode;

        if (sedangPiP && videoView != null) {
            videoView.setMediaController(null);
        }
    }

    @Override
    protected void onDestroy() {
        if (videoView != null) {
            try {
                videoView.stopPlayback();
            } catch (Exception ignored) {
            }
        }

        hentikanMusik();

        super.onDestroy();
    }
}
