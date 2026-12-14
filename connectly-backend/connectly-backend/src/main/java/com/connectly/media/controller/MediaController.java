package com.connectly.media.controller;

import com.connectly.media.dto.MediaView;
import com.connectly.media.service.MediaService;
import jakarta.validation.constraints.Positive;
import java.io.IOException;
import java.security.Principal;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/media")
public class MediaController {
    private final MediaService media;

    public MediaController(MediaService media) {
        this.media = media;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MediaView upload(Principal caller, @RequestParam @Positive long conversationId,
                            @RequestParam MultipartFile file) throws IOException {
        return media.upload(Long.parseLong(caller.getName()), conversationId, file);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> get(Principal caller, @PathVariable @Positive long id) {
        var download = media.download(Long.parseLong(caller.getName()), id);
        // Spring MVC handles Range on repeatable Resource responses after authorization.
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(download.mime()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(download.resource());
    }
}
