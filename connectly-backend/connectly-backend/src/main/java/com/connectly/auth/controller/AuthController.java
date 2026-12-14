package com.connectly.auth.controller;

import com.connectly.auth.dto.AuthDtos.*;
import com.connectly.auth.service.AuthService;
import com.connectly.auth.service.LoginLimiter;
import com.connectly.user.dto.UserProfile;
import com.connectly.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final UserService users;
    private final LoginLimiter limiter;

    public AuthController(AuthService auth, UserService users, LoginLimiter limiter) {
        this.auth = auth;
        this.users = users;
        this.limiter = limiter;
    }

    @PostMapping("/register")
    @ResponseStatus(CREATED)
    public UserProfile register(@Valid @RequestBody Register body) {
        return users.register(body.username(), body.email(), body.password(), body.displayName())
                .orElseThrow(() -> new ResponseStatusException(CONFLICT));
    }

    @PostMapping("/login")
    public Tokens login(@Valid @RequestBody Login body, HttpServletRequest request) {
        if (!limiter.allow(request.getRemoteAddr())) {
            throw new ResponseStatusException(TOO_MANY_REQUESTS);
        }
        return auth.login(body.username(), body.password())
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED));
    }

    @PostMapping("/refresh")
    public Tokens refresh(@Valid @RequestBody Refresh body) {
        return auth.refresh(body.refreshToken()).orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED));
    }

    @PostMapping("/logout")
    @ResponseStatus(NO_CONTENT)
    public void logout(@Valid @RequestBody Refresh body) {
        auth.logout(body.refreshToken());
    }
}
