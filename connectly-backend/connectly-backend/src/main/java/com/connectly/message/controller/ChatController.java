package com.connectly.message.controller;

import com.connectly.common.exception.RequestFailure;
import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.message.dto.ChatDtos.*;
import com.connectly.message.service.MessageService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.*;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

@Controller
public class ChatController {
    private final MessageService messages;

    public ChatController(MessageService messages) {
        this.messages = messages;
    }

    @MessageMapping("/chat.send")
    public void send(Principal caller, @Valid @Payload Send input) {
        messages.send(Long.parseLong(caller.getName()), input);
    }

    @MessageMapping("/chat.delivered")
    public void delivered(Principal caller, @Valid @Payload Delivered input) {
        messages.delivered(Long.parseLong(caller.getName()), input.messageId());
    }

    @MessageMapping("/chat.read")
    public void read(Principal caller, @Valid @Payload Read input) {
        messages.read(Long.parseLong(caller.getName()), input.conversationId(), input.upToMessageId());
    }

    @MessageMapping("/chat.typing")
    public void typing(Principal caller, @Valid @Payload Typing input) {
        messages.typing(Long.parseLong(caller.getName()), input.conversationId(), input.typing());
    }

    @MessageExceptionHandler
    @SendToUser(value = "/queue/errors", broadcast = false)
    public Failure failure(Exception ex) {
        if (ex instanceof RequestFailure failure) {
            return new Failure(failure.status().value(), failure.getMessage());
        }
        if (ex instanceof ResourceNotFoundException) {
            return new Failure(404, "Resource not found.");
        }
        if (ex instanceof MethodArgumentNotValidException || ex instanceof MessageConversionException) {
            return new Failure(400, "Invalid message.");
        }
        return new Failure(500, "Message processing failed.");
    }
}
