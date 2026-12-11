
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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

public class YouTubeActivity extends Activity {

    public static final String EXTRA_URL = "youtube_url";

    private static final int PILIH_VIDEO = 201;
    private static final int PILIH_MUSIK = 202;

    private ExoPlayer player;
    private PlayerView playerView;

    private TextView statusVideo;
    private TextView statusMusik;

    private Uri videoUri;
    private Uri musikUri;

    private boolean sedangPiP = false;
    private boolean modeVideo = true;
    private boolean videoSiap = false;

    private int dp(float nilai) {
        return (int) (nilai * getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buatTampilan();
        buatPlayer();
    }

    private void buatPlayer() {
        player = new ExoPlayer.Builder(this).build();

        playerView.setPlayer(player);
        playerView.setResizeMode(
                AspectRatioFrameLayout.RESIZE_MODE_FIT
        );
        playerView.setUseController(true);

        player.addListener(new Player.Listener() {

            @Override
            public void onPlaybackStateChanged(int state) {

                if (!modeVideo) {
                    return;
                }

                if (state == Player.STATE_READY) {
                    videoSiap = true;
                    statusVideo.setText("Video siap diputar");

                } else if (state == Player.STATE_BUFFERING) {
                    statusVideo.setText("Memuat video...");

                } else if (state == Player.STATE_ENDED) {
                    statusVideo.setText("Video selesai");

                } else if (state == Player.STATE_IDLE) {
                    videoSiap = false;
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {

                if (!modeVideo) {
                    return;
                }

                if (isPlaying) {
                    statusVideo.setText("Video sedang diputar");
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {

                if (modeVideo) {
                    statusVideo.setText(
                            "Video gagal diputar: format tidak didukung"
                    );
                } else {
                    statusMusik.setText(
                            "Musik gagal diputar"
                    );
                }

                Toast.makeText(
                        YouTubeActivity.this,
                        "Media tidak dapat diputar",
                        Toast.LENGTH_LONG
                ).show();
            }
        });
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

        Button pilihVideo = buatTombol(
                "PILIH VIDEO DARI GALERI"
        );
        root.addView(pilihVideo);

        statusVideo = buatStatus(
                "Belum ada video dipilih"
        );
        root.addView(statusVideo);

        playerView = new PlayerView(this);
        playerView.setBackgroundColor(Color.BLACK);
        playerView.setKeepContentOnPlayerReset(true);

        LinearLayout.LayoutParams videoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(210)
                );

        videoParams.setMargins(0, dp(5), 0, dp(5));
        root.addView(playerView, videoParams);

        LinearLayout kontrolVideo = new LinearLayout(this);
        kontrolVideo.setOrientation(LinearLayout.HORIZONTAL);

        Button putarVideo = buatTombol("PUTAR");
        Button jedaVideo = buatTombol("JEDA");
        Button stopVideo = buatTombol("STOP");

        kontrolVideo.addView(
                putarVideo,
                new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        kontrolVideo.addView(
                jedaVideo,
                new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        kontrolVideo.addView(
                stopVideo,
                new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        root.addView(kontrolVideo);

        pilihVideo.setOnClickListener(v -> pilihVideo());

        putarVideo.setOnClickListener(v -> {

            if (videoUri == null) {
                pilihVideo();
                return;
            }

            if (!modeVideo) {
                modeVideo = true;
                playerView.setVisibility(View.VISIBLE);
                player.setMediaItem(MediaItem.fromUri(videoUri));
                player.prepare();
                player.play();
                return;
            }

            if (player.getPlaybackState() == Player.STATE_IDLE) {
                player.setMediaItem(MediaItem.fromUri(videoUri));
                player.prepare();
            }

            player.play();
        });

        jedaVideo.setOnClickListener(v -> {
            if (player != null && modeVideo) {
                player.pause();
                statusVideo.setText("Video dijeda");
            }
        });

        stopVideo.setOnClickListener(v -> {

            if (player != null && modeVideo) {
                player.stop();
                player.clearMediaItems();
                videoSiap = false;
                statusVideo.setText("Video dihentikan");
            }
        });

        TextView garis = new TextView(this);
        garis.setText("━━━━━━━━━━━━━━━━━━━━");
        garis.setTextColor(Color.GRAY);
        garis.setGravity(Gravity.CENTER);
        garis.setPadding(0, dp(7), 0, dp(7));
        root.addView(garis);

        Button pilihMusik = buatTombol(
                "PILIH MUSIK / MP3"
        );
        root.addView(pilihMusik);

        statusMusik = buatStatus(
                "Belum ada musik dipilih"
        );
        root.addView(statusMusik);

        LinearLayout kontrolMusik = new LinearLayout(this);
        kontrolMusik.setOrientation(LinearLayout.HORIZONTAL);

        Button putarMusik = buatTombol("PUTAR");
        Button jedaMusik = buatTombol("JEDA");
        Button stopMusik = buatTombol("STOP");

        kontrolMusik.addView(
                putarMusik,
                new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        kontrolMusik.addView(
                jedaMusik,
                new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        kontrolMusik.addView(
                stopMusik,
                new LinearLayout.LayoutParams(0, dp(45), 1)
        );

        root.addView(kontrolMusik);

        pilihMusik.setOnClickListener(v -> pilihMusik());

        putarMusik.setOnClickListener(v -> {

            if (musikUri == null) {
                pilihMusik();
                return;
            }

            putarAudio();
        });

        jedaMusik.setOnClickListener(v -> {

            if (player != null && !modeVideo) {
                player.pause();
                statusMusik.setText("Musik dijeda");
            }
        });

        stopMusik.setOnClickListener(v -> {

            if (player != null && !modeVideo) {
                player.stop();
                player.clearMediaItems();
                statusMusik.setText("Musik dihentikan");
            }
        });

        Button pip = buatTombol(
                "MENGAMBANG SAAT BUKA TIKTOK"
        );
        pip.setBackgroundColor(Color.rgb(0, 125, 170));
        root.addView(pip);

        pip.setOnClickListener(v -> masukPiP());

        Button tutup = buatTombol(
                "TUTUP MEDIA PLAYER"
        );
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

    private void pilihVideo() {

        try {
            Intent intent = new Intent(Intent.ACTION_PICK);
            intent.setDataAndType(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "video/*"
            );

            startActivityForResult(intent, PILIH_VIDEO);

        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Galeri video tidak ditemukan",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void pilihMusik() {

        try {
            Intent intent = new Intent(Intent.ACTION_PICK);
            intent.setDataAndType(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    "audio/*"
            );

            startActivityForResult(intent, PILIH_MUSIK);

        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Galeri musik tidak ditemukan",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(
                requestCode,
                resultCode,
                data
        );

        if (resultCode != RESULT_OK ||
                data == null ||
                data.getData() == null) {
            return;
        }

        Uri uri = data.getData();

        if (requestCode == PILIH_VIDEO) {

            videoUri = uri;
            modeVideo = true;
            videoSiap = false;

            playerView.setVisibility(View.VISIBLE);

            player.stop();
            player.setMediaItem(
                    MediaItem.fromUri(videoUri)
            );

            player.prepare();
            player.play();

            statusVideo.setText("Memuat video...");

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

        if (musikUri == null || player == null) {
            return;
        }

        modeVideo = false;
        videoSiap = false;

        playerView.setVisibility(View.GONE);

        player.stop();
        player.setMediaItem(
                MediaItem.fromUri(musikUri)
        );

        player.prepare();
        player.play();

        statusMusik.setText("Musik sedang diputar");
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

        if (player == null ||
                !modeVideo ||
                videoUri == null ||
                !player.isPlaying()) {

            Toast.makeText(
                    this,
                    "Putar video terlebih dahulu",
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        try {

            PictureInPictureParams params =
                    new PictureInPictureParams.Builder()
                            .setAspectRatio(
                                    new Rational(16, 9)
                            )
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                player != null &&
                modeVideo &&
                videoUri != null &&
                player.isPlaying()) {

            masukPiP();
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

        if (sedangPiP && playerView != null) {
            playerView.setUseController(false);
        } else if (playerView != null) {
            playerView.setUseController(true);
        }
    }

    @Override
    protected void onDestroy() {

        if (playerView != null) {
            playerView.setPlayer(null);
        }

        if (player != null) {
            player.release();
            player = null;
        }

        super.onDestroy();
    }
}
