package de.baumann.browser.session;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.io.IOException;
import java.util.Base64;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * In-memory PINs and lock state, keyed by session ID. Share one instance across sessions.
 * Run PIN operations off the UI thread and clear the caller's PIN array after use.
 */
public final class SessionLock {
    private static final int ITERATIONS = 600_000;
    private static final int HASH_BITS = 256;
    private static final int SALT_BYTES = 16;

    private final SecureRandom random = new SecureRandom();
    private final ConcurrentMap<String, Entry> entries = new ConcurrentHashMap<>();

    // Identity matters: relocking must invalidate even an already-running unlock attempt.
    private static final class Entry {
        final byte[] salt;
        final byte[] hash;
        final boolean locked;

        Entry(byte[] salt, byte[] hash, boolean locked) {
            this.salt = salt;
            this.hash = hash;
            this.locked = locked;
        }

        boolean matches(char[] pin) {
            if (!validPin(pin)) return false;
            byte[] candidate = hashPin(pin, salt);
            try {
                return MessageDigest.isEqual(hash, candidate);
            } finally {
                Arrays.fill(candidate, (byte) 0);
            }
        }
    }

    /** Enroll a 4–12 digit PIN and lock immediately. Never overwrite an existing PIN. */
    public void setPin(String id, char[] pin) {
        requireId(id);
        if (!validPin(pin)) throw new IllegalArgumentException("Expected 4–12 PIN digits");
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        Entry entry = new Entry(salt, hashPin(pin, salt), true);
        if (entries.putIfAbsent(id, entry) != null) {
            throw new IllegalStateException("Session already has a PIN");
        }
    }

    public boolean hasPin(String id) {
        return entries.containsKey(requireId(id));
    }

    String verifier(String id) {
        Entry entry = entries.get(requireId(id));
        byte[] bytes = Arrays.copyOf(entry.salt, SALT_BYTES + entry.hash.length);
        System.arraycopy(entry.hash, 0, bytes, SALT_BYTES, entry.hash.length);
        return Base64.getEncoder().encodeToString(bytes);
    }

    void restoreLocked(String id, String verifier) throws IOException {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(verifier);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid PIN verifier");
        }
        if (bytes.length != SALT_BYTES + HASH_BITS / 8) throw new IOException("Invalid PIN verifier");
        entries.put(requireId(id), new Entry(Arrays.copyOf(bytes, SALT_BYTES),
                Arrays.copyOfRange(bytes, SALT_BYTES, bytes.length), true));
    }

    /** Unconfigured sessions are not locked. */
    public boolean isLocked(String id) {
        Entry entry = entries.get(requireId(id));
        return entry != null && entry.locked;
    }

    /** Returns false if no PIN has been set. */
    public boolean lock(String id) {
        return entries.computeIfPresent(requireId(id),
                (key, entry) -> new Entry(entry.salt, entry.hash, true)) != null;
    }

    /** Verify without granting access. */
    public boolean verifyPin(String id, char[] pin) {
        Entry entry = entries.get(requireId(id));
        return entry != null && entry.matches(pin) && entries.get(id) == entry;
    }

    public boolean unlock(String id, char[] pin) {
        Entry entry = entries.get(requireId(id));
        return entry != null && entry.matches(pin)
                && entries.replace(id, entry, new Entry(entry.salt, entry.hash, false));
    }

    public boolean clearPin(String id, char[] pin) {
        Entry entry = entries.get(requireId(id));
        return entry != null && entry.matches(pin) && entries.remove(id, entry);
    }

    private static String requireId(String id) {
        if (id == null || !SessionJson.validId(id)) throw new IllegalArgumentException("Invalid session ID");
        return id;
    }

    private static boolean validPin(char[] pin) {
        if (pin == null || pin.length < 4 || pin.length > 12) return false;
        for (char digit : pin) {
            if (digit < '0' || digit > '9') return false;
        }
        return true;
    }

    private static byte[] hashPin(char[] pin, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(pin, salt, ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot derive session PIN hash", e);
        } finally {
            spec.clearPassword();
        }
    }
}
