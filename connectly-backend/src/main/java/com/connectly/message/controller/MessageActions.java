package com.connectly.message.controller;

import com.connectly.message.service.MessageActionsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conversations/{chat}/messages/{id}")
public class MessageActions {
    private final MessageActionsService service;

    public MessageActions(MessageActionsService service) {
        this.service = service;
    }

    public record Edit(@NotBlank @Size(max = 4000) String content) {}

    @PatchMapping
    public void edit(Principal caller, @PathVariable long chat, @PathVariable long id, @Valid @RequestBody Edit body) {
        service.change(Long.parseLong(caller.getName()), chat, id, body.content(), false);
    }

    @DeleteMapping
    public void delete(Principal caller, @PathVariable long chat, @PathVariable long id,
                       @RequestParam(defaultValue = "false") boolean everyone) {
        service.change(Long.parseLong(caller.getName()), chat, id, null, !everyone);
    }
}
