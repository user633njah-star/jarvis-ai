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
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;

public class FloatingReactorService extends Service {

    public static final String ACTION_START_LISTENING = "com.jarvis.banglaai.START_LISTENING";
    private WindowManager windowManager;
    private FrameLayout bubbleContainer;
    private ValueAnimator bobAnimator;
    private ImageView coreText;
    private boolean pausedForReply;
    private SpeechRecognizer recognizer;
    private boolean listening;
    private long listenDeadline;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static FloatingReactorService instance;

    public static boolean startListening() {
        if (instance == null) return false;
        instance.beginListening();
        return true;
    }

    public static void stopListening() {
        if (instance != null) instance.finishListening(false);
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
                    if (!listening) return;
                    ArrayList<String> phrases = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (phrases != null && !phrases.isEmpty()) MainActivity.deliverVoice(phrases.get(0));
                    scheduleNext();
                }
                public void onError(int error) {
                    if (!listening || pausedForReply) return;
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        scheduleNext();
                    } else {
                        Toast.makeText(FloatingReactorService.this,
                            "ভয়েস শোনা বন্ধ হয়েছে। মাইক্রোফোন ও ইন্টারনেট পরীক্ষা করে আবার ট্যাপ করুন।", Toast.LENGTH_LONG).show();
                        finishListening(true);
                    }
                }
            });
            listening = true;
            listenDeadline = System.currentTimeMillis() + 90000;
            long deadline = listenDeadline;
            handler.postDelayed(() -> {
                if (listening && listenDeadline == deadline) {
                    Toast.makeText(this, "শোনার সময় শেষ; আবার ট্যাপ করুন", Toast.LENGTH_LONG).show();
                    finishListening(true);
                }
            }, 90000);
            coreText.setContentDescription("জারভিস শুনছে");
            bobAnimator.cancel();
            coreText.setTranslationY(0f);
            bobAnimator = ValueAnimator.ofFloat(0.8f, 1.15f);
            bobAnimator.addUpdateListener(animation -> {
                float scale = (float) animation.getAnimatedValue();
                coreText.setScaleX(scale);
                coreText.setScaleY(scale);
            });
            bobAnimator.setDuration(600);
            bobAnimator.setRepeatMode(ValueAnimator.REVERSE);
            bobAnimator.setRepeatCount(ValueAnimator.INFINITE);
            bobAnimator.start();
            Toast.makeText(this, "শুনছি। YouTube কমান্ড বলুন বা তালিকার জন্য বলুন: শোনো", Toast.LENGTH_LONG).show();
            listenNext();
        } catch (Exception ex) {
            Toast.makeText(this, "ভয়েস শুরু করা যায়নি। অ্যাপ খুলে আবার চেষ্টা করুন।", Toast.LENGTH_LONG).show();
            finishListening(true);
        }
    }

    private void scheduleNext() {
        handler.postDelayed(this::listenNext, 500);
    }

    private void listenNext() {
        if (!listening || pausedForReply) return;
        if (System.currentTimeMillis() >= listenDeadline) {
            Toast.makeText(this, "শোনার সময় শেষ; আবার ট্যাপ করুন", Toast.LENGTH_LONG).show();
            finishListening(true);
            return;
        }
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            recognizer.startListening(intent);
        } catch (Exception ex) {
            Toast.makeText(this, "ভয়েস শুরু করা যায়নি", Toast.LENGTH_LONG).show();
            finishListening(true);
        }
    }

    private void finishListening(boolean discard) {
        listening = false;
        pausedForReply = false;
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        if (coreText != null) { coreText.setContentDescription("জারভিস রিয়্যাক্টর"); coreText.setScaleX(1f); coreText.setScaleY(1f); }
        if (bobAnimator != null) bobAnimator.cancel();
        if (discard) MainActivity.voiceSessionEnded();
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
        coreText.setImageResource(R.drawable.jarvis_reactor);
        coreText.setContentDescription("জারভিস রিয়্যাক্টর");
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
                        params.x = initialX + dx;
                        params.y = initialY + dy;
                        windowManager.updateViewLayout(bubbleContainer, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!dragged) {
                            beginListening();
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(bubbleContainer, params);
    }

    @Override
    public void onDestroy() {
        finishListening(true);
        instance = null;
        super.onDestroy();
        if (bobAnimator != null) bobAnimator.cancel();
        if (bubbleContainer != null && windowManager != null) {
            windowManager.removeView(bubbleContainer);
        }
    }
}
