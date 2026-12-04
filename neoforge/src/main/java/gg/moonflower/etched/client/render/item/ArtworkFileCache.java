package gg.moonflower.etched.client.render.item;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import org.apache.commons.codec.digest.DigestUtils;
import org.jetbrains.annotations.Nullable;

/** Original provider image, reusable across resource-pack changes for one day. */
final class ArtworkFileCache {
    private static final long LIFETIME = TimeUnit.DAYS.toMillis(1);
    private record FileAge(Path path, long modified) {}

    static Path path(Path directory, URI image) {
        return directory.resolve(DigestUtils.sha256Hex(image.toASCIIString()) + ".img");
    }

    @Nullable
    static byte[] read(Path file, int maximum) {
        try {
            if (!Files.isRegularFile(file) || System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() >= LIFETIME
                    || Files.size(file) > maximum) return null;
            try (var stream = Files.newInputStream(file)) {
                byte[] bytes = stream.readNBytes(maximum + 1);
                return bytes.length <= maximum ? bytes : null;
            }
        } catch (IOException ignored) {
            return null;
        }
    }

    static synchronized void store(Path file, byte[] bytes) {
        try {
            Path directory = Files.createDirectories(file.getParent());
            Path temporary = Files.createTempFile(directory, "cover-", ".tmp");
            try {
                Files.write(temporary, bytes);
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            var entries = new ArrayList<FileAge>();
            try (var files = Files.newDirectoryStream(directory, "*.img")) {
                for (Path path : files) entries.add(new FileAge(path, Files.getLastModifiedTime(path).toMillis()));
            }
            entries.sort(Comparator.comparingLong(FileAge::modified).reversed());
            for (int i = 64; i < entries.size(); i++) Files.deleteIfExists(entries.get(i).path());
        } catch (IOException failure) {
            com.mojang.logging.LogUtils.getLogger().debug("Could not cache provider artwork", failure);
        }
    }
}
