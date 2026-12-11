
package com.unyil.asisten;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

public class YouTubeActivity extends Activity {

    public static final String EXTRA_URL = "youtube_url";

    private WebView webView;
    private LinearLayout toolbar;
    private boolean sedangPiP = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String url = getIntent().getStringExtra(EXTRA_URL);

        if (url == null || url.trim().isEmpty()) {
            url = "https://m.youtube.com/";
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(6, 6, 6, 6);
        toolbar.setBackgroundColor(0xFF172238);

        Button pipButton = new Button(this);
        pipButton.setText("MENGAMBANG");
        pipButton.setTextColor(Color.WHITE);
        pipButton.setBackgroundColor(0xFF087FA8);

        Button closeButton = new Button(this);
        closeButton.setText("TUTUP");
        closeButton.setTextColor(Color.WHITE);
        closeButton.setBackgroundColor(0xFFB83232);

        toolbar.addView(
            pipButton,
            new LinearLayout.LayoutParams(0, 48, 1)
        );

        toolbar.addView(
            closeButton,
            new LinearLayout.LayoutParams(0, 48, 1)
        );

        root.addView(
            toolbar,
            new LinearLayout.LayoutParams(-1, -2)
        );

        webView = new WebView(this);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        webView.setBackgroundColor(Color.BLACK);
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());

        root.addView(
            webView,
            new LinearLayout.LayoutParams(-1, 0, 1)
        );

        setContentView(root);

        webView.loadUrl(url);

        pipButton.setOnClickListener(v -> masukPiP());

        closeButton.setOnClickListener(v -> finish());
    }

    private void masukPiP() {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(
                this,
                "PiP membutuhkan Android 8 atau lebih baru.",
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

            boolean berhasil = enterPictureInPictureMode(params);

            if (!berhasil) {
                Toast.makeText(
                    this,
                    "Gagal masuk mode mengambang.",
                    Toast.LENGTH_SHORT
                ).show();
            }

        } catch (Exception e) {
            Toast.makeText(
                this,
                "Mode mengambang tidak tersedia: " + e.getMessage(),
                Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(
        boolean isInPictureInPictureMode,
        Configuration newConfig
    ) {
        super.onPictureInPictureModeChanged(
            isInPictureInPictureMode,
            newConfig
        );

        sedangPiP = isInPictureInPictureMode;

        if (toolbar != null) {
            toolbar.setVisibility(
                sedangPiP ? View.GONE : View.VISIBLE
            );
        }
    }

    @Override
    public void onBackPressed() {
        if (!sedangPiP && webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.removeAllViews();
            webView.destroy();
            webView = null;
        }

        super.onDestroy();
    }
}
