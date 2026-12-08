package com.aditya.jarvisultra;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

public class JarvisNotificationListener extends NotificationListenerService {
    private static final HashMap<String, Long> replyCooldown = new HashMap<>();

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null) return;
            String pkg = sbn.getPackageName();
            if (pkg == null || pkg.equals(getPackageName())) return;
            Notification n = sbn.getNotification();
            if (n == null || (n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;

            Bundle extras = n.extras;
            if (extras == null) return;
            CharSequence tCs = extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence mCs = extras.getCharSequence(Notification.EXTRA_TEXT);
            String title = tCs != null ? tCs.toString().trim() : "";
            String text = mCs != null ? mCs.toString().trim() : "";
            if (title.isEmpty() && text.isEmpty()) return;

            SharedPreferences sp = getSharedPreferences("JARVIS_VAULT", MODE_PRIVATE);

            // 1. Save emails, WhatsApp, Instagram & important messages for morning analysis
            boolean relevant = pkg.contains("whatsapp") || pkg.contains("gm") || pkg.contains("mail")
                    || pkg.contains("instagram") || pkg.contains("messaging") || pkg.contains("mms");
            if (relevant) {
                JSONArray arr = new JSONArray(sp.getString("notif_logs", "[]"));
                JSONObject item = new JSONObject();
                item.put("app", pkg.contains("whatsapp") ? "WhatsApp" : pkg.contains("instagram") ? "Instagram" : pkg.contains("mail") || pkg.contains("gm") ? "Email" : "Message");
                item.put("from", title);
                item.put("text", text);
                item.put("time", new SimpleDateFormat("hh:mm a", Locale.US).format(new Date()));
                item.put("ts", System.currentTimeMillis());

                JSONArray next = new JSONArray();
                next.put(item);
                for (int i = 0; i < Math.min(arr.length(), 79); i++) next.put(arr.get(i));
                sp.edit().putString("notif_logs", next.toString()).apply();
            }

            // 2. WhatsApp Auto-Reply: exact "hi" / "hii" -> reply "hyy"
            boolean autoWa = sp.getBoolean("wa_auto_reply", true);
            if (autoWa && (pkg.equals("com.whatsapp") || pkg.equals("com.whatsapp.w4b"))) {
                String clean = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
                if (clean.equals("hi") || clean.equals("hii") || clean.equals("hiii")) {
                    long now = System.currentTimeMillis();
                    Long last = replyCooldown.get(title);
                    if (last == null || (now - last) > 60000) {
                        if (n.actions != null) {
                            for (Notification.Action act : n.actions) {
                                RemoteInput[] ris = act.getRemoteInputs();
                                if (ris != null && ris.length > 0 && act.actionIntent != null) {
                                    Intent replyIntent = new Intent();
                                    Bundle b = new Bundle();
                                    for (RemoteInput ri : ris) b.putCharSequence(ri.getResultKey(), "hyy");
                                    RemoteInput.addResultsToIntent(ris, replyIntent, b);
                                    act.actionIntent.send(this, 0, replyIntent);
                                    replyCooldown.put(title, now);
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }
}
