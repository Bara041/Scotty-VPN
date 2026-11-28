package com.scotty.provpn;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The tools in the side menu and the config import helpers. Dialogs are built in code. */
final class Tools {
    private Tools() {}

    private static AlertDialog.Builder dlg(MainActivity a) {
        return new AlertDialog.Builder(a, R.style.ScottyDialog);
    }

    private static TextView button(MainActivity a, String text) {
        TextView b = new TextView(a);
        b.setText(text);
        b.setTextColor(Ui.color(a, R.color.white));
        b.setTextSize(14);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(R.drawable.bg_btn);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private static EditText input(MainActivity a, String hint) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setTextColor(Ui.color(a, R.color.text));
        e.setHintTextColor(Ui.color(a, R.color.text3));
        e.setBackgroundResource(R.drawable.bg_input);
        e.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        e.setTextSize(14);
        return e;
    }

    // ------------------------------------------------------------------ IP Hunt

    static void ipHunt(final MainActivity a) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 20), 0);

        TextView hint = new TextView(a);
        hint.setText("Type one host name or IP per line. IP Hunt checks that it resolves and how fast port 443 answers on your current network.");
        hint.setTextColor(Ui.color(a, R.color.text2));
        hint.setTextSize(12);
        box.addView(hint);

        final EditText hosts = input(a, "example.com");
        hosts.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_VARIATION_URI);
        hosts.setMinLines(4);
        hosts.setGravity(Gravity.TOP);
        hosts.setText(Prefs.get("iphunt_hosts", "www.google.com\nwww.cloudflare.com\nweb.whatsapp.com\nwww.instagram.com"));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.topMargin = Ui.dp(a, 10);
        box.addView(hosts, hp);

        LinearLayout btns = new LinearLayout(a);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView scan = button(a, "Scan");
        TextView myIp = button(a, "My IP");
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, Ui.dp(a, 44), 1f);
        b1.rightMargin = Ui.dp(a, 6);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, Ui.dp(a, 44), 1f);
        b2.leftMargin = Ui.dp(a, 6);
        btns.addView(scan, b1);
        btns.addView(myIp, b2);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(a, 10);
        box.addView(btns, bp);

        final TextView out = new TextView(a);
        out.setTypeface(Typeface.MONOSPACE);
        out.setTextSize(11);
        out.setTextColor(Ui.color(a, R.color.text));
        out.setTextIsSelectable(true);
        out.setText("Results appear here.");
        ScrollView sv = new ScrollView(a);
        sv.setPadding(Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 4));
        sv.addView(out);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 190));
        sp.topMargin = Ui.dp(a, 8);
        box.addView(sv, sp);

        final ExecutorService pool = Executors.newFixedThreadPool(6);

        scan.setOnClickListener(v -> {
            String raw = hosts.getText().toString();
            Prefs.put("iphunt_hosts", raw);
            final List<String> list = new ArrayList<>();
            for (String line : raw.split("\n")) {
                String h = clean(line);
                if (!h.isEmpty() && !list.contains(h)) list.add(h);
                if (list.size() >= 30) break;
            }
            if (list.isEmpty()) { out.setText("Type at least one host."); return; }
            out.setText("Scanning " + list.size() + " host(s)...\n");
            for (final String h : list) {
                pool.execute(() -> {
                    final String line = probe(h);
                    a.runOnUiThread(() -> out.append(line + "\n"));
                });
            }
        });

        myIp.setOnClickListener(v -> {
            out.setText("Checking...\n");
            App.IO.execute(() -> {
                final StringBuilder b = new StringBuilder();
                try {
                    String ip = Net.get("https://api.ipify.org", 6000).trim();
                    b.append("Public IP : ").append(ip).append('\n');
                    b.append(a.vpn().isConnected() ? "(this is your VPN exit address)\n" : "(VPN is off)\n");
                } catch (Exception e) {
                    b.append("Public IP : could not check (").append(e.getMessage()).append(")\n");
                }
                for (String s : localAddresses()) b.append("Local     : ").append(s).append('\n');
                a.runOnUiThread(() -> out.setText(b.toString()));
            });
        });

        dlg(a).setTitle("IP Hunt").setView(box).setNegativeButton("Close", null)
                .setOnDismissListener(d -> pool.shutdownNow()).show();
    }

    private static String clean(String line) {
        String h = line.trim();
        int i = h.indexOf("://");
        if (i >= 0) h = h.substring(i + 3);
        int s = h.indexOf('/');
        if (s >= 0) h = h.substring(0, s);
        return h.trim();
    }

    private static String probe(String host) {
        String ip;
        try {
            InetAddress[] all = InetAddress.getAllByName(host);
            InetAddress pick = all[0];
            for (InetAddress x : all) if (x instanceof Inet4Address) { pick = x; break; }
            ip = pick.getHostAddress();
        } catch (Exception e) {
            return "[--] " + host + "  DNS failed";
        }
        int ms = Net.tcpPing(ip, 443, 3000);
        if (ms > 0) return "[OK] " + host + "  " + ip + "  " + ms + " ms (443)";
        ms = Net.tcpPing(ip, 80, 3000);
        if (ms > 0) return "[OK] " + host + "  " + ip + "  " + ms + " ms (80)";
        return "[--] " + host + "  " + ip + "  no answer";
    }

    private static List<String> localAddresses() {
        List<String> r = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress ad : Collections.list(ni.getInetAddresses()))
                    if (ad instanceof Inet4Address) r.add(ni.getName() + "  " + ad.getHostAddress());
            }
        } catch (Exception ignored) { }
        return r;
    }

    // ------------------------------------------------------------------ Custom DNS

    static void customDns(MainActivity a) { customDns(a, null); }

    static void customDns(final MainActivity a, final Runnable done) {
        final String[] ids = {"auto", "cloudflare", "google", "quad9", "adguard", "custom"};
        String[] labels = {"Automatic (server default)", "Cloudflare  1.1.1.1", "Google  8.8.8.8", "Quad9  9.9.9.9", "AdGuard  (blocks ads)", "Custom"};
        String cur = Prefs.get(Prefs.DNS_MODE, "auto");

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 20), 0);

        final RadioGroup rg = new RadioGroup(a);
        final int[] rid = new int[ids.length];
        for (int i = 0; i < ids.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setText(labels[i]);
            rb.setTextColor(Ui.color(a, R.color.text));
            rb.setId(View.generateViewId());
            rid[i] = rb.getId();
            rg.addView(rb);
            if (ids[i].equals(cur)) rg.check(rb.getId());
        }
        box.addView(rg);

        final EditText d1 = input(a, "Primary DNS, e.g. 1.1.1.1");
        final EditText d2 = input(a, "Secondary DNS (optional)");
        d1.setText(Prefs.get(Prefs.DNS1, ""));
        d2.setText(Prefs.get(Prefs.DNS2, ""));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(a, 8);
        box.addView(d1, lp);
        box.addView(d2, lp);

        dlg(a).setTitle("Custom DNS").setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    int checked = rg.getCheckedRadioButtonId();
                    String mode = "auto";
                    for (int i = 0; i < ids.length; i++) if (rid[i] == checked) mode = ids[i];
                    String s1 = d1.getText().toString().trim(), s2 = d2.getText().toString().trim();
                    if (mode.equals("custom")) {
                        if (!Patterns.IP_ADDRESS.matcher(s1).matches() || (!s2.isEmpty() && !Patterns.IP_ADDRESS.matcher(s2).matches())) {
                            Ui.toast(a, "Enter valid IPv4 addresses, e.g. 1.1.1.1");
                            return;
                        }
                    }
                    Prefs.put(Prefs.DNS_MODE, mode);
                    Prefs.put(Prefs.DNS1, s1);
                    Prefs.put(Prefs.DNS2, s2);
                    Ui.toast(a, a.vpn().isConnected() ? "Saved. Reconnect to apply." : "Saved.");
                    if (done != null) done.run();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ Tethering

    static void tethering(final MainActivity a) {
        StringBuilder msg = new StringBuilder();
        msg.append("Turn on Wi-Fi hotspot, USB or Bluetooth tethering in Android to share this phone's internet.\n\n");
        msg.append("Important: on most Android phones, traffic from tethered devices does NOT go through the VPN. ");
        msg.append("To protect another device, install a WireGuard/VPN app on that device with its own config.\n\n");
        List<String> ips = localAddresses();
        if (!ips.isEmpty()) {
            msg.append("This phone's addresses right now:\n");
            for (String s : ips) msg.append("  ").append(s).append('\n');
        }
        dlg(a).setTitle("Tethering").setMessage(msg.toString())
                .setPositiveButton("Open hotspot settings", (d, w) -> {
                    try { a.startActivity(new Intent("android.settings.TETHER_SETTINGS")); }
                    catch (Exception e) {
                        try { a.startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); }
                        catch (Exception e2) { Ui.toast(a, "Open Android Settings > Network > Hotspot."); }
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ------------------------------------------------------------------ Updates / import

    static void offlineUpdate(final MainActivity a) {
        a.pickFile(new String[]{"application/json", "text/plain", "application/octet-stream", "*/*"}, uri ->
                a.readText(uri, (text, err) -> {
                    if (err != null) { Ui.toast(a, err); return; }
                    importText(a, text);
                }));
    }

    static void fileConfig(final MainActivity a) { offlineUpdate(a); }

    static void cloudConfig(final MainActivity a) {
        final EditText et = input(a, "https://.../servers.json  or  .../client.conf");
        et.setSingleLine(true);
        LinearLayout box = new LinearLayout(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg(a).setTitle("Cloud Config")
                .setMessage("Paste a link to a servers.json or a WireGuard .conf file.")
                .setView(box)
                .setPositiveButton("Import", (d, w) -> {
                    final String url = et.getText().toString().trim();
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        Ui.toast(a, "The link must start with http:// or https://");
                        return;
                    }
                    Ui.toast(a, "Downloading...");
                    App.IO.execute(() -> {
                        String text = null, err = null;
                        try { text = Net.get(url, 10000); } catch (Exception e) { err = "Download failed: " + e.getMessage(); }
                        final String ft = text, fe = err;
                        App.MAIN.post(() -> { if (fe != null) Ui.toast(a, fe); else importText(a, ft); });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Accepts a servers.json document or a single WireGuard config. */
    static void importText(MainActivity a, String text) {
        String t = text == null ? "" : text.trim();
        if (t.startsWith("﻿")) t = t.substring(1);
        if (t.startsWith("{")) {
            String err = ServerStore.importJson(t);
            if (err != null) { Ui.toast(a, err); return; }
            a.onServersChanged();
            Ui.toast(a, "Servers updated to v" + ServerStore.version);
            a.vpn().log("Imported servers.json v" + ServerStore.version);
            return;
        }
        if (t.contains("[Interface]") || t.contains("[interface]")) {
            String err = ConfigText.validate(t);
            if (err != null) { Ui.toast(a, err); return; }
            Server s = new Server();
            s.id = "custom_" + System.currentTimeMillis();
            s.type = "custom";
            s.recommended = false;
            s.tags.add("Imported config");
            s.config = t;
            s.endpoint = Server.endpointFromConfig(t);
            s.name = "Imported " + (s.endpoint == null ? "config" : s.host());
            ServerStore.addUser(s);
            ServerStore.select(s.id);
            a.onServersChanged();
            Ui.toast(a, "Config imported and selected.");
            a.vpn().log("Imported config " + s.name);
            return;
        }
        Ui.toast(a, "That file is not a servers.json or a WireGuard config.");
    }

    // ------------------------------------------------------------------ Clear data, time, info

    static void clearData(final MainActivity a) {
        dlg(a).setTitle("Clear data?")
                .setMessage("This removes your settings, imported servers, device keys and statistics, and disconnects the VPN.")
                .setPositiveButton("Clear", (d, w) -> {
                    a.vpn().disconnect();
                    Prefs.clearAll();
                    Usage.clear();
                    ServerStore.load(a);
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                    Ui.toast(a, "Data cleared.");
                    a.recreate();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    static void earnTime(final MainActivity a) {
        AlertDialog.Builder b = dlg(a).setTitle("Earn more time!");
        if (TimeBank.unlimited()) {
            b.setMessage("There is no daily time limit right now, so you have unlimited time. Share the app with friends to help it grow!");
        } else {
            long left = TimeBank.remainingMs();
            StringBuilder m = new StringBuilder();
            m.append("Time left today: ").append(Net.duration(left)).append("\n\n");
            if (TimeBank.canClaimBonus()) m.append("Your daily bonus is ready: +").append(ServerStore.bonusMin).append(" minutes.");
            else m.append("You already claimed your bonus. Come back in 24 hours for the next one.");
            b.setMessage(m.toString());
            if (TimeBank.canClaimBonus()) {
                b.setPositiveButton("Claim +" + ServerStore.bonusMin + " min", (d, w) -> {
                    TimeBank.claimBonus();
                    Ui.toast(a, "Added " + ServerStore.bonusMin + " minutes.");
                });
            }
        }
        b.setNeutralButton("Share app", (d, w) -> {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, a.getString(R.string.share_text));
            a.startActivity(Intent.createChooser(i, "Share Scotty Pro VPN"));
        });
        b.setNegativeButton("Close", null);
        b.show();
    }

    static void tutorial(MainActivity a) {
        dlg(a).setTitle("Beginner Tutorial").setMessage(a.getString(R.string.tutorial_text)).setPositiveButton("Got it", null).show();
    }

    static void updateNotes(MainActivity a) {
        dlg(a).setTitle("Updates Notes").setMessage(a.getString(R.string.notes_text)).setPositiveButton("OK", null).show();
    }

    static void about(MainActivity a) {
        String m = "Scotty Pro VPN\nSecure. Fast. Unlimited.\n\nEngine: WireGuard (ChaCha20-Poly1305)\nConfig version: " + ServerStore.version
                + "\nServers: " + ServerStore.all().size();
        dlg(a).setTitle("About").setMessage(m).setPositiveButton("OK", null).show();
    }

    static void openLink(MainActivity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Ui.toast(a, "Could not open the link."); }
    }
}
