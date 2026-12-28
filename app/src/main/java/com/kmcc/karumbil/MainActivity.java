package com.kmcc.karumbil;

import android.Manifest;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import androidx.biometric.BiometricPrompt;
import androidx.biometric.BiometricManager;
import android.provider.Settings;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.pm.PackageManager;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    private static final String SITE_URL = "https://karumbilkmcc.blogspot.com/";
    private static final String UPDATE_JSON_URL = BuildConfig.UPDATE_URL;
    private File cameraFile;
    private Uri cameraUri;
    private Intent pendingPicker;
    private volatile boolean manualUpdate = false;
    private static final int BIO_AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    private final ActivityResultLauncher<String> notifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    private final ActivityResultLauncher<String[]> multiPermissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> { });

    private void requestAppPermissions() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_MEDIA_IMAGES);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if (!needed.isEmpty()) {
            multiPermissions.launch(needed.toArray(new String[0]));
        }
    }

    private void askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void js(String code) {
        if (webView != null) webView.evaluateJavascript(code, null);
    }

    private void showBioPrompt() {
        Executor ex = ContextCompat.getMainExecutor(this);
        BiometricPrompt bp = new BiometricPrompt(this, ex, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                js("window.__bioDone&&window.__bioDone(true)");
            }

            @Override
            public void onAuthenticationError(int errorCode, CharSequence errString) {
                js("window.__bioDone&&window.__bioDone(false)");
            }
        });
        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("KMCC Karumbil")
                .setSubtitle("ഫിംഗർപ്രിന്റ് / ഫേസ് / സ്ക്രീൻ ലോക്ക് ഉപയോഗിച്ച് സ്ഥിരീകരിക്കുക")
                .setAllowedAuthenticators(BIO_AUTH)
                .build();
        bp.authenticate(info);
    }

    private class AppBridge {
        @JavascriptInterface
        public String version() {
            return BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")";
        }

        @JavascriptInterface
        public boolean bioAvailable() {
            try {
                return BiometricManager.from(MainActivity.this).canAuthenticate(BIO_AUTH) == BiometricManager.BIOMETRIC_SUCCESS;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void bioAuth() {
            runOnUiThread(() -> showBioPrompt());
        }

        @JavascriptInterface
        public void checkUpdate() {
            manualUpdate = true;
            runOnUiThread(() -> checkForAppUpdate());
        }

        @JavascriptInterface
        public String notifGet() {
            SharedPreferences sp = getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
            return "{\"notice\":" + sp.getBoolean("n_notice", true) + ",\"approve\":" + sp.getBoolean("n_appr", true) + "}";
        }

        @JavascriptInterface
        public void notifSet(boolean notice, boolean approve) {
            getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE).edit()
                    .putBoolean("n_notice", notice).putBoolean("n_appr", approve).apply();
            if (notice || approve) runOnUiThread(() -> askNotifPermission());
        }

        @JavascriptInterface
        public void setNotifKey(String key) {
            getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE).edit().putString("notif_key", key == null ? "" : key).apply();
        }

        @JavascriptInterface
        public void setUser(String phone, String apiUrl) {
            SharedPreferences sp = getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
            String ph = phone == null ? "" : phone.trim();
            if (!ph.equals(sp.getString("phone", ""))) {
                sp.edit().remove("notif_key").remove("last_msg").apply();
                sp.edit().remove("last_status").remove("last_notice").remove("last_pending").apply();
            }
            sp.edit().putString("phone", ph).putString("api", apiUrl == null ? "" : apiUrl.trim()).apply();
            if (ph.isEmpty()) PushHelper.clearTopics(MainActivity.this);
            PushHelper.sync(MainActivity.this, ph, sp.getString("role", ""));
            if (!ph.isEmpty()) runOnUiThread(() -> askNotifPermission());
        }

        @JavascriptInterface
        public void setTopics(String json) {
            try {
                org.json.JSONArray a = new org.json.JSONArray(json == null ? "[]" : json);
                java.util.ArrayList<String> l = new java.util.ArrayList<>();
                for (int i = 0; i < a.length(); i++) l.add(a.optString(i, ""));
                PushHelper.syncTopics(MainActivity.this, l);
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public void setRole(String role) {
            SharedPreferences sp = getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
            String r = role == null ? "" : role.trim();
            sp.edit().putString("role", r).apply();
            PushHelper.sync(MainActivity.this, sp.getString("phone", ""), r);
        }

        @JavascriptInterface
        public void notifSettings() {
            runOnUiThread(() -> {
                try {
                    Intent i;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
                        i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                        i.putExtra(Settings.EXTRA_CHANNEL_ID, NotifHelper.CH_NOTICE);
                    } else {
                        i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
                    }
                    startActivity(i);
                } catch (Exception ignored) {
                }
            });
        }
    }

    private WebView webView;
    private SwipeRefreshLayout swipeRefresh;
    private LinearLayout noInternetView;
    private Button btnRetry;
    private ValueCallback<Uri[]> filePathCallback;
    private long activeUpdateDownloadId = -1L;
    private int queuedVersionCode = -1;
    private int dismissedVersionCode = -1;
    private boolean receiverRegistered = false;
    private final Handler updateHandler = new Handler(Looper.getMainLooper());
    private final Runnable periodicUpdateRunnable = new Runnable() {
        @Override
        public void run() {
            checkForAppUpdate();
            updateHandler.postDelayed(this, 6L * 60L * 60L * 1000L);
        }
    };

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (filePathCallback == null) return;
                Uri[] results = null;
                if (result.getResultCode() == RESULT_OK) {
                    Uri picked = result.getData() == null ? null : result.getData().getData();
                    if (picked != null) results = new Uri[]{picked};
                    else if (cameraFile != null && cameraFile.length() > 0) results = new Uri[]{cameraUri};
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            });

    private final ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> openChooser(granted));

    private final ActivityResultLauncher<String> storagePermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Toast.makeText(this, "ഫയൽ സേവ് ചെയ്യാൻ Storage permission വേണം", Toast.LENGTH_LONG).show();
            });

    private void openChooser(boolean withCamera) {
        if (filePathCallback == null || pendingPicker == null) return;
        Intent chooser = Intent.createChooser(pendingPicker, "ഫോട്ടോ തിരഞ്ഞെടുക്കുക");
        cameraFile = null;
        if (withCamera) {
            cameraFile = new File(getCacheDir(), "camera_photo.jpg");
            cameraFile.delete();
            cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", cameraFile);
            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
            // front camera first (hint only; some camera apps ignore it)
            camera.putExtra("android.intent.extras.CAMERA_FACING", 1);
            camera.putExtra("android.intent.extras.LENS_FACING_FRONT", 1);
            camera.putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
            camera.setClipData(ClipData.newRawUri("photo", cameraUri));
            camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
        }
        try {
            fileChooserLauncher.launch(chooser);
        } catch (Exception e) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
    }

    private final BroadcastReceiver downloadCompleteReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
            if (id == -1L || id != activeUpdateDownloadId) return;
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) return;
            DownloadManager.Query q = new DownloadManager.Query().setFilterById(id);
            try (Cursor c = dm.query(q)) {
                if (c != null && c.moveToFirst()) {
                    int statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS);
                    int uriIdx = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);
                    int status = statusIdx >= 0 ? c.getInt(statusIdx) : -1;
                    String localUri = uriIdx >= 0 ? c.getString(uriIdx) : null;
                    if (status == DownloadManager.STATUS_SUCCESSFUL && localUri != null) {
                        installApkFromUri(Uri.parse(localUri));
                    }
                }
            } catch (Exception ignored) {
            }
        }
    };

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } else {
            @SuppressWarnings("deprecation")
            android.net.NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        }
    }

    private void showNoInternetScreen() {
        if (swipeRefresh != null) {
            swipeRefresh.setRefreshing(false);
            swipeRefresh.setVisibility(View.GONE);
        }
        if (noInternetView != null) {
            noInternetView.setVisibility(View.VISIBLE);
        }
    }

    private void hideNoInternetScreen() {
        if (noInternetView != null) {
            noInternetView.setVisibility(View.GONE);
        }
        if (swipeRefresh != null) {
            swipeRefresh.setVisibility(View.VISIBLE);
        }
    }

    private void loadSiteWithNetworkCheck(boolean forceReload) {
        if (!isNetworkAvailable()) {
            showNoInternetScreen();
            return;
        }
        hideNoInternetScreen();
        String curUrl = webView.getUrl();
        if (forceReload || curUrl == null || curUrl.isEmpty() || "about:blank".equals(curUrl)) {
            webView.loadUrl(SITE_URL);
        } else {
            webView.reload();
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        swipeRefresh = findViewById(R.id.swipeRefresh);
        webView = findViewById(R.id.webView);
        noInternetView = findViewById(R.id.noInternetView);
        btnRetry = findViewById(R.id.btnRetry);

        btnRetry.setOnClickListener(v -> {
            if (!isNetworkAvailable()) {
                Toast.makeText(MainActivity.this, "ഇപ്പോഴും ഇന്റർനെറ്റ് കണക്ഷൻ ഇല്ല.", Toast.LENGTH_SHORT).show();
                showNoInternetScreen();
                return;
            }
            hideNoInternetScreen();
            swipeRefresh.setRefreshing(true);
            webView.clearCache(false);
            webView.loadUrl(SITE_URL);
            checkForAppUpdate();
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        swipeRefresh.setColorSchemeColors(0xFF064635, 0xFFB8892B, 0xFF0C6B50);
        swipeRefresh.setOnRefreshListener(() -> {
            if (!isNetworkAvailable()) {
                showNoInternetScreen();
                return;
            }
            hideNoInternetScreen();
            webView.clearCache(false);
            webView.reload();
            checkForAppUpdate();
        });

        webView.addJavascriptInterface(new DownloadBridge(), "AndroidDownload");
        webView.addJavascriptInterface(new AppBridge(), "AndroidApp");
        NotifHelper.ensureChannels(this);
        if (PushHelper.ready(this)) {
            androidx.work.WorkManager.getInstance(this).cancelUniqueWork("kmcc_notif");
        } else {
            NotifHelper.schedule(this);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (swipeRefresh != null && swipeRefresh.isRefreshing()) {
                    swipeRefresh.setRefreshing(false);
                }
                if (isNetworkAvailable() && !"about:blank".equals(url)) {
                    hideNoInternetScreen();
                }
                String js = "(function(){if(typeof loadPersonal==='function'&&document.body&&document.body.classList.contains('loggedin')){var p=document.getElementById('p-minfo');if(p&&p.style.display!=='none'){loadPersonal();}}})();";
                view.evaluateJavascript(js, null);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request != null && request.isForMainFrame()) {
                    if (!isNetworkAvailable()) {
                        showNoInternetScreen();
                    }
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.startsWith("upi:") || url.startsWith("tel:") || url.startsWith("mailto:")
                        || url.startsWith("whatsapp:") || url.contains("wa.me/")) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "App not found", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
                // Only our own site may load inside the app (it has access to the app bridge).
                Uri target = request.getUrl();
                String scheme = target.getScheme();
                if (request.isForMainFrame() && ("http".equals(scheme) || "https".equals(scheme))
                        && !Uri.parse(SITE_URL).getHost().equalsIgnoreCase(target.getHost())) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, target));
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "App not found", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
                if (!isNetworkAvailable()) {
                    showNoInternetScreen();
                    return true;
                }
                return false;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                pendingPicker = params.createIntent();
                boolean image = false;
                for (String t : params.getAcceptTypes()) if (t.startsWith("image")) image = true;
                if (!image) openChooser(false);
                else if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED) openChooser(true);
                else cameraPermission.launch(Manifest.permission.CAMERA);
                return true;
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
            if (url.startsWith("data:")) {
                saveDataUrl(url, fileName, mimeType);
            } else if (url.startsWith("blob:")) {
                String js = "(function(){" +
                        "fetch('" + url + "').then(function(r){return r.blob();}).then(function(b){" +
                        "var fr=new FileReader();fr.onloadend=function(){" +
                        "AndroidDownload.saveFile(fr.result,'" + fileName.replace("'", "") + "',b.type||'" + mimeType + "');" +
                        "};fr.readAsDataURL(b);});})();";
                webView.evaluateJavascript(js, null);
            } else if (url.toLowerCase().contains(".apk")) {
                startApkDownload(url, "Latest");
            } else {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Download failed", Toast.LENGTH_SHORT).show();
                }
            }
        });

        requestAppPermissions();

        loadSiteWithNetworkCheck(true);
        checkForAppUpdate();
        updateHandler.postDelayed(periodicUpdateRunnable, 6L * 60L * 60L * 1000L);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(downloadCompleteReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(downloadCompleteReceiver, filter);
            }
            receiverRegistered = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isNetworkAvailable()) {
            showNoInternetScreen();
            return;
        }
        hideNoInternetScreen();
        checkForAppUpdate();
        if (webView != null) {
            String curUrl = webView.getUrl();
            if (curUrl == null || curUrl.isEmpty() || "about:blank".equals(curUrl)) {
                webView.loadUrl(SITE_URL);
            } else {
                webView.evaluateJavascript("(function(){if(typeof loadTexts==='function'){try{localStorage.removeItem('kmcc_tx_ts');}catch(e){}loadTexts();}if(typeof loadPersonal==='function'&&document.body&&document.body.classList.contains('loggedin')){var p=document.getElementById('p-minfo');if(p&&p.style.display!=='none'){loadPersonal();}}})();", null);
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (receiverRegistered) {
            try {
                unregisterReceiver(downloadCompleteReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        updateHandler.removeCallbacks(periodicUpdateRunnable);
    }

    private android.app.Dialog checkingDlg;

    private void dismissChecking() {
        final android.app.Dialog d = checkingDlg;
        checkingDlg = null;
        if (d != null) runOnUiThread(() -> { try { d.dismiss(); } catch (Exception ignored) { } });
    }

    private void showUpdateStatus(String icon, String title, String msg, String chip) {
        runOnUiThread(() -> UpdateUi.show(this, icon, title, msg, chip, false, "OK", null, null, null));
    }

    private void checkForAppUpdate() {
        final boolean manual = manualUpdate;
        manualUpdate = false;
        if (!isNetworkAvailable()) {
            if (manual) showUpdateStatus("\uD83D\uDCF5", "No internet", "Please connect to the internet and try again.", null);
            return;
        }
        if (manual) {
            checkingDlg = UpdateUi.show(this, "\uD83D\uDD0E", "Checking for updates", "Please wait a moment...",
                    "v" + BuildConfig.VERSION_NAME, true, null, null, null, null);
        }
        Executors.newSingleThreadExecutor().execute(() -> {
            HttpURLConnection conn = null;
            boolean handled = false;
            try {
                String targetUrl = (UPDATE_JSON_URL != null && !UPDATE_JSON_URL.trim().isEmpty())
                        ? UPDATE_JSON_URL.trim()
                        : SITE_URL;
                URL u = new URL(targetUrl);
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("Cache-Control", "no-cache");
                if (conn.getResponseCode() != 200) {
                    dismissChecking();
                    if (manual) showUpdateStatus("\u26A0\uFE0F", "Could not check", "Update server is not reachable right now (code " + conn.getResponseCode() + "). Please try again later.", null);
                    return;
                }

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                String raw = sb.toString().trim();
                JSONObject obj = null;
                if (raw.startsWith("{")) {
                    obj = new JSONObject(raw);
                } else {
                    Matcher m = Pattern.compile("<!--KMCC_APP_UPDATE:(\\{.*?\\})-->").matcher(raw);
                    if (m.find() && m.group(1) != null) {
                        obj = new JSONObject(m.group(1));
                    }
                }

                dismissChecking();
                if (obj != null) {
                    int remoteCode = obj.optInt("versionCode", 0);
                    String apkUrl = obj.optString("apkUrl", "").trim();
                    String verName = obj.optString("versionName", "New");
                    final String notes = obj.optString("notes", "").trim();
                    final boolean force = obj.optBoolean("force", false);
                    if (remoteCode > BuildConfig.VERSION_CODE && apkUrl.startsWith("http")) {
                        handled = true;
                        if (force || manual || (remoteCode != dismissedVersionCode && remoteCode != queuedVersionCode)) {
                            runOnUiThread(() -> showUpdateDialog(apkUrl, verName, remoteCode, notes, force));
                        }
                    } else if (manual) {
                        handled = true;
                        showUpdateStatus("\u2705", "You're up to date",
                                "You are using the latest version of KMCC Karumbil.",
                                "v" + BuildConfig.VERSION_NAME + "  (" + BuildConfig.VERSION_CODE + ")");
                    }
                }
                if (!handled && manual) showUpdateStatus("\u26A0\uFE0F", "Could not check", "Update information is not available right now. Please try again later.", null);
            } catch (Exception e) {
                dismissChecking();
                if (manual) showUpdateStatus("\u26A0\uFE0F", "Could not check", "Something went wrong while checking for updates. Please try again.", null);
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private boolean updateDialogOpen = false;

    private void showUpdateDialog(final String apkUrl, final String verName, final int remoteCode,
                                  final String notes, final boolean force) {
        if (isFinishing() || isDestroyed() || updateDialogOpen) return;
        StringBuilder msg = new StringBuilder(force
                ? "This update is required. Please install the new version to continue."
                : "A newer version of KMCC Karumbil is ready. Update now to get the latest features and fixes.");
        if (!notes.isEmpty()) {
            msg.append("\n\n\u2728 What's new\n");
            for (String ln : notes.split("\\r?\\n")) {
                String t = ln.trim();
                if (t.isEmpty()) continue;
                msg.append(t.startsWith("-") || t.startsWith("\u2022") ? "" : "\u2022 ").append(t).append("\n");
            }
        }
        updateDialogOpen = true;
        android.app.Dialog ud = UpdateUi.showEx(this, force ? "\uD83D\uDD12" : "\uD83D\uDE80", force ? "Update required" : "New update available",
                msg.toString().trim(),
                "v" + BuildConfig.VERSION_NAME + "   \u2192   v" + verName, false,
                "Update now", () -> {
                    updateDialogOpen = false;
                    queuedVersionCode = remoteCode;
                    startApkDownload(apkUrl, verName);
                },
                force ? null : "Later", () -> {
                    updateDialogOpen = false;
                    dismissedVersionCode = remoteCode;
                }, !force);
        ud.setOnDismissListener(x -> updateDialogOpen = false);
    }

    private void startApkDownload(String apkUrl, String verName) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) return;
            String safeVer = verName.replaceAll("[^a-zA-Z0-9._-]", "_");
            String fileName = "KMCC-Karumbil-v" + safeVer + ".apk";
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(apkUrl))
                    .setTitle("KMCC Karumbil Update (" + verName + ")")
                    .setDescription("Downloading new application version...")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            activeUpdateDownloadId = dm.enqueue(req);
            trackDownload(dm, activeUpdateDownloadId, verName);
        } catch (Exception ignored) {
        }
    }

    private void trackDownload(final DownloadManager dm, final long id, String verName) {
        final UpdateUi.Progress pr = UpdateUi.progress(this, "Downloading update", "v" + verName);
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(new Runnable() {
            @Override
            public void run() {
                android.database.Cursor c = null;
                try {
                    c = dm.query(new DownloadManager.Query().setFilterById(id));
                    if (c != null && c.moveToFirst()) {
                        int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                        long got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                        long tot = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        if (st == DownloadManager.STATUS_SUCCESSFUL) { pr.dismiss(); return; }
                        if (st == DownloadManager.STATUS_FAILED) {
                            pr.dismiss();
                            UpdateUi.show(MainActivity.this, "\u26A0\uFE0F", "Download failed", "Please check your internet and try again.", null, false, "OK", null, null, null);
                            return;
                        }
                        if (tot > 0) pr.set((int) (got * 100 / tot), (got * 100 / tot) + "%   (" + (got / 1048576) + " / " + (tot / 1048576) + " MB)");
                    }
                } catch (Exception ignored) {
                } finally {
                    if (c != null) c.close();
                }
                if (!isFinishing() && !isDestroyed()) h.postDelayed(this, 500);
                else pr.dismiss();
            }
        });
    }

    private void installApkFromUri(Uri uri) {
        try {
            Uri apkUri = uri;
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                File f = new File(uri.getPath());
                apkUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Open Downloads folder to install the updated APK.", Toast.LENGTH_LONG).show();
        }
    }

    private void saveDataUrl(String dataUrl, String fileName, String mimeType) {
        try {
            int comma = dataUrl.indexOf(",");
            if (comma < 0) return;
            String header = dataUrl.substring(0, comma);
            String base64 = dataUrl.substring(comma + 1);
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);

            if (header.contains("image/png")) {
                mimeType = "image/png";
                if (!fileName.endsWith(".png")) fileName = "KMCC-Card-" + System.currentTimeMillis() + ".png";
            } else if (header.contains("application/pdf")) {
                mimeType = "application/pdf";
                if (!fileName.endsWith(".pdf")) fileName = "KMCC-Document-" + System.currentTimeMillis() + ".pdf";
            } else if (header.contains("text/csv")) {
                mimeType = "text/csv";
                if (!fileName.endsWith(".csv")) fileName = "KMCC-Members-" + System.currentTimeMillis() + ".csv";
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                        if (out != null) out.write(bytes);
                    }
                }
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                File file = new File(dir, fileName);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
            }

            String finalName = fileName;
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Saved to Downloads: " + finalName, Toast.LENGTH_LONG).show());
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Save failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        }
    }

    private class DownloadBridge {
        @JavascriptInterface
        public void saveFile(String dataUrl, String fileName, String mimeType) {
            saveDataUrl(dataUrl, fileName, mimeType);
        }
    }

    @Override
    public void onBackPressed() {
        if (noInternetView != null && noInternetView.getVisibility() == View.VISIBLE) {
            super.onBackPressed();
            return;
        }
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
