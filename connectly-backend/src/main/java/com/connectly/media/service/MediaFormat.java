package com.connectly.media.service;

import com.connectly.common.exception.RequestFailure;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.http.HttpStatus;

public enum MediaFormat {
    JPEG("image/jpeg"), PNG("image/png"), WEBP("image/webp"), GIF("image/gif"),
    MP4("video/mp4"), WEBM("video/webm");

    private static final Set<String> MP4_BRANDS = Set.of("isom", "iso2", "iso3", "iso4", "iso5", "iso6",
            "mp41", "mp42", "avc1", "M4V ", "dash", "MSNV");
    public final String mime;

    MediaFormat(String mime) {
        this.mime = mime;
    }

    public boolean video() {
        return mime.startsWith("video/");
    }

    public static MediaFormat detect(byte[] bytes, long size) {
        String header = new String(bytes, StandardCharsets.ISO_8859_1);
        if (header.startsWith("\377\330\377")) {
            return JPEG;
        }
        if (header.startsWith("\211PNG\r\n\032\n")) {
            return PNG;
        }
        if (header.startsWith("GIF87a") || header.startsWith("GIF89a")) {
            return GIF;
        }
        if (header.startsWith("RIFF") && header.startsWith("WEBP", 8)
                && (header.startsWith("VP8 ", 12) || header.startsWith("VP8L", 12) || header.startsWith("VP8X", 12))) {
            return WEBP;
        }
        if (bytes.length >= 16 && header.startsWith("ftyp", 4)) {
            int boxSize = ByteBuffer.wrap(bytes).getInt();
            if (boxSize >= 16 && boxSize <= size && boxSize % 4 == 0
                    && MP4_BRANDS.contains(header.substring(8, 12))) {
                return MP4;
            }
        }
        // Require the EBML header and WebM DocType, not just the shared Matroska signature.
        if (header.startsWith("\032\105\337\243") && header.indexOf("\102\202\204webm", 5) >= 5) {
            return WEBM;
        }
        throw new RequestFailure(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media format.");
    }
}
