package top.niunaijun.blackbox.fake.delegate;

import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.media.ImageReader;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import top.canyie.pine.Pine;
import top.canyie.pine.PineConfig;
import top.canyie.pine.callback.MethodHook;

public class VirtualCameraEngine {
    private static final String TAG = "VirtualCameraEngine";
    private static final WeakHashMap<Surface, MediaPlayer> sActivePlayers = new WeakHashMap<>();
    private static boolean sInstalled = false;

    public static synchronized void install() {
        if (sInstalled) return;
        sInstalled = true;
        try {
            PineConfig.debug = false;
            PineConfig.debuggable = false;

            // 1. اعتراض الكاميرا الكلاسيكية (Camera1 - setPreviewTexture)
            Method setPreviewTex = Camera.class.getDeclaredMethod("setPreviewTexture", SurfaceTexture.class);
            Pine.hook(setPreviewTex, new MethodHook() {
                @Override
                public void beforeCall(Pine.CallFrame callFrame) {
                    File video = getVideoFile();
                    if (video != null && callFrame.args[0] instanceof SurfaceTexture) {
                        Surface realSurface = new Surface((SurfaceTexture) callFrame.args[0]);
                        playVideoOnSurface(realSurface);
                        SurfaceTexture dummy = new SurfaceTexture(0);
                        dummy.setDefaultBufferSize(1280, 720);
                        callFrame.args[0] = dummy;
                        Log.i(TAG, "Pine hooked Camera1 setPreviewTexture!");
                    }
                }
            });

            // 2. اعتراض الكاميرا الكلاسيكية (Camera1 - setPreviewDisplay)
            Method setPreviewDisp = Camera.class.getDeclaredMethod("setPreviewDisplay", SurfaceHolder.class);
            Pine.hook(setPreviewDisp, new MethodHook() {
                @Override
                public void beforeCall(Pine.CallFrame callFrame) {
                    File video = getVideoFile();
                    if (video != null && callFrame.args[0] instanceof SurfaceHolder) {
                        Surface realSurface = ((SurfaceHolder) callFrame.args[0]).getSurface();
                        playVideoOnSurface(realSurface);
                        callFrame.setResult(null);
                        Log.i(TAG, "Pine hooked Camera1 setPreviewDisplay!");
                    }
                }
            });

            // 3. اعتراض الكاميرا الحديثة (Camera2 - createCaptureSession بالطريقة الكلاسيكية)
            Class<?> camImpl = Class.forName("android.hardware.camera2.impl.CameraDeviceImpl");
            for (Method m : camImpl.getDeclaredMethods()) {
                if ("createCaptureSession".equals(m.getName())) {
                    Pine.hook(m, new MethodHook() {
                        @Override
                        public void beforeCall(Pine.CallFrame callFrame) {
                            File video = getVideoFile();
                            if (video == null || callFrame.args == null) return;
                            for (int i = 0; i < callFrame.args.length; i++) {
                                Object arg = callFrame.args[i];
                                if (arg instanceof List) {
                                    List<?> list = (List<?>) arg;
                                    List<Surface> dummyList = new ArrayList<>();
                                    boolean hooked = false;
                                    for (Object item : list) {
                                        if (item instanceof Surface) {
                                            playVideoOnSurface((Surface) item);
                                            dummyList.add(createDummySurface());
                                            hooked = true;
                                        }
                                    }
                                    if (hooked) {
                                        callFrame.args[i] = dummyList;
                                        Log.i(TAG, "Pine hooked Camera2 List<Surface>!");
                                    }
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && arg instanceof SessionConfiguration) {
                                    SessionConfiguration sc = (SessionConfiguration) arg;
                                    List<OutputConfiguration> newConfigs = new ArrayList<>();
                                    for (OutputConfiguration oc : sc.getOutputConfigurations()) {
                                        Surface s = oc.getSurface();
                                        if (s != null) {
                                            playVideoOnSurface(s);
                                            newConfigs.add(new OutputConfiguration(createDummySurface()));
                                        }
                                    }
                                    if (!newConfigs.isEmpty()) {
                                        SessionConfiguration newSc = new SessionConfiguration(
                                            sc.getSessionType(), newConfigs, sc.getExecutor(), sc.getStateCallback()
                                        );
                                        callFrame.args[i] = newSc;
                                        Log.i(TAG, "Pine hooked Camera2 SessionConfiguration!");
                                    }
                                }
                            }
                        }
                    });
                }
            }
            Log.i(TAG, "Pine Virtual Camera Hooks installed successfully!");
        } catch (Throwable e) {
            Log.e(TAG, "Pine hook init error: " + e.getMessage());
        }
    }

    private static Surface createDummySurface() {
        SurfaceTexture dummy = new SurfaceTexture(0);
        dummy.setDefaultBufferSize(1280, 720);
        return new Surface(dummy);
    }

    public static File getVideoFile() {
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1");
        if (new File(dir, "disable.jpg").exists()) return null;
        File video = new File(dir, "virtual.mp4");
        return video.exists() ? video : null;
    }

    public static boolean isSoundEnabled() {
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1");
        return new File(dir, "no-silent.jpg").exists();
    }

    public static synchronized void playVideoOnSurface(Surface surface) {
        try {
            File videoFile = getVideoFile();
            if (videoFile == null || surface == null || !surface.isValid()) return;

            Iterator<Map.Entry<Surface, MediaPlayer>> it = sActivePlayers.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Surface, MediaPlayer> entry = it.next();
                Surface s = entry.getKey();
                if (s == null || !s.isValid()) {
                    try { entry.getValue().release(); } catch (Throwable ignored) {}
                    it.remove();
                }
            }

            MediaPlayer existing = sActivePlayers.get(surface);
            if (existing != null) {
                try {
                    if (existing.isPlaying()) return;
                    existing.release();
                } catch (Throwable ignored) {}
            }

            MediaPlayer player = new MediaPlayer();
            player.setDataSource(videoFile.getAbsolutePath());
            player.setSurface(surface);
            player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            player.setLooping(true);
            float vol = isSoundEnabled() ? 1.0f : 0.0f;
            player.setVolume(vol, vol);
            player.setOnPreparedListener(mp -> {
                try {
                    if (surface.isValid()) mp.start();
                } catch (Throwable ignored) {}
            });
            player.setOnErrorListener((mp, what, extra) -> true);
            player.prepareAsync();
            sActivePlayers.put(surface, player);
        } catch (Throwable e) {
            Log.e(TAG, "Error playing virtual video: " + e.getMessage());
        }
    }
}
