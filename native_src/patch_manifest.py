path = "android/app/src/main/AndroidManifest.xml"
with open(path, "r") as f:
    xml = f.read()

perms = """
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.CAMERA" />
    <uses-permission android:name="android.permission.CALL_PHONE" />
    <uses-permission android:name="android.permission.ANSWER_PHONE_CALLS" />
    <uses-permission android:name="android.permission.READ_PHONE_STATE" />
    <uses-permission android:name="android.permission.READ_CONTACTS" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_CAMERA" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />
"""

services = """
        <service
            android:name=".JarvisForegroundService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="microphone|camera|dataSync" />
        <service
            android:name=".JarvisNotificationListener"
            android:label="J.A.R.V.I.S. Intel &amp; WA Auto-Reply"
            android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.service.notification.NotificationListenerService" />
            </intent-filter>
        </service>
"""

xml = xml.replace("<application", perms + "\n    <application android:usesCleartextTraffic=\"true\"", 1)
xml = xml.replace("</application>", services + "\n    </application>", 1)
with open(path, "w") as f:
    f.write(xml)
print("Manifest patched successfully!")
