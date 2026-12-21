package com.muse996.listenbar.lite;

import android.content.Intent;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class ListenService extends NotificationListenerService {
    public static final String FANQIE_PACKAGE = Engine.FANQIE_PACKAGE;
    public static final String HONGGUO_PACKAGE = Engine.HONGGUO_PACKAGE;

    public static void handleAction(String action) {
        Engine.handleAction(action);
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Engine.get(this).start();
        tryStartAlive();
    }

    @Override
    public void onListenerDisconnected() {
        // 不停引擎：前台服务可能还在靠它干活，引擎自己会清掉失效通知
        super.onListenerDisconnected();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn != null && Engine.get(this).isTarget(sbn.getPackageName())) {
            Engine.get(this).start();
            tryStartAlive();
        }
    }

    private void tryStartAlive() {
        try {
            startForegroundService(new Intent(this, AliveService.class));
        } catch (Exception ignored) {
        }
    }
}
