package com.ahmedbushosny.ana;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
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
 */
public class MainActivity extends Activity {

    private static final String HOST = "ana.local";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final String CHANNEL_ID = "ana-reminders";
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createChannel();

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
        web.loadUrl(START_URL);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Serves assets/www over https://ana.local/ and injects the notification shim. */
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

    /** Adds the notification bridge script as the first thing in <head>. */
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
            postNotification(title, body);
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
    }

    private void askForNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIF_PERMISSION_REQUEST);
        }
    }

    private void createChannel() {
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "تذكيرات ANA", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("تذكيرات الصباح وبعد الشغل وقبل النوم");
        nm.createNotificationChannel(channel);
    }

    private void postNotification(String title, String body) {
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_ana)
                .setContentTitle(title == null ? "ANA" : title)
                .setContentText(body == null ? "" : body)
                .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build();

        nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), n);
    }
}
