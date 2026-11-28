package com.scotty.provpn;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The Home tab: status, server card, live speed, chips and the Connect button. */
final class HomeController {
    private final MainActivity a;
    private final VpnController vpn;
    private final IconView statusIcon, btnIcon;
    private final TextView status, info, duration, flag, serverName, serverSub, down, up, today, latency, ping, btnText;
    private final SpeedGraphView graphDown, graphUp;
    private final LinearLayout connect;

    HomeController(MainActivity activity, View root) {
        a = activity;
        vpn = VpnController.get(activity);
        statusIcon = root.findViewById(R.id.home_status_icon);
        status = root.findViewById(R.id.home_status);
        info = root.findViewById(R.id.home_info);
        duration = root.findViewById(R.id.home_duration);
        flag = root.findViewById(R.id.home_flag);
        serverName = root.findViewById(R.id.home_server_name);
        serverSub = root.findViewById(R.id.home_server_sub);
        down = root.findViewById(R.id.home_down);
        up = root.findViewById(R.id.home_up);
        today = root.findViewById(R.id.home_today);
        latency = root.findViewById(R.id.home_latency);
        ping = root.findViewById(R.id.home_ping);
        btnText = root.findViewById(R.id.home_btn_text);
        btnIcon = root.findViewById(R.id.home_btn_icon);
        graphDown = root.findViewById(R.id.home_graph_down);
        graphUp = root.findViewById(R.id.home_graph_up);
        connect = root.findViewById(R.id.home_connect);

        root.findViewById(R.id.home_server_card).setOnClickListener(v -> a.showPage(MainActivity.SERVERS));
        connect.setOnClickListener(v -> a.toggleConnection());
        refreshServer();
        today.setText(Net.duration(Usage.today()[2]));
    }

    /** Show the selected server in the card. */
    void refreshServer() {
        Server s = vpn.isConnected() || vpn.isBusy() ? (vpn.server() != null ? vpn.server() : ServerStore.selected()) : ServerStore.selected();
        if (s == null) {
            flag.setText("🌍");
            serverName.setText("No servers");
            serverSub.setText("Use Online Update or Offline Update");
            return;
        }
        flag.setText(s.flag());
        serverName.setText(s.homeTitle());
        serverSub.setText(s.homeSub());
        if (!vpn.isConnected()) info.setText("Config Version : " + ServerStore.version + " | IP : -");
    }

    void onStatus(VpnController.Status s, String message) {
        int c;
        String icon;
        String label;
        switch (s) {
            case CONNECTED:
                c = Ui.color(a, R.color.green); icon = "check_circle"; label = "Connected"; break;
            case CONNECTING:
                c = Ui.color(a, R.color.gold); icon = "refresh"; label = "Connecting..."; break;
            case DISCONNECTING:
                c = Ui.color(a, R.color.gold); icon = "refresh"; label = "Disconnecting..."; break;
            case ERROR:
                c = Ui.color(a, R.color.red); icon = "error"; label = "Failed"; break;
            default:
                c = Ui.color(a, R.color.text2); icon = "shield"; label = "Not Connected"; break;
        }
        status.setText(label);
        status.setTextColor(c);
        statusIcon.setIcon(icon);
        statusIcon.setTint(c);

        btnText.setText(s == VpnController.Status.CONNECTED ? "Disconnect"
                : s == VpnController.Status.CONNECTING ? "Cancel"
                : s == VpnController.Status.DISCONNECTING ? "Please wait..." : "Connect");
        connect.setEnabled(s != VpnController.Status.DISCONNECTING);
        connect.setAlpha(s == VpnController.Status.DISCONNECTING ? 0.6f : 1f);

        refreshServer();
        if (s == VpnController.Status.CONNECTED) {
            info.setText("Config Version : " + ServerStore.version + " | IP : " + vpn.serverIp());
        } else {
            graphDown.clear();
            graphUp.clear();
            down.setText(Ui.speed(0));
            up.setText(Ui.speed(0));
            duration.setText("VPN Duration : 00:00:00");
            latency.setText("Latency");
            ping.setText("Ping: -- ms");
            today.setText(Net.duration(Usage.today()[2]));
            if (s == VpnController.Status.ERROR) info.setText(message);
            else if (s == VpnController.Status.CONNECTING) info.setText(message);
        }
    }

    void onTick() {
        if (!vpn.isConnected()) return;
        double rx = vpn.rxMbps(), tx = vpn.txMbps();
        down.setText(Ui.speed(rx));
        up.setText(Ui.speed(tx));
        graphDown.push((float) rx, 0);
        graphUp.push((float) tx, 0);
        duration.setText("VPN Duration : " + Net.duration(vpn.elapsedMs()));
        today.setText(Net.duration(Usage.today()[2]));
        int p = vpn.pingMs();
        if (p > 0) {
            latency.setText(p < 60 ? "Low Latency" : p < 150 ? "Good Latency" : "High Latency");
            ping.setText("Ping: " + p + " ms");
        }
    }
}
