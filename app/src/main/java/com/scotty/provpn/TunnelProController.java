package com.scotty.provpn;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Tunnel Pro: connect modes (Direct / per-app packages), config import, and the connection log. */
final class TunnelProController {
    private final MainActivity a;
    private final VpnController vpn;
    private final LinearLayout list;
    private final TextView status, tabHome, tabLog, logText;
    private final View homeView, logView;
    private final ScrollView logScroll;
    private final IconView[] modeChecks = new IconView[TunnelMode.values().length];

    TunnelProController(MainActivity activity, View root) {
        a = activity;
        vpn = VpnController.get(activity);
        list = root.findViewById(R.id.tun_list);
        status = root.findViewById(R.id.tun_status);
        tabHome = root.findViewById(R.id.tun_tab_home);
        tabLog = root.findViewById(R.id.tun_tab_log);
        homeView = root.findViewById(R.id.tun_home);
        logView = root.findViewById(R.id.tun_log);
        logText = root.findViewById(R.id.tun_log_text);
        logScroll = root.findViewById(R.id.tun_log_scroll);

        tabHome.setOnClickListener(v -> showTab(true));
        tabLog.setOnClickListener(v -> { showTab(false); renderLog(); });
        root.findViewById(R.id.tun_log_clear).setOnClickListener(v -> { vpn.clearLogs(); renderLog(); });
        root.findViewById(R.id.tun_log_copy).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Scotty Pro VPN log", logText.getText()));
            Ui.toast(a, "Log copied.");
        });
        buildRows();
    }

    private void showTab(boolean home) {
        homeView.setVisibility(home ? View.VISIBLE : View.GONE);
        logView.setVisibility(home ? View.GONE : View.VISIBLE);
        tabHome.setBackgroundResource(home ? R.drawable.tab_underline : 0);
        tabLog.setBackgroundResource(home ? 0 : R.drawable.tab_underline);
        tabHome.setTextColor(Ui.color(a, home ? R.color.accent_cyan : R.color.text2));
        tabLog.setTextColor(Ui.color(a, home ? R.color.text2 : R.color.accent_cyan));
    }

    private void buildRows() {
        list.removeAllViews();
        int cy = Ui.color(a, R.color.accent_cyan);
        int bl = Ui.color(a, R.color.accent_blue);

        list.addView(Ui.row(a, "file_cfg", bl, "File Config", "Import a WireGuard .conf or servers.json file", Ui.chevron(a), v -> Tools.fileConfig(a)));
        list.addView(Ui.divider(a));
        list.addView(Ui.row(a, "cloud_cfg", cy, "Cloud Config", "Import from a link", Ui.chevron(a), v -> Tools.cloudConfig(a)));

        TunnelMode[] modes = TunnelMode.values();
        for (int i = 0; i < modes.length; i++) {
            final TunnelMode m = modes[i];
            list.addView(Ui.divider(a));
            IconView check = new IconView(a);
            check.setIcon("check_circle");
            check.setTint(Ui.color(a, R.color.green));
            check.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24)));
            check.setVisibility(View.INVISIBLE);
            modeChecks[i] = check;
            String sub = m == TunnelMode.DIRECT ? "Send all apps through the VPN" : "Only " + m.label.replace(" Package", "") + " goes through the VPN";
            list.addView(Ui.row(a, m.icon, m == TunnelMode.DIRECT ? cy : bl, m.label, sub, check, v -> choose(m)));
        }
        refresh();
    }

    private void choose(TunnelMode m) {
        Server s = ServerStore.selected();
        if (s == null) { Ui.toast(a, "Pick a server first."); a.showPage(MainActivity.SERVERS); return; }
        if (vpn.isConnected() && vpn.mode() == m) {
            Ui.toast(a, "Already connected in this mode.");
            return;
        }
        Prefs.put(Prefs.MODE, m.id);
        refresh();
        if (m.packages != null) {
            List<String> inst = m.installed(a.getPackageManager());
            if (inst != null && inst.isEmpty()) {
                Ui.toast(a, m.label.replace(" Package", "") + " is not installed on this phone.");
                return;
            }
        }
        a.reconnect(s, m);
    }

    void refresh() {
        TunnelMode cur = TunnelMode.current();
        TunnelMode[] modes = TunnelMode.values();
        boolean on = vpn.isConnected();
        for (int i = 0; i < modes.length; i++)
            modeChecks[i].setVisibility(modes[i] == cur && (on || vpn.isBusy()) ? View.VISIBLE : View.INVISIBLE);
        Server s = ServerStore.selected();
        String srv = s == null ? "no server" : s.name;
        if (on) status.setText("Connected  |  " + srv + "  |  " + vpn.mode().label.replace("  ", " "));
        else if (vpn.isBusy()) status.setText("Please wait...");
        else status.setText("Next connection: " + cur.label.replace("  ", " ") + "  |  " + srv);
    }

    void onStatus(VpnController.Status s) {
        refresh();
        if (logView.getVisibility() == View.VISIBLE) renderLog();
    }

    void onLog(String line) {
        if (logView.getVisibility() == View.VISIBLE) renderLog();
    }

    private void renderLog() {
        List<String> l = vpn.logs();
        if (l.isEmpty()) { logText.setText("No log yet."); return; }
        StringBuilder b = new StringBuilder();
        for (String s : l) b.append(s).append('\n');
        logText.setText(b.toString());
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }
}
