package com.fauzan.adblockbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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

    private WebView webView;
    private EditText urlBar;
    private TextView badge;
    private Button backBtn;
    private Button fwdBtn;

    private SharedPreferences prefs;
    private boolean adBlockOn = true;
    private int blockedCount = 0;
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

    // ---------- UI (dibangun di Java, tanpa layout XML) ----------

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setBackgroundColor(Color.parseColor("#EEEEEE"));
        toolbar.setPadding(4, 6, 4, 6);

        backBtn = new Button(this);
        backBtn.setText("\u2039");
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView.canGoBack()) {
                    webView.goBack();
                }
            }
        });

        fwdBtn = new Button(this);
        fwdBtn.setText("\u203A");
        fwdBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (webView.canGoForward()) {
                    webView.goForward();
                }
            }
        });

        Button reloadBtn = new Button(this);
        reloadBtn.setText("\u27F3");
        reloadBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                webView.reload();
            }
        });

        urlBar = new EditText(this);
        urlBar.setHint("Cari atau ketik alamat");
        urlBar.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        urlBar.setSingleLine(true);
        urlBar.setImeOptions(EditorInfo.IME_ACTION_GO);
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
        LinearLayout.LayoutParams urlParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        Button goBtn = new Button(this);
        goBtn.setText("Go");
        goBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadInput();
            }
        });

        badge = new TextView(this);
        badge.setPadding(8, 0, 8, 0);
        updateBadge();

        toolbar.addView(backBtn);
        toolbar.addView(fwdBtn);
        toolbar.addView(reloadBtn);
        toolbar.addView(urlBar, urlParams);
        toolbar.addView(goBtn);
        toolbar.addView(badge);
        root.addView(toolbar);

        webView = new WebView(this);
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(webView, webParams);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setBackgroundColor(Color.parseColor("#EEEEEE"));
        bottom.setPadding(4, 6, 4, 6);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        Button homeBtn = new Button(this);
        homeBtn.setText("Beranda");
        homeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                webView.loadUrl(HOMEPAGE);
            }
        });

        Button historyBtn = new Button(this);
        historyBtn.setText("Riwayat");
        historyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHistory();
            }
        });

        Button bookmarkBtn = new Button(this);
        bookmarkBtn.setText("Bookmark");
        bookmarkBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBookmarks();
            }
        });

        Button settingsBtn = new Button(this);
        settingsBtn.setText("Setelan");
        settingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        });

        bottom.addView(homeBtn, btnParams);
        bottom.addView(historyBtn, btnParams);
        bottom.addView(bookmarkBtn, btnParams);
        bottom.addView(settingsBtn, btnParams);
        root.addView(bottom);

        setContentView(root);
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
                if (!urlBar.hasFocus() && !url.startsWith("file://")) {
                    urlBar.setText(url);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentUrl = url;
                backBtn.setEnabled(webView.canGoBack());
                fwdBtn.setEnabled(webView.canGoForward());
                if (!urlBar.hasFocus()) {
                    if (url.startsWith("file://")) {
                        urlBar.setText("");
                    } else {
                        urlBar.setText(url);
                    }
                }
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
        });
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
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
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

    // ---------- Setelan ----------

    private void showSettings() {
        final String[] items = new String[]{"AdBlock ON", "AdBlock OFF"};
        new AlertDialog.Builder(this)
                .setTitle("Pengaturan")
                .setSingleChoiceItems(items, adBlockOn ? 0 : 1,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                adBlockOn = (which == 0);
                                prefs.edit().putBoolean("adblock_on", adBlockOn).apply();
                                updateBadge();
                                Toast.makeText(MainActivity.this,
                                        adBlockOn ? "AdBlock diaktifkan" : "AdBlock dimatikan",
                                        Toast.LENGTH_SHORT).show();
                                dialog.dismiss();
                                webView.reload();
                            }
                        })
                .setNegativeButton("Tutup", null)
                .show();
    }
}
