package com.mundo.fake.delegate;

import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import com.mundo.env.android.app.BRIServiceConnectionO;
import com.mundo.utils.compat.BuildCompat;

public class ServiceConnectionDelegate extends IServiceConnection.Stub {
    private static final Map<IBinder, IServiceConnection> sServiceConnectDelegate = new HashMap<>();
    private final IServiceConnection mConn;
    private final ComponentName mComponentName;

    private ServiceConnectionDelegate(IServiceConnection mConn, ComponentName targetComponent) {
        this.mConn = mConn;
        this.mComponentName = targetComponent;
    }

    public static IServiceConnection getDelegate(IBinder iBinder) {
        return sServiceConnectDelegate.get(iBinder);
    }

    public static IServiceConnection createProxy(IServiceConnection base, Intent intent) {
        final IBinder iBinder = base.asBinder();
        IServiceConnection delegate = sServiceConnectDelegate.get(iBinder);
        if (delegate == null) {
            try {
                iBinder.linkToDeath(new IBinder.DeathRecipient() {
                    @Override
                    public void binderDied() {
                        sServiceConnectDelegate.remove(iBinder);
                        iBinder.unlinkToDeath(this, 0);
                    }
                }, 0);
            } catch (RemoteException e) {
                e.printStackTrace();
            }
            final ServiceConnectionDelegate target = new ServiceConnectionDelegate(base, intent.getComponent());
            delegate = (IServiceConnection) Proxy.newProxyInstance(
                    IServiceConnection.class.getClassLoader(),
                    new Class[]{IServiceConnection.class},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                            if ("connected".equals(method.getName()) && args != null && args.length >= 2) {
                                boolean dead = args.length >= 3 && args[args.length - 1] instanceof Boolean ? (Boolean) args[args.length - 1] : false;
                                target.connected((ComponentName) args[0], (IBinder) args[1], dead);
                                return null;
                            }
                            return method.invoke(target, args);
                        }
                    }
            );
            sServiceConnectDelegate.put(iBinder, delegate);
        }
        return delegate;
    }

    @Override
    public void connected(ComponentName name, IBinder service) throws RemoteException {
        connected(name, service, false);
    }

    public void connected(ComponentName name, IBinder service, boolean dead) throws RemoteException {
        if (service != null && name != null) {
            String pkgName = name.getPackageName();
            if ("com.google.android.gms".equals(pkgName) || "com.google.android.gsf".equals(pkgName)) {
                service = new GmsBinderProxy(service);
            }
        }
        if (BuildCompat.isOreo()) {
            ComponentName targetName = mComponentName != null ? mComponentName : name;
            BRIServiceConnectionO.get(mConn).connected(targetName, service, dead);
        } else {
            mConn.connected(name, service);
        }
    }
}
