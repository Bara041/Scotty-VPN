package com.scotty.provpn;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Holds the server list: bundled/updated "official" servers plus servers the user imported. */
final class ServerStore {
    private static final List<Server> official = new ArrayList<>();
    private static final List<Server> user = new ArrayList<>();
    static String version = "1.0";
    static int timeLimitMin = 0;   // 0 = unlimited
    static int bonusMin = 30;

    private ServerStore() {}

    static synchronized void load(Context c) {
        String json = Prefs.get(Prefs.SERVERS_JSON, null);
        boolean ok = false;
        if (json != null) {
            try { parse(json); ok = true; } catch (Exception ignored) { }
        }
        if (!ok) {
            try { parse(readAsset(c, "servers.json")); } catch (Exception ignored) { }
        }
        user.clear();
        String u = Prefs.get(Prefs.USER_SERVERS, null);
        if (u != null) {
            try {
                JSONArray a = new JSONArray(u);
                for (int i = 0; i < a.length(); i++) user.add(Server.fromJson(a.getJSONObject(i)));
            } catch (Exception ignored) { }
        }
    }

    private static void parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        JSONArray a = o.getJSONArray("servers");
        List<Server> tmp = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) tmp.add(Server.fromJson(a.getJSONObject(i)));
        if (tmp.isEmpty()) throw new JSONException("Server list is empty");
        official.clear();
        official.addAll(tmp);
        version = o.optString("version", "1.0");
        timeLimitMin = o.optInt("time_limit_minutes", 0);
        bonusMin = o.optInt("bonus_minutes", 30);
    }

    /** Validates and stores a servers.json document. Returns null on success, or an error message. */
    static synchronized String importJson(String json) {
        try {
            parse(json);
            Prefs.put(Prefs.SERVERS_JSON, json);
            return null;
        } catch (JSONException e) {
            return "Not a valid servers.json: " + e.getMessage();
        }
    }

    static synchronized List<Server> all() {
        List<Server> l = new ArrayList<>(official);
        l.addAll(user);
        return l;
    }

    static synchronized Server byId(String id) {
        for (Server s : all()) if (s.id.equals(id)) return s;
        return null;
    }

    static synchronized Server selected() {
        Server s = byId(Prefs.get(Prefs.SELECTED, ""));
        if (s != null) return s;
        List<Server> l = all();
        return l.isEmpty() ? null : l.get(0);
    }

    static void select(String id) { Prefs.put(Prefs.SELECTED, id); }

    static synchronized void addUser(Server s) {
        user.add(s);
        saveUser();
    }

    private static void saveUser() {
        try {
            JSONArray a = new JSONArray();
            for (Server s : user) a.put(s.toJson());
            Prefs.put(Prefs.USER_SERVERS, a.toString());
        } catch (JSONException ignored) { }
    }

    private static String readAsset(Context c, String name) throws IOException {
        InputStream in = c.getAssets().open(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }
}
