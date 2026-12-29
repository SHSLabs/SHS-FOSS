package de.baumann.browser.session;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Host-only key lifecycle; the production envelope uses the real JVM AES-GCM provider. */
final class TestKeys implements SessionCipher.Keys {
    final Map<String, SecretKey> entries = new HashMap<>();
    boolean denyCreation;
    boolean denyDeletion;
    int creations;

    @Override public SecretKey find(String alias) {
        return entries.get(alias);
    }

    @Override public SecretKey create(String alias) throws GeneralSecurityException, IOException {
        if (denyCreation || entries.containsKey(alias)) throw new IOException("Creation denied");
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        SecretKey key = generator.generateKey();
        entries.put(alias, key);
        creations++;
        return key;
    }

    @Override public void delete(String alias) throws IOException {
        if (denyDeletion) throw new IOException("Deletion denied");
        entries.remove(alias);
    }
}
