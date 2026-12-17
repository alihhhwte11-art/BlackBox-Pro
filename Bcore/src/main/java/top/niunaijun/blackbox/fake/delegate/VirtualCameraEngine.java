package top.niunaijun.blackbox.fake.delegate;

import android.media.MediaPlayer;
import android.os.Environment;
import android.util.Log;
import android.view.Surface;

import java.io.File;
import java.util.WeakHashMap;

public class VirtualCameraEngine {
    private static final String TAG = "VirtualCameraEngine";
    private static final WeakHashMap<Surface, MediaPlayer> sActivePlayers = new WeakHashMap<>();

    public static void install() {
        Log.i(TAG, "Built-in Virtual Camera Engine ready.");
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

            // منع إعادة التشغيل المتكرر على نفس السطح (سبب الرعشة)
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
                    mp.start();
                    Log.i(TAG, "Smoothly playing virtual video on surface.");
                } catch (Throwable ignored) {}
            });
            player.prepareAsync();
            sActivePlayers.put(surface, player);
        } catch (Throwable e) {
            Log.e(TAG, "Error playing virtual video: " + e.getMessage());
        }
    }
}
