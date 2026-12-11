
package com.unyil.asisten;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.app.PendingIntent;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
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

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.UUID;

public class YouTubeActivity extends Activity {

    public static final String EXTRA_URL = "youtube_url";

    private static final int PILIH_VIDEO = 201;
    private static final int PILIH_MUSIK = 202;

    private static final String ACTION_PAUSE =
            "com.unyil.asisten.PIP_PAUSE";

    private static final String ACTION_PLAY =
            "com.unyil.asisten.PIP_PLAY";

    private ExoPlayer player;
    private PlayerView playerView;

    private TextView statusVideo;
    private TextView statusMusik;
    private TextView jumlahVideo;

    private LinearLayout root;
    private LinearLayout daftarVideo;
    private ScrollView scroll;

    private Uri videoUri;
    private Uri musikUri;

    private File folderVideo;

    private boolean sedangPiP = false;
    private boolean modeVideo = true;
    private boolean receiverTerdaftar = false;
    private boolean videoDisiapkan = false;

    private int dp(float nilai) {
        return (int) (nilai * getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    private final BroadcastReceiver pipReceiver =
            new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {

            if (player == null) return;

            String action = intent.getAction();

            if (ACTION_PAUSE.equals(action)) {
                player.pause();
            } else if (ACTION_PLAY.equals(action)) {
                player.play();
            }

            perbaruiAksiPiP();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        folderVideo = new File(getFilesDir(), "koleksi_video");

        if (!folderVideo.exists()) {
            folderVideo.mkdirs();
        }

        daftarReceiver();
        buatTampilan();
        buatPlayer();
        muatDaftarVideo();
    }

    private void daftarReceiver() {

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_PAUSE);
        filter.addAction(ACTION_PLAY);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                    pipReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
            );
        } else {
            registerReceiver(pipReceiver, filter);
        }

        receiverTerdaftar = true;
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

                if (!modeVideo) return;

                if (state == Player.STATE_READY) {
                    videoDisiapkan = true;

                    statusVideo.setText(
                            player.isPlaying()
                                    ? "Video sedang diputar"
                                    : "Video siap - dijeda"
                    );

                } else if (state == Player.STATE_BUFFERING) {
                    statusVideo.setText("Memuat video...");

                } else if (state == Player.STATE_ENDED) {
                    statusVideo.setText("Video selesai");

                } else if (state == Player.STATE_IDLE) {
                    videoDisiapkan = false;
                }

                perbaruiAksiPiP();
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {

                if (!modeVideo) return;

                statusVideo.setText(
                        isPlaying
                                ? "Video sedang diputar"
                                : "Video dijeda"
                );

                perbaruiAksiPiP();
            }

            @Override
            public void onPlayerError(PlaybackException error) {

                if (modeVideo) {
                    statusVideo.setText(
                            "Video gagal diputar: format tidak didukung"
                    );
                } else {
                    statusMusik.setText("Musik gagal diputar");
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

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(12, 18, 30));

        root = new LinearLayout(this);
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
                "TAMBAH BANYAK VIDEO DARI GALERI"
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

            if (!modeVideo || !videoDisiapkan) {
                siapkanVideo(true);
            } else {
                player.play();
            }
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
                videoDisiapkan = false;
                statusVideo.setText("Video dihentikan");
            }
        });

        TextView pemisah = new TextView(this);
        pemisah.setText("━━━━━━━━━━━━━━━━━━━━");
        pemisah.setTextColor(Color.GRAY);
        pemisah.setGravity(Gravity.CENTER);
        pemisah.setPadding(0, dp(7), 0, dp(7));
        root.addView(pemisah);

        TextView judulKoleksi = new TextView(this);
        judulKoleksi.setText("KOLEKSI VIDEO TERSIMPAN");
        judulKoleksi.setTextColor(Color.WHITE);
        judulKoleksi.setTextSize(15);
        judulKoleksi.setPadding(4, dp(8), 4, dp(5));
        root.addView(judulKoleksi);

        jumlahVideo = buatStatus("0 video tersimpan");
        root.addView(jumlahVideo);

        daftarVideo = new LinearLayout(this);
        daftarVideo.setOrientation(LinearLayout.VERTICAL);
        root.addView(daftarVideo);

        TextView garisMusik = new TextView(this);
        garisMusik.setText("━━━━━━━━━━━━━━━━━━━━");
        garisMusik.setTextColor(Color.GRAY);
        garisMusik.setGravity(Gravity.CENTER);
        garisMusik.setPadding(0, dp(7), 0, dp(7));
        root.addView(garisMusik);

        Button pilihMusik = buatTombol("PILIH MUSIK / MP3");
        root.addView(pilihMusik);

        statusMusik = buatStatus("Belum ada musik dipilih");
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

        Button pip = buatTombol("MENGAMBANG SAAT BUKA TIKTOK");
        pip.setBackgroundColor(Color.rgb(0, 125, 170));
        root.addView(pip);

        pip.setOnClickListener(v -> masukPiP());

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

    private void pilihVideo() {

        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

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
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/*");

            startActivityForResult(intent, PILIH_MUSIK);

        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Galeri musik tidak ditemukan",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private String ambilNama(Uri uri) {

        String nama = "video";

        Cursor cursor = null;

        try {
            cursor = getContentResolver().query(
                    uri,
                    new String[]{OpenableColumns.DISPLAY_NAME},
                    null,
                    null,
                    null
            );

            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME
                );

                if (index >= 0) {
                    nama = cursor.getString(index);
                }
            }

        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }

        if (nama == null || nama.trim().isEmpty()) {
            nama = "video";
        }

        return nama;
    }

    private String namaAman(String nama) {

        nama = nama.replaceAll("[^a-zA-Z0-9._-]", "_");

        if (nama.length() > 90) {
            nama = nama.substring(nama.length() - 90);
        }

        return nama;
    }

    private void salinVideo(Uri uri) {

        String namaAsli = ambilNama(uri);
        String namaAman = namaAman(namaAsli);

        int titik = namaAman.lastIndexOf(".");
        String ekstensi = titik >= 0
                ? namaAman.substring(titik)
                : ".mp4";

        String namaFile =
                "unyil_" + UUID.randomUUID().toString()
                        + ekstensi;

        File tujuan = new File(folderVideo, namaFile);

        try (
                InputStream input =
                        getContentResolver().openInputStream(uri);

                FileOutputStream output =
                        new FileOutputStream(tujuan)
        ) {

            if (input == null) {
                throw new Exception("File tidak dapat dibaca");
            }

            byte[] buffer = new byte[8192];
            int panjang;

            while ((panjang = input.read(buffer)) != -1) {
                output.write(buffer, 0, panjang);
            }

            output.flush();

            runOnUiThread(() -> {
                Toast.makeText(
                        YouTubeActivity.this,
                        "Video berhasil disimpan: " + namaAsli,
                        Toast.LENGTH_SHORT
                ).show();

                muatDaftarVideo();
            });

        } catch (Exception e) {

            if (tujuan.exists()) {
                tujuan.delete();
            }

            runOnUiThread(() ->
                    Toast.makeText(
                            YouTubeActivity.this,
                            "Gagal menyimpan video: " + namaAsli,
                            Toast.LENGTH_LONG
                    ).show()
            );
        }
    }

    private void mulaiSalin(ArrayList<Uri> daftar) {

        if (daftar.isEmpty()) return;

        statusVideo.setText(
                "Menyimpan " + daftar.size() + " video..."
        );

        new Thread(() -> {

            for (Uri uri : daftar) {
                salinVideo(uri);
            }

            runOnUiThread(() -> {
                statusVideo.setText(
                        "Selesai menyimpan video"
                );
                muatDaftarVideo();
            });

        }).start();
    }

    private void muatDaftarVideo() {

        if (daftarVideo == null || folderVideo == null) return;

        daftarVideo.removeAllViews();

        File[] files = folderVideo.listFiles();

        if (files == null) files = new File[0];

        ArrayList<File> daftar = new ArrayList<>();

        for (File file : files) {
            if (file.isFile()) {
                daftar.add(file);
            }
        }

        Collections.sort(
                daftar,
                (a, b) -> Long.compare(
                        b.lastModified(),
                        a.lastModified()
                )
        );

        jumlahVideo.setText(
                daftar.size() + " video tersimpan di UNYIL ASISTEN"
        );

        if (daftar.isEmpty()) {
            TextView kosong = buatStatus(
                    "Belum ada video. Tekan TAMBAH BANYAK VIDEO DARI GALERI."
            );
            daftarVideo.addView(kosong);
            return;
        }

        for (File file : daftar) {

            LinearLayout baris = new LinearLayout(this);
            baris.setOrientation(LinearLayout.HORIZONTAL);
            baris.setGravity(Gravity.CENTER_VERTICAL);
            baris.setPadding(2, dp(3), 2, dp(3));

            TextView nama = new TextView(this);
            nama.setText(file.getName());
            nama.setTextColor(Color.WHITE);
            nama.setTextSize(11);
            nama.setMaxLines(2);
            nama.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout.LayoutParams namaParams =
                    new LinearLayout.LayoutParams(0, dp(48), 1);

            baris.addView(nama, namaParams);

            Button pilih = new Button(this);
            pilih.setText("PILIH");
            pilih.setTextSize(10);
            pilih.setTextColor(Color.WHITE);
            pilih.setBackgroundColor(Color.rgb(0, 120, 80));

            baris.addView(
                    pilih,
                    new LinearLayout.LayoutParams(dp(72), dp(43))
            );

            Button hapus = new Button(this);
            hapus.setText("HAPUS");
            hapus.setTextSize(10);
            hapus.setTextColor(Color.WHITE);
            hapus.setBackgroundColor(Color.rgb(160, 40, 40));

            baris.addView(
                    hapus,
                    new LinearLayout.LayoutParams(dp(72), dp(43))
            );

            pilih.setOnClickListener(v -> {

                videoUri = Uri.fromFile(file);

                siapkanVideo(false);

                statusVideo.setText(
                        "Video dipilih: " + file.getName()
                );

                Toast.makeText(
                        this,
                        "Video siap dalam keadaan jeda",
                        Toast.LENGTH_SHORT
                ).show();
            });

            hapus.setOnClickListener(v -> {

                if (videoUri != null &&
                        videoUri.toString().equals(
                                Uri.fromFile(file).toString()
                        )) {

                    if (player != null) {
                        player.stop();
                        player.clearMediaItems();
                    }

                    videoUri = null;
                    videoDisiapkan = false;
                    statusVideo.setText("Video dihapus dari pilihan");
                }

                boolean berhasil = file.delete();

                if (berhasil) {
                    Toast.makeText(
                            this,
                            "Video dihapus dari koleksi",
                            Toast.LENGTH_SHORT
                    ).show();
                } else {
                    Toast.makeText(
                            this,
                            "Video gagal dihapus",
                            Toast.LENGTH_SHORT
                    ).show();
                }

                muatDaftarVideo();
            });

            daftarVideo.addView(baris);
        }
    }

    private void siapkanVideo(boolean putar) {

        if (videoUri == null || player == null) return;

        modeVideo = true;
        videoDisiapkan = false;

        playerView.setVisibility(View.VISIBLE);

        player.stop();
        player.setMediaItem(MediaItem.fromUri(videoUri));
        player.prepare();

        if (putar) {
            player.play();
        } else {
            player.pause();
        }

        statusVideo.setText(
                putar ? "Memuat video..." : "Menyiapkan video..."
        );
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null) {
            return;
        }

        if (requestCode == PILIH_VIDEO) {

            ArrayList<Uri> pilihan = new ArrayList<>();

            if (data.getClipData() != null) {

                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    pilihan.add(
                            data.getClipData().getItemAt(i).getUri()
                    );
                }

            } else if (data.getData() != null) {
                pilihan.add(data.getData());
            }

            mulaiSalin(pilihan);
        }

        if (requestCode == PILIH_MUSIK &&
                data.getData() != null) {

            musikUri = data.getData();
            statusMusik.setText("Musik dipilih");

            putarAudio();
        }
    }

    private void putarAudio() {

        if (musikUri == null || player == null) return;

        modeVideo = false;
        videoDisiapkan = false;

        playerView.setVisibility(View.GONE);

        player.stop();
        player.setMediaItem(MediaItem.fromUri(musikUri));
        player.prepare();
        player.play();

        statusMusik.setText("Musik sedang diputar");
    }

    private PendingIntent buatPendingIntent(String action, int kode) {

        Intent intent = new Intent(action);
        intent.setPackage(getPackageName());

        return PendingIntent.getBroadcast(
                this,
                kode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                        PendingIntent.FLAG_IMMUTABLE
        );
    }

    private RemoteAction buatAksiSaatIni() {

        boolean sedangPutar = player != null && player.isPlaying();

        if (sedangPutar) {
            return new RemoteAction(
                    Icon.createWithResource(
                            this,
                            android.R.drawable.ic_media_pause
                    ),
                    "Jeda",
                    "Jeda video",
                    buatPendingIntent(ACTION_PAUSE, 301)
            );
        }

        return new RemoteAction(
                Icon.createWithResource(
                        this,
                        android.R.drawable.ic_media_play
                ),
                "Lanjutkan",
                "Lanjutkan video",
                buatPendingIntent(ACTION_PLAY, 302)
        );
    }

    private void perbaruiAksiPiP() {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                player == null) return;

        try {
            PictureInPictureParams params =
                    new PictureInPictureParams.Builder()
                            .setAspectRatio(new Rational(16, 9))
                            .setActions(Collections.singletonList(
                                    buatAksiSaatIni()
                            ))
                            .build();

            setPictureInPictureParams(params);

        } catch (Exception ignored) {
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

        if (player == null ||
                !modeVideo ||
                videoUri == null) {

            Toast.makeText(
                    this,
                    "Pilih video dari koleksi terlebih dahulu",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        if (!videoDisiapkan &&
                player.getPlaybackState() != Player.STATE_READY) {

            Toast.makeText(
                    this,
                    "Tunggu video selesai disiapkan",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        try {

            PictureInPictureParams params =
                    new PictureInPictureParams.Builder()
                            .setAspectRatio(new Rational(16, 9))
                            .setActions(Collections.singletonList(
                                    buatAksiSaatIni()
                            ))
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
                player.getPlaybackState() == Player.STATE_READY) {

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

        if (sedangPiP) {

            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);

                if (child != playerView) {
                    child.setVisibility(View.GONE);
                }
            }

            root.setPadding(0, 0, 0, 0);
            scroll.setBackgroundColor(Color.BLACK);

            LinearLayout.LayoutParams params =
                    (LinearLayout.LayoutParams)
                            playerView.getLayoutParams();

            params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            params.height = LinearLayout.LayoutParams.MATCH_PARENT;
            params.setMargins(0, 0, 0, 0);

            playerView.setLayoutParams(params);
            playerView.setUseController(false);

        } else {

            for (int i = 0; i < root.getChildCount(); i++) {
                root.getChildAt(i).setVisibility(View.VISIBLE);
            }

            root.setPadding(dp(10), dp(8), dp(10), dp(8));
            scroll.setBackgroundColor(Color.rgb(12, 18, 30));

            LinearLayout.LayoutParams params =
                    (LinearLayout.LayoutParams)
                            playerView.getLayoutParams();

            params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            params.height = dp(210);
            params.setMargins(0, dp(5), 0, dp(5));

            playerView.setLayoutParams(params);
            playerView.setUseController(true);
        }

        perbaruiAksiPiP();
    }

    @Override
    protected void onDestroy() {

        if (receiverTerdaftar) {
            try {
                unregisterReceiver(pipReceiver);
            } catch (Exception ignored) {
            }
        }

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
