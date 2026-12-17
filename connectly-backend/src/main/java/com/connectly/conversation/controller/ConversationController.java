package com.connectly.conversation.controller;

import com.connectly.conversation.dto.ConversationView;
import com.connectly.conversation.dto.MessagePage;
import com.connectly.conversation.service.ConversationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {
    private final ConversationService conversations;

    public ConversationController(ConversationService conversations) {
        this.conversations = conversations;
    }

    @GetMapping
    public List<ConversationView> list(Principal caller) {
        return conversations.list(Long.parseLong(caller.getName()));
    }

    @GetMapping("/connections")
    public List<com.connectly.conversation.repository.ConversationRepository.Connection> connections(Principal caller) {
        return conversations.connections(Long.parseLong(caller.getName()));
    }

    @PutMapping("/{id}/disappearing")
    public void disappearing(Principal caller, @PathVariable long id, @RequestParam boolean enabled) {
        conversations.disappearing(id, Long.parseLong(caller.getName()), enabled);
    }

    @PostMapping("/{id}/visibility")
    public void visibility(Principal caller, @PathVariable long id, @RequestParam ConversationService.Visibility action) {
        conversations.visibility(id, Long.parseLong(caller.getName()), action);
    }

    @GetMapping("/{id}")
    public ConversationView detail(Principal caller, @PathVariable @Positive long id) {
        return conversations.detail(id, Long.parseLong(caller.getName()));
    }

    public record Nickname(@NotNull @Size(max = 50) String nickname) {}

    @PutMapping("/{id}/nickname")
    public ConversationView rename(Principal caller, @PathVariable @Positive long id,
                                   @Valid @RequestBody Nickname body) {
        return conversations.setNickname(id, Long.parseLong(caller.getName()), body.nickname());
    }

    @GetMapping("/{id}/messages")
    public MessagePage messages(Principal caller, @PathVariable @Positive long id,
                                @RequestParam(required = false) @Positive Long beforeId,
                                @RequestParam(required = false) @PositiveOrZero Long afterId,
                                @RequestParam(defaultValue = "30") @Positive @Max(100) int limit) {
        return conversations.messages(id, Long.parseLong(caller.getName()), beforeId, afterId, limit);
    }
}
