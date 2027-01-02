package com.cats22.covernotifier;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;

import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/**
 * Rear-camera (5MP) mirrored live viewfinder on the 128x128 Cat S22 Flip cover screen
 * + full-resolution JPEG capture directly into DCIM/CoverSelfie (Gallery!).
 */
public class CoverCameraController {
    public interface Callback {
        void onCameraStatus(String status);
        void onPhotoSaved(boolean ok, String label);
    }

    public static volatile boolean flashEnabled = false;
    public static volatile int timerSec = 0; // 0 or 3
    public static volatile boolean isOpen = false;
    public static volatile String statusMsg = "Uruchamiam...";

    private static CameraDevice cameraDevice;
    private static CameraCaptureSession captureSession;
    private static ImageReader imageReader;
    private static HandlerThread camThread;
    private static Handler camHandler;
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static Size previewSize = new Size(640, 480);
    private static Size captureSize = new Size(2592, 1944);
    private static int sensorOrientation = 90;
    private static String backCamId = "0";
    private static Context appCtx;
    private static TextureView activeTexture;
    private static Callback activeCallback;
    private static volatile int sessionGen = 0;

    public static void start(Context ctx, final TextureView textureView, final Callback cb) {
        stop(ctx);
        final int myGen = ++sessionGen;
        appCtx = ctx.getApplicationContext();
        activeTexture = textureView;
        activeCallback = cb;

        if (appCtx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            statusMsg = Lang.t(appCtx, "camera", "no_perm");
            notifyStatus(statusMsg);
            return;
        }

        // Start ephemeral camera foreground service so Android 11 allows background camera access
        try {
            appCtx.startForegroundService(new Intent(appCtx, CoverCameraService.class));
        } catch (Exception ignored) {
        }

        // Ensure rear torch is off before opening Camera2
        if (CoverModules.torchOn) {
            CoverModules.toggleTorch(appCtx);
        }

        camThread = new HandlerThread("CoverSelfieCam");
        camThread.start();
        camHandler = new Handler(camThread.getLooper());

        statusMsg = Lang.t(appCtx, "camera", "connecting");
        notifyStatus(statusMsg);

        if (textureView.isAvailable()) {
            openCameraInternal(textureView);
        } else {
            textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                    if (activeTexture == textureView) {
                        openCameraInternal(textureView);
                    }
                }
                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {
                    applyMirrorTransform(textureView, w, h);
                }
                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
            });
        }
    }

    private static void openCameraInternal(final TextureView tv) {
        try {
            CameraManager cm = (CameraManager) appCtx.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;

            backCamId = "0";
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    backCamId = id;
                    Integer orient = cc.get(CameraCharacteristics.SENSOR_ORIENTATION);
                    sensorOrientation = orient != null ? orient : 90;
                    StreamConfigurationMap map = cc.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if (map != null) {
                        Size[] jpegSizes = map.getOutputSizes(ImageFormat.JPEG);
                        if (jpegSizes != null && jpegSizes.length > 0) {
                            Size best = jpegSizes[0];
                            for (Size s : jpegSizes) {
                                if ((long) s.getWidth() * s.getHeight() > (long) best.getWidth() * best.getHeight()) {
                                    best = s;
                                }
                            }
                            captureSize = best;
                        }
                        Size[] prevSizes = map.getOutputSizes(SurfaceTexture.class);
                        if (prevSizes != null && prevSizes.length > 0) {
                            // Pick a fast compact preview size (~320x240 or 640x480) for crisp zero-lag 128x128!
                            Size bestP = prevSizes[0];
                            int bestDiff = Integer.MAX_VALUE;
                            for (Size s : prevSizes) {
                                int diff = Math.abs(s.getWidth() - 480) + Math.abs(s.getHeight() - 360);
                                if (diff < bestDiff) {
                                    bestDiff = diff;
                                    bestP = s;
                                }
                            }
                            previewSize = bestP;
                        }
                    }
                    break;
                }
            }

            imageReader = ImageReader.newInstance(captureSize.getWidth(), captureSize.getHeight(), ImageFormat.JPEG, 2);
            imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader reader) {
                    Image img = null;
                    try {
                        img = reader.acquireLatestImage();
                        if (img == null) return;
                        ByteBuffer buf = img.getPlanes()[0].getBuffer();
                        byte[] bytes = new byte[buf.remaining()];
                        buf.get(bytes);
                        boolean ok = saveJpegToGallery(bytes);
                        notifyPhotoSaved(ok, ok ? Lang.t(appCtx, "camera", "saved") : Lang.t(appCtx, "camera", "save_err"));
                    } catch (Exception e) {
                        notifyPhotoSaved(false, Lang.t(appCtx, "camera", "save_err"));
                    } finally {
                        if (img != null) img.close();
                    }
                }
            }, camHandler);

            final int openGen = sessionGen;
            cm.openCamera(backCamId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    if (openGen != sessionGen || activeTexture != tv) {
                        try { camera.close(); } catch (Exception ignored) {}
                        return;
                    }
                    cameraDevice = camera;
                    isOpen = true;
                    createPreviewSession(tv);
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    camera.close();
                    cameraDevice = null;
                    isOpen = false;
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    camera.close();
                    cameraDevice = null;
                    isOpen = false;
                    statusMsg = Lang.tf(appCtx, "camera", "cam_err", error);
                    notifyStatus(statusMsg);
                }
            }, camHandler);
        } catch (SecurityException se) {
            statusMsg = Lang.t(appCtx, "camera", "no_access");
            notifyStatus(statusMsg);
        } catch (Exception e) {
            statusMsg = Lang.tf(appCtx, "camera", "err_generic", e.getClass().getSimpleName());
            notifyStatus(statusMsg);
        }
    }

    private static void createPreviewSession(final TextureView tv) {
        if (cameraDevice == null || tv == null || !tv.isAvailable()) return;
        try {
            SurfaceTexture st = tv.getSurfaceTexture();
            if (st == null) return;
            st.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    applyMirrorTransform(tv, tv.getWidth(), tv.getHeight());
                }
            });

            final Surface previewSurface = new Surface(st);
            final CaptureRequest.Builder previewReq = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewReq.addTarget(previewSurface);
            previewReq.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            previewReq.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            previewReq.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE);

            cameraDevice.createCaptureSession(
                    Arrays.asList(previewSurface, imageReader.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession session) {
                            if (cameraDevice == null) return;
                            captureSession = session;
                            try {
                                captureSession.setRepeatingRequest(previewReq.build(), null, camHandler);
                                statusMsg = "LIVE";
                                notifyStatus("LIVE");
                            } catch (Exception e) {
                                statusMsg = Lang.t(appCtx, "camera", "preview_err");
                                notifyStatus(statusMsg);
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession session) {
                            statusMsg = Lang.t(appCtx, "camera", "session_err");
                            notifyStatus(statusMsg);
                        }
                    },
                    camHandler
            );
        } catch (Exception e) {
            statusMsg = Lang.t(appCtx, "camera", "start_err");
            notifyStatus(statusMsg);
        }
    }

    /** Center-crops the 4:3 sensor stream to fill the 128x128 square AND mirrors horizontally like a real selfie mirror! */
    private static void applyMirrorTransform(TextureView tv, int viewW, int viewH) {
        if (tv == null || viewW <= 0 || viewH <= 0) return;
        Matrix m = new Matrix();
        float cx = viewW / 2f;
        float cy = viewH / 2f;

        // TextureView auto-applies sensorOrientation on display 0, on external display 1 we mirror cleanly & center-crop
        float pw = previewSize.getHeight(); // rotated portrait width
        float ph = previewSize.getWidth();  // rotated portrait height
        float scaleX = 1f;
        float scaleY = 1f;
        if (ph > pw) {
            scaleY = ph / pw; // ~1.333x so 4:3 fills square cleanly without squishing face!
        } else {
            scaleX = pw / ph;
        }
        // Closed flip hinge rotates the lid camera 180 degrees relative to the open phone!
        // Rotate 180 (scale -1, -1) + horizontal mirror (scale -1, +1) => ( +scaleX, -scaleY )
        m.setScale(scaleX, -scaleY, cx, cy);
        int extraRot = AppConfig.getCameraRotationDeg(appCtx);
        if (extraRot > 0) {
            m.postRotate(extraRot, cx, cy);
        }
        tv.setTransform(m);
    }

    public static void takePhoto() {
        if (cameraDevice == null || captureSession == null || imageReader == null) {
            notifyPhotoSaved(false, "KAMERA OFF");
            return;
        }
        try {
            final CaptureRequest.Builder cap = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            cap.addTarget(imageReader.getSurface());
            cap.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            // Closed flip lid rotates rear camera 180 deg around the hinge!
            cap.set(CaptureRequest.JPEG_ORIENTATION, (sensorOrientation + 180) % 360);
            cap.set(CaptureRequest.JPEG_QUALITY, (byte) 98);
            // Full Camera2 LEVEL_3 high-quality ISP pipeline!
            cap.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY);
            cap.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY);
            cap.set(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_HIGH_QUALITY);
            cap.set(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY);
            cap.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE);
            if (flashEnabled) {
                cap.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                cap.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_SINGLE);
            } else {
                cap.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                cap.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF);
            }
            captureSession.capture(cap.build(), new CameraCaptureSession.CaptureCallback() {
                @Override
                public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request, TotalCaptureResult result) {
                    // Photo arrives in ImageReader callback
                }
            }, camHandler);
        } catch (Exception e) {
            notifyPhotoSaved(false, Lang.t(appCtx, "camera", "photo_err"));
        }
    }

    private static boolean saveJpegToGallery(byte[] jpeg) {
        if (appCtx == null) return false;
        String name = "SELFIE_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
        if (android.os.Build.VERSION.SDK_INT < 29) {
            try {
                java.io.File dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                if (dir != null && !dir.exists()) dir.mkdirs();
                java.io.File out = new java.io.File(dir, name);
                java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                try {
                    fos.write(jpeg);
                    fos.flush();
                } finally {
                    fos.close();
                }
                return true;
            } catch (Throwable e) {
                return false;
            }
        }
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/CoverSelfie");
        cv.put(MediaStore.Images.Media.IS_PENDING, 1);

        ContentResolver cr = appCtx.getContentResolver();
        Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) return false;
        OutputStream os = null;
        try {
            os = cr.openOutputStream(uri);
            if (os == null) return false;
            os.write(jpeg);
            os.flush();
            cv.clear();
            cv.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(uri, cv, null, null);
            return true;
        } catch (Exception e) {
            try { cr.delete(uri, null, null); } catch (Exception ignored) {}
            return false;
        } finally {
            if (os != null) try { os.close(); } catch (Exception ignored) {}
        }
    }

    public static void stop(Context ctx) {
        sessionGen++;
        isOpen = false;
        activeCallback = null;
        activeTexture = null;
        if (captureSession != null) {
            try { captureSession.close(); } catch (Exception ignored) {}
            captureSession = null;
        }
        if (cameraDevice != null) {
            try { cameraDevice.close(); } catch (Exception ignored) {}
            cameraDevice = null;
        }
        if (imageReader != null) {
            try { imageReader.close(); } catch (Exception ignored) {}
            imageReader = null;
        }
        if (camThread != null) {
            try { camThread.quitSafely(); } catch (Exception ignored) {}
            camThread = null;
            camHandler = null;
        }
        if (ctx != null) {
            try { ctx.getApplicationContext().stopService(new Intent(ctx.getApplicationContext(), CoverCameraService.class)); }
            catch (Exception ignored) {}
        }
    }

    private static void notifyStatus(final String s) {
        final Callback cb = activeCallback;
        if (cb != null) mainHandler.post(new Runnable() { @Override public void run() { cb.onCameraStatus(s); } });
    }

    private static void notifyPhotoSaved(final boolean ok, final String lbl) {
        final Callback cb = activeCallback;
        if (cb != null) mainHandler.post(new Runnable() { @Override public void run() { cb.onPhotoSaved(ok, lbl); } });
    }
}
