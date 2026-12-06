package com.jarvis.banglaai;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

public class FloatingReactorService extends Service {

    private WindowManager windowManager;
    private FrameLayout bubbleContainer;
    private ObjectAnimator bobAnimator;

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

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        bubbleContainer = new FrameLayout(this);
        int sizePx = Math.round(68 * getResources().getDisplayMetrics().density);

        GradientDrawable orbBg = new GradientDrawable();
        orbBg.setShape(GradientDrawable.OVAL);
        orbBg.setColors(new int[]{Color.parseColor("#00E5FF"), Color.parseColor("#061838")});
        orbBg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        orbBg.setGradientRadius(sizePx * 0.6f);
        orbBg.setStroke(Math.round(2.5f * getResources().getDisplayMetrics().density), Color.parseColor("#00F0FF"));

        TextView coreText = new TextView(this);
        coreText.setText("⚡");
        coreText.setTextSize(22);
        coreText.setGravity(Gravity.CENTER);
        coreText.setBackground(orbBg);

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
                            Intent openVoice = new Intent(FloatingReactorService.this, MainActivity.class);
                            openVoice.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            openVoice.putExtra("AUTO_LISTEN", true);
                            startActivity(openVoice);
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
        super.onDestroy();
        if (bobAnimator != null) bobAnimator.cancel();
        if (bubbleContainer != null && windowManager != null) {
            windowManager.removeView(bubbleContainer);
        }
    }
}
