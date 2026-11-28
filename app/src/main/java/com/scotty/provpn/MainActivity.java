package com.scotty.provpn;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class MainActivity extends AppCompatActivity implements VpnController.Listener {
    static final int HOME = 0, SERVERS = 1, STATS = 2, SETTINGS = 3, TUNNEL = 4;

    interface UriCallback { void onUri(Uri uri); }

    private static final String[] NAV_ICONS = {"home", "servers", "stats", "settings"};
    private static final String[] NAV_LABELS = {"Home", "Servers", "Stats", "Settings"};

    private DrawerLayout drawer;
    private final View[] pages = new View[5];
    private final LinearLayout[] navItems = new LinearLayout[4];
    private int current = -1;
    private TextView title;
    private IconView themeIcon;

    private HomeController home;
    private ServersController servers;
    private StatsController stats;
    private SettingsController settings;
    private TunnelProController tunnel;

    private VpnController vpn;
    private Server pendingServer;
    private TunnelMode pendingMode;
    private Server reconnectServer;
    private TunnelMode reconnectMode;
    private UriCallback docCallback;

    // ---- activity result launchers (must be created before the activity starts)
    private final ActivityResultLauncher<Intent> vpnLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() == RESULT_OK) doConnect();
                else Ui.toast(this, "VPN permission was not granted.");
            });

    private final ActivityResultLauncher<String> notifLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> continueConnect());

    private final ActivityResultLauncher<String[]> docLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                UriCallback cb = docCallback;
                docCallback = null;
                if (uri != null && cb != null) cb.onUri(uri);
            });

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_main);
        vpn = VpnController.get(this);

        drawer = findViewById(R.id.drawer);
        title = findViewById(R.id.title);
        themeIcon = findViewById(R.id.icon_theme);
        pages[HOME] = findViewById(R.id.page_home);
        pages[SERVERS] = findViewById(R.id.page_servers);
        pages[STATS] = findViewById(R.id.page_stats);
        pages[SETTINGS] = findViewById(R.id.page_settings);
        pages[TUNNEL] = findViewById(R.id.page_tunnel);

        home = new HomeController(this, pages[HOME]);
        servers = new ServersController(this, pages[SERVERS]);
        stats = new StatsController(this, pages[STATS]);
        settings = new SettingsController(this, pages[SETTINGS]);
        tunnel = new TunnelProController(this, pages[TUNNEL]);

        buildNav();
        buildDrawer();
        updateThemeIcon();

        findViewById(R.id.btn_menu).setOnClickListener(v -> drawer.openDrawer(Gravity.START));
        findViewById(R.id.drawer_close).setOnClickListener(v -> drawer.closeDrawer(Gravity.START));
        findViewById(R.id.btn_theme).setOnClickListener(v -> {
            boolean dark = !Prefs.getBool(Prefs.DARK, true);
            Prefs.putBool(Prefs.DARK, dark);
            AppCompatDelegate.setDefaultNightMode(dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        });
        findViewById(R.id.btn_more).setOnClickListener(this::showMoreMenu);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (drawer.isDrawerOpen(Gravity.START)) drawer.closeDrawer(Gravity.START);
                else if (current != HOME) showPage(HOME);
                else { setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); }
            }
        });

        showPage(HOME);

        if (saved == null) {
            if (Prefs.getBool(Prefs.AUTOUPDATE, true)) Updater.check(this, false);
            if (Prefs.getBool(Prefs.AUTOCONNECT, false) && vpn.status() == VpnController.Status.DISCONNECTED)
                requestConnect(ServerStore.selected(), TunnelMode.current());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        vpn.addListener(this);
        onStatus(vpn.status(), vpn.message());
        onTick();
    }

    @Override
    protected void onStop() {
        super.onStop();
        vpn.removeListener(this);
    }

    // ------------------------------------------------------------------ navigation

    void showPage(int index) {
        current = index;
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        if (index == TUNNEL) title.setText(Ui.accentTitle(this, "Scotty Pro", "Tunnel Pro"));
        else if (index == SERVERS) title.setText("Servers");
        else if (index == STATS) title.setText("Statistics");
        else if (index == SETTINGS) title.setText("Settings");
        else title.setText(Ui.accentTitle(this, "Scotty Pro", "VPN"));
        for (int i = 0; i < navItems.length; i++) {
            boolean on = i == index;
            int c = Ui.color(this, on ? R.color.accent_cyan : R.color.nav_inactive);
            ((IconView) navItems[i].getChildAt(0)).setTint(c);
            ((TextView) navItems[i].getChildAt(1)).setTextColor(c);
        }
        if (index == SERVERS) servers.refresh();
        if (index == STATS) stats.refresh();
        if (index == SETTINGS) settings.refresh();
        if (index == TUNNEL) tunnel.refresh();
        drawer.closeDrawer(Gravity.START);
    }

    private void buildNav() {
        LinearLayout nav = findViewById(R.id.nav);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setFocusable(true);
            item.setBackground(Ui.selectable(this));
            IconView ic = new IconView(this);
            ic.setIcon(NAV_ICONS[i]);
            item.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
            TextView tv = new TextView(this);
            tv.setText(NAV_LABELS[i]);
            tv.setTextSize(11);
            tv.setGravity(Gravity.CENTER);
            item.addView(tv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            item.setOnClickListener(v -> showPage(idx));
            nav.addView(item, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            navItems[i] = item;
        }
    }

    private void buildDrawer() {
        LinearLayout list = findViewById(R.id.drawer_items);
        int cy = Ui.color(this, R.color.accent_cyan);
        int bl = Ui.color(this, R.color.accent_blue);
        list.addView(drawerRow("bolt", Ui.color(this, R.color.gold), "Tunnel Pro", v -> showPage(TUNNEL)));
        list.addView(drawerRow("iphunt", bl, "IP Hunt", v -> { close(); Tools.ipHunt(this); }));
        list.addView(drawerRow("dns", cy, "Custom DNS", v -> { close(); Tools.customDns(this); }));
        list.addView(drawerRow("tether", bl, "Tethering", v -> { close(); Tools.tethering(this); }));
        list.addView(drawerRow("cloud_dl", cy, "Online Update", v -> { close(); Updater.check(this, true); }));
        list.addView(drawerRow("settings", bl, "Settings", v -> showPage(SETTINGS)));
        list.addView(Ui.divider(this));
        list.addView(drawerRow("file_dl", cy, "Offline Update", v -> { close(); Tools.offlineUpdate(this); }));
        list.addView(drawerRow("trash", bl, "Clear Data", v -> { close(); Tools.clearData(this); }));
        list.addView(Ui.divider(this));
        list.addView(drawerRow("star", cy, "Earn more time!", v -> { close(); Tools.earnTime(this); }));
        list.addView(drawerRow("book", bl, "Beginner Tutorial", v -> { close(); Tools.tutorial(this); }));
        list.addView(drawerRow("note", cy, "Updates Notes", v -> { close(); Tools.updateNotes(this); }));
    }

    private View drawerRow(String icon, int color, String label, View.OnClickListener l) {
        return Ui.row(this, icon, color, label, null, null, l);
    }

    private void close() { drawer.closeDrawer(Gravity.START); }

    private void showMoreMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Refresh servers");
        m.getMenu().add(0, 2, 1, "Share app");
        if (!getString(R.string.channel_url).trim().isEmpty()) m.getMenu().add(0, 3, 2, "Join our channel");
        m.getMenu().add(0, 4, 3, "About");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: Updater.check(this, true); break;
                case 2: {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text));
                    startActivity(Intent.createChooser(i, "Share Scotty Pro VPN"));
                    break;
                }
                case 3:
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.channel_url).trim()))); }
                    catch (Exception e) { Ui.toast(this, "Could not open the link."); }
                    break;
                case 4: Tools.about(this); break;
                default: break;
            }
            return true;
        });
        m.show();
    }

    private void updateThemeIcon() {
        // sun = "switch to light", moon = "switch to dark"
        themeIcon.setIcon(Prefs.getBool(Prefs.DARK, true) ? "sun" : "moon");
    }

    // ------------------------------------------------------------------ connect flow

    void toggleConnection() {
        VpnController.Status s = vpn.status();
        if (s == VpnController.Status.CONNECTED || s == VpnController.Status.CONNECTING) vpn.disconnect();
        else if (s != VpnController.Status.DISCONNECTING) requestConnect(ServerStore.selected(), TunnelMode.current());
    }

    /** Connect (asking for the VPN / notification permission first when needed). */
    void requestConnect(Server s, TunnelMode m) {
        if (s == null) { Ui.toast(this, "Pick a server first."); return; }
        pendingServer = s;
        pendingMode = m;
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !Prefs.getBool("asked_notif", false)) {
            Prefs.putBool("asked_notif", true);
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        continueConnect();
    }

    private void continueConnect() {
        Intent i = VpnService.prepare(this);
        if (i != null) vpnLauncher.launch(i);
        else doConnect();
    }

    private void doConnect() {
        if (pendingServer == null) return;
        Prefs.put(Prefs.MODE, pendingMode.id);
        vpn.connect(pendingServer, pendingMode);
    }

    /** Switch server or mode: disconnect first if connected, then connect again. */
    void reconnect(Server s, TunnelMode m) {
        VpnController.Status st = vpn.status();
        if (st == VpnController.Status.CONNECTED || st == VpnController.Status.CONNECTING) {
            reconnectServer = s;
            reconnectMode = m;
            if (st == VpnController.Status.CONNECTING) {
                Ui.toast(this, "Finish or cancel the current connection first.");
                reconnectServer = null;
                return;
            }
            vpn.disconnect();
        } else {
            requestConnect(s, m);
        }
    }

    // ------------------------------------------------------------------ VpnController.Listener

    @Override
    public void onStatus(VpnController.Status s, String message) {
        home.onStatus(s, message);
        tunnel.onStatus(s);
        stats.onStatus(s);
        if (s == VpnController.Status.DISCONNECTED && reconnectServer != null) {
            Server rs = reconnectServer;
            TunnelMode rm = reconnectMode;
            reconnectServer = null;
            reconnectMode = null;
            requestConnect(rs, rm);
        }
        if (s == VpnController.Status.ERROR && !isFinishing() && !isDestroyed() && !message.equals(lastShownError)) {
            lastShownError = message;
            new AlertDialog.Builder(this, R.style.ScottyDialog)
                    .setTitle("Could not connect")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show();
        }
        if (s != VpnController.Status.ERROR) lastShownError = null;
    }

    private String lastShownError;

    @Override
    public void onTick() {
        home.onTick();
        stats.onTick();
    }

    @Override
    public void onLog(String line) {
        tunnel.onLog(line);
    }

    // ------------------------------------------------------------------ shared helpers for controllers

    /** Called after the server list was replaced (update / import). */
    void onServersChanged() {
        servers.refresh();
        home.refreshServer();
        tunnel.refresh();
    }

    void pickFile(String[] mimeTypes, UriCallback cb) {
        docCallback = cb;
        docLauncher.launch(mimeTypes);
    }

    /** Reads a (small) text file chosen with the document picker. */
    void readText(Uri uri, final TextCallback cb) {
        App.IO.execute(() -> {
            String text = null;
            String err = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Could not open the file");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    total += n;
                    if (total > 2_000_000) throw new IOException("File is too large");
                }
                text = out.toString("UTF-8");
            } catch (Exception e) {
                err = e.getMessage() == null ? "Could not read the file" : e.getMessage();
            }
            final String ft = text, fe = err;
            App.MAIN.post(() -> cb.done(ft, fe));
        });
    }

    interface TextCallback { void done(String text, String error); }

    VpnController vpn() { return vpn; }

    HomeController home() { return home; }

    ServersController serversController() { return servers; }

    TunnelProController tunnelController() { return tunnel; }
}
