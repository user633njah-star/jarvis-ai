package com.jarvis.banglaai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;

/** Holds a visible microphone foreground notification during the opt-in phone session. */
public class PhoneConversationService extends Service {
    private static final String STOP = "com.jarvis.banglaai.STOP_PHONE_CONVERSATION";
    private static volatile boolean running;
    public static boolean isRunning() { return running; }

    @Override public void onCreate() {
        super.onCreate();
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel("neo_phone_conversation", "নিও কথোপকথন", NotificationManager.IMPORTANCE_LOW);
                channel.setSound(null, null);
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
            }
            PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, PhoneConversationService.class).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new NotificationCompat.Builder(this, "neo_phone_conversation")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("নিও কথোপকথন চালু")
                .setContentText("মাইক্রোফোন ব্যবহৃত হচ্ছে • বন্ধ করতে চাপুন")
                .setContentIntent(open).setOngoing(true).setSilent(true).addAction(0, "বন্ধ করুন", stop).build();
            if (Build.VERSION.SDK_INT >= 34) startForeground(710, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(710, notification);
            running = true;
        } catch (RuntimeException e) {
            running = false;
            Toast.makeText(this, "কথোপকথন শুরু হয়নি। অ্যাপ খুলে আবার চেষ্টা করুন।", Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (running && !FloatingReactorService.startListening()) {
            Toast.makeText(this, "নিওর ভাসমান বল চালু করে আবার চেষ্টা করুন।", Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() {
        running = false;
        FloatingReactorService.stopListening();
        MainActivity.voiceSessionEnded();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
