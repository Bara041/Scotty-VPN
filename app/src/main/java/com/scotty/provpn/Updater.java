package com.scotty.provpn;

import java.io.IOException;

/** "Online Update": downloads servers.json from the update URL. */
final class Updater {
    private Updater() {}

    static String url(MainActivity a) {
        return Prefs.get(Prefs.UPDATE_URL, a.getString(R.string.default_update_url)).trim();
    }

    static void check(final MainActivity a, final boolean verbose) {
        final String url = url(a);
        if (url.isEmpty()) {
            if (verbose) Ui.toast(a, "Set your update URL first (Settings > Update URL).");
            return;
        }
        if (verbose) Ui.toast(a, "Checking for updates...");
        App.IO.execute(() -> {
            String msg;
            boolean changed = false;
            try {
                String json = Net.get(url, 10000);
                String old = ServerStore.version;
                String err = ServerStore.importJson(json);
                if (err != null) {
                    msg = err;
                } else {
                    changed = true;
                    msg = old.equals(ServerStore.version)
                            ? "Servers refreshed (v" + ServerStore.version + ")"
                            : "Updated servers to v" + ServerStore.version;
                }
            } catch (IOException e) {
                msg = "Update failed: " + e.getMessage();
            }
            final boolean ch = changed;
            final String fm = msg;
            App.MAIN.post(() -> {
                if (ch) a.onServersChanged();
                if (verbose || ch) Ui.toast(a, fm);
                VpnController.get(a).log(fm);
            });
        });
    }
}
