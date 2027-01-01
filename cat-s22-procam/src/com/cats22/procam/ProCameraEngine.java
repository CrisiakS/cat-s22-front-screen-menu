package com.cats22.procam;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.MeteringRectangle;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ProCameraEngine {
    public static final int FLASH_AUTO = 0;
    public static final int FLASH_ON = 1;
    public static final int FLASH_OFF = 2;

    public interface Listener {
        void onStatus(String msg);
        void onShutterFlash();
        void onPhotoReady(PhotoProcessor.SaveResult result, String modeLabel);
        void onCameraSpecs(boolean isBack, float zoom, int evSteps, float evStepSize);
    }

    private final Context ctx;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService processingExec = Executors.newSingleThreadExecutor();

    private HandlerThread camThread;
    private Handler camHandler;
    private CameraDevice cameraDevice;
    private CameraCaptureSession session;
    private ImageReader imageReader;
    private CaptureRequest.Builder previewBuilder;

    private TextureView mainTv;
    private TextureView coverTv;
    private boolean useBackCamera = true;
    private boolean hasAutofocus = true;
    private int sensorOrientation = 90;
    private Rect sensorActiveArray = new Rect(0, 0, 2592, 1944);
    private float maxZoom = 4.0f;
    private float currentZoom = 1.0f;
    private int flashMode = FLASH_AUTO;
    private int evIndex = 0;
    private Range<Integer> aeCompRange = new Range<Integer>(-6, 6);
    private float aeCompStep = 0.5f;

    private Size previewSize = new Size(640, 480);
    private Size captureSize = new Size(2592, 1944);

    // Capture state machine
    private static final int ST_PREVIEW = 0;
    private static final int ST_WAITING_LOCK = 1;
    private static final int ST_CAPTURING = 2;
    private volatile int state = ST_PREVIEW;
    private volatile int pendingMode = PhotoProcessor.MODE_HQ;
    private volatile int expectedFrames = 1;
    private final List<byte[]> burstFrames = new ArrayList<byte[]>();

    private final Runnable lockTimeoutTask = new Runnable() {
        @Override
        public void run() {
            if (state == ST_WAITING_LOCK) {
                executeStillCapture();
            }
        }
    };

    private final CameraCaptureSession.CaptureCallback previewCallback = new CameraCaptureSession.CaptureCallback() {
        @Override
        public void onCaptureProgressed(CameraCaptureSession s, CaptureRequest r, CaptureResult partial) {
            checkLock(partial);
        }

        @Override
        public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest r, TotalCaptureResult result) {
            checkLock(result);
        }

        private void checkLock(CaptureResult res) {
            if (state != ST_WAITING_LOCK) return;
            Integer af = res.get(CaptureResult.CONTROL_AF_STATE);
            Integer ae = res.get(CaptureResult.CONTROL_AE_STATE);
            boolean afReady = !hasAutofocus
                    || af == null
                    || af == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED
                    || af == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED
                    || af == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED;
            boolean aeReady = ae == null
                    || ae == CaptureResult.CONTROL_AE_STATE_CONVERGED
                    || ae == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED
                    || ae == CaptureResult.CONTROL_AE_STATE_LOCKED;
            if (afReady && aeReady) {
                if (camHandler != null) camHandler.removeCallbacks(lockTimeoutTask);
                executeStillCapture();
            }
        }
    };

    public ProCameraEngine(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    public boolean isBackCamera() { return useBackCamera; }
    public float getZoom() { return currentZoom; }
    public int getFlashMode() { return flashMode; }
    public int getEvIndex() { return evIndex; }
    public float getEvValue() { return evIndex * aeCompStep; }

    public void cycleFlash() {
        flashMode = (flashMode + 1) % 3;
        applyPreviewSettings();
    }

    public void adjustZoom(float delta) {
        currentZoom = Math.max(1.0f, Math.min(maxZoom, currentZoom + delta));
        applyPreviewSettings();
        notifySpecs();
    }

    public void adjustEv(int deltaSteps) {
        int next = Math.max(aeCompRange.getLower(), Math.min(aeCompRange.getUpper(), evIndex + deltaSteps));
        // Keep practical range within +-2.0 EV
        int maxPractical = Math.max(2, Math.round(2.0f / Math.max(0.16f, aeCompStep)));
        evIndex = Math.max(-maxPractical, Math.min(maxPractical, next));
        applyPreviewSettings();
        notifySpecs();
    }

    public void toggleCamera(TextureView main, TextureView cover) {
        useBackCamera = !useBackCamera;
        currentZoom = 1.0f;
        evIndex = 0;
        close();
        open(main, cover);
    }

    public void updateCoverPreview(TextureView main, TextureView cover) {
        this.coverTv = cover;
        if (cameraDevice != null) {
            closeSessionOnly();
            createSession();
        }
    }

    public void open(TextureView main, TextureView cover) {
        this.mainTv = main;
        this.coverTv = cover;
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            postStatus("Brak uprawnienia CAMERA");
            return;
        }
        startThread();
        camHandler.post(new Runnable() {
            @Override
            public void run() {
                openInternal();
            }
        });
    }

    public void close() {
        state = ST_PREVIEW;
        closeSessionOnly();
        if (cameraDevice != null) {
            try { cameraDevice.close(); } catch (Exception ignored) {}
            cameraDevice = null;
        }
        if (imageReader != null) {
            try { imageReader.close(); } catch (Exception ignored) {}
            imageReader = null;
        }
        stopThread();
    }

    private void closeSessionOnly() {
        if (session != null) {
            try { session.close(); } catch (Exception ignored) {}
            session = null;
        }
    }

    private void startThread() {
        if (camThread == null) {
            camThread = new HandlerThread("CatProCamThread");
            camThread.start();
            camHandler = new Handler(camThread.getLooper());
        }
    }

    private void stopThread() {
        if (camThread != null) {
            try { camThread.quitSafely(); } catch (Exception ignored) {}
            camThread = null;
            camHandler = null;
        }
    }

    private void openInternal() {
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            int targetFacing = useBackCamera ? CameraCharacteristics.LENS_FACING_BACK : CameraCharacteristics.LENS_FACING_FRONT;
            String chosenId = "0";
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer f = cc.get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == targetFacing) {
                    chosenId = id;
                    Integer orient = cc.get(CameraCharacteristics.SENSOR_ORIENTATION);
                    sensorOrientation = orient != null ? orient : (useBackCamera ? 90 : 270);
                    Rect active = cc.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                    if (active != null) sensorActiveArray = active;
                    Float minF = cc.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
                    hasAutofocus = (minF != null && minF > 0f);
                    Float mz = cc.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
                    maxZoom = mz != null ? Math.min(4.0f, mz) : 4.0f;
                    Range<Integer> aeR = cc.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
                    if (aeR != null) aeCompRange = aeR;
                    Rational aeS = cc.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
                    if (aeS != null && aeS.floatValue() > 0f) aeCompStep = aeS.floatValue();

                    StreamConfigurationMap map = cc.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if (map != null) {
                        Size[] jpegs = map.getOutputSizes(ImageFormat.JPEG);
                        if (jpegs != null && jpegs.length > 0) {
                            Size best = jpegs[0];
                            for (Size s : jpegs) {
                                if ((long) s.getWidth() * s.getHeight() > (long) best.getWidth() * best.getHeight()) best = s;
                            }
                            captureSize = best;
                        }
                        Size[] prevs = map.getOutputSizes(SurfaceTexture.class);
                        if (prevs != null && prevs.length > 0) {
                            Size bestP = prevs[0];
                            int bestDiff = Integer.MAX_VALUE;
                            for (Size s : prevs) {
                                int d = Math.abs(s.getWidth() - 640) + Math.abs(s.getHeight() - 480);
                                if (d < bestDiff) { bestDiff = d; bestP = s; }
                            }
                            previewSize = bestP;
                        }
                    }
                    break;
                }
            }

            imageReader = ImageReader.newInstance(captureSize.getWidth(), captureSize.getHeight(), ImageFormat.JPEG, 5);
            imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader reader) {
                    Image img = null;
                    try {
                        img = reader.acquireNextImage();
                        if (img == null) return;
                        ByteBuffer bb = img.getPlanes()[0].getBuffer();
                        byte[] bytes = new byte[bb.remaining()];
                        bb.get(bytes);
                        onCapturedFrame(bytes);
                    } catch (Exception ignored) {
                    } finally {
                        if (img != null) img.close();
                    }
                }
            }, camHandler);

            notifySpecs();
            cm.openCamera(chosenId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice cam) {
                    cameraDevice = cam;
                    createSession();
                }

                @Override
                public void onDisconnected(CameraDevice cam) {
                    cam.close();
                    cameraDevice = null;
                }

                @Override
                public void onError(CameraDevice cam, int err) {
                    cam.close();
                    cameraDevice = null;
                    postStatus("Błąd kamery (" + err + ")");
                }
            }, camHandler);
        } catch (Exception e) {
            postStatus("Błąd: " + e.getClass().getSimpleName());
        }
    }

    private void createSession() {
        if (cameraDevice == null || mainTv == null || !mainTv.isAvailable()) return;
        try {
            List<Surface> targets = new ArrayList<Surface>();
            SurfaceTexture stMain = mainTv.getSurfaceTexture();
            stMain.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            Surface sMain = new Surface(stMain);
            targets.add(sMain);

            Surface sCover = null;
            if (coverTv != null && coverTv.isAvailable()) {
                SurfaceTexture stCov = coverTv.getSurfaceTexture();
                if (stCov != null) {
                    stCov.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
                    sCover = new Surface(stCov);
                    targets.add(sCover);
                }
            }
            targets.add(imageReader.getSurface());

            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    configureMainTransform();
                    configureCoverTransform();
                }
            });

            previewBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewBuilder.addTarget(sMain);
            if (sCover != null) previewBuilder.addTarget(sCover);

            cameraDevice.createCaptureSession(targets, new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    if (cameraDevice == null) return;
                    session = s;
                    state = ST_PREVIEW;
                    applyPreviewSettings();
                    postStatus(useBackCamera ? "5 MP · LEVEL_3" : "2 MP · PRZÓD");
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                    postStatus("Błąd sesji kamery");
                }
            }, camHandler);
        } catch (Exception e) {
            postStatus("Błąd podglądu");
        }
    }

    private void applyPreviewSettings() {
        if (session == null || previewBuilder == null || camHandler == null) return;
        camHandler.post(new Runnable() {
            @Override
            public void run() {
                if (session == null || previewBuilder == null) return;
                try {
                    previewBuilder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
                    if (hasAutofocus) {
                        previewBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                    }
                    previewBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evIndex);
                    previewBuilder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE);
                    previewBuilder.set(CaptureRequest.SCALER_CROP_REGION, computeZoomRect(currentZoom));
                    applyFlashToBuilder(previewBuilder, false);
                    session.setRepeatingRequest(previewBuilder.build(), previewCallback, camHandler);
                } catch (Exception ignored) {
                }
            }
        });
    }

    public void tapToFocus(final float viewX, final float viewY, final int viewW, final int viewH) {
        if (session == null || previewBuilder == null || camHandler == null || viewW <= 0 || viewH <= 0) return;
        camHandler.post(new Runnable() {
            @Override
            public void run() {
                if (session == null || previewBuilder == null) return;
                try {
                    Rect crop = computeZoomRect(currentZoom);
                    float nx = Math.max(0f, Math.min(1f, viewX / viewW));
                    float ny = Math.max(0f, Math.min(1f, viewY / viewH));
                    // Portrait screen -> 90 deg sensor coordinates
                    int sx = crop.left + Math.round(ny * crop.width());
                    int sy = crop.top + Math.round((1f - nx) * crop.height());
                    int half = Math.max(80, Math.min(crop.width(), crop.height()) / 10);
                    Rect focusRect = new Rect(
                            Math.max(crop.left, sx - half),
                            Math.max(crop.top, sy - half),
                            Math.min(crop.right, sx + half),
                            Math.min(crop.bottom, sy + half)
                    );
                    MeteringRectangle[] regs = new MeteringRectangle[]{new MeteringRectangle(focusRect, 900)};
                    previewBuilder.set(CaptureRequest.CONTROL_AE_REGIONS, regs);
                    if (hasAutofocus) {
                        previewBuilder.set(CaptureRequest.CONTROL_AF_REGIONS, regs);
                        previewBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO);
                        previewBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START);
                    }
                    session.capture(previewBuilder.build(), previewCallback, camHandler);
                    previewBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE);
                    session.setRepeatingRequest(previewBuilder.build(), previewCallback, camHandler);
                } catch (Exception ignored) {
                }
            }
        });
    }

    public void triggerCapture(final int mode) {
        if (session == null || cameraDevice == null || camHandler == null || state != ST_PREVIEW) return;
        camHandler.post(new Runnable() {
            @Override
            public void run() {
                if (state != ST_PREVIEW || session == null || previewBuilder == null) return;
                pendingMode = mode;
                expectedFrames = (mode == PhotoProcessor.MODE_NR4) ? 4 : (mode == PhotoProcessor.MODE_HDR ? 3 : 1);
                burstFrames.clear();
                state = ST_WAITING_LOCK;
                postStatus(hasAutofocus ? "Ostrzenie..." : "Robię zdjęcie...");

                try {
                    if (hasAutofocus) {
                        previewBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START);
                    }
                    previewBuilder.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START);
                    session.capture(previewBuilder.build(), previewCallback, camHandler);
                    previewBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE);
                    previewBuilder.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE);
                    camHandler.removeCallbacks(lockTimeoutTask);
                    camHandler.postDelayed(lockTimeoutTask, 650L);
                } catch (Exception e) {
                    executeStillCapture();
                }
            }
        });
    }

    private void executeStillCapture() {
        if (state == ST_CAPTURING || cameraDevice == null || session == null) return;
        state = ST_CAPTURING;
        mainHandler.post(new Runnable() {
            @Override public void run() { listener.onShutterFlash(); }
        });

        try {
            if (pendingMode == PhotoProcessor.MODE_NR4) {
                postStatus("NR 4x: seria 4 klatek...");
                List<CaptureRequest> burst = new ArrayList<CaptureRequest>();
                for (int i = 0; i < 4; i++) {
                    burst.add(buildStillRequest(evIndex, false, 0));
                }
                session.captureBurst(burst, null, camHandler);
            } else if (pendingMode == PhotoProcessor.MODE_HDR) {
                postStatus("HDR: 3 ekspozycje...");
                int delta = Math.max(2, Math.round(1.35f / Math.max(0.16f, aeCompStep)));
                int evLow = Math.max(aeCompRange.getLower(), evIndex - delta);
                int evHigh = Math.min(aeCompRange.getUpper(), evIndex + delta);
                List<CaptureRequest> burst = new ArrayList<CaptureRequest>();
                burst.add(buildStillRequest(evLow, true, 0));
                burst.add(buildStillRequest(evIndex, true, 0));
                burst.add(buildStillRequest(evHigh, true, 0));
                session.captureBurst(burst, null, camHandler);
            } else {
                postStatus("Zapisuję " + PhotoProcessor.MODE_LABELS[pendingMode] + "...");
                // Direct HQ keeps sensorOrientation in EXIF; FILM/B&W rotate during processing
                int orient = (pendingMode == PhotoProcessor.MODE_HQ) ? sensorOrientation : 0;
                session.capture(buildStillRequest(evIndex, true, orient), null, camHandler);
            }
        } catch (Exception e) {
            unlockAndResumePreview();
            postStatus("Błąd zdjęcia");
        }
    }

    private CaptureRequest buildStillRequest(int evComp, boolean highQualityNr, int jpegOrient) throws Exception {
        CaptureRequest.Builder b = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
        b.addTarget(imageReader.getSurface());
        b.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
        if (hasAutofocus) {
            b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        }
        b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evComp);
        b.set(CaptureRequest.SCALER_CROP_REGION, computeZoomRect(currentZoom));
        b.set(CaptureRequest.JPEG_ORIENTATION, jpegOrient);
        b.set(CaptureRequest.JPEG_QUALITY, (byte) 98);

        // Full Camera2 LEVEL_3 quality pipeline!
        b.set(CaptureRequest.NOISE_REDUCTION_MODE, highQualityNr
                ? CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                : CaptureRequest.NOISE_REDUCTION_MODE_FAST);
        b.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY);
        b.set(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_HIGH_QUALITY);
        b.set(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY);
        b.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE);

        applyFlashToBuilder(b, true);
        return b.build();
    }

    private void applyFlashToBuilder(CaptureRequest.Builder b, boolean isStill) {
        if (!useBackCamera || flashMode == FLASH_OFF) {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            b.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF);
        } else if (flashMode == FLASH_ON) {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            if (isStill) b.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_SINGLE);
        } else {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
        }
    }

    private void onCapturedFrame(byte[] jpegBytes) {
        burstFrames.add(jpegBytes);
        if (burstFrames.size() < expectedFrames) return;

        final List<byte[]> snapshot = new ArrayList<byte[]>(burstFrames);
        final int mode = pendingMode;
        final int rot = sensorOrientation;
        burstFrames.clear();
        unlockAndResumePreview();

        postStatus(mode == PhotoProcessor.MODE_NR4 ? "Składam NR 4x..."
                : (mode == PhotoProcessor.MODE_HDR ? "Łączę HDR..." : "Zapisuję..."));

        processingExec.execute(new Runnable() {
            @Override
            public void run() {
                final PhotoProcessor.SaveResult res;
                if (mode == PhotoProcessor.MODE_HQ) {
                    res = PhotoProcessor.saveDirectJpeg(ctx, snapshot.get(0), "HQ");
                } else if (mode == PhotoProcessor.MODE_FILM || mode == PhotoProcessor.MODE_BW) {
                    res = PhotoProcessor.applyLookAndSave(ctx, snapshot.get(0), mode, rot);
                } else {
                    res = PhotoProcessor.fuseAndSave(ctx, snapshot, mode, rot);
                }
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onPhotoReady(res, PhotoProcessor.MODE_LABELS[mode]);
                    }
                });
            }
        });
    }

    private void unlockAndResumePreview() {
        state = ST_PREVIEW;
        if (session == null || previewBuilder == null || camHandler == null) return;
        try {
            if (hasAutofocus) {
                previewBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL);
                session.capture(previewBuilder.build(), null, camHandler);
                previewBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE);
                previewBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            }
            applyPreviewSettings();
        } catch (Exception ignored) {
        }
    }

    private Rect computeZoomRect(float zoom) {
        if (zoom <= 1.01f) return sensorActiveArray;
        int w = sensorActiveArray.width();
        int h = sensorActiveArray.height();
        int cw = Math.round(w / zoom);
        int ch = Math.round(h / zoom);
        int l = (w - cw) / 2;
        int t = (h - ch) / 2;
        return new Rect(l, t, l + cw, t + ch);
    }

    private void configureMainTransform() {
        if (mainTv == null || mainTv.getWidth() <= 0 || mainTv.getHeight() <= 0) return;
        int vw = mainTv.getWidth(), vh = mainTv.getHeight();
        float pw = previewSize.getHeight();
        float ph = previewSize.getWidth();
        float viewRatio = (float) vw / vh;
        float prevRatio = pw / ph;
        float sx = 1f, sy = 1f;
        if (prevRatio > viewRatio) sx = prevRatio / viewRatio;
        else sy = viewRatio / prevRatio;
        Matrix m = new Matrix();
        m.setScale(sx, sy, vw / 2f, vh / 2f);
        mainTv.setTransform(m);
    }

    private void configureCoverTransform() {
        if (coverTv == null || coverTv.getWidth() <= 0 || coverTv.getHeight() <= 0) return;
        int vw = coverTv.getWidth(), vh = coverTv.getHeight();
        float pw = previewSize.getHeight();
        float ph = previewSize.getWidth();
        float sx = 1f, sy = ph / pw;
        Matrix m = new Matrix();
        // When the flip lid is OPEN, rear camera is upright (no 180 flip!) -> just mirror horizontally!
        m.setScale(-sx, sy, vw / 2f, vh / 2f);
        coverTv.setTransform(m);
    }

    private void postStatus(final String s) {
        mainHandler.post(new Runnable() { @Override public void run() { listener.onStatus(s); } });
    }

    private void notifySpecs() {
        mainHandler.post(new Runnable() {
            @Override public void run() { listener.onCameraSpecs(useBackCamera, currentZoom, evIndex, aeCompStep); }
        });
    }
}
