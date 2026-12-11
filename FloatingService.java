
private void buildYouTube(LinearLayout content) {
    content.addView(title("▶ YOUTUBE"));

    youtubeStatus = new TextView(this);
    youtubeStatus.setText("YouTube siap dibuka.");
    youtubeStatus.setTextColor(Color.WHITE);
    youtubeStatus.setTextSize(12);
    youtubeStatus.setPadding(0, dp(5), 0, dp(8));
    content.addView(youtubeStatus);

    youtubeUrlInput = makeEdit(
        "",
        "Cari video atau tempel link YouTube"
    );
    youtubeUrlInput.setSingleLine(true);
    content.addView(youtubeUrlInput);

    LinearLayout buttons = new LinearLayout(this);
    buttons.setOrientation(LinearLayout.HORIZONTAL);

    Button openButton = makeButton("BUKA", 0xFFB83232);
    Button homeButton = makeButton("BERANDA", 0xFF46556B);
    Button closeButton = makeButton("TUTUP", 0xFF087FA8);

    Button[] list = {openButton, homeButton, closeButton};

    for (Button button : list) {
        button.setTextSize(10);
        button.setPadding(dp(2), 0, dp(2), 0);

        LinearLayout.LayoutParams buttonParams =
            new LinearLayout.LayoutParams(0, dp(44), 1);

        buttonParams.setMargins(dp(2), 0, dp(2), 0);
        buttons.addView(button, buttonParams);
    }

    content.addView(buttons);

    Button backButton = makeButton("◀ KEMBALI", 0xFF46556B);

    LinearLayout.LayoutParams backParams =
        new LinearLayout.LayoutParams(-1, dp(42));

    backParams.setMargins(0, dp(5), 0, dp(5));
    content.addView(backButton, backParams);

    youtubeWebView = new WebView(this);

    WebSettings webSettings = youtubeWebView.getSettings();
    webSettings.setJavaScriptEnabled(true);
    webSettings.setDomStorageEnabled(true);
    webSettings.setLoadWithOverviewMode(true);
    webSettings.setUseWideViewPort(true);
    webSettings.setMediaPlaybackRequiresUserGesture(true);

    youtubeWebView.setVerticalScrollBarEnabled(true);
    youtubeWebView.setHorizontalScrollBarEnabled(false);

    // AREA YOUTUBE BISA DIGESER SENDIRI
    youtubeWebView.setNestedScrollingEnabled(true);
    youtubeWebView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

    youtubeWebView.setWebViewClient(new WebViewClient());
    youtubeWebView.setWebChromeClient(new WebChromeClient());

    // MENCEGAH SCROLL PANEL MENGAMBIL GERAKAN DARI YOUTUBE
    youtubeWebView.setOnTouchListener((view, event) -> {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                view.getParent().requestDisallowInterceptTouchEvent(true);
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                view.getParent().requestDisallowInterceptTouchEvent(false);
                break;
        }

        return false;
    });

    LinearLayout.LayoutParams webParams =
        new LinearLayout.LayoutParams(-1, dp(400));

    webParams.setMargins(0, dp(8), 0, dp(8));
    content.addView(youtubeWebView, webParams);

    youtubeWebView.loadUrl("https://m.youtube.com/");

    openButton.setOnClickListener(v -> {
        String input = youtubeUrlInput.getText()
            .toString()
            .trim();

        if (input.isEmpty()) {
            youtubeUrlInput.setError(
                "Masukkan link atau kata pencarian"
            );
            return;
        }

        String url;

        if (input.startsWith("https://") ||
            input.startsWith("http://")) {

            Uri uri = Uri.parse(input);
            String host = uri.getHost();

            if (host == null ||
                !(host.equals("youtube.com") ||
                  host.endsWith(".youtube.com") ||
                  host.equals("youtu.be"))) {

                youtubeStatus.setText(
                    "Gunakan link YouTube yang valid."
                );
                return;
            }

            url = input;

        } else {
            url = "https://m.youtube.com/results?search_query="
                + Uri.encode(input);
        }

        youtubeStatus.setText("Membuka YouTube...");
        youtubeWebView.loadUrl(url);
        hideYouTubeKeyboard();
    });

    homeButton.setOnClickListener(v -> {
        youtubeStatus.setText("Membuka beranda YouTube...");
        youtubeWebView.loadUrl("https://m.youtube.com/");
    });

    backButton.setOnClickListener(v -> {
        if (youtubeWebView != null) {
            if (youtubeWebView.canGoBack()) {
                youtubeWebView.goBack();
            } else {
                youtubeWebView.loadUrl("https://m.youtube.com/");
            }
        }
    });

    closeButton.setOnClickListener(v -> {
        if (youtubeWebView != null) {
            youtubeWebView.stopLoading();
            youtubeWebView.loadUrl("about:blank");
        }

        youtubeStatus.setText("YouTube ditutup.");
    });
}
