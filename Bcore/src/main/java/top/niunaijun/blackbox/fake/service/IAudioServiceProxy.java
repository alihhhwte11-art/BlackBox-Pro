package top.niunaijun.blackbox.fake.service;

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

    // اعتراض اتصال الكاميرا الحديثة (Camera2 - المستخدمة في واتساب وتيليجرام وفيسبوك)
    @ProxyMethod("connectDevice")
    public static class ConnectDevice extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object deviceUser = method.invoke(who, args);
            if (deviceUser != null && VirtualCameraEngine.getVideoFile() != null) {
                return wrapCameraDeviceUser(deviceUser);
            }
            return deviceUser;
        }
    }

    // تغليف ICameraDeviceUser لالتقاط سطح العرض (Surface) وتشغيل الفيديو عليه
    private static Object wrapCameraDeviceUser(final Object realDeviceUser) {
        try {
            Class<?>[] interfaces = realDeviceUser.getClass().getInterfaces();
            if (interfaces.length == 0) return realDeviceUser;

            return Proxy.newProxyInstance(
                realDeviceUser.getClass().getClassLoader(),
                interfaces,
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("createStream".equals(name) && args != null && args.length > 0 && args[0] != null) {
                        File video = VirtualCameraEngine.getVideoFile();
                        if (video != null) {
                            Surface targetSurface = extractSurfaceFromOutputConfig(args[0]);
                            if (targetSurface != null) {
                                VirtualCameraEngine.playVideoOnSurface(targetSurface);
                                Slog.i(TAG, "VCam intercepted Camera2 stream Surface!");
                            }
                        }
                    }
                    return method.invoke(realDeviceUser, args);
                }
            );
        } catch (Throwable e) {
            Slog.e(TAG, "Error wrapping ICameraDeviceUser: " + e.getMessage());
            return realDeviceUser;
        }
    }

    private static Surface extractSurfaceFromOutputConfig(Object outputConfig) {
        try {
            Method getSurfaces = outputConfig.getClass().getMethod("getSurfaces");
            Object listObj = getSurfaces.invoke(outputConfig);
            if (listObj instanceof java.util.List) {
                java.util.List<?> list = (java.util.List<?>) listObj;
                if (!list.isEmpty() && list.get(0) instanceof Surface) {
                    return (Surface) list.get(0);
                }
            }
        } catch (Throwable ignored) {}

        try {
            for (Field f : outputConfig.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                Object val = f.get(outputConfig);
                if (val instanceof Surface) return (Surface) val;
                if (val instanceof java.util.List) {
                    java.util.List<?> list = (java.util.List<?>) val;
                    if (!list.isEmpty() && list.get(0) instanceof Surface) {
                        return (Surface) list.get(0);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
