package com.scotty.provpn;

import com.wireguard.config.Config;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/** Applies the user's settings (DNS, MTU, keepalive, per-app tunnel) to a wg-quick style config text. */
final class ConfigText {
    private ConfigText() {}

    /** Returns null when the text is a valid WireGuard config, otherwise a short reason. */
    static String validate(String conf) {
        try {
            Config.parse(new ByteArrayInputStream(conf.getBytes(StandardCharsets.UTF_8)));
            return null;
        } catch (Exception e) {
            String m = e.getMessage();
            return "Not a valid WireGuard config" + (m == null || m.isEmpty() ? "" : " (" + m + ")");
        }
    }

    static Config parse(String conf) throws Exception {
        return Config.parse(new ByteArrayInputStream(conf.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * @param dns       DNS servers to force (comma separated) or null to keep the config's own
     * @param mtu       MTU to force, 0 = keep
     * @param keepalive PersistentKeepalive seconds to add when the peer has none, 0 = none
     * @param apps      package names to tunnel (per-app mode) or null = all apps
     */
    static String transform(String conf, String dns, int mtu, int keepalive, List<String> apps) {
        String[] lines = conf.replace("\r", "").split("\n");
        boolean hasDns = false, hasKa = false;
        for (String raw : lines) {
            String key = keyOf(raw);
            if (key.equals("dns")) hasDns = true;
            if (key.equals("persistentkeepalive")) hasKa = true;
        }

        StringBuilder out = new StringBuilder();
        String sec = "";
        for (String raw : lines) {
            String t = raw.trim();
            if (t.startsWith("[")) {
                flush(out, sec, dns, hasDns, mtu, apps, hasKa, keepalive);
                sec = t.toLowerCase(Locale.ROOT);
                out.append(t).append('\n');
                continue;
            }
            String key = keyOf(raw);
            if (sec.equals("[interface]")) {
                if (dns != null && key.equals("dns")) continue;
                if (mtu > 0 && key.equals("mtu")) continue;
                if (apps != null && (key.equals("includedapplications") || key.equals("excludedapplications"))) continue;
            }
            out.append(raw).append('\n');
        }
        flush(out, sec, dns, hasDns, mtu, apps, hasKa, keepalive);
        return out.toString();
    }

    private static void flush(StringBuilder out, String sec, String dns, boolean hasDns, int mtu,
                              List<String> apps, boolean hasKa, int keepalive) {
        if (sec.equals("[interface]")) {
            if (dns != null) out.append("DNS = ").append(dns).append('\n');
            else if (!hasDns) out.append("DNS = 1.1.1.1, 8.8.8.8\n");
            if (mtu > 0) out.append("MTU = ").append(mtu).append('\n');
            if (apps != null && !apps.isEmpty()) {
                out.append("IncludedApplications = ");
                for (int i = 0; i < apps.size(); i++) {
                    if (i > 0) out.append(", ");
                    out.append(apps.get(i));
                }
                out.append('\n');
            }
        } else if (sec.equals("[peer]")) {
            if (!hasKa && keepalive > 0) out.append("PersistentKeepalive = ").append(keepalive).append('\n');
        }
    }

    private static String keyOf(String raw) {
        String t = raw.trim();
        if (t.isEmpty() || t.startsWith("#") || t.startsWith("[")) return "";
        int eq = t.indexOf('=');
        return eq > 0 ? t.substring(0, eq).trim().toLowerCase(Locale.ROOT) : "";
    }
}
