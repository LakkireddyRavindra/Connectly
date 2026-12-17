package com.connectly.user.service;

import com.connectly.common.exception.RequestFailure;
import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.media.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
class ProfilePhotos {
    private static final String JPEG = "data:image/jpeg;base64,";
    private final FileStorage storage;

    ProfilePhotos(FileStorage storage) {
        this.storage = storage;
    }

    String prepare(String image, String current) {
        if (image == null || image.equals(current)) return image;
        // Older clients use relative image names. Never resolve them as storage keys.
        if (image.matches("images/[a-zA-Z0-9_.-]{1,200}")) return image;
        if (!image.startsWith(JPEG)) throw invalid();
        byte[] bytes;
        try {
            bytes = sanitize(Base64.getDecoder().decode(image.substring(JPEG.length())));
        } catch (IOException | IllegalArgumentException ex) {
            throw invalid();
        }
        UUID key = UUID.randomUUID();
        try {
            storage.store(key, new ByteArrayInputStream(bytes), bytes.length);
        } catch (IOException ex) {
            throw new RequestFailure(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the photo.");
        }
        return "avatar:" + key;
    }

    private byte[] sanitize(byte[] input) throws IOException {
        var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(input))) {
            reader.setInput(stream);
            if (reader.getWidth(0) > 256 || reader.getHeight(0) > 256) throw invalid();
            var out = new ByteArrayOutputStream();
            if (!ImageIO.write(reader.read(0), "jpeg", out)) throw invalid();
            return out.toByteArray();
        } finally {
            reader.dispose();
        }
    }

    Resource load(String image) {
        if (image == null || !image.startsWith("avatar:")) {
            throw new ResourceNotFoundException("Photo unavailable");
        }
        return storage.load(UUID.fromString(image.substring(7)));
    }

    private RequestFailure invalid() {
        return new RequestFailure(HttpStatus.BAD_REQUEST, "Invalid profile photo.");
    }
}
