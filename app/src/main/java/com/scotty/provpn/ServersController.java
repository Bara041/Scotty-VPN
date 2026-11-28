package com.scotty.provpn;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The Servers tab: search, Recommended / All Networks, tap to select. */
final class ServersController {
    private final MainActivity a;
    private final TextView tabRec, tabAll, empty;
    private final EditText search;
    private final Adapter adapter = new Adapter();
    private boolean recommendedOnly = true;

    ServersController(MainActivity activity, View root) {
        a = activity;
        tabRec = root.findViewById(R.id.srv_tab_rec);
        tabAll = root.findViewById(R.id.srv_tab_all);
        empty = root.findViewById(R.id.srv_empty);
        search = root.findViewById(R.id.srv_search);
        RecyclerView list = root.findViewById(R.id.srv_list);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(adapter);

        tabRec.setOnClickListener(v -> { recommendedOnly = true; refresh(); });
        tabAll.setOnClickListener(v -> { recommendedOnly = false; refresh(); });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { refresh(); }
        });
    }

    void refresh() {
        tabRec.setBackgroundResource(recommendedOnly ? R.drawable.bg_tab_selected : 0);
        tabAll.setBackgroundResource(recommendedOnly ? 0 : R.drawable.bg_tab_selected);
        tabRec.setTextColor(Ui.color(a, recommendedOnly ? R.color.white : R.color.text));
        tabAll.setTextColor(Ui.color(a, recommendedOnly ? R.color.text : R.color.white));

        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Server> out = new ArrayList<>();
        for (Server s : ServerStore.all()) {
            if (recommendedOnly && !s.recommended) continue;
            if (!q.isEmpty()) {
                String hay = (s.name + " " + s.tagLine() + " " + s.countryName() + " " + s.country).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.add(s);
        }
        adapter.set(out);
        empty.setVisibility(out.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void onPick(Server s) {
        VpnController vpn = a.vpn();
        boolean same = vpn.server() != null && vpn.server().id.equals(s.id);
        ServerStore.select(s.id);
        refresh();
        a.home().refreshServer();
        if (vpn.isConnected() && !same) {
            Ui.toast(a, "Switching to " + s.name + "...");
            a.reconnect(s, TunnelMode.current());
        }
        a.showPage(MainActivity.HOME);
    }

    private final class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        private List<Server> items = new ArrayList<>();

        void set(List<Server> l) {
            items = l;
            notifyDataSetChanged();
        }

        @Override
        public VH onCreateViewHolder(ViewGroup p, int t) {
            return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_server, p, false));
        }

        @Override
        public void onBindViewHolder(VH h, int i) {
            final Server s = items.get(i);
            boolean sel = Prefs.get(Prefs.SELECTED, "").equals(s.id)
                    || (Prefs.get(Prefs.SELECTED, "").isEmpty() && ServerStore.selected() != null && ServerStore.selected().id.equals(s.id));
            h.name.setText(s.name);
            h.tags.setText(s.tagLine());
            h.badge.setText(s.badge);
            h.row.setBackgroundResource(sel ? R.drawable.bg_row_sel : 0);
            h.name.setTextColor(Ui.color(a, sel ? R.color.white : R.color.text));
            h.tags.setTextColor(Ui.color(a, sel ? R.color.white : R.color.text2));
            h.check.setVisibility(sel ? View.VISIBLE : View.GONE);

            if ("country".equals(s.type) && s.country.length() == 2) {
                h.icon.setVisibility(View.GONE);
                h.flag.setVisibility(View.VISIBLE);
                h.flag.setText(s.flag());
            } else {
                h.flag.setVisibility(View.GONE);
                h.icon.setVisibility(View.VISIBLE);
                if (sel) { h.icon.setIcon("bolt"); h.icon.setTint(Ui.color(a, R.color.white)); }
                else if ("proxy".equals(s.type)) { h.icon.setIcon("servers"); h.icon.setTint(Ui.color(a, R.color.green)); }
                else if ("custom".equals(s.type)) { h.icon.setIcon("file_cfg"); h.icon.setTint(Ui.color(a, R.color.accent_cyan)); }
                else { h.icon.setIcon("crown"); h.icon.setTint(Ui.color(a, R.color.gold)); }
            }
            h.row.setOnClickListener(v -> onPick(s));
        }

        @Override
        public int getItemCount() { return items.size(); }

        final class VH extends RecyclerView.ViewHolder {
            final View row;
            final IconView icon, check;
            final TextView flag, name, tags, badge;

            VH(View v) {
                super(v);
                row = v.findViewById(R.id.row);
                icon = v.findViewById(R.id.srv_icon);
                check = v.findViewById(R.id.srv_check);
                flag = v.findViewById(R.id.srv_flag);
                name = v.findViewById(R.id.srv_name);
                tags = v.findViewById(R.id.srv_tags);
                badge = v.findViewById(R.id.srv_badge);
            }
        }
    }
}
