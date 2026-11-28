package com.scotty.provpn;

import com.wireguard.crypto.KeyPair;

/** The WireGuard key pair of this phone. Generated once; the private key never leaves the device. */
final class Keys {
    private Keys() {}

    static synchronized String priv() {
        ensure();
        return Prefs.get(Prefs.PRIV, "");
    }

    static synchronized String pub() {
        ensure();
        return Prefs.get(Prefs.PUB, "");
    }

    private static void ensure() {
        if (Prefs.get(Prefs.PRIV, null) != null && Prefs.get(Prefs.PUB, null) != null) return;
        KeyPair kp = new KeyPair();
        Prefs.put(Prefs.PRIV, kp.getPrivateKey().toBase64());
        Prefs.put(Prefs.PUB, kp.getPublicKey().toBase64());
    }

    static synchronized void reset() {
        Prefs.remove(Prefs.PRIV);
        Prefs.remove(Prefs.PUB);
        for (Server s : ServerStore.all()) Prefs.remove("prov_" + s.id);
    }
}
