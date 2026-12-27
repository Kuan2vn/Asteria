package com.limelight;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import androidx.core.app.NotificationCompat;

/**
 * Tells Android that the stream is still in use after its window has gone. Without it the app is frozen within
 * seconds and the PC gives up. {@link Game} keeps the connection and decides when it is over.
 */
public class StreamKeeper extends Service {
    private static final String CHANNEL = "hidden_stream", EXTRA_PC = "pc", EXTRA_MINUTES = "minutes", ACTION_END = "end";
    private static final int ID = 74;

    private PowerManager.WakeLock wakeLock;

    static void start(Context context, String pc, int minutes) {
        try {
            context.startService(new Intent(context, StreamKeeper.class).putExtra(EXTRA_PC, pc).putExtra(EXTRA_MINUTES, minutes));
        } catch (IllegalStateException e) {
            // Too late for Android. The stream lives as long as the app does, and connects again if that was too short.
            LimeLog.warning("Cannot keep the app running: " + e);
        }
    }

    static void stop(Context context) {
        context.stopService(new Intent(context, StreamKeeper.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (ACTION_END.equals(intent.getAction())) {
            if (Game.instance != null) {
                Game.instance.endHidden();
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        int minutes = intent.getIntExtra(EXTRA_MINUTES, 1);
        try {
            Notification notification = notification(intent.getStringExtra(EXTRA_PC), minutes);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } else {
                startForeground(ID, notification);
            }
        } catch (IllegalStateException | SecurityException e) {
            LimeLog.warning("Cannot keep the app running: " + e);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (wakeLock == null) {
            wakeLock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Artemis:hidden");
            wakeLock.setReferenceCounted(false);
        }
        wakeLock.acquire((minutes + 1) * 60_000L);
        return START_NOT_STICKY;
    }

    private Notification notification(String pc, int minutes) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, getString(R.string.hidden_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.app_icon)
                .setContentTitle(getString(R.string.hidden_title, pc == null ? "PC" : pc))
                .setContentText(getResources().getQuantityString(R.plurals.hidden_text, minutes, minutes))
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, Game.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags))
                .addAction(0, getString(R.string.hidden_end), PendingIntent.getService(this, 0,
                        new Intent(this, StreamKeeper.class).setAction(ACTION_END), flags))
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (wakeLock != null) {
            wakeLock.release();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
