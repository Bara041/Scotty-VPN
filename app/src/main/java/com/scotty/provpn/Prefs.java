package com.scotty.provpn;

import android.content.Context;
import android.content.SharedPreferences;

/** Tiny wrapper around SharedPreferences. */
final class Prefs {
    static final String ONBOARDED = "onboarded";
    static final String DARK = "dark";
    static final String AUTOCONNECT = "autoconnect";
    static final String AUTOUPDATE = "autoupdate";
    static final String DNS_MODE = "dns_mode";      // auto, cloudflare, google, quad9, adguard, custom
    static final String DNS1 = "dns1";
    static final String DNS2 = "dns2";
    static final String MTU = "mtu";
    static final String KEEPALIVE = "keepalive";
    static final String UPDATE_URL = "update_url";
    static final String SELECTED = "selected";
    static final String MODE = "mode";
    static final String PRIV = "priv_key";
    static final String PUB = "pub_key";
    static final String SERVERS_JSON = "servers_json";
    static final String USER_SERVERS = "user_servers";
    static final String USAGE = "usage";
    static final String TOTAL_RX = "total_rx";
    static final String TOTAL_TX = "total_tx";
    static final String SESSIONS = "sessions";
    static final String PEAK_DOWN = "peak_down";
    static final String PEAK_UP = "peak_up";
    static final String BANK_DAY = "bank_day";
    static final String BANK_MS = "bank_ms";
    static final String BONUS_AT = "bonus_at";

    private static SharedPreferences sp;

    private Prefs() {}

    static void init(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("scotty", Context.MODE_PRIVATE);
    }

    static String get(String k, String d) { return sp.getString(k, d); }
    static void put(String k, String v) { sp.edit().putString(k, v).apply(); }
    static boolean getBool(String k, boolean d) { return sp.getBoolean(k, d); }
    static void putBool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    static int getInt(String k, int d) { return sp.getInt(k, d); }
    static void putInt(String k, int v) { sp.edit().putInt(k, v).apply(); }
    static long getLong(String k, long d) { return sp.getLong(k, d); }
    static void putLong(String k, long v) { sp.edit().putLong(k, v).apply(); }
    static float getFloat(String k, float d) { return sp.getFloat(k, d); }
    static void putFloat(String k, float v) { sp.edit().putFloat(k, v).apply(); }
    static void remove(String k) { sp.edit().remove(k).apply(); }
    static void clearAll() { sp.edit().clear().apply(); }
    static SharedPreferences raw() { return sp; }
}
