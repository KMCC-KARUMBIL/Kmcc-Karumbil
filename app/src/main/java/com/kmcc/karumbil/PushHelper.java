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

    /** v45: server-provided extra topics (area / country / role). Diff-synced; "all_notices", "m_*" and "admins" are handled by sync(). */
    public static void syncTopics(Context c, java.util.List<String> wanted) {
        if (!ready(c)) return;
        try {
            SharedPreferences sp = c.getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
            FirebaseMessaging fm = FirebaseMessaging.getInstance();
            java.util.Set<String> now = new java.util.HashSet<>();
            for (String t : wanted) {
                if (t == null) continue;
                t = t.trim();
                if (t.isEmpty() || t.equals("all_notices") || t.equals("admins") || t.startsWith("m_")) continue;
                if (!t.matches("[a-zA-Z0-9_\\-.~%]{1,100}")) continue;
                now.add(t);
            }
            String oldCsv = sp.getString("topics_extra", "");
            java.util.Set<String> old = new java.util.HashSet<>();
            if (!oldCsv.isEmpty()) java.util.Collections.addAll(old, oldCsv.split(","));
            for (String t : old) if (!now.contains(t)) fm.unsubscribeFromTopic(t);
            for (String t : now) if (!old.contains(t)) fm.subscribeToTopic(t);
            sp.edit().putString("topics_extra", android.text.TextUtils.join(",", now)).apply();
        } catch (Exception ignored) {
        }
    }

    public static void clearTopics(Context c) {
        syncTopics(c, new java.util.ArrayList<String>());
    }
}
