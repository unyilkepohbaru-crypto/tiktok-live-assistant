
package com.unyil.asisten;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.MediaController;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        buatTampilan();
    }

    private void buatTampilan() {

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12, 12, 12, 12);
        root.setBackgroundColor(Color.rgb(12, 18, 30));

        TextView judul = new TextView(this);
        judul.setText("UNYIL ASISTEN - MEDIA PLAYER");
        judul.setTextColor(Color.WHITE);
        judul.setTextSize(19);
        judul.setGravity(Gravity.CENTER);
        judul.setPadding(5, 15, 5, 15);
        root.addView(judul);

        tombolVideo = buatTombol("PILIH VIDEO DARI GALERI");
        root.addView(tombolVideo);

        statusVideo = buatStatus("Belum ada video dipilih");
        root.addView(statusVideo);

        videoView = new VideoView(this);
        videoView.setBackgroundColor(Color.BLACK);

        LinearLayout.LayoutParams videoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1
                );

        videoParams.setMargins(0, 10, 0, 10);
        root.addView(videoView, videoParams);

        MediaController controller = new MediaController(this);
        videoView.setMediaController(controller);
        controller.setAnchorView(videoView);

        LinearLayout kontrolVideo = new LinearLayout(this);
        kontrolVideo.setOrientation(LinearLayout.HORIZONTAL);

        Button putarVideo = buatTombol("PUTAR");
        Button jedaVideo = buatTombol("JEDA");
        Button stopVideo = buatTombol("STOP");

        kontrolVideo.addView(putarVideo,
                new LinearLayout.LayoutParams(0, 50, 1));
        kontrolVideo.addView(jedaVideo,
                new LinearLayout.LayoutParams(0, 50, 1));
        kontrolVideo.addView(stopVideo,
                new LinearLayout.LayoutParams(0, 50, 1));

        root.addView(kontrolVideo);

        putarVideo.setOnClickListener(v -> {
            if (videoUri != null) {
                videoView.start();
            } else {
                pilihVideo();
            }
        });

        jedaVideo.setOnClickListener(v -> {
            if (videoView.isPlaying()) {
                videoView.pause();
            }
        });

        stopVideo.setOnClickListener(v -> {
            if (videoUri != null) {
                videoView.stopPlayback();
                videoView.setVideoURI(videoUri);
            }
        });

        tombolVideo.setOnClickListener(v -> pilihVideo());

        TextView garis = new TextView(this);
        garis.setText("━━━━━━━━━━━━━━━━━━━━");
        garis.setTextColor(Color.GRAY);
        garis.setGravity(Gravity.CENTER);
        garis.setPadding(0, 12, 0, 12);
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
                new LinearLayout.LayoutParams(0, 50, 1));
        kontrolMusik.addView(jedaMusik,
                new LinearLayout.LayoutParams(0, 50, 1));
        kontrolMusik.addView(stopMusik,
                new LinearLayout.LayoutParams(0, 50, 1));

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

        setContentView(root);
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
                        LinearLayout.LayoutParams.MATCH_PARENT, 48
                );

        params.setMargins(3, 3, 3, 3);
        button.setLayoutParams(params);

        return button;
    }

    private TextView buatStatus(String tulisan) {
        TextView text = new TextView(this);
        text.setText(tulisan);
        text.setTextColor(Color.WHITE);
        text.setTextSize(13);
        text.setPadding(5, 8, 5, 8);
        return text;
    }

    private void pilihVideo() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PILIH_VIDEO);
    }

    private void pilihMusik() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("audio/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PILIH_MUSIK);
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null ||
                data.getData() == null) {
            return;
        }

        Uri uri = data.getData();

        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }

        if (requestCode == PILIH_VIDEO) {
            videoUri = uri;
            videoView.setVideoURI(videoUri);
            statusVideo.setText("Video siap diputar");
            videoView.setOnPreparedListener(mp -> {
                mp.setLooping(false);
            });
            Toast.makeText(this, "Video berhasil dipilih",
                    Toast.LENGTH_SHORT).show();
        }

        if (requestCode == PILIH_MUSIK) {
            musikUri = uri;
            statusMusik.setText("Musik siap diputar");
            putarAudio();
        }
    }

    private void putarAudio() {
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
            Toast.makeText(this, "Gagal membuka musik",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void hentikanMusik() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
            } catch (Exception ignored) {
            }

            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    private void masukPiP() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this,
                    "Mengambang membutuhkan Android 8 atau lebih baru",
                    Toast.LENGTH_LONG).show();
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
            Toast.makeText(this,
                    "Mode mengambang gagal dibuka",
                    Toast.LENGTH_LONG).show();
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
                isInPictureInPictureMode, newConfig);

        sedangPiP = isInPictureInPictureMode;

        if (sedangPiP) {
            if (videoView != null) {
                videoView.setMediaController(null);
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (sedangPiP) {
            super.onBackPressed();
        } else {
            super.onBackPressed();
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
