package com.connectly.media.storage;

import com.connectly.common.exception.ResourceNotFoundException;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!render")
public class LocalFileStorage implements FileStorage {
    private static final String PREFIX = "connectly-";
    private final Path root;

    public LocalFileStorage(@Value("${connectly.media.directory}") String directory) {
        root = Path.of(directory).toAbsolutePath().normalize();
    }

    private Path path(UUID key) {
        return root.resolve(PREFIX + key);
    }

    @Override
    public void store(UUID key, InputStream data, long size) throws IOException {
        Files.createDirectories(root);
        if (Files.isSymbolicLink(root)) {
            throw new IOException("Invalid storage directory");
        }
        try (var out = Files.newOutputStream(path(key), StandardOpenOption.CREATE_NEW)) {
            byte[] buffer = new byte[16384];
            long remaining = size;
            while (remaining > 0) {
                int n = data.read(buffer, 0, (int) Math.min(remaining, buffer.length));
                if (n < 0) {
                    throw new EOFException();
                }
                out.write(buffer, 0, n);
                remaining -= n;
            }
            if (data.read() != -1) {
                throw new IOException("Unexpected file size");
            }
        }
    }

    @Override
    public Resource load(UUID key) {
        Path file = path(key);
        if (Files.isSymbolicLink(root) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("Media unavailable");
        }
        return new FileSystemResource(file);
    }

    @Override
    public void visitOlderThan(Instant cutoff, Consumer<UUID> visitor) throws IOException {
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (var files = Files.newDirectoryStream(root, PREFIX + "*")) {
            for (Path file : files) {
                String raw = file.getFileName().toString().substring(PREFIX.length());
                UUID key;
                try {
                    key = UUID.fromString(raw);
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                if (raw.equals(key.toString()) && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                        && Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toInstant().isBefore(cutoff)) {
                    visitor.accept(key);
                }
            }
        }
    }

    @Override
    public void delete(UUID key) throws IOException {
        if (!Files.isSymbolicLink(root)) {
            Files.deleteIfExists(path(key));
        }
    }
}
