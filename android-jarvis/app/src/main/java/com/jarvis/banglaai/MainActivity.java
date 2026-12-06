package com.jarvis.banglaai;

import android.Manifest;
import android.app.SearchManager;
import androidx.appcompat.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import androidx.core.app.NotificationManagerCompat;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.webkit.WebViewAssetLoader;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONObject;
import android.widget.Toast;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_VOICE = 501;
    private static final int REQ_MIC_PERM = 502;
    private static final int REQ_OVERLAY_PERM = 503;
    private static final int REQ_WAKE_PERMS = 504;
    private static MainActivity activeInstance;

    private WebView webView;
    private TextToSpeech tts;
    private boolean listenAfterOverlayPermission;
    private boolean activityVisible;
    private boolean wakePermissionPending;
    private boolean wakeStartAfterResume;
    private boolean webReady;
    private boolean phoneStartPending;
    private boolean processingFinished;
    private String responseUtterance;
    private long utteranceSerial;


    public static boolean isVoiceReady() {
        return activeInstance != null && activeInstance.webView != null;
    }

    public static void notifyOverlayVisible(boolean visible) {
        MainActivity activity = activeInstance;
        if (activity == null || activity.webView == null) return;
        activity.runOnUiThread(() -> activity.webView.evaluateJavascript(
            "window.onNativeOverlayChanged && window.onNativeOverlayChanged(" + visible + ");", null));
    }

    public static void notifyLiveState(boolean enabled, String message) {
        MainActivity activity = activeInstance;
        if (activity == null || activity.webView == null) return;
        activity.runOnUiThread(() -> {
            if (activity.webView != null) activity.webView.evaluateJavascript(
                "window.onLiveState && window.onLiveState(" + enabled + "," + JSONObject.quote(message) + ");", null);
        });
    }

    public static void notifyWakeWordState(boolean enabled, String message) {
        MainActivity activity = activeInstance;
        if (activity == null || activity.webView == null) return;
        activity.runOnUiThread(() -> {
            if (activity.webView != null) activity.webView.evaluateJavascript(
                "window.onWakeWordState && window.onWakeWordState(" + enabled + "," + JSONObject.quote(message) + ");", null);
        });
    }

    public static void deliverVoice(String text) {
        MainActivity activity = activeInstance;
        if (activity == null || activity.webView == null) return;
        activity.runOnUiThread(() -> {
            activity.processingFinished = false;
            activity.webView.evaluateJavascript(
                "window.onAndroidVoiceResult && window.onAndroidVoiceResult(" + JSONObject.quote(text) + ");", null);
        });
    }

    public static void voiceSessionEnded() {
        MainActivity activity = activeInstance;
        if (activity == null || activity.webView == null) return;
        activity.runOnUiThread(() -> {
            activity.processingFinished = false;
            activity.responseUtterance = null;
            JarvisAccessibilityService.cancelYouTubeAction();
            if (activity.tts != null) activity.tts.stop();
            if (activity.webView != null) activity.webView.evaluateJavascript(
                "window.onAndroidVoiceSessionEnded && window.onAndroidVoiceSessionEnded();", null);
        });
    }

    public static void notifyWatchedStepFromAccessibility(final String pkg, final String query) {
        if (activeInstance != null && activeInstance.webView != null) {
            activeInstance.runOnUiThread(() -> {
                String safePkg = pkg != null ? pkg.replace("'", "\\'") : "";
                String safeQ = query != null ? query.replace("'", "\\'").replace("\n", " ") : "";
                activeInstance.webView.evaluateJavascript(
                    "window.onAndroidWatchedStep && window.onAndroidWatchedStep('" + safePkg + "', '" + safeQ + "');",
                    null
                );
            });
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        activeInstance = this;

        webView = new WebView(this);
        setContentView(webView);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.RECORD_AUDIO},
                REQ_MIC_PERM
            );
        }

        // Start full-screen floating reactor bubble automatically if overlay permission already granted
        if (!getSharedPreferences("neo_wake_settings", MODE_PRIVATE).getBoolean("overlay_removed", false)
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this))) {
            startService(new Intent(this, FloatingReactorService.class));
        }

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(Locale.forLanguageTag(FloatingReactorService.getRecognitionLanguage()));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("bn", "IN"));
                }
            }
        });

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) { }
            @Override public void onDone(String utteranceId) { resumeWakeListening(utteranceId); }
            @Override public void onError(String utteranceId) { resumeWakeListening(utteranceId); }
            @Override public void onStop(String utteranceId, boolean interrupted) { resumeWakeListening(utteranceId); }
            private void resumeWakeListening(String utteranceId) {
                runOnUiThread(() -> {
                    if (utteranceId.equals(responseUtterance)) {
                        responseUtterance = null;
                        if (processingFinished) FloatingReactorService.commandFinished();
                    }
                });
            }
        });

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
            .addPathHandler("/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(false);

        webView.addJavascriptInterface(new JarvisNativeBridge(), "JarvisAndroid");

        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url != null && url.startsWith("https://appassets.androidplatform.net/")) {
                    webReady = true;
                    maybeStartPhoneConversation();
                }
            }
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost() != null ? uri.getHost() : "";
                if (host.equals("appassets.androidplatform.net")) {
                    return false;
                }
                try {
                    Intent ext = new Intent(Intent.ACTION_VIEW, uri);
                    startActivity(ext);
                } catch (Exception ignored) {}
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> request.grant(request.getResources()));
            }
        });

        webView.loadUrl("https://appassets.androidplatform.net/index.html");
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra("AUTO_LISTEN", false)) {
            phoneStartPending = true;
            intent.removeExtra("AUTO_LISTEN");
            maybeStartPhoneConversation();
        }
    }

    private void startVoicePromptNow() {
        if (PhoneConversationService.isRunning()) {
            stopService(new Intent(this, PhoneConversationService.class));
            return;
        }
        phoneStartPending = true;
        maybeStartPhoneConversation();
    }

    private void maybeStartPhoneConversation() {
        if (!phoneStartPending || !webReady || !activityVisible) return;
        phoneStartPending = false;
        getSharedPreferences("neo_wake_settings", MODE_PRIVATE).edit().putBoolean("overlay_removed", false).apply();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermission(true);
            return;
        }
        if (LiveConversationService.isRunning()) {
            Toast.makeText(this, "অন্য লাইভ কলটি আগে বন্ধ করুন।", Toast.LENGTH_LONG).show();
            return;
        }
        ArrayList<String> permissions = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!permissions.isEmpty()) {
            ActivityCompat.requestPermissions(this, permissions.toArray(new String[0]), REQ_WAKE_PERMS);
            Toast.makeText(this, "অনুমতি দিয়ে আবার নিও চাপুন।", Toast.LENGTH_LONG).show();
            return;
        }
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            Toast.makeText(this, "নিরাপত্তার জন্য আগে নিওর নোটিফিকেশন চালু করুন।", Toast.LENGTH_LONG).show();
            return;
        }
        if (!FloatingReactorService.isOverlayVisible()) startService(new Intent(this, FloatingReactorService.class));
        stopService(new Intent(this, WakeWordService.class));
        processingFinished = false;
        responseUtterance = null;
        try { ContextCompat.startForegroundService(this, new Intent(this, PhoneConversationService.class)); }
        catch (RuntimeException error) { Toast.makeText(this, "কথোপকথন চালু হয়নি। অ্যাপ খুলে আবার চেষ্টা করুন।", Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onResume() {
        super.onResume();
        activityVisible = true;
        maybeStartPhoneConversation();
        if (wakeStartAfterResume) {
            wakeStartAfterResume = false;
            enableVoiceWake();
        }
        notifyWakeWordState(WakeWordService.isEnabled(), WakeWordService.isEnabled() ? "ভয়েস ওয়েক চালু।" : "ভয়েস ওয়েক বন্ধ।");
    }
    @Override protected void onPause() { activityVisible = false; super.onPause(); }

    private void enableVoiceWake() {
        if (LiveConversationService.isRunning() || PhoneConversationService.isRunning()) {
            notifyWakeWordState(false, "লাইভ কল বন্ধ করে ভয়েস ওয়েক চালু করুন।");
            return;
        }
        if (!activityVisible) {
            notifyWakeWordState(false, "অ্যাপ খুলে ভয়েস ওয়েক চালু করুন।");
            return;
        }
        if (!FloatingReactorService.isOverlayVisible()) {
            notifyWakeWordState(false, "আগে ভাসমান রিয়্যাক্টর চালু করুন, তারপর আবার চেষ্টা করুন।");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) requestOverlayPermission(false);
            return;
        }
        ArrayList<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!needed.isEmpty()) {
            wakePermissionPending = true;
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_WAKE_PERMS);
            return;
        }
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            notifyWakeWordState(false, "নিরাপত্তার জন্য অ্যাপের নোটিফিকেশন চালু করুন, তারপর আবার চেষ্টা করুন।");
            return;
        }
        try {
            ContextCompat.startForegroundService(this, new Intent(this, WakeWordService.class));
        } catch (RuntimeException e) {
            notifyWakeWordState(false, "মাইক্রোফোন সার্ভিস চালু হয়নি। অ্যাপ খুলে আবার চেষ্টা করুন।");
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_WAKE_PERMS && wakePermissionPending) {
            wakePermissionPending = false;
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) granted &= result == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                if (activityVisible) enableVoiceWake();
                else wakeStartAfterResume = true;
            } else notifyWakeWordState(false, "ভয়েস ওয়েকের জন্য মাইক্রোফোন ও নোটিফিকেশন অনুমতি প্রয়োজন।");
        }
    }

    private void requestOverlayPermission(boolean startListening) {
        listenAfterOverlayPermission = startListening;
        new AlertDialog.Builder(this)
            .setTitle("ভাসমান রিয়্যাক্টর")
            .setMessage("অন্য অ্যাপের উপরে রিয়্যাক্টর দেখাতে পরের সেটিংসে জারভিসের জন্য Draw over other apps চালু করুন।")
            .setNegativeButton("পরে", (dialog, which) -> listenAfterOverlayPermission = false)
            .setPositiveButton("সেটিংস খুলুন", (dialog, which) -> {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                    startActivityForResult(intent, REQ_OVERLAY_PERM);
                } catch (Exception e) {
                    listenAfterOverlayPermission = false;
                    Toast.makeText(this, "অ্যাপ সেটিংস থেকে Draw over other apps চালু করুন", Toast.LENGTH_LONG).show();
                }
            })
            .setOnCancelListener(dialog -> listenAfterOverlayPermission = false)
            .show();
    }

    private void reportAction(String message) {
        if (webView != null) webView.evaluateJavascript("window.onNativeActionResult && window.onNativeActionResult(" + JSONObject.quote(message) + ");", null);
        speakResponse(message);
    }

    private void speakResponse(String text) {
        if (tts == null || text == null || text.trim().isEmpty()) {
            if (processingFinished) FloatingReactorService.commandFinished();
            return;
        }
        String id = "neo_response_" + (++utteranceSerial);
        responseUtterance = id;
        tts.setLanguage(Locale.forLanguageTag(FloatingReactorService.getRecognitionLanguage()));
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            responseUtterance = null;
            Toast.makeText(this, "ফোনে কণ্ঠ চালু করা যায়নি। TTS সেটিংস পরীক্ষা করুন।", Toast.LENGTH_LONG).show();
            if (processingFinished) FloatingReactorService.commandFinished();
        }
    }

    public class JarvisNativeBridge {
        @JavascriptInterface public boolean isLiveRunning() { return LiveConversationService.isRunning(); }
        @JavascriptInterface public String getLiveEndpoint() {
            return getSharedPreferences("neo_live_settings", MODE_PRIVATE).getString("endpoint", "");
        }
        @JavascriptInterface public void stopLiveConversation() {
            runOnUiThread(() -> {
                stopService(new Intent(MainActivity.this, LiveConversationService.class));
                notifyLiveState(false, "লাইভ কল বন্ধ।");
            });
        }
        @JavascriptInterface public void startLiveConversation(String endpoint) {
            runOnUiThread(() -> {
                if (PhoneConversationService.isRunning()) { notifyLiveState(false, "আগে ফোনের কথোপকথন বন্ধ করুন।"); return; }
                if (LiveConversationService.isRunning()) { notifyLiveState(true, "লাইভ কল চলছে।"); return; }
                if (!activityVisible) { notifyLiveState(false, "অ্যাপ খুলে লাইভ কল শুরু করুন।"); return; }
                if (!LiveConversationService.isAllowedEndpoint(endpoint)) {
                    notifyLiveState(false, "ঠিকানা অবশ্যই wss://, অথবা নিজের LAN-এর ws:// IPv4 ঠিকানা হতে হবে; পাসওয়ার্ড বা query রাখবেন না।"); return;
                }
                if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
                    (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)) {
                    ArrayList<String> permissions = new ArrayList<>();
                    if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.RECORD_AUDIO);
                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.POST_NOTIFICATIONS);
                    ActivityCompat.requestPermissions(MainActivity.this, permissions.toArray(new String[0]), REQ_WAKE_PERMS);
                    notifyLiveState(false, "মাইক্রোফোন ও নোটিফিকেশন অনুমতি দিয়ে আবার শুরু চাপুন।"); return;
                }
                if (!NotificationManagerCompat.from(MainActivity.this).areNotificationsEnabled()) {
                    notifyLiveState(false, "ফোনের অ্যাপ নোটিফিকেশন চালু করে আবার চেষ্টা করুন।"); return;
                }
                stopService(new Intent(MainActivity.this, WakeWordService.class));
                FloatingReactorService.stopListening();
                if (tts != null) tts.stop();
                getSharedPreferences("neo_live_settings", MODE_PRIVATE).edit().putString("endpoint", endpoint.trim()).apply();
                Intent service = new Intent(MainActivity.this, LiveConversationService.class).putExtra("endpoint", endpoint.trim());
                try { ContextCompat.startForegroundService(MainActivity.this, service); }
                catch (RuntimeException error) { notifyLiveState(false, "লাইভ কল শুরু হয়নি। অ্যাপ খুলে আবার চেষ্টা করুন।"); }
            });
        }

        @JavascriptInterface public boolean isTapWakeEnabled() {
            return getSharedPreferences("neo_wake_settings", MODE_PRIVATE).getBoolean("tap", true);
        }
        @JavascriptInterface public void setTapWakeEnabled(boolean enabled) {
            getSharedPreferences("neo_wake_settings", MODE_PRIVATE).edit().putBoolean("tap", enabled).apply();
        }
        @JavascriptInterface public boolean isVoiceWakeEnabled() { return WakeWordService.isEnabled(); }
        @JavascriptInterface public void setVoiceWakeEnabled(boolean enabled) {
            runOnUiThread(() -> {
                if (enabled) enableVoiceWake();
                else {
                    wakePermissionPending = false;
                    wakeStartAfterResume = false;
                    stopService(new Intent(MainActivity.this, WakeWordService.class));
                    notifyWakeWordState(false, "ভয়েস ওয়েক বন্ধ।");
                }
            });
        }


        @JavascriptInterface
        public void speak(String text) { runOnUiThread(() -> speakResponse(text)); }

        @JavascriptInterface
        public void voiceCommandFinished() {
            runOnUiThread(() -> {
                processingFinished = true;
                if (responseUtterance == null) FloatingReactorService.commandFinished();
            });
        }

        @JavascriptInterface
        public boolean isOverlayVisible() {
            return FloatingReactorService.isOverlayVisible();
        }

        @JavascriptInterface
        public void setRecognitionLanguage(String language) {
            FloatingReactorService.setRecognitionLanguage(language);
            runOnUiThread(() -> {
                if (tts != null) tts.setLanguage(Locale.forLanguageTag(FloatingReactorService.getRecognitionLanguage()));
            });
        }

        @JavascriptInterface
        public void performScreenAction(String action, String label) {
            runOnUiThread(() -> {
                String reply;
                if ("read:text".equals(action)) reply = JarvisAccessibilityService.describeScreen("text");
                else if ("read:buttons".equals(action)) reply = JarvisAccessibilityService.describeScreen("buttons");
                else if ("read:songs".equals(action)) reply = JarvisAccessibilityService.describeScreen("songs");
                else if ("scroll:down".equals(action)) reply = JarvisAccessibilityService.scrollVisibleScreen(true);
                else if ("scroll:up".equals(action)) reply = JarvisAccessibilityService.scrollVisibleScreen(false);
                else if ("click".equals(action)) reply = JarvisAccessibilityService.clickVisibleButton(label);
                else if ("global:home".equals(action)) reply = JarvisAccessibilityService.navigate(true);
                else if ("global:back".equals(action)) reply = JarvisAccessibilityService.navigate(false);
                else return;
                speakResponse(reply);
            });
        }

        @JavascriptInterface
        public void startVoiceRecognition() {
            runOnUiThread(MainActivity.this::startVoicePromptNow);
        }

        @JavascriptInterface
        public void acknowledgeWake() {
            runOnUiThread(() -> {
                speakResponse("জি স্যার, বলুন");
            });
        }

        @JavascriptInterface
        public void showCommandTranscript(String text) {
            runOnUiThread(() -> FloatingReactorService.showRecognizedText(text));
        }

        @JavascriptInterface
        public void showVoiceStatus(String status) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, status, Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public void stopVoiceRecognition() {
            runOnUiThread(() -> {
                FloatingReactorService.stopListening();
                stopService(new Intent(MainActivity.this, PhoneConversationService.class));
            });
        }

        @JavascriptInterface
        public void openYouTubeResult(String query, String videoId) {
            runOnUiThread(() -> {
                if (query == null || query.trim().isEmpty()) return;
                Intent intent;
                if (videoId != null && videoId.matches("[A-Za-z0-9_-]{11}")) {
                    intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + videoId));
                } else {
                    intent = new Intent(Intent.ACTION_SEARCH);
                    intent.putExtra(SearchManager.QUERY, query);
                }
                intent.setPackage("com.google.android.youtube");
                boolean needsFirstResult = videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}");
                if (needsFirstResult && !JarvisAccessibilityService.playFirstYouTubeResult(query)) {
                    Toast.makeText(MainActivity.this, "প্রথম ভিডিও বাছতে Accessibility চালু করুন অথবা নিজে বেছে নিন", Toast.LENGTH_LONG).show();
                }
                try {
                    startActivity(intent);
                } catch (Exception ex) {
                    JarvisAccessibilityService.cancelYouTubeAction();
                    Uri fallback = Uri.parse("https://www.youtube.com/results").buildUpon()
                        .appendQueryParameter("search_query", query).build();
                    try { startActivity(new Intent(Intent.ACTION_VIEW, fallback)); }
                    catch (Exception ignored) {
                        Toast.makeText(MainActivity.this, "YouTube খোলা যায়নি", Toast.LENGTH_LONG).show();
                    }
                }
            });
        }

        @JavascriptInterface
        public void searchYouTube(String query) {
            runOnUiThread(() -> {
                if (query == null || query.trim().isEmpty()) return;
                JarvisAccessibilityService.cancelYouTubeAction();
                Intent intent = new Intent(Intent.ACTION_SEARCH);
                intent.setPackage("com.google.android.youtube");
                intent.putExtra(SearchManager.QUERY, query);
                try { startActivity(intent); }
                catch (Exception ex) {
                    Uri fallback = Uri.parse("https://www.youtube.com/results").buildUpon()
                        .appendQueryParameter("search_query", query).build();
                    try { startActivity(new Intent(Intent.ACTION_VIEW, fallback)); }
                    catch (Exception ignored) { Toast.makeText(MainActivity.this, "YouTube সার্চ খোলা যায়নি", Toast.LENGTH_LONG).show(); }
                }
            });
        }

        @JavascriptInterface
        public void playVisibleYouTubeResult(int position) {
            runOnUiThread(() -> {
                reportAction(JarvisAccessibilityService.playVisibleYouTubeResult(position));
            });
        }

        /** Launch only fixed packages from an explicit social-app command. */
        @JavascriptInterface
        public void openSocialApp(String app) {
            runOnUiThread(() -> {
                String[] packages;
                String label;
                if ("facebook".equals(app)) { packages = new String[]{"com.facebook.katana", "com.facebook.lite"}; label = "Facebook"; }
                else if ("youtube".equals(app)) { packages = new String[]{"com.google.android.youtube"}; label = "YouTube"; }
                else return;
                for (String pkg : packages) {
                    Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (launch == null) continue;
                    try {
                        startActivity(launch);
                        reportAction(label + " খোলার অনুরোধ পাঠিয়েছি।");
                        return;
                    } catch (RuntimeException ignored) { }
                }
                reportAction(label + " অ্যাপ খুঁজে পাওয়া যায়নি বা খোলা যায়নি।");
            });
        }

        @JavascriptInterface
        public void openFacebookMessages(boolean explicitMessenger) {
            runOnUiThread(() -> {
                if (JarvisAccessibilityService.isFacebookVisible()) {
                    reportAction(JarvisAccessibilityService.openFacebookMessages());
                    return;
                }
                if (explicitMessenger) {
                    Intent launch = getPackageManager().getLaunchIntentForPackage("com.facebook.orca");
                    if (launch != null) {
                        try { startActivity(launch); reportAction("Messenger খোলার অনুরোধ পাঠিয়েছি।"); return; }
                        catch (RuntimeException ignored) { }
                    }
                    reportAction("Messenger অ্যাপ খুঁজে পাওয়া যায়নি বা খোলা যায়নি।");
                } else {
                    reportAction(JarvisAccessibilityService.isConnected()
                        ? "আগে Facebook খুলে মেসেজ অপশন খুলতে বলুন।"
                        : "Facebook-এর মেসেজ অপশন খুলতে আগে নিওর Accessibility চালু করুন।");
                }
            });
        }

        @JavascriptInterface
        public void openFacebookSection(String section) {
            runOnUiThread(() -> reportAction(JarvisAccessibilityService.openFacebookSection(section)));
        }

        @JavascriptInterface
        public boolean isAccessibilityConnected() { return JarvisAccessibilityService.isConnected(); }

        @JavascriptInterface
        public void playFirstVisibleYouTube() {
            runOnUiThread(() -> {
                if (!JarvisAccessibilityService.playFirstYouTubeResult("")) {
                    Toast.makeText(MainActivity.this, "প্রথম ভিডিও বাছতে আগে জারভিস Accessibility চালু করুন", Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public void openAccessibilitySettings() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch (Exception e) { Toast.makeText(MainActivity.this, "ফোনের Accessibility সেটিংস খুলুন", Toast.LENGTH_LONG).show(); }
            });
        }

        @JavascriptInterface
        public void enableFloatingOverlay() {
            runOnUiThread(() -> {
                getSharedPreferences("neo_wake_settings", MODE_PRIVATE).edit().putBoolean("overlay_removed", false).apply();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(MainActivity.this)) {
                    requestOverlayPermission(false);
                } else {
                    startService(new Intent(MainActivity.this, FloatingReactorService.class));
                }
            });
        }

        @JavascriptInterface
        public void startWatchingScreen() {
            JarvisAccessibilityService.watchingUserScreen = true;
            JarvisAccessibilityService.lastObservedPkg = "";
            JarvisAccessibilityService.lastObservedQuery = "";
        }

        @JavascriptInterface
        public void stopWatchingScreen() {
            JarvisAccessibilityService.watchingUserScreen = false;
        }

        @JavascriptInterface
        public void openApp(String packageName, String fallbackUrl) {
            runOnUiThread(() -> {
                try {
                    if (packageName != null && !packageName.isEmpty()) {
                        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
                        if (launch != null) {
                            startActivity(launch);
                            return;
                        }
                    }
                    if (fallbackUrl != null && !fallbackUrl.isEmpty()) {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)));
                    }
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void sendWhatsApp(String phone, String message) {
            runOnUiThread(() -> {
                try {
                    // Prepare the message, but never press Send without user confirmation.
                    JarvisAccessibilityService.pendingWhatsAppAutoSend = false;
                    if (phone != null && !phone.trim().isEmpty()) {
                        String url = "https://api.whatsapp.com/send?phone=" + Uri.encode(phone) + "&text=" + Uri.encode(message);
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        i.setPackage("com.whatsapp");
                        startActivity(i);
                    } else {
                        Intent sendIntent = new Intent(Intent.ACTION_SEND);
                        sendIntent.setType("text/plain");
                        sendIntent.putExtra(Intent.EXTRA_TEXT, message);
                        sendIntent.setPackage("com.whatsapp");
                        startActivity(sendIntent);
                    }
                } catch (Exception e) {
                    JarvisAccessibilityService.pendingWhatsAppAutoSend = false;
                    String webWa = "https://wa.me/" + (phone != null ? phone : "") + "?text=" + Uri.encode(message);
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webWa)));
                }
            });
        }

        @JavascriptInterface
        public void playYouTube(String query) {
            runOnUiThread(() -> {
                try {
                    Intent intent = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
                    intent.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
                    intent.putExtra(SearchManager.QUERY, query);
                    intent.setPackage("com.google.android.youtube");
                    startActivity(intent);
                } catch (Exception e) {
                    Uri yt = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query));
                    startActivity(new Intent(Intent.ACTION_VIEW, yt));
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                deliverVoice(matches.get(0));
            }
        } else if (requestCode == REQ_OVERLAY_PERM) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
                Intent service = new Intent(this, FloatingReactorService.class);
                startService(service);
                if (listenAfterOverlayPermission) {
                    phoneStartPending = true;
                    maybeStartPhoneConversation();
                }
            } else {
                Toast.makeText(this, "ওভারলে অনুমতি দেওয়া হয়নি", Toast.LENGTH_SHORT).show();
            }
            listenAfterOverlayPermission = false;
        }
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
        if (activeInstance == this) {
            activeInstance = null;
            stopService(new Intent(this, WakeWordService.class));
            stopService(new Intent(this, PhoneConversationService.class));
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
