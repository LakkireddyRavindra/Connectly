package com.connectly.media.storage;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.core.io.Resource;

public interface FileStorage {
    void store(UUID key, InputStream data, long size) throws IOException;
    Resource load(UUID key);
    void visitOlderThan(Instant cutoff, Consumer<UUID> visitor) throws IOException;
    void delete(UUID key) throws IOException;
}
