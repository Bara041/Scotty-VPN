package com.scotty.provpn;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Daily data usage + connected time, kept for ~30 days. */
final class Usage {
    private static final Map<String, long[]> days = new HashMap<>();   // yyyyMMdd -> {rx, tx, ms}
    private static boolean loaded = false, dirty = false;

    private Usage() {}

    private static String key(Calendar c) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(c.getTime());
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        String j = Prefs.get(Prefs.USAGE, null);
        if (j == null) return;
        try {
            JSONObject o = new JSONObject(j);
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONArray a = o.getJSONArray(k);
                days.put(k, new long[]{a.getLong(0), a.getLong(1), a.getLong(2)});
            }
        } catch (JSONException ignored) { }
    }

    static synchronized void add(long rx, long tx, long ms) {
        load();
        String k = key(Calendar.getInstance());
        long[] d = days.get(k);
        if (d == null) { d = new long[3]; days.put(k, d); }
        d[0] += rx; d[1] += tx; d[2] += ms;
        Prefs.putLong(Prefs.TOTAL_RX, Prefs.getLong(Prefs.TOTAL_RX, 0) + rx);
        Prefs.putLong(Prefs.TOTAL_TX, Prefs.getLong(Prefs.TOTAL_TX, 0) + tx);
        dirty = true;
    }

    static synchronized void flush() {
        if (!dirty) return;
        dirty = false;
        // drop anything older than 30 days
        Calendar old = Calendar.getInstance();
        old.add(Calendar.DAY_OF_YEAR, -30);
        String cut = key(old);
        Iterator<String> it = days.keySet().iterator();
        while (it.hasNext()) if (it.next().compareTo(cut) < 0) it.remove();
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, long[]> e : days.entrySet())
                o.put(e.getKey(), new JSONArray().put(e.getValue()[0]).put(e.getValue()[1]).put(e.getValue()[2]));
            Prefs.put(Prefs.USAGE, o.toString());
        } catch (JSONException ignored) { }
    }

    /** {rx, tx, connectedMs} for today. */
    static synchronized long[] today() {
        load();
        long[] d = days.get(key(Calendar.getInstance()));
        return d == null ? new long[3] : d.clone();
    }

    /** Last n days, oldest first. Each entry is {rx, tx, ms}. */
    static synchronized List<long[]> last(int n, List<String> labelsOut) {
        load();
        List<long[]> out = new ArrayList<>();
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -(n - 1));
        SimpleDateFormat f = new SimpleDateFormat("EEE", Locale.ENGLISH);
        for (int i = 0; i < n; i++) {
            long[] d = days.get(key(c));
            out.add(d == null ? new long[3] : d.clone());
            if (labelsOut != null) labelsOut.add(f.format((Date) c.getTime()));
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    static synchronized void clear() {
        days.clear();
        loaded = true;
        dirty = false;
    }
}
