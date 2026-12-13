package com.fauzan.adblockbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AdBlock Browser - browser Android berbasis WebView dengan pemblokir iklan.
 *
 * UI ala Safari: bar alamat berbentuk pil di bawah, tombol navigasi ikon.
 * Video fullscreen (landscape/portrait) ditangani onShowCustomView.
 *
 * Keamanan:
 * - TIDAK ada JavascriptInterface yang diekspos ke website.
 * - Input pengguna tanpa skema otomatis jadi https:// (HTTPS diutamakan).
 * - onReceivedSslError TIDAK di-override: sertifikat tidak valid = halaman
 *   dibatalkan oleh WebView (perilaku bawaan, aman).
 * - Penghitung badge hanya naik untuk request jaringan yang benar-benar
 *   dicegat di shouldInterceptRequest(), BUKAN untuk elemen yang
 *   disembunyikan cosmetic filtering.
 */
public class MainActivity extends Activity {

    private static final String HOMEPAGE = "file:///android_asset/www/index.html";
    private static final String PREFS = "adblock_browser";
    private static final int MAX_HISTORY = 100;
    private static final int MAX_BOOKMARKS = 100;

    // Warna ala Safari (iOS)
    private static final int COLOR_BAR = Color.parseColor("#F9F9FB");
    private static final int COLOR_DIVIDER = Color.parseColor("#D1D1D6");
    private static final int COLOR_PILL = Color.parseColor("#E9E9EB");
    private static final int COLOR_TEXT = Color.parseColor("#000000");
    private static final int COLOR_SECONDARY = Color.parseColor("#8E8E93");
    private static final int COLOR_ACCENT = Color.parseColor("#007AFF");
    private static final int COLOR_DISABLED = Color.parseColor("#C7C7CC");

    private FrameLayout rootLayout;
    private LinearLayout contentLayout;
    private WebView webView;
    private EditText urlBar;
    private TextView badge;
    private Button backBtn;
    private Button fwdBtn;
    private Button reloadBtn;
    private ProgressBar progressBar;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    private SharedPreferences prefs;
    private boolean adBlockOn = true;
    private int blockedCount = 0;
    private boolean pageLoading = false;
    private Set<String> blockDomains = new HashSet<String>();
    private String appJs = "";
    private String currentTitle = "";
    private String currentUrl = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        adBlockOn = prefs.getBoolean("adblock_on", true);
        loadBlocklist();
        appJs = readAsset("www/js/app.js");
        buildUi();
        setupWebView();
        webView.loadUrl(HOMEPAGE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ---------- UI ala Safari (dibangun di Java, tanpa layout XML) ----------

    private void buildUi() {
        Window window = getWindow();
        window.setStatusBarColor(Color.WHITE);
        window.setNavigationBarColor(COLOR_BAR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.WHITE);

        contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);

        webView = new WebView(this);
        contentLayout.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Garis progres tipis ala Safari, tepat di atas bar bawah
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(ColorStateList.valueOf(COLOR_ACCENT));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        progressBar.setVisibility(View.GONE);
        contentLayout.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));

        contentLayout.addView(buildBottomBar());
        rootLayout.addView(contentLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(rootLayout);
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(COLOR_BAR);

        View divider = new View(this);
        divider.setBackgroundColor(COLOR_DIVIDER);
        bar.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2)));

        // --- Baris pil alamat ---
        LinearLayout pillRow = new LinearLayout(this);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        pillRow.setPadding(dp(12), dp(8), dp(12), dp(2));

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(COLOR_PILL);
        pillBg.setCornerRadius(dp(18));
        pill.setBackground(pillBg);
        pill.setPadding(dp(10), 0, dp(4), 0);

        badge = new TextView(this);
        badge.setTextSize(12);
        badge.setTextColor(COLOR_SECONDARY);
        updateBadge();
        pill.addView(badge);

        urlBar = new EditText(this);
        urlBar.setHint("Cari atau ketik alamat");
        urlBar.setHintTextColor(COLOR_SECONDARY);
        urlBar.setTextColor(COLOR_TEXT);
        urlBar.setTextSize(16);
        urlBar.setBackgroundColor(Color.TRANSPARENT);
        urlBar.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        urlBar.setSingleLine(true);
        urlBar.setGravity(Gravity.CENTER);
        urlBar.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlBar.setPadding(dp(6), dp(8), dp(6), dp(8));
        urlBar.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    loadInput();
                    return true;
                }
                return false;
            }
        });
        urlBar.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    // Ala Safari: ketuk pil -> tampil URL lengkap, teks terpilih
                    urlBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                    if (currentUrl.startsWith("http://") || currentUrl.startsWith("https://")) {
                        urlBar.setText(currentUrl);
                    }
                    urlBar.selectAll();
                } else {
                    urlBar.setGravity(Gravity.CENTER);
                    urlBar.setText(displayUrl());
                }
            }
        });
        pill.addView(urlBar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        reloadBtn = iconButton("\u27F3", 18); // ⟳
        reloadBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (pageLoading) {
                    webView.stopLoading();
                } else {
                    webView.reload();
                }
            }
        });
        pill.addView(reloadBtn);

        pillRow.addView(pill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(pillRow);

        // --- Baris tombol ikon: ‹ › ☆ ◷ ☰ ---
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setPadding(dp(4), dp(2), dp(4), dp(6));
        LinearLayout.LayoutParams navParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        backBtn = iconButton("\u2039", 28); // ‹
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView.canGoBack()) {
                    webView.goBack();
                }
            }
        });

        fwdBtn = iconButton("\u203A", 28); // ›
        fwdBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView.canGoForward()) {
                    webView.goForward();
                }
            }
        });

        Button bookmarkBtn = iconButton("\u2606", 22); // ☆
        bookmarkBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBookmarks();
            }
        });

        Button historyBtn = iconButton("\u25F7", 22); // ◷
        historyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHistory();
            }
        });

        Button menuBtn = iconButton("\u2630", 20); // ☰
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        });

        navRow.addView(backBtn, navParams);
        navRow.addView(fwdBtn, navParams);
        navRow.addView(bookmarkBtn, navParams);
        navRow.addView(historyBtn, navParams);
        navRow.addView(menuBtn, navParams);
        bar.addView(navRow);

        updateNavButtons();
        return bar;
    }

    private Button iconButton(String glyph, int textSizeSp) {
        Button b = new Button(this);
        b.setText(glyph);
        b.setTextSize(textSizeSp);
        b.setTextColor(COLOR_ACCENT);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setPadding(dp(6), dp(2), dp(6), dp(2));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        return b;
    }

    private void updateNavButtons() {
        if (backBtn == null || webView == null) {
            return;
        }
        boolean canBack = webView.canGoBack();
        boolean canFwd = webView.canGoForward();
        backBtn.setEnabled(canBack);
        fwdBtn.setEnabled(canFwd);
        backBtn.setTextColor(canBack ? COLOR_ACCENT : COLOR_DISABLED);
        fwdBtn.setTextColor(canFwd ? COLOR_ACCENT : COLOR_DISABLED);
    }

    /** Tampilan pil saat tidak diedit: cukup nama domain, ala Safari. */
    private String displayUrl() {
        if (currentUrl == null
                || !(currentUrl.startsWith("http://") || currentUrl.startsWith("https://"))) {
            return "";
        }
        String host = Uri.parse(currentUrl).getHost();
        if (host == null) {
            return currentUrl;
        }
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        return host;
    }

    private void refreshUrlBar() {
        if (urlBar != null && !urlBar.hasFocus()) {
            urlBar.setText(displayUrl());
        }
    }

    // ---------- WebView ----------

    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        // Suara: izinkan media diputar dengan suara tanpa harus ada gestur
        // tambahan (bawaan WebView memblokir autoplay bersuara -> video bisu).
        s.setMediaPlaybackRequiresUserGesture(false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (adBlockOn && isAdUrl(request.getUrl().toString())) {
                    blockedCount++;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateBadge();
                        }
                    });
                    return new WebResourceResponse("text/plain", "UTF-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                currentUrl = url;
                pageLoading = true;
                reloadBtn.setText("\u2715"); // ✕ berhenti memuat
                refreshUrlBar();
                updateNavButtons();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentUrl = url;
                pageLoading = false;
                reloadBtn.setText("\u27F3"); // ⟳ muat ulang
                progressBar.setVisibility(View.GONE);
                updateNavButtons();
                refreshUrlBar();
                addHistory(currentTitle, url);
                if (adBlockOn && (url.startsWith("http://") || url.startsWith("https://"))
                        && appJs != null && !appJs.isEmpty()) {
                    webView.evaluateJavascript(
                            "(function(){try{\n" + appJs
                                    + "\nif (typeof adblockCosmetic === 'function') { adblockCosmetic(); }"
                                    + "\n}catch(e){}})();",
                            null);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                currentTitle = title;
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                }
            }

            // Fullscreen video HTML5 (landscape maupun portrait mengikuti
            // orientasi HP; tidak lagi dikunci portrait di manifest).
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                contentLayout.setVisibility(View.GONE);
                rootLayout.setBackgroundColor(Color.BLACK);
                rootLayout.addView(customView, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                applyImmersiveMode(true);
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) {
                    return;
                }
                rootLayout.removeView(customView);
                customView = null;
                customViewCallback = null;
                contentLayout.setVisibility(View.VISIBLE);
                rootLayout.setBackgroundColor(Color.WHITE);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                applyImmersiveMode(false);
            }
        });
    }

    private void applyImmersiveMode(boolean immersive) {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller == null) {
                return;
            }
            if (immersive) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            } else {
                controller.show(WindowInsets.Type.systemBars());
            }
        } else {
            View decor = window.getDecorView();
            if (immersive) {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            } else {
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        }
    }

    // Skema non-http(s) (tel:, mailto:, intent:) dibuka aplikasi lain.
    private boolean handleUrl(String url) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return false;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa membuka tautan ini", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    // ---------- Navigasi / input alamat ----------

    private void loadInput() {
        String input = urlBar.getText().toString().trim();
        if (input.isEmpty()) {
            return;
        }
        String url;
        if (input.contains(" ") || !input.contains(".")) {
            try {
                url = "https://www.google.com/search?q=" + URLEncoder.encode(input, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                url = "https://www.google.com/search?q=" + input;
            }
        } else {
            if (!input.startsWith("http://") && !input.startsWith("https://")) {
                input = "https://" + input;
            }
            url = input;
        }
        webView.loadUrl(url);
        urlBar.clearFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
        }
    }

    @Override
    public void onBackPressed() {
        if (customView != null && customViewCallback != null) {
            // Keluar dari fullscreen video dulu (memicu onHideCustomView)
            customViewCallback.onCustomViewHidden();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    // ---------- Menu ----------

    private void showMenu() {
        final String[] items = new String[]{
                "\u2302  Beranda",
                "\u2606  Tambah bookmark halaman ini",
                "\uD83D\uDEE1  AdBlock: " + (adBlockOn ? "ON (ketuk untuk matikan)"
                        : "OFF (ketuk untuk nyalakan)")
        };
        new AlertDialog.Builder(this)
                .setTitle("Menu")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            webView.loadUrl(HOMEPAGE);
                        } else if (which == 1) {
                            addBookmark();
                        } else if (which == 2) {
                            adBlockOn = !adBlockOn;
                            prefs.edit().putBoolean("adblock_on", adBlockOn).apply();
                            updateBadge();
                            Toast.makeText(MainActivity.this,
                                    adBlockOn ? "AdBlock diaktifkan" : "AdBlock dimatikan",
                                    Toast.LENGTH_SHORT).show();
                            webView.reload();
                        }
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // ---------- AdBlock ----------

    private void loadBlocklist() {
        blockDomains = new HashSet<String>();
        try {
            String content = readAsset("www/js/blocklist.js");
            Matcher m = Pattern.compile("\"([a-z0-9\\-\\.]+)\"").matcher(content);
            while (m.find()) {
                blockDomains.add(m.group(1));
            }
        } catch (Exception e) {
            // Abaikan, fallback di bawah.
        }
        if (blockDomains.isEmpty()) {
            blockDomains.add("doubleclick.net");
            blockDomains.add("googlesyndication.com");
            blockDomains.add("googleadservices.com");
            blockDomains.add("adnxs.com");
            blockDomains.add("criteo.com");
        }
    }

    private boolean isAdUrl(String url) {
        try {
            String host = Uri.parse(url).getHost();
            if (host == null) {
                return false;
            }
            host = host.toLowerCase(Locale.US);
            for (String d : blockDomains) {
                if (host.equals(d) || host.endsWith("." + d)) {
                    return true;
                }
            }
        } catch (Exception e) {
            // Abaikan URL yang tidak bisa diurai.
        }
        return false;
    }

    private void updateBadge() {
        if (badge == null) {
            return;
        }
        if (adBlockOn) {
            badge.setText("\uD83D\uDEE1 " + blockedCount);
        } else {
            badge.setText("\uD83D\uDEE1 OFF");
        }
    }

    private String readAsset(String path) {
        try {
            InputStream is = getAssets().open(path);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            is.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    // ---------- Riwayat & Bookmark (SharedPreferences) ----------

    private List<String[]> loadList(String key) {
        List<String[]> list = new ArrayList<String[]>();
        String raw = prefs.getString(key, "");
        if (raw.isEmpty()) {
            return list;
        }
        String[] lines = raw.split("\n");
        for (String line : lines) {
            String[] parts = line.split("\t", 2);
            if (parts.length == 2) {
                list.add(parts);
            }
        }
        return list;
    }

    private void saveList(String key, List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        for (String[] item : list) {
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(item[0]).append("\t").append(item[1]);
        }
        prefs.edit().putString(key, sb.toString()).apply();
    }

    private void addHistory(String title, String url) {
        if (url == null) {
            return;
        }
        if (url.startsWith("file://") || url.startsWith("about:")
                || url.startsWith("data:")) {
            return;
        }
        List<String[]> list = loadList("history");
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i)[1].equals(url)) {
                list.remove(i);
                break;
            }
        }
        if (title == null || title.isEmpty()) {
            title = url;
        }
        title = title.replace("\n", " ").replace("\t", " ");
        list.add(0, new String[]{title, url});
        while (list.size() > MAX_HISTORY) {
            list.remove(list.size() - 1);
        }
        saveList("history", list);
    }

    private void showHistory() {
        final List<String[]> list = loadList("history");
        if (list.isEmpty()) {
            Toast.makeText(this, "Riwayat masih kosong", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] titles = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            titles[i] = list.get(i)[0];
        }
        new AlertDialog.Builder(this)
                .setTitle("Riwayat")
                .setItems(titles, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        webView.loadUrl(list.get(which)[1]);
                    }
                })
                .setNeutralButton("Hapus Riwayat", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        saveList("history", new ArrayList<String[]>());
                        Toast.makeText(MainActivity.this, "Riwayat dihapus", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void showBookmarks() {
        final List<String[]> list = loadList("bookmarks");
        String[] titles = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            titles[i] = list.get(i)[0];
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Bookmark");
        if (!list.isEmpty()) {
            builder.setItems(titles, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    webView.loadUrl(list.get(which)[1]);
                }
            });
        } else {
            builder.setMessage("Belum ada bookmark.");
        }
        builder.setPositiveButton("Tambah halaman ini", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                addBookmark();
            }
        });
        builder.setNeutralButton("Hapus semua", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                saveList("bookmarks", new ArrayList<String[]>());
                Toast.makeText(MainActivity.this, "Bookmark dihapus", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Tutup", null);
        builder.show();
    }

    private void addBookmark() {
        if (currentUrl == null || currentUrl.isEmpty()
                || currentUrl.startsWith("file://") || currentUrl.startsWith("about:")) {
            Toast.makeText(this, "Halaman ini tidak bisa di-bookmark", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String[]> list = loadList("bookmarks");
        for (String[] item : list) {
            if (item[1].equals(currentUrl)) {
                Toast.makeText(this, "Sudah ada di bookmark", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        String title = (currentTitle == null || currentTitle.isEmpty()) ? currentUrl : currentTitle;
        list.add(0, new String[]{title, currentUrl});
        while (list.size() > MAX_BOOKMARKS) {
            list.remove(list.size() - 1);
        }
        saveList("bookmarks", list);
        Toast.makeText(this, "Bookmark ditambahkan", Toast.LENGTH_SHORT).show();
    }
}
