package com.jarvis.banglaai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import org.json.JSONArray;
import org.json.JSONObject;

/** Opt-in client for a user-hosted Hugging Face speech-to-speech Realtime server. */
public class LiveConversationService extends Service {
    private static final String CHANNEL = "neo_live_call";
    private static final String ACTION_STOP = "com.jarvis.banglaai.STOP_LIVE_CALL";
    private static volatile LiveConversationService instance;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final BlockingQueue<byte[]> output = new ArrayBlockingQueue<>(160);
    private final Object audioLock = new Object();
    private volatile boolean active;
    private volatile boolean ready;
    private volatile boolean acceptAudio = true;
    private AudioRecord recorder;
    private AudioTrack player;
    private AcousticEchoCanceler echoCanceler;
    private OkHttpClient client;
    private WebSocket socket;
    private String lastTranscript = "";
    private long transcriptAt;
    private boolean usedAction;
    private boolean pendingToolResult;
    private String lastCallId = "";
    private String finalMessage = "লাইভ কল বন্ধ।";

    public static boolean isRunning() { return instance != null && instance.active; }

    public static boolean isAllowedEndpoint(String value) { return LiveEndpointPolicy.allows(value); }

    @Override public void onCreate() {
        super.onCreate();
        try {
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(CHANNEL, "নিও লাইভ কল", NotificationManager.IMPORTANCE_LOW);
                channel.setSound(null, null);
                manager.createNotificationChannel(channel);
            }
            PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, LiveConversationService.class).setAction(ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("নিও লাইভ কল চলছে")
                .setContentText("মাইক্রোফোন চালু • বন্ধ করতে চাপুন")
                .setContentIntent(open).setOngoing(true).setSilent(true).addAction(0, "বন্ধ করুন", stop).build();
            if (Build.VERSION.SDK_INT >= 34) startForeground(709, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(709, notification);
            active = true;
            instance = this;
        } catch (RuntimeException e) {
            MainActivity.notifyLiveState(false, "মাইক্রোফোন সার্ভিস চালু করা যায়নি।");
            stopSelf();
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (!active || socket != null) return START_NOT_STICKY;
        String endpoint = intent.getStringExtra("endpoint");
        if (!isAllowedEndpoint(endpoint)) { fail("লাইভ সার্ভারের ঠিকানা সঠিক নয়।"); return START_NOT_STICKY; }
        MainActivity.notifyLiveState(true, "সার্ভারের সঙ্গে সংযোগ হচ্ছে…");
        try {
            client = new OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build();
            socket = client.newWebSocket(new Request.Builder().url(endpoint).build(), new WebSocketListener() {
                @Override public void onOpen(WebSocket ws, Response response) {
                    if (!active) { ws.close(1000, "stopped"); return; }
                    try { ws.send(buildSetup().toString()); }
                    catch (Exception e) { fail("লাইভ সেশনের সেটিংস পাঠানো যায়নি।"); }
                }
                @Override public void onMessage(WebSocket ws, String text) {
                    if (!active || text.length() > 1000000) return;
                    try { handleEvent(new JSONObject(text)); }
                    catch (Exception e) { fail("সার্ভারের অডিও বার্তা পড়া যায়নি।"); }
                }
                @Override public void onFailure(WebSocket ws, Throwable t, Response response) { fail("লাইভ সার্ভারের সংযোগ বিচ্ছিন্ন। ঠিকানা ও সার্ভার পরীক্ষা করে আবার শুরু করুন।"); }
                @Override public void onClosed(WebSocket ws, int code, String reason) { fail("লাইভ সংযোগ বন্ধ হয়েছে। আবার শুরু করুন।"); }
            });
            main.postDelayed(() -> { if (active && !ready) fail("লাইভ সার্ভার সাড়া দেয়নি। ঠিকানা ও সার্ভার পরীক্ষা করুন।"); }, 20000);
        } catch (RuntimeException e) { fail("লাইভ সার্ভারে সংযোগ করা যায়নি।"); }
        return START_NOT_STICKY;
    }

    private JSONObject buildSetup() throws Exception {
        // Local HF server uses 16 kHz PCM for both streams when formats are omitted.
        JSONObject audio = new JSONObject().put("input", new JSONObject().put("turn_detection", new JSONObject().put("type", "server_vad").put("interrupt_response", true)))
            .put("output", new JSONObject());
        JSONObject props = new JSONObject()
            .put("action", new JSONObject().put("type", "string").put("enum", new JSONArray().put("open_app").put("scroll_down").put("scroll_up").put("click_button").put("read_screen").put("read_buttons").put("read_songs")))
            .put("target", new JSONObject().put("type", "string"));
        JSONObject params = new JSONObject().put("type", "object").put("properties", props).put("required", new JSONArray().put("action").put("target"));
        JSONObject tool = new JSONObject().put("type", "function").put("name", "phone_action")
            .put("description", "Only on the user's explicit request, operate the Android phone. For open_app or click_button supply exact target; for other actions use empty target. One action per request; wait for result before stating success.")
            .put("parameters", params);
        JSONObject session = new JSONObject().put("type", "realtime").put("audio", audio).put("tools", new JSONArray().put(tool)).put("tool_choice", "auto")
            .put("instructions", "You are Neo, a helpful personal assistant. Reply in the user's language, usually Bengali. Be concise. Never pretend an action succeeded. Only use phone_action for an explicit user request; never perform purchases, payments, deletion, sending messages or sensitive actions. If an action result says unavailable, explain that honestly.");
        return new JSONObject().put("type", "session.update").put("session", session);
    }

    private void handleEvent(JSONObject event) throws Exception {
        String type = event.optString("type");
        if ("session.updated".equals(type) && !ready) {
            ready = true;
            startAudio();
        } else if ("input_audio_buffer.speech_started".equals(type)) {
            acceptAudio = false;
            output.clear();
            synchronized (audioLock) {
                if (player != null) { try { player.pause(); player.flush(); player.play(); } catch (IllegalStateException ignored) { } }
            }
        } else if ("conversation.item.input_audio_transcription.completed".equals(type)) {
            final String transcript = event.optString("transcript", "").trim();
            main.post(() -> { if (active) { lastTranscript = transcript.toLowerCase(Locale.ROOT); transcriptAt = SystemClock.uptimeMillis(); usedAction = false; } });
        } else if ("response.created".equals(type)) {
            acceptAudio = true;
        } else if ("response.output_audio.delta".equals(type) || "response.audio.delta".equals(type)) {
            if (!acceptAudio) return;
            byte[] bytes = Base64.decode(event.optString("delta"), Base64.DEFAULT);
            if (bytes.length > 0 && !output.offer(bytes)) fail("অডিও প্লেব্যাক ধীর হয়েছে। আবার শুরু করুন।");
        } else if ("response.function_call_arguments.done".equals(type)) {
            String name = event.optString("name"), args = event.optString("arguments"), id = event.optString("call_id");
            main.post(() -> executeTool(name, args, id));
        } else if ("response.done".equals(type)) {
            main.post(() -> {
                if (active && pendingToolResult) {
                    pendingToolResult = false;
                    try { send(new JSONObject().put("type", "response.create")); }
                    catch (Exception ignored) { fail("লাইভ নির্দেশের উত্তর পাঠানো যায়নি।"); }
                }
            });
        } else if ("error".equals(type)) {
            // Do not display/log server error bodies: they can contain sensitive data.
            fail("লাইভ সার্ভার সেশন গ্রহণ করেনি। সেটিংস ও সার্ভার পরীক্ষা করুন।");
        }
    }

    private void startAudio() {
        new Thread(() -> {
            try {
                int inSize = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int outSize = AudioTrack.getMinBufferSize(16000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (inSize <= 0 || outSize <= 0) throw new IllegalStateException("audio format");
                AudioRecord input = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(inSize * 2, 4096));
                AudioTrack track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(Math.max(outSize * 2, 8192)).setTransferMode(AudioTrack.MODE_STREAM).build();
                synchronized (audioLock) {
                    if (!active) { input.release(); track.release(); return; }
                    recorder = input; player = track;
                    if (input.getState() != AudioRecord.STATE_INITIALIZED || track.getState() != AudioTrack.STATE_INITIALIZED) throw new IllegalStateException("audio device");
                    if (AcousticEchoCanceler.isAvailable()) {
                        echoCanceler = AcousticEchoCanceler.create(input.getAudioSessionId());
                        if (echoCanceler != null) echoCanceler.setEnabled(true);
                    }
                    track.play(); input.startRecording();
                }
                if (input.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("recording");
                MainActivity.notifyLiveState(true, "লাইভ কল চালু। কথা বলুন; বন্ধ করতে নোটিফিকেশন ব্যবহার করুন।");
                new Thread(this::playAudio, "neo-live-playback").start();
                byte[] buffer = new byte[2048];
                while (active && ready) {
                    int n = input.read(buffer, 0, buffer.length);
                    if (n < 0) throw new IllegalStateException("mic read");
                    if (n == 0) continue;
                    WebSocket ws = socket;
                    if (ws == null || ws.queueSize() > 1048576) throw new IllegalStateException("network backlog");
                    JSONObject packet = new JSONObject().put("type", "input_audio_buffer.append").put("audio", Base64.encodeToString(buffer, 0, n, Base64.NO_WRAP));
                    if (!ws.send(packet.toString())) throw new IllegalStateException("connection closed");
                }
            } catch (Exception e) { if (active) fail("লাইভ অডিও চালু রাখা যায়নি। মাইক্রোফোন ও সংযোগ পরীক্ষা করুন।"); }
        }, "neo-live-microphone").start();
    }

    private void playAudio() {
        while (active) {
            try {
                byte[] bytes = output.poll(500, TimeUnit.MILLISECONDS);
                if (bytes == null) continue;
                synchronized (audioLock) {
                    if (player != null && active) player.write(bytes, 0, bytes.length, AudioTrack.WRITE_BLOCKING);
                }
            } catch (Exception e) { if (active) fail("লাইভ অডিও বাজানো যায়নি।"); return; }
        }
    }

    private void send(JSONObject event) { if (active && socket != null) socket.send(event.toString()); }

    private void executeTool(String name, String arguments, String callId) {
        if (!active || callId.isEmpty() || callId.equals(lastCallId)) return;
        lastCallId = callId;
        String result = "Action denied: only explicit, supported user commands can be performed.";
        try {
            JSONObject args = new JSONObject(arguments);
            String action = args.optString("action", "");
            String target = args.optString("target", "").trim();
            if ("phone_action".equals(name) && !usedAction && SystemClock.uptimeMillis() - transcriptAt < 30000 && !lastTranscript.isEmpty()) {
                result = doAuthorizedAction(action, target);
                usedAction = true;
            }
            JSONObject item = new JSONObject().put("type", "function_call_output").put("call_id", callId).put("output", result);
            send(new JSONObject().put("type", "conversation.item.create").put("item", item));
            pendingToolResult = true;
        } catch (Exception ignored) { fail("লাইভ নির্দেশের উত্তর পাঠানো যায়নি।"); }
    }

    private String doAuthorizedAction(String action, String target) {
        String t = lastTranscript;
        if ("scroll_down".equals(action) && t.matches(".*(স্ক্রল|scroll|स्क्रॉल).*" ) && t.matches(".*(নিচে|নিচের|down|नीचे).*")) return JarvisAccessibilityService.scrollVisibleScreen(true);
        if ("scroll_up".equals(action) && t.matches(".*(স্ক্রল|scroll|स्क्रॉल).*" ) && t.matches(".*(উপরে|উপরের|up|ऊपर).*")) return JarvisAccessibilityService.scrollVisibleScreen(false);
        if ("click_button".equals(action) && !target.isEmpty() && t.contains(target.toLowerCase(Locale.ROOT)) && t.matches(".*(বাটন|বোতাম|button|बटन).*" ) && t.matches(".*(ক্লিক|চাপ|click|press|tap|दबा).*")) return JarvisAccessibilityService.clickVisibleButton(target);
        if (action.startsWith("read_") && t.matches(".*(স্ক্রিন|স্ক্রীন|screen|स्क्रीन|पर्दे).*" ) && t.matches(".*(পড়|পড়|শোনাও|বলো|বলুন|বলে|বল|read|tell|list|what|पढ़|बताओ).*")) {
            if ("read_buttons".equals(action) && t.matches(".*(বাটন|বোতাম|button|बटन).*")) return JarvisAccessibilityService.describeScreen("buttons");
            if ("read_songs".equals(action) && t.matches(".*(গান|ভিডিও|song|video|गाना|गीत|वीडियो).*")) return JarvisAccessibilityService.describeScreen("songs");
            if ("read_screen".equals(action)) return JarvisAccessibilityService.describeScreen("text");
        }
        if ("open_app".equals(action) && t.matches(".*(খোল|ওপেন|চালু|open|launch|खोल).*")) {
            String[][] apps = {{"youtube", "ইউটিউব", "com.google.android.youtube"}, {"whatsapp", "হোয়াটসঅ্যাপ", "com.whatsapp"}, {"facebook", "ফেসবুক", "com.facebook.katana"}, {"chrome", "ক্রোম", "com.android.chrome"}};
            String lowerTarget = target.toLowerCase(Locale.ROOT);
            for (String[] app : apps) {
                if ((lowerTarget.equals(app[0]) || lowerTarget.equals(app[1])) && (t.contains(app[0]) || t.contains(app[1]))) {
                    Intent launch = getPackageManager().getLaunchIntentForPackage(app[2]);
                    if (launch == null) return "অ্যাপটি খুঁজে পাওয়া যায়নি।";
                    try { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(launch); return "অ্যাপটি খোলার অনুরোধ পাঠানো হয়েছে।"; }
                    catch (RuntimeException error) { return "অ্যাপটি খোলা যায়নি।"; }
                }
            }
        }
        return "নির্দেশটি নিরাপদভাবে বা নিশ্চিতভাবে মেলেনি; আরও স্পষ্টভাবে বলুন।";
    }

    private void fail(String message) {
        main.post(() -> {
            if (!active) return;
            finalMessage = message;
            MainActivity.notifyLiveState(false, message);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            stopSelf();
        });
    }

    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        active = false; ready = false;
        if (instance == this) instance = null;
        output.clear();
        WebSocket ws = socket; socket = null;
        if (ws != null) ws.cancel();
        synchronized (audioLock) {
            if (recorder != null) { try { recorder.stop(); } catch (Exception ignored) { } recorder.release(); recorder = null; }
            if (echoCanceler != null) { echoCanceler.release(); echoCanceler = null; }
            if (player != null) { try { player.pause(); player.flush(); player.stop(); } catch (Exception ignored) { } player.release(); player = null; }
        }
        if (client != null) { client.dispatcher().executorService().shutdown(); client.connectionPool().evictAll(); }
        MainActivity.notifyLiveState(false, finalMessage);
        super.onDestroy();
    }
}
