package top.niunaijun.blackbox.fake.service;

import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.os.Build;
import android.view.Surface;
import android.view.SurfaceHolder;

import java.io.File;
import java.lang.reflect.Method;
import java.util.List;

import top.niunaijun.blackbox.fake.delegate.VirtualCameraEngine;
import top.niunaijun.blackbox.fake.hook.ClassInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.hook.ProxyMethod;
import top.niunaijun.blackbox.utils.Slog;

public class VirtualCameraProxy extends ClassInvocationStub {
    public static final String TAG = "VirtualCameraProxy";

    public VirtualCameraProxy() {
        super();
    }

    @Override
    protected Object getWho() {
        return null;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    // 1. اعتراض الكاميرا الكلاسيكية (Camera1 - setPreviewTexture)
    @ProxyMethod("setPreviewTexture")
    public static class SetPreviewTexture extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (who instanceof Camera && args != null && args.length > 0 && args[0] instanceof SurfaceTexture) {
                File video = VirtualCameraEngine.getVideoFile();
                if (video != null) {
                    Surface surface = new Surface((SurfaceTexture) args[0]);
                    VirtualCameraEngine.playVideoOnSurface(surface);
                    Slog.i(TAG, "VCam hooked Camera1 SurfaceTexture!");
                    return null;
                }
            }
            return method.invoke(who, args);
        }
    }

    // 2. اعتراض الكاميرا الكلاسيكية (Camera1 - setPreviewDisplay)
    @ProxyMethod("setPreviewDisplay")
    public static class SetPreviewDisplay extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (who instanceof Camera && args != null && args.length > 0 && args[0] instanceof SurfaceHolder) {
                File video = VirtualCameraEngine.getVideoFile();
                if (video != null) {
                    Surface surface = ((SurfaceHolder) args[0]).getSurface();
                    VirtualCameraEngine.playVideoOnSurface(surface);
                    Slog.i(TAG, "VCam hooked Camera1 SurfaceHolder!");
                    return null;
                }
            }
            return method.invoke(who, args);
        }
    }

    // 3. اعتراض الكاميرا الحديثة (Camera2 - createCaptureSession) التي يستخدمها واتساب وتيليجرام
    @ProxyMethod("createCaptureSession")
    public static class CreateCaptureSession extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (who instanceof CameraDevice && args != null && args.length > 0) {
                File video = VirtualCameraEngine.getVideoFile();
                if (video != null) {
                    if (args[0] instanceof List) {
                        List<?> outputs = (List<?>) args[0];
                        for (Object out : outputs) {
                            if (out instanceof Surface) {
                                VirtualCameraEngine.playVideoOnSurface((Surface) out);
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && out instanceof OutputConfiguration) {
                                Surface s = ((OutputConfiguration) out).getSurface();
                                if (s != null) VirtualCameraEngine.playVideoOnSurface(s);
                            }
                        }
                        Slog.i(TAG, "VCam hooked Camera2 List Session!");
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && args[0] instanceof SessionConfiguration) {
                        SessionConfiguration config = (SessionConfiguration) args[0];
                        for (OutputConfiguration out : config.getOutputConfigurations()) {
                            Surface s = out.getSurface();
                            if (s != null) VirtualCameraEngine.playVideoOnSurface(s);
                        }
                        Slog.i(TAG, "VCam hooked Camera2 SessionConfiguration!");
                    }
                }
            }
            return method.invoke(who, args);
        }
    }
}
