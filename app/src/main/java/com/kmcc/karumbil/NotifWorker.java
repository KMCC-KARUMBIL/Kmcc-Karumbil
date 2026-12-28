package com.kmcc.karumbil;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class NotifWorker extends Worker {
    public NotifWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        SharedPreferences sp = c.getSharedPreferences("kmcc_prefs", Context.MODE_PRIVATE);
        String phone = sp.getString("phone", "");
        String api = sp.getString("api", "");
        boolean nNotice = sp.getBoolean("n_notice", true);
        boolean nAppr = sp.getBoolean("n_appr", true);
        if (phone.isEmpty() || !api.startsWith("https://")) return Result.success();
        if (!nNotice && !nAppr) {
            sp.edit().remove("last_status").remove("last_notice").remove("last_msg").remove("last_pending").apply();
            return Result.success();
        }
        HttpURLConnection conn = null;
        try {
            URL u = new URL(api + "?action=notif&phone=" + URLEncoder.encode(phone, "UTF-8")
                    + "&nk=" + URLEncoder.encode(sp.getString("notif_key", ""), "UTF-8"));
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            if (conn.getResponseCode() != 200) return Result.retry();
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject o = new JSONObject(sb.toString());
            if (!o.optBoolean("ok")) return Result.success();

            SharedPreferences.Editor ed = sp.edit();
            String st = o.optString("status", "");
            String lastSt = sp.getString("last_status", null);
            if (lastSt != null && !lastSt.equals(st) && "Approved".equals(st) && nAppr) {
                NotifHelper.show(c, NotifHelper.CH_APPROVE, 2001, "KMCC Karumbil",
                        "നിങ്ങളുടെ അംഗത്വം അംഗീകരിച്ചു. ഇനി ലോഗിൻ ചെയ്യാം.");
            }
            ed.putString("last_status", st);

            JSONObject lt = o.optJSONObject("latest");
            if (lt != null) {
                int row = lt.optInt("row", 0);
                int last = sp.getInt("last_notice", -1);
                if (last >= 0 && row > last && nNotice) {
                    NotifHelper.show(c, NotifHelper.CH_NOTICE, 2002, "പുതിയ അറിയിപ്പ്", lt.optString("title", ""));
                }
                ed.putInt("last_notice", row);
            }
            JSONObject mg = o.optJSONObject("msg");
            if (mg != null) {
                int mrow = mg.optInt("row", 0);
                int lastM = sp.getInt("last_msg", -1);
                if (lastM >= 0 && mrow > lastM && nNotice) {
                    NotifHelper.show(c, NotifHelper.CH_NOTICE, 2004, "New message", mg.optString("title", ""));
                }
                ed.putInt("last_msg", mrow);
            }
            if (o.has("pending")) {
                int pc = o.optInt("pending", 0);
                int lastP = sp.getInt("last_pending", -1);
                if (lastP >= 0 && pc > lastP && nAppr) {
                    NotifHelper.show(c, NotifHelper.CH_APPROVE, 2003, "അപ്രൂവൽ ബാക്കി",
                            pc + " അപേക്ഷകൾ അംഗീകാരത്തിനായി കാത്തിരിക്കുന്നു.");
                }
                ed.putInt("last_pending", pc);
            }
            ed.apply();
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
