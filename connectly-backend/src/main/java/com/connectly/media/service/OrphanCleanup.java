package com.connectly.media.service;

import com.connectly.media.repository.MediaRepository;
import com.connectly.media.storage.FileStorage;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrphanCleanup {
    private static final Logger log = LoggerFactory.getLogger(OrphanCleanup.class);
    private final FileStorage storage;
    private final MediaRepository media;

    public OrphanCleanup(FileStorage storage, MediaRepository media) {
        this.storage = storage;
        this.media = media;
    }

    @Scheduled(initialDelayString = "PT1H", fixedDelayString = "PT1H")
    public void clean() throws IOException {
        storage.visitOlderThan(Instant.now().minus(Duration.ofDays(1)), key -> {
            if (!media.referenced(key)) {
                try {
                    storage.delete(key);
                } catch (IOException ex) {
                    log.warn("Orphan removal failed, will retry on the next scan");
                }
            }
        });
    }
}
