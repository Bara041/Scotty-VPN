package com.scotty.provpn;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One entry in the server list. Either has a full WireGuard {@code config}, or a {@code provision} API. */
final class Server {
    String id;
    String name;
    String type = "best";           // best | proxy | country | custom
    String country = "";
    final List<String> tags = new ArrayList<>();
    boolean recommended = true;
    String badge = "WG";
    String endpoint;                // host:port (WireGuard UDP)
    String pingTarget;              // host:port (TCP) used for the latency number
    String provisionUrl;
    String provisionToken;
    String config;                  // static wg-quick config text

    static Server fromJson(JSONObject o) throws JSONException {
        Server s = new Server();
        s.id = o.getString("id");
        s.name = o.getString("name");
        s.type = o.optString("type", "best");
        s.country = o.optString("country", "");
        JSONArray t = o.optJSONArray("tags");
        if (t != null) for (int i = 0; i < t.length(); i++) s.tags.add(t.getString(i));
        s.recommended = o.optBoolean("recommended", true);
        s.badge = o.optString("badge", "WG");
        s.endpoint = o.optString("endpoint", null);
        s.pingTarget = o.optString("ping", null);
        JSONObject p = o.optJSONObject("provision");
        if (p != null) {
            s.provisionUrl = p.optString("url", null);
            s.provisionToken = p.optString("token", "");
        }
        s.config = o.optString("config", null);
        if (s.config != null && s.config.trim().isEmpty()) s.config = null;
        if (s.config == null && s.provisionUrl == null)
            throw new JSONException("Server '" + s.id + "' needs either 'config' or 'provision'");
        if (s.endpoint == null && s.config != null) s.endpoint = endpointFromConfig(s.config);
        return s;
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("name", name).put("type", type).put("country", country);
        o.put("tags", new JSONArray(tags));
        o.put("recommended", recommended).put("badge", badge);
        if (endpoint != null) o.put("endpoint", endpoint);
        if (pingTarget != null) o.put("ping", pingTarget);
        if (provisionUrl != null)
            o.put("provision", new JSONObject().put("url", provisionUrl).put("token", provisionToken == null ? "" : provisionToken));
        if (config != null) o.put("config", config);
        return o;
    }

    static String endpointFromConfig(String conf) {
        Matcher m = Pattern.compile("(?im)^\\s*Endpoint\\s*=\\s*(\\S+)").matcher(conf);
        return m.find() ? m.group(1) : null;
    }

    String host() {
        if (endpoint == null) return "";
        int i = endpoint.lastIndexOf(':');
        String h = i > 0 ? endpoint.substring(0, i) : endpoint;
        if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length() - 1);
        return h;
    }

    /** Host and port to time for the "ping" value. */
    String[] pingHostPort() {
        String t = pingTarget;
        if (t != null && t.lastIndexOf(':') > 0) {
            int i = t.lastIndexOf(':');
            try { return new String[]{t.substring(0, i), String.valueOf(Integer.parseInt(t.substring(i + 1)))}; }
            catch (NumberFormatException ignored) { }
        }
        return new String[]{"1.1.1.1", "443"};
    }

    /** The shipped example servers use documentation addresses (203.0.113.x) that can never work. */
    boolean isPlaceholder() {
        return host().startsWith("203.0.113.") || "CHANGE_ME".equals(provisionToken);
    }

    String tagLine() {
        StringBuilder b = new StringBuilder();
        for (String t : tags) {
            if (b.length() > 0) b.append(" | ");
            b.append(t);
        }
        return b.toString();
    }

    String countryName() {
        if (country.length() != 2) return "";
        return new Locale("", country).getDisplayCountry(Locale.ENGLISH);
    }

    /** Home card title: for "Fast Server - UAE" this is "UAE". */
    String homeTitle() {
        int i = name.indexOf(" - ");
        return i > 0 ? name.substring(i + 3) : name;
    }

    String homeSub() {
        int i = name.indexOf(" - ");
        return i > 0 ? name.substring(0, i) : tagLine();
    }

    String flag() {
        if (country.length() != 2) return "🌍";
        String c = country.toUpperCase(Locale.ROOT);
        int a = Character.codePointAt(c, 0), b = Character.codePointAt(c, 1);
        if (a < 'A' || a > 'Z' || b < 'A' || b > 'Z') return "🌍";
        return new String(Character.toChars(0x1F1E6 + a - 'A')) + new String(Character.toChars(0x1F1E6 + b - 'A'));
    }
}
