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
    public static volatile String lastHeard = "Say 'Hey Jarvis' anytime...";
    public static volatile String lastReply = "J.A.R.V.I.S. Mark-85 24/7 Core Online.";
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
        registerReceiver(unlockReceiver, new IntentFilter(Intent.ACTION_USER_PRESENT));
        mainHandler.postDelayed(this::startContinuousListening, 1500);
    }

    private void startSafeForeground() {
        String chId = "jarvis_247_core";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(chId, "J.A.R.V.I.S. 24/7 Voice Core", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
        Notification notif = new Notification.Builder(this, chId)
                .setContentTitle("J.A.R.V.I.S. Mark-85 Active")
                .setContentText("24/7 Listening: Say 'Hey Jarvis' | Unlock Face Guard ON")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                int types = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                    types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                    types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                startForeground(1001, notif, types);
            } else {
                startForeground(1001, notif);
            }
        } catch (Throwable e) {
            startForeground(1001, notif);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            if (intent.hasExtra("manual_cmd")) {
                awakeUntil = System.currentTimeMillis() + 20000;
                processCommand(intent.getStringExtra("manual_cmd"), true);
            } else if (intent.hasExtra("speak_text")) {
                speak(intent.getStringExtra("speak_text"));
            } else if (intent.getBooleanExtra("stop_speak", false)) {
                if (tts != null) tts.stop();
                isSpeaking = false;
            } else if (intent.getBooleanExtra("restart_mic", false)) {
                awakeUntil = System.currentTimeMillis() + 20000;
                startContinuousListening();
            }
        }
        return START_STICKY;
    }

    private void startContinuousListening() {
        mainHandler.post(() -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
            try {
                if (recognizer != null) { recognizer.destroy(); recognizer = null; }
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
                recognizer.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle p) { isListening = true; }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float v) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() { isListening = false; }
                    @Override public void onError(int error) {
                        isListening = false;
                        mainHandler.postDelayed(() -> startContinuousListening(), 1200);
                    }
                    @Override public void onResults(Bundle results) {
                        isListening = false;
                        ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list != null && !list.isEmpty()) processCommand(list.get(0), false);
                        mainHandler.postDelayed(() -> startContinuousListening(), 900);
                    }
                    @Override public void onPartialResults(Bundle p) {}
                    @Override public void onEvent(int t, Bundle b) {}
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                recognizer.startListening(i);
            } catch (Throwable e) {
                mainHandler.postDelayed(this::startContinuousListening, 2500);
            }
        });
    }

    private void speak(String text) {
        if (text == null || text.trim().isEmpty()) return;
        lastReply = text;
        isSpeaking = true;
        if (tts != null) {
            tts.speak(text.replaceAll("[*#_~`]", ""), TextToSpeech.QUEUE_FLUSH, null, "jarvis_" + System.currentTimeMillis());
        }
        mainHandler.postDelayed(() -> isSpeaking = false, Math.min(12000, Math.max(2500, text.length() * 65L)));
    }

    private void processCommand(String raw, boolean forceActive) {
        if (raw == null || raw.trim().isEmpty()) return;
        lastHeard = raw;
        String lower = raw.toLowerCase(Locale.ROOT).trim();

        boolean hasWake = lower.contains("jarvis") || lower.contains("jarvish") || lower.contains("जार्विस");
        boolean isAwake = forceActive || hasWake || System.currentTimeMillis() < awakeUntil;
        if (!isAwake) return;

        if (hasWake) awakeUntil = System.currentTimeMillis() + 20000;
        String cmd = lower.replace("hey jarvis", "").replace("hi jarvis", "").replace("hii jarvis", "")
                .replace("jarvish", "").replace("jarvis", "").replace("जार्विस", "").trim();

        if (cmd.isEmpty()) {
            speak("Yes Sir Aditya, bataiye kya kaam hai?");
            return;
        }

        // 1. Stop / Chup ho jao
        if (cmd.contains("chup") || cmd.contains("stop") || cmd.contains("quiet") || cmd.contains("band karo")) {
            if (tts != null) tts.stop();
            isSpeaking = false;
            awakeUntil = 0;
            return;
        }

        // 2. Pickup Call / Uthao Call
        if (cmd.contains("pickup") || cmd.contains("pick up") || cmd.contains("uthao") || cmd.contains("answer call")) {
            pickupCall();
            return;
        }

        // 3. Volume Controls
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null && (cmd.contains("volume") || cmd.contains("awaz") || cmd.contains("sound"))) {
            if (cmd.contains("badha") || cmd.contains("up") || cmd.contains("zyada") || cmd.contains("high") || cmd.contains("full")) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0);
                speak("Volume badha diya hai Sir.");
                return;
            } else if (cmd.contains("kam") || cmd.contains("down") || cmd.contains("low") || cmd.contains("mute")) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0);
                speak("Volume kam kar diya hai Sir.");
                return;
            }
        }

        // 4. Open Any App
        if (cmd.contains("open ") || cmd.contains("kholo") || cmd.contains("khol do")) {
            String target = cmd.replace("open", "").replace("kholo", "").replace("khol do", "").replace("app", "").trim();
            if (openApp(target)) { speak(target + " open kar raha hoon Sir."); return; }
        }

        // 5. Make Phone Call
        if (cmd.contains("call ")) {
            String target = cmd.replace("ko call karo", "").replace("call karo", "").replace("call", "").trim();
            if (callContact(target)) { speak(target + " ko call laga raha hoon Sir."); return; }
        }

        // 6. Important Messages / Morning Brief
        if (cmd.contains("important") || cmd.contains("brief") || cmd.contains("message") || cmd.contains("email") || cmd.contains("msg")) {
            if (cmd.contains("send") || cmd.contains("bhejo") || cmd.contains("karo")) {
                openWhatsAppSend(cmd);
                return;
            }
            speakMorningBrief();
            return;
        }

        // 7. Super-Intelligent Voice AI Answer
        askSuperAI(raw);
    }

    private void pickupCall() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED{
                TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
                if (tm != null) { tm.acceptRingingCall(); speak("Call receive kar liya hai Sir."); return; }
            }
            speak("Call receive karne ke liye Phone permission allow karein Sir.");
        } catch (Throwable e) { speak("Call pickup nahi ho paya Sir."); }
    }

    private boolean openApp(String name) {
        if (name.isEmpty()) return false;
        PackageManager pm = getPackageManager();
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            String label = pm.getApplicationLabel(app).toString().toLowerCase(Locale.ROOT);
            if (label.contains(name) || app.packageName.toLowerCase(Locale.ROOT).contains(name)) {
                Intent launch = pm.getLaunchIntentForPackage(app.packageName);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(launch);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean callContact(String target) {
        if (target.isEmpty()) return false;
        String num = target.replaceAll("[^0-9+]", "");
        if (num.length() < 7 && ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, null)) {
                while (c != null && c.moveToNext()) {
                    if (c.getString(0).toLowerCase(Locale.ROOT).contains(target)) {
                        num = c.getString(1); break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (num.length() >= 7) {
            Intent i = new Intent(ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                    ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.parse("tel:" + num));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        }
        return false;
    }

    private void openWhatsAppSend(String cmd) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.setPackage("com.whatsapp");
            i.putExtra(Intent.EXTRA_TEXT, cmd);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            speak("WhatsApp message ready kar diya hai Sir.");
        } catch (Throwable e) { speak("WhatsApp open nahi ho paya Sir."); }
    }

    private void speakMorningBrief() {
        SharedPreferences sp = getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE);
        String logs = sp.getString("notif_logs", "[]");
        if (logs.equals("[]")) {
            speak("Abhi tak koi naya important email ya message record nahi hua hai Sir. Notification Access on rakhna.");
            return;
        }
        askSuperAI("Analyze these captured notifications from my phone and give a short spoken Hinglish summary of ONLY the important emails and messages: " + logs.substring(0, Math.min(logs.length(), 1800)));
    }

    private void askSuperAI(String prompt) {
        new Thread(() -> {
            String sys = "You are J.A.R.V.I.S., Iron Man style ultra-intelligent voice AI for Aditya Soni (Kanpur). Answer every legitimate question clearly and smartly in 2-3 crisp Hinglish sentences for voice output. Strictly refuse illegal, harmful or hacking requests.";
            String reply = null;
            try {
                SharedPreferences sp = getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE);
                String key = sp.getString("gemini_key", "");
                if (key != null && key.startsWith("AIza")) {
                    URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + key);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setDoOutput(true);
                    JSONObject body = new JSONObject();
                    JSONArray contents = new JSONArray();
                    JSONObject cObj = new JSONObject();
                    JSONArray parts = new JSONArray();
                    parts.put(new JSONObject().put("text", sys + "\nUser: " + prompt));
                    cObj.put("parts", parts);
                    contents.put(cObj);
                    body.put("contents", contents);
                    try (OutputStream os = conn.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
                    if (conn.getResponseCode() == 200) {
                        String resp = readStream(conn.getInputStream());
                        reply = new JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                    }
                }
                if (reply == null) {
                    URL url = new URL("https://text.pollinations.ai/openai");
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setDoOutput(true);
                    JSONObject body = new JSONObject().put("model", "openai");
                    JSONArray msgs = new JSONArray();
                    msgs.put(new JSONObject().put("role", "system").put("content", sys));
                    msgs.put(new JSONObject().put("role", "user").put("content", prompt));
                    body.put("messages", msgs);
                    try (OutputStream os = conn.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
                    String resp = readStream(conn.getInputStream());
                    reply = new JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                }
            } catch (Throwable e) {
                reply = "Network slow hai Sir, thodi der mein phir boliye.";
            }
            final String finalAns = reply;
            mainHandler.post(() -> speak(finalAns));
        }).start();
    }

    private String readStream(InputStream is) throws IOException {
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
