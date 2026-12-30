package de.baumann.browser.session;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

public final class SessionDownloads {
    public static final int MAX_BYTES = 4 * 1024 * 1024;
    public record Entry(UUID key, String name) {}

    public static boolean accepts(String url) {
        return url.startsWith("data:") && url.length() <= 6 * 1024 * 1024 && url.indexOf(',') >= 5;
    }

    private final Path root;
    private final String id;
    private final SessionCipher cipher;

    SessionDownloads(Path directory, String id, SessionCipher cipher) {
        root = directory.resolve("downloads-" + id);
        this.id = id;
        this.cipher = cipher;
    }

    private void checkDirectory() throws IOException {
        if (Files.isSymbolicLink(root)) throw new IOException("Invalid download directory");
    }

    Entry save(String name, byte[] data) throws IOException {
        byte[] label = name.getBytes(UTF_8);
        if (label.length > 255 || name.trim().isEmpty() || name.equals(".") || name.equals("..")
                || name.matches("(?s).*[\\p{Cc}\\p{Cf}/\\\\].*")
                || data.length == 0 || data.length > MAX_BYTES) {
            throw new IOException("Invalid download");
        }
        checkDirectory();
        Files.createDirectories(root);
        UUID key = UUID.randomUUID();
        byte[] record = ByteBuffer.allocate(4 + label.length + data.length)
                .putInt(label.length).put(label).put(data).array();
        SessionArchive.writeAtomically(root.resolve(key + ".enc"), cipher.seal(id, "download:" + key, record));
        return new Entry(key, name);
    }

    private ByteBuffer open(UUID key) throws IOException {
        checkDirectory();
        Path file = root.resolve(key + ".enc");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_BYTES + 512) {
            throw new IOException("Invalid download file");
        }
        return ByteBuffer.wrap(cipher.open(id, "download:" + key, Files.readAllBytes(file)));
    }

    private static String readName(ByteBuffer record) throws IOException {
        if (record.remaining() < 4) throw new IOException("Invalid download");
        int length = record.getInt();
        if (length < 1 || length > 255 || length >= record.remaining()) throw new IOException("Invalid download");
        byte[] label = new byte[length];
        record.get(label);
        return new String(label, UTF_8);
    }

    List<Entry> list() throws IOException {
        checkDirectory();
        List<Entry> entries = new ArrayList<>();
        if (Files.notExists(root)) return entries;
        try (var files = Files.newDirectoryStream(root, "*.enc")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                UUID key = UUID.fromString(name.substring(0, name.length() - 4));
                entries.add(new Entry(key, readName(open(key))));
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid download key");
        }
        return entries;
    }

    byte[] read(Entry entry) throws IOException {
        ByteBuffer record = open(entry.key());
        if (!readName(record).equals(entry.name())) throw new IOException("Download changed");
        byte[] data = new byte[record.remaining()];
        record.get(data);
        return data;
    }

    static void retire(Path directory, String id) throws IOException {
        Path root = directory.resolve("downloads-" + id);
        if (!Files.isSymbolicLink(root)) {
            try (var files = Files.newDirectoryStream(root)) {
                for (Path file : files) Files.deleteIfExists(file);
            } catch (NoSuchFileException absent) {
                return;
            }
        }
        Files.deleteIfExists(root);
    }
}
