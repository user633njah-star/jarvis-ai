package com.jarvis.banglaai;

import android.Manifest;
import android.app.SearchManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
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

public class MainActivity extends AppCompatActivity {

    private static final int REQ_VOICE = 501;
    private static final int REQ_MIC_PERM = 502;
    private static final int REQ_OVERLAY_PERM = 503;
    private static MainActivity activeInstance;

    private WebView webView;
    private TextToSpeech tts;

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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
            startService(new Intent(this, FloatingReactorService.class));
        }

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("bn", "BD"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("bn", "IN"));
                }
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
            startVoicePromptNow();
        }
    }

    private void startVoicePromptNow() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "জারভিস শুনছে... কমান্ড দিন বস!");
            startActivityForResult(intent, REQ_VOICE);
        } catch (Exception ignored) {}
    }

    public class JarvisNativeBridge {

        @JavascriptInterface
        public void speak(String text) {
            if (tts != null && text != null) {
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt");
            }
        }

        @JavascriptInterface
        public void startVoiceRecognition() {
            runOnUiThread(MainActivity.this::startVoicePromptNow);
        }

        @JavascriptInterface
        public void enableFloatingOverlay() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(MainActivity.this)) {
                    Intent perm = new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())
                    );
                    startActivityForResult(perm, REQ_OVERLAY_PERM);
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
                    JarvisAccessibilityService.pendingWhatsAppAutoSend = true;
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
                String spoken = matches.get(0).replace("'", "\\'").replace("\n", " ");
                webView.evaluateJavascript("window.onAndroidVoiceResult && window.onAndroidVoiceResult('" + spoken + "');", null);
            }
        } else if (requestCode == REQ_OVERLAY_PERM) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
                startService(new Intent(this, FloatingReactorService.class));
            }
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
        if (activeInstance == this) activeInstance = null;
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
