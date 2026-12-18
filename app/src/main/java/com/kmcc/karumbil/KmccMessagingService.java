package com.kmcc.karumbil;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class KmccMessagingService extends FirebaseMessagingService {
    @Override
    public void onMessageReceived(RemoteMessage msg) {
        Map<String, String> d = msg.getData();
        String title = d.get("title");
        String body = d.get("body");
        String ch = d.get("channel");
        if (body == null && msg.getNotification() != null) {
            title = msg.getNotification().getTitle();
            body = msg.getNotification().getBody();
        }
        if (body == null) return;
        if (ch == null) ch = NotifHelper.CH_NOTICE;
        SharedPreferences sp = getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
        boolean on = NotifHelper.CH_APPROVE.equals(ch) ? sp.getBoolean("n_appr", true) : sp.getBoolean("n_notice", true);
        if (!on) return;
        NotifHelper.ensureChannels(this);
        NotifHelper.show(this, ch, (int) (System.currentTimeMillis() & 0x7fffffff),
                title == null ? "KMCC Karumbil" : title, body);
    }
}
