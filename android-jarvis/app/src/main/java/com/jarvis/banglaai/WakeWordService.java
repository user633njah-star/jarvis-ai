package com.jarvis.banglaai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import edu.cmu.pocketsphinx.Hypothesis;
import edu.cmu.pocketsphinx.RecognitionListener;
import edu.cmu.pocketsphinx.SpeechRecognizer;
import edu.cmu.pocketsphinx.SpeechRecognizerSetup;

/** Opt-in, on-device wake phrase spotting. No captured audio is saved or uploaded. */
public class WakeWordService extends Service implements RecognitionListener {
    private static final String CHANNEL = "neo_wake_word";
    private static final int NOTIFICATION_ID = 705;
    public static final String ACTION_STOP = "com.jarvis.banglaai.STOP_WAKE_WORD";
    private static volatile WakeWordService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SpeechRecognizer recognizer;
    private boolean running;
    private boolean spotting;
    private boolean pausedForCommand;
    private long pauseGeneration;

    public static boolean isEnabled() { return instance != null && instance.running; }

    /** Stop local keyword capture before the phone's command recognizer uses the microphone. */
    public static void pauseForCommand() {
        WakeWordService service = instance;
        if (service == null || !service.running) return;
        service.pauseGeneration++;
        service.pausedForCommand = true;
        if (service.recognizer != null && service.spotting) {
            service.spotting = false;
            service.recognizer.cancel();
        }
    }

    public static void resumeAfterCommand() {
        WakeWordService service = instance;
        if (service == null || !service.running || !service.pausedForCommand) return;
        long generation = ++service.pauseGeneration;
        service.handler.postDelayed(() -> {
            if (instance != service || !service.running || !service.pausedForCommand || service.pauseGeneration != generation) return;
            service.pausedForCommand = false;
            service.startSpotting();
        }, 1200);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            Notification notification = createNotification();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (RuntimeException e) {
            MainActivity.notifyWakeWordState(false, "মাইক্রোফোন সার্ভিস শুরু হয়নি। অ্যাপ খুলে অনুমতি পরীক্ষা করুন।");
            stopSelf();
            return;
        }
        running = true;
        instance = this;
        MainActivity.notifyWakeWordState(true, "হে নিও শোনার ব্যবস্থা চালু হচ্ছে।");
        executor.execute(this::loadRecognizer);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) stopSelf();
        return START_NOT_STICKY; // Never restart microphone capture without an explicit user action.
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private Notification createNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "নিও ভয়েস ওয়েক", NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null, null);
            manager.createNotificationChannel(channel);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stopIntent = new Intent(this, WakeWordService.class).setAction(ACTION_STOP);
        PendingIntent stop = PendingIntent.getService(this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("নিও: হে নিও শুনছে")
            .setContentText("মাইক্রোফোন চালু আছে • বন্ধ করতে বাটনে চাপুন")
            .setContentIntent(open).setOngoing(true).setSilent(true)
            .addAction(0, "বন্ধ করুন", stop).build();
    }

    private void copyResource(int resource, File target) throws Exception {
        try (InputStream input = getResources().openRawResource(resource);
             FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int size;
            while ((size = input.read(buffer)) != -1) output.write(buffer, 0, size);
        }
    }

    private void loadRecognizer() {
        SpeechRecognizer local = null;
        try {
            File directory = new File(getFilesDir(), "neo-wake-model-v1");
            if (!directory.exists() && !directory.mkdirs()) throw new IllegalStateException("model directory");
            int[] resources = {R.raw.neo_featparams, R.raw.neo_mdef, R.raw.neo_means, R.raw.neo_noisedict,
                R.raw.neo_sendump, R.raw.neo_transition_matrices, R.raw.neo_variances, R.raw.neo_keywords};
            String[] names = {"feat.params", "mdef", "means", "noisedict", "sendump", "transition_matrices", "variances", "keywords.dict"};
            for (int i = 0; i < resources.length; i++) {
                File target = new File(directory, names[i]);
                if (!target.exists() || target.length() == 0) copyResource(resources[i], target);
            }
            local = SpeechRecognizerSetup.defaultSetup()
                .setAcousticModel(directory)
                .setDictionary(new File(directory, "keywords.dict"))
                .setKeywordThreshold(1e-40f)
                .getRecognizer();
            local.addListener(this);
            local.addKeyphraseSearch("neo-wake", "hey neo");
            final SpeechRecognizer ready = local;
            handler.post(() -> {
                if (!running || instance != this) {
                    ready.cancel();
                    ready.shutdown();
                    return;
                }
                recognizer = ready;
                if (!pausedForCommand) startSpotting();
                MainActivity.notifyWakeWordState(true, "হে নিও শোনার ব্যবস্থা চালু।");
            });
        } catch (Throwable error) {
            if (local != null) {
                try { local.cancel(); local.shutdown(); } catch (Exception ignored) { }
            }
            handler.post(() -> {
                if (!running) return;
                MainActivity.notifyWakeWordState(false, "এই ফোনে হে নিও শনাক্তকারী চালু হয়নি। ট্যাপ মোড ব্যবহার করুন।");
                stopSelf();
            });
        }
    }

    private void startSpotting() {
        if (!running || pausedForCommand || spotting || recognizer == null) return;
        try {
            spotting = recognizer.startListening("neo-wake");
            if (!spotting) throw new IllegalStateException("wake recognizer not started");
        } catch (RuntimeException error) {
            MainActivity.notifyWakeWordState(false, "হে নিও শোনা শুরু হয়নি; অ্যাপ খুলে আবার চেষ্টা করুন।");
            stopSelf();
        }
    }

    @Override public void onPartialResult(Hypothesis hypothesis) {
        if (!running || !spotting || hypothesis == null || !"hey neo".equalsIgnoreCase(hypothesis.getHypstr().trim())) return;
        pauseForCommand();
        if (!MainActivity.isVoiceReady() || !FloatingReactorService.startListening()) {
            Toast.makeText(this, "নিও অ্যাপ খুলে ফ্লোটিং আইকন চালু করুন", Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        // The system recognizer is now ready to listen for one command.
        MainActivity.deliverVoice("হে নিও");
    }

    @Override public void onBeginningOfSpeech() { }
    @Override public void onEndOfSpeech() { }
    @Override public void onResult(Hypothesis hypothesis) { }
    @Override public void onTimeout() { }
    @Override public void onError(Exception error) {
        if (!running || pausedForCommand) return;
        MainActivity.notifyWakeWordState(false, "হে নিও শনাক্তকারী বন্ধ হয়েছে। ট্যাপ মোড ব্যবহার করুন।");
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (instance == this) instance = null;
        if (recognizer != null) {
            try { recognizer.cancel(); recognizer.shutdown(); } catch (Exception ignored) { }
            recognizer = null;
        }
        executor.shutdownNow();
        MainActivity.notifyWakeWordState(false, "হে নিও শোনা বন্ধ।");
        super.onDestroy();
    }
}
