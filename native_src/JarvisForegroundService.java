package com.aditya.jarvisultra;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.ContactsContract;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.telecom.TelecomManager;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;

public class JarvisForegroundService extends Service {
    public static volatile String lastHeard = "Say Hey Jarvis anytime...";
    public static volatile String lastReply = "J.A.R.V.I.S. 24/7 Core Online.";
    public static volatile boolean isListening = false;
    public static volatile boolean isSpeaking = false;

    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private Handler mainHandler;
    private BroadcastReceiver unlockReceiver;
    private long awakeUntil = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        mainHandler = new Handler(Looper.getMainLooper());
        startSafeForeground();

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("hi", "IN"));
                tts.setSpeechRate(1.06f);
            }
        });

        unlockReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                    mainHandler.postDelayed(() -> FrontCameraSnapper.snap(context), 600);
                }
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(unlockReceiver, f, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(unlockReceiver, f);
        }
        mainHandler.postDelayed(this::startListen, 1500);
    }

    private void startSafeForeground() {
        String chId = "jarvis_247_core";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(chId, "JARVIS Voice Core", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
        Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
                ? new Notification.Builder(this, chId)
                : new Notification.Builder(this);
        Notification notif = nb.setContentTitle("J.A.R.V.I.S. Active")
                .setContentText("24/7 Listening: Say Hey Jarvis")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
                if (hasPerm(Manifest.permission.RECORD_AUDIO)) t |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                if (hasPerm(Manifest.permission.CAMERA)) t |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                startForeground(1001, notif, t);
            } else {
                startForeground(1001, notif);
            }
        } catch (Throwable e) {
            startForeground(1001, notif);
        }
    }

    private boolean hasPerm(String p) {
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            if (intent.hasExtra("manual_cmd")) {
                awakeUntil = System.currentTimeMillis() + 20000;
                handleCmd(intent.getStringExtra("manual_cmd"), true);
            } else if (intent.hasExtra("speak_text")) {
                speak(intent.getStringExtra("speak_text"));
            } else if (intent.getBooleanExtra("stop_speak", false)) {
                if (tts != null) tts.stop();
                isSpeaking = false;
            } else if (intent.getBooleanExtra("restart_mic", false)) {
                awakeUntil = System.currentTimeMillis() + 20000;
                startListen();
            }
        }
        return START_STICKY;
    }

    private void startListen() {
        mainHandler.post(() -> {
            if (!hasPerm(Manifest.permission.RECORD_AUDIO)) return;
            try {
                if (recognizer != null) { recognizer.destroy(); recognizer = null; }
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
                recognizer.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle p) { isListening = true; }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float v) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() { isListening = false; }
                    @Override public void onPartialResults(Bundle p) {}
                    @Override public void onEvent(int t, Bundle b) {}
                    @Override public void onError(int err) {
                        isListening = false;
                        mainHandler.postDelayed(() -> startListen(), 1200);
                    }
                    @Override public void onResults(Bundle res) {
                        isListening = false;
                        ArrayList<String> list = res.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list != null && !list.isEmpty()) handleCmd(list.get(0), false);
                        mainHandler.postDelayed(() -> startListen(), 900);
                    }
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                recognizer.startListening(i);
            } catch (Throwable e) {
                mainHandler.postDelayed(this::startListen, 2500);
            }
        });
    }

    private void speak(String text) {
        if (text == null || text.trim().isEmpty()) return;
        lastReply = text;
        isSpeaking = true;
        if (tts != null) {
            tts.speak(text.replaceAll("[*#_~`]", ""), TextToSpeech.QUEUE_FLUSH, null, "j_" + System.currentTimeMillis());
        }
        mainHandler.postDelayed(() -> isSpeaking = false, Math.min(12000, Math.max(2500, text.length() * 65L)));
    }

    private void handleCmd(String raw, boolean force) {
        if (raw == null || raw.trim().isEmpty()) return;
        lastHeard = raw;
        String lower = raw.toLowerCase(Locale.ROOT).trim();
        boolean wake = lower.contains("jarvis") || lower.contains("jarvish");
        if (!force && !wake && System.currentTimeMillis() >= awakeUntil) return;
        if (wake) awakeUntil = System.currentTimeMillis() + 20000;

        String cmd = lower.replace("hey jarvis", "").replace("hi jarvis", "")
                .replace("hii jarvis", "").replace("jarvish", "").replace("jarvis", "").trim();
        if (cmd.isEmpty()) { speak("Yes Sir Aditya, bataiye kya kaam hai?"); return; }

        if (cmd.contains("chup") || cmd.contains("stop") || cmd.contains("quiet")) {
            if (tts != null) tts.stop();
            isSpeaking = false; awakeUntil = 0; return;
        }
        if (cmd.contains("pickup") || cmd.contains("pick up") || cmd.contains("uthao") || cmd.contains("answer call")) {
            pickupCall(); return;
        }
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null && (cmd.contains("volume") || cmd.contains("awaz") || cmd.contains("sound"))) {
            if (cmd.contains("badha") || cmd.contains("up") || cmd.contains("zyada") || cmd.contains("high")) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                speak("Volume badha diya hai Sir."); return;
            }
            if (cmd.contains("kam") || cmd.contains("down") || cmd.contains("low") || cmd.contains("mute")) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                speak("Volume kam kar diya hai Sir."); return;
            }
        }
        if (cmd.contains("open ") || cmd.contains("kholo") || cmd.contains("khol do")) {
            String t = cmd.replace("open", "").replace("kholo", "").replace("khol do", "").replace("app", "").trim();
            if (openApp(t)) { speak(t + " open kar raha hoon Sir."); return; }
        }
        if (cmd.contains("call ")) {
            String t = cmd.replace("ko call karo", "").replace("call karo", "").replace("call", "").trim();
            if (callContact(t)) { speak(t + " ko call laga raha hoon Sir."); return; }
        }
        if (cmd.contains("important") || cmd.contains("brief") || cmd.contains("message") || cmd.contains("email") || cmd.contains("msg")) {
            if (cmd.contains("send") || cmd.contains("bhejo") || cmd.contains("karo")) {
                openWaSend(cmd); return;
            }
            speakBrief(); return;
        }
        askAI(raw);
    }

    private void pickupCall() {
        try {
            if (Build.VERSION.SDK_INT >= 26 && hasPerm(Manifest.permission.ANSWER_PHONE_CALLS)) {
                TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
                if (tm != null) { tm.acceptRingingCall(); speak("Call receive kar liya hai Sir."); return; }
            }
            speak("Phone permission allow karein Sir.");
        } catch (Throwable e) { speak("Call pickup nahi ho paya Sir."); }
    }

    private boolean openApp(String name) {
        if (name.isEmpty()) return false;
        PackageManager pm = getPackageManager();
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            String lbl = pm.getApplicationLabel(app).toString().toLowerCase(Locale.ROOT);
            if (lbl.contains(name) || app.packageName.toLowerCase(Locale.ROOT).contains(name)) {
                Intent l = pm.getLaunchIntentForPackage(app.packageName);
                if (l != null) { l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(l); return true; }
            }
        }
        return false;
    }

    private boolean callContact(String target) {
        if (target.isEmpty()) return false;
        String num = target.replaceAll("[^0-9+]", "");
        if (num.length() < 7 && hasPerm(Manifest.permission.READ_CONTACTS)) {
            String[] cols = { ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER };
            try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols, null, null, null)) {
                while (c != null && c.moveToNext()) {
                    if (c.getString(0).toLowerCase(Locale.ROOT).contains(target)) { num = c.getString(1); break; }
                }
            } catch (Throwable ignored) {}
        }
        if (num.length() >= 7) {
            String act = hasPerm(Manifest.permission.CALL_PHONE) ? Intent.ACTION_CALL : Intent.ACTION_DIAL;
            Intent i = new Intent(act, Uri.parse("tel:" + num));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        }
        return false;
    }

    private void openWaSend(String txt) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.setPackage("com.whatsapp");
            i.putExtra(Intent.EXTRA_TEXT, txt);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            speak("WhatsApp message ready hai Sir.");
        } catch (Throwable e) { speak("WhatsApp open nahi hua Sir."); }
    }

    private void speakBrief() {
        String logs = getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).getString("notif_logs", "[]");
        if (logs.equals("[]")) { speak("Abhi koi naya important message ya email nahi aaya hai Sir."); return; }
        String slice = logs.substring(0, Math.min(logs.length(), 1600));
        askAI("Summarize ONLY the important emails and messages in short spoken Hinglish: " + slice);
    }

    private void askAI(String prompt) {
        new Thread(() -> {
            String sys = "You are JARVIS, Iron Man style ultra-intelligent voice AI for Aditya Soni. Reply clearly in 2-3 crisp Hinglish sentences. Refuse illegal or harmful requests.";
            String reply = null;
            try {
                String key = getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).getString("gemini_key", "");
                if (key != null && key.startsWith("AIza")) {
                    URL u = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + key);
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setRequestMethod("POST");
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setDoOutput(true);
                    JSONObject body = new JSONObject();
                    JSONArray parts = new JSONArray().put(new JSONObject().put("text", sys + " User: " + prompt));
                    JSONArray contents = new JSONArray().put(new JSONObject().put("parts", parts));
                    body.put("contents", contents);
                    try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
                    if (c.getResponseCode() == 200) {
                        String resp = readAll(c.getInputStream());
                        reply = new JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                    }
                }
                if (reply == null) {
                    URL u = new URL("https://text.pollinations.ai/openai");
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setRequestMethod("POST");
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setDoOutput(true);
                    JSONArray msgs = new JSONArray();
                    msgs.put(new JSONObject().put("role", "system").put("content", sys));
                    msgs.put(new JSONObject().put("role", "user").put("content", prompt));
                    JSONObject body = new JSONObject().put("model", "openai").put("messages", msgs);
                    try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
                    String resp = readAll(c.getInputStream());
                    reply = new JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                }
            } catch (Throwable e) {
                reply = "Network slow hai Sir, dobara boliye.";
            }
            final String ans = reply;
            mainHandler.post(() -> speak(ans));
        }).start();
    }

    private String readAll(InputStream is) throws IOException {
        BufferedReader br = new BufferedReader(new InputStreamReader(is));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        return sb.toString();
    }

    @Override
    public void onDestroy() {
        try { unregisterReceiver(unlockReceiver); } catch (Throwable ignored) {}
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
