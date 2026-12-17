package top.niunaijun.blackbox.fake.service;

import android.graphics.SurfaceTexture;
import android.os.IBinder;
import android.os.IInterface;
import android.view.Surface;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.fake.delegate.VirtualCameraEngine;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.hook.ProxyMethod;
import top.niunaijun.blackbox.utils.Reflector;
import top.niunaijun.blackbox.utils.Slog;

public class VirtualCameraProxy extends BinderInvocationStub {
    public static final String TAG = "VirtualCameraProxy";
    private static final String CAMERA_SERVICE = "media.camera";

    public VirtualCameraProxy() {
        super(BRServiceManager.get().getService(CAMERA_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(CAMERA_SERVICE);
        if (binder == null) return null;
        try {
            Object iface = Reflector.on("android.hardware.ICameraService$Stub").call("asInterface", binder);
            if (iface instanceof IInterface) return iface;
        } catch (Throwable e) {
            Slog.e(TAG, "Failed to get ICameraService: " + e.getMessage());
        }
        return null;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(CAMERA_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("connect")
    public static class Connect extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object cameraClient = method.invoke(who, args);
            try {
                if (cameraClient != null && VirtualCameraEngine.getVideoFile() != null) {
                    return wrapCamera1Client(cameraClient);
                }
            } catch (Throwable ignored) {}
            return cameraClient;
        }
    }

    @ProxyMethod("connectLegacy")
    public static class ConnectLegacy extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object cameraClient = method.invoke(who, args);
            try {
                if (cameraClient != null && VirtualCameraEngine.getVideoFile() != null) {
                    return wrapCamera1Client(cameraClient);
                }
            } catch (Throwable ignored) {}
            return cameraClient;
        }
    }

    @ProxyMethod("connectDevice")
    public static class ConnectDevice extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object deviceUser = method.invoke(who, args);
            try {
                if (deviceUser != null && VirtualCameraEngine.getVideoFile() != null) {
                    return wrapCameraDeviceUser(deviceUser);
                }
            } catch (Throwable ignored) {}
            return deviceUser;
        }
    }

    private static Object wrapCamera1Client(final Object realClient) {
        try {
            Class<?>[] interfaces = realClient.getClass().getInterfaces();
            if (interfaces.length == 0) return realClient;

            return Proxy.newProxyInstance(
                realClient.getClass().getClassLoader(),
                interfaces,
                (proxy, method, args) -> {
                    try {
                        String name = method.getName();
                        if (("setPreviewTarget".equals(name) || "setPreviewDisplay".equals(name)) && args != null && args.length > 0 && args[0] instanceof Surface) {
                            File video = VirtualCameraEngine.getVideoFile();
                            if (video != null) {
                                Surface realSurface = (Surface) args[0];
                                VirtualCameraEngine.playVideoOnSurface(realSurface);
                                // تمرير سطح وهمي للكاميرا الحقيقية لمنع التضارب والانهيار
                                SurfaceTexture dummyTex = new SurfaceTexture(0);
                                dummyTex.setDefaultBufferSize(1280, 720);
                                args[0] = new Surface(dummyTex);
                            }
                        }
                    } catch (Throwable ignored) {}
                    return method.invoke(realClient, args);
                }
            );
        } catch (Throwable e) {
            return realClient;
        }
    }

    private static Object wrapCameraDeviceUser(final Object realDeviceUser) {
        try {
            Class<?>[] interfaces = realDeviceUser.getClass().getInterfaces();
            if (interfaces.length == 0) return realDeviceUser;

            return Proxy.newProxyInstance(
                realDeviceUser.getClass().getClassLoader(),
                interfaces,
                (proxy, method, args) -> {
                    try {
                        String name = method.getName();
                        if ("createStream".equals(name) && args != null && args.length > 0 && args[0] != null) {
                            File video = VirtualCameraEngine.getVideoFile();
                            if (video != null) {
                                Surface targetSurface = extractAndReplaceSurface(args[0]);
                                if (targetSurface != null) {
                                    VirtualCameraEngine.playVideoOnSurface(targetSurface);
                                    Slog.i(TAG, "VCam safely hooked Camera2 stream!");
                                }
                            }
                        }
                    } catch (Throwable e) {
                        Slog.e(TAG, "Safe catch in createStream: " + e.getMessage());
                    }
                    return method.invoke(realDeviceUser, args);
                }
            );
        } catch (Throwable e) {
            return realDeviceUser;
        }
    }

    @SuppressWarnings("unchecked")
    private static Surface extractAndReplaceSurface(Object outputConfig) {
        try {
            SurfaceTexture dummyTex = new SurfaceTexture(0);
            dummyTex.setDefaultBufferSize(1280, 720);
            Surface dummySurface = new Surface(dummyTex);

            for (Field f : outputConfig.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                Object val = f.get(outputConfig);
                if (val instanceof Surface) {
                    Surface real = (Surface) val;
                    f.set(outputConfig, dummySurface);
                    return real;
                }
                if (val instanceof java.util.List) {
                    java.util.List<Object> list = (java.util.List<Object>) val;
                    if (!list.isEmpty() && list.get(0) instanceof Surface) {
                        Surface real = (Surface) list.get(0);
                        list.set(0, dummySurface);
                        return real;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
