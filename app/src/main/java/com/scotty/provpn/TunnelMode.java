package com.scotty.provpn;

import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.List;

/** How the tunnel is used: everything (Direct) or only a set of apps (packages). */
enum TunnelMode {
    DIRECT("direct", "Direct Connect  WiFi / Data", "wifi", null),
    INSTAGRAM("instagram", "Instagram Package", "apps", new String[]{"com.instagram.android", "com.instagram.lite"}),
    TIKTOK("tiktok", "TikTok Package", "apps", new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"}),
    COD("cod", "Call Of Duty Package", "apps", new String[]{"com.activision.callofduty.shooter", "com.garena.game.codm", "com.tencent.tmgp.cod"}),
    WHATSAPP("whatsapp", "WhatsApp Package", "apps", new String[]{"com.whatsapp", "com.whatsapp.w4b"});

    final String id;
    final String label;
    final String icon;
    final String[] packages;

    TunnelMode(String id, String label, String icon, String[] packages) {
        this.id = id;
        this.label = label;
        this.icon = icon;
        this.packages = packages;
    }

    /** Installed apps of this package. Null for DIRECT (= all apps). */
    List<String> installed(PackageManager pm) {
        if (packages == null) return null;
        List<String> out = new ArrayList<>();
        for (String p : packages) {
            try {
                pm.getPackageInfo(p, 0);
                out.add(p);
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        return out;
    }

    static TunnelMode current() {
        String id = Prefs.get(Prefs.MODE, DIRECT.id);
        for (TunnelMode m : values()) if (m.id.equals(id)) return m;
        return DIRECT;
    }
}
