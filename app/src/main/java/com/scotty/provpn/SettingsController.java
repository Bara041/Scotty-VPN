package com.scotty.provpn;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;

/** The Settings tab, built in code from a few helpers. */
final class SettingsController {
    private final MainActivity a;
    private final LinearLayout list;
    private LinearLayout dnsRow, mtuRow, kaRow, urlRow;

    SettingsController(MainActivity activity, View root) {
        a = activity;
        list = root.findViewById(R.id.settings_list);
        build();
    }

    void refresh() {
        Ui.setSub(dnsRow, dnsLabel());
        Ui.setSub(mtuRow, mtu() == 0 ? "Automatic (recommended)" : String.valueOf(mtu()));
        Ui.setSub(kaRow, ka() == 0 ? "Off" : ka() + " seconds");
        String u = Updater.url(a);
        Ui.setSub(urlRow, u.isEmpty() ? "Not set" : u);
    }

    private int mtu() { return Prefs.getInt(Prefs.MTU, 0); }
    private int ka() { return Prefs.getInt(Prefs.KEEPALIVE, 25); }

    private String dnsLabel() {
        switch (Prefs.get(Prefs.DNS_MODE, "auto")) {
            case "cloudflare": return "Cloudflare (1.1.1.1)";
            case "google": return "Google (8.8.8.8)";
            case "quad9": return "Quad9 (9.9.9.9)";
            case "adguard": return "AdGuard (blocks ads)";
            case "custom": return "Custom: " + Prefs.get(Prefs.DNS1, "") + " " + Prefs.get(Prefs.DNS2, "");
            default: return "Automatic (server default)";
        }
    }

    private SwitchCompat sw(boolean on, CompoundListener l) {
        SwitchCompat s = new SwitchCompat(a);
        s.setChecked(on);
        s.setOnCheckedChangeListener((b, c) -> l.changed(c));
        return s;
    }

    private interface CompoundListener { void changed(boolean on); }

    private void build() {
        list.removeAllViews();
        int cy = Ui.color(a, R.color.accent_cyan);
        int bl = Ui.color(a, R.color.accent_blue);
        int pu = Ui.color(a, R.color.accent_purple);

        // ---- Appearance
        add(Ui.sectionHeader(a, "APPEARANCE"));
        card(Ui.row(a, "moon", pu, "Dark theme", "Switch between dark and light", sw(Prefs.getBool(Prefs.DARK, true), on -> {
            Prefs.putBool(Prefs.DARK, on);
            AppCompatDelegate.setDefaultNightMode(on ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        }), null));

        // ---- Connection
        add(Ui.sectionHeader(a, "CONNECTION"));
        LinearLayout c1 = new LinearLayout(a);
        c1.setOrientation(LinearLayout.VERTICAL);
        c1.setBackgroundResource(R.drawable.bg_card);
        c1.addView(Ui.row(a, "power", cy, "Auto-connect on launch", "Connect as soon as the app opens",
                sw(Prefs.getBool(Prefs.AUTOCONNECT, false), on -> Prefs.putBool(Prefs.AUTOCONNECT, on)), null));
        c1.addView(Ui.divider(a));
        dnsRow = Ui.row(a, "dns", bl, "DNS", dnsLabel(), Ui.chevron(a), v -> Tools.customDns(a, this::refresh));
        c1.addView(dnsRow);
        c1.addView(Ui.divider(a));
        mtuRow = Ui.row(a, "chip", cy, "MTU", "", Ui.chevron(a), v -> choose("MTU",
                new String[]{"Automatic (recommended)", "1280", "1380", "1420"}, new int[]{0, 1280, 1380, 1420}, Prefs.MTU, 0));
        c1.addView(mtuRow);
        c1.addView(Ui.divider(a));
        kaRow = Ui.row(a, "pulse", bl, "Keep-alive", "", Ui.chevron(a), v -> choose("Keep-alive",
                new String[]{"Off", "15 seconds", "25 seconds (recommended)", "45 seconds"}, new int[]{0, 15, 25, 45}, Prefs.KEEPALIVE, 25));
        c1.addView(kaRow);
        c1.addView(Ui.divider(a));
        c1.addView(Ui.row(a, "lock", cy, "Always-on VPN & kill switch",
                "Opens Android VPN settings. Turn on \"Block connections without VPN\".", Ui.chevron(a), v -> {
                    try { a.startActivity(new Intent(Settings.ACTION_VPN_SETTINGS)); }
                    catch (Exception e) { Ui.toast(a, "Open Android Settings > Network > VPN."); }
                }));
        list.addView(c1);
        note("Changes to DNS, MTU and keep-alive apply the next time you connect.");

        // ---- Servers
        add(Ui.sectionHeader(a, "SERVERS"));
        LinearLayout c2 = new LinearLayout(a);
        c2.setOrientation(LinearLayout.VERTICAL);
        c2.setBackgroundResource(R.drawable.bg_card);
        urlRow = Ui.row(a, "cloud_cfg", cy, "Update URL", "", Ui.chevron(a), v -> editUrl());
        c2.addView(urlRow);
        c2.addView(Ui.divider(a));
        c2.addView(Ui.row(a, "refresh", bl, "Update servers on launch", "Download the newest server list when the app opens",
                sw(Prefs.getBool(Prefs.AUTOUPDATE, true), on -> Prefs.putBool(Prefs.AUTOUPDATE, on)), null));
        c2.addView(Ui.divider(a));
        c2.addView(Ui.row(a, "cloud_dl", cy, "Update now", "Config version " + ServerStore.version, Ui.chevron(a), v -> Updater.check(a, true)));
        list.addView(c2);

        // ---- Security & data
        add(Ui.sectionHeader(a, "SECURITY & DATA"));
        LinearLayout c3 = new LinearLayout(a);
        c3.setOrientation(LinearLayout.VERTICAL);
        c3.setBackgroundResource(R.drawable.bg_card);
        c3.addView(Ui.row(a, "key", bl, "Reset device keys", "Create a new WireGuard key for this phone", Ui.chevron(a), v -> confirm(
                "Reset device keys?", "A new key is made and registered on your next connect. Imported File/Cloud configs keep their own keys.",
                () -> { a.vpn().disconnect(); Keys.reset(); Ui.toast(a, "Keys reset."); })));
        c3.addView(Ui.divider(a));
        c3.addView(Ui.row(a, "trash", Ui.color(a, R.color.red), "Clear data", "Remove settings, imported servers, keys and statistics",
                Ui.chevron(a), v -> Tools.clearData(a)));
        list.addView(c3);

        // ---- About
        add(Ui.sectionHeader(a, "ABOUT"));
        LinearLayout c4 = new LinearLayout(a);
        c4.setOrientation(LinearLayout.VERTICAL);
        c4.setBackgroundResource(R.drawable.bg_card);
        c4.addView(Ui.row(a, "info", cy, "Scotty Pro VPN", "Version " + versionName() + "  |  WireGuard engine", null, v -> Tools.about(a)));
        String ch = a.getString(R.string.channel_url).trim();
        if (!ch.isEmpty()) {
            c4.addView(Ui.divider(a));
            c4.addView(Ui.row(a, "share", bl, "Join our channel", "Updates and news", Ui.chevron(a), v -> {
                try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ch))); }
                catch (Exception e) { Ui.toast(a, "Could not open the link."); }
            }));
        }
        list.addView(c4);
        refresh();
    }

    private void add(View v) { list.addView(v); }

    private void card(View row) {
        FrameLayout f = new FrameLayout(a);
        f.setBackgroundResource(R.drawable.bg_card);
        f.addView(row);
        list.addView(f);
    }

    private void note(String t) {
        android.widget.TextView tv = new android.widget.TextView(a);
        tv.setText(t);
        tv.setTextColor(Ui.color(a, R.color.text3));
        tv.setTextSize(11);
        tv.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8), 0);
        list.addView(tv);
    }

    private void choose(String title, String[] labels, int[] values, String key, int def) {
        int cur = Prefs.getInt(key, def), idx = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == cur) idx = i;
        new AlertDialog.Builder(a, R.style.ScottyDialog)
                .setTitle(title)
                .setSingleChoiceItems(labels, idx, (d, which) -> {
                    Prefs.putInt(key, values[which]);
                    d.dismiss();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editUrl() {
        final EditText et = new EditText(a);
        et.setHint("https://your-site.com/servers.json");
        et.setText(Prefs.get(Prefs.UPDATE_URL, a.getString(R.string.default_update_url)));
        et.setSingleLine(true);
        et.setTextColor(Ui.color(a, R.color.text));
        et.setHintTextColor(Ui.color(a, R.color.text3));
        FrameLayout box = new FrameLayout(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(et);
        new AlertDialog.Builder(a, R.style.ScottyDialog)
                .setTitle("Update URL")
                .setMessage("Where Online Update downloads servers.json from.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String u = et.getText().toString().trim();
                    if (!u.isEmpty() && !u.startsWith("http://") && !u.startsWith("https://")) {
                        Ui.toast(a, "The URL must start with http:// or https://");
                        return;
                    }
                    Prefs.put(Prefs.UPDATE_URL, u);
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirm(String title, String msg, Runnable yes) {
        new AlertDialog.Builder(a, R.style.ScottyDialog)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("Yes", (d, w) -> yes.run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String versionName() {
        try {
            PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "1.0.0";
        }
    }
}
