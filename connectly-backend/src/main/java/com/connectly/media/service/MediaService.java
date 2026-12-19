package com.connectly.media.service;

import com.connectly.common.exception.RequestFailure;
import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.conversation.service.ConversationService;
import com.connectly.media.config.MediaConfig;
import com.connectly.media.dto.MediaView;
import com.connectly.media.repository.MediaRepository;
import com.connectly.media.storage.FileStorage;
import com.connectly.message.service.MessageService;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import static org.springframework.http.HttpStatus.*;

@Service
public class MediaService {
    public record Download(Resource resource, String mime) {}
    public record Posted(long recipient, long sender, MediaView media) {}

    private final MediaConfig config;
    private final FileStorage storage;
    private final MediaRepository media;
    private final ConversationService conversations;
    private final MessageService messages;
    private final ApplicationEventPublisher events;

    public MediaService(MediaConfig config, FileStorage storage, MediaRepository media,
                        ConversationService conversations, MessageService messages, ApplicationEventPublisher events) {
        this.config = config;
        this.storage = storage;
        this.media = media;
        this.conversations = conversations;
        this.messages = messages;
        this.events = events;
    }

    @Transactional(rollbackFor = IOException.class)
    public MediaView upload(long sender, long conversationId, MultipartFile file) throws IOException {
        conversations.assertMember(conversationId, sender);
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 255 || name.equals(".") || name.equals("..")
                || name.contains("/") || name.contains("\\") || name.contains(":")
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new RequestFailure(BAD_REQUEST, "Invalid file name.");
        }
        if (file.isEmpty()) {
            throw new RequestFailure(BAD_REQUEST, "Empty upload.");
        }
        try (var input = new BufferedInputStream(file.getInputStream())) {
            input.mark(4096);
            MediaFormat format = MediaFormat.detect(input.readNBytes(4096), file.getSize());
            input.reset();
            if (file.getSize() > config.limit(format.video())) {
                throw new RequestFailure(CONTENT_TOO_LARGE, "Media exceeds the allowed size.");
            }
            var message = messages.createMedia(sender, conversationId, format.video());
            UUID key = UUID.randomUUID();
            storage.store(key, input, file.getSize());
            long id = media.attach(message.id(), key, name, format.mime, file.getSize());
            var view = new MediaView(id, message.id(), conversationId, format.mime, file.getSize(),
                    message.createdAt(), message.expiresAt());
            events.publishEvent(new Posted(message.recipient(), sender, view));
            return view;
        }
    }

    public Download download(long caller, long mediaId) {
        var attachment = media.find(mediaId, caller).orElseThrow(() -> new ResourceNotFoundException("Media unavailable"));
        conversations.assertMember(attachment.conversationId(), caller);
        return new Download(storage.load(attachment.key()), attachment.mime());
    }
}
