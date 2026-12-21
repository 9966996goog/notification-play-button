package com.muse996.listenbar.lite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ControlReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null) {
            ListenService.handleAction(intent.getAction());
        }
    }
}
