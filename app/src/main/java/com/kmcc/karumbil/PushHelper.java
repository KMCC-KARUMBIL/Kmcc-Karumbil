package com.kmcc.karumbil;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;

public final class PushHelper {
    private PushHelper() {}

    public static boolean ready(Context c) {
        try {
            return !FirebaseApp.getApps(c).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public static void sync(Context c, String phone, String role) {
        if (!ready(c)) return;
        try {
            SharedPreferences sp = c.getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
            FirebaseMessaging fm = FirebaseMessaging.getInstance();
            String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
            String old = sp.getString("topic_member", "");
            if (!old.equals(digits)) {
                if (!old.isEmpty()) fm.unsubscribeFromTopic("m_" + old);
                if (!digits.isEmpty()) fm.subscribeToTopic("m_" + digits);
                sp.edit().putString("topic_member", digits).apply();
            }
            fm.subscribeToTopic("all_notices");
            boolean admin = "Admin".equals(role) || "Sub-Admin".equals(role) || "Coordinator".equals(role);
            boolean was = sp.getBoolean("topic_admin", false);
            if (admin && !was) {
                fm.subscribeToTopic("admins");
                sp.edit().putBoolean("topic_admin", true).apply();
            } else if (!admin && was) {
                fm.unsubscribeFromTopic("admins");
                sp.edit().putBoolean("topic_admin", false).apply();
            }
        } catch (Exception ignored) {
        }
    }
}
