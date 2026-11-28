package com.scotty.provpn;

import android.view.View;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The Stats tab: live graph, data usage table and the last 7 days. */
final class StatsController {
    private final VpnController vpn;
    private final SpeedGraphView graph;
    private final BarsView bars;
    private final TextView nowDown, nowUp, sessDown, sessUp, todayDown, todayUp, totalDown, totalUp, peakDown, peakUp, sessions;

    StatsController(MainActivity a, View root) {
        vpn = VpnController.get(a);
        graph = root.findViewById(R.id.stats_graph);
        bars = root.findViewById(R.id.stats_bars);
        nowDown = root.findViewById(R.id.stats_now_down);
        nowUp = root.findViewById(R.id.stats_now_up);
        sessDown = root.findViewById(R.id.stats_sess_down);
        sessUp = root.findViewById(R.id.stats_sess_up);
        todayDown = root.findViewById(R.id.stats_today_down);
        todayUp = root.findViewById(R.id.stats_today_up);
        totalDown = root.findViewById(R.id.stats_total_down);
        totalUp = root.findViewById(R.id.stats_total_up);
        peakDown = root.findViewById(R.id.stats_peak_down);
        peakUp = root.findViewById(R.id.stats_peak_up);
        sessions = root.findViewById(R.id.stats_sessions);
        refresh();
    }

    void onStatus(VpnController.Status s) {
        if (s != VpnController.Status.CONNECTED) {
            graph.clear();
            nowDown.setText("Download  0.0 Mbps");
            nowUp.setText("Upload  0.0 Mbps");
        }
        refresh();
    }

    void onTick() {
        if (!vpn.isConnected()) return;
        graph.push((float) vpn.rxMbps(), (float) vpn.txMbps());
        nowDown.setText("Download  " + Net.mbps(vpn.rxMbps()));
        nowUp.setText("Upload  " + Net.mbps(vpn.txMbps()));
        sessDown.setText(Net.bytes(vpn.sessionRx()));
        sessUp.setText(Net.bytes(vpn.sessionTx()));
        long[] t = Usage.today();
        todayDown.setText(Net.bytes(t[0]));
        todayUp.setText(Net.bytes(t[1]));
        totalDown.setText(Net.bytes(Prefs.getLong(Prefs.TOTAL_RX, 0)));
        totalUp.setText(Net.bytes(Prefs.getLong(Prefs.TOTAL_TX, 0)));
    }

    void refresh() {
        long[] t = Usage.today();
        sessDown.setText(Net.bytes(vpn.isConnected() ? vpn.sessionRx() : 0));
        sessUp.setText(Net.bytes(vpn.isConnected() ? vpn.sessionTx() : 0));
        todayDown.setText(Net.bytes(t[0]));
        todayUp.setText(Net.bytes(t[1]));
        totalDown.setText(Net.bytes(Prefs.getLong(Prefs.TOTAL_RX, 0)));
        totalUp.setText(Net.bytes(Prefs.getLong(Prefs.TOTAL_TX, 0)));
        peakDown.setText(Net.mbps(Prefs.getFloat(Prefs.PEAK_DOWN, 0)));
        peakUp.setText(Net.mbps(Prefs.getFloat(Prefs.PEAK_UP, 0)));
        sessions.setText("Sessions: " + Prefs.getInt(Prefs.SESSIONS, 0) + "   |   Connected today: " + Net.duration(t[2]));

        List<String> labels = new ArrayList<>();
        List<long[]> days = Usage.last(7, labels);
        long[] v = new long[days.size()];
        for (int i = 0; i < v.length; i++) v[i] = days.get(i)[0] + days.get(i)[1];
        bars.setData(v, labels.toArray(new String[0]));
    }
}
