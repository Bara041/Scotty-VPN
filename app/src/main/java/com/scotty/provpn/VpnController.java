package com.scotty.provpn;

import android.content.Context;
import android.os.SystemClock;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Statistics;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import java.io.IOException;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Owns the VPN tunnel (WireGuard GoBackend), the connection state and the live statistics.
 * The UI only talks to this class.
 */
final class VpnController {
    enum Status { DISCONNECTED, CONNECTING, CONNECTED, DISCONNECTING, ERROR }

    interface Listener {
        void onStatus(Status s, String message);
        void onTick();
        void onLog(String line);
    }

    private static VpnController inst;

    static synchronized VpnController get(Context c) {
        if (inst == null) inst = new VpnController(c.getApplicationContext());
        return inst;
    }

    private final Context app;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> tickFuture;
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ArrayList<String> logs = new ArrayList<>();
    private GoBackend backend;

    private final Tunnel tunnel = new Tunnel() {
        @Override public String getName() { return "scottypro"; }
        @Override public void onStateChange(Tunnel.State newState) {
            if (newState == Tunnel.State.DOWN) App.MAIN.post(VpnController.this::onTunnelDown);
        }
    };

    private volatile Status status = Status.DISCONNECTED;
    private volatile String message = "";
    private volatile Server server;
    private volatile TunnelMode mode = TunnelMode.DIRECT;
    private volatile String serverIp = "";
    private volatile boolean cancel = false;

    // live stats
    private volatile long connectedAt;
    private volatile long sessionRx, sessionTx;
    private volatile double rxMbps, txMbps;
    private volatile int pingMs = -1;
    private long lastRx, lastTx, lastTickAt;
    private int tickCount;
    private float peakDown, peakUp;

    private VpnController(Context c) { this.app = c; }

    // ------------------------------------------------------------------ public state

    Status status() { return status; }
    String message() { return message; }
    Server server() { return server; }
    TunnelMode mode() { return mode; }
    String serverIp() { return serverIp; }
    long sessionRx() { return sessionRx; }
    long sessionTx() { return sessionTx; }
    double rxMbps() { return rxMbps; }
    double txMbps() { return txMbps; }
    int pingMs() { return pingMs; }
    boolean isConnected() { return status == Status.CONNECTED; }
    boolean isBusy() { return status == Status.CONNECTING || status == Status.DISCONNECTING; }
    long elapsedMs() { return status == Status.CONNECTED ? SystemClock.elapsedRealtime() - connectedAt : 0; }

    synchronized List<String> logs() { return new ArrayList<>(logs); }
    synchronized void clearLogs() { logs.clear(); }

    void addListener(Listener l) { listeners.addIfAbsent(l); }
    void removeListener(Listener l) { listeners.remove(l); }

    // ------------------------------------------------------------------ connect / disconnect

    void connect(final Server s, final TunnelMode m) {
        if (status == Status.CONNECTING || status == Status.CONNECTED || status == Status.DISCONNECTING) return;
        server = s;
        mode = m;
        cancel = false;
        setStatus(Status.CONNECTING, "Connecting to " + s.name + "...");

        worker.execute(() -> {
            try {
                if (TimeBank.exhausted())
                    throw new IllegalStateException("Your daily time is used up. Open the menu and tap \"Earn more time!\".");
                if (s.isPlaceholder())
                    throw new IllegalStateException("This server is still the example entry. Put your own server details in servers.json (see README), then use Online/Offline Update.");

                ensureBackend();
                log("Server: " + s.name + "  |  Mode: " + m.label);

                List<String> apps = m.installed(app.getPackageManager());
                if (apps != null && apps.isEmpty())
                    throw new IllegalStateException(m.label.replace(" Package", "") + " is not installed on this phone.");
                if (apps != null) log("Tunnelling only: " + apps);

                String base = Provisioner.configFor(app, s, this::log);
                String text = ConfigText.transform(base, dnsOverride(), Prefs.getInt(Prefs.MTU, 0),
                        Prefs.getInt(Prefs.KEEPALIVE, 25), apps);
                Config cfg = ConfigText.parse(text);

                resolveServerIp(s);
                if (cancel) throw new CancelledException();

                log("Starting WireGuard tunnel...");
                backend.setState(tunnel, Tunnel.State.UP, cfg);

                // wait for the first handshake: bytes only come back when the server answered
                boolean ok = false;
                for (int i = 0; i < 24 && !cancel; i++) {
                    Thread.sleep(500);
                    Statistics st = backend.getStatistics(tunnel);
                    if (st.totalRx() > 0) { ok = true; break; }
                }
                if (cancel) throw new CancelledException();
                if (!ok) throw new IOException("The server did not answer (no handshake). Check that UDP port "
                        + portOf(s) + " is open on the server and your internet works.");

                connectedAt = SystemClock.elapsedRealtime();
                lastRx = lastTx = 0;
                lastTickAt = connectedAt;
                sessionRx = sessionTx = 0;
                rxMbps = txMbps = 0;
                pingMs = -1;
                tickCount = 0;
                peakDown = Prefs.getFloat(Prefs.PEAK_DOWN, 0);
                peakUp = Prefs.getFloat(Prefs.PEAK_UP, 0);
                log("Connected. Handshake OK.");
                setStatus(Status.CONNECTED, "Connected");
                startTicker();
            } catch (CancelledException e) {
                log("Cancelled.");
                quietDown();
                setStatus(Status.DISCONNECTED, "Disconnected");
            } catch (Throwable t) {
                String m2 = friendly(t);
                log("ERROR: " + m2);
                quietDown();
                setStatus(Status.ERROR, m2);
            }
        });
    }

    void disconnect() {
        Status s = status;
        if (s == Status.DISCONNECTED || s == Status.DISCONNECTING || s == Status.ERROR) return;
        if (s == Status.CONNECTING) {   // abort the connect in progress
            cancel = true;
            return;
        }
        setStatus(Status.DISCONNECTING, "Disconnecting...");
        worker.execute(() -> {
            stopTicker();
            try {
                if (backend != null) backend.setState(tunnel, Tunnel.State.DOWN, null);
            } catch (Throwable t) {
                log("Disconnect: " + friendly(t));
            }
            endSession();
            log("Disconnected.");
            setStatus(Status.DISCONNECTED, "Disconnected");
        });
    }

    /** Called when the system or another VPN app stops our tunnel. */
    private void onTunnelDown() {
        if (status == Status.CONNECTED) {
            stopTicker();
            endSession();
            log("The VPN was stopped by the system or another VPN app.");
            setStatus(Status.DISCONNECTED, "Disconnected");
        }
    }

    // ------------------------------------------------------------------ internals

    private void ensureBackend() {
        if (backend == null) backend = new GoBackend(app);
    }

    private void quietDown() {
        stopTicker();
        try {
            if (backend != null) backend.setState(tunnel, Tunnel.State.DOWN, null);
        } catch (Throwable ignored) { }
    }

    private void endSession() {
        Usage.flush();
        if (connectedAt != 0) Prefs.putInt(Prefs.SESSIONS, Prefs.getInt(Prefs.SESSIONS, 0) + 1);
        connectedAt = 0;
        rxMbps = txMbps = 0;
        Notif.cancel(app);
    }

    private void startTicker() {
        stopTicker();
        tickFuture = ticker.scheduleWithFixedDelay(this::tick, 1, 1, TimeUnit.SECONDS);
    }

    private void stopTicker() {
        if (tickFuture != null) { tickFuture.cancel(false); tickFuture = null; }
    }

    private void tick() {
        try {
            if (status != Status.CONNECTED || backend == null) return;
            Statistics st = backend.getStatistics(tunnel);
            long rx = st.totalRx(), tx = st.totalTx();
            long now = SystemClock.elapsedRealtime();
            double dt = Math.max(0.2, (now - lastTickAt) / 1000.0);
            long dRx = Math.max(0, rx - lastRx), dTx = Math.max(0, tx - lastTx);
            rxMbps = dRx * 8.0 / dt / 1e6;
            txMbps = dTx * 8.0 / dt / 1e6;
            lastRx = rx; lastTx = tx; lastTickAt = now;
            sessionRx = rx; sessionTx = tx;

            if (rxMbps > peakDown) { peakDown = (float) rxMbps; Prefs.putFloat(Prefs.PEAK_DOWN, peakDown); }
            if (txMbps > peakUp) { peakUp = (float) txMbps; Prefs.putFloat(Prefs.PEAK_UP, peakUp); }

            Usage.add(dRx, dTx, (long) (dt * 1000));
            if (tickCount % 10 == 0) Usage.flush();
            TimeBank.consume((long) (dt * 1000));

            if (tickCount % 15 == 1) {
                String[] hp = server.pingHostPort();
                pingMs = Net.medianPing(hp[0], Integer.parseInt(hp[1]), 3, 2500);
            }
            if (tickCount % 5 == 0) Notif.show(app, server.name + "  |  " + mode.label.replace("  ", " "));
            tickCount++;

            App.MAIN.post(() -> { for (Listener l : listeners) l.onTick(); });

            if (TimeBank.exhausted()) {
                log("Daily time used up. Disconnecting.");
                disconnect();
            }
        } catch (Throwable t) {
            log("Stats: " + friendly(t));
        }
    }

    private void resolveServerIp(Server s) {
        String h = s.host();
        try {
            serverIp = InetAddress.getByName(h).getHostAddress();
        } catch (Exception e) {
            serverIp = h;
        }
    }

    private static String portOf(Server s) {
        if (s.endpoint == null) return "51820";
        int i = s.endpoint.lastIndexOf(':');
        return i > 0 ? s.endpoint.substring(i + 1) : "51820";
    }

    /** DNS servers chosen in Custom DNS, or null to keep the server's own. */
    static String dnsOverride() {
        String m = Prefs.get(Prefs.DNS_MODE, "auto");
        switch (m) {
            case "cloudflare": return "1.1.1.1, 1.0.0.1";
            case "google": return "8.8.8.8, 8.8.4.4";
            case "quad9": return "9.9.9.9, 149.112.112.112";
            case "adguard": return "94.140.14.14, 94.140.15.15";
            case "custom": {
                String a = Prefs.get(Prefs.DNS1, "").trim(), b = Prefs.get(Prefs.DNS2, "").trim();
                if (a.isEmpty()) return null;
                return b.isEmpty() ? a : a + ", " + b;
            }
            default: return null;
        }
    }

    private static String friendly(Throwable t) {
        if (t instanceof UnsatisfiedLinkError || t instanceof NoClassDefFoundError)
            return "The VPN engine could not load on this phone (unsupported CPU).";
        String m = t.getMessage();
        if (m == null || m.isEmpty()) m = t.getClass().getSimpleName();
        return m;
    }

    private static final class CancelledException extends Exception { }

    // ------------------------------------------------------------------ state + log fan-out

    private void setStatus(Status s, String msg) {
        status = s;
        message = msg;
        if (s == Status.CONNECTED) Notif.show(app, server.name);
        final Status fs = s;
        final String fm = msg;
        App.MAIN.post(() -> { for (Listener l : listeners) l.onStatus(fs, fm); });
    }

    void log(String line) {
        final String stamped = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + line;
        synchronized (this) {
            logs.add(stamped);
            while (logs.size() > 500) logs.remove(0);
        }
        App.MAIN.post(() -> { for (Listener l : listeners) l.onLog(stamped); });
    }
}
