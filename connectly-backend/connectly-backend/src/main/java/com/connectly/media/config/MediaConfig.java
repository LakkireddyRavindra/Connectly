package com.connectly.media.config;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.unit.DataSize;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class MediaConfig {
    private final long imageBytes;
    private final long videoBytes;

    public MediaConfig(@Value("${connectly.media.max-image-size}") DataSize images,
                       @Value("${connectly.media.max-video-size}") DataSize videos) {
        imageBytes = images.toBytes();
        videoBytes = videos.toBytes();
        if (imageBytes <= 0 || videoBytes <= 0) {
            throw new IllegalArgumentException("Media limits must be positive");
        }
    }

    public long limit(boolean video) {
        return video ? videoBytes : imageBytes;
    }

    @Bean
    MultipartConfigElement multipartConfigElement() {
        long maximum = Math.max(imageBytes, videoBytes);
        var factory = new MultipartConfigFactory();
        factory.setMaxFileSize(DataSize.ofBytes(maximum));
        factory.setMaxRequestSize(DataSize.ofBytes(Math.addExact(maximum, 1024 * 1024)));
        return factory.createMultipartConfig();
    }
}
