package com.connectly.user.controller;

import com.connectly.user.dto.UserProfile;
import com.connectly.user.service.UserService;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/me")
    public UserProfile me(Principal principal) {
        return users.profile(Long.parseLong(principal.getName()));
    }
}
