package com.aditya.jarvisultra;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;

public class FrontCameraSnapper {
    public static void snap(Context ctx) {
        try {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            String frontId = null;
            for (String id : cm.getCameraIdList()) {
                Integer facing = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) { frontId = id; break; }
            }
            if (frontId == null) return;

            HandlerThread ht = new HandlerThread("JarvisFaceSnap");
            ht.start();
            Handler h = new Handler(ht.getLooper());
            ImageReader reader = ImageReader.newInstance(480, 360, ImageFormat.JPEG, 2);

            cm.openCamera(frontId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    reader.setOnImageAvailableListener(r -> {
                        try (Image img = r.acquireLatestImage()) {
                            if (img != null) {
                                ByteBuffer buf = img.getPlanes()[0].getBuffer();
                                byte[] bytes = new byte[buf.remaining()];
                                buf.get(bytes);
                                File dir = new File(ctx.getFilesDir(), "intruders");
                                if (!dir.exists()) dir.mkdirs();
                                File out = new File(dir, "face_" + System.currentTimeMillis() + ".jpg");
                                try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(bytes); }
                                File[] files = dir.listFiles();
                                if (files != null && files.length > 20) {
                                    Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                                    for (int i = 0; i < files.length - 20; i++) files[i].delete();
                                }
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            try { camera.close(); } catch (Throwable ignored) {}
                            try { reader.close(); } catch (Throwable ignored) {}
                            ht.quitSafely();
                        }
                    }, h);

                    try {
                        camera.createCaptureSession(Collections.singletonList(reader.getSurface()), new CameraCaptureSession.StateCallback() {
                            @Override
                            public void onConfigured(CameraCaptureSession session) {
                                try {
                                    CaptureRequest.Builder b = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                    b.addTarget(reader.getSurface());
                                    b.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
                                    session.capture(b.build(), null, h);
                                } catch (Throwable e) { camera.close(); ht.quitSafely(); }
                            }
                            @Override public void onConfigureFailed(CameraCaptureSession session) { camera.close(); ht.quitSafely(); }
                        }, h);
                    } catch (Throwable e) { camera.close(); ht.quitSafely(); }
                }
                @Override public void onDisconnected(CameraDevice camera) { camera.close(); ht.quitSafely(); }
                @Override public void onError(CameraDevice camera, int error) { camera.close(); ht.quitSafely(); }
            }, h);
        } catch (Throwable ignored) {}
    }
}
