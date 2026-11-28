package com.scotty.provpn;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class NotifReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && Notif.ACTION_DISCONNECT.equals(intent.getAction())) {
            VpnController.get(context).disconnect();
        }
    }
}
