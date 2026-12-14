package com.connectly.chatrequest.controller;

import com.connectly.chatrequest.dto.ChatRequestView;
import com.connectly.chatrequest.dto.SendRequest;
import com.connectly.chatrequest.service.ChatRequestService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chat-requests")
public class ChatRequestController {
    private final ChatRequestService requests;

    public ChatRequestController(ChatRequestService requests) {
        this.requests = requests;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ChatRequestView send(Principal caller, @Valid @RequestBody SendRequest body) {
        return requests.send(Long.parseLong(caller.getName()), body.receiverId());
    }

    @GetMapping("/received")
    public List<ChatRequestView> received(Principal caller) {
        return requests.received(Long.parseLong(caller.getName()));
    }

    @GetMapping("/sent")
    public List<ChatRequestView> sent(Principal caller) {
        return requests.sent(Long.parseLong(caller.getName()));
    }

    @PostMapping("/{id}/accept")
    public ChatRequestView accept(Principal caller, @PathVariable @Positive long id) {
        return requests.accept(Long.parseLong(caller.getName()), id);
    }

    @PostMapping("/{id}/reject")
    public ChatRequestView reject(Principal caller, @PathVariable @Positive long id) {
        return requests.reject(Long.parseLong(caller.getName()), id);
    }

    @PostMapping("/{id}/cancel")
    public ChatRequestView cancel(Principal caller, @PathVariable @Positive long id) {
        return requests.cancel(Long.parseLong(caller.getName()), id);
    }
}
