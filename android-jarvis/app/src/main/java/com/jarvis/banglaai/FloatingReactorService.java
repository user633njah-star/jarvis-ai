package com.jarvis.banglaai;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Service;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Toast;
import java.util.ArrayList;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

public class FloatingReactorService extends Service {

    public static final String ACTION_START_LISTENING = "com.jarvis.banglaai.START_LISTENING";
    private WindowManager windowManager;
    private FrameLayout bubbleContainer;
    private ValueAnimator bobAnimator;
    private ImageView coreText;
    private TextView transcriptView;
    private TextView removeTarget;
    private boolean removeTargetVisible;
    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams transcriptParams;
    private final Runnable hideTranscript = () -> {
        if (transcriptView != null) {
            transcriptView.setVisibility(View.GONE);
            transcriptView.setText("");
        }
    };
    private boolean pausedForReply;
    private SpeechRecognizer recognizer;
    private boolean listening;
    private long processingGeneration;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static volatile FloatingReactorService instance;
    private static volatile String recognitionLanguage = "bn-BD";

    public static void setRecognitionLanguage(String language) {
        if ("bn-BD".equals(language) || "en-US".equals(language) || "hi-IN".equals(language)) recognitionLanguage = language;
    }

    public static String getRecognitionLanguage() { return recognitionLanguage; }

    public static boolean isOverlayVisible() { return instance != null; }

    public static boolean startListening() {
        if (instance == null) return false;
        if (instance.listening) return true;
        instance.beginListening();
        return instance.listening;
    }

    public static void stopListening() {
        if (instance != null && instance.listening) instance.finishListening(false);
    }

    public static void commandFinished() {
        if (instance != null && instance.listening && instance.pausedForReply) {
            instance.pausedForReply = false;
            instance.handler.postDelayed(instance::listenNext, 400);
        }
    }

    private void requestStartOrStop() {
        if (PhoneConversationService.isRunning()) {
            stopService(new Intent(this, PhoneConversationService.class));
            return;
        }
        if (LiveConversationService.isRunning()) {
            Toast.makeText(this, "অন্য লাইভ কলটি আগে নোটিফিকেশন থেকে বন্ধ করুন।", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("AUTO_LISTEN", true);
            startActivity(open);
        } catch (RuntimeException e) {
            Toast.makeText(this, "নিও অ্যাপ খুলে মাইক্রোফোন চাপুন।", Toast.LENGTH_LONG).show();
        }
    }

    public static void showRecognizedText(String text) {
        if (instance != null && instance.listening) instance.showTranscript(text);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showTranscript(String text) {
        if (text == null || text.trim().isEmpty() || windowManager == null || bubbleParams == null) return;
        try {
            if (transcriptView == null) {
                transcriptView = new TextView(this);
                transcriptView.setTextSize(13);
                transcriptView.setTextColor(Color.WHITE);
                transcriptView.setMaxLines(2);
                transcriptView.setEllipsize(TextUtils.TruncateAt.END);
                transcriptView.setPadding(dp(11), dp(7), dp(11), dp(7));
                transcriptView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                GradientDrawable background = new GradientDrawable();
                background.setColor(Color.rgb(5, 20, 35));
                background.setCornerRadius(dp(12));
                background.setStroke(dp(1), Color.rgb(0, 208, 230));
                transcriptView.setBackground(background);
                int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
                int width = Math.min(dp(230), Math.max(dp(100), getResources().getDisplayMetrics().widthPixels - dp(20)));
                transcriptParams = new WindowManager.LayoutParams(width, WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
                transcriptParams.gravity = Gravity.TOP | Gravity.START;
                // Keep the non-interactive overlay below Android's obscuring-opacity limit.
                transcriptParams.alpha = 0.75f;
                transcriptView.setVisibility(View.GONE);
                windowManager.addView(transcriptView, transcriptParams);
            }
            transcriptView.setText("শুনেছি: " + text.trim());
            transcriptView.setVisibility(View.VISIBLE);
            positionTranscript();
            handler.removeCallbacks(hideTranscript);
            handler.postDelayed(hideTranscript, 4000);
        } catch (Exception e) {
            // A revoked overlay permission must not stop voice handling or leak a window.
            if (transcriptView != null && transcriptView.isAttachedToWindow()) {
                try { windowManager.removeView(transcriptView); } catch (Exception ignored) { }
            }
            transcriptView = null;
            transcriptParams = null;
        }
    }

    private void positionTranscript() {
        if (transcriptView == null || transcriptParams == null || bubbleParams == null) return;
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int gap = dp(8);
        int right = bubbleParams.x + bubbleParams.width + gap;
        int left = bubbleParams.x - transcriptParams.width - gap;
        int x = right + transcriptParams.width <= screenWidth ? right : left;
        transcriptParams.x = Math.max(0, Math.min(x, Math.max(0, screenWidth - transcriptParams.width)));
        transcriptParams.y = Math.max(0, Math.min(bubbleParams.y, Math.max(0, screenHeight - dp(80))));
        try { windowManager.updateViewLayout(transcriptView, transcriptParams); }
        catch (IllegalArgumentException ignored) { }
    }

    private void showRemoveTarget(boolean visible) {
        if (windowManager == null) return;
        if (visible && removeTarget == null) {
            removeTarget = new TextView(this);
            removeTarget.setText("✕");
            removeTarget.setTextSize(32);
            removeTarget.setTextColor(Color.WHITE);
            removeTarget.setGravity(Gravity.CENTER);
            removeTarget.setContentDescription("ভাসমান নিও সরান");
            GradientDrawable circle = new GradientDrawable();
            circle.setColor(Color.rgb(103, 134, 166));
            circle.setShape(GradientDrawable.OVAL);
            removeTarget.setBackground(circle);
            int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
            WindowManager.LayoutParams targetParams = new WindowManager.LayoutParams(dp(72), dp(72), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
            targetParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            targetParams.y = dp(48);
            targetParams.alpha = 0.75f;
            try { windowManager.addView(removeTarget, targetParams); }
            catch (RuntimeException e) { removeTarget = null; return; }
        }
        if (removeTarget != null) removeTarget.setVisibility(visible ? View.VISIBLE : View.GONE);
        removeTargetVisible = visible && removeTarget != null;
    }

    private boolean isOverRemoveTarget(float rawX, float rawY) {
        if (!removeTargetVisible || removeTarget == null) return false;
        int[] location = new int[2];
        removeTarget.getLocationOnScreen(location);
        float centerX = location[0] + removeTarget.getWidth() / 2f;
        float centerY = location[1] + removeTarget.getHeight() / 2f;
        float dx = rawX - centerX, dy = rawY - centerY;
        return dx * dx + dy * dy <= dp(60) * dp(60);
    }

    public static boolean pauseForReply() {
        if (instance == null || !instance.listening || instance.recognizer == null) return false;
        instance.pausedForReply = true;
        instance.recognizer.cancel();
        return true;
    }

    public static void resumeAfterReply() {
        if (instance == null || !instance.listening || !instance.pausedForReply) return;
        instance.pausedForReply = false;
        instance.handler.postDelayed(instance::listenNext, 350);
    }

    private void beginListening() {
        if (!PhoneConversationService.isRunning()) return;
        if (LiveConversationService.isRunning()) {
            Toast.makeText(this, "লাইভ কথোপকথন চলছে। নোটিফিকেশন থেকে বন্ধ করুন।", Toast.LENGTH_SHORT).show();
            return;
        }
        if (listening) { finishListening(true); return; }
        if (!MainActivity.isVoiceReady()) {
            Toast.makeText(this, "প্রথমে জারভিস অ্যাপ খুলুন", Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "জারভিস অ্যাপে মাইক্রোফোন অনুমতি দিন", Toast.LENGTH_LONG).show();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "এই ফোনে ভয়েস শনাক্তকারী পাওয়া যায়নি", Toast.LENGTH_LONG).show();
            return;
        }
        WakeWordService.pauseForCommand();
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle params) { }
                public void onBeginningOfSpeech() { }
                public void onRmsChanged(float rmsdB) { }
                public void onBufferReceived(byte[] buffer) { }
                public void onEndOfSpeech() { }
                public void onPartialResults(Bundle partialResults) { }
                public void onEvent(int eventType, Bundle params) { }
                public void onResults(Bundle results) {
                    if (!listening || pausedForReply) return;
                    ArrayList<String> phrases = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (phrases != null && !phrases.isEmpty()) {
                        pausedForReply = true;
                        long generation = ++processingGeneration;
                        MainActivity.deliverVoice(phrases.get(0));
                        handler.postDelayed(() -> {
                            if (listening && pausedForReply && generation == processingGeneration) {
                                Toast.makeText(FloatingReactorService.this, "উত্তর পাওয়া যায়নি। আবার কল শুরু করুন।", Toast.LENGTH_LONG).show();
                                stopService(new Intent(FloatingReactorService.this, PhoneConversationService.class));
                            }
                        }, 120000);
                    } else scheduleNext();
                }
                public void onError(int error) {
                    if (!listening || pausedForReply) return;
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        scheduleNext();
                    } else {
                        Toast.makeText(FloatingReactorService.this,
                            "ভয়েস শোনা বন্ধ হয়েছে। মাইক্রোফোন ও ইন্টারনেট পরীক্ষা করে আবার ট্যাপ করুন।", Toast.LENGTH_LONG).show();
                        finishListening(true);
                        stopService(new Intent(FloatingReactorService.this, PhoneConversationService.class));
                    }
                }
            });
            listening = true;
            coreText.setContentDescription("নিও শুনছে");
            bobAnimator.cancel();
            coreText.setTranslationY(0f);
            bobAnimator = ValueAnimator.ofFloat(0.85f, 1.0f);
            bobAnimator.addUpdateListener(animation -> {
                float scale = (float) animation.getAnimatedValue();
                coreText.setScaleX(scale);
                coreText.setScaleY(scale);
            });
            bobAnimator.setDuration(600);
            bobAnimator.setRepeatMode(ValueAnimator.REVERSE);
            bobAnimator.setRepeatCount(ValueAnimator.INFINITE);
            bobAnimator.start();
            Toast.makeText(this, "শুনছি। কী করতে হবে বলুন।", Toast.LENGTH_SHORT).show();
            listenNext();
        } catch (Exception ex) {
            Toast.makeText(this, "ভয়েস শুরু করা যায়নি। অ্যাপ খুলে আবার চেষ্টা করুন।", Toast.LENGTH_LONG).show();
            finishListening(true);
            stopService(new Intent(this, PhoneConversationService.class));
        }
    }

    private void scheduleNext() {
        handler.postDelayed(this::listenNext, 500);
    }

    private void listenNext() {
        if (!listening || pausedForReply) return;
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            recognizer.startListening(intent);
        } catch (Exception ex) {
            Toast.makeText(this, "ভয়েস শুরু করা যায়নি", Toast.LENGTH_LONG).show();
            finishListening(true);
            stopService(new Intent(this, PhoneConversationService.class));
        }
    }

    private void finishListening(boolean discard) {
        listening = false;
        pausedForReply = false;
        processingGeneration++;
        if (discard) {
            handler.removeCallbacks(hideTranscript);
            hideTranscript.run();
        }
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        if (coreText != null) { coreText.setContentDescription("নিও স্লিপ মোডে"); coreText.setScaleX(0.75f); coreText.setScaleY(0.75f); }
        if (bobAnimator != null) bobAnimator.cancel();
        if (discard) MainActivity.voiceSessionEnded();
        WakeWordService.resumeAfterCommand();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_START_LISTENING.equals(intent.getAction()) && instance == this) {
            beginListening();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }

        instance = this;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        bubbleContainer = new FrameLayout(this);
        int sizePx = Math.round(68 * getResources().getDisplayMetrics().density);

        coreText = new ImageView(this);
        coreText.setImageResource(R.drawable.floating_reactor);
        coreText.setContentDescription("নিও স্লিপ মোডে");
        coreText.setScaleX(0.75f);
        coreText.setScaleY(0.75f);
        coreText.setScaleType(ImageView.ScaleType.FIT_CENTER);

        bubbleContainer.addView(coreText, new FrameLayout.LayoutParams(sizePx, sizePx));

        // Gentle up-and-down bobbing animation inside container
        bobAnimator = ObjectAnimator.ofFloat(coreText, View.TRANSLATION_Y, -10f, 10f);
        bobAnimator.setDuration(1800);
        bobAnimator.setRepeatMode(ValueAnimator.REVERSE);
        bobAnimator.setRepeatCount(ValueAnimator.INFINITE);
        bobAnimator.start();

        int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
            sizePx,
            sizePx + Math.round(24 * getResources().getDisplayMetrics().density),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        bubbleParams = params;
        params.x = 24;
        params.y = 320;

        bubbleContainer.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean dragged = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        dragged = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - initialTouchX);
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            dragged = true;
                        }
                        if (dragged) showRemoveTarget(event.getRawY() > getResources().getDisplayMetrics().heightPixels * 0.5f);
                        params.x = initialX + dx;
                        params.y = initialY + dy;
                        windowManager.updateViewLayout(bubbleContainer, params);
                        positionTranscript();
                        return true;

                    case MotionEvent.ACTION_UP:
                        boolean remove = dragged && isOverRemoveTarget(event.getRawX(), event.getRawY());
                        showRemoveTarget(false);
                        if (remove) {
                            getSharedPreferences("neo_wake_settings", MODE_PRIVATE).edit().putBoolean("overlay_removed", true).apply();
                            Toast.makeText(FloatingReactorService.this, "রিয়্যাক্টর সরানো হয়েছে। আবার চালু করতে অ্যাপের Android APK ট্যাব খুলুন।", Toast.LENGTH_LONG).show();
                            stopService(new Intent(FloatingReactorService.this, PhoneConversationService.class));
                            stopSelf();
                            return true;
                        }
                        if (!dragged && getSharedPreferences("neo_wake_settings", MODE_PRIVATE).getBoolean("tap", true)) {
                            requestStartOrStop();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        showRemoveTarget(false);
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(bubbleContainer, params);
        MainActivity.notifyOverlayVisible(true);
    }

    @Override
    public void onDestroy() {
        stopService(new Intent(this, WakeWordService.class));
        stopService(new Intent(this, PhoneConversationService.class));
        finishListening(true);
        instance = null;
        MainActivity.notifyOverlayVisible(false);
        super.onDestroy();
        if (bobAnimator != null) bobAnimator.cancel();
        handler.removeCallbacks(hideTranscript);
        if (removeTarget != null && windowManager != null) {
            try { windowManager.removeView(removeTarget); } catch (IllegalArgumentException ignored) { }
            removeTarget = null;
        }
        if (transcriptView != null && windowManager != null) {
            windowManager.removeView(transcriptView);
            transcriptView = null;
        }
        if (bubbleContainer != null && windowManager != null) {
            windowManager.removeView(bubbleContainer);
        }
    }
}
