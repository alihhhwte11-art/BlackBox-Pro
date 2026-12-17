package top.niunaijun.blackbox.fake.delegate;

import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Environment;
import android.util.Log;
import android.view.Surface;

import java.io.File;
import java.lang.reflect.Method;

public class VirtualCameraEngine {
    private static final String TAG = "VirtualCameraEngine";
    private static MediaPlayer sPlayer;
    private static boolean sInstalled = false;

    public static void install() {
        if (sInstalled) return;
        sInstalled = true;
        Log.i(TAG, "Initializing built-in Virtual Camera Engine...");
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

    public static void playVideoOnSurface(Surface surface) {
        try {
            File videoFile = getVideoFile();
            if (videoFile == null || surface == null || !surface.isValid()) return;

            if (sPlayer != null) {
                try { sPlayer.stop(); sPlayer.release(); } catch (Throwable ignored) {}
            }
            sPlayer = new MediaPlayer();
            sPlayer.setDataSource(videoFile.getAbsolutePath());
            sPlayer.setSurface(surface);
            sPlayer.setLooping(true);
            float vol = isSoundEnabled() ? 1.0f : 0.0f;
            sPlayer.setVolume(vol, vol);
            sPlayer.prepare();
            sPlayer.start();
            Log.i(TAG, "Playing virtual video on camera surface: " + videoFile.getAbsolutePath());
        } catch (Throwable e) {
            Log.e(TAG, "Error playing virtual video: " + e.getMessage());
        }
    }
}
