package top.niunaijun.blackbox.fake.service;

import android.graphics.SurfaceTexture;
import android.os.IBinder;
import android.os.IInterface;
import android.view.Surface;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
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
            me.weishu.reflection.Reflection.unseal(BlackBoxCore.getContext());
        } catch (Throwable ignored) {}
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
                        if (args != null && VirtualCameraEngine.getVideoFile() != null) {
                            for (int i = 0; i < args.length; i++) {
                                Object arg = args[i];
                                if (arg == null) continue;
                                if (arg instanceof Surface) {
                                    Surface real = (Surface) arg;
                                    VirtualCameraEngine.playVideoOnSurface(real);
                                    args[i] = createDummySurface();
                                } else {
                                    extractAndReplaceAllSurfaces(arg);
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                    return method.invoke(realDeviceUser, args);
                }
            );
        } catch (Throwable e) {
            return realDeviceUser;
        }
    }

    private static Surface createDummySurface() {
        SurfaceTexture dummyTex = new SurfaceTexture(0);
        dummyTex.setDefaultBufferSize(1280, 720);
        return new Surface(dummyTex);
    }

    @SuppressWarnings("unchecked")
    private static void extractAndReplaceAllSurfaces(Object obj) {
        if (obj == null) return;
        Class<?> clazz = obj.getClass();
        while (clazz != null && clazz != Object.class) {
            try {
                for (Field f : clazz.getDeclaredFields()) {
                    f.setAccessible(true);
                    Object val = f.get(obj);
                    if (val instanceof Surface) {
                        Surface real = (Surface) val;
                        VirtualCameraEngine.playVideoOnSurface(real);
                        f.set(obj, createDummySurface());
                    } else if (val instanceof List) {
                        List<Object> list = (List<Object>) val;
                        for (int j = 0; j < list.size(); j++) {
                            Object item = list.get(j);
                            if (item instanceof Surface) {
                                Surface real = (Surface) item;
                                VirtualCameraEngine.playVideoOnSurface(real);
                                list.set(j, createDummySurface());
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
            clazz = clazz.getSuperclass();
        }
    }
}
