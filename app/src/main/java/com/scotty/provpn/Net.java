package com.scotty.provpn;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/** Small network + formatting helpers. */
final class Net {
    private Net() {}

    static String get(String url, int timeoutMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setRequestProperty("User-Agent", "ScottyProVPN/1.0");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            return readAll(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    static String postJson(String url, String body, int timeoutMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "ScottyProVPN/1.0");
        try {
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            OutputStream os = c.getOutputStream();
            os.write(b);
            os.close();
            int code = c.getResponseCode();
            if (code == 401 || code == 403) throw new IOException("Server refused the access token (HTTP " + code + ")");
            if (code == 429) throw new IOException("Too many requests. Try again in a few minutes.");
            if (code == 507) throw new IOException("This server is full. Pick another server.");
            if (code < 200 || code >= 300) throw new IOException("Server error (HTTP " + code + ")");
            return readAll(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        int total = 0;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            total += n;
            if (total > 2_000_000) throw new IOException("Response too large");
        }
        in.close();
        return out.toString("UTF-8");
    }

    /** TCP connect time in ms, or -1 when it fails. */
    static int tcpPing(String host, int port, int timeoutMs) {
        Socket s = new Socket();
        long t0 = System.nanoTime();
        try {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return (int) Math.max(1, (System.nanoTime() - t0) / 1_000_000L);
        } catch (Exception e) {
            return -1;
        } finally {
            try { s.close(); } catch (IOException ignored) { }
        }
    }

    /** Median of a few pings; -1 if all fail. */
    static int medianPing(String host, int port, int tries, int timeoutMs) {
        int[] r = new int[tries];
        int ok = 0;
        for (int i = 0; i < tries; i++) {
            int p = tcpPing(host, port, timeoutMs);
            if (p > 0) r[ok++] = p;
        }
        if (ok == 0) return -1;
        int[] v = Arrays.copyOf(r, ok);
        Arrays.sort(v);
        return v[ok / 2];
    }

    static String bytes(long b) {
        if (b < 1024) return b + " B";
        double v = b;
        String[] u = {"KB", "MB", "GB", "TB"};
        int i = -1;
        do { v /= 1024.0; i++; } while (v >= 1024 && i < u.length - 1);
        return String.format(Locale.US, v >= 100 ? "%.0f %s" : "%.1f %s", v, u[i]);
    }

    static String duration(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    static String mbps(double v) {
        return String.format(Locale.US, "%.1f Mbps", v);
    }
}
