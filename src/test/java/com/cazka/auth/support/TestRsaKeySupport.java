package com.cazka.auth.support;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

public final class TestRsaKeySupport {

    private static final KeyPair SHARED_TEST_KEY_PAIR = generateRsaKeyPair();

    private TestRsaKeySupport() {}

    public static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Failed to generate RSA test keypair", ex);
        }
    }

    public static String sharedPrivateKeyPem() {
        return toPrivateKeyPem(SHARED_TEST_KEY_PAIR);
    }

    public static String sharedPublicKeyPem() {
        return toPublicKeyPem(SHARED_TEST_KEY_PAIR);
    }

    public static String toPrivateKeyPem(KeyPair keyPair) {
        String encoded = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + encoded + "\n-----END PRIVATE KEY-----";
    }

    public static String toPublicKeyPem(KeyPair keyPair) {
        String encoded = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        return "-----BEGIN PUBLIC KEY-----\n" + encoded + "\n-----END PUBLIC KEY-----";
    }
}
