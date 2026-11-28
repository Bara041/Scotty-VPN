package com.scotty.provpn;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Optional daily time allowance. Turned on by "time_limit_minutes" in servers.json (0 = unlimited).
 * "Earn more time" lets the user claim a bonus once every 24 hours.
 */
final class TimeBank {
    private TimeBank() {}

    private static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(Calendar.getInstance().getTime());
    }

    static boolean unlimited() { return ServerStore.timeLimitMin <= 0; }

    private static void rollover() {
        if (!today().equals(Prefs.get(Prefs.BANK_DAY, ""))) {
            Prefs.put(Prefs.BANK_DAY, today());
            Prefs.putLong(Prefs.BANK_MS, ServerStore.timeLimitMin * 60_000L);
        }
    }

    static synchronized long remainingMs() {
        if (unlimited()) return Long.MAX_VALUE;
        rollover();
        return Math.max(0, Prefs.getLong(Prefs.BANK_MS, 0));
    }

    static synchronized void consume(long ms) {
        if (unlimited()) return;
        rollover();
        Prefs.putLong(Prefs.BANK_MS, Math.max(0, Prefs.getLong(Prefs.BANK_MS, 0) - ms));
    }

    static boolean exhausted() { return !unlimited() && remainingMs() <= 0; }

    static boolean canClaimBonus() {
        return !unlimited() && System.currentTimeMillis() - Prefs.getLong(Prefs.BONUS_AT, 0) >= 24L * 3600_000L;
    }

    static synchronized void claimBonus() {
        if (!canClaimBonus()) return;
        rollover();
        Prefs.putLong(Prefs.BANK_MS, Prefs.getLong(Prefs.BANK_MS, 0) + ServerStore.bonusMin * 60_000L);
        Prefs.putLong(Prefs.BONUS_AT, System.currentTimeMillis());
    }
}
