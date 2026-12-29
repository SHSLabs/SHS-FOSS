package de.baumann.browser.session;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.ProviderException;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Version byte, provider-generated 96-bit nonce, ciphertext and 128-bit tag. */
final class SessionCipher {
    private static final byte VERSION = 1;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String PREFIX = "de.baumann.browser.sessions.v1.";

    interface Keys {
        SecretKey find(String alias) throws GeneralSecurityException, IOException;
        SecretKey create(String alias) throws GeneralSecurityException, IOException;
        void delete(String alias) throws GeneralSecurityException, IOException;
    }

    static final class AndroidKeys implements Keys {
        private static final String PROVIDER = "AndroidKeyStore";
        private KeyStore store;

        private KeyStore store() throws GeneralSecurityException, IOException {
            if (store == null) {
                KeyStore loaded = KeyStore.getInstance(PROVIDER);
                loaded.load(null);
                store = loaded;
            }
            return store;
        }

        @Override public SecretKey find(String alias) throws GeneralSecurityException, IOException {
            return (SecretKey) store().getKey(alias, null);
        }

        @Override public SecretKey create(String alias) throws GeneralSecurityException, IOException {
            if (store().containsAlias(alias)) throw new IOException("Session key already exists");
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
            generator.init(new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            return generator.generateKey();
        }

        @Override public void delete(String alias) throws GeneralSecurityException, IOException {
            store().deleteEntry(alias);
            if (store().containsAlias(alias)) throw new IOException("Session key still present");
        }
    }

    private final Keys keys;

    SessionCipher(Keys keys) {
        this.keys = keys;
    }

    // The registry key is never used directly for a profile, proxy secret or snapshot.
    private static String alias(String id) {
        return PREFIX + (id == null ? "registry" : "profile." + id);
    }

    boolean hasRegistryKey() throws IOException {
        try {
            return keys.find(alias(null)) != null;
        } catch (GeneralSecurityException | ProviderException e) {
            throw new IOException("Cannot check session key", e);
        }
    }

    /** Only for new identities or retrying an unpublished migration, never during decryption. */
    void provision(String id) throws IOException {
        try {
            String alias = alias(id);
            if (keys.find(alias) == null) keys.create(alias);
        } catch (GeneralSecurityException | ProviderException e) {
            throw new IOException("Cannot provision session key", e);
        }
    }

    void revoke(String id) throws IOException {
        if (id == null) throw new IllegalArgumentException("Expected session ID");
        try {
            keys.delete(alias(id));
        } catch (GeneralSecurityException | ProviderException e) {
            throw new IOException("Cannot revoke session key", e);
        }
    }

    private Cipher init(String id, String purpose, byte[] nonce) throws GeneralSecurityException, IOException {
        String alias = alias(id);
        SecretKey key = keys.find(alias);
        if (key == null) throw new IOException("Missing session key");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        if (nonce == null) cipher.init(Cipher.ENCRYPT_MODE, key);
        else cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD((alias + ":" + purpose).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    byte[] seal(String id, String purpose, byte[] plaintext) throws IOException {
        try {
            Cipher cipher = init(id, purpose, null);
            byte[] nonce = cipher.getIV();
            if (nonce == null || nonce.length != NONCE_BYTES) throw new IOException("Invalid session nonce");
            byte[] encrypted = cipher.doFinal(plaintext);
            return ByteBuffer.allocate(1 + NONCE_BYTES + encrypted.length)
                    .put(VERSION).put(nonce).put(encrypted).array();
        } catch (GeneralSecurityException | ProviderException e) {
            throw new IOException("Cannot encrypt session record", e);
        }
    }

    byte[] open(String id, String purpose, byte[] envelope) throws IOException {
        int offset = 1 + NONCE_BYTES;
        if (envelope.length < offset + TAG_BITS / 8 || envelope[0] != VERSION) {
            throw new IOException("Invalid encrypted session record");
        }
        try {
            Cipher cipher = init(id, purpose, Arrays.copyOfRange(envelope, 1, offset));
            return cipher.doFinal(envelope, offset, envelope.length - offset);
        } catch (GeneralSecurityException | ProviderException e) {
            throw new IOException("Cannot authenticate session record", e);
        }
    }
}
