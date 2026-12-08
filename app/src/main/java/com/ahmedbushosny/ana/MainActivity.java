package com.ahmedbushosny.ana;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * ANA - a thin, fully offline shell around the bundled PWA in assets/www.
 *
 * The web assets are served from a fake https origin (ana.local) through
 * shouldInterceptRequest, so localStorage lives on a normal web origin and
 * survives app restarts. No INTERNET permission is declared, so nothing can
 * leave the device even by accident.
 *
 * Since 1.1 the page's reminder times are handed to ReminderScheduler, which
 * keeps real alarms, so reminders fire while the app is closed.
 */
public class MainActivity extends Activity {

    static final String EXTRA_SCREEN = "screen";

    private static final String HOST = "ana.local";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final int NOTIF_PERMISSION_REQUEST = 1001;

    private static final Map<String, String> MIME = new HashMap<String, String>();

    static {
        MIME.put("html", "text/html");
        MIME.put("js", "application/javascript");
        MIME.put("css", "text/css");
        MIME.put("json", "application/json");
        MIME.put("webmanifest", "application/manifest+json");
        MIME.put("svg", "image/svg+xml");
        MIME.put("png", "image/png");
        MIME.put("md", "text/plain");
        MIME.put("txt", "text/plain");
    }

    private WebView web;
    private boolean pageReady;
    private String pendingScreen;
    private static final String PREF_EXACT_ASKED = "exact_alarm_asked";
    private boolean exactAlarmPromptShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Notifier.ensureChannel(this);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            s.setForceDark(WebSettings.FORCE_DARK_OFF);
        }

        web.setBackgroundColor(0xFFF5F4EE);
        web.addJavascriptInterface(new Bridge(), "ANA");
        web.setWebViewClient(new LocalClient());
        setContentView(web);

        readScreenIntent(getIntent());
        web.loadUrl(START_URL);
        ReminderScheduler.syncAll(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readScreenIntent(intent);
        applyPendingScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Re-arm on every resume: the exact-alarm grant may have changed while
        // the user was in Settings.
        ReminderScheduler.syncAll(this);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private void readScreenIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        String screen = intent.getStringExtra(EXTRA_SCREEN);
        if (screen != null) {
            pendingScreen = screen;
            intent.removeExtra(EXTRA_SCREEN);
        }
    }

    /** Tells the page which screen the tapped notification belongs to. */
    private void applyPendingScreen() {
        if (!pageReady || pendingScreen == null || web == null) {
            return;
        }
        String screen = pendingScreen;
        pendingScreen = null;
        if (!isKnownScreen(screen)) {
            return;
        }
        web.evaluateJavascript("window.anaOpenScreen&&anaOpenScreen('" + screen + "')", null);
    }

    private static boolean isKnownScreen(String id) {
        return "home".equals(id) || "me".equals(id)
                || "reminders".equals(id) || "review".equals(id);
    }

    /** Serves assets/www over https://ana.local/ and injects the bridge script. */
    private class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (uri == null || !HOST.equals(uri.getHost())) {
                return blocked();
            }
            String path = uri.getPath();
            if (path == null || path.length() == 0 || "/".equals(path)) {
                path = "/index.html";
            }
            if ("/sw.js".equals(path)) {
                // No service worker: assets are already local, and a stale cache
                // would keep an old index.html after an app update.
                return blocked();
            }
            try {
                InputStream in = getAssets().open("www" + path);
                if ("/index.html".equals(path)) {
                    in = injectBridge(in);
                }
                return new WebResourceResponse(mimeOf(path), "utf-8", 200, "OK", headers(), in);
            } catch (IOException e) {
                return blocked();
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            pageReady = true;
            applyPendingScreen();
        }
    }

    private static WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", headers(),
                new ByteArrayInputStream(new byte[0]));
    }

    private static Map<String, String> headers() {
        Map<String, String> h = new HashMap<String, String>();
        h.put("Cache-Control", "no-store");
        return h;
    }

    private static String mimeOf(String path) {
        int dot = path.lastIndexOf('.');
        String ext = dot >= 0 ? path.substring(dot + 1).toLowerCase() : "";
        String mime = MIME.get(ext);
        return mime != null ? mime : "application/octet-stream";
    }

    /** Adds the bridge script as the first thing in <head>. */
    private static InputStream injectBridge(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) > 0) {
            buf.write(chunk, 0, read);
        }
        in.close();
        String html = new String(buf.toByteArray(), StandardCharsets.UTF_8);
        int head = html.indexOf("<head>");
        if (head >= 0) {
            html = html.substring(0, head + 6)
                    + "<script src=\"/ana-bridge.js\"></script>"
                    + html.substring(head + 6);
        }
        return new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8));
    }

    /** The object the page sees as window.ANA. */
    private class Bridge {

        @JavascriptInterface
        public void notify(String title, String body) {
            Notifier.show(MainActivity.this, (int) (System.currentTimeMillis() & 0x7fffffff),
                    title, body, null);
        }

        @JavascriptInterface
        public void requestPermission() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    askForNotificationPermission();
                }
            });
        }

        @JavascriptInterface
        public String permissionState() {
            return Notifier.permissionState(MainActivity.this);
        }

        @JavascriptInterface
        public void setReminders(final String json, final boolean userAction) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    ReminderScheduler.saveRemindersJson(MainActivity.this, json);
                    ReminderScheduler.syncAll(MainActivity.this);
                    // Only explain the exact-alarm grant when the user actually saved
                    // a time, and only once per install.
                    if (userAction && ReminderScheduler.hasAny(MainActivity.this)) {
                        maybeExplainExactAlarms();
                    }
                }
            });
        }

        @JavascriptInterface
        public void setProgress(String date, int done, int total) {
            ReminderScheduler.saveProgress(MainActivity.this, date, done, total);
        }
    }

    private void askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIF_PERMISSION_REQUEST);
            return;
        }
        // Nothing to ask: tell the page straight away so its status line settles.
        notifyPageOfPermission();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIF_PERMISSION_REQUEST) {
            notifyPageOfPermission();
        }
    }

    private void notifyPageOfPermission() {
        if (web == null) {
            return;
        }
        String state = Notifier.permissionState(this);
        web.evaluateJavascript(
                "window.__anaOnPermission&&window.__anaOnPermission('" + state + "')", null);
    }

    /**
     * Android 12+ needs a separate grant ("Alarms &amp; reminders") for exact alarms.
     * Explain it in Arabic the first time reminders are saved, and keep working
     * with an inexact alarm if it is declined.
     */
    private void maybeExplainExactAlarms() {
        if (Build.VERSION.SDK_INT < 31 || exactAlarmPromptShown) {
            return;
        }
        if (ReminderScheduler.canScheduleExact(this)) {
            return;
        }
        if (getSharedPreferences("ana", MODE_PRIVATE).getBoolean(PREF_EXACT_ASKED, false)) {
            return;
        }
        exactAlarmPromptShown = true;
        getSharedPreferences("ana", MODE_PRIVATE).edit().putBoolean(PREF_EXACT_ASKED, true).apply();
        new AlertDialog.Builder(this)
                .setTitle("عشان التذكير يوصلك في وقته")
                .setMessage("أندرويد محتاج إذن \"التنبيهات والتذكيرات\" عشان التذكير يوصلك في الميعاد اللي اختارته بالظبط.\n\n"
                        + "لو رفضت، التذكيرات هتفضل شغالة بس ممكن تتأخر شوية.")
                .setPositiveButton("افتح الإعدادات", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) {
                        }
                    }
                })
                .setNegativeButton("مش دلوقتي", null)
                .show();
    }
}
