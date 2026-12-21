package com.muse996.listenbar.lite;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

public class AliveService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int noSessionChecks;

    @Override
    public void onCreate() {
        super.onCreate();
        Engine engine = Engine.get(this);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(Engine.FOREGROUND_ID, engine.foregroundNotification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(Engine.FOREGROUND_ID, engine.foregroundNotification());
            }
        } catch (Exception ignored) {
        }
        engine.onNoSession = new Runnable() {
            @Override
            public void run() {
                // 连续几次都没检测到听书就自己停掉，不留常驻通知
                noSessionChecks++;
                if (noSessionChecks >= 3) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            stopForeground(STOP_FOREGROUND_REMOVE);
                            stopSelf();
                        }
                    });
                }
            }
        };
        engine.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        noSessionChecks = 0;
        Engine.get(this).start();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
