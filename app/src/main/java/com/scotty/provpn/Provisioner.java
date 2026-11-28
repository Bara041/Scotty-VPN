package com.scotty.provpn;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/**
 * Produces the WireGuard config text for a server.
 * Static servers carry their own config. Provisioned servers get this phone's PUBLIC key registered
 * on the server (see server/provision.py) and receive an address back.
 */
final class Provisioner {
    interface Log { void log(String s); }

    private Provisioner() {}

    static String configFor(Context c, Server s, Log log) throws IOException {
        if (s.config != null) return s.config;
        if (s.provisionUrl == null) throw new IOException("This server has no config and no provisioning URL.");

        String priv = Keys.priv();
        try {
            JSONObject req = new JSONObject();
            req.put("pubkey", Keys.pub());
            req.put("token", s.provisionToken == null ? "" : s.provisionToken);
            log.log("Registering key with " + s.provisionUrl);
            JSONObject r = new JSONObject(Net.postJson(s.provisionUrl, req.toString(), 8000));

            StringBuilder b = new StringBuilder();
            b.append("[Interface]\n");
            b.append("PrivateKey = ").append(priv).append('\n');
            b.append("Address = ").append(r.getString("address")).append('\n');
            String dns = r.optString("dns", "");
            if (!dns.isEmpty()) b.append("DNS = ").append(dns).append('\n');
            int mtu = r.optInt("mtu", 0);
            if (mtu > 0) b.append("MTU = ").append(mtu).append('\n');
            b.append("\n[Peer]\n");
            b.append("PublicKey = ").append(r.getString("server_pubkey")).append('\n');
            String psk = r.optString("psk", "");
            if (!psk.isEmpty()) b.append("PresharedKey = ").append(psk).append('\n');
            b.append("Endpoint = ").append(r.optString("endpoint", s.endpoint)).append('\n');
            b.append("AllowedIPs = ").append(r.optString("allowed_ips", "0.0.0.0/0, ::/0")).append('\n');
            String text = b.toString();
            Prefs.put("prov_" + s.id, text);
            return text;
        } catch (IOException | JSONException e) {
            String cached = Prefs.get("prov_" + s.id, null);
            if (cached != null) {
                log.log("Server API not reachable (" + e.getMessage() + "). Using saved config.");
                return cached;
            }
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Bad response from the server API.");
        }
    }
}
