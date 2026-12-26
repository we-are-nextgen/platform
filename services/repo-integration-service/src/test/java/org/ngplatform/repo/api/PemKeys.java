package org.ngplatform.repo.api;

import java.util.Arrays;
import java.util.Base64;

/** Test helpers for PEM keys. */
public final class PemKeys {

    private PemKeys() {
    }

    /** The PKCS#1 RSAPrivateKey inside a PKCS#8 PrivateKeyInfo (the octet string after the algorithm). */
    public static byte[] pkcs1(byte[] pkcs8) {
        int i = 0;
        i = skipHeader(pkcs8, i);           // SEQUENCE
        i += 3;                             // INTEGER 0
        i += 2 + pkcs8[i + 1];              // AlgorithmIdentifier SEQUENCE (short length)
        int start = skipHeader(pkcs8, i);   // OCTET STRING
        return Arrays.copyOfRange(pkcs8, start, pkcs8.length);
    }

    public static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }

    private static int skipHeader(byte[] der, int at) {
        int length = der[at + 1] & 0xff;
        return at + 2 + (length < 0x80 ? 0 : length & 0x7f);
    }
}
