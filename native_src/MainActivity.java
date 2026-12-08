package com.aditya.jarvisultra;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import com.getcapacitor.BridgeActivity;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.util.Arrays;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            requestPermissions(new String[]{
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CAMERA,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.ANSWER_PHONE_CALLS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.POST_NOTIFICATIONS
            }, 202);
        }
        startJarvisCore();
        getBridge().getWebView().addJavascriptInterface(new JarvisBridge(), "JarvisNative");
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        startJarvisCore();
    }

    private void startJarvisCore() {
        try {
            Intent s = new Intent(this, JarvisForegroundService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(s);
            else startService(s);
        } catch (Throwable ignored) {}
    }

    public class JarvisBridge {
        @JavascriptInterface public void speak(String txt) {
            Intent s = new Intent(MainActivity.this, JarvisForegroundService.class);
            s.putExtra("speak_text", txt);
            startService(s);
        }
        @JavascriptInterface public void stopSpeak() {
            Intent s = new Intent(MainActivity.this, JarvisForegroundService.class);
            s.putExtra("stop_speak", true);
            startService(s);
        }
        @JavascriptInterface public void triggerMic() {
            Intent s = new Intent(MainActivity.this, JarvisForegroundService.class);
            s.putExtra("restart_mic", true);
            startService(s);
        }
        @JavascriptInterface public void runCommand(String cmd) {
            Intent s = new Intent(MainActivity.this, JarvisForegroundService.class);
            s.putExtra("manual_cmd", cmd);
            startService(s);
        }
        @JavascriptInterface public String getLiveState() {
            try {
                JSONObject o = new JSONObject();
                o.put("heard", JarvisForegroundService.lastHeard);
                o.put("reply", JarvisForegroundService.lastReply);
                o.put("listening", JarvisForegroundService.isListening);
                o.put("speaking", JarvisForegroundService.isSpeaking);
                return o.toString();
            } catch (Throwable e) { return "{}"; }
        }
        @JavascriptInterface public void openNotifAccess() {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        }
        @JavascriptInterface public void openBatterySettings() {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
        @JavascriptInterface public String getNotifsJson() {
            return getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).getString("notif_logs", "[]");
        }
        @JavascriptInterface public void clearNotifs() {
            getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).edit().putString("notif_logs", "[]").apply();
        }
        @JavascriptInterface public void setWaAutoReply(boolean on) {
            getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).edit().putBoolean("wa_auto_reply", on).apply();
        }
        @JavascriptInterface public boolean isWaAutoReply() {
            return getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).getBoolean("wa_auto_reply", true);
        }
        @JavascriptInterface public void saveApiKey(String k) {
            getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).edit().putString("gemini_key", k).apply();
        }
        @JavascriptInterface public String getApiKey() {
            return getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE).getString("gemini_key", "");
        }
        @JavascriptInterface public String getIntruderPhotosJson() {
            JSONArray arr = new JSONArray();
            try {
                File dir = new File(getFilesDir(), "intruders");
                File[] files = dir.listFiles();
                if (files != null) {
                    Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                    for (File f : files) {
                        byte[] data = new byte[(int) f.length()];
                        try (FileInputStream fis = new FileInputStream(f)) { fis.read(data); }
                        JSONObject o = new JSONObject();
                        o.put("time", new java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.US).format(new java.util.Date(f.lastModified())));
                        o.put("img", "data:image/jpeg;base64," + Base64.encodeToString(data, Base64.NO_WRAP));
                        arr.put(o);
                    }
                }
            } catch (Throwable ignored) {}
            return arr.toString();
        }
        @JavascriptInterface public void clearIntruderPhotos() {
            File dir = new File(getFilesDir(), "intruders");
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
        }
        @JavascriptInterface public void testFaceCapture() {
            FrontCameraSnapper.snap(MainActivity.this);
        }
    }
}
