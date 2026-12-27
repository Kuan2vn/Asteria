package com.limelight;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.WindowManager;

import java.lang.reflect.Method;

/** Lets the PC have Alt+Tab, the Windows key and the other shortcuts that Android would keep for itself. */
public final class KeyboardCapture {
    private KeyboardCapture() {
    }

    /** New in Android 16 QPR2 (API 36.1), called by name because the app is compiled against 36.0. */
    private static Method method() {
        if (Build.VERSION.SDK_INT < 36) return null;
        try {
            return WindowManager.LayoutParams.class.getMethod("setKeyboardCaptureEnabled", boolean.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** Whether Android can do it by itself, so that the accessibility service is not needed. */
    public static boolean isBuiltIn() {
        return method() != null;
    }

    public static void set(Activity activity, boolean on) {
        Method method = method();
        if (method == null) {
            setOnSamsung(activity, on);
            return;
        }
        try {
            WindowManager.LayoutParams params = activity.getWindow().getAttributes();
            method.invoke(params, on);
            activity.getWindow().setAttributes(params);
        } catch (ReflectiveOperationException e) {
            LimeLog.warning("Keyboard capture: " + e);
        }
    }

    /** An interface of some Samsung devices for the same purpose. */
    private static void setOnSamsung(Activity activity, boolean on) {
        try {
            Class<?> type = Class.forName("com.samsung.android.view.SemWindowManager");
            Object manager = type.getMethod("getInstance").invoke(null);
            if (manager != null) {
                type.getDeclaredMethod("requestMetaKeyEvent", ComponentName.class, boolean.class)
                        .invoke(manager, activity.getComponentName(), on);
            }
        } catch (ClassNotFoundException e) {
            // Not a Samsung device
        } catch (ReflectiveOperationException e) {
            LimeLog.warning("Meta key capture: " + e);
        }
    }

    /** Whether the user has turned on the service that does it on older versions of Android. */
    public static boolean isServiceOn(Context context) {
        String services = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return services != null && services.contains(context.getPackageName() + "/");
    }
}
